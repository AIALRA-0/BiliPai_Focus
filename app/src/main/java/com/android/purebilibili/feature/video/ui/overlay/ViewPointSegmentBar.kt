// 文件路径: feature/video/ui/overlay/ViewPointSegmentBar.kt
package com.android.purebilibili.feature.video.ui.overlay

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import com.android.purebilibili.core.ui.AppContentColors
import com.android.purebilibili.core.util.HapticType
import com.android.purebilibili.core.util.rememberHapticFeedback
import com.android.purebilibili.data.model.response.ViewPoint

/**
 * 全宽按时间比例铺满的紧凑章节分段条：
 * - 单画布绘制 15dp 半透明灰底、逐步推进的章节高亮进度与半透明白色分隔线；
 * - 10sp 标题按段宽水平居中，超出段宽时整段等比缩放适配而不截断；
 * - 播放进度仅在 drawBehind 阶段延迟读取，零重组开销；
 * - 点击按横向位置比例直接命中对应章节并跳转至章节起点。
 */
@Composable
@Suppress("UNUSED_PARAMETER")
fun ViewPointSegmentBar(
    viewPoints: List<ViewPoint>,
    durationMs: Long,
    currentPositionMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    positionProvider: (() -> Long)? = null,
    onChapterListClick: (() -> Unit)? = null,
    isPlacedAtTop: Boolean = false,
    onTogglePosition: (() -> Unit)? = null,
) {
    val selectionHaptic = rememberHapticFeedback(com.android.purebilibili.core.ui.AppHapticScene.PLAYER_SEEK)
    val latestOnSeekState = rememberUpdatedState(onSeek)
    val latestPosition = rememberUpdatedState(currentPositionMs)
    val latestPositionProvider = rememberUpdatedState(positionProvider)
    val displayedPosition = remember {
        { latestPositionProvider.value?.invoke() ?: latestPosition.value }
    }
    val segments = remember(viewPoints, durationMs) {
        normalizeViewPointSegments(viewPoints, durationMs)
    }
    if (segments.isEmpty() || durationMs <= 0L) return

    val textMeasurer = rememberTextMeasurer()
    val labelTextStyle = remember {
        TextStyle(
            color = Color.White,
            fontSize = 10.sp,
            lineHeight = 10.sp,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        )
    }
    val measuredLabels = remember(segments, textMeasurer, labelTextStyle) {
        segments.map { segment ->
            textMeasurer.measure(
                text = segment.content,
                style = labelTextStyle,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
    val minChipWidthPx = with(LocalDensity.current) { ViewPointSegmentBarMinChipWidth.toPx() }
    val chapterDescription = remember(segments) {
        segments.joinToString(separator = "、") { it.content }
    }
    val latestOnChapterListClickState = rememberUpdatedState(onChapterListClick)
    val chapterActions = remember(segments, onChapterListClick != null) {
        if (segments.size <= 32) segments.map { segment ->
            CustomAccessibilityAction(label = "跳转到" + segment.content) {
                if (findViewPointSegmentAt(segments, displayedPosition()) != segment) {
                    selectionHaptic(HapticType.LIGHT)
                }
                latestOnSeekState.value(segment.seekStartMs)
                true
            }
        } else if (onChapterListClick != null) {
            listOf(
                CustomAccessibilityAction(label = "打开章节列表") {
                    latestOnChapterListClickState.value?.invoke()
                    latestOnChapterListClickState.value != null
                },
            )
        } else {
            emptyList()
        }
    }
    val barWidthPxState = remember { mutableIntStateOf(0) }
    val displayRanges = remember(segments, durationMs, barWidthPxState.intValue, minChipWidthPx) {
        resolveViewPointSegmentDisplayRanges(
            segments = segments,
            durationMs = durationMs,
            barWidthPx = barWidthPxState.intValue.toFloat(),
            minChipWidthPx = minChipWidthPx,
        )
    }

    val accentColor = AppContentColors.accent()
    val barBackgroundColor = Color(0xFF757575).copy(alpha = 0.45f)
    val activeSegmentTintColor = accentColor.copy(alpha = 0.22f)
    val completedFillColor = accentColor.copy(alpha = 0.48f)
    val activeFillColor = accentColor.copy(alpha = 0.74f)
    val playheadColor = Color.White.copy(alpha = 0.92f)
    val upcomingLabelColor = Color.White.copy(alpha = 0.80f)
    val dividerColor = Color.White.copy(alpha = 0.60f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(ViewPointSegmentBarDefaultHeight)
            .onSizeChanged { barWidthPxState.intValue = it.width }
            .then(
                if (interactive) {
                    Modifier.pointerInput(segments, durationMs, displayRanges) {
                        detectTapGestures { tapOffset ->
                            if (size.width <= 0) return@detectTapGestures
                            val rangeIndex = displayRanges.indexOfFirst {
                                tapOffset.x >= it.startPx && tapOffset.x < it.endPx
                            }
                            val target = segments.getOrNull(rangeIndex)
                                ?: run {
                                    val tapFraction = (tapOffset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    findViewPointSegmentAt(segments, (tapFraction * durationMs).toLong())
                                }
                                ?: return@detectTapGestures
                            if (findViewPointSegmentAt(segments, displayedPosition()) != target) {
                                selectionHaptic(HapticType.LIGHT)
                            }
                            latestOnSeekState.value(target.seekStartMs)
                        }
                    }
                } else {
                    Modifier
                }
            )
            .semantics {
                contentDescription = chapterDescription
                if (interactive) customActions = chapterActions
            }
            .drawBehind {
                val width = size.width
                val height = size.height
                if (width <= 0f || height <= 0f) return@drawBehind

                // 全宽半透明灰底条
                drawRect(color = barBackgroundColor, size = Size(width, height))

                val dividerGapPx = 2.dp.toPx()
                val dividerWidthPx = 1.dp.toPx()
                val dividerInsetPx = (dividerGapPx - dividerWidthPx) / 2f
                val playheadWidthPx = 1.5.dp.toPx()
                val currentPosMs = displayedPosition().coerceIn(0L, durationMs)
                val activeIndex = findViewPointSegmentIndexAt(segments, currentPosMs)
                segments.forEachIndexed { index, segment ->
                    val range = displayRanges[index]
                    val startX = range.startPx
                    val endX = range.endPx
                    val segmentWidth = (endX - startX).coerceAtLeast(0f)
                    val isActiveSegment = index == activeIndex
                    val fillFraction = resolveViewPointSegmentFillFraction(
                        positionMs = currentPosMs,
                        segmentFromMs = segment.fromMs,
                        segmentToMs = segment.toMs,
                    )

                    if (segmentWidth > 0f) {
                        if (isActiveSegment) {
                            drawRect(
                                color = activeSegmentTintColor,
                                topLeft = Offset(startX, 0f),
                                size = Size(segmentWidth, height),
                            )
                        }
                        if (fillFraction > 0f) {
                            val fillWidth = (segmentWidth * fillFraction).coerceAtMost(segmentWidth)
                            drawRect(
                                color = if (isActiveSegment) activeFillColor else completedFillColor,
                                topLeft = Offset(startX, 0f),
                                size = Size(fillWidth, height),
                            )
                            if (isActiveSegment && fillFraction < 1f) {
                                val headLeft = (startX + fillWidth - playheadWidthPx * 0.5f)
                                    .coerceIn(startX, (endX - playheadWidthPx).coerceAtLeast(startX))
                                drawRect(
                                    color = playheadColor,
                                    topLeft = Offset(headLeft, 0f),
                                    size = Size(playheadWidthPx.coerceAtMost(segmentWidth), height),
                                )
                            }
                        }
                    }

                    // 细线居中，保留两侧章节文字的间距。
                    if (endX < width) {
                        drawRect(
                            color = dividerColor,
                            topLeft = Offset(endX + dividerInsetPx, 0f),
                            size = Size(dividerWidthPx, height),
                        )
                    }

                    val textLayout = measuredLabels[index]
                    val textWidth = textLayout.size.width.toFloat()
                    val textHeight = textLayout.size.height.toFloat()
                    val labelColor = if (isActiveSegment || fillFraction >= 1f) {
                        Color.White
                    } else {
                        upcomingLabelColor
                    }

                    if (segmentWidth > 0f && textWidth > 0f) {
                        if (textWidth > segmentWidth) {
                            val scale = segmentWidth / textWidth
                            val drawTop = (height - textHeight * scale) / 2f
                            withTransform({
                                translate(left = startX, top = drawTop)
                                scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
                            }) {
                                drawText(
                                    textLayoutResult = textLayout,
                                    color = labelColor,
                                    topLeft = Offset.Zero,
                                )
                            }
                        } else {
                            val drawLeft = startX + (segmentWidth - textWidth) / 2f
                            val drawTop = (height - textHeight) / 2f
                            drawText(
                                textLayoutResult = textLayout,
                                color = labelColor,
                                topLeft = Offset(drawLeft, drawTop),
                            )
                        }
                    }

                }
            },
    )
}

internal data class ViewPointSegmentDisplayRange(
    val startPx: Float,
    val endPx: Float,
)

/**
 * Gives an isolated short chapter a readable hit area while proportionally shrinking the
 * remaining timeline and preserving every real time gap between chapters.
 */
internal fun resolveViewPointSegmentDisplayRanges(
    segments: List<NormalizedViewPointSegment>,
    durationMs: Long,
    barWidthPx: Float,
    minChipWidthPx: Float,
): List<ViewPointSegmentDisplayRange> {
    if (segments.isEmpty() || durationMs <= 0L || barWidthPx <= 0f) {
        return segments.map { ViewPointSegmentDisplayRange(0f, 0f) }
    }
    val shouldFloor = shouldFloorShortViewPointChips(
        segments = segments,
        durationMs = durationMs,
        barWidthPx = barWidthPx,
        minChipWidthPx = minChipWidthPx,
        flooredShareLimit = 0.45f,
    )
    if (!shouldFloor) {
        return segments.map { segment ->
            ViewPointSegmentDisplayRange(
                startPx = (segment.fromMs.toFloat() / durationMs) * barWidthPx,
                endPx = (segment.toMs.toFloat() / durationMs) * barWidthPx,
            )
        }
    }

    val shortSegments = segments.filter {
        (it.toMs - it.fromMs).toFloat() / durationMs * barWidthPx < minChipWidthPx
    }
    val flooredWidth = minChipWidthPx * shortSegments.size
    val remainingDurationMs = (durationMs - shortSegments.sumOf { it.toMs - it.fromMs })
        .coerceAtLeast(1L)
    val remainingWidthPxPerMs = (barWidthPx - flooredWidth).coerceAtLeast(0f) /
        remainingDurationMs.toFloat()
    val shortSegmentsByIdentity = shortSegments.toSet()
    var timeCursorMs = 0L
    var xCursorPx = 0f
    return segments.map { segment ->
        val gapMs = (segment.fromMs - timeCursorMs).coerceAtLeast(0L)
        xCursorPx += gapMs * remainingWidthPxPerMs
        val startPx = xCursorPx
        val idealWidthPx = (segment.toMs - segment.fromMs) * remainingWidthPxPerMs
        val segmentWidthPx = if (segment in shortSegmentsByIdentity) minChipWidthPx else idealWidthPx
        xCursorPx += segmentWidthPx
        timeCursorMs = segment.toMs
        ViewPointSegmentDisplayRange(startPx, xCursorPx)
    }
}
