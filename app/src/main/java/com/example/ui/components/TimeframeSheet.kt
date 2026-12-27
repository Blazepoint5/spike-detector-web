@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.TimeframeRange
import com.example.TuneParams
import com.example.formatCompactDuration
import com.example.formatTimestamp
import com.example.parseFlexibleTimestamp
import com.example.ui.theme.ChipTextStyle
import com.example.ui.theme.ClipFinderShapes
import com.example.ui.theme.DepthLevel
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalClipFinderTokens
import com.example.ui.theme.TimestampSmallStyle
import com.example.ui.theme.pressBounce
import com.example.ui.theme.raised
import com.example.ui.theme.recessed
import com.example.ui.theme.rememberPressHapticTrigger
import kotlin.math.roundToInt

private enum class TimeframeSheetMode {
    FULL_VOD,
    CUSTOM
}

private data class TimeframePreset(
    val labelRes: Int,
    val startSec: Int,
    val endSec: Int,
    val tag: String
)

private const val MIN_TIMEFRAME_SPAN_SEC = 10

@Composable
fun TimeframeBottomSheet(
    currentRange: TimeframeRange,
    tuneParams: TuneParams,
    vodLengthSeconds: Double?,
    hasVodLink: Boolean,
    isLoadingVodDuration: Boolean,
    onFetchVodDuration: () -> Unit,
    onApply: (
        startSec: Int?,
        endSec: Int?,
        clampToTimeframe: Boolean,
        fetchOnlyTimeframe: Boolean,
        top: Int,
        gap: Int
    ) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalClipFinderTokens.current
    val haptics = LocalHapticFeedback.current

    val vodLenInt = vodLengthSeconds?.toInt()?.takeIf { it >= MIN_TIMEFRAME_SPAN_SEC }

    var mode by remember(currentRange) {
        mutableStateOf(if (currentRange.isActive) TimeframeSheetMode.CUSTOM else TimeframeSheetMode.FULL_VOD)
    }
    var startInput by remember(currentRange) {
        mutableStateOf(currentRange.startSec?.let(::formatTimestamp) ?: "")
    }
    var endInput by remember(currentRange) {
        mutableStateOf(currentRange.endSec?.let(::formatTimestamp) ?: "")
    }
    var clampToTimeframe by remember(tuneParams) { mutableStateOf(tuneParams.clampToTimeframe) }
    var fetchOnlyTimeframe by remember(tuneParams) { mutableStateOf(tuneParams.fetchOnlyTimeframe) }
    var localTop by remember(tuneParams) { mutableIntStateOf(tuneParams.top.coerceAtLeast(1)) }
    var localGap by remember(tuneParams) { mutableIntStateOf(tuneParams.gap.coerceAtLeast(0)) }
    var inlineError by remember { mutableStateOf<String?>(null) }

    val startBlank = startInput.trim().isEmpty()
    val endBlank = endInput.trim().isEmpty()
    val parsedStart = if (startBlank) 0 else parseFlexibleTimestamp(startInput)
    val parsedEnd = if (endBlank) null else parseFlexibleTimestamp(endInput)

    val effectiveEndForSummary = parsedEnd ?: vodLenInt
    val summarySpanSec = if (parsedStart != null && effectiveEndForSummary != null && effectiveEndForSummary > parsedStart) {
        effectiveEndForSummary - parsedStart
    } else {
        null
    }

    val summaryText = when {
        mode == TimeframeSheetMode.FULL_VOD -> {
            if (vodLenInt != null) {
                "${stringResource(R.string.timeframe_full_vod)} · ${formatTimestamp(vodLenInt)}"
            } else {
                stringResource(R.string.timeframe_full_vod)
            }
        }
        parsedStart == null || (!endBlank && parsedEnd == null) -> {
            stringResource(R.string.timeframe_error_invalid)
        }
        else -> {
            val sLabel = formatTimestamp(parsedStart)
            val eLabel = when {
                parsedEnd != null -> formatTimestamp(parsedEnd)
                vodLenInt != null -> formatTimestamp(vodLenInt)
                else -> stringResource(R.string.timeframe_vod_end)
            }
            if (summarySpanSec != null) {
                "$sLabel – $eLabel · ${formatCompactDuration(summarySpanSec)}"
            } else {
                "$sLabel – $eLabel"
            }
        }
    }

    val presets = remember(vodLenInt) {
        if (vodLenInt == null || vodLenInt < 60) {
            emptyList()
        } else {
            buildList {
                if (vodLenInt > 3660) {
                    add(TimeframePreset(R.string.timeframe_preset_first_1h, 0, 3600, "preset_first_1h"))
                }
                if (vodLenInt > 7260) {
                    add(TimeframePreset(R.string.timeframe_preset_first_2h, 0, 7200, "preset_first_2h"))
                }
                if (vodLenInt >= 1800) {
                    add(
                        TimeframePreset(
                            R.string.timeframe_preset_middle_third,
                            vodLenInt / 3,
                            (vodLenInt * 2) / 3,
                            "preset_middle_third"
                        )
                    )
                }
                if (vodLenInt > 3660) {
                    add(
                        TimeframePreset(
                            R.string.timeframe_preset_last_1h,
                            (vodLenInt - 3600).coerceAtLeast(0),
                            vodLenInt,
                            "preset_last_1h"
                        )
                    )
                }
                if (vodLenInt > 7260) {
                    add(
                        TimeframePreset(
                            R.string.timeframe_preset_last_2h,
                            (vodLenInt - 7200).coerceAtLeast(0),
                            vodLenInt,
                            "preset_last_2h"
                        )
                    )
                }
                add(TimeframePreset(R.string.timeframe_preset_first_half, 0, vodLenInt / 2, "preset_first_half"))
                add(TimeframePreset(R.string.timeframe_preset_second_half, vodLenInt / 2, vodLenInt, "preset_second_half"))
            }
        }
    }

    fun tryValidateAndApply() {
        if (mode == TimeframeSheetMode.FULL_VOD) {
            inlineError = null
            onApply(null, null, clampToTimeframe, fetchOnlyTimeframe, localTop, localGap)
            return
        }
        val s = if (startBlank) 0 else parseFlexibleTimestamp(startInput)
        if (s == null) {
            inlineError = context.getString(R.string.timeframe_error_invalid)
            return
        }
        val e = if (endBlank) null else parseFlexibleTimestamp(endInput)
        if (!endBlank && e == null) {
            inlineError = context.getString(R.string.timeframe_error_invalid)
            return
        }
        if (vodLenInt != null && s >= vodLenInt - MIN_TIMEFRAME_SPAN_SEC) {
            inlineError = context.getString(
                R.string.timeframe_error_start_past_vod,
                formatTimestamp(vodLenInt)
            )
            return
        }
        if (vodLenInt != null && e != null && e > vodLenInt) {
            inlineError = context.getString(
                R.string.timeframe_error_end_past_vod,
                formatTimestamp(vodLenInt)
            )
            return
        }
        if (e != null && e - s < MIN_TIMEFRAME_SPAN_SEC) {
            inlineError = context.getString(R.string.timeframe_error_min_span)
            return
        }
        val normalizedStart = s.takeIf { it > 0 }
        val normalizedEnd = e?.takeIf { vodLenInt == null || it < vodLenInt }
        inlineError = null
        onApply(
            normalizedStart,
            normalizedEnd,
            clampToTimeframe,
            fetchOnlyTimeframe,
            localTop,
            localGap
        )
    }

    SheetScaffold(
        title = stringResource(R.string.timeframe_sheet_title),
        subtitle = stringResource(R.string.timeframe_sheet_subtitle),
        primaryActionLabel = if (mode == TimeframeSheetMode.FULL_VOD) {
            stringResource(R.string.timeframe_use_full_action)
        } else {
            stringResource(R.string.timeframe_apply_action)
        },
        onPrimaryAction = { tryValidateAndApply() },
        primaryActionTestTag = "timeframe_apply_button",
        onDismiss = onDismiss
    ) {
        SegmentedToggle(
            options = listOf(
                SegmentedOption(
                    value = TimeframeSheetMode.FULL_VOD,
                    label = stringResource(R.string.timeframe_full_vod),
                    testTag = "timeframe_mode_full"
                ),
                SegmentedOption(
                    value = TimeframeSheetMode.CUSTOM,
                    label = stringResource(R.string.timeframe_custom_range),
                    testTag = "timeframe_mode_custom"
                )
            ),
            selected = mode,
            onSelect = { nextMode ->
                mode = nextMode
                inlineError = null
                if (nextMode == TimeframeSheetMode.CUSTOM && startBlank && endBlank && vodLenInt != null) {
                    // Leave empty placeholders so user can type or drag slider cleanly
                }
            }
        )

        // Summary Pill
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(ClipFinderShapes.Pill)
                .background(if (inlineError != null) tokens.errorContainer else tokens.accentSoft)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = inlineError ?: summaryText,
                style = ChipTextStyle.copy(
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.SemiBold
                ),
                color = if (inlineError != null) tokens.errorText else tokens.indigoText,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("timeframe_summary_pill")
            )
        }

        AnimatedVisibility(visible = mode == TimeframeSheetMode.CUSTOM) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (vodLenInt != null) {
                    val maxSliderSec = vodLenInt.toFloat()
                    val sliderStart = (parsedStart ?: 0).coerceIn(0, vodLenInt - MIN_TIMEFRAME_SPAN_SEC).toFloat()
                    val sliderEnd = (parsedEnd ?: vodLenInt).coerceIn(
                        (sliderStart.roundToInt() + MIN_TIMEFRAME_SPAN_SEC).coerceAtMost(vodLenInt),
                        vodLenInt
                    ).toFloat()

                    SheetRowCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "0:00:00",
                                style = TimestampSmallStyle,
                                color = tokens.textSecondary
                            )
                            Text(
                                text = formatTimestamp(vodLenInt),
                                style = TimestampSmallStyle,
                                color = tokens.textSecondary
                            )
                        }

                        RangeSlider(
                            value = sliderStart..sliderEnd,
                            onValueChange = { range ->
                                var s = range.start.roundToInt().coerceIn(0, vodLenInt - MIN_TIMEFRAME_SPAN_SEC)
                                var e = range.endInclusive.roundToInt().coerceIn(0, vodLenInt)
                                if (e - s < MIN_TIMEFRAME_SPAN_SEC) {
                                    if (s + MIN_TIMEFRAME_SPAN_SEC <= vodLenInt) {
                                        e = s + MIN_TIMEFRAME_SPAN_SEC
                                    } else {
                                        s = (e - MIN_TIMEFRAME_SPAN_SEC).coerceAtLeast(0)
                                    }
                                }
                                startInput = if (s <= 0) "" else formatTimestamp(s)
                                endInput = if (e >= vodLenInt) "" else formatTimestamp(e)
                                inlineError = null
                            },
                            valueRange = 0f..maxSliderSec,
                            colors = SliderDefaults.colors(
                                thumbColor = tokens.accentStart,
                                activeTrackColor = tokens.accentStart,
                                inactiveTrackColor = tokens.surface2,
                                activeTickColor = tokens.accentEnd,
                                inactiveTickColor = tokens.hairline
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("timeframe_range_slider")
                        )

                        if (presets.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                presets.forEach { preset ->
                                    val isPresetSelected = (parsedStart ?: 0) == preset.startSec &&
                                        (parsedEnd ?: vodLenInt) == preset.endSec
                                    val interaction = remember { MutableInteractionSource() }
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .heightIn(min = 38.dp)
                                            .pressBounce(interactionSource = interaction)
                                            .raised(
                                                shape = ClipFinderShapes.Pill,
                                                level = DepthLevel.LEVEL_1,
                                                baseColor = if (isPresetSelected) tokens.accentSoft else tokens.surface2
                                            )
                                            .then(
                                                if (isPresetSelected) {
                                                    Modifier.border(
                                                        BorderStroke(1.dp, tokens.accentEnd.copy(alpha = 0.55f)),
                                                        ClipFinderShapes.Pill
                                                    )
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .clip(ClipFinderShapes.Pill)
                                            .clickable(
                                                interactionSource = interaction,
                                                indication = androidx.compose.material3.ripple(color = tokens.accentEnd)
                                            ) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                startInput = if (preset.startSec <= 0) "" else formatTimestamp(preset.startSec)
                                                endInput = if (preset.endSec >= vodLenInt) "" else formatTimestamp(preset.endSec)
                                                inlineError = null
                                            }
                                            .padding(horizontal = 12.dp, vertical = 7.dp)
                                            .testTag(preset.tag),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = stringResource(preset.labelRes),
                                            style = ChipTextStyle,
                                            color = if (isPresetSelected) tokens.indigoText else tokens.textPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else if (hasVodLink) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (isLoadingVodDuration) {
                            Row(
                                modifier = Modifier
                                    .clip(ClipFinderShapes.Pill)
                                    .background(tokens.surface3)
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = tokens.accentStart
                                )
                                Text(
                                    text = stringResource(R.string.timeframe_checking_length),
                                    style = ChipTextStyle,
                                    color = tokens.textSecondary
                                )
                            }
                        } else {
                            PillButton(
                                text = stringResource(R.string.timeframe_btn_check_length),
                                onClick = onFetchVodDuration,
                                variant = PillButtonVariant.TONAL_INDIGO,
                                size = PillButtonSize.COMPACT,
                                leadingIcon = Icons.Rounded.Schedule,
                                modifier = Modifier.testTag("timeframe_check_length_button")
                            )
                        }
                    }
                }

                // Paired Start & End flexible input card
                SheetRowCard {
                    Text(
                        text = stringResource(R.string.timeframe_formats_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        TimeframeBoundColumn(
                            label = stringResource(R.string.video_trim_start_label),
                            value = startInput,
                            placeholder = stringResource(R.string.timeframe_vod_start),
                            parsedSeconds = if (startBlank) 0 else parsedStart,
                            isInvalid = !startBlank && parsedStart == null,
                            minusTag = "timeframe_start_minus_5m",
                            plusTag = "timeframe_start_plus_5m",
                            inputTag = "timeframe_start_input",
                            onValueChange = { incoming ->
                                startInput = filterTimeframeChars(incoming)
                                inlineError = null
                            },
                            onNudge = { delta ->
                                val base = parsedStart ?: 0
                                val next = (base + delta).coerceAtLeast(0).let { cand ->
                                    if (vodLenInt != null) cand.coerceAtMost(vodLenInt - MIN_TIMEFRAME_SPAN_SEC) else cand
                                }
                                startInput = if (next <= 0) "" else formatTimestamp(next)
                                inlineError = null
                            },
                            modifier = Modifier.weight(1f)
                        )

                        TimeframeBoundColumn(
                            label = stringResource(R.string.video_trim_end_label),
                            value = endInput,
                            placeholder = vodLenInt?.let(::formatTimestamp)
                                ?: stringResource(R.string.timeframe_vod_end),
                            parsedSeconds = if (endBlank) vodLenInt else parsedEnd,
                            isInvalid = !endBlank && parsedEnd == null,
                            minusTag = "timeframe_end_minus_5m",
                            plusTag = "timeframe_end_plus_5m",
                            inputTag = "timeframe_end_input",
                            onValueChange = { incoming ->
                                endInput = filterTimeframeChars(incoming)
                                inlineError = null
                            },
                            onNudge = { delta ->
                                val currentEnd = parsedEnd ?: vodLenInt ?: ((parsedStart ?: 0) + 3600)
                                val minAllowed = (parsedStart ?: 0) + MIN_TIMEFRAME_SPAN_SEC
                                val next = (currentEnd + delta).coerceAtLeast(minAllowed).let { cand ->
                                    if (vodLenInt != null) cand.coerceAtMost(vodLenInt) else cand
                                }
                                endInput = if (vodLenInt != null && next >= vodLenInt) "" else formatTimestamp(next)
                                inlineError = null
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (summarySpanSec != null && localGap > 0) {
                    val maxFit = (summarySpanSec / localGap) + 1
                    if (localTop > maxFit) {
                        Text(
                            text = stringResource(R.string.timeframe_capacity_hint_fmt, maxFit, localGap),
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.indigoText,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
            }
        }

        // Range Behavior & Density Parameters
        SheetRowCard {
            TimeframeSwitchRow(
                title = stringResource(R.string.timeframe_clamp_title),
                subtitle = stringResource(R.string.timeframe_clamp_desc),
                checked = clampToTimeframe,
                testTag = "timeframe_switch_clamp",
                onCheckedChange = { clampToTimeframe = it }
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
                    .border(0.5.dp, tokens.hairline)
            )

            TimeframeSwitchRow(
                title = stringResource(R.string.timeframe_fetch_only_title),
                subtitle = stringResource(R.string.timeframe_fetch_only_desc),
                checked = fetchOnlyTimeframe,
                testTag = "timeframe_switch_fetch_only",
                onCheckedChange = { fetchOnlyTimeframe = it }
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
                    .border(0.5.dp, tokens.hairline)
            )

            TimeframeStepperRow(
                label = stringResource(R.string.tune_label_top),
                valueText = localTop.toString(),
                canDecrease = localTop > 1,
                minusTag = "timeframe_top_minus",
                plusTag = "timeframe_top_plus",
                onDecrease = { localTop = (localTop - 1).coerceAtLeast(1) },
                onIncrease = { localTop = (localTop + 1).coerceAtMost(50) }
            )

            TimeframeStepperRow(
                label = stringResource(R.string.tune_label_gap),
                valueText = stringResource(R.string.timeframe_spacing_sec_fmt, localGap),
                canDecrease = localGap > 0,
                minusTag = "timeframe_gap_minus",
                plusTag = "timeframe_gap_plus",
                onDecrease = { localGap = (localGap - 15).coerceAtLeast(0) },
                onIncrease = { localGap = (localGap + 15).coerceAtMost(600) }
            )
        }

        if (currentRange.isActive) {
            PillButton(
                text = stringResource(R.string.timeframe_clear_action),
                onClick = onClear,
                variant = PillButtonVariant.SECONDARY,
                size = PillButtonSize.COMPACT,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("timeframe_clear_sheet_button")
            )
        }
    }
}

@Composable
private fun TimeframeBoundColumn(
    label: String,
    value: String,
    placeholder: String,
    parsedSeconds: Int?,
    isInvalid: Boolean,
    minusTag: String,
    plusTag: String,
    inputTag: String,
    onValueChange: (String) -> Unit,
    onNudge: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalClipFinderTokens.current
    val haptics = LocalHapticFeedback.current

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        SectionEyebrow(
            text = label,
            modifier = Modifier.padding(horizontal = 0.dp)
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .recessed(
                    shape = ClipFinderShapes.Input,
                    baseColor = tokens.surface2
                )
                .then(
                    if (isInvalid) {
                        Modifier.border(1.dp, tokens.errorText, ClipFinderShapes.Input)
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = 12.dp, vertical = 12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = InterFontFamily,
                        fontFeatureSettings = "tnum"
                    ),
                    color = tokens.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    fontFeatureSettings = "tnum",
                    color = tokens.textPrimary
                ),
                cursorBrush = SolidColor(tokens.accentEnd),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Done
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(inputTag)
            )
        }

        val normalizedHint = when {
            isInvalid -> stringResource(R.string.timeframe_error_invalid)
            parsedSeconds != null -> "${formatTimestamp(parsedSeconds)} · ${formatCompactDuration(parsedSeconds)}"
            else -> stringResource(R.string.timeframe_vod_end)
        }
        Text(
            text = normalizedHint,
            style = TimestampSmallStyle,
            color = if (isInvalid) tokens.errorText else tokens.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TimeframeNudgeButton(
                label = stringResource(R.string.timeframe_nudge_minus_5m),
                tag = minusTag,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onNudge(-300)
                },
                modifier = Modifier.weight(1f)
            )
            TimeframeNudgeButton(
                label = stringResource(R.string.timeframe_nudge_plus_5m),
                tag = plusTag,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onNudge(300)
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun TimeframeNudgeButton(
    label: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalClipFinderTokens.current
    val interaction = remember { MutableInteractionSource() }
    val handleClick = rememberPressHapticTrigger(onClick)
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 38.dp)
            .pressBounce(interactionSource = interaction)
            .raised(
                shape = CircleShape,
                level = DepthLevel.LEVEL_1,
                baseColor = tokens.surface2
            )
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.material3.ripple(color = tokens.accentEnd),
                role = Role.Button,
                onClick = handleClick
            )
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = ChipTextStyle.copy(fontFeatureSettings = "tnum"),
            color = tokens.textPrimary,
            maxLines = 1
        )
    }
}

@Composable
private fun TimeframeSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    val tokens = LocalClipFinderTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = tokens.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textSecondary
            )
        }
        RecessedSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun TimeframeStepperRow(
    label: String,
    valueText: String,
    canDecrease: Boolean,
    minusTag: String,
    plusTag: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit
) {
    val tokens = LocalClipFinderTokens.current
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = tokens.textPrimary,
            modifier = Modifier.weight(1f)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StepperIconPill(
                icon = Icons.Rounded.Remove,
                contentDescription = stringResource(R.string.cd_decrease_value),
                enabled = canDecrease,
                tag = minusTag,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDecrease()
                }
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.SemiBold
                ),
                color = tokens.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(54.dp)
            )
            StepperIconPill(
                icon = Icons.Rounded.Add,
                contentDescription = stringResource(R.string.cd_increase_value),
                enabled = true,
                tag = plusTag,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onIncrease()
                }
            )
        }
    }
}

@Composable
private fun StepperIconPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    val tokens = LocalClipFinderTokens.current
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(38.dp)
            .pressBounce(interactionSource = interaction, enabled = enabled)
            .raised(
                shape = CircleShape,
                level = DepthLevel.LEVEL_1,
                baseColor = tokens.surface2
            )
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.material3.ripple(color = tokens.accentEnd),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .alpha(if (enabled) 1f else 0.4f)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tokens.textPrimary,
            modifier = Modifier.size(18.dp)
        )
    }
}

private fun filterTimeframeChars(raw: String): String {
    return raw.filter {
        it.isDigit() || it == ':' || it == 'h' || it == 'H' || it == 'm' || it == 'M' ||
            it == 's' || it == 'S' || it == ' '
    }
}
