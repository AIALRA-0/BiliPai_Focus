package com.android.purebilibili.feature.video.viewmodel

import androidx.media3.common.Player
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlaybackStallRecoveryPolicyTest {
    @Test
    fun clearingTheSessionDuringAutomaticReloadDoesNotStartAnotherRetryCycle() {
        val key = "BV1:42"
        assertTrue(keepSourceRefreshAttempt(true, key, "BV1", 42))
        assertFalse(keepSourceRefreshAttempt(false, key, "BV1", 42))
        assertFalse(keepSourceRefreshAttempt(true, key, "BV1", 43))
        assertFalse(keepSourceRefreshAttempt(true, key, "BV2", 42))
        assertFalse(keepSourceRefreshAttempt(true, "", "BV1", 42))
        val afterRefresh = resolvePlaybackStallRecoveryDecision(
            Player.STATE_READY, true, false, 0, 0, 1, setOf(0), false,
            playbackSourceRefreshAttempted = keepSourceRefreshAttempt(true, key, "BV1", 42),
        )
        assertTrue(afterRefresh.shouldReportFailure)
        assertFalse(afterRefresh.shouldRefreshPlayUrl)
    }

    @Test
    fun audioModeDoesNotWaitForVideoFramesAndStillRecoversFromStarvation() {
        assertFalse(shouldSchedulePlaybackStallRecovery(Player.STATE_READY, true, false, audioOnly = true))
        assertTrue(shouldSchedulePlaybackStallRecovery(Player.STATE_BUFFERING, true, false, audioOnly = true))
        assertFalse(shouldSchedulePlaybackStallRecovery(Player.STATE_BUFFERING, false, false, audioOnly = true))
        assertTrue(shouldSchedulePlaybackStallRecovery(Player.STATE_READY, true, false, audioOnly = false))
    }


    @Test
    fun `startup and stalled CDN recovery wait ten seconds while rewritten URL timeout stays short`() {
        assertEquals(10_000L, resolvePlaybackStallRecoveryTimeoutMs(firstFrameRendered = false))
        assertEquals(10_000L, resolvePlaybackStallRecoveryTimeoutMs(firstFrameRendered = true))
        assertEquals(2_500L, PLAYBACK_CDN_FIRST_FRAME_FALLBACK_TIMEOUT_MS)
    }

    @Test
    fun `stalled playback switches to the next untried CDN`() {
        val decision = resolvePlaybackStallRecoveryDecision(
            playbackState = Player.STATE_BUFFERING,
            playWhenReady = true,
            firstFrameRendered = true,
            forwardBufferDurationMs = 0L,
            currentCdnIndex = 0,
            cdnCandidateCount = 3,
            attemptedCdnIndexes = setOf(0),
            usesAdaptivePlayback = false,
        )

        assertEquals(1, decision.nextCdnIndex)
        assertFalse(decision.shouldRefreshPlayUrl)
        assertFalse(decision.shouldReportFailure)
    }

    @Test
    fun `each CDN candidate is selected at most once`() {
        val decision = resolvePlaybackStallRecoveryDecision(
            playbackState = Player.STATE_BUFFERING,
            playWhenReady = true,
            firstFrameRendered = true,
            forwardBufferDurationMs = 0L,
            currentCdnIndex = 1,
            cdnCandidateCount = 3,
            attemptedCdnIndexes = setOf(0, 1),
            usesAdaptivePlayback = false,
        )

        assertEquals(2, decision.nextCdnIndex)
        val exhausted = resolvePlaybackStallRecoveryDecision(
            playbackState = Player.STATE_BUFFERING,
            playWhenReady = true,
            firstFrameRendered = true,
            forwardBufferDurationMs = 0L,
            currentCdnIndex = 2,
            cdnCandidateCount = 3,
            attemptedCdnIndexes = setOf(0, 1, 2),
            usesAdaptivePlayback = false,
            playbackSourceRefreshAttempted = true,
        )

        assertTrue(exhausted.shouldReportFailure)
        assertFalse(exhausted.shouldSwitchCdn)
        assertFalse(exhausted.shouldRefreshPlayUrl)
    }

    @Test
    fun `ready without a first frame starts recovery only while playback is requested`() {
        assertTrue(
            shouldSchedulePlaybackStallRecovery(
                playbackState = Player.STATE_READY,
                playWhenReady = true,
                firstFrameRendered = false,
            )
        )
        assertFalse(
            shouldSchedulePlaybackStallRecovery(
                playbackState = Player.STATE_READY,
                playWhenReady = false,
                firstFrameRendered = false,
            )
        )
        assertFalse(
            shouldSchedulePlaybackStallRecovery(
                playbackState = Player.STATE_READY,
                playWhenReady = true,
                firstFrameRendered = true,
            )
        )
    }

    @Test
    fun `startup refreshes play URL once then tries refreshed routes before reporting failure`() {
        val first = resolvePlaybackStallRecoveryDecision(
            playbackState = Player.STATE_READY,
            playWhenReady = true,
            firstFrameRendered = false,
            forwardBufferDurationMs = 0L,
            currentCdnIndex = 0,
            cdnCandidateCount = 1,
            attemptedCdnIndexes = setOf(0),
            usesAdaptivePlayback = false,
        )
        val second = resolvePlaybackStallRecoveryDecision(
            playbackState = Player.STATE_READY,
            playWhenReady = true,
            firstFrameRendered = false,
            forwardBufferDurationMs = 0L,
            currentCdnIndex = 0,
            cdnCandidateCount = 2,
            attemptedCdnIndexes = setOf(0),
            usesAdaptivePlayback = false,
            playbackSourceRefreshAttempted = true,
        )
        val exhausted = resolvePlaybackStallRecoveryDecision(
            playbackState = Player.STATE_READY,
            playWhenReady = true,
            firstFrameRendered = false,
            forwardBufferDurationMs = 0L,
            currentCdnIndex = 1,
            cdnCandidateCount = 2,
            attemptedCdnIndexes = setOf(0, 1),
            usesAdaptivePlayback = false,
            playbackSourceRefreshAttempted = true,
        )

        assertTrue(first.shouldRefreshPlayUrl)
        assertFalse(first.shouldReportFailure)
        assertEquals(1, second.nextCdnIndex)
        assertFalse(second.shouldRefreshPlayUrl)
        assertFalse(second.shouldReportFailure)
        assertTrue(exhausted.shouldReportFailure)
        assertFalse(exhausted.shouldRefreshPlayUrl)
    }

    @Test
    fun `pause end and inactive states do not trigger recovery`() {
        fun decision(state: Int, playWhenReady: Boolean) = resolvePlaybackStallRecoveryDecision(
            playbackState = state,
            playWhenReady = playWhenReady,
            firstFrameRendered = false,
            forwardBufferDurationMs = 0L,
            currentCdnIndex = 0,
            cdnCandidateCount = 2,
            attemptedCdnIndexes = setOf(0),
            usesAdaptivePlayback = false,
        )

        assertFalse(decision(Player.STATE_BUFFERING, false).shouldRefreshPlayUrl)
        assertFalse(decision(Player.STATE_IDLE, true).shouldRefreshPlayUrl)
        assertFalse(decision(Player.STATE_ENDED, true).shouldRefreshPlayUrl)
    }

    @Test
    fun `adaptive playback keeps Media3 route switching but still bounds a sustained post-frame stall`() {
        val decision = resolvePlaybackStallRecoveryDecision(
            playbackState = Player.STATE_BUFFERING,
            playWhenReady = true,
            firstFrameRendered = true,
            forwardBufferDurationMs = 0L,
            currentCdnIndex = 0,
            cdnCandidateCount = 2,
            attemptedCdnIndexes = setOf(0),
            usesAdaptivePlayback = true,
        )

        assertFalse(decision.shouldSwitchCdn)
        assertTrue(decision.shouldRefreshPlayUrl)
    }
}
