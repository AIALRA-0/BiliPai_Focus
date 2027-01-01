@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.android.purebilibili.feature.video

import com.android.purebilibili.core.plugin.BuiltinPluginIds

import android.content.Intent
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.content.res.Configuration
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.espresso.Espresso.pressBack
import com.android.purebilibili.core.plugin.PluginStore
import com.android.purebilibili.core.plugin.PluginManager
import com.android.purebilibili.core.store.SettingsManager
import com.android.purebilibili.core.store.player.PlayerMenuConfiguration
import com.android.purebilibili.core.store.player.PlayerMenuStore
import com.android.purebilibili.core.theme.AppUiStyle
import com.android.purebilibili.plugin.sdk.Anime4KPreset
import com.android.purebilibili.plugin.sdk.VideoEnhancementAlgorithm
import com.android.purebilibili.feature.anime4k.decodeVideoEnhancementConfig
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** All decoding, seeking and item changes below use the bundled MP4, never network/account mocks. */
@RunWith(AndroidJUnit4::class)
class PlayerParityEmulatorTest {
    @get:Rule val rule = createEmptyComposeRule()
    private lateinit var scenario: ActivityScenario<PlayerParityTestActivity>
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private var originalEnhancement = "{}"
    private var originalSpeed = 1f
    private lateinit var originalFullscreenMenu: PlayerMenuConfiguration

    @Before
    fun launchLocalPlayer() {
        PluginManager.initialize(context)
        runBlocking {
            originalEnhancement = PluginStore.getConfigJson(context, BuiltinPluginIds.VIDEO_ENHANCEMENT) ?: "{}"
            originalSpeed = SettingsManager.getLastPlaybackSpeed(context).first()
            originalFullscreenMenu = PlayerMenuStore.FULLSCREEN.configuration(context).first()
            // 用默认菜单验证播放操作，结束后恢复这台设备之前保存的布局。
            PlayerMenuStore.FULLSCREEN.save(context, PlayerMenuConfiguration())
        }
        scenario = ActivityScenario.launch(Intent(context, PlayerParityTestActivity::class.java))
        awaitPlayer { it.player.playbackState == Player.STATE_READY && it.renderedFrames.get() > 0 && it.hasValidVideoSurface() }
    }

    @After
    fun releaseAndRestorePreferences() {
        if (::scenario.isInitialized) scenario.close()
        runBlocking {
            PluginStore.setConfigJson(context, BuiltinPluginIds.VIDEO_ENHANCEMENT, originalEnhancement)
            SettingsManager.setLastPlaybackSpeed(context, originalSpeed)
            PlayerMenuStore.FULLSCREEN.save(context, originalFullscreenMenu)
        }
    }

