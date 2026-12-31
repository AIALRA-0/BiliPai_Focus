package com.android.purebilibili.feature.onboarding

import com.android.purebilibili.core.store.HomeTopLayoutOrder
import com.android.purebilibili.core.store.SettingsManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OnboardingSettingsGuidePolicyTest {

    @Test
    fun recommendedProfileUsesBalancedDefaultsWithoutForcedDataSaver() {
        val preset = resolveOnboardingSettingsGuidePreset(OnboardingSettingsProfile.RECOMMENDED)

        assertFalse(preset.bottomBarFloating)
        assertFalse(preset.androidNativeLiquidGlassEnabled)
        assertFalse(preset.bottomBarLiquidGlassEnabled)
        assertEquals(SettingsManager.TopTabLabelMode.TEXT_ONLY, preset.topTabLabelMode)
        assertEquals(
            listOf("FOLLOW", "SUBSCRIPTIONS"),
            preset.topTabOrderIds
        )
        assertEquals(preset.topTabOrderIds.toSet(), preset.topTabVisibleIds)
        assertEquals(2, preset.topTabVisibleIds.size)
        assertTrue(OnboardingSettingsProfile.RECOMMENDED.subtitle.contains("关注标签"))
        assertEquals(HomeTopLayoutOrder.SEARCH_THEN_TABS, preset.homeTopLayoutOrder)
        assertEquals(SettingsManager.DataSaverMode.OFF, preset.dataSaverMode)
        assertTrue(preset.cardTransitionEnabled)
        assertTrue(preset.uiEntranceAnimationEnabled)
    }

    @Test
    fun performanceProfileDisablesHeavyTransitionsAndDiffersFromRecommended() {
        val recommended = resolveOnboardingSettingsGuidePreset(OnboardingSettingsProfile.RECOMMENDED)
        val performance = resolveOnboardingSettingsGuidePreset(OnboardingSettingsProfile.PERFORMANCE)

        assertFalse(performance.cardTransitionEnabled)
        assertFalse(performance.uiEntranceAnimationEnabled)
        assertEquals(SettingsManager.DataSaverMode.OFF, performance.dataSaverMode)
        assertFalse(recommended.cardTransitionEnabled == performance.cardTransitionEnabled)
        OnboardingSettingsProfile.entries.forEach { profile ->
            val preset = resolveOnboardingSettingsGuidePreset(profile)
            assertEquals(listOf("FOLLOW", "SUBSCRIPTIONS"), preset.topTabOrderIds, profile.name)
            assertEquals(preset.topTabOrderIds.toSet(), preset.topTabVisibleIds, profile.name)
            assertFalse(preset.androidNativeLiquidGlassEnabled, profile.name)
            assertFalse(preset.bottomBarLiquidGlassEnabled, profile.name)
        }
    }

    @Test
    fun dataSaverProfileUsesLowQualityHomeCoverOnlyInDataSaver() {
        val preset = resolveOnboardingSettingsGuidePreset(OnboardingSettingsProfile.DATA_SAVER)

        assertEquals(SettingsManager.DataSaverMode.MOBILE_ONLY, preset.dataSaverMode)
        assertTrue(preset.lowQualityHomeCoverInDataSaver)
    }
}
