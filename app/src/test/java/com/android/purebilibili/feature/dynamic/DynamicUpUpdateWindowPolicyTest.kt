package com.android.purebilibili.feature.dynamic

import com.android.purebilibili.data.model.response.ArchiveMajor
import com.android.purebilibili.data.model.response.DynamicAuthorModule
import com.android.purebilibili.data.model.response.DynamicContentModule
import com.android.purebilibili.data.model.response.DynamicDesc
import com.android.purebilibili.data.model.response.DynamicItem
import com.android.purebilibili.data.model.response.DynamicMajor
import com.android.purebilibili.data.model.response.DynamicModules
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DynamicUpUpdateWindowPolicyTest {

    private fun dynamicItem(
        id: String,
        uid: Long,
        name: String,
        pubTs: Long,
        type: String = "DYNAMIC_TYPE_DRAW",
        videoTitle: String? = null,
        descText: String = "",
    ): DynamicItem = DynamicItem(
        id_str = id,
        type = type,
        modules = DynamicModules(
            module_author = DynamicAuthorModule(
                mid = uid,
                name = name,
                face = "https://example.com/$uid.jpg",
                pub_ts = pubTs,
                following = true,
            ),
            module_dynamic = DynamicContentModule(
                desc = descText.takeIf { it.isNotBlank() }?.let { DynamicDesc(text = it) },
                major = videoTitle?.let {
                    DynamicMajor(archive = ArchiveMajor(bvid = "BV$id", title = it))
                },
            ),
        ),
    )

    @Test
    fun presetRangeResolvesTodayMidnightAndMultiDayWindows() {
        val tz = TimeZone.getTimeZone("Asia/Shanghai")
        val nowCal = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 26, 21, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMs = nowCal.timeInMillis
        val nowSec = nowMs / 1000L

        val today = resolvePresetUpdateWindowRange(
            preset = DynamicUpUpdateWindowPreset.TODAY,
            nowMs = nowMs,
            timeZone = tz,
        )
        val midnightCal = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 26, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        assertEquals(midnightCal.timeInMillis / 1000L, today.startSec)
        assertEquals(nowSec, today.endSec)

        val last24h = resolvePresetUpdateWindowRange(
            preset = DynamicUpUpdateWindowPreset.LAST_24_HOURS,
            nowMs = nowMs,
            timeZone = tz,
        )
        assertEquals(nowSec - 24L * 3600L, last24h.startSec)

        val last7d = resolvePresetUpdateWindowRange(
            preset = DynamicUpUpdateWindowPreset.LAST_7_DAYS,
            nowMs = nowMs,
            timeZone = tz,
        )
        assertEquals(nowSec - 7L * 24L * 3600L, last7d.startSec)
    }

    @Test
    fun summaryPartitionsUpdatedAndNotUpdatedWithCountsAndCoverage() {
        val nowSec = 1_800_000_000L
        val range = DynamicUpUpdateWindowRange(startSec = nowSec - 86_400L, endSec = nowSec)

        val followed = listOf(
            SidebarUser(uid = 101L, name = "影视飓风", face = "f1", lastActiveTs = nowSec - 1_000L),
            SidebarUser(uid = 102L, name = "老师好我叫何同学", face = "f2", lastActiveTs = nowSec - 200_000L),
            SidebarUser(uid = 103L, name = "小约翰可汗", face = "f3", lastActiveTs = 0L, isPinned = true),
        )
        val items = listOf(
            dynamicItem("1", 101L, "影视飓风", nowSec - 1_000L, type = "DYNAMIC_TYPE_AV", videoTitle = "新视频A"),
            dynamicItem("2", 101L, "影视飓风", nowSec - 3_000L, type = "DYNAMIC_TYPE_DRAW", descText = "图文动态"),
            // 102 的动态早于窗口起始时间，不应算入已更新，但可用于覆盖边界与最近活跃时间
            dynamicItem("3", 102L, "老师好我叫何同学", nowSec - 100_000L, type = "DYNAMIC_TYPE_AV", videoTitle = "旧视频"),
        )

        val summary = buildDynamicUpUpdateWindowSummary(
            timelineItems = items,
            followedUsers = followed,
            range = range,
            contentScope = DynamicUpUpdateContentScope.ALL,
            hasMoreTimeline = true,
            uplistUpdateMids = setOf(101L),
        )

        assertTrue(summary.coversWindowStart)
        assertEquals(listOf(101L), summary.updatedEntries.map { it.uid })
        assertEquals(2, summary.updatedEntries.first().updateCount)
        assertEquals(1, summary.updatedEntries.first().videoUpdateCount)
        assertEquals("新视频A", summary.updatedEntries.first().latestUpdatePreview)
        assertTrue(summary.updatedEntries.first().hasUnreadDot)

        // 未更新列表置顶优先，其次按最近活跃时间
        assertEquals(listOf(103L, 102L), summary.notUpdatedEntries.map { it.uid })
        assertEquals(nowSec - 100_000L, summary.notUpdatedEntries[1].lastKnownActiveTs)
    }

    @Test
    fun videoScopeAndFollowGroupFilterRestrictBothUpdatedAndNotUpdated() {
        val nowSec = 1_800_000_000L
        val range = DynamicUpUpdateWindowRange(startSec = nowSec - 86_400L, endSec = nowSec)

        val followed = listOf(
            SidebarUser(uid = 1L, name = "UP_A", face = "f1"),
            SidebarUser(uid = 2L, name = "UP_B", face = "f2"),
            SidebarUser(uid = 3L, name = "UP_C", face = "f3"),
        )
        val items = listOf(
            dynamicItem("10", 1L, "UP_A", nowSec - 600L, type = "DYNAMIC_TYPE_DRAW", descText = "纯图文"),
            dynamicItem("11", 2L, "UP_B", nowSec - 1_200L, type = "DYNAMIC_TYPE_AV", videoTitle = "视频投稿"),
            dynamicItem("12", 3L, "UP_C", nowSec - 1_800L, type = "DYNAMIC_TYPE_AV", videoTitle = "分组外视频"),
        )

        val summary = buildDynamicUpUpdateWindowSummary(
            timelineItems = items,
            followedUsers = followed,
            range = range,
            contentScope = DynamicUpUpdateContentScope.VIDEO,
            hasMoreTimeline = true,
            selectedGroupMemberMids = setOf(1L, 2L),
        )

        assertFalse(summary.coversWindowStart)
        assertEquals(listOf(2L), summary.updatedEntries.map { it.uid })
        assertEquals(listOf(1L), summary.notUpdatedEntries.map { it.uid })
        assertEquals(2, summary.totalTrackedUps)
    }

    @Test
    fun formatUpdateWindowTimestampHandlesTodayYesterdayAndDates() {
        val tz = TimeZone.getTimeZone("Asia/Shanghai")
        val nowCal = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 26, 21, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayTs = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 26, 9, 5, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis / 1000L
        val yesterdayTs = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 25, 18, 45, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis / 1000L
        val earlierTs = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 20, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis / 1000L

        assertEquals("今天 09:05", formatUpdateWindowTimestamp(todayTs, nowCal.timeInMillis, tz))
        assertEquals("昨天 18:45", formatUpdateWindowTimestamp(yesterdayTs, nowCal.timeInMillis, tz))
        assertEquals("12-20 12:00", formatUpdateWindowTimestamp(earlierTs, nowCal.timeInMillis, tz))
    }
}
