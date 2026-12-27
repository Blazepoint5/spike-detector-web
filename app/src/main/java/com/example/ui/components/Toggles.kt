package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.EffectsLevel
import com.example.R
import com.example.ui.theme.ChipTextStyle
import com.example.ui.theme.ClipFinderShapes
import com.example.ui.theme.ClipFinderTheme
import com.example.ui.theme.DepthLevel
import com.example.ui.theme.LocalClipFinderTokens
import com.example.ui.theme.LocalEffects
import com.example.ui.theme.MotionTokens
import com.example.ui.theme.raised
import com.example.ui.theme.recessed
import com.example.ui.theme.rememberOneShotSheenProgress
import kotlin.math.roundToInt

enum class TriStateValue {
    OFF,
    NEUTRAL,
    ON
}

/**
 * Tri-state control with a recessed well track and a raised sliding thumb.
 */
@Composable
fun TriStateToggle(
    value: TriStateValue,
    onValueChange: (TriStateValue) -> Unit,
    modifier: Modifier = Modifier,
    allowNeutral: Boolean = true,
    enabled: Boolean = true
) {
    val tokens = LocalClipFinderTokens.current
    val effects = LocalEffects.current
    val haptics = LocalHapticFeedback.current
    val options = remember(allowNeutral) {
        if (allowNeutral) {
            listOf(TriStateValue.OFF, TriStateValue.NEUTRAL, TriStateValue.ON)
        } else {
            listOf(TriStateValue.OFF, TriStateValue.ON)
        }
    }
    val selectedIndex = options.indexOf(value).coerceAtLeast(0)
    val animatedIndex by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = if (effects.isLite || effects.reduceMotion) snap() else MotionTokens.NavSlideSpringFloat,
        label = "tristate_thumb_index"
    )

    val cdOff = stringResource(R.string.cd_toggle_off)
    val cdNeutral = stringResource(R.string.cd_toggle_neutral)
    val cdOn = stringResource(R.string.cd_toggle_on)
    val segmentWidthDp = 42.dp
    val trackWidth = segmentWidthDp * options.size + 8.dp
    val thumbShape = RoundedCornerShape(12.dp)
    val trackShape = RoundedCornerShape(15.dp)

    BoxWithConstraints(
        modifier = modifier
            .width(trackWidth)
            .height(48.dp)
            .recessed(
                shape = trackShape,
                baseColor = tokens.surface3
            )
            .padding(4.dp)
    ) {
        val segPx = constraints.maxWidth.toFloat() / options.size.toFloat()
        val thumbLevel = if (value == TriStateValue.ON) DepthLevel.LEVEL_3 else DepthLevel.LEVEL_2
        val thumbBase = when {
            value == TriStateValue.ON -> tokens.accentStart
            tokens.isDark -> tokens.surface2
            else -> Color.White
        }
        Box(
            modifier = Modifier
                .offset { IntOffset((animatedIndex * segPx).roundToInt(), 0) }
                .width(segmentWidthDp)
                .fillMaxHeight()
                .raised(
                    shape = thumbShape,
                    level = thumbLevel,
                    baseColor = thumbBase,
                    accentStart = tokens.accentStart,
                    accentEnd = tokens.accentEnd
                )
        )

        Row(modifier = Modifier.fillMaxSize()) {
            options.forEach { option ->
                val isSelected = option == value
                val icon = when (option) {
                    TriStateValue.OFF -> Icons.Rounded.Close
                    TriStateValue.NEUTRAL -> Icons.Rounded.Remove
                    TriStateValue.ON -> Icons.Rounded.Check
                }
                val cd = when (option) {
                    TriStateValue.OFF -> cdOff
                    TriStateValue.NEUTRAL -> cdNeutral
                    TriStateValue.ON -> cdOn
                }
                val tint = when {
                    isSelected && option == TriStateValue.ON -> Color.White
                    isSelected && option == TriStateValue.OFF -> tokens.errorText
                    isSelected -> tokens.textPrimary
                    else -> tokens.textTertiary
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(thumbShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            enabled = enabled,
                            role = Role.RadioButton
                        ) {
                            if (option != value) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onValueChange(option)
                            }
                        }
                        .semantics {
                            contentDescription = cd
                            selected = isSelected
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

data class SegmentedOption<T>(
    val value: T,
    val label: String,
    val testTag: String? = null,
    val badgeCount: Int? = null
)

/**
 * Pill track segmented switch (2–3 options) with recessed well track, raised thumb,
 * optional count badges, and Rich-only 400ms one-shot selection sheen.
 */
@Composable
fun <T> SegmentedToggle(
    options: List<SegmentedOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    if (options.isEmpty()) return
    val tokens = LocalClipFinderTokens.current
    val effects = LocalEffects.current
    val haptics = LocalHapticFeedback.current
    val selectedIndex = options.indexOfFirst { it.value == selected }.coerceAtLeast(0)
    val animatedIndex by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = if (effects.isLite || effects.reduceMotion) snap() else MotionTokens.NavSlideSpringFloat,
        label = "segmented_thumb_index"
    )
    val sheenProgress = rememberOneShotSheenProgress(
        triggerKey = selected,
        durationMs = MotionTokens.OneShotSelectionSheenMs,
        initialDelayMs = 0L
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .height(48.dp)
            .recessed(
                shape = ClipFinderShapes.Pill,
                baseColor = tokens.surface3
            )
            .padding(4.dp)
    ) {
        val segWidthDp = maxWidth / options.size
        val segPx = constraints.maxWidth.toFloat() / options.size.toFloat()
        val thumbBase = if (tokens.isDark) tokens.surface2 else Color.White
        val sheenCol = Color.White.copy(alpha = if (tokens.isDark) 0.14f else 0.45f)

        Box(
            modifier = Modifier
                .offset { IntOffset((animatedIndex * segPx).roundToInt(), 0) }
                .width(segWidthDp)
                .fillMaxHeight()
                .raised(
                    shape = ClipFinderShapes.Pill,
                    level = DepthLevel.LEVEL_1,
                    baseColor = thumbBase
                )
                .drawWithContent {
                    drawContent()
                    val p = sheenProgress.value
                    if (effects.isRich && !effects.reduceMotion && p > 0.01f && p < 0.99f) {
                        val bandW = size.width * 0.42f
                        val startX = -bandW + (size.width + bandW * 2f) * p
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(Color.Transparent, sheenCol, Color.Transparent),
                                start = Offset(startX, 0f),
                                end = Offset(startX + bandW, size.height)
                            )
                        )
                    }
                }
        )

        Row(modifier = Modifier.fillMaxSize()) {
            options.forEach { option ->
                val isSelected = option.value == selected
                val textColor by animateColorAsState(
                    targetValue = if (!enabled) {
                        tokens.textTertiary
                    } else if (isSelected) {
                        tokens.textPrimary
                    } else {
                        tokens.textSecondary
                    },
                    label = "segmented_label_color"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(ClipFinderShapes.Pill)
                        .then(
                            if (option.testTag != null) Modifier.testTag(option.testTag) else Modifier
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            enabled = enabled,
                            role = Role.Tab
                        ) {
                            if (option.value != selected) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(option.value)
                            }
                        }
                        .semantics { this.selected = isSelected }
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = option.label,
                            style = ChipTextStyle.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val count = option.badgeCount ?: 0
                        if (count > 0) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (isSelected) tokens.accentSoft
                                        else tokens.surface2.copy(alpha = if (tokens.isDark) 0.5f else 0.7f)
                                    )
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = if (count > 99) "99+" else count.toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = if (isSelected) tokens.indigoText else tokens.textSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Recessed OFF / indigo gradient ON switch matching Light & Dark v2 mockups.
 */
@Composable
fun RecessedSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val tokens = LocalClipFinderTokens.current
    val effects = LocalEffects.current
    val haptics = LocalHapticFeedback.current
    val thumbFrac by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = if (effects.isLite || effects.reduceMotion) snap() else MotionTokens.NavSlideSpringFloat,
        label = "recessed_switch_thumb"
    )
    val travelPx = with(androidx.compose.ui.platform.LocalDensity.current) { 20.dp.toPx() }

    val trackMod = if (checked) {
        val trackBrushMod = Modifier.drawWithCache {
            val brush = if (effects.isLite) {
                Brush.horizontalGradient(listOf(tokens.accentStart, tokens.accentStart))
            } else {
                Brush.horizontalGradient(listOf(tokens.accentStart, tokens.accentEnd))
            }
            onDrawBehind {
                drawRect(brush = brush)
            }
        }
        Modifier
            .width(52.dp)
            .height(32.dp)
            .clip(CircleShape)
            .then(trackBrushMod)
    } else {
        Modifier
            .width(52.dp)
            .height(32.dp)
            .recessed(shape = CircleShape, baseColor = tokens.surface3)
    }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                role = Role.Switch
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(!checked)
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = trackMod.padding(4.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .offset { IntOffset((thumbFrac * travelPx).roundToInt(), 0) }
                    .size(24.dp)
                    .raised(
                        shape = CircleShape,
                        level = DepthLevel.LEVEL_1,
                        baseColor = Color.White
                    )
            )
        }
    }
}

