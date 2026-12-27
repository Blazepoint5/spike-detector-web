package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.example.Analysis
import com.example.Peak
import com.example.R
import com.example.SpikeDetector
import com.example.formatTimestamp
import com.example.ui.theme.ChartTickStyle
import com.example.ui.theme.ChipTextStyle
import com.example.ui.theme.ClipFinderShapes
import com.example.ui.theme.DepthLevel
import com.example.ui.theme.LocalClipFinderTokens
import com.example.ui.theme.LocalEffects
import com.example.ui.theme.MotionTokens
import com.example.ui.theme.glassSurface
import com.example.ui.theme.pressBounce
import com.example.ui.theme.raised
import com.example.ui.theme.rememberOneShotSheenProgress
import com.example.ui.theme.rememberPressHapticTrigger
import dev.chrisbanes.haze.HazeState
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max

@Composable
fun SpikeGraphCard(
    analysis: Analysis,
    bucketSec: Int,
    selectedPeakIndex: Int?,
    onSelectPeak: (Int) -> Unit,
    modifier: Modifier = Modifier,
    peaks: List<Peak> = analysis.peaks,
    hazeState: HazeState? = null,
    isPartialFetch: Boolean = false,
    zoomToTimeframe: Boolean = true,
    onToggleZoom: (() -> Unit)? = null
) {
    val haptics = LocalHapticFeedback.current
    val tokens = LocalClipFinderTokens.current
    val effects = LocalEffects.current
    val textMeasurer = rememberTextMeasurer()
    val clippedCapLabel = stringResource(R.string.chart_clipped_label)

    val safeBucket = bucketSec.coerceAtLeast(1)
    val totalSeconds = remember(analysis, safeBucket) {
        max(1.0, analysis.lengthSeconds.takeIf { it > 0.0 } ?: (analysis.counts.size * safeBucket).toDouble())
    }
    val hasRange = analysis.rangeStartSec != null || analysis.rangeEndSec != null
    val rangeStartSec = remember(analysis, totalSeconds) {
        (analysis.rangeStartSec ?: 0).toDouble().coerceIn(0.0, max(0.0, totalSeconds - 1.0))
    }
    val rangeEndSec = remember(analysis, totalSeconds, rangeStartSec) {
        (analysis.rangeEndSec?.toDouble() ?: totalSeconds).coerceIn(rangeStartSec + 1.0, totalSeconds)
    }
    val isZoomed = hasRange && (zoomToTimeframe || isPartialFetch)
    val visStartSec = if (isZoomed) rangeStartSec else 0.0
    val visEndSec = if (isZoomed) rangeEndSec else totalSeconds
    val visSpanSec = max(1.0, visEndSec - visStartSec)

    val sliceStartBucket = remember(analysis, isZoomed, visStartSec, safeBucket) {
        if (!isZoomed || analysis.counts.isEmpty()) 0
        else (visStartSec / safeBucket).toInt().coerceIn(0, analysis.counts.size - 1)
    }
    val sliceEndBucket = remember(analysis, isZoomed, visEndSec, safeBucket, sliceStartBucket) {
        if (!isZoomed || analysis.counts.isEmpty()) analysis.counts.size
        else ceil(visEndSec / safeBucket).toInt().coerceIn((sliceStartBucket + 1).coerceAtMost(analysis.counts.size), analysis.counts.size)
    }

    // Precompute downsampled timeline points (<= 240 points for smooth 120 Hz canvas)
    val samples = remember(analysis, sliceStartBucket, sliceEndBucket) {
        downsampleCountsMaxPool(analysis.counts, sliceStartBucket, sliceEndBucket, maxBuckets = 240)
    }

    // Y-axis scaled to 95th percentile + 10% headroom so 0:00:00 join bursts don't flatten the curve
    val axisScale = remember(samples, peaks) {
        computePercentileAxisMax(samples = samples, peaks = peaks)
    }
    val axisMax = axisScale.axisMax

    val sweepProgress = remember(analysis) {
        Animatable(if (effects.entranceEnabled) 0f else 1f)
    }
    LaunchedEffect(analysis, effects.entranceEnabled) {
        if (!effects.entranceEnabled) {
            sweepProgress.snapTo(1f)
        } else {
            sweepProgress.snapTo(0f)
            sweepProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = if (effects.isRich) MotionTokens.ChartDrawMs else 450,
                    easing = MotionTokens.EmphasizedEasing
                )
            )
        }
    }

    val totalDotWindowMs = remember(analysis, peaks) {
        (MotionTokens.ChartDrawMs * 0.45f + peaks.size * MotionTokens.ChartDotStaggerMs + 200f)
            .coerceAtLeast(220f)
    }
    val dotTimeMs = remember(analysis, peaks) {
        Animatable(if (effects.entranceEnabled) 0f else totalDotWindowMs)
    }
    LaunchedEffect(analysis, peaks, effects.entranceEnabled, totalDotWindowMs) {
        if (!effects.entranceEnabled) {
            dotTimeMs.snapTo(totalDotWindowMs)
        } else {
            dotTimeMs.snapTo(0f)
            dotTimeMs.animateTo(
                targetValue = totalDotWindowMs,
                animationSpec = tween(
                    durationMillis = totalDotWindowMs.toInt(),
                    easing = LinearEasing
                )
            )
        }
    }

    val sheenProgress = rememberOneShotSheenProgress(triggerKey = analysis)

    val activePeak = selectedPeakIndex?.let { peaks.getOrNull(it) }
    val targetCursorFrac = activePeak?.let {
        ((it.t.toDouble() - visStartSec) / visSpanSec).toFloat().coerceIn(0f, 1f)
    } ?: -1f
    val animatedCursorFrac by animateFloatAsState(
        targetValue = if (targetCursorFrac >= 0f) targetCursorFrac else 0f,
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "spike_graph_cursor"
    )

    val cardModifier = if (hazeState != null) {
        modifier
            .fillMaxWidth()
            .glassSurface(
                shape = ClipFinderShapes.Card,
                hazeState = hazeState,
                level = DepthLevel.LEVEL_2
            )
    } else {
        modifier
            .fillMaxWidth()
            .raised(
                shape = ClipFinderShapes.Card,
                level = DepthLevel.LEVEL_2,
                baseColor = tokens.surface2
            )
    }

    val sheenColor = if (tokens.isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.28f)
    val sheenModifier = if (effects.isRich) {
        cardModifier.drawWithContent {
            drawContent()
            val p = sheenProgress.value
            if (p > 0.01f && p < 0.99f) {
                val bandW = size.width * 0.42f
                val startX = -bandW + (size.width + bandW * 2f) * p
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.Transparent, sheenColor, Color.Transparent),
                        start = Offset(startX, 0f),
                        end = Offset(startX + bandW, size.height)
                    )
                )
            }
        }
    } else {
        cardModifier
    }

    Column(
        modifier = sheenModifier.padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.section_spike_activity),
                style = MaterialTheme.typography.titleMedium,
                color = tokens.textPrimary
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (activePeak != null && selectedPeakIndex != null) {
                    Text(
                        text = "#${selectedPeakIndex + 1} · ${formatTimestamp(activePeak.t)}",
                        style = ChipTextStyle,
                        color = tokens.indigoText
                    )
                }
                if (hasRange && !isPartialFetch && onToggleZoom != null) {
                    val zoomInteraction = remember { MutableInteractionSource() }
                    val handleZoom = rememberPressHapticTrigger(onToggleZoom)
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 30.dp)
                            .pressBounce(interactionSource = zoomInteraction)
                            .clip(CircleShape)
                            .background(if (isZoomed) tokens.accentSoft else tokens.surface3)
                            .border(
                                BorderStroke(
                                    0.75.dp,
                                    if (isZoomed) tokens.accentEnd.copy(alpha = 0.5f) else tokens.hairline
                                ),
                                CircleShape
                            )
                            .clickable(
                                interactionSource = zoomInteraction,
                                indication = androidx.compose.material3.ripple(color = tokens.accentEnd),
                                onClick = handleZoom
                            )
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("chart_zoom_toggle"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(
                                if (isZoomed) R.string.chart_zoom_zoomed else R.string.chart_zoom_full
                            ),
                            style = ChipTextStyle,
                            color = if (isZoomed) tokens.indigoText else tokens.textSecondary
                        )
                    }
                }
            }
        }

        val lineBrush = remember(tokens.accentStart, tokens.accentEnd) {
            Brush.horizontalGradient(listOf(tokens.accentStart, tokens.accentEnd))
        }
        val gridColor = tokens.hairline
        val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 6f)) }

        Box(modifier = Modifier.fillMaxWidth()) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(204.dp)
                    .pointerInput(peaks, visStartSec, visSpanSec) {
                        detectTapGestures { tapOffset ->
                            if (peaks.isEmpty()) return@detectTapGestures
                            val leftPad = 8.dp.toPx()
                            val rightPad = 8.dp.toPx()
                            val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                            val tapFrac = ((tapOffset.x - leftPad) / plotW).coerceIn(0f, 1f)
                            val bestIdx = peaks.indices.minByOrNull { idx ->
                                val pFrac = ((peaks[idx].t.toDouble() - visStartSec) / visSpanSec).toFloat().coerceIn(0f, 1f)
                                abs(pFrac - tapFrac)
                            }
                            if (bestIdx != null) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectPeak(bestIdx)
                            }
                        }
                    }
                    .testTag("spike_graph_canvas")
            ) {
                val leftPad = 8.dp.toPx()
                val rightPad = 8.dp.toPx()
                // Reserve generous top room so the tooltip stays strictly above the top gridline
                val topPad = 42.dp.toPx()
                val bottomPad = 24.dp.toPx()
                val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                val baselineY = topPad + plotH

                for (step in 0..2) {
                    val gy = topPad + (plotH * step / 2f)
                    drawLine(
                        color = gridColor,
                        start = Offset(leftPad, gy),
                        end = Offset(leftPad + plotW, gy),
                        strokeWidth = 0.75.dp.toPx()
                    )
                }

                // When showing full timeline with an active timeframe, shade out-of-range regions
                if (hasRange && !isZoomed) {
                    val startFrac = (rangeStartSec / totalSeconds).toFloat().coerceIn(0f, 1f)
                    val endFrac = (rangeEndSec / totalSeconds).toFloat().coerceIn(startFrac, 1f)
                    val rx1 = leftPad + startFrac * plotW
                    val rx2 = leftPad + endFrac * plotW
                    val maskColor = if (tokens.isDark) Color.Black.copy(alpha = 0.34f) else tokens.surface3.copy(alpha = 0.55f)
                    if (rx1 > leftPad + 1f) {
                        drawRect(
                            color = maskColor,
                            topLeft = Offset(leftPad, topPad),
                            size = Size(rx1 - leftPad, plotH)
                        )
                    }
                    if (rx2 < leftPad + plotW - 1f) {
                        drawRect(
                            color = maskColor,
                            topLeft = Offset(rx2, topPad),
                            size = Size(leftPad + plotW - rx2, plotH)
                        )
                    }
                    if (startFrac > 0.005f) {
                        drawLine(
                            color = tokens.indigoText.copy(alpha = 0.65f),
                            start = Offset(rx1, topPad),
                            end = Offset(rx1, baselineY),
                            strokeWidth = 1.25.dp.toPx(),
                            pathEffect = dashEffect
                        )
                    }
                    if (endFrac < 0.995f) {
                        drawLine(
                            color = tokens.indigoText.copy(alpha = 0.65f),
                            start = Offset(rx2, topPad),
                            end = Offset(rx2, baselineY),
                            strokeWidth = 1.25.dp.toPx(),
                            pathEffect = dashEffect
                        )
                    }
                }

                var highestOutlierX: Float? = null
                var highestOutlierValue = axisMax

                val points = if (samples.size <= 1) {
                    listOf(
                        Offset(leftPad, baselineY),
                        Offset(leftPad + plotW, baselineY)
                    )
                } else {
                    samples.mapIndexed { idx, value ->
                        val x = leftPad + (idx.toFloat() / (samples.size - 1).toFloat()) * plotW
                        if (value.toDouble() > highestOutlierValue) {
                            highestOutlierValue = value.toDouble()
                            highestOutlierX = x
                        }
                        val normY = (value.toDouble() / axisMax).toFloat().coerceIn(0f, 1f)
                        val y = baselineY - normY * plotH
                        Offset(x, y)
                    }
                }

                val linePath = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    for (i in 1 until points.size) {
                        val prev = points[i - 1]
                        val curr = points[i]
                        val midX = (prev.x + curr.x) / 2f
                        cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                    }
                }

                val fillPath = Path().apply {
                    addPath(linePath)
                    lineTo(points.last().x, baselineY)
                    lineTo(points.first().x, baselineY)
                    close()
                }

                val revealX = leftPad + plotW * sweepProgress.value
                clipRect(left = 0f, top = 0f, right = revealX, bottom = size.height) {
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                tokens.accentStart.copy(alpha = 0.20f),
                                Color.Transparent
                            ),
                            startY = topPad,
                            endY = baselineY
                        )
                    )
                    drawPath(
                        path = linePath,
                        brush = lineBrush,
                        style = Stroke(
                            width = 2.2.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )

                    peaks.forEachIndexed { idx, peak ->
                        val frac = ((peak.t.toDouble() - visStartSec) / visSpanSec).toFloat().coerceIn(0f, 1f)
                        val px = leftPad + frac * plotW
                        if (peak.msgs.toDouble() > highestOutlierValue) {
                            highestOutlierValue = peak.msgs.toDouble()
                            highestOutlierX = px
                        }
                        val normY = (peak.msgs.toDouble() / axisMax).toFloat().coerceIn(0f, 1f)
                        val py = baselineY - normY * plotH
                        val isSelected = idx == selectedPeakIndex
                        val dotColor = heatScoreColor(peak.score, tokens)
                        val dotStartMs = (MotionTokens.ChartDrawMs * 0.45f * frac) + idx * MotionTokens.ChartDotStaggerMs
                        val popLocal = ((dotTimeMs.value - dotStartMs) / 180f).coerceIn(0f, 1f)
                        val popScale = when {
                            popLocal <= 0f -> 0f
                            popLocal < 0.65f -> (popLocal / 0.65f) * 1.24f
                            else -> 1.24f - 0.24f * ((popLocal - 0.65f) / 0.35f)
                        }
                        if (popScale > 0.01f) {
                            if (isSelected) {
                                drawCircle(
                                    color = dotColor.copy(alpha = 0.24f * popLocal),
                                    radius = 11.dp.toPx() * popScale,
                                    center = Offset(px, py)
                                )
                                drawCircle(
                                    color = tokens.surface2,
                                    radius = 6.5.dp.toPx() * popScale,
                                    center = Offset(px, py)
                                )
                                drawCircle(
                                    color = dotColor,
                                    radius = 4.2.dp.toPx() * popScale,
                                    center = Offset(px, py)
                                )
                            } else {
                                drawCircle(
                                    color = tokens.surface2,
                                    radius = 4.2.dp.toPx() * popScale,
                                    center = Offset(px, py)
                                )
                                drawCircle(
                                    color = dotColor,
                                    radius = 2.8.dp.toPx() * popScale,
                                    center = Offset(px, py)
                                )
                            }
                        }
                    }
                }

                // Small "clipped" cap marker when an outlier was clamped to the top edge
                val outlierX = highestOutlierX
                if (axisScale.hasOutlier && outlierX != null && sweepProgress.value > 0.5f) {
                    val capW = 10.dp.toPx()
                    drawLine(
                        color = tokens.accentStart,
                        start = Offset((outlierX - capW / 2f).coerceAtLeast(leftPad), topPad),
                        end = Offset((outlierX + capW / 2f).coerceAtMost(leftPad + plotW), topPad),
                        strokeWidth = 2.2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    val capMeasured = textMeasurer.measure(
                        text = clippedCapLabel,
                        style = ChartTickStyle.copy(fontWeight = FontWeight.Medium)
                    )
                    val capPadH = 5.dp.toPx()
                    val capPadV = 2.dp.toPx()
                    val capBoxW = capMeasured.size.width + capPadH * 2
                    val capBoxH = capMeasured.size.height + capPadV * 2
                    val capX = (outlierX + 6.dp.toPx()).coerceIn(
                        leftPad,
                        (leftPad + plotW - capBoxW).coerceAtLeast(leftPad)
                    )
                    val capY = topPad + 4.dp.toPx()
                    drawRoundRect(
                        color = tokens.surface3.copy(alpha = 0.92f),
                        topLeft = Offset(capX, capY),
                        size = Size(capBoxW, capBoxH),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                    drawText(
                        textLayoutResult = capMeasured,
                        color = tokens.textSecondary,
                        topLeft = Offset(capX + capPadH, capY + capPadV)
                    )
                }

                if (activePeak != null && selectedPeakIndex != null && sweepProgress.value > 0.85f) {
                    val cx = leftPad + animatedCursorFrac * plotW
                    val dotColor = heatScoreColor(activePeak.score, tokens)

                    drawLine(
                        color = dotColor.copy(alpha = 0.65f),
                        start = Offset(cx, topPad),
                        end = Offset(cx, baselineY),
                        strokeWidth = 1.25.dp.toPx(),
                        pathEffect = dashEffect
                    )

                    val scoreText = if (activePeak.score % 1.0 == 0.0) {
                        "${activePeak.score.toLong()}x"
                    } else {
                        "${activePeak.score}x"
                    }
                    val label = "#${selectedPeakIndex + 1} · ${formatTimestamp(activePeak.t)} · $scoreText"
                    val measured = textMeasurer.measure(
                        text = label,
                        style = ChartTickStyle.copy(fontWeight = FontWeight.SemiBold)
                    )
                    val padH = 9.dp.toPx()
                    val padV = 4.dp.toPx()
                    val boxW = measured.size.width + padH * 2
                    val boxH = measured.size.height + padV * 2
                    val maxX = (size.width - rightPad - boxW).coerceAtLeast(leftPad)
                    val boxX = (cx - boxW / 2f).coerceIn(leftPad, maxX)
                    // Pinned strictly above the top gridline (topPad)
                    val boxY = (topPad - boxH - 8.dp.toPx()).coerceAtLeast(0f)

                    drawRoundRect(
                        color = tokens.highContrastButton,
                        topLeft = Offset(boxX, boxY),
                        size = Size(boxW, boxH),
                        cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                    )
                    drawText(
                        textLayoutResult = measured,
                        color = tokens.onHighContrastButton,
                        topLeft = Offset(boxX + padH, boxY + padV)
                    )
                }

                val tickCount = 3
                for (tIdx in 0..tickCount) {
                    val frac = tIdx.toFloat() / tickCount.toFloat()
                    val sec = visStartSec + visSpanSec * frac
                    val tickLabel = SpikeDetector.hms(sec)
                    val measured = textMeasurer.measure(
                        text = tickLabel,
                        style = ChartTickStyle
                    )
                    val rawX = leftPad + frac * plotW - measured.size.width / 2f
                    val clampedX = rawX.coerceIn(leftPad, (leftPad + plotW - measured.size.width).coerceAtLeast(leftPad))
                    drawText(
                        textLayoutResult = measured,
                        color = tokens.textSecondary,
                        topLeft = Offset(clampedX, baselineY + 6.dp.toPx())
                    )
                }
            }
        }
    }
}

