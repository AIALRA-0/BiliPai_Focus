package com.android.purebilibili.feature.dynamic.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.android.purebilibili.core.ui.AppContentColors
import com.android.purebilibili.core.ui.AppModalBottomSheet
import com.android.purebilibili.core.ui.AppShapes
import com.android.purebilibili.core.ui.AppSpacingTokens
import com.android.purebilibili.core.ui.AppSurfaceTokens
import com.android.purebilibili.core.ui.ContainerLevel
import com.android.purebilibili.core.ui.components.AppFilterChip
import com.android.purebilibili.core.ui.components.AppHorizontalDivider
import com.android.purebilibili.core.ui.components.AppLazyColumn
import com.android.purebilibili.core.ui.components.AppLiquidAwareSearchField
import com.android.purebilibili.core.ui.components.AppSegmentOption
import com.android.purebilibili.core.ui.components.AppText
import com.android.purebilibili.core.ui.components.AppTextButton
import com.android.purebilibili.core.ui.components.AppThemeAdaptiveTabRow
import com.android.purebilibili.core.ui.components.PageAwareAsyncImage
import com.android.purebilibili.core.ui.components.appActionClickable
import com.android.purebilibili.data.model.response.DynamicItem
import com.android.purebilibili.data.model.response.RelationTagItem
import com.android.purebilibili.feature.dynamic.DYNAMIC_UPDATE_WINDOW_DEFAULT_BATCH_PAGES
import com.android.purebilibili.feature.dynamic.DynamicTimelineWindowScanState
import com.android.purebilibili.feature.dynamic.DynamicUpUpdateContentScope
import com.android.purebilibili.feature.dynamic.DynamicUpUpdateStatusTab
import com.android.purebilibili.feature.dynamic.DynamicUpUpdateWindowEntry
import com.android.purebilibili.feature.dynamic.DynamicUpUpdateWindowPreset
import com.android.purebilibili.feature.dynamic.DynamicUpUpdateWindowRange
import com.android.purebilibili.feature.dynamic.DynamicUpUpdateWindowSummary
import com.android.purebilibili.feature.dynamic.SidebarUser
import com.android.purebilibili.feature.dynamic.buildDynamicUpUpdateWindowSummary
import com.android.purebilibili.feature.dynamic.formatUpdateWindowCompactDate
import com.android.purebilibili.feature.dynamic.formatUpdateWindowTimestamp
import com.android.purebilibili.feature.dynamic.resolveDynamicSidebarUserAvatarUrl
import com.android.purebilibili.feature.dynamic.resolveOldestTimelineTimestampSec
import com.android.purebilibili.feature.dynamic.resolvePresetUpdateWindowRange
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DynamicUpUpdateWindowSheet(
    allTimelineItems: List<DynamicItem>,
    allTimelineHasMore: Boolean,
    videoTimelineItems: List<DynamicItem>,
    videoTimelineHasMore: Boolean,
    followedUsers: List<SidebarUser>,
    isLoadingFollowings: Boolean,
    uplistUpdateMids: Set<Long>,
    followGroups: List<RelationTagItem>,
    selectedFollowGroupTagId: Long?,
    selectedGroupMemberMids: Set<Long>?,
    isLoadingGroupMembers: Boolean,
    scanState: DynamicTimelineWindowScanState,
    onSelectFollowGroup: (Long?) -> Unit,
    onScanTimeline: (requestType: String, targetStartSec: Long, maxPages: Int) -> Unit,
    onCancelScan: () -> Unit,
    onSelectAuthor: (uid: Long, preferVideoTab: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val openNowMs = remember { System.currentTimeMillis() }
    var preset by remember { mutableStateOf(DynamicUpUpdateWindowPreset.LAST_24_HOURS) }
    var customRange by remember {
        mutableStateOf(
            resolvePresetUpdateWindowRange(DynamicUpUpdateWindowPreset.LAST_24_HOURS, openNowMs)
        )
    }
    var contentScope by remember { mutableStateOf(DynamicUpUpdateContentScope.ALL) }
    var statusTab by remember { mutableStateOf(DynamicUpUpdateStatusTab.UPDATED) }
    var searchQuery by remember { mutableStateOf("") }
    var editingCustomStart by remember { mutableStateOf(false) }
    var editingCustomEnd by remember { mutableStateOf(false) }

    val activeRange = remember(preset, customRange, openNowMs) {
        resolvePresetUpdateWindowRange(
            preset = preset,
            nowMs = openNowMs,
            customRange = customRange,
        )
    }
    val activeItems = if (contentScope == DynamicUpUpdateContentScope.VIDEO) {
        videoTimelineItems
    } else {
        allTimelineItems
    }
    val activeHasMore = if (contentScope == DynamicUpUpdateContentScope.VIDEO) {
        videoTimelineHasMore
    } else {
        allTimelineHasMore
    }

    // 面板关闭时立即取消在途时间线扫描，避免离场后继续消耗流量与电耗。
    DisposableEffect(Unit) {
        onDispose { onCancelScan() }
    }

    // 切换时间段或内容范围时，若已加载时间线尚未覆盖到起始时间，自动按批次补齐。
    LaunchedEffect(activeRange.normalizedStartSec, contentScope) {
        val oldestTs = resolveOldestTimelineTimestampSec(activeItems)
        val alreadyCovered = !activeHasMore || (oldestTs in 1L..activeRange.normalizedStartSec)
        if (!alreadyCovered || activeItems.isEmpty()) {
            onScanTimeline(
                contentScope.requestType,
                activeRange.normalizedStartSec,
                DYNAMIC_UPDATE_WINDOW_DEFAULT_BATCH_PAGES,
            )
        }
    }

    val summary by produceState(
        initialValue = DynamicUpUpdateWindowSummary(),
        key1 = activeItems,
        key2 = followedUsers,
        key3 = Triple(activeRange, contentScope, activeHasMore),
        key4 = Triple(selectedGroupMemberMids, uplistUpdateMids, searchQuery),
    ) {
        value = withContext(Dispatchers.Default) {
            buildDynamicUpUpdateWindowSummary(
                timelineItems = activeItems,
                followedUsers = followedUsers,
                range = activeRange,
                contentScope = contentScope,
                hasMoreTimeline = activeHasMore,
                selectedGroupMemberMids = selectedGroupMemberMids,
                uplistUpdateMids = uplistUpdateMids,
                query = searchQuery,
            )
        }
    }

    val displayedEntries = if (statusTab == DynamicUpUpdateStatusTab.UPDATED) {
        summary.updatedEntries
    } else {
        summary.notUpdatedEntries
    }
    val listState = rememberLazyListState()
    LaunchedEffect(statusTab, preset, contentScope, selectedFollowGroupTagId) {
        listState.scrollToItem(0)
    }

    AppModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacingTokens.Large)
                .navigationBarsPadding()
                .padding(bottom = AppSpacingTokens.Medium),
            verticalArrangement = Arrangement.spacedBy(AppSpacingTokens.Small),
        ) {
            DynamicUpUpdateWindowHeader(
                updatedCount = summary.updatedEntries.size,
                totalCount = summary.totalTrackedUps,
                onDismiss = onDismiss,
            )

            DynamicUpUpdateWindowControls(
                preset = preset,
                activeRange = activeRange,
                nowMs = openNowMs,
                contentScope = contentScope,
                followGroups = followGroups,
                selectedFollowGroupTagId = selectedFollowGroupTagId,
                isLoadingGroupMembers = isLoadingGroupMembers,
                onSelectPreset = { next ->
                    preset = next
                    if (next == DynamicUpUpdateWindowPreset.CUSTOM) {
                        editingCustomStart = true
                    }
                },
                onEditCustomStart = { editingCustomStart = true },
                onEditCustomEnd = { editingCustomEnd = true },
                onSelectContentScope = { contentScope = it },
                onSelectFollowGroup = onSelectFollowGroup,
            )

            DynamicUpUpdateWindowCoverageBanner(
                summary = summary,
                hasMoreTimeline = activeHasMore,
                isLoadingFollowings = isLoadingFollowings,
                isLoadingGroupMembers = isLoadingGroupMembers,
                scanState = scanState,
                activeRequestType = contentScope.requestType,
                nowMs = openNowMs,
                onContinueScan = {
                    onScanTimeline(
                        contentScope.requestType,
                        activeRange.normalizedStartSec,
                        DYNAMIC_UPDATE_WINDOW_DEFAULT_BATCH_PAGES,
                    )
                },
                onCancelScan = onCancelScan,
            )

            val tabOptions = remember(summary.updatedEntries.size, summary.notUpdatedEntries.size) {
                listOf(
                    AppSegmentOption(
                        DynamicUpUpdateStatusTab.UPDATED,
                        "${DynamicUpUpdateStatusTab.UPDATED.label} (${summary.updatedEntries.size})",
                    ),
                    AppSegmentOption(
                        DynamicUpUpdateStatusTab.NOT_UPDATED,
                        "${DynamicUpUpdateStatusTab.NOT_UPDATED.label} (${summary.notUpdatedEntries.size})",
                    ),
                )
            }
            AppThemeAdaptiveTabRow(
                role = com.android.purebilibili.core.ui.components.AppTabRowRole.SECONDARY,
                options = tabOptions,
                selectedValue = statusTab,
                onSelectionChange = { statusTab = it },
                modifier = Modifier.fillMaxWidth(),
                height = 38.dp,
                indicatorHeight = 32.dp,
            )

            AppLiquidAwareSearchField(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                placeholder = "筛选当前列表中的 UP 主",
                compactHeight = 38.dp,
                inheritPopupGlass = true,
                modifier = Modifier.fillMaxWidth(),
            )

            AppHorizontalDivider()

            if (displayedEntries.isEmpty()) {
                DynamicUpUpdateWindowEmptyState(
                    statusTab = statusTab,
                    hasSearchQuery = searchQuery.isNotBlank(),
                    isScanning = scanState.isScanning || isLoadingFollowings || isLoadingGroupMembers,
                    coversWindowStart = summary.coversWindowStart,
                    hasMoreTimeline = activeHasMore,
                    onContinueScan = {
                        onScanTimeline(
                            contentScope.requestType,
                            activeRange.normalizedStartSec,
                            DYNAMIC_UPDATE_WINDOW_DEFAULT_BATCH_PAGES,
                        )
                    },
                )
            } else {
                AppLazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 420.dp),
                    contentPadding = PaddingValues(bottom = AppSpacingTokens.Small),
                ) {
                    items(
                        items = displayedEntries,
                        key = { it.uid },
                        contentType = { "up_update_entry" },
                    ) { entry ->
                        DynamicUpUpdateWindowRow(
                            entry = entry,
                            contentScope = contentScope,
                            nowMs = openNowMs,
                            onClick = {
                                onSelectAuthor(
                                    entry.uid,
                                    contentScope == DynamicUpUpdateContentScope.VIDEO,
                                )
                            },
                        )
                    }
                }
            }
        }
    }

    if (editingCustomStart) {
        DynamicDateTimeDialog(
            title = "选择开始时间",
            initialMillis = activeRange.normalizedStartSec * 1000L,
            onDismiss = { editingCustomStart = false },
            onConfirm = { pickedMs ->
                editingCustomStart = false
                val pickedSec = (pickedMs / 1000L).coerceAtLeast(0L)
                val endSec = maxOf(customRange.normalizedEndSec, pickedSec)
                customRange = DynamicUpUpdateWindowRange(startSec = pickedSec, endSec = endSec)
                preset = DynamicUpUpdateWindowPreset.CUSTOM
            },
        )
    }
    if (editingCustomEnd) {
        DynamicDateTimeDialog(
            title = "选择结束时间",
            initialMillis = activeRange.normalizedEndSec * 1000L,
            onDismiss = { editingCustomEnd = false },
            onConfirm = { pickedMs ->
                editingCustomEnd = false
                val pickedSec = (pickedMs / 1000L).coerceAtLeast(0L)
                val startSec = minOf(customRange.normalizedStartSec, pickedSec)
                customRange = DynamicUpUpdateWindowRange(startSec = startSec, endSec = pickedSec)
                preset = DynamicUpUpdateWindowPreset.CUSTOM
            },
        )
    }
}

