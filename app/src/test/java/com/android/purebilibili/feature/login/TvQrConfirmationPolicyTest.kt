package com.android.purebilibili.feature.login

import com.android.purebilibili.core.network.FORCE_COOKIE_HEADER
import com.android.purebilibili.core.network.PassportApi
import com.android.purebilibili.core.network.applyForcedCookieHeader
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.http.FieldMap
import retrofit2.http.FormUrlEncoded
import retrofit2.http.Header
import retrofit2.http.POST

class TvQrConfirmationPolicyTest {
    @Test
    fun usesCurrentAccountAndPreservesEncodedSession() {
        assertEquals(
            "SESSDATA=session%2Cvalue; bili_jct=csrf; DedeUserID=42",
            buildTvQrConfirmationCookie("session%2Cvalue", "csrf", 42L)
        )
    }

    @Test
    fun missingMidIsOmittedUntilServerValidation() {
        assertEquals("SESSDATA=session; bili_jct=csrf", buildTvQrConfirmationCookie("session", "csrf", null))
    }

    @Test
    fun buvid3CookieIsAppendedWhenAvailable() {
        assertEquals(
            "SESSDATA=session; bili_jct=csrf; DedeUserID=42; buvid3=buvid-value",
            buildTvQrConfirmationCookie("session", "csrf", 42L, "buvid-value")
        )
        assertEquals(
            "SESSDATA=session; bili_jct=csrf",
            buildTvQrConfirmationCookie("session", "csrf", null, "")
        )
    }

    @Test
    fun missingOrInjectedCredentialsAreRejected() {
        listOf("", " ", "session; DedeUserID=7", "session\r\nX-Test: value", "v1:bad token").forEach {
            assertThrows(IllegalArgumentException::class.java) { buildTvQrConfirmationCookie(it, "csrf", 42L) }
        }
        assertThrows(IllegalArgumentException::class.java) { buildTvQrConfirmationCookie("session", "", 42L) }
    }

    @Test
    fun forcedCookieHelperReplacesJarCookieAndConsumesInternalHeader() {
        val cookie = buildTvQrConfirmationCookie("current-session", "current-csrf", 42L)
        val applied = applyForcedCookieHeader(
            Request.Builder()
                .url("https://passport.bilibili.com/x/passport-tv-login/h5/qrcode/confirm")
                .header("Cookie", "DedeUserID=7; SESSDATA=old-session")
                .header(FORCE_COOKIE_HEADER, cookie)
                .build()
        )
        assertEquals(cookie, applied.header("Cookie"))
        assertNull(applied.header(FORCE_COOKIE_HEADER))
    }

    @Test
    fun confirmationApiUsesSignedFormAndBuvidHeader() {
        val method = PassportApi::class.java.methods.single { it.name == "confirmTvQrCode" }
        assertTrue(method.isAnnotationPresent(FormUrlEncoded::class.java))
        assertEquals(
            "https://passport.bilibili.com/x/passport-tv-login/h5/qrcode/confirm",
            method.getAnnotation(POST::class.java).value,
        )
        assertTrue(method.parameterAnnotations[0].filterIsInstance<FieldMap>().isNotEmpty())
        assertTrue(method.parameterAnnotations[1].filterIsInstance<Header>().any { it.value == "Buvid" })
        assertTrue(method.parameterAnnotations.flatten().filterIsInstance<Header>().none {
            it.value == FORCE_COOKIE_HEADER
        })
    }
}
