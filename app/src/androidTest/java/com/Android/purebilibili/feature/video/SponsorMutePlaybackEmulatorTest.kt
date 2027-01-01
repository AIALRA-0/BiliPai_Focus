@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.android.purebilibili.feature.video

import android.content.Intent
import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.android.purebilibili.core.player.PlayerVolumeController
import com.android.purebilibili.data.model.response.SponsorActionType
import com.android.purebilibili.data.model.response.SponsorCategory
import com.android.purebilibili.data.model.response.SponsorSegment
import com.android.purebilibili.data.model.response.SponsorSegmentSource
import com.android.purebilibili.feature.download.OfflineSponsorPlayback
import com.android.purebilibili.feature.plugin.SponsorBlockConfig
import com.android.purebilibili.feature.plugin.SponsorBlockDataSourceMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SponsorMutePlaybackEmulatorTest {
    @Test
    fun temporaryMuteRestoresOriginalVolumeOnEndPageSwitchAndExitButHonorsUserMute() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val scenario = ActivityScenario.launch<PlayerParityTestActivity>(
            Intent(context, PlayerParityTestActivity::class.java),
        )
        val wasMuted = PlayerVolumeController.isMutedSync
        try {
            await(scenario) { it.player.isPlaying && it.player.duration > 0L }

            scenario.onActivity { activity ->
                val player = activity.player
                val playback = beginTemporaryMute(activity)

                runBlocking { playback.onPosition(activity, MUTE_END_MS) }

                assertEquals("Sponsor mute end did not restore the captured volume", ORIGINAL_VOLUME, player.volume, 0.0001f)
            }

            scenario.onActivity { activity ->
                val player = activity.player
                val playback = beginTemporaryMute(activity)
                val nextPageId = "1:"
                assertTrue("The page switch must change the media ID", player.currentMediaItem?.mediaId != nextPageId)

                // OfflineVideoPlayerScreen.prepareEpisode runs this cleanup before replacing the media item.
                playback.onMediaChanging(nextPageId)
                player.setMediaItem(
                    MediaItem.Builder()
                        .setUri("asset:///player_parity.mp4")
                        .setMediaId(nextPageId)
                        .build(),
                )
                player.prepare()
                player.play()

                assertEquals("Page switch did not restore the captured volume", ORIGINAL_VOLUME, player.volume, 0.0001f)
            }
            await(scenario) { it.player.isPlaying && it.player.currentMediaItem?.mediaId == "1:" }

            scenario.onActivity { activity ->
                val player = activity.player
                val playback = beginTemporaryMute(activity)

                playback.clear()

                assertEquals("Playback cleanup did not restore the captured volume", ORIGINAL_VOLUME, player.volume, 0.0001f)
            }

            scenario.onActivity { activity ->
                val player = activity.player
                val playback = beginTemporaryMute(activity)

                PlayerVolumeController.setMuted(true, player)
                assertTrue("The test did not set the user's explicit mute state", PlayerVolumeController.isMutedSync)
                runBlocking { playback.onPosition(activity, MUTE_END_MS) }

                assertEquals("Ending Sponsor mute overrode the user's mute", 0f, player.volume, 0f)
                assertTrue(PlayerVolumeController.isMutedSync)
            }
        } finally {
            try {
                scenario.onActivity { PlayerVolumeController.setMuted(wasMuted, it.player) }
            } finally {
                scenario.close()
            }
        }
    }

    private fun beginTemporaryMute(activity: PlayerParityTestActivity): OfflineSponsorPlayback {
        val player = activity.player
        assertTrue("The real ExoPlayer must be running before SponsorBlock evaluates a segment", player.isPlaying)
        PlayerVolumeController.setMuted(false, player)
        player.volume = ORIGINAL_VOLUME

        val playback = OfflineSponsorPlayback(player)
        playback.configure(
            taskId = checkNotNull(player.currentMediaItem).mediaId,
            config = SponsorBlockConfig(
                autoSkip = true,
                skipToastEnabled = false,
                dataSourceModeRaw = SponsorBlockDataSourceMode.LOCAL_ONLY.name,
            ),
            segments = listOf(
                SponsorSegment(
                    segment = listOf(0.1f, 1.2f),
                    UUID = "instrumentation-mute-segment",
                    category = SponsorCategory.SPONSOR,
                    actionType = SponsorActionType.MUTE,
                    source = SponsorSegmentSource.LOCAL_MANUAL,
                    videoDuration = 3f,
                ),
            ),
        )

        runBlocking { playback.onPosition(activity, MUTE_START_MS) }

        assertEquals("The real SponsorBlock session did not activate Mute", 0f, player.volume, 0f)
        return playback
    }

    private fun await(
        scenario: ActivityScenario<PlayerParityTestActivity>,
        predicate: (PlayerParityTestActivity) -> Boolean,
    ) {
        val deadline = SystemClock.elapsedRealtime() + 20_000L
        do {
            var ready = false
            scenario.onActivity { ready = predicate(it) }
            if (ready) return
            SystemClock.sleep(50L)
        } while (SystemClock.elapsedRealtime() < deadline)
        fail("The local ExoPlayer fixture did not start")
    }

    private companion object {
        const val ORIGINAL_VOLUME = 0.65f
        const val MUTE_START_MS = 250L
        const val MUTE_END_MS = 1_200L
    }
}