private data class ChartAxisScale(
    val axisMax: Double,
    val hasOutlier: Boolean
)

private fun computePercentileAxisMax(
    samples: List<Int>,
    peaks: List<Peak>
): ChartAxisScale {
    val plottedValues = ArrayList<Int>(samples.size + peaks.size)
    samples.forEach { if (it > 0) plottedValues.add(it) }
    peaks.forEach { if (it.msgs > 0) plottedValues.add(it.msgs) }
    if (plottedValues.isEmpty()) {
        return ChartAxisScale(axisMax = 1.0, hasOutlier = false)
    }
    plottedValues.sort()
    val rawMax = plottedValues.last().toDouble()
    val p95Index = ((plottedValues.size - 1) * 0.95).toInt().coerceIn(0, plottedValues.lastIndex)
    val p95Value = plottedValues[p95Index].toDouble().coerceAtLeast(1.0)
    val scaledMax = (p95Value * 1.10).coerceAtLeast(1.0)
    return ChartAxisScale(
        axisMax = scaledMax,
        hasOutlier = rawMax > scaledMax
    )
}

private fun downsampleCountsMaxPool(
    counts: IntArray,
    sliceStart: Int = 0,
    sliceEnd: Int = counts.size,
    maxBuckets: Int = 240
): List<Int> {
    if (counts.isEmpty()) return emptyList()
    val safeStart = sliceStart.coerceIn(0, counts.size - 1)
    val safeEnd = sliceEnd.coerceIn(safeStart + 1, counts.size)
    val span = safeEnd - safeStart
    if (span <= maxBuckets) {
        return (safeStart until safeEnd).map { counts[it] }
    }
    val result = ArrayList<Int>(maxBuckets)
    val step = span.toDouble() / maxBuckets.toDouble()
    for (i in 0 until maxBuckets) {
        val start = safeStart + (i * step).toInt().coerceIn(0, span - 1)
        val end = safeStart + ((i + 1) * step).toInt().coerceIn((start - safeStart) + 1, span)
        var bucketMax = 0
        for (j in start until end) {
            if (counts[j] > bucketMax) bucketMax = counts[j]
        }
        result.add(bucketMax)
    }
    return result
}
