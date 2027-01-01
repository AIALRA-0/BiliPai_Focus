package com.android.purebilibili.feature.settings

import com.android.purebilibili.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.json.JSONTokener
import java.io.IOException
import java.time.Instant
import java.util.concurrent.TimeUnit
import com.android.purebilibili.R
import com.android.purebilibili.core.network.NetworkModule
import com.android.purebilibili.core.network.GithubMirrorInterceptor
import com.android.purebilibili.core.network.buildAppDns
import com.android.purebilibili.core.network.policy.resolveGithubMirrorPrefix
import com.android.purebilibili.core.store.GithubMirrorStore
import com.android.purebilibili.core.util.localizedString

data class AppUpdateAsset(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val contentType: String,
    val digest: String = ""
) {
    val isApk: Boolean
        get() = name.endsWith(".apk", ignoreCase = true) ||
            contentType.equals("application/vnd.android.package-archive", ignoreCase = true)

    val isBuildMetadata: Boolean
        get() = name.equals("build-metadata.json", ignoreCase = true) ||
            name.endsWith("-build-metadata.json", ignoreCase = true)

    val isChecksumsFile: Boolean
        get() = name.equals("checksums.txt", ignoreCase = true) ||
            name.endsWith("-checksums.txt", ignoreCase = true)

    val isVerificationMetadata: Boolean
        get() = name.equals("verification-metadata.json", ignoreCase = true) ||
            name.endsWith("-verification-metadata.json", ignoreCase = true)

    val sha256Digest: String?
        get() = digest
            .takeIf { it.startsWith("sha256:", ignoreCase = true) }
            ?.substringAfter(':')
            ?.trim()
            ?.takeIf { it.isNotBlank() }
}

data class AppReleaseBuildArtifact(
    val name: String,
    val sha256: String,
    val sizeBytes: Long
)

data class AppReleaseBuildMetadata(
    val schemaVersion: Int = 1,
    val appId: String = "",
    val versionName: String = "",
    val versionCode: Int = 0,
    val gitCommitSha: String = "",
    val gitRef: String = "",
    val workflowRunId: String = "",
    val workflowRunUrl: String = "",
    val releaseTag: String = "",
    val generatedAt: String? = null,
    val artifacts: List<AppReleaseBuildArtifact> = emptyList()
)

data class AppReleaseVerificationMetadata(
    val attestationUrl: String = "",
    val bundleFileName: String = "",
    val predicateType: String = ""
)

data class AppUpdateCheckResult(
    val isUpdateAvailable: Boolean,
    val currentVersion: String,
    val latestVersion: String,
    val releaseUrl: String,
    val releaseNotes: String,
    val publishedAt: String?,
    val assets: List<AppUpdateAsset>,
    val message: String,
    val releaseIsImmutable: Boolean = false,
    val buildMetadata: AppReleaseBuildMetadata? = null,
    val verificationMetadata: AppReleaseVerificationMetadata? = null,
    val releaseTag: String? = null,
)

internal data class AppUpdateReleaseCandidate(
    val tagName: String,
    val releaseUrl: String,
    val releaseNotes: String,
    val publishedAt: String?,
    val assets: List<AppUpdateAsset>,
    val isPrerelease: Boolean,
    val isImmutable: Boolean = false,
    val buildMetadata: AppReleaseBuildMetadata? = null
)

