package com.android.purebilibili.core.store

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FocusSettingsDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    // 只改 Dev 包里本项测试拥有的配置，其他设置和登录状态保持原样。
    private fun withPreferences(vararg keys: Preferences.Key<*>, test: suspend () -> Unit) = runBlocking {
        check(context.packageName.endsWith(".dev"))
        val store = context.settingsDataStore
        val before = store.data.first()

        suspend fun reset(restore: Boolean) {
            store.edit { preferences ->
                for (key in keys) {
                    @Suppress("UNCHECKED_CAST")
                    val typed = key as Preferences.Key<Any>
                    val original = before[typed]
                    if (restore && original != null) preferences[typed] = original
                    else preferences.remove(typed)
                }
            }
        }
        try {
            reset(false)
            test()
        } finally {
            reset(true)
        }
    }

    @Test
    fun warmedPlayerPreferencesReadChangesWithoutRestartingThePlayer() {
        check(context.packageName.endsWith(".dev"))
        SettingsManager.prewarmSyncCachePrefs(context)
        val reader = SettingsManager.playerPreferences(context)
        val prefs = context.getSharedPreferences("mini_player", android.content.Context.MODE_PRIVATE)
        val keys = listOf("sleep_timer_fade_out_enabled", "stop_playback_on_exit", "background_playback_enabled")
        val before = keys.associateWith { if (prefs.contains(it)) prefs.getBoolean(it, false) else null }
        try {
            prefs.edit().putBoolean(keys[0], false).putBoolean(keys[1], false).putBoolean(keys[2], true).apply()
            assertFalse(reader.sleepTimerFadeOutEnabled)
            assertTrue(reader.exit.backgroundPlaybackEnabled)
            assertFalse(reader.exit.stopPlaybackOnExit)
            prefs.edit().putBoolean(keys[0], true).putBoolean(keys[1], true).putBoolean(keys[2], false).apply()
            assertTrue(reader.sleepTimerFadeOutEnabled)
            assertTrue(reader.exit.stopPlaybackOnExit)
            assertFalse(reader.exit.backgroundPlaybackEnabled)
        } finally {
            prefs.edit().apply {
                before.forEach { (key, value) ->
                    if (value == null) remove(key) else putBoolean(key, value)
                }
            }.apply()
        }
    }

    @Test
    fun legacyTabsPreserveEffectiveOrderAndNeverOverwriteLaterEdits() = withPreferences(
        SettingsManager.KEY_TOP_TAB_ORDER, SettingsManager.KEY_TOP_TAB_VISIBLE_TABS,
        KEY_FOCUS_HOME_TOP_TABS_MIGRATION_VERSION, KEY_FOCUS_HOME_POPULAR_TAB_VISIBLE,
        KEY_FOCUS_HOME_LIVE_TAB_VISIBLE, KEY_FOCUS_HOME_FOLLOW_TAB_VISIBLE,
    ) {
        context.settingsDataStore.edit {
            it[SettingsManager.KEY_TOP_TAB_ORDER] = "POPULAR,LIVE,FOLLOW"
            it[SettingsManager.KEY_TOP_TAB_VISIBLE_TABS] = "FOLLOW,LIVE,POPULAR"
            it[KEY_FOCUS_HOME_POPULAR_TAB_VISIBLE] = true
            it[KEY_FOCUS_HOME_LIVE_TAB_VISIBLE] = false
            it[KEY_FOCUS_HOME_FOLLOW_TAB_VISIBLE] = true
        }
        val visible = SettingsManager.getTopTabVisibleTabs(context).first()
        val ordered = SettingsManager.getTopTabOrder(context).first()
        assertEquals(listOf("POPULAR", "FOLLOW"), ordered.filter { it in visible })
        val edited = listOf("LIVE", "POPULAR", "FOLLOW")
        SettingsManager.setTopTabConfiguration(context, edited, edited.toSet())
        repeat(2) {
            assertEquals(edited, SettingsManager.getTopTabOrder(context).first())
            assertEquals(edited.toSet(), SettingsManager.getTopTabVisibleTabs(context).first())
        }
    }

    @Test
    fun newInstallStartsWithFollowingAndRelatedVideosOff() = withPreferences(
        SettingsManager.KEY_TOP_TAB_ORDER, SettingsManager.KEY_TOP_TAB_VISIBLE_TABS,
        KEY_FOCUS_HOME_TOP_TABS_MIGRATION_VERSION, KEY_FOCUS_HOME_POPULAR_TAB_VISIBLE,
        KEY_FOCUS_HOME_LIVE_TAB_VISIBLE, KEY_FOCUS_HOME_FOLLOW_TAB_VISIBLE,
        KEY_FOCUS_HOME_RECOMMEND_TAB_VISIBLE, KEY_FOCUS_HOME_ANIME_TAB_VISIBLE,
        KEY_FOCUS_HOME_GAME_TAB_VISIBLE, KEY_FOCUS_HOME_KNOWLEDGE_TAB_VISIBLE,
        KEY_FOCUS_HOME_TECH_TAB_VISIBLE, KEY_FOCUS_HOME_PARTITION_BUTTON_VISIBLE,
        SettingsManager.KEY_SHOW_DETAIL_RELATED_VIDEOS, KEY_FOCUS_VIDEO_RELATED_VIDEOS_SECTION_VISIBLE,
    ) {
        val visible = SettingsManager.getTopTabVisibleTabs(context).first()
        val order = SettingsManager.getTopTabOrder(context).first()
        assertEquals(setOf("FOLLOW", "SUBSCRIPTIONS"), visible)
        fun displayedTabs(subscriptionsEnabled: Boolean) =
            com.android.purebilibili.feature.home.resolveHomeTopTabsForWindow(
                order,
                visible,
                subscriptionsEnabled,
                com.android.purebilibili.core.util.WindowWidthSizeClass.Compact,
            ).map { it.id }
        assertEquals(listOf("FOLLOW"), displayedTabs(false))
        assertEquals(listOf("FOLLOW", "SUBSCRIPTIONS"), displayedTabs(true))
        assertFalse(SettingsManager.getShowDetailRelatedVideos(context).first())
        context.settingsDataStore.edit { it[KEY_FOCUS_VIDEO_RELATED_VIDEOS_SECTION_VISIBLE] = true }
        assertTrue(SettingsManager.getShowDetailRelatedVideos(context).first())
        SettingsManager.setShowDetailRelatedVideos(context, false)
        assertFalse(SettingsManager.getShowDetailRelatedVideos(context).first())
        assertNull(context.settingsDataStore.data.first()[KEY_FOCUS_VIDEO_RELATED_VIDEOS_SECTION_VISIBLE])
    }

    @Test
    fun legacySearchMigratesOnceAndHonorsExplicitUpstreamChoice() = withPreferences(
        KEY_FOCUS_SEARCH_LANDING_SECTION_MIGRATION_VERSION, KEY_SEARCH_HOT_CONTROL_VISIBLE,
        KEY_SEARCH_HISTORY_CONTROL_VISIBLE, KEY_SEARCH_DISCOVER_CONTROL_VISIBLE,
        booleanPreferencesKey("search_hot_section_enabled"),
        booleanPreferencesKey("search_history_section_enabled"),
        booleanPreferencesKey("search_discover_section_enabled"),
    ) {
        context.settingsDataStore.edit {
            it[booleanPreferencesKey("search_hot_section_enabled")] = false
            it[booleanPreferencesKey("search_history_section_enabled")] = true
            it[booleanPreferencesKey("search_discover_section_enabled")] = true
            it[KEY_SEARCH_DISCOVER_CONTROL_VISIBLE] = false
        }
        suspend fun sections() = (0..2).map { SettingsManager.getSearchLandingSectionVisible(context, it).first() }
        assertEquals(listOf(false, true, false), sections())
        SettingsManager.setSearchLandingSectionVisible(context, 0, true)
        assertEquals(listOf(true, true, false), sections())
    }

    @Test
    fun disablingFocusPreservesGroupVisibilityAssignmentsAndFeedOrder() = withPreferences(
        KEY_FOCUS_FOLLOW_GROUP_FILTERING_ENABLED, KEY_FOCUS_HISTORY_CLEAR_ALL_ACTION_ENABLED,
        stringPreferencesKey("focus_follow_group_config_json_v1"),
    ) {
        val mid = 123456L
        FocusFollowGroupStore.createGroup(context, "回归测试")
        val group = FocusFollowGroupStore.getConfig(context).first().groups.single { it.name == "回归测试" }
        FocusFollowGroupStore.assignUserToGroup(context, mid, group.id)
        FocusFollowGroupStore.setGroupVisible(context, group.id, false)
        FocusFollowGroupStore.setHomeFeedSortMode(context, FocusFollowHomeFeedSortMode.PUBLISH_TIME_ASC)
        SettingsManager.setFocusFollowGroupFilteringEnabled(context, false)
        SettingsManager.setFocusHistoryClearAllActionEnabled(context, false)
        assertEquals(FocusSettings(false, false), SettingsManager.getFocusSettings(context).first())
        SettingsManager.setFocusFollowGroupFilteringEnabled(context, true)
        val reloaded = FocusFollowGroupStore.getConfig(context).first()
        assertEquals(group.id, resolveFocusFollowGroupIdForUser(reloaded, mid))
        assertFalse(isFocusFollowUserVisible(reloaded, mid))
        assertEquals(FocusFollowHomeFeedSortMode.PUBLISH_TIME_ASC, reloaded.homeFeedSortMode)
        assertEquals(FocusSettings(true, false), SettingsManager.getFocusSettings(context).first())
        FocusFollowGroupStore.deleteGroup(context, group.id)
        assertEquals(DEFAULT_FOCUS_FOLLOW_GROUP_ID, resolveFocusFollowGroupIdForUser(
            FocusFollowGroupStore.getConfig(context).first(), mid,
        ))
    }
}
