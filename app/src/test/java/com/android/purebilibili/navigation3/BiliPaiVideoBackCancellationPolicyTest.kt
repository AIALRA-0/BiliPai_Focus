package com.android.purebilibili.navigation3

import java.io.File
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BiliPaiVideoBackCancellationPolicyTest {
    @Test
    fun onlyCancelledNestedVideoBackRecoversTheCurrentPlayer() {
        val currentVideo = BiliPaiNavKey.VideoDetail("BVchild")
        val parentVideo = BiliPaiNavKey.VideoDetail("BVparent")

        assertTrue(
            shouldRecoverVideoPlayerAfterBackCancellation(
                currentKey = currentVideo,
                targetKey = parentVideo,
            ),
        )
        val host = File("src/main/java/com/android/purebilibili/navigation3/BiliPaiNavDisplayHost.kt").readText()
        val cancel = host.substringAfter("onBackCancelled = {").substringBefore("transition = globalTransition")
        assertTrue(cancel.contains("onCancelVideoCardGesture()"))
        assertFalse(host.substringBefore("onBackCancelled = {").contains("onCancelVideoCardGesture()"))
        assertFalse(host.substringAfter("transition = globalTransition").contains("onCancelVideoCardGesture()"))
        assertFalse(
            shouldRecoverVideoPlayerAfterBackCancellation(
                currentKey = currentVideo,
                targetKey = BiliPaiNavKey.Home,
            ),
        )
    }
}
