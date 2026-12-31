package com.android.purebilibili.feature.dynamic.components

import com.android.purebilibili.core.network.NetworkModule
import com.android.purebilibili.core.store.TokenManager
import com.android.purebilibili.data.model.response.EmotePackage
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Cached emote shortcode → image URL map for dynamic rich text.
 *
 * Loads `business=dynamic` first (see bilibili-API-collect emoji docs), then merges
 * `business=reply` so common yellow-face shortcodes still resolve when a feed only
 * returns plain text with `[表情]` tokens.
 */
internal object DynamicEmoteCatalog {
    private data class CatalogState(
        val cached: Map<String, String> = emptyMap(),
        val cachedPackages: List<EmotePackage> = emptyList(),
        val loadedSessionKey: DynamicEmoteCatalogSessionKey? = null,
        val fullyLoaded: Boolean = false,
        val lastAttemptMs: Long = 0L,
    )

    private val mutex = Mutex()

    private val catalog = java.util.concurrent.atomic.AtomicReference(CatalogState())
    private val state: CatalogState get() = catalog.get()

    fun clear() {
        // Replacing the snapshot invalidates any in-flight publisher without waiting for IO.
        catalog.set(CatalogState())
    }

    fun snapshot(): Map<String, String> {
        val current = state
        return current.cached.takeIf { current.loadedSessionKey == currentSessionKey() }.orEmpty()
    }

    fun isFullyLoadedFor(sessionKey: DynamicEmoteCatalogSessionKey): Boolean {
        val current = state
        return current.fullyLoaded && current.loadedSessionKey == sessionKey
    }

    fun snapshotPackages(): List<EmotePackage> {
        val current = state
        return current.cachedPackages.takeIf { current.loadedSessionKey == currentSessionKey() }.orEmpty()
    }

    fun currentSessionKey(): DynamicEmoteCatalogSessionKey = DynamicEmoteCatalogSessionKey(
        mid = TokenManager.midCache ?: 0L,
        authenticated = !TokenManager.sessDataCache.isNullOrBlank(),
        generation = TokenManager.accountIdentity.value.generation,
    )

    suspend fun ensureLoaded(): Map<String, String> {
        val requestedSessionKey = currentSessionKey()
        val nowMs = System.currentTimeMillis()
        val initial = state
        if (!shouldReloadDynamicEmoteCatalog(
                requestedSessionKey = requestedSessionKey,
                loadedSessionKey = initial.loadedSessionKey,
                fullyLoaded = initial.fullyLoaded,
                lastAttemptMs = initial.lastAttemptMs,
                nowMs = nowMs,
            )
        ) {
            return initial.cached
        }
        return mutex.withLock {
            val lockedNowMs = System.currentTimeMillis()
            if (requestedSessionKey != currentSessionKey()) return@withLock emptyMap()
            val current = state
            if (current !== initial && current.loadedSessionKey != requestedSessionKey) return@withLock emptyMap()
            if (!shouldReloadDynamicEmoteCatalog(
                    requestedSessionKey = requestedSessionKey,
                    loadedSessionKey = current.loadedSessionKey,
                    fullyLoaded = current.fullyLoaded,
                    lastAttemptMs = current.lastAttemptMs,
                    nowMs = lockedNowMs,
                )
            ) {
                return@withLock current.cached
            }
            val loadResult = loadEmoteUrlMap {
                state === current && requestedSessionKey == currentSessionKey()
            } ?: return@withLock emptyMap()
            val next = CatalogState(
                cached = loadResult.entries,
                cachedPackages = loadResult.packages,
                loadedSessionKey = requestedSessionKey,
                fullyLoaded = loadResult.complete,
                lastAttemptMs = lockedNowMs,
            )
            if (requestedSessionKey == currentSessionKey() && catalog.compareAndSet(current, next)) {
                loadResult.entries
            } else emptyMap()
        }
    }

    suspend fun ensurePackagesLoaded(): List<EmotePackage> {
        ensureLoaded()
        return snapshotPackages()
    }

    private suspend fun loadEmoteUrlMap(isCurrent: () -> Boolean): DynamicEmoteCatalogLoadResult? {
        val result = linkedMapOf<String, String>()
        val packages = linkedMapOf<Long, EmotePackage>()
        // Seed a few common shortcodes so first paint is not empty if the panel request fails.
        result["[doge]"] =
            "https://i0.hdslb.com/bfs/emote/6f8743c3c13009f4705307b2750e32f5068225e3.png"
        var completedBusinessCount = 0
        listOf("dynamic", "reply").forEach { business ->
            if (!isCurrent()) return null
            runCatching {
                fetchPackages(business).forEach { pkg ->
                    // dynamic 业务先加载；重复包 id 以 dynamic 为准，reply 只补缺。
                    packages.putIfAbsent(pkg.id, pkg)
                    pkg.emote.orEmpty().forEach { emote ->
                        val text = emote.text.trim()
                        val url = emote.url.trim()
                        if (text.isNotEmpty() && url.isNotEmpty()) {
                            result.putIfAbsent(text, normalizeEmoteUrl(url))
                        }
                    }
                }
            }.onFailure { error ->
                if (error is kotlinx.coroutines.CancellationException) throw error
            }.onSuccess { completedBusinessCount += 1 }
        }
        return DynamicEmoteCatalogLoadResult(
            entries = result,
            packages = packages.values.toList(),
            complete = completedBusinessCount == DYNAMIC_EMOTE_BUSINESS_COUNT,
        )
    }

    private suspend fun fetchPackages(business: String): List<EmotePackage> {
        val response = NetworkModule.api.getEmotes(mapOf("business" to business))
        if (response.code != 0) {
            error(response.message?.takeIf(String::isNotBlank) ?: com.android.purebilibili.feature.dynamic.w11DynStr(com.android.purebilibili.R.string.w11_emote_catalog_failed, "表情目录加载失败"))
        }
        return response.data?.packages ?: response.data?.all_packages.orEmpty()
    }

    private fun normalizeEmoteUrl(rawUrl: String): String {
        return when {
            rawUrl.startsWith("//") -> "https:$rawUrl"
            rawUrl.startsWith("http://") -> rawUrl.replaceFirst("http://", "https://")
            else -> rawUrl
        }
    }
}

internal data class DynamicEmoteCatalogSessionKey(
    val mid: Long,
    val authenticated: Boolean,
    val generation: Long = 0L,
)

private data class DynamicEmoteCatalogLoadResult(
    val entries: Map<String, String>,
    val packages: List<EmotePackage>,
    val complete: Boolean,
)

private const val DYNAMIC_EMOTE_BUSINESS_COUNT = 2
internal const val DYNAMIC_EMOTE_RETRY_INTERVAL_MS = 30_000L

internal fun shouldReloadDynamicEmoteCatalog(
    requestedSessionKey: DynamicEmoteCatalogSessionKey,
    loadedSessionKey: DynamicEmoteCatalogSessionKey?,
    fullyLoaded: Boolean,
    lastAttemptMs: Long,
    nowMs: Long,
): Boolean {
    if (loadedSessionKey != requestedSessionKey) return true
    if (fullyLoaded) return false
    return nowMs - lastAttemptMs >= DYNAMIC_EMOTE_RETRY_INTERVAL_MS
}
