package com.android.purebilibili.core.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import com.android.purebilibili.core.theme.AppUiStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AdaptiveListVisualCapabilitiesTest {

    @Test
    fun `material3 capabilities preserve explicit chevron and compact row metrics`() {
        val capabilities = resolveAdaptiveListVisualCapabilities(AppUiStyle.MATERIAL3)

        assertTrue(capabilities.showExplicitActionChevron)
        assertEquals(40, capabilities.componentSpec.iconContainerSizeDp)
        assertEquals(16, capabilities.rowSpec.insideHorizontalPaddingDp)
        assertEquals(44, capabilities.rowSpec.minTouchTargetHeightDp)
    }

    @Test
    fun `miuix capabilities use the native action affordance and 56dp preference rows`() {
        val capabilities = resolveAdaptiveListVisualCapabilities(AppUiStyle.MIUIX)

        assertFalse(capabilities.showExplicitActionChevron)
        assertEquals(38, capabilities.componentSpec.iconContainerSizeDp)
        assertEquals(14, capabilities.rowSpec.insideHorizontalPaddingDp)
        assertEquals(56, capabilities.rowSpec.minTouchTargetHeightDp)
    }
}