object AppUpdateChecker {
    private const val FALLBACK_FOCUS_REPOSITORY_PATH = "AIALRA-0/BiliPai_Focus"
    private const val CONNECT_TIMEOUT_MS = 6000L
    private const val READ_TIMEOUT_MS = 8000L
    private const val CALL_TIMEOUT_MS = 15000L
    private val releaseJson = Json { ignoreUnknownKeys = true }
    // 自定义镜像也只能接收公开请求，不附带业务 Cookie。
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(NetworkModule.okHttpClient.connectionPool)
            .dns(buildAppDns())
            .proxySelector(NetworkModule.buildAppProxySelector())
            .addInterceptor(GithubMirrorInterceptor())
            .connectTimeout(CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .readTimeout(READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .callTimeout(CALL_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .build()
    }

    suspend fun check(
        currentVersion: String,
        currentVersionCode: Int,
        includePrerelease: Boolean = false
    ): Result<AppUpdateCheckResult> = withContext(Dispatchers.IO) {
        try {
            val release = loadReleaseCandidate(GithubMirrorStore.getSync(), includePrerelease, ::fetchRemoteText)
                ?: throw IllegalStateException(
                    if (includePrerelease) {
                        localizedString(R.string.w16a_upd_no_pre_apk, "未获取到包含安装包的测试版 Release")
                    } else {
                        localizedString(R.string.w16a_upd_no_rel_apk, "未获取到包含安装包的稳定版 Release")
                    }
                )

            val latestTag = release.tagName
            if (normalizeVersion(latestTag).isEmpty()) {
                throw IllegalStateException(localizedString(R.string.w16a_upd_no_ver, "未获取到有效版本号"))
            }

            Result.success(readReleaseEvidence(release, currentVersion, currentVersionCode))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            Result.failure(error)
        }
    }

    /** Reads one exact release for About-page evidence without changing the latest-update query. */
    suspend fun checkReleaseForTag(
        releaseTag: String,
        currentVersion: String,
    ): Result<AppUpdateCheckResult> = withContext(Dispatchers.IO) {
        try {
            val release = loadReleaseCandidateForTag(
                settings = GithubMirrorStore.getSync(),
                releaseTag = releaseTag,
                fetch = ::fetchRemoteText,
            ) ?: throw IllegalStateException(
                localizedString(R.string.w16a_upd_tag_not_found, "未找到安装版本对应的 GitHub Release")
            )
            Result.success(readReleaseEvidence(release, currentVersion))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            Result.failure(error)
        }
    }

    private suspend fun readReleaseEvidence(
        release: AppUpdateReleaseCandidate,
        currentVersion: String,
        currentVersionCode: Int? = null,
    ): AppUpdateCheckResult {
        val buildMetadata = release.assets.firstOrNull { it.isBuildMetadata }
            ?.let { fetchOptionalMetadata(it.downloadUrl) }
            ?.let(::parseBuildMetadata)
        val verificationMetadata = release.assets.firstOrNull { it.isVerificationMetadata }
            ?.let { fetchOptionalMetadata(it.downloadUrl) }
            ?.let(::parseVerificationMetadata)
        val latestVersion = resolvePublishedVersionName(release.tagName, buildMetadata)
        val updateAvailable = currentVersionCode != null && shouldOfferUpdate(
            currentVersion = currentVersion,
            currentVersionCode = currentVersionCode,
            latestVersion = latestVersion,
            buildMetadata = buildMetadata,
        )
        return AppUpdateCheckResult(
            isUpdateAvailable = updateAvailable,
            currentVersion = normalizeVersion(currentVersion),
            latestVersion = latestVersion,
            releaseUrl = release.releaseUrl,
            releaseNotes = release.releaseNotes,
            publishedAt = release.publishedAt,
            assets = release.assets,
            message = if (updateAvailable) {
                localizedString(R.string.w16a_upd_found_fmt, "发现新版本 v$latestVersion", latestVersion)
            } else {
                localizedString(R.string.w16a_upd_up_to_date, "已是最新版本")
            },
            releaseIsImmutable = release.isImmutable,
            buildMetadata = buildMetadata,
            verificationMetadata = verificationMetadata,
            releaseTag = release.tagName,
        )
    }

    // 仅本仓库公开 Release 列表可回退到用户指定的镜像，不开放通用 GitHub API 代理。
    internal suspend fun loadReleaseCandidate(
        settings: AppUpdateMirrorPreference,
        includePrerelease: Boolean,
        fetch: suspend (String) -> String,
    ): AppUpdateReleaseCandidate? {
        val mirror = if (settings.enabled) resolveGithubMirrorPrefix(settings.source, settings.customPrefix) else null
        val endpoints = resolveEndpointCandidates()
        var lastFailure: IOException? = null
        for (endpoint in endpoints) {
            currentCoroutineContext().ensureActive()
            try {
                selectLatestReleaseCandidate(fetch(endpoint.releasesApi), includePrerelease, endpoint.releasesPageUrl)
                    ?.let { return it }
            } catch (error: IOException) {
                lastFailure = error
            }
        }
        if (mirror != null) {
            for (endpoint in endpoints) {
                currentCoroutineContext().ensureActive()
                try {
                    val candidate = selectLatestReleaseCandidate(
                        fetch(mirror + endpoint.releasesApi), includePrerelease, endpoint.releasesPageUrl,
                    ) ?: continue
                    officialReleaseFromMirror(candidate, endpoint)?.let { return it }
                } catch (error: IOException) {
                    lastFailure = error
                }
            }
        }
        currentCoroutineContext().ensureActive()
        lastFailure?.let { throw it }
        return null
    }

    internal suspend fun loadReleaseCandidateForTag(
        settings: AppUpdateMirrorPreference,
        releaseTag: String,
        fetch: suspend (String) -> String,
    ): AppUpdateReleaseCandidate? {
        val tag = releaseTag.trim()
        if (tag.isBlank()) return null
        val mirror = if (settings.enabled) resolveGithubMirrorPrefix(settings.source, settings.customPrefix) else null
        val endpoints = resolveEndpointCandidates()
        var lastFailure: IOException? = null
        for (endpoint in endpoints) {
            currentCoroutineContext().ensureActive()
            val url = releaseTagApiUrl(endpoint, tag)
            try {
                selectReleaseCandidateForTag(fetch(url), tag, endpoint.releasesPageUrl)?.let { return it }
            } catch (error: IOException) {
                lastFailure = error
            }
        }
        if (mirror != null) {
            for (endpoint in endpoints) {
                currentCoroutineContext().ensureActive()
                try {
                    val candidate = selectReleaseCandidateForTag(
                        fetch(mirror + releaseTagApiUrl(endpoint, tag)), tag, endpoint.releasesPageUrl,
                    ) ?: continue
                    officialReleaseFromMirror(candidate, endpoint)?.let { return it }
                } catch (error: IOException) {
                    lastFailure = error
                }
            }
        }
        currentCoroutineContext().ensureActive()
        lastFailure?.let { throw it }
        return null
    }

    private fun releaseTagApiUrl(endpoint: UpdateEndpoint, releaseTag: String): String =
        endpoint.releasesApi.toHttpUrl().newBuilder()
            .addPathSegment("tags")
            .addPathSegment(releaseTag)
            .build()
            .toString()

    internal fun selectReleaseCandidateForTag(
        rawReleaseJson: String,
        releaseTag: String,
        releasesPageUrl: String = BuildConfig.FOCUS_RELEASES_URL,
    ): AppUpdateReleaseCandidate? {
        val releaseElement = runCatching {
            releaseJson.parseToJsonElement(rawReleaseJson)
        }.getOrNull() ?: return null
        val candidate = runCatching {
            parseReleaseCandidateElement(releaseElement, releasesPageUrl)
        }.getOrNull() ?: return null
        return candidate.takeIf {
            it.tagName == releaseTag && it.assets.any(AppUpdateAsset::isApk)
        }
    }

    // 镜像只能提示版本。下载链接固定为该仓库、该标签的官方 APK，不能由镜像自证校验值。
    private fun officialReleaseFromMirror(candidate: AppUpdateReleaseCandidate, endpoint: UpdateEndpoint): AppUpdateReleaseCandidate? {
        val tag = candidate.tagName
        if (!tag.matches(Regex("[vV]?[0-9][A-Za-z0-9._+ -]*"))) return null
        val releases = endpoint.releasesPageUrl.toHttpUrl()
        val assets = candidate.assets.mapNotNull { asset ->
            if (!asset.name.endsWith(".apk", ignoreCase = true) ||
                asset.name.any { it == '/' || it == '\\' || it.isISOControl() }
            ) return@mapNotNull null
            val official = releases.newBuilder().addPathSegment("download").addPathSegment(tag)
                .addPathSegment(asset.name).build()
            if (asset.downloadUrl != official.toString()) return@mapNotNull null
            asset.copy(digest = "")
        }
        if (assets.isEmpty()) return null
        return candidate.copy(
            releaseUrl = releases.newBuilder().addPathSegment("tag").addPathSegment(tag).build().toString(),
            assets = assets,
            isImmutable = false,
            buildMetadata = null,
        )
    }

    private suspend fun fetchOptionalMetadata(url: String): String? = try {
        fetchRemoteText(url)
    } catch (error: IOException) {
        currentCoroutineContext().ensureActive()
        com.android.purebilibili.core.util.Logger.w("AppUpdate", "Optional metadata unavailable: ${error.javaClass.simpleName}")
        null
    }

    private suspend fun fetchRemoteText(url: String): String {
        currentCoroutineContext().ensureActive()
        val request = Request.Builder()
            .url(url)
            .get()
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "BiliPai-UpdateChecker")
            .build()
        return httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException(
                    localizedString(
                        R.string.w16a_upd_api_err_fmt,
                        "更新接口异常: HTTP ${response.code}",
                        response.code,
                    )
                )
            }
            response.body.string()
        }
    }

    internal fun normalizeVersion(version: String): String = com.android.purebilibili.data.repository.ReleaseVersionPolicy.normalizeVersion(version)
    internal fun isRemoteNewer(localVersion: String, remoteVersion: String): Boolean {
        if ("focus" in localVersion.lowercase() || "focus" in remoteVersion.lowercase()) {
            compareLegacyFocusVersions(localVersion, remoteVersion)?.let { return it < 0 }
        }
        return com.android.purebilibili.data.repository.ReleaseVersionPolicy.isRemoteNewer(
            localVersion,
            remoteVersion,
        )
    }

    internal fun resolvePublishedVersionName(
        releaseTag: String,
        buildMetadata: AppReleaseBuildMetadata?,
    ): String = normalizeVersion(
        buildMetadata?.versionName?.takeIf { it.isNotBlank() } ?: releaseTag
    )

    private data class LegacyFocusVersion(
        val numericParts: List<Int>,
        val stabilityRank: Int,
        val qualifierNumber: Int,
    )

    private fun compareLegacyFocusVersions(localVersion: String, remoteVersion: String): Int? {
        // 旧 Focus 标签使用“主版本号-focus.补丁号”；缺少元数据时，新检查器仍要按它比较。
        fun parse(version: String): LegacyFocusVersion? {
            val normalized = normalizeVersion(version)
            val match = Regex(
                pattern = """^(\d+(?:\.\d+)*)(?:[\s._-]*(alpha|beta|rc|focus)[\s._-]*(\d+)?)?(?:-(?:debug|dev|smooth))?$""",
                option = RegexOption.IGNORE_CASE,
            ).matchEntire(normalized) ?: return null
            val qualifier = match.groupValues[2].lowercase()
            return LegacyFocusVersion(
                numericParts = parseVersionParts(match.groupValues[1]),
                stabilityRank = when (qualifier) {
                    "alpha" -> 0
                    "beta" -> 1
                    "rc" -> 2
                    "focus" -> 4
                    else -> 3
                },
                qualifierNumber = match.groupValues[3].toIntOrNull() ?: 0,
            )
        }

        val local = parse(localVersion) ?: return null
        val remote = parse(remoteVersion) ?: return null
        val maxSize = maxOf(local.numericParts.size, remote.numericParts.size)
        for (index in 0 until maxSize) {
            val localPart = local.numericParts.getOrElse(index) { 0 }
            val remotePart = remote.numericParts.getOrElse(index) { 0 }
            if (localPart != remotePart) return localPart.compareTo(remotePart)
        }
        if (local.stabilityRank != remote.stabilityRank) {
            return local.stabilityRank.compareTo(remote.stabilityRank)
        }
        return local.qualifierNumber.compareTo(remote.qualifierNumber)
    }

    internal fun shouldOfferUpdate(
        currentVersion: String,
        currentVersionCode: Int,
        latestVersion: String,
        buildMetadata: AppReleaseBuildMetadata?
    ): Boolean {
        val remoteVersionCode = buildMetadata?.versionCode ?: 0
        if (currentVersionCode > 0 && remoteVersionCode > 0) {
            return remoteVersionCode > currentVersionCode
        }

        val currentEpoch = parseVersionParts(normalizeVersion(currentVersion)).firstOrNull()
        val latestEpoch = parseVersionParts(normalizeVersion(latestVersion)).firstOrNull()
        return currentEpoch != null &&
            currentEpoch == latestEpoch &&
            isRemoteNewer(currentVersion, latestVersion)
    }

    internal fun parseVersionParts(version: String): List<Int> = com.android.purebilibili.data.repository.ReleaseVersionPolicy.parseVersionParts(version)

    private fun isPrereleaseVersion(version: String): Boolean {
        val normalized = normalizeVersion(version).lowercase()
        return normalized.contains("alpha") || normalized.contains("beta") || normalized.contains("rc")
    }

    internal data class UpdateEndpoint(
        val releasesApi: String,
        val releasesPageUrl: String,
    )

    internal fun resolveEndpointCandidates(
        primary: UpdateEndpoint = UpdateEndpoint(
            releasesApi = BuildConfig.FOCUS_RELEASES_API_URL,
            releasesPageUrl = BuildConfig.FOCUS_RELEASES_URL,
        ),
    ): List<UpdateEndpoint> {
        val fallbackRepository = "https://github.com/$FALLBACK_FOCUS_REPOSITORY_PATH"
        val fallback = UpdateEndpoint(
            releasesApi = "https://api.github.com/repos/$FALLBACK_FOCUS_REPOSITORY_PATH/releases",
            releasesPageUrl = "$fallbackRepository/releases",
        )
        return listOf(primary, fallback)
            .filter { it.releasesApi.isNotBlank() && it.releasesPageUrl.isNotBlank() }
            .distinctBy { it.releasesApi.trim().lowercase() }
    }

    internal fun selectLatestReleaseCandidate(
        rawReleaseJson: String,
        includePrerelease: Boolean = false,
        releasesPageUrl: String = BuildConfig.FOCUS_RELEASES_URL,
    ): AppUpdateReleaseCandidate? {
        val releasesJson = runCatching {
            releaseJson.parseToJsonElement(rawReleaseJson).jsonArray
        }.getOrNull() ?: return null

        val candidates = releasesJson
            .mapNotNull { releaseElement ->
                parseReleaseCandidateElement(releaseElement, releasesPageUrl)
            }
            .filter { (includePrerelease || !it.isPrerelease) && it.assets.any(AppUpdateAsset::isApk) }

        return candidates
            .mapNotNull { candidate ->
                candidate.publishedAt
                    ?.let { publishedAt -> runCatching { Instant.parse(publishedAt) }.getOrNull() }
                    ?.let { publishedAt -> candidate to publishedAt }
            }
            .maxByOrNull { (_, publishedAt) -> publishedAt }
            ?.first
            ?: candidates.firstOrNull()
    }

    private fun parseReleaseCandidateElement(
        releaseElement: JsonElement,
        releasesPageUrl: String,
    ): AppUpdateReleaseCandidate? {
        val releaseObject = releaseElement.jsonObject
        val isDraft = releaseObject["draft"]?.jsonPrimitive?.content?.toBooleanStrictOrNull() ?: false
        if (isDraft) return null
        val tagName = releaseObject["tag_name"]?.jsonPrimitive?.content.orEmpty().trim()
        if (tagName.isBlank()) return null
        val releaseUrl = releaseObject["html_url"]?.jsonPrimitive?.content
            ?.takeIf { it.isNotBlank() }
            ?: releasesPageUrl
        val releaseNotes = releaseObject["body"]?.jsonPrimitive?.content.orEmpty().trim()
        val publishedAt = releaseObject["published_at"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
        val isPrerelease = releaseObject["prerelease"]?.jsonPrimitive?.content?.toBooleanStrictOrNull() ?: false
        val isImmutable = releaseObject["immutable"]?.jsonPrimitive?.content?.toBooleanStrictOrNull() ?: false
        val assets = parseReleaseAssets(releaseObject.toString())
        return AppUpdateReleaseCandidate(
            tagName = tagName,
            releaseUrl = releaseUrl,
            releaseNotes = releaseNotes,
            publishedAt = publishedAt,
            assets = assets,
            isPrerelease = isPrerelease,
            isImmutable = isImmutable
        )
    }

    internal fun parseReleaseAssets(rawReleaseJson: String): List<AppUpdateAsset> {
        val assetsJson = runCatching {
            releaseJson
                .parseToJsonElement(rawReleaseJson)
                .jsonObject["assets"]
                ?.jsonArray
        }.getOrNull() ?: return emptyList()

        return buildList {
            for (assetElement in assetsJson) {
                val assetJson = assetElement.jsonObject
                val asset = AppUpdateAsset(
                    name = assetJson["name"]?.jsonPrimitive?.content.orEmpty().trim(),
                    downloadUrl = assetJson["browser_download_url"]?.jsonPrimitive?.content.orEmpty().trim(),
                    sizeBytes = assetJson["size"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L,
                    contentType = assetJson["content_type"]?.jsonPrimitive?.content.orEmpty().trim(),
                    digest = assetJson["digest"]?.jsonPrimitive?.content.orEmpty().trim()
                )
                if (asset.name.isBlank() || asset.downloadUrl.isBlank()) continue
                add(asset)
            }
        }
    }

    internal fun parseReleaseAssets(releaseJson: JSONObject): List<AppUpdateAsset> {
        return parseReleaseAssets(releaseJson.toString())
    }

    internal fun parseBuildMetadata(rawMetadataJson: String): AppReleaseBuildMetadata? {
        val metadataObject = runCatching {
            releaseJson.parseToJsonElement(rawMetadataJson).jsonObject
        }.getOrNull() ?: return null

        val artifacts = metadataObject["artifacts"]
            ?.jsonArray
            ?.mapNotNull { element ->
                val artifact = element.jsonObject
                val name = artifact["name"]?.jsonPrimitive?.content.orEmpty().trim()
                val sha256 = artifact["sha256"]?.jsonPrimitive?.content.orEmpty().trim()
                if (name.isBlank() || sha256.isBlank()) return@mapNotNull null
                AppReleaseBuildArtifact(
                    name = name,
                    sha256 = sha256,
                    sizeBytes = artifact["sizeBytes"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                )
            }
            .orEmpty()

        return AppReleaseBuildMetadata(
            schemaVersion = metadataObject["schemaVersion"]?.jsonPrimitive?.content?.toIntOrNull() ?: 1,
            appId = metadataObject["appId"]?.jsonPrimitive?.content.orEmpty(),
            versionName = metadataObject["versionName"]?.jsonPrimitive?.content.orEmpty(),
            versionCode = metadataObject["versionCode"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0,
            gitCommitSha = metadataObject["gitCommitSha"]?.jsonPrimitive?.content.orEmpty(),
            gitRef = metadataObject["gitRef"]?.jsonPrimitive?.content.orEmpty(),
            workflowRunId = metadataObject["workflowRunId"]?.jsonPrimitive?.content.orEmpty(),
            workflowRunUrl = metadataObject["workflowRunUrl"]?.jsonPrimitive?.content.orEmpty(),
            releaseTag = metadataObject["releaseTag"]?.jsonPrimitive?.content.orEmpty(),
            generatedAt = metadataObject["generatedAt"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() },
            artifacts = artifacts
        )
    }

    internal fun parseVerificationMetadata(rawMetadataJson: String): AppReleaseVerificationMetadata? {
        val metadataObject = runCatching {
            releaseJson.parseToJsonElement(rawMetadataJson).jsonObject
        }.getOrNull() ?: return null

        val attestationUrl = metadataObject["attestationUrl"]
            ?.jsonPrimitive
            ?.content
            .orEmpty()
            .trim()
        if (attestationUrl.isBlank()) return null

        return AppReleaseVerificationMetadata(
            attestationUrl = attestationUrl,
            bundleFileName = metadataObject["bundleFileName"]
                ?.jsonPrimitive
                ?.content
                .orEmpty()
                .trim(),
            predicateType = metadataObject["predicateType"]
                ?.jsonPrimitive
                ?.content
                .orEmpty()
                .trim()
        )
    }
}