@Composable
private fun DynamicUpUpdateWindowHeader(
    updatedCount: Int,
    totalCount: Int,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            AppText(
                text = "UP 主更新段",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = AppContentColors.primaryText(),
            )
            if (totalCount > 0) {
                AppText(
                    text = "时段内已更新 $updatedCount / 共 $totalCount 位 UP 主",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppContentColors.secondaryText(),
                )
            }
        }
        AppTextButton(onClick = onDismiss) {
            AppText("关闭")
        }
    }
}

@Composable
private fun DynamicUpUpdateWindowControls(
    preset: DynamicUpUpdateWindowPreset,
    activeRange: DynamicUpUpdateWindowRange,
    nowMs: Long,
    contentScope: DynamicUpUpdateContentScope,
    followGroups: List<RelationTagItem>,
    selectedFollowGroupTagId: Long?,
    isLoadingGroupMembers: Boolean,
    onSelectPreset: (DynamicUpUpdateWindowPreset) -> Unit,
    onEditCustomStart: () -> Unit,
    onEditCustomEnd: () -> Unit,
    onSelectContentScope: (DynamicUpUpdateContentScope) -> Unit,
    onSelectFollowGroup: (Long?) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacingTokens.ExtraSmall),
    ) {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(DynamicUpUpdateWindowPreset.entries, key = { it.name }) { item ->
                AppFilterChip(
                    selected = preset == item,
                    onClick = { onSelectPreset(item) },
                    label = { AppText(item.label) },
                )
            }
        }

        if (preset == DynamicUpUpdateWindowPreset.CUSTOM) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppFilterChip(
                    selected = true,
                    onClick = onEditCustomStart,
                    label = {
                        AppText(
                            text = "始 ${formatUpdateWindowCompactDate(activeRange.normalizedStartSec, nowMs)}",
                            maxLines = 1,
                        )
                    },
                )
                AppText(
                    text = "至",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppContentColors.secondaryText(),
                )
                AppFilterChip(
                    selected = true,
                    onClick = onEditCustomEnd,
                    label = {
                        AppText(
                            text = "终 ${formatUpdateWindowCompactDate(activeRange.normalizedEndSec, nowMs)}",
                            maxLines = 1,
                        )
                    },
                )
            }
        }

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(DynamicUpUpdateContentScope.entries, key = { it.name }) { scopeItem ->
                AppFilterChip(
                    selected = contentScope == scopeItem,
                    onClick = { onSelectContentScope(scopeItem) },
                    label = { AppText(scopeItem.label) },
                )
            }
            if (followGroups.isNotEmpty()) {
                item(key = "group_all") {
                    AppFilterChip(
                        selected = selectedFollowGroupTagId == null,
                        onClick = { onSelectFollowGroup(null) },
                        label = { AppText("全部分组") },
                    )
                }
                items(followGroups, key = { it.tagid }) { tag ->
                    AppFilterChip(
                        selected = selectedFollowGroupTagId == tag.tagid,
                        onClick = {
                            val next = if (selectedFollowGroupTagId == tag.tagid) null else tag.tagid
                            onSelectFollowGroup(next)
                        },
                        label = {
                            AppText(
                                if (isLoadingGroupMembers && selectedFollowGroupTagId == tag.tagid) {
                                    "${tag.name}…"
                                } else {
                                    tag.name
                                }
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun DynamicUpUpdateWindowCoverageBanner(
    summary: DynamicUpUpdateWindowSummary,
    hasMoreTimeline: Boolean,
    isLoadingFollowings: Boolean,
    isLoadingGroupMembers: Boolean,
    scanState: DynamicTimelineWindowScanState,
    activeRequestType: String,
    nowMs: Long,
    onContinueScan: () -> Unit,
    onCancelScan: () -> Unit,
) {
    val scanningThisScope = scanState.isScanning && scanState.requestType == activeRequestType
    val scopeError = scanState.error?.takeIf { scanState.requestType == activeRequestType }
    val needsMoreHistory = !summary.coversWindowStart && hasMoreTimeline

    if (!scanningThisScope && scopeError == null && !needsMoreHistory && !isLoadingFollowings && !isLoadingGroupMembers) {
        return
    }

    val containerShape = AppShapes.container(ContainerLevel.Card)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(containerShape)
            .background(AppSurfaceTokens.cardContainer())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val statusText = when {
                scanningThisScope -> {
                    val covered = summary.oldestLoadedTs.takeIf { it > 0L }
                        ?.let { "，已覆盖至 ${formatUpdateWindowCompactDate(it, nowMs)}" }
                        .orEmpty()
                    "正在扫描更早动态（第 ${scanState.pagesScanned.coerceAtLeast(1)}/${scanState.maxPages} 页$covered）"
                }
                scopeError != null -> "加载更早动态失败：$scopeError"
                isLoadingGroupMembers -> "正在加载所选分组成员…"
                isLoadingFollowings -> "正在同步完整关注列表…"
                needsMoreHistory -> {
                    val covered = summary.oldestLoadedTs.takeIf { it > 0L }
                        ?.let { formatUpdateWindowCompactDate(it, nowMs) }
                        ?: "当前页"
                    "当前已覆盖至 $covered，更早动态尚未加载"
                }
                else -> ""
            }
            AppText(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                color = if (scopeError != null) AppContentColors.error() else AppContentColors.secondaryText(),
                modifier = Modifier.weight(1f),
            )
            when {
                scanningThisScope -> {
                    AppTextButton(onClick = onCancelScan) { AppText("停止") }
                }
                scopeError != null -> {
                    AppTextButton(onClick = onContinueScan) { AppText("重试") }
                }
                needsMoreHistory -> {
                    AppTextButton(onClick = onContinueScan) { AppText("继续加载") }
                }
            }
        }
        if (scanningThisScope) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = AppContentColors.accent(),
            )
        }
    }
}

@Composable
private fun DynamicUpUpdateWindowRow(
    entry: DynamicUpUpdateWindowEntry,
    contentScope: DynamicUpUpdateContentScope,
    nowMs: Long,
    onClick: () -> Unit,
) {
    val timeLabel = remember(entry.updatedInWindow, entry.latestUpdateTs, entry.lastKnownActiveTs, nowMs) {
        when {
            entry.updatedInWindow -> formatUpdateWindowTimestamp(entry.latestUpdateTs, nowMs)
            entry.lastKnownActiveTs > 0L -> "活跃 ${formatUpdateWindowCompactDate(entry.lastKnownActiveTs, nowMs)}"
            else -> "暂无记录"
        }
    }
    val subtitleText = remember(entry, contentScope) {
        if (entry.updatedInWindow) {
            val countPrefix = when {
                contentScope == DynamicUpUpdateContentScope.VIDEO -> "投稿 ${entry.videoUpdateCount} 条"
                entry.videoUpdateCount > 0 && entry.updateCount == entry.videoUpdateCount ->
                    "投稿 ${entry.videoUpdateCount} 条"
                entry.videoUpdateCount > 0 ->
                    "更新 ${entry.updateCount} 条（含 ${entry.videoUpdateCount} 个视频）"
                else -> "更新 ${entry.updateCount} 条"
            }
            if (entry.latestUpdatePreview.isNotBlank()) {
                "$countPrefix · ${entry.latestUpdatePreview}"
            } else {
                countPrefix
            }
        } else {
            "所选时段内未更新"
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .appActionClickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(42.dp)) {
            PageAwareAsyncImage(
                model = resolveDynamicSidebarUserAvatarUrl(entry.face).ifEmpty { null },
                contentDescription = null,
                modifier = Modifier
                    .size(40.dp)
                    .align(Alignment.Center)
                    .clip(CircleShape)
                    .then(
                        if (entry.isLive) {
                            Modifier.border(1.5.dp, AppContentColors.accent(), CircleShape)
                        } else {
                            Modifier
                        }
                    ),
            )
            if (entry.hasUnreadDot) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .align(Alignment.TopEnd)
                        .clip(CircleShape)
                        .background(Color(0xFFFF4D6A))
                        .border(1.dp, AppSurfaceTokens.surface(), CircleShape),
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppText(
                    text = entry.name.ifBlank { "UID ${entry.uid}" },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (entry.updatedInWindow) FontWeight.SemiBold else FontWeight.Normal,
                    color = AppContentColors.primaryText(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                AppText(
                    text = timeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (entry.updatedInWindow) AppContentColors.accent() else AppContentColors.secondaryText(),
                    maxLines = 1,
                )
            }
            AppText(
                text = subtitleText,
                style = MaterialTheme.typography.bodySmall,
                color = AppContentColors.secondaryText(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DynamicUpUpdateWindowEmptyState(
    statusTab: DynamicUpUpdateStatusTab,
    hasSearchQuery: Boolean,
    isScanning: Boolean,
    coversWindowStart: Boolean,
    hasMoreTimeline: Boolean,
    onContinueScan: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val message = when {
            hasSearchQuery -> "当前筛选条件下没有匹配的 UP 主"
            isScanning -> "正在统计所选时间段内的更新记录…"
            statusTab == DynamicUpUpdateStatusTab.UPDATED -> "该时间段内暂无已更新的 UP 主"
            else -> "所选范围内的 UP 主在该时间段内均已更新"
        }
        AppText(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = AppContentColors.secondaryText(),
        )
        if (!hasSearchQuery && !isScanning && !coversWindowStart && hasMoreTimeline &&
            statusTab == DynamicUpUpdateStatusTab.UPDATED
        ) {
            AppTextButton(onClick = onContinueScan) {
                AppText("继续加载更早动态")
            }
        }
    }
}