    @Test
    fun actualRotationRetainsDecoderAndFourModeControlGeometryAcrossGlass() {
        var originalPlayer: Player? = null
        scenario.onActivity { originalPlayer = it.player }
        val nativeByMode = mutableMapOf<Pair<Boolean, Boolean>, Map<String, Rect>>()
        val menuByMode = mutableMapOf<Pair<Boolean, Boolean>, Pair<List<String>, Rect>>()
        for (uiStyle in AppUiStyle.entries) {
        scenario.onActivity { it.uiStyle = uiStyle }
        for (landscape in listOf(false, true)) {
            scenario.onActivity { it.rotateToLandscape(landscape) }
            awaitPlayer { (it.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) == landscape }
            for (fullscreen in listOf(false, true)) {
                scenario.onActivity { it.fullscreen = fullscreen; it.glass = false }
                val frameBefore = AtomicSnapshot.frames(scenario)
                awaitPlayer { it.renderedFrames.get() > frameBefore + 1 && it.hasValidVideoSurface() }
                scenario.onActivity { assertSame("Rotation recreated the playback session", originalPlayer, it.player) }
                assertReferenceGate(fullscreen)
                val native = visibleControlBounds(fullscreen)
                val nativeViewport = rule.onNodeWithTag("parity_player_viewport").fetchSemanticsNode().boundsInRoot
                val nativeViewportIsLandscape = nativeViewport.width > nativeViewport.height
                assertOrderedAndContained(native)
                val expectedNative = nativeByMode.getOrPut(landscape to fullscreen) { native }
                assertNativeStyleGeometry(expectedNative, native)
                assertPlayPauseTouchChangesPlayback(atBottomEnd = false)
                scenario.onActivity { it.glass = true }
                val glass = visibleControlBounds(fullscreen)
                assertEquals("Glass changed the available controls", native.keys, glass.keys)
                assertMaterialTransitionGeometry(native, glass, fullscreen, nativeViewportIsLandscape)
                assertOrderedAndContained(glass)
                assertPlayPauseTouchChangesPlayback(atBottomEnd = true)
                // Menus retain the same reachable items, not a second glass-only presentation.
                var expectedMenu: Pair<List<String>, Rect>? = null
                for (material in listOf(false, true)) {
                    scenario.onActivity { it.glass = material }
                    rule.onNodeWithTag("player_speed_action").performClick()
                    val menuLabels = rule.onAllNodes(hasAnyAncestor(isPopup()), useUnmergedTree = true)
                        .fetchSemanticsNodes().flatMap { node ->
                            node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
                        }
                    val menu = menuLabels to rule.onNode(isPopup()).fetchSemanticsNode().boundsInRoot
                    val styleIndependentMenu = menuByMode.getOrPut(landscape to fullscreen) { menu }
                    assertEquals("Native style changed the menu contents or bounds", styleIndependentMenu, menu)
                    if (expectedMenu == null) expectedMenu = menu
                    else assertEquals("Glass changed the menu contents or bounds", expectedMenu, menu)
                    rule.onNodeWithText("1.5X").performScrollTo().assertIsDisplayed().performClick()
                    awaitPlayer { it.player.playbackParameters.speed == 1.5f }
                    scenario.onActivity { it.player.setPlaybackSpeed(1f) }
                }
            }
        }
        }
    }

