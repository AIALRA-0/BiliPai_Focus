package com.android.purebilibili.feature.video.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VideoCommentCountPolicyTest {
    private val video = CommentSubjectKey(10L)

    @Test
    fun detailSeedsFirstFrameBeforeDeferredCommentsInitialize() {
        assertEquals(70, CommentUiState().resolveReplyCount(video, 70))
        assertNull(CommentUiState().resolveReplyCount(video))
    }

    @Test
    fun authoritativeZeroDoesNotResurrectOldDetailCount() {
        val loaded = CommentUiState(
            replyCount = 0,
            replyCountSubject = video,
            replyCountIsAuthoritative = true,
        )
        assertEquals(0, loaded.resolveReplyCount(video, 70))
    }

    @Test
    fun staleVideoOrCommentTypeCannotSupplyTheDisplayedCount() {
        val loaded = CommentUiState(
            replyCount = 900,
            replyCountSubject = CommentSubjectKey(9L),
            replyCountIsAuthoritative = true,
        )
        assertEquals(70, loaded.resolveReplyCount(video, 70))
        assertNull(loaded.resolveReplyCount(video))
        assertNull(loaded.copy(replyCountSubject = CommentSubjectKey(10L, 33)).resolveReplyCount(video))
    }

    @Test
    fun freshDetailReplacesNonAuthoritativeSeedAndLoadedCountCanDecrease() {
        val seeded = CommentUiState(replyCount = 0, replyCountSubject = video)
        assertEquals(70, seeded.resolveReplyCount(video, 70))
        assertEquals(12, seeded.copy(replyCount = 12, replyCountIsAuthoritative = true).resolveReplyCount(video, 70))
        assertEquals(0, CommentUiState().resolveReplyCount(video, 0))
    }

    @Test
    fun unknownToZeroToNineToTenToHundred_transitionsWithoutStaleSubjectLeak() {
        val subjectA = CommentSubjectKey(oid = 1001L)
        val subjectB = CommentSubjectKey(oid = 2002L)

        // Unknown initial state with omitted detail count stays null (never rendered as 0).
        val initial = CommentUiState()
        assertNull(initial.resolveReplyCount(subject = subjectA, detailCount = null))

        // Explicit zero from server detail or authoritative comment response renders 0.
        assertEquals(0, initial.resolveReplyCount(subject = subjectA, detailCount = 0))
        val authoritativeZero = CommentUiState(
            replyCount = 0,
            replyCountSubject = subjectA,
            replyCountIsAuthoritative = true,
        )
        assertEquals(0, authoritativeZero.resolveReplyCount(subject = subjectA, detailCount = 9))

        // Authoritative counts update cleanly: 9 -> 10 -> 120.
        val nine = authoritativeZero.copy(replyCount = 9)
        assertEquals(9, nine.resolveReplyCount(subject = subjectA, detailCount = 0))
        val ten = authoritativeZero.copy(replyCount = 10)
        assertEquals(10, ten.resolveReplyCount(subject = subjectA, detailCount = 9))
        val hundredPlus = authoritativeZero.copy(replyCount = 120)
        assertEquals(120, hundredPlus.resolveReplyCount(subject = subjectA, detailCount = 10))

        // Switching to video B must ignore stale authoritative count from video A.
        assertNull(hundredPlus.resolveReplyCount(subject = subjectB, detailCount = null))
        assertEquals(0, hundredPlus.resolveReplyCount(subject = subjectB, detailCount = 0))
    }
}
