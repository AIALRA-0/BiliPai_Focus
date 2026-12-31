package com.android.purebilibili.navigation

import com.android.purebilibili.navigation3.BiliPaiNavCardSourceDirection
import com.android.purebilibili.navigation3.BiliPaiNavKey
import com.android.purebilibili.navigation3.BiliPaiNavMotionMode
import com.android.purebilibili.navigation3.BiliPaiNavRouteTransition
import com.android.purebilibili.navigation3.BiliPaiNavSourceMetadata
import com.android.purebilibili.navigation3.isCardReturnTargetNavKey
import com.android.purebilibili.navigation3.resolveBiliPaiBackGestureDecision
import com.android.purebilibili.navigation3.resolveBiliPaiNavDisplayPopRouteTransition
import com.android.purebilibili.navigation3.resolveBiliPaiNavMotionDecision
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppNavigationTransitionPolicyTest {

    @Test
    fun cardReturnTargetsKeepTheirNavigation3Destinations() {
        val cardTargets = listOf(
            BiliPaiNavKey.MainHost,
            BiliPaiNavKey.Home,
            BiliPaiNavKey.History,
            BiliPaiNavKey.Favorite,
            BiliPaiNavKey.WatchLater,
            BiliPaiNavKey.Search(),
            BiliPaiNavKey.Dynamic,
            BiliPaiNavKey.DynamicDetail("dynamic-1"),
            BiliPaiNavKey.Partition,
            BiliPaiNavKey.Space(mid = 42L),
            BiliPaiNavKey.SeasonSeriesDetail(type = "series", id = 1L, mid = 2L),
            BiliPaiNavKey.Category(tid = 1),
        )

        cardTargets.forEach { target ->
            assertTrue(isCardReturnTargetNavKey(target), "card target=$target")
        }
        assertFalse(isCardReturnTargetNavKey(BiliPaiNavKey.Settings))
        assertFalse(isCardReturnTargetNavKey(BiliPaiNavKey.VideoDetail("BV1")))
    }

    @Test
    fun videoReturnToKnownCardSourceLeavesRouteLayerToSharedBounds() {
        val from = BiliPaiNavKey.VideoDetail(bvid = "BV1", sourceRoute = "home?category=1")
        val targets = listOf(BiliPaiNavKey.Home, BiliPaiNavKey.History)

        targets.forEach { target ->
            assertEquals(
                BiliPaiNavRouteTransition.NO_OP_SHARED_ELEMENT,
                resolveBiliPaiNavDisplayPopRouteTransition(
                    cardTransitionEnabled = true,
                    sourceMetadata = BiliPaiNavSourceMetadata(),
                    fromKey = from,
                    toKey = target,
                ),
                "target=$target",
            )
        }
    }

    @Test
    fun videoReturnWithoutStoredCardSourceUsesTheClassicRouteTransition() {
        assertEquals(
            BiliPaiNavRouteTransition.CLASSIC_CARD,
            resolveBiliPaiNavDisplayPopRouteTransition(
                cardTransitionEnabled = true,
                sourceMetadata = BiliPaiNavSourceMetadata(),
                fromKey = BiliPaiNavKey.VideoDetail(bvid = "BV1"),
                toKey = BiliPaiNavKey.Home,
            ),
        )
    }

    @Test
    fun relatedVideoReturnKeepsTheParentRouteReadyForTheSharedTransition() {
        assertEquals(
            BiliPaiNavRouteTransition.NO_OP_SHARED_ELEMENT,
            resolveBiliPaiNavDisplayPopRouteTransition(
                cardTransitionEnabled = true,
                sourceMetadata = BiliPaiNavSourceMetadata(),
                fromKey = BiliPaiNavKey.VideoDetail(
                    bvid = "BV-child",
                    sourceRoute = "video/BV-parent?cid=12",
                ),
                toKey = BiliPaiNavKey.VideoDetail(bvid = "BV-parent"),
            ),
        )
    }

    @Test
    fun disabledCardReturnUsesCapturedSideAndUsesSiblingPopWhenSideIsUnknown() {
        val from = BiliPaiNavKey.VideoDetail(bvid = "BV1", sourceRoute = "home")

        fun transition(direction: BiliPaiNavCardSourceDirection) =
            resolveBiliPaiNavDisplayPopRouteTransition(
                cardTransitionEnabled = false,
                sourceMetadata = BiliPaiNavSourceMetadata(cardSourceDirection = direction),
                fromKey = from,
                toKey = BiliPaiNavKey.Home,
            )

        assertEquals(
            BiliPaiNavRouteTransition.CARD_DISABLED_VIDEO_RETURN_TO_LEFT,
            transition(BiliPaiNavCardSourceDirection.SOURCE_LEFT),
        )
        assertEquals(
            BiliPaiNavRouteTransition.CARD_DISABLED_VIDEO_RETURN_TO_RIGHT,
            transition(BiliPaiNavCardSourceDirection.SOURCE_RIGHT),
        )
        assertEquals(
            BiliPaiNavRouteTransition.LIGHT_SIBLING_POP,
            transition(BiliPaiNavCardSourceDirection.NONE),
        )
    }

    @Test
    fun cardToVideoPushUsesSharedRouteOnlyWhenTheSourceIsReady() {
        val target = BiliPaiNavKey.VideoDetail(bvid = "BV1", sourceRoute = "home")

        val sharedReady = resolveBiliPaiNavMotionDecision(
            fromKey = BiliPaiNavKey.Home,
            toKey = target,
            cardTransitionEnabled = true,
            sharedTransitionReady = true,
        )
        val sharedNotReady = resolveBiliPaiNavMotionDecision(
            fromKey = BiliPaiNavKey.Home,
            toKey = target,
            cardTransitionEnabled = true,
            sharedTransitionReady = false,
        )
        val cardDisabled = resolveBiliPaiNavMotionDecision(
            fromKey = BiliPaiNavKey.Home,
            toKey = target,
            cardTransitionEnabled = false,
            sharedTransitionReady = true,
        )

        assertEquals(BiliPaiNavMotionMode.CLASSIC_CARD, sharedReady.mode)
        assertEquals(BiliPaiNavRouteTransition.NO_OP_SHARED_ELEMENT, sharedReady.routeTransition)
        assertEquals(BiliPaiNavRouteTransition.CLASSIC_CARD, sharedNotReady.routeTransition)
        assertEquals(BiliPaiNavMotionMode.CARD_DISABLED, cardDisabled.mode)
        assertEquals(BiliPaiNavRouteTransition.FALLBACK, cardDisabled.routeTransition)
    }

    @Test
    fun appOwnedRootTabBackIsInterceptedWhileOrdinaryBackUsesTheResolvedPopTransition() {
        val current = BiliPaiNavKey.VideoDetail(bvid = "BV1", sourceRoute = "home")
        val metadata = BiliPaiNavSourceMetadata(
            cardSourceDirection = BiliPaiNavCardSourceDirection.SOURCE_LEFT,
        )

        val appOwnedBack = resolveBiliPaiBackGestureDecision(
            cardTransitionEnabled = false,
            systemBackAction = AppSystemBackAction.RETURN_TO_ROOT_TAB,
            currentKey = current,
            previousKey = BiliPaiNavKey.Home,
            sourceMetadata = metadata,
        )
        val ordinaryBack = resolveBiliPaiBackGestureDecision(
            cardTransitionEnabled = false,
            systemBackAction = AppSystemBackAction.NAVIGATE_UP,
            currentKey = current,
            previousKey = BiliPaiNavKey.Home,
            sourceMetadata = metadata,
        )

        assertTrue(appOwnedBack.interceptSystemBack)
        assertEquals(BiliPaiNavRouteTransition.FALLBACK, appOwnedBack.routeTransition)
        assertFalse(ordinaryBack.interceptSystemBack)
        assertEquals(
            BiliPaiNavRouteTransition.CARD_DISABLED_VIDEO_RETURN_TO_LEFT,
            ordinaryBack.routeTransition,
        )
    }

    @Test
    fun disabledCardMotionDoesNotApplyCardDirectionToNonCardDestinations() {
        assertEquals(
            BiliPaiNavRouteTransition.FALLBACK,
            resolveBiliPaiNavDisplayPopRouteTransition(
                cardTransitionEnabled = false,
                sourceMetadata = BiliPaiNavSourceMetadata(
                    cardSourceDirection = BiliPaiNavCardSourceDirection.SOURCE_LEFT,
                ),
                fromKey = BiliPaiNavKey.VideoDetail(bvid = "BV1", sourceRoute = "home"),
                toKey = BiliPaiNavKey.Settings,
            ),
        )
    }
}
