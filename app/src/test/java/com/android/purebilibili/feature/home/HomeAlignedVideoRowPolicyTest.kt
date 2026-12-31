package com.android.purebilibili.feature.home

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeAlignedVideoRowPolicyTest {

    @Test
    fun intrinsicsSkippedForSingleCardTrailingRowAndUniformRows() {
        assertFalse(shouldMeasureAlignedRowIntrinsics(itemCount = 0, equalizeHeights = true))
        assertFalse(shouldMeasureAlignedRowIntrinsics(itemCount = 1, equalizeHeights = true))
        assertFalse(shouldMeasureAlignedRowIntrinsics(itemCount = 2, equalizeHeights = false))
        assertFalse(shouldMeasureAlignedRowIntrinsics(itemCount = 4, equalizeHeights = false))
        assertTrue(shouldMeasureAlignedRowIntrinsics(itemCount = 2, equalizeHeights = true))
        assertTrue(shouldMeasureAlignedRowIntrinsics(itemCount = 3, equalizeHeights = true))
    }

    @Test
    fun slotWidthsDistributeRemainderAcrossColumnsAndPreserveTrailingRowSlotWidth() {
        // 3 columns across 100px with 4px gap -> available = 92px -> 31, 31, 30
        assertArrayEquals(
            intArrayOf(31, 31, 30),
            resolveAlignedRowSlotWidths(maxWidthPx = 100, gapPx = 4, columns = 3, itemCount = 3),
        )
        // Partial trailing row with 1 card in a 3-column grid keeps single column width (31px), not full width.
        assertArrayEquals(
            intArrayOf(31),
            resolveAlignedRowSlotWidths(maxWidthPx = 100, gapPx = 4, columns = 3, itemCount = 1),
        )
        assertArrayEquals(
            intArrayOf(),
            resolveAlignedRowSlotWidths(maxWidthPx = 100, gapPx = 4, columns = 3, itemCount = 0),
        )
    }
}
