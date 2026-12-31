package com.android.purebilibili.feature.home

/**
 * Pure coordination rules for sharing Home's feed backdrop/Haze recording with the outer
 * navigation dock so settled Home never runs two nested full-viewport recorders, while
 * preventing self-sampling or stale frames during transitions, split-screen, or moving wallpaper.
 */
internal fun canReuseHomeDockBackdropSource(
    isMainHostTop: Boolean,
    isHomeTabSelected: Boolean,
    navSettledNow: Boolean,
    effectiveCardIdle: Boolean,
    cardTransitionGestureActive: Boolean,
    companionVideoDetailVisible: Boolean,
    rootOwnsMovingWallpaper: Boolean,
    navigationWindowVisible: Boolean,
    floatingBackdropDemandActive: Boolean,
): Boolean = isMainHostTop &&
    isHomeTabSelected &&
    navSettledNow &&
    effectiveCardIdle &&
    !cardTransitionGestureActive &&
    !companionVideoDetailVisible &&
    !rootOwnsMovingWallpaper &&
    navigationWindowVisible &&
    !floatingBackdropDemandActive

internal fun shouldKeepHomeBackdropRecordingForDock(
    dockRequestsBackdrop: Boolean,
    mountHomeChromeBackdrop: Boolean,
    homeChromeRecordingAllowed: Boolean,
    isTopLevelActive: Boolean,
    pageOnScreen: Boolean,
    homeFeedUnobscured: Boolean,
    rootOwnsMovingWallpaper: Boolean,
): Boolean = dockRequestsBackdrop &&
    mountHomeChromeBackdrop &&
    homeChromeRecordingAllowed &&
    isTopLevelActive &&
    pageOnScreen &&
    homeFeedUnobscured &&
    !rootOwnsMovingWallpaper

internal fun shouldPublishHomeDockBackdropSource(
    isTopLevelActive: Boolean,
    pageOnScreen: Boolean,
    homeFeedUnobscured: Boolean,
    rootOwnsMovingWallpaper: Boolean,
    recordHomeChromeBackdrop: Boolean,
    sourceReady: Boolean,
): Boolean = isTopLevelActive &&
    pageOnScreen &&
    homeFeedUnobscured &&
    !rootOwnsMovingWallpaper &&
    recordHomeChromeBackdrop &&
    sourceReady

internal fun shouldReuseHomeDockHaze(
    canReuseHomeDockBackdrop: Boolean,
    navigationBackdropCaptureEnabled: Boolean,
    isBottomBarBlurEnabled: Boolean,
    hasDockHazeConsumer: Boolean,
    useSideNavigation: Boolean,
): Boolean = canReuseHomeDockBackdrop &&
    navigationBackdropCaptureEnabled &&
    isBottomBarBlurEnabled &&
    hasDockHazeConsumer &&
    !useSideNavigation

internal fun shouldKeepHomeHazeRecordingForDock(
    dockRequestsHaze: Boolean,
    hasHomeHazeState: Boolean,
    homeChromeRecordingAllowed: Boolean,
    isTopLevelActive: Boolean,
    pageOnScreen: Boolean,
    homeFeedUnobscured: Boolean,
    rootOwnsMovingWallpaper: Boolean,
): Boolean = dockRequestsHaze &&
    hasHomeHazeState &&
    homeChromeRecordingAllowed &&
    isTopLevelActive &&
    pageOnScreen &&
    homeFeedUnobscured &&
    !rootOwnsMovingWallpaper

internal fun shouldPublishHomeDockHaze(
    isTopLevelActive: Boolean,
    pageOnScreen: Boolean,
    homeFeedUnobscured: Boolean,
    rootOwnsMovingWallpaper: Boolean,
    recordHomeHaze: Boolean,
    hazeReady: Boolean,
): Boolean = isTopLevelActive &&
    pageOnScreen &&
    homeFeedUnobscured &&
    !rootOwnsMovingWallpaper &&
    recordHomeHaze &&
    hazeReady

internal fun shouldAttachNavigationMainHazeSource(
    navigationBackdropCaptureEnabled: Boolean,
    isBottomBarBlurEnabled: Boolean,
    hasMainHazeState: Boolean,
    navigationWindowVisible: Boolean,
    isVideoDetailDestination: Boolean,
    recordBottomBarBackdrop: Boolean,
    hasMainHazeConsumer: Boolean,
    reusingHomeHaze: Boolean,
): Boolean = navigationBackdropCaptureEnabled &&
    isBottomBarBlurEnabled &&
    hasMainHazeState &&
    navigationWindowVisible &&
    (!isVideoDetailDestination || recordBottomBarBackdrop) &&
    hasMainHazeConsumer &&
    !reusingHomeHaze