    @Test
    fun fourModeMenusChangeActualPlayerTracksSeekItemSurfaceAndPersistedEnhancement() {
        for (landscape in listOf(false, true)) {
            scenario.onActivity { it.rotateToLandscape(landscape) }
            awaitPlayer { (it.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) == landscape }
            for (fullscreen in listOf(false, true)) {
                scenario.onActivity {
                    it.fullscreen = fullscreen
                    it.glass = fullscreen
                    it.player.setPlaybackSpeed(1f)
                    it.player.play()
                }
                rule.onNodeWithTag("player_speed_action").performClick()
                rule.onNodeWithText("1.5X").performScrollTo().performClick()
                awaitPlayer { it.player.playbackParameters.speed == 1.5f }
                rule.waitUntil(10_000) {
                    runBlocking { SettingsManager.getLastPlaybackSpeed(context).first() == 1.5f }
                }

                if (rule.onAllNodesWithTag("player_ratio_action").fetchSemanticsNodes().isNotEmpty()) {
                    var chooseCrop = true
                    scenario.onActivity { chooseCrop = it.playerView.resizeMode != AspectRatioFrameLayout.RESIZE_MODE_ZOOM }
                    rule.onNodeWithTag("player_ratio_action").performClick()
                    rule.onNodeWithText(if (chooseCrop) "裁剪" else "自动").performScrollTo().performClick()
                    awaitPlayer {
                        it.playerView.resizeMode == if (chooseCrop) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                }

                rule.onNodeWithTag("player_subtitle_action").performClick()
                rule.onNodeWithText("关闭字幕").performScrollTo().performClick()
                awaitPlayer { it.player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT) }
                rule.onNodeWithTag("player_subtitle_action").performClick()
                rule.onNodeWithText("Local English subtitles").performScrollTo().performClick()
                awaitPlayer { it.subtitleSelected && it.subtitleCue.contains("Local subtitle fixture") }

                var targetPage = 0
                var currentLanguage = ""
                scenario.onActivity { targetPage = (it.selectedPage + 1) % 3; currentLanguage = it.audioLanguage }
                openEpisodeSelection()
                rule.onNodeWithText("Local episode ${targetPage + 1}", substring = true).performScrollTo().performClick()
                awaitPlayer { it.player.currentMediaItem?.mediaId == "$targetPage:$currentLanguage" && it.player.playbackState == Player.STATE_READY }
                scenario.onActivity {
                    assertEquals(targetPage, it.selectedPage)
                    assertEquals("Selecting an episode changed fullscreen mode", fullscreen, it.fullscreen)
                }

                val language = if (currentLanguage.isEmpty()) "en" else ""
                openTranslationSelection()
                // Bounded local streams exercise real replacement, not server translation.
                rule.onNodeWithText(if (language.isEmpty()) "关闭翻译" else "Local English stream").performScrollTo().performClick()
                awaitPlayer {
                    val expectedAsset = if (language.isEmpty()) "player_parity.mp4" else "player_parity_en.mp4"
                    it.player.currentMediaItem?.mediaId == "$targetPage:$language" &&
                        it.player.currentMediaItem?.localConfiguration?.uri?.lastPathSegment == expectedAsset &&
                        it.player.playbackState == Player.STATE_READY
                }

                rule.onNodeWithTag("player_play_pause").performClick()
                awaitPlayer { !it.player.playWhenReady }
                scenario.onActivity { it.player.seekTo(0) }
                openChapterSelection(fullscreen)
                rule.onNode(hasText("Local chapter", substring = true) and hasClickAction())
                    .performScrollTo().performClick()
                awaitPlayer { it.player.currentPosition in 950L..1100L }
                // 选中章节会先定位，再播放面板退场动画。等触摸焦点回到播放器窗口后再点进度条。
                rule.waitUntil(5_000) {
                    rule.onAllNodes(isPopup()).fetchSemanticsNodes().isEmpty()
                }
                awaitPlayer { it.hasWindowFocus() }
                var progressSeekTargetMs = 0L
                scenario.onActivity {
                    assertFalse("Selecting a chapter resumed playback", it.player.playWhenReady)
                    assertTrue("The local player must expose a seekable duration", it.player.duration > 0L)
                    progressSeekTargetMs = (it.player.duration * 0.6f).toLong()
                }
                tapProgressTrack(0.6f)
                awaitPlayer { kotlin.math.abs(it.player.currentPosition - progressSeekTargetMs) <= 250L }

                val preset = if (fullscreen) Anime4KPreset.QUALITY else Anime4KPreset.FAST
                scenario.onActivity {
                    it.enhancement.setPreset(if (preset == Anime4KPreset.FAST) Anime4KPreset.QUALITY else Anime4KPreset.FAST)
                    it.enhancement.setAlgorithm(VideoEnhancementAlgorithm.FSR_1_0)
                    it.enhancement.setRememberAcrossVideos(true, currentVideoEnabled = true)
                }
                awaitPlayer {
                    it.enhancement.configState.value.algorithm == VideoEnhancementAlgorithm.FSR_1_0 &&
                        it.enhancement.configState.value.preset != preset &&
                        it.enhancement.configState.value.rememberedEnabled
                }
                val portrait = isSimplifiedPortrait(fullscreen)
                rule.onNode(hasContentDescription("更多", substring = true)).performClick()
                if (portrait) {
                    rule.onNodeWithText("播放器设置").performScrollTo().performClick()
                } else if (fullscreen) {
                    rule.onNodeWithText("播放设置").performScrollTo().performClick()
                }
                val enhancement = context.getString(com.android.purebilibili.R.string.w9v_entry_enhancement)
                scrollToFullscreenSettingsItem(enhancement)
                rule.onNodeWithText(enhancement).performClick()
                val anime4k = context.getString(com.android.purebilibili.R.string.w10v_anime4k_label)
                rule.onNodeWithText(anime4k).performScrollTo().performClick()
                val option = com.android.purebilibili.feature.anime4k.resolveAnime4KPresetLabel(preset)
                rule.onNodeWithText(option).performScrollTo().performClick()
                awaitPlayer {
                    it.enhancement.configState.value.algorithm == VideoEnhancementAlgorithm.ANIME4K &&
                        it.enhancement.configState.value.preset == preset &&
                        it.enhancement.configState.value.rememberedEnabled
                }
                rule.waitUntil(10_000) {
                    runBlocking {
                        val json = PluginStore.getConfigJson(context, BuiltinPluginIds.VIDEO_ENHANCEMENT) ?: return@runBlocking false
                        val stored = decodeVideoEnhancementConfig(json)
                        stored.algorithm == VideoEnhancementAlgorithm.ANIME4K &&
                            stored.preset == preset && stored.rememberedEnabled
                    }
                }
                pressBack()
                rule.waitUntil(5_000) { rule.onAllNodesWithText(anime4k).fetchSemanticsNodes().isEmpty() }
                // The persisted configuration is verified; device-specific shader output is not.
                scenario.onActivity { it.player.play() }
                val before = AtomicSnapshot.frames(scenario)
                awaitPlayer { it.renderedFrames.get() > before + 1 && it.hasValidVideoSurface() }
            }
        }
    }

