package com.android.purebilibili.core.store

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FocusSettingsMappingPolicyTest {

    @Test
    fun emptyPreferences_useExpectedFocusDefaults() {
        val prefs = mutablePreferencesOf()
        val result = FocusSettingsStore.mapFromPreferences(prefs)

        assertTrue(result.enableFollowGroupFiltering)
        assertFalse(SettingsManager.resolveDetailRelatedVideosPreference(prefs))
        assertTrue(result.showHistoryClearAllAction)
        migrateFocusSearchLandingSections(prefs)
        assertFalse(prefs[KEY_SEARCH_HISTORY_CONTROL_VISIBLE]!!)
    }

    @Test
    fun populatedPreferences_mapVideoRelatedSectionVisibility() {
        val prefs = mutablePreferencesOf(
            booleanPreferencesKey("focus_video_related_videos_section_visible") to true,
            booleanPreferencesKey("focus_follow_group_filtering_enabled") to false,
            booleanPreferencesKey("focus_history_clear_all_action_enabled") to false,
            booleanPreferencesKey("search_history_section_enabled") to true
        )

        val result = FocusSettingsStore.mapFromPreferences(prefs)

        assertFalse(result.enableFollowGroupFiltering)
        assertTrue(SettingsManager.resolveDetailRelatedVideosPreference(prefs))
        assertFalse(result.showHistoryClearAllAction)
        migrateFocusSearchLandingSections(prefs)
        assertTrue(prefs[KEY_SEARCH_HISTORY_CONTROL_VISIBLE]!!)
    }

    @Test
    fun explicitUpstreamPreferenceOverridesOlderFocusValueInBothDirections() {
        for (enabled in listOf(true, false)) {
            val prefs = mutablePreferencesOf(
                booleanPreferencesKey("focus_video_related_videos_section_visible") to !enabled,
                booleanPreferencesKey("show_detail_related_videos") to enabled,
            )
            kotlin.test.assertEquals(enabled, SettingsManager.resolveDetailRelatedVideosPreference(prefs))
        }
    }

    @Test
    fun legacyTopTabVisibility_mapsForOneTimeMigrationOnly() {
        val prefs = mutablePreferencesOf(
            booleanPreferencesKey("focus_home_follow_tab_visible") to false,
            booleanPreferencesKey("focus_home_anime_tab_visible") to false,
            booleanPreferencesKey("focus_home_knowledge_tab_visible") to true,
            booleanPreferencesKey("focus_home_partition_button_visible") to true,
        )

        val result = FocusSettingsStore.mapLegacyHomeTabVisibilityFromPreferences(prefs)

        assertFalse(result.showFollow)
        assertFalse(result.showAnime)
        assertTrue(result.showKnowledge)
        assertTrue(result.showPartition)
    }
}