@Preview(name = "Toggles Light", showBackground = true, backgroundColor = 0xFFE6E9F4)
@Composable
private fun TogglesLightPreview() {
    ClipFinderTheme(darkTheme = false, effectsLevel = EffectsLevel.RICH) {
        var tri by remember { mutableStateOf(TriStateValue.ON) }
        var seg by remember { mutableStateOf(EffectsLevel.RICH) }
        var sw by remember { mutableStateOf(true) }
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            TriStateToggle(value = tri, onValueChange = { tri = it })
            SegmentedToggle(
                options = listOf(
                    SegmentedOption(EffectsLevel.RICH, "Rich"),
                    SegmentedOption(EffectsLevel.BALANCED, "Balanced"),
                    SegmentedOption(EffectsLevel.LITE, "Lite")
                ),
                selected = seg,
                onSelect = { seg = it }
            )
            RecessedSwitch(checked = sw, onCheckedChange = { sw = it })
        }
    }
}

@Preview(name = "Toggles Dark", showBackground = true, backgroundColor = 0xFF090B12)
@Composable
private fun TogglesDarkPreview() {
    ClipFinderTheme(darkTheme = true, effectsLevel = EffectsLevel.RICH) {
        var tri by remember { mutableStateOf(TriStateValue.NEUTRAL) }
        var seg by remember { mutableStateOf("16:9") }
        var sw by remember { mutableStateOf(false) }
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            TriStateToggle(value = tri, onValueChange = { tri = it })
            SegmentedToggle(
                options = listOf(
                    SegmentedOption("16:9", "16:9 landscape", badgeCount = 2),
                    SegmentedOption("9:16", "9:16 portrait")
                ),
                selected = seg,
                onSelect = { seg = it }
            )
            RecessedSwitch(checked = sw, onCheckedChange = { sw = it })
        }
    }
}
