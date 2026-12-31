package com.android.purebilibili.feature.home

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeDockBackdropReusePolicyTest {

    @Test
    fun settledHomeWithStaticOrNoWallpaper_reusesHomeBackdrop() {
        assertTrue(
            canReuseHomeDockBackdropSource(
                isMainHostTop = true,
                isHomeTabSelected = true,
                navSettledNow = true,
                effectiveCardIdle = true,
                cardTransitionGestureActive = false,
                companionVideoDetailVisible = false,
                rootOwnsMovingWallpaper = false,
                navigationWindowVisible = true,
                floatingBackdropDemandActive = false,
            ),
        )
    }

    @Test
    fun movingRootWallpaperCompanionTransitionOrFloatingDemand_blocksReuse() {
        assertFalse(
            canReuseHomeDockBackdropSource(
                isMainHostTop = true,
                isHomeTabSelected = true,
                navSettledNow = true,
                effectiveCardIdle = true,
                cardTransitionGestureActive = false,
                companionVideoDetailVisible = false,
                rootOwnsMovingWallpaper = true,
                navigationWindowVisible = true,
                floatingBackdropDemandActive = false,
            ),
        )
        assertFalse(
            canReuseHomeDockBackdropSource(
                isMainHostTop = true,
                isHomeTabSelected = true,
                navSettledNow = true,
                effectiveCardIdle = true,
                cardTransitionGestureActive = false,
                companionVideoDetailVisible = true,
                rootOwnsMovingWallpaper = false,
                navigationWindowVisible = true,
                floatingBackdropDemandActive = false,
            ),
        )
        assertFalse(
            canReuseHomeDockBackdropSource(
                isMainHostTop = true,
                isHomeTabSelected = true,
                navSettledNow = true,
                effectiveCardIdle = false,
                cardTransitionGestureActive = false,
                companionVideoDetailVisible = false,
                rootOwnsMovingWallpaper = false,
                navigationWindowVisible = true,
                floatingBackdropDemandActive = false,
            ),
        )
        assertFalse(
            canReuseHomeDockBackdropSource(
                isMainHostTop = true,
                isHomeTabSelected = true,
                navSettledNow = true,
                effectiveCardIdle = true,
                cardTransitionGestureActive = false,
                companionVideoDetailVisible = false,
                rootOwnsMovingWallpaper = false,
                navigationWindowVisible = true,
                floatingBackdropDemandActive = true,
            ),
        )
    }

    @Test
    fun collapsedTopBar_keepsHomeRecordingActiveWhileDockBorrowsFeed() {
        assertTrue(
            shouldKeepHomeBackdropRecordingForDock(
                dockRequestsBackdrop = true,
                mountHomeChromeBackdrop = true,
                homeChromeRecordingAllowed = true,
                isTopLevelActive = true,
                pageOnScreen = true,
                homeFeedUnobscured = true,
                rootOwnsMovingWallpaper = false,
            ),
        )
        assertFalse(
            shouldKeepHomeBackdropRecordingForDock(
                dockRequestsBackdrop = true,
                mountHomeChromeBackdrop = true,
                homeChromeRecordingAllowed = true,
                isTopLevelActive = true,
                pageOnScreen = true,
                homeFeedUnobscured = false,
                rootOwnsMovingWallpaper = false,
            ),
        )
    }

    @Test
    fun publishGatesRequireActiveRecordingAndReadySource() {
        assertFalse(
            shouldPublishHomeDockBackdropSource(
                isTopLevelActive = true,
                pageOnScreen = true,
                homeFeedUnobscured = true,
                rootOwnsMovingWallpaper = false,
                recordHomeChromeBackdrop = false,
                sourceReady = true,
            ),
        )
        assertTrue(
            shouldPublishHomeDockBackdropSource(
                isTopLevelActive = true,
                pageOnScreen = true,
                homeFeedUnobscured = true,
                rootOwnsMovingWallpaper = false,
                recordHomeChromeBackdrop = true,
                sourceReady = true,
            ),
        )
    }

    @Test
    fun hazeSharingDisablesOuterMainHazeSourceAndRespectsSidebar() {
        assertTrue(
            shouldReuseHomeDockHaze(
                canReuseHomeDockBackdrop = true,
                navigationBackdropCaptureEnabled = true,
                isBottomBarBlurEnabled = true,
                hasDockHazeConsumer = true,
                useSideNavigation = false,
            ),
        )
        assertFalse(
            shouldReuseHomeDockHaze(
                canReuseHomeDockBackdrop = true,
                navigationBackdropCaptureEnabled = true,
                isBottomBarBlurEnabled = true,
                hasDockHazeConsumer = true,
                useSideNavigation = true,
            ),
        )
        assertFalse(
            shouldAttachNavigationMainHazeSource(
                navigationBackdropCaptureEnabled = true,
                isBottomBarBlurEnabled = true,
                hasMainHazeState = true,
                navigationWindowVisible = true,
                isVideoDetailDestination = false,
                recordBottomBarBackdrop = false,
                hasMainHazeConsumer = true,
                reusingHomeHaze = true,
            ),
        )
        assertFalse(
            shouldAttachNavigationMainHazeSource(
                navigationBackdropCaptureEnabled = true,
                isBottomBarBlurEnabled = true,
                hasMainHazeState = true,
                navigationWindowVisible = false,
                isVideoDetailDestination = false,
                recordBottomBarBackdrop = false,
                hasMainHazeConsumer = true,
                reusingHomeHaze = false,
            ),
        )
        assertTrue(
            shouldAttachNavigationMainHazeSource(
                navigationBackdropCaptureEnabled = true,
                isBottomBarBlurEnabled = true,
                hasMainHazeState = true,
                navigationWindowVisible = true,
                isVideoDetailDestination = false,
                recordBottomBarBackdrop = false,
                hasMainHazeConsumer = true,
                reusingHomeHaze = false,
            ),
        )
    }
}
