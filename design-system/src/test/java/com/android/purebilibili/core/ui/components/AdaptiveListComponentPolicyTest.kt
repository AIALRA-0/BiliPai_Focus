package com.android.purebilibili.core.ui.components

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.android.purebilibili.core.theme.AppUiStyle
import com.android.purebilibili.core.theme.iOSBlue
import com.android.purebilibili.core.theme.iOSGreen
import com.android.purebilibili.core.theme.iOSPurple
import com.android.purebilibili.core.theme.iOSRed
import com.android.purebilibili.core.theme.iOSSystemGray
import com.android.purebilibili.core.ui.AppIconStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AdaptiveListComponentPolicyTest {

    @Test
    fun `material3 style should use more native material search and group geometry`() {
        val spec = resolveAdaptiveListComponentVisualSpec(AppUiStyle.MATERIAL3)

        assertEquals(48, spec.searchBarHeightDp)
        assertEquals(14, spec.searchBarCornerRadiusDp)
        assertEquals(40, spec.iconContainerSizeDp)
        assertEquals(22, spec.iconGlyphSizeDp)
        assertEquals(24, spec.groupCornerRadiusDp)
        assertEquals(0.14f, spec.iconBackgroundAlpha, 0.0001f)
        assertEquals(0f, spec.dividerThicknessDp, 0.0001f)
        assertEquals(18, spec.dividerStartIndentDp)
        assertEquals(3, spec.groupTonalElevationDp)
    }


    @Test
    fun `material3 style should use compact app authored list row spacing`() {
        val spec = resolveAdaptiveListRowVisualSpec(AppUiStyle.MATERIAL3)

        assertEquals(16, spec.insideHorizontalPaddingDp)
        assertEquals(12, spec.insideVerticalPaddingDp)
        assertEquals(16, spec.trailingIconSizeDp)
        assertEquals(8, spec.trailingSpacingDp)
        assertEquals(44, spec.minTouchTargetHeightDp)
    }


    @Test
    fun `material3 style should map all settings icon tints to neutral content`() {
        val colorScheme = darkColorScheme()

        assertEquals(
            colorScheme.onSurfaceVariant,
            resolveAdaptiveSemanticIconTint(iOSBlue, AppUiStyle.MATERIAL3, colorScheme)
        )
        assertEquals(
            colorScheme.onSurfaceVariant,
            resolveAdaptiveSemanticIconTint(iOSGreen, AppUiStyle.MATERIAL3, colorScheme)
        )
        assertEquals(
            colorScheme.onSurfaceVariant,
            resolveAdaptiveSemanticIconTint(iOSPurple, AppUiStyle.MATERIAL3, colorScheme)
        )
        assertEquals(
            colorScheme.onSurfaceVariant,
            resolveAdaptiveSemanticIconTint(iOSRed, AppUiStyle.MATERIAL3, colorScheme)
        )
        assertEquals(
            colorScheme.onSurfaceVariant,
            resolveAdaptiveSemanticIconTint(iOSSystemGray, AppUiStyle.MATERIAL3, colorScheme)
        )
    }

    @Test
    fun `filled settings icons should use opaque containers and contrasting glyphs`() {
        val colorScheme = lightColorScheme(primary = Color(0xFF3366CC))

        assertEquals(
            1f,
            resolveAdaptivePreferenceIconBackgroundAlpha(
                treatment = AppPreferenceIconTreatment.FILLED,
                tonalAlpha = 0.14f,
            ),
        )
        assertEquals(
            colorScheme.onPrimary,
            resolveAdaptivePreferenceIconContentColor(colorScheme.primary, colorScheme),
        )
        assertEquals(
            Color.White,
            resolveAdaptivePreferenceIconContentColor(iOSBlue, colorScheme),
        )
        assertEquals(
            iOSBlue,
            resolveAdaptivePreferenceIconContainerColor(
                iconTint = iOSBlue,
                semanticTint = iOSBlue,
                treatment = AppPreferenceIconTreatment.FILLED,
                colorScheme = colorScheme,
            ),
        )
    }

    @Test
    fun `theme container icon style uses opaque primary container with on color glyphs`() {
        val colorScheme = lightColorScheme()

        assertEquals(
            colorScheme.primaryContainer,
            resolveAdaptivePreferenceIconContainerColor(
                iconTint = iOSBlue,
                semanticTint = colorScheme.primary,
                treatment = AppPreferenceIconTreatment.FILLED,
                iconStyle = AppIconStyle.THEME_CONTAINER,
                colorScheme = colorScheme,
            ),
        )
        assertEquals(
            1f,
            resolveAdaptivePreferenceIconBackgroundAlpha(
                treatment = AppPreferenceIconTreatment.FILLED,
                tonalAlpha = 0.14f,
                iconStyle = AppIconStyle.THEME_CONTAINER,
            ),
        )
        assertEquals(
            colorScheme.onPrimaryContainer,
            resolveAdaptivePreferenceIconContentColor(
                containerColor = colorScheme.primaryContainer,
                colorScheme = colorScheme,
                iconStyle = AppIconStyle.THEME_CONTAINER,
            ),
        )
        assertEquals(
            colorScheme.onPrimaryContainer,
            resolveAdaptivePreferenceIconGlyphColor(
                treatment = AppPreferenceIconTreatment.TONAL,
                iconStyle = AppIconStyle.THEME_CONTAINER,
                containerContentColor = colorScheme.onPrimaryContainer,
                semanticIconColor = colorScheme.primaryContainer,
            ),
        )
    }

    @Test
    fun `md3 standard icon style is monochrome without container`() {
        val colorScheme = lightColorScheme()

        assertEquals(
            Color.Transparent,
            resolveAdaptivePreferenceIconContainerColor(
                iconTint = iOSBlue,
                semanticTint = colorScheme.primary,
                treatment = AppPreferenceIconTreatment.FILLED,
                iconStyle = AppIconStyle.MD3_STANDARD,
                colorScheme = colorScheme,
            ),
        )
        assertEquals(
            0f,
            resolveAdaptivePreferenceIconBackgroundAlpha(
                treatment = AppPreferenceIconTreatment.FILLED,
                tonalAlpha = 0.14f,
                iconStyle = AppIconStyle.MD3_STANDARD,
            ),
        )
        assertEquals(
            colorScheme.onSurfaceVariant,
            resolveAdaptivePreferenceIconContentColor(
                containerColor = Color.Transparent,
                colorScheme = colorScheme,
                iconStyle = AppIconStyle.MD3_STANDARD,
            ),
        )
        // 回归：MD3_STANDARD 容器色为 Transparent，glyph 必须落到
        // containerContentColor（onSurfaceVariant 单色），否则图标透明消失只剩文字。
        assertEquals(
            colorScheme.onSurfaceVariant,
            resolveAdaptivePreferenceIconGlyphColor(
                treatment = AppPreferenceIconTreatment.TONAL,
                iconStyle = AppIconStyle.MD3_STANDARD,
                containerContentColor = colorScheme.onSurfaceVariant,
                semanticIconColor = Color.Transparent,
            ),
        )
    }

    @Test
    fun `md3 native preference rows keep the selected global icon treatment`() {
        val source = listOf(
            java.io.File("design-system/src/main/java/com/android/purebilibili/core/ui/components/AdaptivePreferenceComponents.kt"),
            java.io.File("src/main/java/com/android/purebilibili/core/ui/components/AdaptivePreferenceComponents.kt"),
        ).first { it.exists() }.readText()
        val nativeItemBlock = source
            .substringAfter("private fun Md3NativeListItemContent(")
            .substringBefore("internal fun AdaptivePreferenceContent(")
        val nativeSwitchBlock = source
            .substringAfter("internal fun AdaptiveSwitchPreferenceContent(")
            .substringBefore("fun AdaptivePreferenceSearchBarRenderer(")

        assertTrue(nativeItemBlock.contains("iconContainerColor.copy(alpha = iconBackgroundAlpha)"))
        assertTrue(nativeItemBlock.contains("tint = iconContentColor"))
        assertTrue(nativeSwitchBlock.contains("effectiveIconTint.copy(alpha = iconBackgroundAlpha)"))
        assertTrue(nativeSwitchBlock.contains("tint = iconContentColor"))
        assertFalse(nativeSwitchBlock.contains("tint = MaterialTheme.colorScheme.onSurfaceVariant"))
    }

    @Test
    fun `material3 style without dynamic color should collapse legacy accent tints to neutral content`() {
        val colorScheme = darkColorScheme()

        assertEquals(
            colorScheme.onSurfaceVariant,
            resolveAdaptiveSemanticIconTint(iOSBlue, AppUiStyle.MATERIAL3, colorScheme, useSemanticAccentRoles = false)
        )
        assertEquals(
            colorScheme.onSurfaceVariant,
            resolveAdaptiveSemanticIconTint(iOSPurple, AppUiStyle.MATERIAL3, colorScheme, useSemanticAccentRoles = false)
        )
        assertEquals(
            colorScheme.onSurfaceVariant,
            resolveAdaptiveSemanticIconTint(iOSGreen, AppUiStyle.MATERIAL3, colorScheme, useSemanticAccentRoles = false)
        )
        assertEquals(
            colorScheme.onSurfaceVariant,
            resolveAdaptiveSemanticIconTint(iOSRed, AppUiStyle.MATERIAL3, colorScheme, useSemanticAccentRoles = false)
        )
        assertEquals(
            colorScheme.onSurfaceVariant,
            resolveAdaptiveSemanticIconTint(iOSSystemGray, AppUiStyle.MATERIAL3, colorScheme, useSemanticAccentRoles = false)
        )
    }

    @Test
    fun `miuix style preserves per entry settings icon colors`() {
        val colorScheme = darkColorScheme()

        assertEquals(
            iOSPurple,
            resolveAdaptiveSemanticIconTint(
                iconTint = iOSPurple,
                uiStyle = AppUiStyle.MIUIX,
                colorScheme = colorScheme,
            ),
        )
        assertEquals(
            iOSRed,
            resolveAdaptiveSemanticIconTint(
                iconTint = iOSRed,
                uiStyle = AppUiStyle.MIUIX,
                colorScheme = colorScheme,
            ),
        )
    }

    @Test
    fun `material3 style should use material container colors for grouped settings and search`() {
        val colorScheme = lightColorScheme(
            surfaceContainer = Color(0xFFF0EBF4),
            surfaceContainerLow = Color(0xFFF4F0F8),
            surfaceContainerHigh = Color(0xFFECE6F0)
        )

        assertEquals(
            colorScheme.surfaceContainerLow,
            resolveAdaptiveGroupContainerColor(
                uiStyle = AppUiStyle.MATERIAL3,
                colorScheme = colorScheme,
            )
        )
        assertEquals(
            colorScheme.surfaceContainerHigh,
            resolveAdaptiveSearchBarContainerColor(
                uiStyle = AppUiStyle.MATERIAL3,
                colorScheme = colorScheme,
            )
        )
    }

    @Test
    fun `miuix style should use upstream search container tone`() {
        val colorScheme = lightColorScheme(
            surfaceContainer = Color(0xFFF0EBF4),
            surfaceContainerLow = Color(0xFFF4F0F8),
            surfaceContainerHigh = Color(0xFFECE6F0)
        )

        assertEquals(
            colorScheme.surfaceContainer,
            resolveAdaptiveGroupContainerColor(
                uiStyle = AppUiStyle.MIUIX,
                colorScheme = colorScheme,
            )
        )
        assertEquals(
            colorScheme.surfaceContainerHigh,
            resolveAdaptiveSearchBarContainerColor(
                uiStyle = AppUiStyle.MIUIX,
                colorScheme = colorScheme,
            )
        )
    }

    @Test
    fun `search container honors explicit override and otherwise uses semantic default`() {
        val fallback = Color(0xFF242424)
        val explicit = Color(0xFF334455)

        assertEquals(
            fallback,
            resolveAdaptiveSearchBarContainerOverride(Color.Unspecified, fallback),
        )
        assertEquals(
            explicit,
            resolveAdaptiveSearchBarContainerOverride(explicit, fallback),
        )
    }

    @Test
    fun `miuix style should route search to miuix field`() {
        assertTrue(
            shouldUseNativeMiuixSearchBar(
                uiStyle = AppUiStyle.MIUIX
            )
        )
        assertFalse(
            shouldUseNativeMiuixSearchBar(
                uiStyle = AppUiStyle.MATERIAL3
            )
        )
    }

    @Test
    fun `global wallpaper should make default grouped settings translucent`() {
        val colorScheme = lightColorScheme(
            surfaceContainer = Color(0xFFF0EBF4),
            surfaceContainerLow = Color(0xFFF4F0F8),
            surfaceContainerHigh = Color(0xFFECE6F0)
        )

        assertEquals(
            colorScheme.surfaceContainer.copy(alpha = 0.84f),
            resolveAdaptiveGroupContainerColor(
                uiStyle = AppUiStyle.MIUIX,
                colorScheme = colorScheme,
                globalWallpaperVisible = true
            )
        )
        assertEquals(
            colorScheme.surfaceContainerLow.copy(alpha = 0.62f),
            resolveAdaptiveGroupContainerColor(
                uiStyle = AppUiStyle.MATERIAL3,
                colorScheme = colorScheme,
                globalWallpaperVisible = true
            )
        )
        assertEquals(
            colorScheme.surfaceContainerHigh.copy(alpha = 0.48f),
            resolveAdaptiveSearchBarContainerColor(
                uiStyle = AppUiStyle.MIUIX,
                colorScheme = colorScheme,
                globalWallpaperVisible = true
            )
        )
    }

    @Test
    fun `miuix search bar implementation uses official input field`() {
        val source = java.io.File("design-system/src/main/java/com/android/purebilibili/core/ui/components/AdaptivePreferenceComponents.kt")
            .takeIf { it.exists() }
            ?: java.io.File("src/main/java/com/android/purebilibili/core/ui/components/AdaptivePreferenceComponents.kt")
        val text = source.readText()
        val miuixSearchBarStart = text.indexOf("private fun MiuixAdaptiveSearchBar")
        assertTrue(miuixSearchBarStart >= 0)
        val miuixSearchBarEnd = text.indexOf("\n}", miuixSearchBarStart).let { if (it < 0) text.length else it + 2 }
        val miuixSearchBarBlock = text.substring(miuixSearchBarStart, miuixSearchBarEnd)
        assertTrue(miuixSearchBarBlock.contains("InputField("))
        assertTrue(miuixSearchBarBlock.contains("color = containerColor"))
        assertFalse(miuixSearchBarBlock.contains("BasicTextField("))
    }

    @Test
    fun `top bar search uses the shared compact field with native miuix input`() {
        val apiSource = listOf(
            java.io.File("design-system/src/main/java/com/android/purebilibili/core/ui/components/AppPreferenceComponents.kt"),
            java.io.File("src/main/java/com/android/purebilibili/core/ui/components/AppPreferenceComponents.kt"),
        ).first { it.exists() }.readText()
        val source = listOf(
            java.io.File("design-system/src/main/java/com/android/purebilibili/core/ui/components/AdaptivePreferenceComponents.kt"),
            java.io.File("src/main/java/com/android/purebilibili/core/ui/components/AdaptivePreferenceComponents.kt"),
        ).first { it.exists() }.readText()
        val compactSource = listOf(
            java.io.File("design-system/src/main/java/com/android/purebilibili/core/ui/components/AppCompactInputField.kt"),
            java.io.File("src/main/java/com/android/purebilibili/core/ui/components/AppCompactInputField.kt"),
        ).first { it.exists() }.readText()
        val rendererStart = source.indexOf("fun AdaptiveSearchFieldRenderer(")
        assertTrue(rendererStart >= 0)
        val renderer = source.substring(rendererStart).substringBefore("fun AppSearchEntry(")

        assertTrue(apiSource.contains("forceExpandedInput = presentation == AppSearchFieldPresentation.TOP_BAR"))
        assertTrue(renderer.contains("AppCompactInputField("))
        assertTrue(renderer.contains("autoFocusEnabled: Boolean = forceExpandedInput"))
        assertTrue(compactSource.contains("if (com.android.purebilibili.core.ui.isMiuixNonGlassEnabled())"))
        assertTrue(compactSource.contains("top.yukonga.miuix.kmp.basic.TextField("))
        assertTrue(compactSource.contains("BasicTextField("))
    }

    @Test
    fun `settings search screen pins input in scaffold header`() {
        val source = listOf(
            java.io.File("app/src/main/java/com/android/purebilibili/feature/settings/screen/SettingsSearchScreen.kt"),
            java.io.File("../app/src/main/java/com/android/purebilibili/feature/settings/screen/SettingsSearchScreen.kt"),
            java.io.File("src/main/java/com/android/purebilibili/feature/settings/screen/SettingsSearchScreen.kt"),
        ).first { it.exists() }.readText()
        val scaffold = listOf(
            java.io.File("app/src/main/java/com/android/purebilibili/feature/settings/ui/SettingsPageScaffold.kt"),
            java.io.File("../app/src/main/java/com/android/purebilibili/feature/settings/ui/SettingsPageScaffold.kt"),
            java.io.File("src/main/java/com/android/purebilibili/feature/settings/ui/SettingsPageScaffold.kt"),
        ).first { it.exists() }.readText()
        assertTrue(source.contains("scrollHost = SettingsPageScrollHost.External"))
        assertTrue(source.contains("header = inlineSearchHeader.takeUnless { pinGlassSearch }"))
        assertTrue(source.contains("glassSearchHeader = searchHeader.takeIf { pinGlassSearch }"))
        assertTrue(source.contains("SettingsSearchBarSection("))
        val externalHostIndex = scaffold.indexOf("SettingsPageScrollHost.External -> {")
        val headerIndex = scaffold.indexOf("if (header != null)", externalHostIndex)
        val contentAreaIndex = scaffold.indexOf(".weight(1f, fill = true)", headerIndex)
        val contentIndex = scaffold.indexOf("content()", contentAreaIndex)
        assertTrue(externalHostIndex >= 0)
        assertTrue(headerIndex > externalHostIndex)
        assertTrue(contentAreaIndex > headerIndex)
        assertTrue(contentIndex > contentAreaIndex)
        assertTrue(scaffold.contains("if (glassSearchHeader != null)"))
        assertTrue(scaffold.contains("SettingsPinnedChromeLayout("))
        assertTrue(scaffold.contains("glassSearchHeader(backdrop)"))
    }

    @Test
    fun `settings search bar delegates style rendering to shared liquid aware field`() {
        val source = listOf(
            java.io.File("app/src/main/java/com/android/purebilibili/feature/settings/screen/SettingsSearchUi.kt"),
            java.io.File("../app/src/main/java/com/android/purebilibili/feature/settings/screen/SettingsSearchUi.kt"),
            java.io.File("src/main/java/com/android/purebilibili/feature/settings/screen/SettingsSearchUi.kt"),
        ).first { it.exists() }.readText()
        val sharedField = listOf(
            java.io.File("app/src/main/java/com/android/purebilibili/core/ui/components/AppLiquidAwareSearchField.kt"),
            java.io.File("../app/src/main/java/com/android/purebilibili/core/ui/components/AppLiquidAwareSearchField.kt"),
            java.io.File("src/main/java/com/android/purebilibili/core/ui/components/AppLiquidAwareSearchField.kt"),
        ).first { it.exists() }.readText()
        assertTrue(source.contains("fun SettingsSearchBarSection"))
        assertTrue(source.contains("AppLiquidAwareSearchTopBarField("))
        assertFalse(source.contains("BasicTextField("))
        assertFalse(source.contains("AdaptiveSearchFieldRenderer("))
        val topBarField = sharedField.substringAfter("internal fun AppLiquidAwareSearchTopBarField(")
            .substringBefore("@Composable\nprivate fun AppSearchFieldDock(")
        assertTrue(topBarField.contains("if (liquidChromeActive)"))
        assertTrue(topBarField.contains("BasicTextField("))
        assertTrue(topBarField.contains("AppCompactSearchInputField("))
    }

    @Test
    fun `miuix settings search stays on the shared compact renderer`() {
        val rendererSource = listOf(
            java.io.File("design-system/src/main/java/com/android/purebilibili/core/ui/components/AdaptivePreferenceComponents.kt"),
            java.io.File("src/main/java/com/android/purebilibili/core/ui/components/AdaptivePreferenceComponents.kt"),
        ).first { it.exists() }.readText()
        val compactSource = listOf(
            java.io.File("design-system/src/main/java/com/android/purebilibili/core/ui/components/AppCompactInputField.kt"),
            java.io.File("src/main/java/com/android/purebilibili/core/ui/components/AppCompactInputField.kt"),
        ).first { it.exists() }.readText()
        val rendererStart = rendererSource.indexOf("fun AdaptiveSearchFieldRenderer(")
        assertTrue(rendererStart >= 0)
        val renderer = rendererSource.substring(rendererStart).substringBefore("fun AppSearchEntry(")

        assertTrue(renderer.contains("AppCompactInputField("))
        assertFalse(renderer.contains("MiuixAdaptiveSearchBar("))
        assertTrue(compactSource.contains("isMiuixNonGlassEnabled()"))
        assertTrue(compactSource.contains("top.yukonga.miuix.kmp.basic.TextField("))
    }

    @Test
    fun `forced top bar input keeps the compact renderer instead of switching material fields`() {
        val source = java.io.File("design-system/src/main/java/com/android/purebilibili/core/ui/components/AdaptivePreferenceComponents.kt")
            .takeIf { it.exists() }
            ?: java.io.File("src/main/java/com/android/purebilibili/core/ui/components/AdaptivePreferenceComponents.kt")
        val text = source.readText()
        val rendererStart = text.indexOf("fun AdaptiveSearchFieldRenderer(")
        assertTrue(rendererStart >= 0)
        val renderer = text.substring(rendererStart).substringBefore("fun AppSearchEntry(")

        assertTrue(renderer.contains("forceExpandedInput: Boolean = false"))
        assertTrue(renderer.contains("autoFocusEnabled: Boolean = forceExpandedInput"))
        assertTrue(renderer.contains("AppCompactInputField("))
        assertTrue(renderer.contains("autoFocusEnabled = autoFocusEnabled"))
        assertFalse(renderer.contains("OutlinedTextField("))
    }

    @Test
    fun `trailing preference value max width scales down proportionally on narrow rows`() {
        assertEquals(
            126,
            resolveAdaptivePreferenceValueMaxWidthPx(
                availableWidthPx = 300,
                defaultMaxWidthPx = 200,
                shortValueWidthPx = 48,
            ),
        )
        assertEquals(
            200,
            resolveAdaptivePreferenceValueMaxWidthPx(
                availableWidthPx = 900,
                defaultMaxWidthPx = 200,
                shortValueWidthPx = 48,
            ),
        )
        assertEquals(
            48,
            resolveAdaptivePreferenceValueMaxWidthPx(
                availableWidthPx = 64,
                defaultMaxWidthPx = 200,
                shortValueWidthPx = 48,
            ),
        )
        assertEquals(
            32,
            resolveAdaptivePreferenceValueMaxWidthPx(
                availableWidthPx = 32,
                defaultMaxWidthPx = 200,
                shortValueWidthPx = 48,
            ),
        )
    }
}