    @Test
    fun inlineSubtitlesRemainReachableAcrossOrientationsAndMaterials() {
        for (style in AppUiStyle.entries) {
            scenario.onActivity { it.uiStyle = style; it.fullscreen = false }
            for (landscape in listOf(false, true)) {
                scenario.onActivity { it.rotateToLandscape(landscape) }
                awaitPlayer { (it.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) == landscape }
                for (glass in listOf(false, true)) {
                    scenario.onActivity { it.glass = glass }
                    rule.onNodeWithTag("player_subtitle_action").assertIsDisplayed().performClick()
                    rule.onNodeWithText("关闭字幕").performScrollTo().performClick()
                    awaitPlayer { C.TRACK_TYPE_TEXT in it.player.trackSelectionParameters.disabledTrackTypes }
                    rule.onNodeWithTag("player_subtitle_action").performClick()
                    rule.onNodeWithText("Local English subtitles").performScrollTo().performClick()
                    awaitPlayer { it.subtitleSelected && it.subtitleCue.contains("Local subtitle fixture") }
                    scenario.onActivity { assertFalse(it.fullscreen) }
                }
            }
        }
    }

    @Test
    fun fullscreenMoreSettingsOpensSubpagesAndStandaloneDialogs() {
        for (style in AppUiStyle.entries) {
            scenario.onActivity { it.uiStyle = style; it.fullscreen = true }
            for (landscape in listOf(false, true)) {
                scenario.onActivity { it.rotateToLandscape(landscape) }
                awaitPlayer { (it.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) == landscape }
                for (glass in listOf(false, true)) {
                    scenario.onActivity { it.glass = glass }
                    fun openSettings() {
                        rule.onNode(hasContentDescription("更多", substring = true)).performClick()
                        rule.onNodeWithText(if (landscape) "播放设置" else "播放器设置")
                            .performScrollTo().performClick()
                    }
                    fun openMainSettings() {
                        openSettings()
                        if (landscape) rule.onNodeWithText("返回").performClick()
                    }
                    openSettings()
                    rule.onNodeWithText("画面变换").performScrollTo().performClick()
                    rule.onNodeWithText("左右翻转").assertIsDisplayed()
                    rule.onNodeWithText("返回").performClick()
                    rule.onNodeWithText("首选编码格式").performScrollTo().performClick()
                    rule.onNodeWithText("AVC", substring = true).assertIsDisplayed()
                    rule.onNodeWithText("返回").performClick()
                    if (landscape) rule.onNodeWithText("返回").performClick()
                    rule.onNodeWithText("定时关闭").performScrollTo().performClick()
                    rule.onNodeWithText("返回").assertIsDisplayed().performClick()
                    scrollToFullscreenSettingsItem("字幕设置")
                    rule.onNodeWithText("字幕设置").performClick()
                    rule.onNodeWithText("字幕样式").assertIsDisplayed()
                    pressBack()
                    rule.waitUntil(5_000) { rule.onAllNodesWithText("字幕样式").fetchSemanticsNodes().isEmpty() }
                    openMainSettings()
                    scrollToFullscreenSettingsItem("播放地址")
                    rule.onNodeWithText("播放地址").performClick()
                    rule.onNodeWithText("编辑播放地址").assertIsDisplayed()
                    rule.onNodeWithText("取消").performClick()
                    openMainSettings()
                    scrollToFullscreenSettingsItem("播放信息")
                    rule.onNodeWithText("播放信息").performClick()
                    rule.onNodeWithText("播放信息").assertIsDisplayed()
                    rule.onNodeWithText("确定").performClick()
                }
            }
        }
    }

