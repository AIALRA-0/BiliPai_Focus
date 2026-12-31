package com.android.purebilibili.feature.dynamic

import androidx.compose.runtime.Immutable
import com.android.purebilibili.data.model.response.DynamicItem
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

internal const val DYNAMIC_UPDATE_WINDOW_DEFAULT_BATCH_PAGES = 6

internal enum class DynamicUpUpdateWindowPreset(val label: String) {
    TODAY("今天"),
    LAST_24_HOURS("近 24 小时"),
    LAST_3_DAYS("近 3 天"),
    LAST_7_DAYS("近 7 天"),
    CUSTOM("自定义"),
}

internal enum class DynamicUpUpdateContentScope(
    val label: String,
    val requestType: String,
) {
    ALL("全部动态", "all"),
    VIDEO("仅视频投稿", "video"),
}

internal enum class DynamicUpUpdateStatusTab(val label: String) {
    UPDATED("已更新"),
    NOT_UPDATED("未更新"),
}

@Immutable
internal data class DynamicUpUpdateWindowRange(
    val startSec: Long,
    val endSec: Long,
) {
    val normalizedStartSec: Long get() = minOf(startSec, endSec)
    val normalizedEndSec: Long get() = maxOf(startSec, endSec)
}

@Immutable
internal data class DynamicUpUpdateWindowEntry(
    val uid: Long,
    val name: String,
    val face: String,
    val isLive: Boolean = false,
    val isPinned: Boolean = false,
    val hasUnreadDot: Boolean = false,
    val updatedInWindow: Boolean = false,
    val updateCount: Int = 0,
    val videoUpdateCount: Int = 0,
    val latestUpdateTs: Long = 0L,
    val latestUpdatePreview: String = "",
    val latestUpdateIsVideo: Boolean = false,
    val lastKnownActiveTs: Long = 0L,
)

@Immutable
internal data class DynamicUpUpdateWindowSummary(
    val updatedEntries: ImmutableList<DynamicUpUpdateWindowEntry> = persistentListOf(),
    val notUpdatedEntries: ImmutableList<DynamicUpUpdateWindowEntry> = persistentListOf(),
    val oldestLoadedTs: Long = 0L,
    val coversWindowStart: Boolean = false,
    val totalTrackedUps: Int = 0,
)

@Immutable
internal data class DynamicTimelineWindowScanState(
    val isScanning: Boolean = false,
    val requestType: String = "all",
    val pagesScanned: Int = 0,
    val maxPages: Int = DYNAMIC_UPDATE_WINDOW_DEFAULT_BATCH_PAGES,
    val error: String? = null,
)

