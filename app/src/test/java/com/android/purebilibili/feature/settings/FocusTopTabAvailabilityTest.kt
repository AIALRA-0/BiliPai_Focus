package com.android.purebilibili.feature.settings

import com.android.purebilibili.core.util.WindowWidthSizeClass
import com.android.purebilibili.feature.home.canToggleHomeTopTab
import com.android.purebilibili.feature.home.resolveHomeTopTabsForWindow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FocusTopTabAvailabilityTest {
    @Test
    fun unavailableSubscriptionsDoNotUseTheLastSlotOrLeaveAnEmptyPager() {
        val selected = setOf("FOLLOW", "SUBSCRIPTIONS")
        assertFalse(canToggleHomeTopTab("FOLLOW", selected, 5, false))
        assertTrue(canToggleHomeTopTab("SUBSCRIPTIONS", selected, 5, false))
        assertFalse(canToggleHomeTopTab("SUBSCRIPTIONS", setOf("FOLLOW"), 5, false))
        assertTrue(canToggleHomeTopTab("FOLLOW", selected, 5, true))
        val old = listOf("SUBSCRIPTIONS")
        assertFalse(canToggleHomeTopTab("SUBSCRIPTIONS", old.toSet(), 5, false))
        assertTrue(canToggleHomeTopTab("FOLLOW", old.toSet(), 5, false))
        fun visible(enabled: Boolean) = resolveHomeTopTabsForWindow(
            old, old.toSet(), enabled, WindowWidthSizeClass.Compact,
        ).map { it.id }
        assertEquals(listOf("FOLLOW"), visible(false))
        assertEquals(old, visible(true))
    }

    @Test
    fun inactiveFeedDoesNotTakeUpTheFifthCompactTab() {
        val stored = listOf("SUBSCRIPTIONS", "LIVE", "FOLLOW", "PARTITION", "ANIME")
        assertTrue(canToggleHomeTopTab("TECH", stored.toSet(), 5, false))
        assertFalse(canToggleHomeTopTab("TECH", stored.toSet(), 5, true))
        val updated = stored + "TECH"
        assertEquals(updated.drop(1), resolveHomeTopTabsForWindow(
            updated, updated.toSet(), false, WindowWidthSizeClass.Compact,
        ).map { it.id })
        assertEquals(updated, resolveHomeTopTabsForWindow(
            updated, updated.toSet(), true, WindowWidthSizeClass.Expanded,
        ).map { it.id })
    }
}
