package com.android.purebilibili.core.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/** DstIn 只能裁剪当前内容。没有渐隐边缘时，列表无需单独的合成缓冲。 */
internal fun Modifier.fadeMaskLayer(enabled: () -> Boolean = { true }): Modifier = graphicsLayer {
    compositingStrategy = if (enabled()) CompositingStrategy.Offscreen else CompositingStrategy.Auto
}

internal fun Modifier.fadeScrollableBottom(scrollState: ScrollState): Modifier =
    fadeMaskLayer { scrollState.canScrollForward }
        .drawWithCache {
            val fadeHeight = 24.dp.toPx().coerceAtMost(size.height)
            val brush = if (fadeHeight > 0f) {
                Brush.verticalGradient(
                    colors = listOf(Color.Black, Color.Transparent),
                    startY = size.height - fadeHeight,
                    endY = size.height,
                )
            } else null
            onDrawWithContent {
                drawContent()
                if (scrollState.canScrollForward && brush != null) {
                    drawRect(brush = brush, blendMode = BlendMode.DstIn)
                }
            }
        }
