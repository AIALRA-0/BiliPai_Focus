package com.android.purebilibili.navigation

import com.android.purebilibili.core.store.SettingsManager
import com.android.purebilibili.core.store.resolveDataSaverActive
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GlobalWallpaperDataSaverPolicyTest {

    @Test
    fun offModeNeverLimitsWallpaperLoading() {
        assertFalse(resolveDataSaverActive(SettingsManager.DataSaverMode.OFF, false))
        assertFalse(resolveDataSaverActive(SettingsManager.DataSaverMode.OFF, true))
    }

    @Test
    fun alwaysModeLimitsWallpaperLoadingOnEveryNetwork() {
        assertTrue(resolveDataSaverActive(SettingsManager.DataSaverMode.ALWAYS, false))
        assertTrue(resolveDataSaverActive(SettingsManager.DataSaverMode.ALWAYS, true))
    }

    @Test
    fun mobileOnlyModeFollowsCellularTransport() {
        assertFalse(resolveDataSaverActive(SettingsManager.DataSaverMode.MOBILE_ONLY, false))
        assertTrue(resolveDataSaverActive(SettingsManager.DataSaverMode.MOBILE_ONLY, true))
    }
}