    @Test
    fun inlineEpisodeSelectionChangesMediaIdentityWithoutEnteringFullscreen() {
        scenario.onActivity { it.rotateToLandscape(false); it.fullscreen = false }
        awaitPlayer { it.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT }
        openEpisodeSelection()
        rule.onNodeWithText("Local episode 3", substring = true).performScrollTo().performClick()
        awaitPlayer { it.player.currentMediaItem?.mediaId == "2:" && it.player.playbackState == Player.STATE_READY }
        scenario.onActivity { assertFalse(it.fullscreen) }
    }

    private fun assertReferenceGate(fullscreen: Boolean) {
        val viewport = rule.onNodeWithTag("parity_player_viewport").fetchSemanticsNode().boundsInRoot
        val viewportIsLandscape = viewport.width > viewport.height
        var screenWidthDp = 0
        var configurationIsPortrait = false
        scenario.onActivity {
            screenWidthDp = it.resources.configuration.screenWidthDp
            configurationIsPortrait = it.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
        }
        val simplifiedPortrait = if (fullscreen) !viewportIsLandscape else configurationIsPortrait
        val showExtendedOptions = fullscreen || screenWidthDp >= 500
        val ratioExpected = !simplifiedPortrait && showExtendedOptions
        if (ratioExpected) rule.onNodeWithTag("player_ratio_action").assertExists()
        else rule.onNodeWithTag("player_ratio_action").assertDoesNotExist()

        // The local parity activity supplies no custom fullscreen menu configuration, so its
        // quality action remains in the control row (inline quality is always present).
        rule.onNodeWithTag("player_quality_action").assertExists()
        rule.onAllNodesWithTag("player_play_pause").assertCountEquals(1)
        rule.onNodeWithTag("player_more_actions").assertDoesNotExist()
        rule.onNodeWithTag("player_danmaku_toggle").assertDoesNotExist()
        rule.onNodeWithTag("player_enhancement_action").assertDoesNotExist()
    }

    private fun openEpisodeSelection() {
        if (rule.onAllNodesWithTag("player_episode_action").fetchSemanticsNodes().isNotEmpty()) {
            rule.onNodeWithTag("player_episode_action").performClick()
        } else {
            rule.onNode(hasContentDescription("更多", substring = true)).performClick()
            rule.onNodeWithText("选集").performScrollTo().performClick()
        }
    }

