package com.android.purebilibili.feature.settings

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import com.android.purebilibili.navigation3.BiliPaiNavKey

class FocusSettingsScreenPolicyTest {

    @Test
    fun `search landing visibility is managed in upstream navigation settings`() {
        val source = loadSource("app/src/main/java/com/android/purebilibili/feature/settings/screen/FocusSettingsScreen.kt")
            .replace(Regex("\\s+"), " ")
        val upstreamSettings = loadSource("app/src/main/java/com/android/purebilibili/feature/settings/ui/SettingsSections.kt")
            .replace(Regex("\\s+"), " ")

        val navigation = loadSource("app/src/main/java/com/android/purebilibili/feature/settings/screen/BottomBarSettingsScreen.kt")
        assertTrue(navigation.contains("SearchLandingPreferencesSection()"))
        assertFalse(source.contains("settings.showSearchHotSection"))
        assertFalse(source.contains("settings.showSearchDiscoverSection"))
        assertFalse(source.contains("settings.showSearchHistorySection"))
        assertFalse(source.contains("setSearchHotSectionEnabled"))
        assertFalse(source.contains("setSearchDiscoverSectionEnabled"))
        assertFalse(source.contains("setSearchHistorySectionEnabled"))
        assertFalse(source.contains("title = \"显示搜索历史\""))

        assertFalse(source.contains("title = \"隐藏大家都在搜\""))
        assertFalse(source.contains("title = \"隐藏搜索发现\""))
        assertFalse(source.contains("title = \"隐藏搜索历史\""))
        assertTrue(upstreamSettings.contains("privacy.search_hot_control"))
        assertTrue(upstreamSettings.contains("privacy.search_history_control"))
        assertTrue(upstreamSettings.contains("privacy.search_discover_control"))
        assertTrue(upstreamSettings.contains("SettingsManager.setSearchLandingSectionVisible(context, index, enabled)"))
    }

    @Test
    fun `focus settings remains reachable from the root list without a duplicate home entry`() {
        val sections = loadSource("app/src/main/java/com/android/purebilibili/feature/settings/ui/SettingsSections.kt")
        val settingsScreen = loadSource("app/src/main/java/com/android/purebilibili/feature/settings/screen/SettingsScreen.kt")
            .replace(Regex("\\s+"), " ")

        assertTrue(sections.contains("val onFocusSettingsClick: () -> Unit"))
        val homeCategory = sections
            .substringAfter("SettingsRootCategory.HOME_RECOMMENDATION -> {")
            .substringBefore("SettingsRootCategory.NAVIGATION_INTERACTION -> {")
        val rootCategoryList = sections.substringAfter("fun SettingsRootCategoryListSection(")
        assertTrue(rootCategoryList.contains("title = \"Focus 专属\""))
        assertTrue(rootCategoryList.contains("onClick = onFocusSettingsClick"))
        assertFalse(homeCategory.contains("onFocusSettingsClick"))
        assertTrue(settingsScreen.contains("onFocusSettingsClick: () -> Unit = {}"))
        assertTrue(settingsScreen.contains("onFocusSettingsClick = onFocusSettingsClick"))
        assertTrue(settingsScreen.contains("onFocusSettingsClick: () -> Unit,"))
    }

    @Test
    fun focusShortcutOpensItsOwnTabletDetailPaneFromSettingsAndSearch() {
        val key = com.android.purebilibili.navigation3.BiliPaiNavKey.FocusSettings
        assertTrue(isSettingsSubtreeNavKey(key))
        assertTrue(isSettingsNavHierarchyTransition("settings", key.routeBase))
        assertTrue(isSettingsNavHierarchyTransition("settings_search", key.routeBase))
        assertTrue(resolveSettingsNavParentRoute(key.routeBase) == "settings")
        assertTrue(resolveSettingsNavDepth(key.routeBase) == 1)
        val folder = "app/src/main/java/com/android/purebilibili/feature/settings/screen/"
        val menu = loadSource(folder + "SettingsTabletShell.kt")
        val route = loadSource(folder + "SettingsTabletRouteShell.kt")
        assertTrue(menu.contains("if (!isFocusActive) onFocusSettingsClick()"))
        assertTrue(menu.contains("val isDetailActive = isFocusActive ||"))
        assertTrue(route.contains("onPushKey(BiliPaiNavKey.FocusSettings)"))
        assertTrue(route.contains("isFocusActive = key == BiliPaiNavKey.FocusSettings"))
    }

    @Test
    fun `focus screen uses adaptive controls only for Focus-owned behavior`() {
        val source = loadSource("app/src/main/java/com/android/purebilibili/feature/settings/screen/FocusSettingsScreen.kt")
            .replace(Regex("\\s+"), " ")

        assertTrue(source.contains("SettingsPageScaffold("))
        assertTrue(source.contains("AppPreferenceSectionTitle(title)"))
        assertTrue(source.contains("AppPreferenceGroup(content = content)"))
        assertTrue(source.contains("AppSwitchPreference("))
        assertFalse(source.contains("IOSSectionTitle"))
        assertFalse(source.contains("IOSGroup"))
        assertFalse(source.contains("IOSSwitchItem"))
        assertFalse(source.contains("IOSDivider"))
        assertFalse(source.contains("setFocusHome"))
        assertTrue(source.contains("关注分组过滤"))
        assertFalse(source.contains("显示相关推荐"))
        val playback = loadSource("app/src/main/java/com/android/purebilibili/feature/settings/screen/PlaybackSettingsScreen.kt")
        assertTrue(playback.contains("SettingsManager.setShowDetailRelatedVideos"))
        assertTrue(source.contains("显示一键清空"))
        assertTrue(source.contains("「导航设置」中可以调整首页标签和搜索页内容"))
        assertTrue(source.contains("新安装默认只显示「关注」"))
        assertEquals(2, source.split("AppSwitchPreference(").size - 1)
        assertTrue(source.contains("SettingsManager.setFocusHistoryClearAllActionEnabled"))
    }

    @Test
    fun `search can open Focus settings directly`() {
        val results = resolveSettingsSearchResults("Focus 专属")
        val focusResult = results.first { it.target == SettingsSearchTarget.FOCUS_SETTINGS }

        assertEquals(BiliPaiNavKey.FocusSettings, resolveSettingsSearchNavigation(focusResult))
    }

    private fun loadSource(path: String): String {
        val normalizedPath = path.removePrefix("app/")
        val sourceFile = listOf(
            File(path),
            File(normalizedPath)
        ).firstOrNull { it.exists() }
        require(sourceFile != null) { "Cannot locate $path from ${File(".").absolutePath}" }
        return sourceFile.readText()
    }
}
