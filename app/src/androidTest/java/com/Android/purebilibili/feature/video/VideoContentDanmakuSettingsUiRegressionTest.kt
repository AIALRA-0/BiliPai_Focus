package com.Android.purebilibili.feature.video

import android.os.Bundle
import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.test.click
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.isDialog
import androidx.compose.runtime.mutableStateOf
import com.android.purebilibili.feature.video.ui.components.DanmakuSettingsPanel
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.purebilibili.data.model.response.Owner
import com.android.purebilibili.data.model.response.RelatedVideo
import com.android.purebilibili.data.model.response.Stat
import com.android.purebilibili.data.model.response.ViewInfo
import com.android.purebilibili.feature.video.note.VideoNoteUiState
import com.android.purebilibili.feature.video.viewmodel.CommentSortMode
import com.android.purebilibili.feature.video.screen.VideoContentCommentActions
import com.android.purebilibili.feature.video.screen.VideoContentCommentState
import com.android.purebilibili.feature.video.screen.VideoContentData
import com.android.purebilibili.feature.video.screen.VideoContentEngagementState
import com.android.purebilibili.feature.video.screen.VideoContentNoteActions
import com.android.purebilibili.feature.video.screen.VideoContentNoteState
import com.android.purebilibili.feature.video.screen.VideoContentPresentationState
import com.android.purebilibili.feature.video.screen.VideoContentPrimaryActions
import com.android.purebilibili.feature.video.screen.VideoContentSection
import com.android.purebilibili.feature.video.screen.VideoContentUiActions
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VideoContentDanmakuSettingsUiRegressionTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun openingDanmakuSettings_blocksTouchesFromReachingRelatedVideoContent() {
        val relatedTitle = "Danmaku settings should not leak touches"
        val showSettings = mutableStateOf(false)
        var clickedBvid: String? = null
        var clickedBundle: Bundle? = null

        composeTestRule.setContent {
            val phoneConfiguration = Configuration(LocalConfiguration.current).apply {
                screenWidthDp = 390
                screenHeightDp = 844
                smallestScreenWidthDp = 390
                orientation = Configuration.ORIENTATION_PORTRAIT
            }
            CompositionLocalProvider(LocalConfiguration provides phoneConfiguration) {
            MaterialTheme {
                Box(
                    modifier = Modifier
                        .size(width = 390.dp, height = 844.dp)
                        .background(Color.Black)
                ) {
                    VideoContentSection(
                        data = VideoContentData(
                            info = ViewInfo(
                                bvid = "BV_TEST",
                                title = "UI regression",
                                desc = "verify danmaku settings overlay layering",
                                owner = Owner(mid = 1L, name = "Tester"),
                                stat = Stat(view = 10, reply = 1)
                            ),
                            introListState = rememberLazyListState(),
                            commentListState = rememberLazyListState(),
                            pagerState = rememberPagerState(pageCount = { 2 }),
                            relatedVideos = listOf(
                                RelatedVideo(
                                    bvid = "BV_RELATED",
                                    title = relatedTitle,
                                    owner = Owner(mid = 2L, name = "Related UP"),
                                    stat = Stat(view = 12, reply = 2)
                                )
                            ),
                            replies = emptyList(),
                            replyCount = 0,
                            emoteMap = emptyMap(),
                            followingMids = emptySet(),
                            videoTags = emptyList(),
                        ),
                        engagementState = VideoContentEngagementState(
                            isLoggedIn = false,
                            isFollowing = false,
                            isFavorited = false,
                            isLiked = false,
                            coinCount = 0,
                            currentPageIndex = 0,
                            downloadProgress = 0f,
                            isInWatchLater = false,
                        ),
                        commentState = VideoContentCommentState(
                            isRepliesLoading = false,
                            isRepliesRefreshing = false,
                            repliesError = null,
                            isRepliesEnd = false,
                            voteCard = null,
                            sortMode = CommentSortMode.HOT,
                            currentMid = 0L,
                            showUpFlag = false,
                            showIdentityDecorations = false,
                            dissolvingIds = emptySet(),
                            likedComments = emptySet(),
                            hatedComments = emptySet(),
                            nextPage = 1,
                        ),
                        noteState = VideoContentNoteState(
                            aiSummary = null,
                            aiSummaryPrompt = null,
                            videoNoteState = VideoNoteUiState(),
                        ),
                        presentationState = VideoContentPresentationState(
                            sponsorVideoLabel = "",
                            danmakuEnabled = true,
                            transitionEnabled = true,
                            isQuickReturnLimitedForSharedElements = false,
                            sourceRouteForSharedElement = null,
                            isPlayerCollapsed = false,
                            onlineCount = "0",
                            contentBackdrop = null,
                            headerSettings = com.android.purebilibili.core.store.SettingsManager.VideoDetailHeaderSettings(
                                showCommentCount = true,
                                showOnlineCount = false,
                                showAiSummary = false,
                                showNote = false,
                            ),
                            ownerFollowerCount = null,
                            ownerVideoCount = null,
                            showUpBadge = false,
                            showInteractionActions = false,
                            isVideoPlaying = false,
                            bottomContentPadding = 0.dp,
                        ),
                        primaryActions = VideoContentPrimaryActions(
                            onFollowClick = {},
                            onFavoriteClick = {},
                            onLikeClick = {},
                            onCoinClick = {},
                            onTripleClick = {},
                            onPageSelect = {},
                            onUpClick = {},
                            onRelatedVideoClick = { bvid, bundle ->
                                clickedBvid = bvid
                                clickedBundle = bundle
                            },
                            onDownloadClick = {},
                            onWatchLaterClick = {},
                            onShareClick = {},
                            onTimestampClick = null,
                            onDanmakuSendClick = {},
                            onDanmakuToggle = {},
                            onFavoriteLongClick = {},
                            onBgmClick = {},
                        ),
                        commentActions = VideoContentCommentActions(
                            onSortModeChange = {},
                            onSubReplyClick = { _, _ -> },
                            onCommentReplyClick = {},
                            onLoadMoreReplies = {},
                            onRefreshReplies = {},
                            onDeleteComment = {},
                            onDissolveStart = {},
                            onCommentLike = {},
                            onCommentHate = {},
                            onCommentUrlClick = {},
                            onDescriptionUrlClick = null,
                            onSearchKeywordClick = {},
                            onReportComment = { _, _ -> },
                            onToggleTopComment = {},
                            onCheckCommentFraud = {},
                        ),
                        noteActions = VideoContentNoteActions(
                            onRetryAiSummary = {},
                            onCreateNoteDraftFromAiSummary = {},
                            onOpenVideoNoteEditor = {},
                            onCloseVideoNoteEditor = {},
                            onVideoNoteDocumentChange = {},
                            onInsertVideoNoteTimestamp = { null },
                            onVideoNoteTimestampClick = {},
                            onSaveVideoNote = {},
                            onDeleteVideoNote = {},
                            onRetryVideoNote = {},
                            onLoadMorePublicVideoNotes = {},
                            onPublicVideoNoteClick = { _, _ -> },
                        ),
                        uiActions = VideoContentUiActions(
                            onSelectedTabChange = {},
                            onCommentScrollStateChange = { _, _ -> },
                        ),
                    )
                    // 详情页只负责播放列表。播放器菜单打开的面板会创建独立窗口。
                    if (showSettings.value) {
                        DanmakuSettingsPanel(
                            isFullscreen = false,
                            opacity = 1f,
                            fontScale = 1f,
                            speed = 1f,
                            onOpacityChange = {},
                            onFontScaleChange = {},
                            onSpeedChange = {},
                            onDismiss = { showSettings.value = false },
                        )
                    }
                }
            }
            }
        }

        composeTestRule.onNodeWithText(relatedTitle)
            .performScrollTo()
            .assertIsDisplayed()
        val rootBounds = composeTestRule.onRoot().fetchSemanticsNode().boundsInRoot
        val currentRelatedTitleCenter = composeTestRule
            .onNodeWithText(relatedTitle)
            .fetchSemanticsNode()
            .boundsInRoot
            .center
        assertTrue(currentRelatedTitleCenter.x >= rootBounds.left && currentRelatedTitleCenter.x <= rootBounds.right)
        assertTrue(currentRelatedTitleCenter.y >= rootBounds.top && currentRelatedTitleCenter.y <= rootBounds.bottom)

        composeTestRule.runOnIdle { showSettings.value = true }
        composeTestRule.onNode(isDialog()).assertIsDisplayed().performTouchInput {
            click(currentRelatedTitleCenter)
        }

        composeTestRule.runOnIdle {
            assertNull(clickedBvid)
            assertNull(clickedBundle)
            showSettings.value = false
        }
        composeTestRule.onNode(isDialog()).assertDoesNotExist()
        composeTestRule.onNodeWithText(relatedTitle).performClick()
        composeTestRule.runOnIdle { assertTrue(clickedBvid == "BV_RELATED") }
    }
}