internal fun resolvePresetUpdateWindowRange(
    preset: DynamicUpUpdateWindowPreset,
    nowMs: Long = System.currentTimeMillis(),
    timeZone: TimeZone = TimeZone.getDefault(),
    customRange: DynamicUpUpdateWindowRange? = null,
): DynamicUpUpdateWindowRange {
    val nowSec = (nowMs / 1000L).coerceAtLeast(0L)
    return when (preset) {
        DynamicUpUpdateWindowPreset.TODAY -> {
            val cal = Calendar.getInstance(timeZone).apply {
                timeInMillis = nowMs
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            DynamicUpUpdateWindowRange(
                startSec = (cal.timeInMillis / 1000L).coerceAtLeast(0L),
                endSec = nowSec,
            )
        }
        DynamicUpUpdateWindowPreset.LAST_24_HOURS -> DynamicUpUpdateWindowRange(
            startSec = (nowSec - 24L * 3600L).coerceAtLeast(0L),
            endSec = nowSec,
        )
        DynamicUpUpdateWindowPreset.LAST_3_DAYS -> DynamicUpUpdateWindowRange(
            startSec = (nowSec - 3L * 24L * 3600L).coerceAtLeast(0L),
            endSec = nowSec,
        )
        DynamicUpUpdateWindowPreset.LAST_7_DAYS -> DynamicUpUpdateWindowRange(
            startSec = (nowSec - 7L * 24L * 3600L).coerceAtLeast(0L),
            endSec = nowSec,
        )
        DynamicUpUpdateWindowPreset.CUSTOM -> {
            val raw = customRange ?: DynamicUpUpdateWindowRange(
                startSec = (nowSec - 24L * 3600L).coerceAtLeast(0L),
                endSec = nowSec,
            )
            DynamicUpUpdateWindowRange(
                startSec = raw.normalizedStartSec,
                endSec = raw.normalizedEndSec,
            )
        }
    }
}

internal fun resolveOldestTimelineTimestampSec(items: List<DynamicItem>): Long {
    var oldest = Long.MAX_VALUE
    for (item in items) {
        val ts = item.modules.module_author?.pub_ts ?: 0L
        if (ts > 0L && ts < oldest) {
            oldest = ts
        }
    }
    return if (oldest == Long.MAX_VALUE) 0L else oldest
}

internal fun isDynamicItemVideoUpdate(item: DynamicItem): Boolean {
    if (item.type == "DYNAMIC_TYPE_AV") return true
    return item.modules.module_dynamic?.major?.archive != null
}

internal fun extractDynamicUpdatePreview(item: DynamicItem): String {
    val dynamic = item.modules.module_dynamic
    val major = dynamic?.major
    val candidates = listOf(
        major?.archive?.title,
        major?.ugc_season?.archive?.title,
        major?.opus?.title,
        major?.article?.title,
        dynamic?.desc?.text,
        major?.opus?.summary?.text,
        item.orig?.modules?.module_dynamic?.major?.archive?.title,
        item.orig?.modules?.module_dynamic?.desc?.text,
    )
    return candidates
        .firstOrNull { !it.isNullOrBlank() }
        ?.replace('\n', ' ')
        ?.replace('\r', ' ')
        ?.trim()
        .orEmpty()
}

private class UpUpdateAccumulator(
    var uid: Long,
    var name: String,
    var face: String,
    var updateCount: Int = 0,
    var videoUpdateCount: Int = 0,
    var latestUpdateTs: Long = 0L,
    var latestUpdatePreview: String = "",
    var latestUpdateIsVideo: Boolean = false,
)

/**
 * 在单次 O(N + M) 遍历中汇总指定时间段内每个关注 UP 主（或所选分组内 UP 主）的更新状态。
 * - 不发起额外网络请求，直接基于已加载的时间线与关注列表计算；
 * - 同时计算时间线覆盖边界 [DynamicUpUpdateWindowSummary.coversWindowStart]，供界面明确告知是否需要继续加载更早动态。
 */
internal fun buildDynamicUpUpdateWindowSummary(
    timelineItems: List<DynamicItem>,
    followedUsers: List<SidebarUser>,
    range: DynamicUpUpdateWindowRange,
    contentScope: DynamicUpUpdateContentScope,
    hasMoreTimeline: Boolean,
    selectedGroupMemberMids: Set<Long>? = null,
    uplistUpdateMids: Set<Long> = emptySet(),
    query: String = "",
): DynamicUpUpdateWindowSummary {
    val startSec = range.normalizedStartSec
    val endSec = range.normalizedEndSec
    val videoOnly = contentScope == DynamicUpUpdateContentScope.VIDEO
    val oldestLoadedTs = resolveOldestTimelineTimestampSec(timelineItems)
    val coversWindowStart = !hasMoreTimeline || (oldestLoadedTs in 1L..startSec)

    val updatesByUid = HashMap<Long, UpUpdateAccumulator>()
    val latestKnownTsByUid = HashMap<Long, Long>()

    for (item in timelineItems) {
        if (!isDynamicItemRealUser(item)) continue
        val author = item.modules.module_author ?: continue
        val mid = author.mid
        if (mid <= 0L) continue
        if (selectedGroupMemberMids != null && mid !in selectedGroupMemberMids) continue

        val pubTs = author.pub_ts
        val isVideo = isDynamicItemVideoUpdate(item)
        if (pubTs > 0L) {
            val prevKnown = latestKnownTsByUid[mid] ?: 0L
            if (pubTs > prevKnown) {
                latestKnownTsByUid[mid] = pubTs
            }
        }
        if (videoOnly && !isVideo) continue
        if (pubTs <= 0L || pubTs < startSec || pubTs > endSec) continue

        val preview = extractDynamicUpdatePreview(item)
        val acc = updatesByUid[mid]
        if (acc == null) {
            updatesByUid[mid] = UpUpdateAccumulator(
                uid = mid,
                name = author.name,
                face = author.face,
                updateCount = 1,
                videoUpdateCount = if (isVideo) 1 else 0,
                latestUpdateTs = pubTs,
                latestUpdatePreview = preview,
                latestUpdateIsVideo = isVideo,
            )
        } else {
            acc.updateCount += 1
            if (isVideo) acc.videoUpdateCount += 1
            if (pubTs > acc.latestUpdateTs) {
                acc.latestUpdateTs = pubTs
                if (preview.isNotBlank()) acc.latestUpdatePreview = preview
                acc.latestUpdateIsVideo = isVideo
            } else if (acc.latestUpdatePreview.isBlank() && preview.isNotBlank()) {
                acc.latestUpdatePreview = preview
            }
            if (acc.name.isBlank() && author.name.isNotBlank()) acc.name = author.name
            if (acc.face.isBlank() && author.face.isNotBlank()) acc.face = author.face
        }
    }

    val normalizedQuery = query.trim()
    val seenUids = HashSet<Long>(followedUsers.size + updatesByUid.size)
    val updated = ArrayList<DynamicUpUpdateWindowEntry>(updatesByUid.size)
    val notUpdated = ArrayList<DynamicUpUpdateWindowEntry>()

    for (user in followedUsers) {
        val mid = user.uid
        if (mid <= 0L || !seenUids.add(mid)) continue
        if (selectedGroupMemberMids != null && mid !in selectedGroupMemberMids) continue

        val acc = updatesByUid[mid]
        val displayName = user.name.ifBlank { acc?.name.orEmpty() }
        if (normalizedQuery.isNotEmpty() && !displayName.contains(normalizedQuery, ignoreCase = true)) {
            continue
        }
        val knownTs = maxOf(user.lastActiveTs, latestKnownTsByUid[mid] ?: 0L)
        if (acc != null) {
            updated.add(
                DynamicUpUpdateWindowEntry(
                    uid = mid,
                    name = displayName,
                    face = user.face.ifBlank { acc.face },
                    isLive = user.isLive,
                    isPinned = user.isPinned,
                    hasUnreadDot = mid in uplistUpdateMids,
                    updatedInWindow = true,
                    updateCount = acc.updateCount,
                    videoUpdateCount = acc.videoUpdateCount,
                    latestUpdateTs = acc.latestUpdateTs,
                    latestUpdatePreview = acc.latestUpdatePreview,
                    latestUpdateIsVideo = acc.latestUpdateIsVideo,
                    lastKnownActiveTs = knownTs,
                )
            )
        } else {
            notUpdated.add(
                DynamicUpUpdateWindowEntry(
                    uid = mid,
                    name = displayName,
                    face = user.face,
                    isLive = user.isLive,
                    isPinned = user.isPinned,
                    hasUnreadDot = mid in uplistUpdateMids,
                    updatedInWindow = false,
                    lastKnownActiveTs = knownTs,
                )
            )
        }
    }

    // 关注列表仍在分批补齐时，把时间段内已在动态流中出现的真实 UP 也纳入已更新列表，避免漏项。
    for ((mid, acc) in updatesByUid) {
        if (!seenUids.add(mid)) continue
        if (normalizedQuery.isNotEmpty() && !acc.name.contains(normalizedQuery, ignoreCase = true)) {
            continue
        }
        updated.add(
            DynamicUpUpdateWindowEntry(
                uid = mid,
                name = acc.name,
                face = acc.face,
                hasUnreadDot = mid in uplistUpdateMids,
                updatedInWindow = true,
                updateCount = acc.updateCount,
                videoUpdateCount = acc.videoUpdateCount,
                latestUpdateTs = acc.latestUpdateTs,
                latestUpdatePreview = acc.latestUpdatePreview,
                latestUpdateIsVideo = acc.latestUpdateIsVideo,
                lastKnownActiveTs = acc.latestUpdateTs,
            )
        )
    }

    updated.sortWith(
        compareByDescending<DynamicUpUpdateWindowEntry> { it.latestUpdateTs }
            .thenByDescending { it.updateCount }
            .thenBy { it.uid }
    )
    notUpdated.sortWith(
        compareByDescending<DynamicUpUpdateWindowEntry> { it.isPinned }
            .thenByDescending { it.lastKnownActiveTs }
            .thenBy { it.name.lowercase(Locale.ROOT) }
            .thenBy { it.uid }
    )

    return DynamicUpUpdateWindowSummary(
        updatedEntries = updated.toImmutableList(),
        notUpdatedEntries = notUpdated.toImmutableList(),
        oldestLoadedTs = oldestLoadedTs,
        coversWindowStart = coversWindowStart,
        totalTrackedUps = updated.size + notUpdated.size,
    )
}

internal fun formatUpdateWindowTimestamp(
    timestampSec: Long,
    nowMs: Long = System.currentTimeMillis(),
    timeZone: TimeZone = TimeZone.getDefault(),
): String {
    if (timestampSec <= 0L) return ""
    val nowCal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMs }
    val targetCal = Calendar.getInstance(timeZone).apply { timeInMillis = timestampSec * 1000L }

    val nowYear = nowCal.get(Calendar.YEAR)
    val nowDay = nowCal.get(Calendar.DAY_OF_YEAR)
    val targetYear = targetCal.get(Calendar.YEAR)
    val targetDay = targetCal.get(Calendar.DAY_OF_YEAR)
    val hour = targetCal.get(Calendar.HOUR_OF_DAY)
    val minute = targetCal.get(Calendar.MINUTE)
    val month = targetCal.get(Calendar.MONTH) + 1
    val dayOfMonth = targetCal.get(Calendar.DAY_OF_MONTH)

    if (targetYear == nowYear && targetDay == nowDay) {
        return String.format(Locale.ROOT, "今天 %02d:%02d", hour, minute)
    }
    val yesterdayCal = (nowCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
    if (targetYear == yesterdayCal.get(Calendar.YEAR) &&
        targetDay == yesterdayCal.get(Calendar.DAY_OF_YEAR)
    ) {
        return String.format(Locale.ROOT, "昨天 %02d:%02d", hour, minute)
    }
    return if (targetYear == nowYear) {
        String.format(Locale.ROOT, "%02d-%02d %02d:%02d", month, dayOfMonth, hour, minute)
    } else {
        String.format(Locale.ROOT, "%04d-%02d-%02d %02d:%02d", targetYear, month, dayOfMonth, hour, minute)
    }
}

internal fun formatUpdateWindowCompactDate(
    timestampSec: Long,
    nowMs: Long = System.currentTimeMillis(),
    timeZone: TimeZone = TimeZone.getDefault(),
): String {
    if (timestampSec <= 0L) return ""
    val nowCal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMs }
    val targetCal = Calendar.getInstance(timeZone).apply { timeInMillis = timestampSec * 1000L }
    val month = targetCal.get(Calendar.MONTH) + 1
    val day = targetCal.get(Calendar.DAY_OF_MONTH)
    val hour = targetCal.get(Calendar.HOUR_OF_DAY)
    val minute = targetCal.get(Calendar.MINUTE)
    return if (targetCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR)) {
        String.format(Locale.ROOT, "%02d-%02d %02d:%02d", month, day, hour, minute)
    } else {
        String.format(Locale.ROOT, "%04d-%02d-%02d", targetCal.get(Calendar.YEAR), month, day)
    }
}
