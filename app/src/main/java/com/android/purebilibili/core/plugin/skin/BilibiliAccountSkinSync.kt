package com.android.purebilibili.core.plugin.skin

import com.android.purebilibili.core.network.AppSignUtils
import com.android.purebilibili.core.network.NetworkModule
import com.android.purebilibili.core.store.TokenManager
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request

private const val BILIBILI_APP_RESOURCE_SHOW_SKIN_URL =
    "https://app.bilibili.com/x/resource/show/skin"
private const val BILIBILI_WEB_EQUIP_LOAD_SKIN_URL =
    "https://api.bilibili.com/x/garb/user/equip/load"

/**
 * Syncs the currently logged-in Bilibili account's equipped official/VIP skin
 * using the user's own session credentials, converting it into a local `.bpskin` package.
 */
object BilibiliAccountSkinSync {
    private val json = Json { ignoreUnknownKeys = true }

    fun isAccountLoggedIn(): Boolean {
        return !TokenManager.sessDataCache.isNullOrBlank() && (TokenManager.midCache ?: 0L) > 0L
    }

    fun isAccountVip(): Boolean {
        return TokenManager.isVipCache
    }

    internal fun buildAppSkinRequestParams(
        accessToken: String,
        accessTokenPlatform: String,
        timestampSec: Long = AppSignUtils.getTimestamp(),
    ): Map<String, String> {
        val params = mapOf(
            "access_key" to accessToken,
            "build" to "8430300",
            "mobi_app" to "android",
            "platform" to "android",
            "ts" to timestampSec.toString(),
        )
        return when (accessTokenPlatform) {
            TokenManager.ACCESS_TOKEN_PLATFORM_TV -> AppSignUtils.signForTvApi(params)
            TokenManager.ACCESS_TOKEN_PLATFORM_ANDROID -> AppSignUtils.signForAndroidEncodedApi(params)
            else -> AppSignUtils.signForAndroidHdLogin(params)
        }
    }

    internal fun buildWebEquipSkinFormParams(csrf: String?): Map<String, String> {
        val normalizedCsrf = csrf?.trim().orEmpty()
        if (normalizedCsrf.isEmpty()) {
            throw IllegalStateException("登录态缺少 CSRF 校验凭证，请重新登录 B 站账号后再试")
        }
        return linkedMapOf(
            "part" to "skin",
            "csrf" to normalizedCsrf,
        )
    }

    fun fetchEquippedAccountSkin(
        remotePackageFetcher: (String) -> ByteArray,
    ): Result<UiSkinImportPackage> = runCatching {
        if (!isAccountLoggedIn()) {
            throw IllegalStateException("请先登录 B 站账号后再同步账号装扮")
        }
        val normalizedThemeJsonBytes = fetchEquippedSkinPayloadJsonBytes()
        UiSkinImportPackageResolver.resolve(
            inputBytes = normalizedThemeJsonBytes,
            remotePackageFetcher = remotePackageFetcher,
        ).getOrThrow()
    }

    private fun fetchEquippedSkinPayloadJsonBytes(): ByteArray {
        val accessToken = TokenManager.accessTokenCache?.takeIf { it.isNotBlank() }
        var appError: Throwable? = null
        if (accessToken != null) {
            val appAttempt = runCatching {
                val signedParams = buildAppSkinRequestParams(
                    accessToken = accessToken,
                    accessTokenPlatform = TokenManager.accessTokenPlatformCache,
                )
                val urlBuilder = BILIBILI_APP_RESOURCE_SHOW_SKIN_URL.toHttpUrl().newBuilder()
                signedParams.forEach { (key, value) -> urlBuilder.addQueryParameter(key, value) }
                val request = Request.Builder()
                    .url(urlBuilder.build())
                    .header("User-Agent", "Mozilla/5.0 BiliDroid/8.43.0 (bbcallen@gmail.com)")
                    .build()
                val responseBody = NetworkModule.okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException("同步账号装扮失败：HTTP ${response.code}")
                    }
                    response.body.string()
                }
                extractEquippedSkinJsonBytes(responseBody).getOrThrow()
            }
            if (appAttempt.isSuccess) return appAttempt.getOrThrow()
            appError = appAttempt.exceptionOrNull()
        }

        val webAttempt = runCatching {
            val formParams = buildWebEquipSkinFormParams(TokenManager.csrfCache)
            val bodyBuilder = FormBody.Builder()
            formParams.forEach { (key, value) -> bodyBuilder.add(key, value) }
            val request = Request.Builder()
                .url(BILIBILI_WEB_EQUIP_LOAD_SKIN_URL)
                .post(bodyBuilder.build())
                .header("User-Agent", "Mozilla/5.0 BiliPai")
                .header("Referer", "https://www.bilibili.com/")
                .header("Origin", "https://www.bilibili.com")
                .build()
            val responseBody = NetworkModule.okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("同步账号装扮失败：HTTP ${response.code}")
                }
                response.body.string()
            }
            extractEquippedSkinJsonBytes(responseBody).getOrThrow()
        }
        if (webAttempt.isSuccess) return webAttempt.getOrThrow()
        throw webAttempt.exceptionOrNull()
            ?: appError
            ?: IllegalStateException("无法获取当前账号装扮")
    }

    /**
     * Pure parser for `/x/resource/show/skin` (`data.user_equip`) and
     * `/x/garb/user/equip/load` (`data.item` / `data`) response payloads.
     * Extracts the equipped skin JSON object so `UiSkinImportPackageResolver` can convert it.
     */
    fun extractEquippedSkinJsonBytes(rawResponseJson: String): Result<ByteArray> = runCatching {
        val root = json.parseToJsonElement(rawResponseJson).jsonObject
        val code = root["code"]?.jsonPrimitive?.intOrNull ?: -1
        if (code != 0) {
            val message = root["message"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: "接口返回错误 ($code)"
            throw IllegalStateException("无法获取当前账号装扮：$message")
        }
        val data = root["data"] as? JsonObject
            ?: throw IllegalStateException("当前账号未装备 B 站主题装扮")
        val itemObj = (data["user_equip"] as? JsonObject)
            ?: (data["item"] as? JsonObject)
            ?: data
        val hasProps = (itemObj["properties"] as? JsonObject)?.isNotEmpty() == true ||
            (itemObj["data"] as? JsonObject)?.isNotEmpty() == true
        val hasSuit = (itemObj["suit_items"] as? JsonObject)?.isNotEmpty() == true
        val hasPackageUrl = !itemObj["package_url"]?.jsonPrimitive?.contentOrNull.isNullOrBlank()
        val numericId = itemObj["item_id"]?.jsonPrimitive?.longOrNull
            ?: itemObj["id"]?.jsonPrimitive?.longOrNull
            ?: 0L
        if (!hasProps && !hasSuit && !hasPackageUrl && numericId <= 0L) {
            throw IllegalStateException("当前账号未装备可同步的主题皮肤（可在 B 站装扮中心装备大会员/已购皮肤后再同步）")
        }
        itemObj.toString().encodeToByteArray()
    }
}
