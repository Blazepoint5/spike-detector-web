package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.EffectsLevel
import com.example.ui.theme.ClipFinderTheme
import com.example.ui.theme.LocalClipFinderTokens
import com.example.ui.theme.LocalEffects
import com.example.ui.theme.MetricNumeralStyle
import com.example.ui.theme.MetricUnitStyle
import com.example.ui.theme.MotionTokens
import com.example.ui.theme.SectionEyebrowStyle

@Composable
fun MetricRing(
    progress: Float,
    valueText: String,
    unitText: String,
    label: String,
    modifier: Modifier = Modifier,
    ringColor: Color? = null,
    ringEndColor: Color? = null,
    size: Dp = 112.dp,
    strokeWidth: Dp = 8.dp
) {
    val tokens = LocalClipFinderTokens.current
    val effects = LocalEffects.current
    val clampedProgress = progress.coerceIn(0f, 1f)
    val startCol = ringColor ?: tokens.topPeakStart
    val endCol = ringEndColor ?: (ringColor ?: tokens.topPeakEnd)

    val animatedProgress = remember {
        Animatable(if (effects.entranceEnabled) 0f else clampedProgress)
    }
    LaunchedEffect(clampedProgress, effects.entranceEnabled) {
        if (!effects.entranceEnabled) {
            animatedProgress.snapTo(clampedProgress)
        } else {
            animatedProgress.animateTo(
                targetValue = clampedProgress,
                animationSpec = tween(
                    durationMillis = MotionTokens.CountUpMs,
                    easing = MotionTokens.EmphasizedEasing
                )
            )
        }
    }

    val trackColor = if (tokens.isDark) {
        Color.White.copy(alpha = 0.08f)
    } else {
        tokens.surface3
    }

    val arcBrush = remember(startCol, endCol) {
        Brush.sweepGradient(
            0.0f to startCol,
            0.85f to endCol,
            0.999f to endCol,
            1.0f to startCol
        )
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(size),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val strokePx = strokeWidth.toPx()
                val arcSize = Size(
                    width = this.size.width - strokePx,
                    height = this.size.height - strokePx
                )
                val topLeft = Offset(strokePx / 2f, strokePx / 2f)

                drawArc(
                    color = trackColor,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )

                val sweep = 360f * animatedProgress.value
                if (sweep > 0.5f) {
                    rotate(degrees = -90f, pivot = center) {
                        drawArc(
                            brush = arcBrush,
                            startAngle = 0f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                    }
                }
            }

            Text(
                text = buildAnnotatedString {
                    withStyle(
                        SpanStyle(
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textPrimary
                        )
                    ) {
                        append(valueText)
                    }
                    if (unitText.isNotEmpty()) {
                        withStyle(
                            SpanStyle(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = tokens.textSecondary
                            )
                        ) {
                            append(unitText)
                        }
                    }
                },
                style = MetricNumeralStyle.copy(
                    fontSize = 32.sp,
                    lineHeight = 36.sp
                ),
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = label.uppercase(),
            style = SectionEyebrowStyle,
            color = tokens.textSecondary,
            maxLines = 1
        )
    }
}

@Preview(name = "MetricRing Light", showBackground = true, backgroundColor = 0xFFE6E9F4)
@Composable
private fun MetricRingLightPreview() {
    ClipFinderTheme(darkTheme = false, effectsLevel = EffectsLevel.RICH) {
        val tokens = LocalClipFinderTokens.current
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            MetricRing(
                progress = 0.84f,
                valueText = "11.3",
                unitText = "x",
                label = "TOP PEAK",
                ringColor = tokens.topPeakStart,
                ringEndColor = tokens.topPeakEnd
            )
            MetricRing(
                progress = 0.62f,
                valueText = "84",
                unitText = "%",
                label = "EXPORT",
                ringColor = tokens.accentStart,
                ringEndColor = tokens.accentEnd
            )
        }
    }
}

@Preview(name = "MetricRing Dark", showBackground = true, backgroundColor = 0xFF090B12)
@Composable
private fun MetricRingDarkPreview() {
    ClipFinderTheme(darkTheme = true, effectsLevel = EffectsLevel.RICH) {
        val tokens = LocalClipFinderTokens.current
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            MetricRing(
                progress = 0.84f,
                valueText = "11.3",
                unitText = "x",
                label = "TOP PEAK",
                ringColor = tokens.topPeakStart,
                ringEndColor = tokens.topPeakEnd
            )
            MetricRing(
                progress = 0.62f,
                valueText = "84",
                unitText = "%",
                label = "EXPORT",
                ringColor = tokens.success,
                ringEndColor = tokens.accentEnd
            )
        }
    }
}
