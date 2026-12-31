package com.android.purebilibili.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridItemScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints

internal fun shouldMeasureAlignedRowIntrinsics(
    itemCount: Int,
    equalizeHeights: Boolean,
): Boolean = equalizeHeights && itemCount > 1

internal fun resolveAlignedRowSlotWidths(
    maxWidthPx: Int,
    gapPx: Int,
    columns: Int,
    itemCount: Int,
): IntArray {
    if (itemCount <= 0) return IntArray(0)
    val slotCount = maxOf(1, columns, itemCount)
    val safeGap = gapPx.coerceAtLeast(0)
    val available = (maxWidthPx - safeGap * (slotCount - 1)).coerceAtLeast(0)
    val baseWidth = available / slotCount
    val remainder = available % slotCount
    return IntArray(itemCount) { index ->
        baseWidth + if (index < remainder) 1 else 0
    }
}

/** Keep a single lazy interval even when a page mixes aligned and waterfall sections. */
internal fun LazyStaggeredGridScope.alignedVideoRows(
    itemKeys: List<String>,
    columns: Int,
    keyPrefix: String,
    contentType: String,
    horizontalArrangement: Arrangement.Horizontal,
    equalizeHeights: Boolean = true,
    rowModifier: @Composable LazyStaggeredGridItemScope.() -> Modifier = { Modifier },
    content: @Composable (Int, Modifier) -> Unit,
) {
    if (itemKeys.isEmpty()) return
    val width = columns.coerceAtLeast(1)
    items(
        count = 1 + (itemKeys.size - 1) / width,
        key = { row -> keyPrefix + itemKeys[row * width] },
        span = { StaggeredGridItemSpan.FullLine },
        contentType = { contentType },
    ) { row ->
        val first = row * width
        HomeAlignedVideoRow(
            indices = first until minOf(first + width, itemKeys.size),
            itemKeys = itemKeys,
            columns = width,
            horizontalArrangement = horizontalArrangement,
            equalizeHeights = equalizeHeights,
            modifier = rowModifier(),
            content = content,
        )
    }
}

/**
 * Align cards into horizontal rows inside a mixed staggered grid.
 *
 * - When [equalizeHeights] is false (cards already use uniform fixed-line titles / borderless
 *   metadata, matching native regular grids) or on a single-card trailing row, each card is
 *   measured once at its column width with zero intrinsic-height traversal.
 * - When [equalizeHeights] is true on a multi-card row (surface-backed cards or mixed card
 *   variants that must stretch bottoms to match), intrinsic height determines the shared row
 *   height before a single fixed-height measure pass.
 */
@Composable
internal fun HomeAlignedVideoRow(
    indices: IntRange,
    itemKeys: List<String>,
    columns: Int,
    horizontalArrangement: Arrangement.Horizontal,
    modifier: Modifier = Modifier,
    equalizeHeights: Boolean = true,
    content: @Composable (Int, Modifier) -> Unit,
) {
    Layout(
        content = {
            indices.forEach { index ->
                key(itemKeys[index]) {
                    content(index, Modifier)
                }
            }
        },
        modifier = modifier,
    ) { measurables, constraints ->
        if (measurables.isEmpty()) {
            return@Layout layout(constraints.maxWidth, constraints.minHeight) {}
        }
        val gapPx = horizontalArrangement.spacing.roundToPx()
        val slotWidths = resolveAlignedRowSlotWidths(
            maxWidthPx = constraints.maxWidth,
            gapPx = gapPx,
            columns = columns,
            itemCount = measurables.size,
        )
        if (!shouldMeasureAlignedRowIntrinsics(measurables.size, equalizeHeights)) {
            var rowHeight = constraints.minHeight
            val placeables = measurables.mapIndexed { index, measurable ->
                val slot = slotWidths[index]
                measurable.measure(constraints.copy(minWidth = slot, maxWidth = slot)).also {
                    if (it.height > rowHeight) rowHeight = it.height
                }
            }
            val finalHeight = rowHeight.coerceIn(constraints.minHeight, constraints.maxHeight)
            layout(constraints.maxWidth, finalHeight) {
                var x = 0
                placeables.forEach { placeable ->
                    placeable.placeRelative(x, 0)
                    x += placeable.width + gapPx
                }
            }
        } else {
            var rowHeight = constraints.minHeight
            for (index in measurables.indices) {
                rowHeight = maxOf(rowHeight, measurables[index].minIntrinsicHeight(slotWidths[index]))
                if (rowHeight >= constraints.maxHeight) {
                    rowHeight = constraints.maxHeight
                    break
                }
            }
            val placeables = measurables.mapIndexed { index, measurable ->
                measurable.measure(Constraints.fixed(slotWidths[index], rowHeight))
            }
            layout(constraints.maxWidth, rowHeight) {
                var x = 0
                placeables.forEach { placeable ->
                    placeable.placeRelative(x, 0)
                    x += placeable.width + gapPx
                }
            }
        }
    }
}
