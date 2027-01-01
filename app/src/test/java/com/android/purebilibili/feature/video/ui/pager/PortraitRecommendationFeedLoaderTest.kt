package com.android.purebilibili.feature.video.ui.pager

import com.android.purebilibili.data.model.response.Owner
import com.android.purebilibili.data.model.response.RelatedVideo
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PortraitRecommendationFeedLoaderTest {

    @Test
    fun `fetchPortraitRecommendationAppendBatch prioritizes story then falls back to home and related while filtering vertical`() = runTest {
        val storyCalls = mutableListOf<Int>()
        val homeCalls = mutableListOf<Int>()
        var relatedCalls = 0
        val storyRecommendation = video(
            "BV_STORY_VERT",
            ownerMid = 11L,
            isVertical = true,
            title = "云端山野旅拍",
        )
        val existingRecommendation = video(
            "BV_EXISTING",
            ownerMid = 12L,
            isVertical = true,
            title = "建筑模型制作",
        )
        val homeRecommendation = video(
            "BV_HOME_VERT",
            ownerMid = 13L,
            isVertical = true,
            title = "秋日街头漫步",
        )
        val relatedRecommendation = video(
            "BV_REL_VERT",
            ownerMid = 15L,
            isVertical = true,
            title = "深海星空观测",
        )
        val request = PortraitRecommendationBatchRequest(
            currentBvid = "BV_CUR",
            currentAid = 100L,
            startingStoryDisplayId = 2,
            startingHomeFeedCursor = 0,
            onlyVertical = true,
            minVerticalRatio = 1.2f,
            recommendationShuffleSeed = 42,
            existingBvids = setOf("BV_CUR", "BV_EXISTING"),
            existingRecommendations = emptyList(),
            precedingOwnerMid = 1L,
            targetBatchSize = 3,
        )

        val result = fetchPortraitRecommendationAppendBatch(
            request = request,
            fetchStoryPage = { _, _, displayId ->
                storyCalls += displayId
                when (displayId) {
                    2 -> listOf(
                        video("BV_STORY_LAND", ownerMid = 10L, isVertical = false),
                        storyRecommendation,
                    )
                    else -> emptyList()
                }
            },
            fetchHomePage = { cursor ->
                homeCalls += cursor
                when (cursor) {
                    0 -> listOf(
                        existingRecommendation,
                        homeRecommendation,
                    )
                    else -> emptyList()
                }
            },
            fetchRelated = {
                relatedCalls += 1
                listOf(
                    video("BV_REL_LAND", ownerMid = 14L, isVertical = false),
                    relatedRecommendation,
                )
            },
            filterVertical = { items, enabled, _ ->
                if (!enabled) items else items.filter { it.isVertical == true }
            },
        )

        assertEquals(listOf(2, 3), storyCalls)
        assertEquals(listOf(0, 1), homeCalls)
        assertEquals(1, relatedCalls)
        assertEquals(4, result.nextStoryDisplayId)
        assertEquals(2, result.nextHomeFeedCursor)

        val fetchedVerticalRecommendations = listOf(
            storyRecommendation,
            existingRecommendation,
            homeRecommendation,
            relatedRecommendation,
        )
        fun resolveExpectedOrder(): List<String> = mergePortraitRecommendationAppendItems(
            currentBvid = request.currentBvid,
            existingBvids = request.existingBvids,
            existingRecommendations = request.existingRecommendations,
            fetchedRecommendations = shufflePortraitRecommendations(
                seed = resolvePortraitRecommendationAppendSeed(
                    baseSeed = request.recommendationShuffleSeed,
                    currentBvid = request.currentBvid,
                ),
                recommendations = fetchedVerticalRecommendations,
                precedingOwnerMid = request.precedingOwnerMid,
            ),
        ).map { it.bvid }
        val expectedOrder = resolveExpectedOrder()
        val repeatedOrder = resolveExpectedOrder()

        assertEquals(expectedOrder, repeatedOrder)
        assertEquals(expectedOrder, result.appendItems.map { it.bvid })
        assertEquals(
            setOf("BV_STORY_VERT", "BV_HOME_VERT", "BV_REL_VERT"),
            expectedOrder.toSet(),
        )
        assertTrue(result.appendItems.none { it.bvid == "BV_EXISTING" || it.bvid == "BV_CUR" })
    }

    @Test
    fun `fetchPortraitRecommendationAppendBatch skips home and related when story already fills target batch`() = runTest {
        var homeCalled = false
        var relatedCalled = false

        val result = fetchPortraitRecommendationAppendBatch(
            request = PortraitRecommendationBatchRequest(
                currentBvid = "BV_CUR",
                currentAid = 100L,
                startingStoryDisplayId = 2,
                startingHomeFeedCursor = 5,
                onlyVertical = true,
                minVerticalRatio = 1.0f,
                recommendationShuffleSeed = 7,
                existingBvids = setOf("BV_CUR"),
                existingRecommendations = emptyList(),
                precedingOwnerMid = 0L,
                targetBatchSize = 2,
            ),
            fetchStoryPage = { _, _, _ ->
                listOf(
                    video("BV_S1", ownerMid = 21L, isVertical = true),
                    video("BV_S2", ownerMid = 22L, isVertical = true),
                )
            },
            fetchHomePage = {
                homeCalled = true
                emptyList()
            },
            fetchRelated = {
                relatedCalled = true
                emptyList()
            },
            filterVertical = { items, enabled, _ ->
                if (!enabled) items else items.filter { it.isVertical == true }
            },
        )

        assertEquals(false, homeCalled)
        assertEquals(false, relatedCalled)
        assertEquals(3, result.nextStoryDisplayId)
        assertEquals(5, result.nextHomeFeedCursor)
        assertEquals(setOf("BV_S1", "BV_S2"), result.appendItems.map { it.bvid }.toSet())
    }

    @Test
    fun `fetchPortraitRecommendationAppendBatch keeps fetching after a duplicate-only story page`() = runTest {
        val storyCalls = mutableListOf<Int>()
        var homeCalled = false
        var relatedCalled = false

        val result = fetchPortraitRecommendationAppendBatch(
            request = PortraitRecommendationBatchRequest(
                currentBvid = "BV_CUR",
                currentAid = 100L,
                startingStoryDisplayId = 2,
                startingHomeFeedCursor = 5,
                onlyVertical = true,
                minVerticalRatio = 1.0f,
                recommendationShuffleSeed = 11,
                existingBvids = setOf("BV_CUR", "BV_DUP"),
                existingRecommendations = emptyList(),
                precedingOwnerMid = 0L,
                targetBatchSize = 1,
            ),
            fetchStoryPage = { _, _, displayId ->
                storyCalls += displayId
                when (displayId) {
                    2 -> listOf(video("BV_DUP", ownerMid = 30L, isVertical = true))
                    else -> listOf(video("BV_NEW", ownerMid = 31L, isVertical = true))
                }
            },
            fetchHomePage = {
                homeCalled = true
                emptyList()
            },
            fetchRelated = {
                relatedCalled = true
                emptyList()
            },
            filterVertical = { items, enabled, _ ->
                if (!enabled) items else items.filter { it.isVertical == true }
            },
        )

        assertEquals(listOf(2, 3), storyCalls)
        assertEquals(false, homeCalled)
        assertEquals(false, relatedCalled)
        assertEquals(listOf("BV_NEW"), result.appendItems.map { it.bvid })
        assertEquals(4, result.nextStoryDisplayId)
        assertEquals(5, result.nextHomeFeedCursor)
    }

    @Test
    fun `fetchPortraitRecommendationAppendBatch returns no new items after bounded duplicate-only fallbacks`() = runTest {
        val storyCalls = mutableListOf<Int>()
        val homeCalls = mutableListOf<Int>()
        var relatedCalls = 0

        val result = fetchPortraitRecommendationAppendBatch(
            request = PortraitRecommendationBatchRequest(
                currentBvid = "BV_CUR",
                currentAid = 100L,
                startingStoryDisplayId = 2,
                startingHomeFeedCursor = 0,
                onlyVertical = true,
                minVerticalRatio = 1.0f,
                recommendationShuffleSeed = 21,
                existingBvids = setOf("BV_CUR", "BV_DUP"),
                existingRecommendations = emptyList(),
                precedingOwnerMid = 0L,
                targetBatchSize = 1,
            ),
            fetchStoryPage = { _, _, displayId ->
                storyCalls += displayId
                listOf(video("BV_DUP", ownerMid = 30L, isVertical = true))
            },
            fetchHomePage = { cursor ->
                homeCalls += cursor
                listOf(video("BV_DUP", ownerMid = 30L, isVertical = true))
            },
            fetchRelated = {
                relatedCalls += 1
                listOf(video("BV_DUP", ownerMid = 30L, isVertical = true))
            },
            filterVertical = { items, enabled, _ ->
                if (!enabled) items else items.filter { it.isVertical == true }
            },
        )

        assertEquals(listOf(2, 3, 4), storyCalls)
        assertEquals(listOf(0, 1, 2), homeCalls)
        assertEquals(1, relatedCalls)
        assertTrue(result.appendItems.isEmpty())
        assertEquals(5, result.nextStoryDisplayId)
        assertEquals(3, result.nextHomeFeedCursor)
    }

    private fun video(
        bvid: String,
        ownerMid: Long,
        isVertical: Boolean,
        title: String = "Title $bvid",
    ) = RelatedVideo(
        bvid = bvid,
        aid = ownerMid * 10L,
        title = title,
        owner = Owner(mid = ownerMid, name = "UP $ownerMid"),
        isVertical = isVertical,
    )
}
