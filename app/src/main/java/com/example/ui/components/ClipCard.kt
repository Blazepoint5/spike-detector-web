package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.AspectMode
import com.example.EffectsLevel
import com.example.R
import com.example.ui.theme.ChipTextStyle
import com.example.ui.theme.ClipFinderShapes
import com.example.ui.theme.ClipFinderTheme
import com.example.ui.theme.DepthLevel
import com.example.ui.theme.LocalClipFinderTokens
import com.example.ui.theme.TimestampSmallStyle
import com.example.ui.theme.pressBounce
import com.example.ui.theme.raised
import com.example.ui.theme.recessed
import com.example.ui.theme.rememberPressHapticTrigger
import com.example.ui.theme.rememberPressProgress

enum class ClipCardState {
    QUEUED,
    DOWNLOADING,
    CUTTING,
    DONE,
    FAILED
}

data class ClipCardAction(
    val icon: ImageVector,
    val contentDescription: String,
    val onClick: () -> Unit,
    val tint: Color? = null,
    val enabled: Boolean = true,
    val isDestructive: Boolean = false,
    val testTag: String? = null
)

@Composable
fun ClipCard(
    title: String,
    durationText: String,
    aspect: AspectMode,
    state: ClipCardState,
    metaLine: String,
    modifier: Modifier = Modifier,
    thumbnail: Bitmap? = null,
    progressFraction: Float? = null,
    secondaryBadgeText: String? = null,
    errorNote: String? = null,
    errorTestTag: String? = null,
    requestedVsActualText: String? = null,
    exportPathText: String? = null,
    exportPathTestTag: String? = null,
    diagnosticsText: String? = null,
    diagnosticsTestTag: String? = null,
    cornerAction: ClipCardAction? = null,
    actions: List<ClipCardAction> = emptyList(),
    onCardClick: (() -> Unit)? = null
) {
    val tokens = LocalClipFinderTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressProgress by rememberPressProgress(interactionSource, enabled = onCardClick != null)
    val handleClick = rememberPressHapticTrigger { onCardClick?.invoke() }

    val hasDetails = !requestedVsActualText.isNullOrBlank() ||
        !exportPathText.isNullOrBlank() ||
        !diagnosticsText.isNullOrBlank()
    var detailsExpanded by remember(state == ClipCardState.FAILED) {
        mutableStateOf(state == ClipCardState.FAILED && hasDetails)
    }

    val (stateLabel, stateBgColor, stateTextColor, stateIcon) = when (state) {
        ClipCardState.QUEUED -> Tuple4(
            stringResource(R.string.status_queued),
            tokens.surface3,
            tokens.textSecondary,
            Icons.Rounded.Schedule
        )
        ClipCardState.DOWNLOADING -> Tuple4(
            stringResource(R.string.chip_downloading),
            tokens.accentSoft,
            tokens.indigoText,
            Icons.Rounded.Download
        )
        ClipCardState.CUTTING -> Tuple4(
            stringResource(R.string.chip_cutting),
            tokens.accentSoft,
            tokens.indigoText,
            Icons.Rounded.ContentCut
        )
        ClipCardState.DONE -> Tuple4(
            stringResource(R.string.chip_done),
            tokens.successContainer,
            tokens.successText,
            Icons.Rounded.Check
        )
        ClipCardState.FAILED -> Tuple4(
            stringResource(R.string.status_failed),
            tokens.errorContainer,
            tokens.errorText,
            Icons.Rounded.ErrorOutline
        )
    }

    val isExporting = state == ClipCardState.DOWNLOADING || state == ClipCardState.CUTTING
    val allActions = remember(actions, cornerAction) {
        if (cornerAction != null) actions + cornerAction else actions
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onCardClick != null) {
                    Modifier
                        .pressBounce(interactionSource = interactionSource)
                        .raised(
                            shape = ClipFinderShapes.Card,
                            level = DepthLevel.LEVEL_1,
                            baseColor = tokens.surface2,
                            pressProgress = pressProgress
                        )
                        .clip(ClipFinderShapes.Card)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = androidx.compose.material3.ripple(color = tokens.accentEnd),
                            onClick = handleClick
                        )
                } else {
                    Modifier.raised(
                        shape = ClipFinderShapes.Card,
                        level = DepthLevel.LEVEL_1,
                        baseColor = tokens.surface2
                    )
                }
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val thumbWidth = if (aspect == AspectMode.PORTRAIT_9_16) 52.dp else 88.dp
            val thumbRatio = if (aspect == AspectMode.PORTRAIT_9_16) 9f / 16f else 16f / 9f

            Column(
                modifier = Modifier.width(thumbWidth),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(thumbRatio)
                        .clip(ClipFinderShapes.Thumbnail)
                        .background(tokens.videoStageBlack)
                ) {
                    if (thumbnail != null) {
                        Image(
                            bitmap = thumbnail.asImageBitmap(),
                            contentDescription = stringResource(R.string.cd_clip_thumbnail),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Movie,
                                contentDescription = stringResource(R.string.cd_clip_thumbnail),
                                tint = Color.White.copy(alpha = 0.45f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    if (durationText.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.Black.copy(alpha = 0.72f))
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = durationText,
                                style = TimestampSmallStyle,
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    }
                }

                if (isExporting) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .recessed(shape = CircleShape, baseColor = tokens.surface3)
                    ) {
                        val fraction = (progressFraction ?: 0.25f).coerceIn(0.06f, 1f)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(tokens.accentStart, tokens.accentEnd)
                                    )
                                )
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Title + Status chip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(stateBgColor)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = stateIcon,
                            contentDescription = null,
                            tint = stateTextColor,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = stateLabel,
                            style = ChipTextStyle,
                            color = stateTextColor,
                            maxLines = 1
                        )
                    }
                }

                // Single meta line (resolution appears once with ×, file size, aspect)
                if (metaLine.isNotBlank() || !secondaryBadgeText.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (metaLine.isNotBlank()) {
                            Text(
                                text = metaLine,
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                        if (!secondaryBadgeText.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(tokens.surface3)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = secondaryBadgeText,
                                    style = TimestampSmallStyle,
                                    color = tokens.textSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Compact actions row + inline Details chevron
                if (hasDetails || allActions.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        if (hasDetails) {
                            val expandCd = stringResource(R.string.cd_expand_details)
                            Row(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 36.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button) { detailsExpanded = !detailsExpanded }
                                    .padding(horizontal = 4.dp, vertical = 4.dp)
                                    .semantics { contentDescription = expandCd },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.clips_details_toggle),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = tokens.textSecondary
                                )
                                Icon(
                                    imageVector = if (detailsExpanded) {
                                        Icons.Rounded.KeyboardArrowUp
                                    } else {
                                        Icons.Rounded.KeyboardArrowDown
                                    },
                                    contentDescription = null,
                                    tint = tokens.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.width(1.dp))
                        }

                        if (allActions.isNotEmpty()) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                allActions.forEach { action ->
                                    ClipIconActionButton(action = action)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!errorNote.isNullOrBlank()) {
            Text(
                text = errorNote,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.errorText,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = if (errorTestTag != null) Modifier.testTag(errorTestTag) else Modifier
            )
        }

        AnimatedVisibility(visible = hasDetails && detailsExpanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(tokens.surface3.copy(alpha = if (tokens.isDark) 0.55f else 0.45f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (!requestedVsActualText.isNullOrBlank()) {
                    Text(
                        text = requestedVsActualText,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )
                }
                if (!exportPathText.isNullOrBlank()) {
                    Text(
                        text = exportPathText,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary,
                        modifier = if (exportPathTestTag != null) {
                            Modifier.testTag(exportPathTestTag)
                        } else {
                            Modifier
                        }
                    )
                }
                if (!diagnosticsText.isNullOrBlank()) {
                    Text(
                        text = diagnosticsText,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary,
                        modifier = if (diagnosticsTestTag != null) {
                            Modifier.testTag(diagnosticsTestTag)
                        } else {
                            Modifier
                        }
                    )
                }
            }
        }
    }
}

private data class Tuple4<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
private fun ClipIconActionButton(action: ClipCardAction) {
    val tokens = LocalClipFinderTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    val handleClick = rememberPressHapticTrigger(action.onClick)
    val iconTint = action.tint ?: if (action.isDestructive) tokens.errorText else tokens.textPrimary

    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(44.dp)
            .pressBounce(interactionSource = interactionSource, enabled = action.enabled)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(color = iconTint),
                enabled = action.enabled,
                role = Role.Button,
                onClick = handleClick
            )
            .then(
                if (action.testTag != null) Modifier.testTag(action.testTag) else Modifier
            )
            .semantics { contentDescription = action.contentDescription },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = action.icon,
            contentDescription = null,
            tint = if (action.enabled) iconTint else tokens.textTertiary,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Preview(name = "ClipCard Light", showBackground = true, backgroundColor = 0xFFE6E9F4)
@Composable
private fun ClipCardLightPreview() {
    ClipFinderTheme(darkTheme = false, effectsLevel = EffectsLevel.RICH) {
        val tokens = LocalClipFinderTokens.current
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ClipCard(
                title = "Peak #1 · Clutch ending",
                durationText = "0:35",
                aspect = AspectMode.LANDSCAPE,
                state = ClipCardState.CUTTING,
                progressFraction = 0.64f,
                metaLine = "1920×1080 · 28.0 MB · 16:9",
                cornerAction = ClipCardAction(Icons.Rounded.Close, "Cancel", {}, tokens.textSecondary)
            )
            ClipCard(
                title = "Peak #2 · Chat reaction",
                durationText = "0:30",
                aspect = AspectMode.PORTRAIT_9_16,
                state = ClipCardState.DONE,
                secondaryBadgeText = "re-encoded",
                metaLine = "720×1280 · 18.4 MB · 9:16",
                exportPathText = "Path: transcode",
                actions = listOf(
                    ClipCardAction(Icons.Rounded.PlayArrow, "Preview", {}, tokens.indigoText),
                    ClipCardAction(Icons.Rounded.SaveAlt, "Save", {}, tokens.successText),
                    ClipCardAction(Icons.Rounded.Share, "Share", {}, tokens.textPrimary)
                ),
                cornerAction = ClipCardAction(Icons.Rounded.DeleteOutline, "Delete", {}, tokens.errorText, isDestructive = true)
            )
        }
    }
}

@Preview(name = "ClipCard Dark", showBackground = true, backgroundColor = 0xFF090B12)
@Composable
private fun ClipCardDarkPreview() {
    ClipFinderTheme(darkTheme = true, effectsLevel = EffectsLevel.RICH) {
        val tokens = LocalClipFinderTokens.current
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ClipCard(
                title = "Peak #3 · Overtime goal",
                durationText = "0:34",
                aspect = AspectMode.LANDSCAPE,
                state = ClipCardState.FAILED,
                metaLine = "1920×1080 · 16:9",
                errorNote = "ERROR_CODE_MUXING_FAILED: Could not join initial segment",
                exportPathText = "Path: trim-optimized",
                actions = listOf(
                    ClipCardAction(Icons.Rounded.Refresh, "Retry", {}, tokens.indigoText),
                    ClipCardAction(Icons.Rounded.Close, "Dismiss", {}, tokens.textSecondary)
                )
            )
        }
    }
}
