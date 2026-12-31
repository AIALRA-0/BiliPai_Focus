package com.android.purebilibili.feature.video.ui.overlay

import com.android.purebilibili.data.model.response.Page
import com.android.purebilibili.data.model.response.RelatedVideo
import com.android.purebilibili.feature.video.player.PlayMode
import com.android.purebilibili.feature.video.subtitle.SubtitleTrackMeta
import com.android.purebilibili.feature.video.viewmodel.VideoEngagementAccountScope
import com.android.purebilibili.feature.video.viewmodel.VideoEngagementUiState
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoPlayerOverlayContractsTest {

    @Test
    fun subtitlePlaylistEngagementAndMediaSubContracts_supportStructuralEquality() {
        val subtitleA = PlayerOverlaySubtitleState(
            controlState = SubtitleControlUiState(enabled = true, trackAvailable = true),
            tracks = persistentListOf(
                SubtitleTrackMeta(
                    id = 1L,
                    lan = "zh-Hans",
                    lanDoc = "中文",
                    subtitleUrl = "https://example.com/sub.json",
                ),
            ),
        )
        val subtitleB = subtitleA.copy()
        assertEquals(subtitleA, subtitleB)

        val playlistA = PlayerOverlayPlaylistState(
            pages = persistentListOf(Page(cid = 101L, page = 1, part = "P1"), Page(cid = 102L, page = 2, part = "P2")),
            currentPageIndex = 0,
            relatedVideos = persistentListOf(RelatedVideo(bvid = "BV1xx")),
            currentPlayMode = PlayMode.SEQUENTIAL,
        )
        val playlistPart2 = playlistA.copy(currentPageIndex = 1)
        assertNotEquals(playlistA, playlistPart2)
        assertEquals(playlistA.pages, playlistPart2.pages)
        assertEquals(playlistA.relatedVideos, playlistPart2.relatedVideos)

        val engagementA = PlayerOverlayEngagementState(
            isLoggedIn = true,
            isLiked = true,
            likeStatusKnown = true,
            commentCount = 0L,
            engagementCountsKnown = true,
        )
        val engagementB = engagementA.copy(isFavorited = true)
        assertNotEquals(engagementA, engagementB)
        assertEquals(0L, engagementA.commentCount)

        val mediaMetaA = PlayerOverlayMediaMetaState(
            currentCodec = "hev1",
            availableCodecIds = persistentListOf("hev1", "avc1"),
            currentCdnIndex = 0,
            cdnCount = 2,
        )
        assertEquals(mediaMetaA, mediaMetaA.copy())
    }

    @Test
    fun videoEngagementAccountScopeAndFollowingMids_preserveAccountEqualityAndImmutability() {
        val scopeA = VideoEngagementAccountScope("account-1")
        val scopeA2 = VideoEngagementAccountScope("account-1")
        val scopeB = VideoEngagementAccountScope("account-2")
        assertEquals(scopeA, scopeA2)
        assertNotEquals(scopeA, scopeB)
        assertTrue(scopeA.matches("account-1"))

        val state = VideoEngagementUiState(
            accountSession = scopeA,
            followingMids = persistentSetOf(1001L, 2002L),
        )
        assertEquals(persistentSetOf(1001L, 2002L), state.followingMids)
    }
}