    private fun tapProgressTrack(fraction: Float) {
        // 平板的竖屏窗口可能居中显示。以播放器窗口为原点分发完整触摸事件，避免误触外屏。
        val bounds = rule.onNodeWithTag("player_progress_seek_area").assertIsDisplayed()
            .fetchSemanticsNode().boundsInWindow
        val x = bounds.left + bounds.width * fraction
        // 进度轨道高 14dp，底边和章节共用的触摸区对齐。
        val y = bounds.bottom - 7f * rule.density.density
        scenario.onActivity { activity ->
            val window = activity.window.decorView
            assertTrue("Progress point lies outside player window: $bounds", x in 0f..window.width.toFloat() && y in 0f..window.height.toFloat())
            val downTime = SystemClock.uptimeMillis()
            for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                val event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0)
                event.source = InputDevice.SOURCE_TOUCHSCREEN
                try {
                    assertTrue("Progress touch was not handled: $action at $bounds", window.dispatchTouchEvent(event))
                } finally {
                    event.recycle()
                }
            }
        }
    }

    private fun openChapterSelection(fullscreen: Boolean) {
        val chapterActions = rule.onAllNodesWithTag("player_chapter_action")
        if (isSimplifiedPortrait(fullscreen)) {
            assertTrue(chapterActions.fetchSemanticsNodes().indices.none { chapterActions[it].isDisplayed() })
            // 精简竖屏把章节入口放在“更多”菜单中。
            rule.onNode(hasContentDescription("更多", substring = true)).performClick()
            val chapterTitle = context.getString(com.android.purebilibili.R.string.w9v_chapters_title)
            rule.onNodeWithText(chapterTitle).performScrollTo().performClick()
        } else {
            rule.onNodeWithTag("player_chapter_action").assertIsDisplayed().performClick()
        }
    }

    private fun isSimplifiedPortrait(fullscreen: Boolean): Boolean {
        val viewport = rule.onNodeWithTag("parity_player_viewport").fetchSemanticsNode().boundsInRoot
        val viewportIsLandscape = viewport.width > viewport.height
        var configurationIsPortrait = false
        scenario.onActivity {
            configurationIsPortrait = it.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
        }
        return if (fullscreen) !viewportIsLandscape else configurationIsPortrait
    }

    private fun assertPlayPauseTouchChangesPlayback(atBottomEnd: Boolean) {
        scenario.onActivity { it.player.play() }
        awaitPlayer { it.player.playWhenReady }
        rule.onNodeWithTag("player_play_pause").performTouchInput {
            val fraction = if (atBottomEnd) 0.9f else 0.1f
            click(percentOffset(fraction, fraction))
        }
        awaitPlayer { !it.player.playWhenReady }
        scenario.onActivity { it.player.play() }
        awaitPlayer { it.player.playWhenReady }
    }

    private fun assertMaterialTransitionGeometry(
        native: Map<String, Rect>,
        glass: Map<String, Rect>,
        fullscreen: Boolean,
        viewportIsLandscape: Boolean,
    ) {
        val iconActions = setOf(
            "player_play_pause", "player_previous_episode", "player_next_episode",
            "player_chapter_action", "player_episode_action", "player_translation_action",
            "player_subtitle_action", "player_fullscreen_toggle",
        )
        val nativeSlotWidthDp = if (fullscreen && viewportIsLandscape) 42f else 35f
        val density = rule.density.density
        fun widthDp(rect: Rect) = rect.width / density
        fun heightDp(rect: Rect) = rect.height / density
        fun assertNearDp(label: String, expected: Float, actual: Float) {
            assertEquals(
                "$label (fullscreen=$fullscreen, viewportLandscape=$viewportIsLandscape, density=$density)",
                expected,
                actual,
                1f,
            )
        }

        native.forEach { (tag, nativeRect) ->
            val glassRect = glass.getValue(tag)
            if (tag in iconActions) {
                assertNearDp("$tag native width", nativeSlotWidthDp, widthDp(nativeRect))
                assertNearDp("$tag native height", 30f, heightDp(nativeRect))
                assertNearDp("$tag glass width", 34f, widthDp(glassRect))
                assertNearDp("$tag glass height", 34f, heightDp(glassRect))
            } else {
                // 文字按钮宽度由内容决定，切换材质时保持一致；玻璃行高为 34dp，原生行高为 30dp。
                assertNearDp("$tag native height", 30f, heightDp(nativeRect))
                assertNearDp("$tag glass height", 34f, heightDp(glassRect))
                assertNearDp("$tag text width across materials", widthDp(nativeRect), widthDp(glassRect))
            }
            assertNearDp(
                "$tag vertical center across materials",
                nativeRect.center.y / density,
                glassRect.center.y / density,
            )
        }
    }

    private fun assertNativeStyleGeometry(
        expected: Map<String, Rect>,
        actual: Map<String, Rect>,
    ) {
        assertEquals("Native styles changed the available controls", expected.keys, actual.keys)
        assertEquals("Native styles moved the play control", expected.getValue("player_play_pause"), actual.getValue("player_play_pause"))
        assertEquals(
            "Native styles moved the fullscreen control",
            expected.getValue("player_fullscreen_toggle"),
            actual.getValue("player_fullscreen_toggle"),
        )

        val iconActions = setOf(
            "player_previous_episode", "player_next_episode", "player_enhancement_action",
            "player_chapter_action", "player_episode_action", "player_translation_action", "player_subtitle_action",
        )
        val density = rule.density.density
        expected.forEach { (tag, expectedRect) ->
            val actualRect = actual.getValue(tag)
            assertEquals("Native styles moved $tag vertically", expectedRect.top, actualRect.top, 1f)
            assertEquals("Native styles changed $tag height", expectedRect.height, actualRect.height, 1f)
            val widthToleranceDp = if (tag in iconActions) 1f else 8f
            assertEquals(
                "Native styles changed $tag width beyond font-metric tolerance",
                expectedRect.width / density,
                actualRect.width / density,
                widthToleranceDp,
            )
        }
    }

    private fun scrollToFullscreenSettingsItem(label: String) {
        val settingsLists = rule.onAllNodes(hasScrollToIndexAction())
        val visibleSettingsListIndices = settingsLists.fetchSemanticsNodes().indices.filter {
            settingsLists[it].isDisplayed()
        }
        assertEquals("The settings panel must expose one visible lazy list", 1, visibleSettingsListIndices.size)
        settingsLists[visibleSettingsListIndices.single()].performScrollToNode(hasText(label))
        rule.onNodeWithText(label).assertIsDisplayed()
    }

    private fun visibleControlBounds(fullscreen: Boolean): Map<String, Rect> {
        val order = if (fullscreen) {
            listOf(
                "player_play_pause", "player_previous_episode", "player_next_episode", "player_enhancement_action",
                "player_chapter_action", "player_episode_action", "player_ratio_action", "player_translation_action",
                "player_subtitle_action", "player_speed_action", "player_quality_action", "player_fullscreen_toggle",
            )
        } else {
            // The inline bar places quality first in its tool group, before subtitle and speed.
            listOf(
                "player_play_pause", "player_previous_episode", "player_next_episode", "player_quality_action",
                "player_enhancement_action", "player_chapter_action", "player_episode_action", "player_ratio_action",
                "player_translation_action", "player_subtitle_action", "player_speed_action", "player_fullscreen_toggle",
            )
        }
        return order.filter { rule.onAllNodesWithTag(it).fetchSemanticsNodes().isNotEmpty() }
            .associateWith { rule.onNodeWithTag(it).assertIsDisplayed().fetchSemanticsNode().boundsInRoot }
    }

    private fun assertOrderedAndContained(bounds: Map<String, Rect>) {
        val viewport = rule.onNodeWithTag("parity_player_viewport").fetchSemanticsNode().boundsInRoot
        bounds.forEach { (tag, rect) ->
            assertTrue("$tag is clipped away", rect.width > 1f && rect.height > 1f)
            assertTrue("$tag escapes the surface", rect.left >= viewport.left - 1f && rect.right <= viewport.right + 1f && rect.top >= viewport.top - 1f && rect.bottom <= viewport.bottom + 1f)
            val measured = rule.onNodeWithTag(tag).fetchSemanticsNode().size
            assertEquals(
                "$tag is partially clipped instead of uniformly scaled",
                rect.width / measured.width, rect.height / measured.height, 0.05f,
            )
        }
        val orderedControls = bounds.entries.toList()
        orderedControls.zipWithNext().forEach { (left, right) ->
            assertTrue("${left.key} overlaps ${right.key}", left.value.right <= right.value.left + 1f)
        }
        orderedControls.forEachIndexed { index, first ->
            orderedControls.drop(index + 1).forEach { second ->
                val horizontalOverlap = first.value.left < second.value.right - 1f &&
                    second.value.left < first.value.right - 1f
                val verticalOverlap = first.value.top < second.value.bottom - 1f &&
                    second.value.top < first.value.bottom - 1f
                assertFalse("${first.key} overlaps ${second.key}", horizontalOverlap && verticalOverlap)
            }
        }
    }

    private fun openTranslationSelection() {
        if (rule.onAllNodesWithTag("player_translation_action").fetchSemanticsNodes().isNotEmpty()) {
            rule.onNodeWithTag("player_translation_action").performClick()
        } else {
            // Simplified portrait controls intentionally keep translation in the More menu.
            rule.onNode(hasContentDescription("更多", substring = true)).performClick()
            rule.onNodeWithText("翻译").performScrollTo().performClick()
        }
    }

    private fun awaitPlayer(predicate: (PlayerParityTestActivity) -> Boolean) {
        rule.waitUntil(20_000) {
            var matches = false
            scenario.onActivity { matches = predicate(it) }
            matches
        }
    }

    private object AtomicSnapshot {
        fun frames(scenario: ActivityScenario<PlayerParityTestActivity>): Long {
            var value = 0L
            scenario.onActivity { value = it.renderedFrames.get() }
            return value
        }
    }
}
