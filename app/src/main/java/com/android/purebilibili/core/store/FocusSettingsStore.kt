package com.android.purebilibili.core.store

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

object FocusSettingsStore {
    internal fun mapFromPreferences(preferences: Preferences): FocusSettings = FocusSettings(
        enableFollowGroupFiltering = preferences[KEY_FOCUS_FOLLOW_GROUP_FILTERING_ENABLED] ?: true,
        showHistoryClearAllAction = preferences[KEY_FOCUS_HISTORY_CLEAR_ALL_ACTION_ENABLED] ?: true,
    )

    internal fun mapLegacyHomeTabVisibilityFromPreferences(
        preferences: Preferences,
    ): LegacyFocusHomeTabVisibility = LegacyFocusHomeTabVisibility(
        showRecommend = preferences[KEY_FOCUS_HOME_RECOMMEND_TAB_VISIBLE] ?: false,
        showFollow = preferences[KEY_FOCUS_HOME_FOLLOW_TAB_VISIBLE] ?: true,
        showPopular = preferences[KEY_FOCUS_HOME_POPULAR_TAB_VISIBLE] ?: false,
        showLive = preferences[KEY_FOCUS_HOME_LIVE_TAB_VISIBLE] ?: false,
        showAnime = preferences[KEY_FOCUS_HOME_ANIME_TAB_VISIBLE] ?: true,
        showGame = preferences[KEY_FOCUS_HOME_GAME_TAB_VISIBLE] ?: false,
        showKnowledge = preferences[KEY_FOCUS_HOME_KNOWLEDGE_TAB_VISIBLE] ?: true,
        showTech = preferences[KEY_FOCUS_HOME_TECH_TAB_VISIBLE] ?: true,
        showPartition = preferences[KEY_FOCUS_HOME_PARTITION_BUTTON_VISIBLE] ?: false,
    )

    internal fun hasLegacyHomeTabVisibilityPreferences(preferences: Preferences): Boolean =
        preferences[KEY_FOCUS_HOME_RECOMMEND_TAB_VISIBLE] != null ||
            preferences[KEY_FOCUS_HOME_FOLLOW_TAB_VISIBLE] != null ||
            preferences[KEY_FOCUS_HOME_POPULAR_TAB_VISIBLE] != null ||
            preferences[KEY_FOCUS_HOME_LIVE_TAB_VISIBLE] != null ||
            preferences[KEY_FOCUS_HOME_ANIME_TAB_VISIBLE] != null ||
            preferences[KEY_FOCUS_HOME_GAME_TAB_VISIBLE] != null ||
            preferences[KEY_FOCUS_HOME_KNOWLEDGE_TAB_VISIBLE] != null ||
            preferences[KEY_FOCUS_HOME_TECH_TAB_VISIBLE] != null ||
            preferences[KEY_FOCUS_HOME_PARTITION_BUTTON_VISIBLE] != null

    fun observe(context: Context): Flow<FocusSettings> = context.settingsDataStore.data
        .map(::mapFromPreferences)
        .distinctUntilChanged()

    fun getFollowGroupFilteringEnabled(context: Context): Flow<Boolean> = observeBoolean(context, KEY_FOCUS_FOLLOW_GROUP_FILTERING_ENABLED, true)
    suspend fun setFollowGroupFilteringEnabled(context: Context, value: Boolean) = writeBoolean(context, KEY_FOCUS_FOLLOW_GROUP_FILTERING_ENABLED, value)
    fun getHistoryClearAllActionEnabled(context: Context): Flow<Boolean> = observeBoolean(context, KEY_FOCUS_HISTORY_CLEAR_ALL_ACTION_ENABLED, true)
    suspend fun setHistoryClearAllActionEnabled(context: Context, value: Boolean) = writeBoolean(context, KEY_FOCUS_HISTORY_CLEAR_ALL_ACTION_ENABLED, value)

    private fun observeBoolean(context: Context, key: Preferences.Key<Boolean>, defaultValue: Boolean): Flow<Boolean> =
        context.settingsDataStore.data.map { preferences -> preferences[key] ?: defaultValue }

    private suspend fun writeBoolean(context: Context, key: Preferences.Key<Boolean>, value: Boolean) {
        context.settingsDataStore.edit { preferences -> preferences[key] = value }
    }
}
