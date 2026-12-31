package com.android.purebilibili.core.store

import android.content.Context
import com.android.purebilibili.core.store.SettingsManager.MiniPlayerMode
import com.android.purebilibili.core.store.SettingsManager.CACHE_KEY_LONG_PRESS_SPEED_HINT_ALPHA
import com.android.purebilibili.core.store.SettingsManager.CACHE_KEY_LONG_PRESS_SPEED_HINT_CLOSE_ENABLED
import com.android.purebilibili.core.store.SettingsManager.CACHE_KEY_LONG_PRESS_SPEED_HINT_HIDDEN
import com.android.purebilibili.core.store.SettingsManager.CACHE_KEY_LONG_PRESS_SPEED_HINT_SCALE
import com.android.purebilibili.core.store.SettingsManager.CACHE_KEY_LONG_PRESS_SPEED_HINT_STYLE
import com.android.purebilibili.core.store.SettingsManager.CACHE_KEY_LONG_PRESS_SPEED_LOCK_ENABLED
import com.android.purebilibili.core.store.SettingsManager.CACHE_KEY_LONG_PRESS_SPEED_LOCK_FEEDBACK_ENABLED
import com.android.purebilibili.core.store.SettingsManager.CACHE_KEY_LONG_PRESS_SPEED_LOCK_HINT_SHOWN
import com.android.purebilibili.core.store.SettingsManager.CACHE_KEY_LONG_PRESS_SPEED_SLIDE_HINT_SHOWN

/** 只复用已预热的偏好文件句柄。每次访问都取最新值，定时器等待期间修改设置也能生效。 */
internal class PlayerPreferenceReader(context: Context) {
    private val playback = context.getSharedPreferences("mini_player", Context.MODE_PRIVATE)
    private val gestures = context.getSharedPreferences(SettingsManager.LONG_PRESS_SPEED_LOCK_CACHE_PREFS, Context.MODE_PRIVATE)

    val exit: ResolvedPlaybackExitPreferences
        get() = resolveStoredPlaybackExitPreferences(
            rawMiniPlayerMode = if (playback.contains("mode")) playback.getInt("mode", MiniPlayerMode.OFF.value) else null,
            rawStopPlaybackOnExit = if (playback.contains("stop_playback_on_exit")) playback.getBoolean("stop_playback_on_exit", true) else null,
            rawBackgroundPlaybackEnabled = if (playback.contains("background_playback_enabled")) playback.getBoolean("background_playback_enabled", false) else null,
        )

    val longPressSpeedLockEnabled: Boolean
        get() = gestures.getBoolean(CACHE_KEY_LONG_PRESS_SPEED_LOCK_ENABLED, false)

    val longPressSpeedLockFeedbackEnabled: Boolean
        get() = gestures.getBoolean(CACHE_KEY_LONG_PRESS_SPEED_LOCK_FEEDBACK_ENABLED, true)

    val longPressSpeedLockHintShown: Boolean
        get() = gestures.getBoolean(CACHE_KEY_LONG_PRESS_SPEED_LOCK_HINT_SHOWN, false)

    val longPressSpeedSlideHintShown: Boolean
        get() = gestures.getBoolean(CACHE_KEY_LONG_PRESS_SPEED_SLIDE_HINT_SHOWN, false)

    val longPressSpeedHintCloseEnabled: Boolean
        get() = gestures.getBoolean(CACHE_KEY_LONG_PRESS_SPEED_HINT_CLOSE_ENABLED, false)

    val longPressSpeedHintHidden: Boolean
        get() = gestures.getBoolean(CACHE_KEY_LONG_PRESS_SPEED_HINT_HIDDEN, false)

    val longPressSpeedHintStyle: LongPressSpeedHintStyle
        get() = LongPressSpeedHintStyle.fromStorageValue(
            gestures
                .getString(CACHE_KEY_LONG_PRESS_SPEED_HINT_STYLE, null)
        )

    val longPressSpeedHintScale: Float
        get() = gestures.getFloat(CACHE_KEY_LONG_PRESS_SPEED_HINT_SCALE, LONG_PRESS_SPEED_HINT_DEFAULT_SCALE)
            .let(::normalizeLongPressSpeedHintScale)

    val longPressSpeedHintAlpha: Float
        get() = gestures.getFloat(CACHE_KEY_LONG_PRESS_SPEED_HINT_ALPHA, LONG_PRESS_SPEED_HINT_DEFAULT_ALPHA)
            .let(::normalizeLongPressSpeedHintAlpha)

    val audioFocusEnabled: Boolean
        get() = playback.getBoolean("audio_focus_enabled", true)

    val loudnessNormalizationEnabled: Boolean
        get() = playback.getBoolean("loudness_normalization_enabled", false)

    val sleepTimerFadeOutEnabled: Boolean
        get() = playback.getBoolean("sleep_timer_fade_out_enabled", true)

    val sleepTimerFadeDurationSec: Int
        get() {
            val raw = playback
                .getInt(
                    "sleep_timer_fade_duration_sec",
                    com.android.purebilibili.feature.audio.player.SLEEP_TIMER_FADE_DURATION_DEFAULT_SEC,
                )
            return com.android.purebilibili.feature.audio.player.normalizeSleepTimerFadeDurationSec(raw)
        }

    val audioSpectrumEnabled: Boolean
        get() = playback.getBoolean("audio_spectrum_enabled", false)

    val audioModeAutoPipEnabled: Boolean
        get() = playback.getBoolean("audio_mode_auto_pip_enabled", false)

    val audioNowPlayingBarEnabled: Boolean
        get() = playback.getBoolean("audio_now_playing_bar_enabled", true)
}
