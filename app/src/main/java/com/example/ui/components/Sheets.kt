@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.AspectMode
import com.example.BatchClipTarget
import com.example.R
import com.example.SpikeDetector
import com.example.VodQuality
import com.example.estimateClipSizeMb
import com.example.formatEstimatedMb
import com.example.ui.theme.ChipTextStyle
import com.example.ui.theme.DepthLevel
import com.example.ui.theme.LocalClipFinderTokens
import com.example.ui.theme.pressBounce
import com.example.ui.theme.raised
import com.example.ui.theme.rememberPressProgress
import java.util.Locale

@Composable
fun QualityPickerBottomSheet(
    qualities: List<VodQuality>,
    selectedQuality: VodQuality?,
    clipDurationSec: Double,
    isLoading: Boolean,
    onSelectQuality: (VodQuality) -> Unit,
    onRefreshQualities: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalClipFinderTokens.current

    SheetScaffold(
        title = stringResource(R.string.quality_sheet_title),
        subtitle = stringResource(R.string.quality_sheet_subtitle),
        onDismiss = onDismiss
    ) {
        Text(
            text = stringResource(R.string.quality_portrait_note),
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        when {
            isLoading -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = tokens.accentStart
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.quality_loading),
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                }
            }

            qualities.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(R.string.quality_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary,
                        textAlign = TextAlign.Center
                    )
                    PillButton(
                        text = stringResource(R.string.btn_fetch_qualities),
                        onClick = onRefreshQualities,
                        variant = PillButtonVariant.SECONDARY,
                        size = PillButtonSize.COMPACT,
                        leadingIcon = Icons.Rounded.Refresh
                    )
                }
            }

            else -> {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    qualities.forEachIndexed { idx, quality ->
                        val isSelected = selectedQuality?.groupId == quality.groupId &&
                            selectedQuality.name == quality.name
                        QualityOptionRow(
                            quality = quality,
                            clipDurationSec = clipDurationSec,
                            isSelected = isSelected,
                            tag = "quality_option_$idx",
                            onClick = { onSelectQuality(quality) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BatchClipBottomSheet(
    initialTargets: List<BatchClipTarget>,
    initialPreRollSec: Int,
    initialPostRollSec: Int,
    qualities: List<VodQuality>,
    initialQuality: VodQuality?,
    isLoadingQualities: Boolean,
    onRefreshQualities: () -> Unit,
    onQueueClips: (List<BatchClipTarget>, AspectMode, VodQuality?) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalClipFinderTokens.current
    var targets by remember(initialTargets) { mutableStateOf(initialTargets) }
    var preRollSec by remember(initialPreRollSec) { mutableIntStateOf(initialPreRollSec) }
    var postRollSec by remember(initialPostRollSec) { mutableIntStateOf(initialPostRollSec) }
    var expandedPeakIndex by remember(initialTargets) { mutableStateOf<Int?>(null) }
    var selectedAspect by remember { mutableStateOf(AspectMode.PORTRAIT_9_16) }
    var chosenQuality by remember(initialQuality, qualities) {
        mutableStateOf(initialQuality ?: qualities.firstOrNull())
    }

    val avgDurationSec = remember(targets) {
        if (targets.isNotEmpty()) {
            targets.map { (it.endSec - it.startSec).coerceAtLeast(1.0) }.average()
        } else {
            (preRollSec + postRollSec).coerceAtLeast(1).toDouble()
        }
    }

    val primaryCtaLabel = if (targets.size == 1) {
        stringResource(R.string.btn_queue_clip_single)
    } else {
        stringResource(R.string.btn_queue_clips_fmt, targets.size)
    }

    SheetScaffold(
        title = stringResource(R.string.batch_sheet_title),
        subtitle = stringResource(R.string.batch_sheet_subtitle_fmt, targets.size),
        primaryActionLabel = primaryCtaLabel,
        primaryActionEnabled = targets.isNotEmpty(),
        onPrimaryAction = { onQueueClips(targets, selectedAspect, chosenQuality) },
        primaryActionTestTag = "batch_queue_confirm_button",
        onDismiss = onDismiss
    ) {
        SectionEyebrow(text = stringResource(R.string.batch_label_all_trim))

        SheetRowCard {
            BatchGlobalTrimRow(
                label = stringResource(R.string.batch_label_preroll),
                valueText = "${preRollSec}s",
                minusTag = "batch_preroll_minus_5",
                plusTag = "batch_preroll_plus_5",
                onAdjust = { delta ->
                    val nextPre = (preRollSec + delta).coerceAtLeast(0)
                    val applied = nextPre - preRollSec
                    if (applied != 0) {
                        preRollSec = nextPre
                        targets = targets.map { t ->
                            val maxStart = (t.endSec - 1.0).coerceAtLeast(0.0)
                            t.copy(startSec = (t.startSec - applied).coerceIn(0.0, maxStart))
                        }
                    }
                }
            )
            BatchGlobalTrimRow(
                label = stringResource(R.string.batch_label_postroll),
                valueText = "${postRollSec}s",
                minusTag = "batch_postroll_minus_5",
                plusTag = "batch_postroll_plus_5",
                onAdjust = { delta ->
                    val nextPost = (postRollSec + delta).coerceAtLeast(0)
                    val applied = nextPost - postRollSec
                    if (applied != 0) {
                        postRollSec = nextPost
                        targets = targets.map { t ->
                            t.copy(endSec = maxOf(t.startSec + 1.0, t.endSec + applied))
                        }
                    }
                }
            )
        }

        if (targets.isNotEmpty()) {
            SectionEyebrow(text = stringResource(R.string.batch_label_selected_clips))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                targets.forEach { target ->
                    val isExpanded = expandedPeakIndex == target.peakIndex
                    BatchClipTargetRow(
                        target = target,
                        expanded = isExpanded,
                        onToggleExpand = {
                            expandedPeakIndex = if (isExpanded) null else target.peakIndex
                        },
                        onNudgeStart = { delta ->
                            targets = targets.map { item ->
                                if (item.peakIndex == target.peakIndex) {
                                    val maxStart = (item.endSec - 1.0).coerceAtLeast(0.0)
                                    item.copy(startSec = (item.startSec + delta).coerceIn(0.0, maxStart))
                                } else {
                                    item
                                }
                            }
                        },
                        onNudgeEnd = { delta ->
                            targets = targets.map { item ->
                                if (item.peakIndex == target.peakIndex) {
                                    item.copy(endSec = maxOf(item.startSec + 1.0, item.endSec + delta))
                                } else {
                                    item
                                }
                            }
                        }
                    )
                }
            }
        }

        SectionEyebrow(text = stringResource(R.string.batch_label_aspect))

        SegmentedToggle(
            options = listOf(
                SegmentedOption(
                    value = AspectMode.LANDSCAPE,
                    label = stringResource(R.string.aspect_16_9),
                    testTag = "batch_aspect_${AspectMode.LANDSCAPE.name}"
                ),
                SegmentedOption(
                    value = AspectMode.PORTRAIT_9_16,
                    label = stringResource(R.string.aspect_9_16),
                    testTag = "batch_aspect_${AspectMode.PORTRAIT_9_16.name}"
                )
            ),
            selected = selectedAspect,
            onSelect = { selectedAspect = it }
        )

        SectionEyebrow(text = stringResource(R.string.batch_label_quality))

        Text(
            text = stringResource(R.string.quality_portrait_note),
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        when {
            isLoadingQualities -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = tokens.accentStart
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.quality_loading),
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )
                }
            }

            qualities.isEmpty() -> {
                PillButton(
                    text = stringResource(R.string.btn_fetch_qualities),
                    onClick = onRefreshQualities,
                    variant = PillButtonVariant.SECONDARY,
                    size = PillButtonSize.COMPACT,
                    leadingIcon = Icons.Rounded.Refresh,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            else -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    qualities.take(5).forEachIndexed { idx, quality ->
                        val active = chosenQuality?.groupId == quality.groupId &&
                            chosenQuality?.name == quality.name
                        QualityOptionRow(
                            quality = quality,
                            clipDurationSec = avgDurationSec,
                            clipCount = targets.size.coerceAtLeast(1),
                            isSelected = active,
                            tag = "batch_quality_option_$idx",
                            onClick = { chosenQuality = quality }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BatchGlobalTrimRow(
    label: String,
    valueText: String,
    minusTag: String,
    plusTag: String,
    onAdjust: (Int) -> Unit
) {
    val tokens = LocalClipFinderTokens.current
    Row(
        modifier = Modifier.fillMaxWidth(),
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
            BatchNudgeChip(
                text = stringResource(R.string.nudge_minus_5),
                tag = minusTag,
                onClick = { onAdjust(-5) }
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge,
                color = tokens.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(42.dp)
            )
            BatchNudgeChip(
                text = stringResource(R.string.nudge_plus_5),
                tag = plusTag,
                onClick = { onAdjust(5) }
            )
        }
    }
}

@Composable
private fun BatchClipTargetRow(
    target: BatchClipTarget,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onNudgeStart: (Int) -> Unit,
    onNudgeEnd: (Int) -> Unit
) {
    val tokens = LocalClipFinderTokens.current
    val durSec = (target.endSec - target.startSec).coerceAtLeast(1.0)
    val summaryText = "#${target.rank} · ${SpikeDetector.hms(target.peakTimestampSec.toDouble())} · ${formatCompactDuration(durSec)}"
    val cardShape = RoundedCornerShape(18.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .raised(
                shape = cardShape,
                level = DepthLevel.LEVEL_1,
                baseColor = if (expanded) tokens.accentSoft else tokens.surface3
            )
            .then(
                if (expanded) {
                    Modifier.border(1.dp, tokens.accentEnd.copy(alpha = 0.55f), cardShape)
                } else {
                    Modifier
                }
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(onClick = onToggleExpand)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .testTag("batch_clip_row_${target.peakIndex}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = summaryText,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum"
                ),
                color = tokens.textPrimary,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = tokens.textSecondary,
                modifier = Modifier.size(20.dp)
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${stringResource(R.string.batch_label_start)}: ${SpikeDetector.hms(target.startSec)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.textSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        BatchNudgeChip(
                            text = stringResource(R.string.nudge_minus_5),
                            tag = "batch_clip_${target.peakIndex}_start_minus_5",
                            onClick = { onNudgeStart(-5) }
                        )
                        BatchNudgeChip(
                            text = stringResource(R.string.nudge_plus_5),
                            tag = "batch_clip_${target.peakIndex}_start_plus_5",
                            onClick = { onNudgeStart(5) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${stringResource(R.string.batch_label_end)}: ${SpikeDetector.hms(target.endSec)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.textSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        BatchNudgeChip(
                            text = stringResource(R.string.nudge_minus_5),
                            tag = "batch_clip_${target.peakIndex}_end_minus_5",
                            onClick = { onNudgeEnd(-5) }
                        )
                        BatchNudgeChip(
                            text = stringResource(R.string.nudge_plus_5),
                            tag = "batch_clip_${target.peakIndex}_end_plus_5",
                            onClick = { onNudgeEnd(5) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BatchNudgeChip(
    text: String,
    tag: String,
    onClick: () -> Unit
) {
    val tokens = LocalClipFinderTokens.current
    val interaction = remember { MutableInteractionSource() }
    val pressProgress by rememberPressProgress(interaction)
    Box(
        modifier = Modifier
            .pressBounce(interactionSource = interaction)
            .heightIn(min = 38.dp)
            .raised(
                shape = CircleShape,
                level = DepthLevel.LEVEL_1,
                baseColor = tokens.surface2,
                pressProgress = pressProgress
            )
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.material3.ripple(color = tokens.accentEnd),
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = ChipTextStyle,
            color = tokens.textPrimary
        )
    }
}

private fun formatCompactDuration(sec: Double): String {
    return if (sec % 1.0 == 0.0) "${sec.toLong()}s" else String.format(Locale.US, "%.1fs", sec)
}

@Composable
private fun QualityOptionRow(
    quality: VodQuality,
    clipDurationSec: Double,
    clipCount: Int = 1,
    isSelected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    val tokens = LocalClipFinderTokens.current
    val interaction = remember { MutableInteractionSource() }
    val pressProgress by rememberPressProgress(interaction)
    val rowShape = RoundedCornerShape(18.dp)

    val fpsText = if (quality.fps > 0.0) {
        "${String.format(Locale.US, "%.0f", quality.fps)}fps"
    } else {
        ""
    }
    val singleEstMb = estimateClipSizeMb(quality, clipDurationSec)
    val estText = if (clipCount > 1 && singleEstMb != null) {
        val perClip = formatEstimatedMb(singleEstMb)
        val total = formatEstimatedMb(singleEstMb * clipCount)
        if (perClip != null && total != null) {
            stringResource(R.string.quality_est_batch_fmt, perClip, total)
        } else {
            perClip?.let { stringResource(R.string.quality_est_16_9_fmt, it) }
        }
    } else {
        formatEstimatedMb(singleEstMb)?.let { stringResource(R.string.quality_est_16_9_fmt, it) }
    }
    val cleanRes = quality.resolution.replace('x', '×').replace('X', '×')
    val meta = listOfNotNull(
        cleanRes.takeIf { it.isNotBlank() },
        fpsText.takeIf { it.isNotBlank() },
        estText
    ).joinToString(" · ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .pressBounce(interactionSource = interaction)
            .raised(
                shape = rowShape,
                level = DepthLevel.LEVEL_1,
                baseColor = if (isSelected) tokens.accentSoft else tokens.surface3,
                pressProgress = pressProgress
            )
            .then(
                if (isSelected) {
                    Modifier.border(1.dp, tokens.accentEnd.copy(alpha = 0.60f), rowShape)
                } else {
                    Modifier
                }
            )
            .clip(rowShape)
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.material3.ripple(color = tokens.accentEnd),
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = quality.name.replace(Regex("(\\d+)\\s*[xX]\\s*(\\d+)"), "$1×$2"),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = tokens.textPrimary
            )
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary
                )
            }
        }
        if (isSelected) {
            Box(
                modifier = Modifier.size(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = tokens.indigoText,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
