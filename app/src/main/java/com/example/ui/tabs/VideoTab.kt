@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.example.ui.tabs

import android.net.Uri
import android.view.ViewGroup
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.AspectMode
import com.example.ClipFinderUiState
import com.example.ClipJobStatus
import com.example.ExportedClip
import com.example.LivePreviewState
import com.example.R
import com.example.SavedClipEntry
import com.example.estimateClipSizeMb
import com.example.formatEstimatedMb
import com.example.formatFileSizeMb
import com.example.formatTimestamp
import com.example.parseFlexibleTimestamp
import com.example.parseTimestamp
import com.example.ui.components.PillButton
import com.example.ui.components.PillButtonSize
import com.example.ui.components.PillButtonVariant
import com.example.ui.components.SectionEyebrow
import com.example.ui.components.SegmentedOption
import com.example.ui.components.SegmentedToggle
import com.example.ui.components.SheetRowCard
import com.example.ui.components.SheetScaffold
import com.example.ui.theme.ButtonTextStyle
import com.example.ui.theme.ChipTextStyle
import com.example.ui.theme.ClipFinderShapes
import com.example.ui.theme.DepthLevel
import com.example.ui.theme.HeroTimeStyle
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalClipFinderTokens
import com.example.ui.theme.LocalEffects
import com.example.ui.theme.TimestampSmallStyle
import com.example.ui.theme.pressBounce
import com.example.ui.theme.raised
import com.example.ui.theme.recessed
import com.example.ui.theme.rememberPressHapticTrigger
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

private enum class TrimDialogTarget {
    START,
    END
}

private val VIDEO_DIMENSION_X_REGEX = Regex("(\\d+)\\s*[xX]\\s*(\\d+)")

private fun normalizeVideoResolution(raw: String): String {
    return raw.replace(VIDEO_DIMENSION_X_REGEX, "$1×$2")
}

@Composable
fun VideoTab(
    uiState: ClipFinderUiState,
    onSelectAspect: (AspectMode) -> Unit,
    onOpenQualitySheet: () -> Unit,
    onStartSecChanged: (String) -> Unit,
    onEndSecChanged: (String) -> Unit,
    onNudgeStart: (Int) -> Unit,
    onNudgeEnd: (Int) -> Unit,
    onPreviewMomentLive: () -> Unit,
    onStopLivePreview: () -> Unit,
    onCreateClip: () -> Unit,
    onSaveToGallery: () -> Unit,
    onShareClip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalClipFinderTokens.current
    val haptics = LocalHapticFeedback.current
    var trimDialogTarget by remember { mutableStateOf<TrimDialogTarget?>(null) }

    val startVal = uiState.startSecInput.toDoubleOrNull() ?: 0.0
    val endVal = uiState.endSecInput.toDoubleOrNull() ?: 30.0
    val clipDurationSec = (endVal - startVal).coerceAtLeast(0.0)
    val hasVodSource = uiState.vodInfo != null || uiState.vodInput.isNotBlank()
    val isStudioBusy = uiState.isForegroundBusy || uiState.isStudioJobActive
    val activeStudioJob = uiState.queueJobs.firstOrNull {
        it.loadIntoStudioOnComplete && it.status != ClipJobStatus.FAILED
    }

    val baseQualityLabel = normalizeVideoResolution(
        uiState.selectedQuality?.name ?: stringResource(R.string.quality_auto)
    )
    val estMb = formatEstimatedMb(estimateClipSizeMb(uiState.selectedQuality, clipDurationSec))
    val qualityPillText = if (estMb != null) "$baseQualityLabel · $estMb" else baseQualityLabel

    val topContentPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 76.dp
    val bottomContentPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 116.dp

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                start = 20.dp,
                end = 20.dp,
                top = topContentPadding,
                bottom = bottomContentPadding
            ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val momentHeaderText = when {
            !uiState.activePreviewTitle.isNullOrBlank() -> uiState.activePreviewTitle
            uiState.activeMomentPeakNumber != null && uiState.activeMomentTimestampSec != null ->
                stringResource(
                    R.string.peak_header_fmt,
                    uiState.activeMomentPeakNumber,
                    formatTimestamp(uiState.activeMomentTimestampSec)
                )
            else -> stringResource(R.string.custom_range_title)
        }

        // 1. Full-width Moment Header + Quality Selector Pill on its own row below (never truncated)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = momentHeaderText,
                style = MaterialTheme.typography.headlineSmall,
                color = tokens.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("video_moment_header")
            )

            if (uiState.timeframe.isActive &&
                uiState.previewingSavedClip == null &&
                uiState.previewingUnsavedId == null
            ) {
                val tfStart = formatTimestamp(uiState.timeframe.startSec ?: 0)
                val tfEnd = uiState.timeframe.endSec?.let(::formatTimestamp)
                    ?: uiState.knownVodLengthSeconds?.toInt()?.takeIf { it > 0 }?.let(::formatTimestamp)
                    ?: stringResource(R.string.timeframe_vod_end)
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(tokens.accentSoft)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                        .testTag("video_timeframe_badge")
                ) {
                    Text(
                        text = stringResource(R.string.video_timeframe_badge_fmt, "$tfStart – $tfEnd"),
                        style = TimestampSmallStyle,
                        color = tokens.indigoText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            val qualityInteraction = remember { MutableInteractionSource() }
            val handleQuality = rememberPressHapticTrigger(onOpenQualitySheet)
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 40.dp)
                    .pressBounce(interactionSource = qualityInteraction, enabled = !isStudioBusy)
                    .raised(
                        shape = ClipFinderShapes.Pill,
                        level = DepthLevel.LEVEL_1,
                        baseColor = tokens.surface2
                    )
                    .clip(ClipFinderShapes.Pill)
                    .clickable(
                        interactionSource = qualityInteraction,
                        indication = androidx.compose.material3.ripple(color = tokens.accentEnd),
                        enabled = !isStudioBusy,
                        role = Role.Button,
                        onClick = handleQuality
                    )
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .testTag("quality_selector_pill"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.HighQuality,
                    contentDescription = null,
                    tint = tokens.indigoText,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = qualityPillText,
                    style = ChipTextStyle,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = tokens.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // 2. 24dp-Radius Raised Preview Stage (larger height reduces empty space below CTA)
        TightMorphingPreviewStage(
            aspectMode = uiState.aspectMode,
            exportedClip = uiState.exportedClip,
            previewingSavedClip = uiState.previewingSavedClip,
            livePreview = uiState.livePreview,
            exportVersion = uiState.exportVersion,
            clipDurationSec = clipDurationSec,
            qualityLabel = baseQualityLabel,
            hasVodSource = hasVodSource,
            isStudioBusy = isStudioBusy,
            onPreviewMomentLive = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onPreviewMomentLive()
            },
            onStopLivePreview = onStopLivePreview,
            stageBlack = tokens.videoStageBlack
        )

        // 3. Aspect Ratio SegmentedToggle
        SegmentedToggle(
            options = listOf(
                SegmentedOption(
                    value = AspectMode.LANDSCAPE,
                    label = stringResource(R.string.aspect_16_9),
                    testTag = "aspect_16_9_pill"
                ),
                SegmentedOption(
                    value = AspectMode.PORTRAIT_9_16,
                    label = stringResource(R.string.aspect_9_16),
                    testTag = "aspect_9_16_pill"
                )
            ),
            selected = uiState.aspectMode,
            enabled = !isStudioBusy,
            onSelect = onSelectAspect
        )

        // 4. Trim Bar Card with Start/End paired directly above their -5s / +5s controls
        HorizontalTrimBarCard(
            startSec = uiState.startSecInput,
            endSec = uiState.endSecInput,
            durationSec = clipDurationSec,
            enabled = !isStudioBusy,
            onEditStartClick = { trimDialogTarget = TrimDialogTarget.START },
            onEditEndClick = { trimDialogTarget = TrimDialogTarget.END },
            onNudgeStart = { delta ->
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onNudgeStart(delta)
            },
            onNudgeEnd = { delta ->
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onNudgeEnd(delta)
            }
        )

        // 5. Primary Create Clip CTA (single high-contrast neutral pill on VideoTab)
        if (activeStudioJob != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .raised(
                        shape = ClipFinderShapes.Pill,
                        level = DepthLevel.LEVEL_1,
                        baseColor = tokens.highContrastButton
                    )
                    .alpha(0.75f)
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .testTag("create_clip_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = tokens.onHighContrastButton
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = activeStudioJob.progressText,
                    style = ButtonTextStyle,
                    color = tokens.onHighContrastButton,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            PillButton(
                text = stringResource(R.string.btn_create_clip),
                onClick = onCreateClip,
                variant = PillButtonVariant.PRIMARY,
                leadingIcon = Icons.Rounded.MovieCreation,
                enabled = !isStudioBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("create_clip_button")
            )
        }

        // 6. Exported / Saved Metadata + Gallery Save & Share Row
        val exported = uiState.exportedClip
        val saved = uiState.previewingSavedClip
        if (exported != null && exported.file.exists()) {
            val durStr = String.format(Locale.US, "%.1fs", exported.durationMs / 1000.0)
            val isReencoded = uiState.previewingUnsavedId?.let { id ->
                uiState.unsavedClips.firstOrNull { it.jobId == id }?.reencodedFallback
            } == true
            val baseMeta = "${exported.width}×${exported.height} · $durStr · ${formatFileSizeMb(exported.sizeBytes)}"
            Text(
                text = if (isReencoded) "$baseMeta · ${stringResource(R.string.badge_reencoded)}" else baseMeta,
                style = TimestampSmallStyle,
                color = tokens.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("studio_clip_meta")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PillButton(
                    text = stringResource(R.string.btn_save_to_gallery),
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSaveToGallery()
                    },
                    variant = PillButtonVariant.TONAL_INDIGO,
                    leadingIcon = Icons.Rounded.SaveAlt,
                    enabled = !isStudioBusy,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_to_gallery_button")
                )

                PillButton(
                    text = stringResource(R.string.btn_share),
                    onClick = onShareClip,
                    variant = PillButtonVariant.SECONDARY,
                    leadingIcon = Icons.Rounded.Share,
                    enabled = !isStudioBusy,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("share_clip_button")
                )
            }
        } else if (saved != null) {
            val durStr = if (saved.durationMs > 0L) {
                String.format(Locale.US, "%.1fs", saved.durationMs / 1000.0)
            } else {
                ""
            }
            val dims = if (saved.width > 0 && saved.height > 0) "${saved.width}×${saved.height}" else null
            val metaLine = listOfNotNull(
                dims,
                durStr.takeIf { it.isNotBlank() },
                formatFileSizeMb(saved.sizeBytes),
                stringResource(R.string.badge_reencoded).takeIf { saved.reencodedFallback }
            ).joinToString(" · ")
            Text(
                text = metaLine,
                style = TimestampSmallStyle,
                color = tokens.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("studio_saved_clip_meta")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .raised(
                            shape = ClipFinderShapes.Pill,
                            level = DepthLevel.LEVEL_1,
                            baseColor = tokens.successContainer
                        )
                        .border(1.dp, tokens.success.copy(alpha = 0.45f), ClipFinderShapes.Pill)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("saved_in_gallery_badge"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = tokens.successText,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.saved_in_gallery_badge),
                        style = ChipTextStyle,
                        color = tokens.onSuccessContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                PillButton(
                    text = stringResource(R.string.btn_share),
                    onClick = onShareClip,
                    variant = PillButtonVariant.SECONDARY,
                    leadingIcon = Icons.Rounded.Share,
                    enabled = !isStudioBusy,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("share_clip_button")
                )
            }
        }
    }

    val activeTarget = trimDialogTarget
    if (activeTarget != null) {
        val isStart = activeTarget == TrimDialogTarget.START
        val currentSeconds = (if (isStart) startVal else endVal).roundToInt().coerceAtLeast(0)
        val otherSeconds = (if (isStart) endVal else startVal).roundToInt().coerceAtLeast(0)
        TrimNumericDialog(
            title = if (isStart) {
                stringResource(R.string.dialog_edit_start_title)
            } else {
                stringResource(R.string.dialog_edit_end_title)
            },
            currentSeconds = currentSeconds,
            otherBoundSeconds = otherSeconds,
            isStart = isStart,
            vodLengthSeconds = uiState.knownVodLengthSeconds,
            onDismiss = { trimDialogTarget = null },
            onApplyValue = { newSecStr ->
                if (isStart) {
                    onStartSecChanged(newSecStr)
                } else {
                    onEndSecChanged(newSecStr)
                }
            },
            onConfirm = { newSecStr ->
                if (isStart) {
                    onStartSecChanged(newSecStr)
                } else {
                    onEndSecChanged(newSecStr)
                }
                trimDialogTarget = null
            }
        )
    }
}

@Composable
private fun TightMorphingPreviewStage(
    aspectMode: AspectMode,
    exportedClip: ExportedClip?,
    previewingSavedClip: SavedClipEntry?,
    livePreview: LivePreviewState,
    exportVersion: Long,
    clipDurationSec: Double,
    qualityLabel: String,
    hasVodSource: Boolean,
    isStudioBusy: Boolean,
    onPreviewMomentLive: () -> Unit,
    onStopLivePreview: () -> Unit,
    stageBlack: Color
) {
    val tokens = LocalClipFinderTokens.current
    val effects = LocalEffects.current
    val targetRatio = if (aspectMode == AspectMode.LANDSCAPE) 16f / 9f else 9f / 16f
    val animatedRatio by animateFloatAsState(
        targetValue = targetRatio,
        animationSpec = if (effects.isLite || effects.reduceMotion) {
            snap()
        } else {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        },
        label = "preview_aspect_ratio"
    )

    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        val maxW = maxWidth
        val maxH = 396.dp
        val frameWidth = minOf(maxW, maxH * animatedRatio)
        val frameHeight = frameWidth / animatedRatio

        Box(
            modifier = Modifier
                .width(frameWidth)
                .height(frameHeight)
                .raised(
                    shape = ClipFinderShapes.Card,
                    level = DepthLevel.LEVEL_2,
                    baseColor = stageBlack
                )
                .clip(ClipFinderShapes.Card)
                .background(stageBlack),
            contentAlignment = Alignment.Center
        ) {
            when {
                exportedClip != null && exportedClip.file.exists() -> {
                    ClipExoPlayerView(
                        mediaUri = Uri.fromFile(exportedClip.file),
                        exportVersion = exportVersion,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                previewingSavedClip != null -> {
                    ClipExoPlayerView(
                        mediaUri = Uri.parse(previewingSavedClip.mediaStoreUri),
                        exportVersion = exportVersion,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                livePreview.isLoading -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 2.5.dp,
                                color = tokens.accentEnd
                            )
                            Text(
                                text = stringResource(R.string.live_preview_loading),
                                style = MaterialTheme.typography.labelLarge,
                                color = Color(0xFFF9FAFB),
                                textAlign = TextAlign.Center
                            )
                        }

                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                                .minimumInteractiveComponentSize()
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.65f))
                                .clickable(onClick = onStopLivePreview)
                                .testTag("live_preview_stop_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.cd_stop_preview),
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                livePreview.isActive && !livePreview.streamUrl.isNullOrBlank() -> {
                    LiveHlsPreviewPlayer(
                        streamUrl = livePreview.streamUrl,
                        qualityLabel = livePreview.qualityLabel,
                        startSec = livePreview.startSec,
                        endSec = livePreview.endSec,
                        version = livePreview.version,
                        onStop = onStopLivePreview,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                else -> {
                    val aspectText = if (aspectMode == AspectMode.LANDSCAPE) "16:9" else "9:16"
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayCircleOutline,
                            contentDescription = null,
                            tint = Color(0xFF9AA3B2),
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = stringResource(R.string.preview_ready_label, aspectText),
                            style = MaterialTheme.typography.titleMedium,
                            color = Color(0xFFF3F5F9),
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(
                                R.string.preview_duration_fmt,
                                formatTimestamp(clipDurationSec.roundToInt()),
                                qualityLabel
                            ),
                            style = TimestampSmallStyle,
                            color = Color(0xFF9AA3B2),
                            textAlign = TextAlign.Center
                        )
                        if (hasVodSource) {
                            Spacer(modifier = Modifier.height(4.dp))
                            val previewInteraction = remember { MutableInteractionSource() }
                            Row(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 44.dp)
                                    .pressBounce(interactionSource = previewInteraction, enabled = !isStudioBusy)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .border(0.75.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                                    .clickable(
                                        interactionSource = previewInteraction,
                                        indication = androidx.compose.material3.ripple(color = Color.White),
                                        enabled = !isStudioBusy,
                                        onClick = onPreviewMomentLive
                                    )
                                    .padding(horizontal = 16.dp, vertical = 9.dp)
                                    .testTag("preview_moment_button"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.btn_preview_moment),
                                    style = ChipTextStyle,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ClipExoPlayerView(
    mediaUri: Uri,
    exportVersion: Long,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val player = remember(mediaUri.toString(), exportVersion) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(mediaUri))
            repeatMode = Player.REPEAT_MODE_ALL
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(player) {
        onDispose {
            player.release()
        }
    }

    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                useController = true
                this.player = player
            }
        },
        update = { view ->
            if (view.player !== player) {
                view.player = player
            }
        },
        modifier = modifier.testTag("exo_player_view")
    )
}

@Composable
private fun LiveHlsPreviewPlayer(
    streamUrl: String,
    qualityLabel: String,
    startSec: Double,
    endSec: Double,
    version: Long,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val tokens = LocalClipFinderTokens.current
    var loopEnabled by remember(version) { mutableStateOf(true) }

    val startMs = (startSec * 1000.0).toLong().coerceAtLeast(0L)
    val endMs = (endSec * 1000.0).toLong().coerceAtLeast(startMs + 1000L)

    val player = remember(streamUrl, version) {
        ExoPlayer.Builder(context).build().apply {
            val item = MediaItem.Builder()
                .setUri(streamUrl)
                .setMimeType(MimeTypes.APPLICATION_M3U8)
                .build()
            setMediaItem(item)
            seekTo(startMs)
            prepare()
            playWhenReady = true
        }
    }

    LaunchedEffect(player, startMs, endMs, loopEnabled) {
        while (true) {
            delay(200L)
            if (player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_BUFFERING) {
                val pos = player.currentPosition
                if (pos >= endMs) {
                    if (loopEnabled) {
                        player.seekTo(startMs)
                        if (!player.isPlaying) {
                            player.play()
                        }
                    } else if (player.isPlaying) {
                        player.pause()
                        player.seekTo(startMs)
                    }
                }
            }
        }
    }

    DisposableEffect(player) {
        onDispose {
            player.release()
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    useController = true
                    this.player = player
                }
            },
            update = { view ->
                if (view.player !== player) {
                    view.player = player
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .testTag("live_hls_player_view")
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.68f))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = stringResource(
                        R.string.live_preview_badge_fmt,
                        normalizeVideoResolution(qualityLabel.ifBlank { "HLS" })
                    ),
                    style = TimestampSmallStyle,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val loopInteraction = remember { MutableInteractionSource() }
                val stopInteraction = remember { MutableInteractionSource() }
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 32.dp)
                        .pressBounce(interactionSource = loopInteraction)
                        .clip(CircleShape)
                        .background(
                            if (loopEnabled) tokens.accentStart.copy(alpha = 0.88f)
                            else Color.Black.copy(alpha = 0.68f)
                        )
                        .clickable(
                            interactionSource = loopInteraction,
                            indication = androidx.compose.material3.ripple(color = Color.White),
                            onClick = { loopEnabled = !loopEnabled }
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("live_preview_loop_toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Repeat,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (loopEnabled) {
                            stringResource(R.string.live_preview_loop_on)
                        } else {
                            stringResource(R.string.live_preview_loop_off)
                        },
                        style = ChipTextStyle,
                        color = Color.White
                    )
                }

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(34.dp)
                        .pressBounce(interactionSource = stopInteraction)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.68f))
                        .clickable(
                            interactionSource = stopInteraction,
                            indication = androidx.compose.material3.ripple(color = Color.White),
                            onClick = onStop
                        )
                        .testTag("live_preview_stop_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_stop_preview),
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HorizontalTrimBarCard(
    startSec: String,
    endSec: String,
    durationSec: Double,
    enabled: Boolean,
    onEditStartClick: () -> Unit,
    onEditEndClick: () -> Unit,
    onNudgeStart: (Int) -> Unit,
    onNudgeEnd: (Int) -> Unit
) {
    val tokens = LocalClipFinderTokens.current
    val integerFormatter = remember { NumberFormat.getIntegerInstance(Locale.US) }
    val startVal = startSec.toDoubleOrNull() ?: 0.0
    val endVal = endSec.toDoubleOrNull() ?: 0.0
    val startSecondsRounded = startVal.roundToInt().coerceAtLeast(0)
    val endSecondsRounded = endVal.roundToInt().coerceAtLeast(0)
    val startSecondsFormatted = synchronized(integerFormatter) { integerFormatter.format(startSecondsRounded) }
    val endSecondsFormatted = synchronized(integerFormatter) { integerFormatter.format(endSecondsRounded) }

    val durationLabel = if (durationSec % 1.0 == 0.0) {
        "${durationSec.toLong()}s"
    } else {
        String.format(Locale.US, "%.1fs", durationSec)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .raised(
                shape = ClipFinderShapes.Card,
                level = DepthLevel.LEVEL_2,
                baseColor = tokens.surface2
            )
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        // Left column: START field + direct -5s / +5s pair below it
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val startInteraction = remember { MutableInteractionSource() }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .pressBounce(interactionSource = startInteraction, enabled = enabled)
                    .recessed(
                        shape = ClipFinderShapes.Input,
                        baseColor = tokens.surface3
                    )
                    .clip(ClipFinderShapes.Input)
                    .clickable(
                        interactionSource = startInteraction,
                        indication = androidx.compose.material3.ripple(color = tokens.accentEnd),
                        enabled = enabled,
                        onClick = onEditStartClick
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("trim_start_tap"),
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                SectionEyebrow(
                    text = stringResource(R.string.video_trim_start_label),
                    modifier = Modifier.padding(horizontal = 0.dp)
                )
                Text(
                    text = formatTimestamp(startSecondsRounded),
                    style = HeroTimeStyle,
                    color = tokens.textPrimary,
                    maxLines = 1
                )
                Text(
                    text = "$startSecondsFormatted s",
                    style = TimestampSmallStyle,
                    color = tokens.textSecondary,
                    maxLines = 1
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TrimNudgeChip(
                    text = stringResource(R.string.nudge_minus_5),
                    enabled = enabled,
                    tag = "trim_start_minus_5",
                    onClick = { onNudgeStart(-5) },
                    modifier = Modifier.weight(1f)
                )
                TrimNudgeChip(
                    text = stringResource(R.string.nudge_plus_5),
                    enabled = enabled,
                    tag = "trim_start_plus_5",
                    onClick = { onNudgeStart(5) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Center duration pill aligned to the upper timestamp cards
        Box(
            modifier = Modifier
                .padding(top = 26.dp)
                .clip(CircleShape)
                .background(tokens.accentSoft)
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .testTag("trim_duration_badge"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = durationLabel,
                style = ChipTextStyle,
                color = tokens.indigoText
            )
        }

        // Right column: END field + direct -5s / +5s pair below it
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val endInteraction = remember { MutableInteractionSource() }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .pressBounce(interactionSource = endInteraction, enabled = enabled)
                    .recessed(
                        shape = ClipFinderShapes.Input,
                        baseColor = tokens.surface3
                    )
                    .clip(ClipFinderShapes.Input)
                    .clickable(
                        interactionSource = endInteraction,
                        indication = androidx.compose.material3.ripple(color = tokens.accentEnd),
                        enabled = enabled,
                        onClick = onEditEndClick
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("trim_end_tap"),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                SectionEyebrow(
                    text = stringResource(R.string.video_trim_end_label),
                    modifier = Modifier.padding(horizontal = 0.dp)
                )
                Text(
                    text = formatTimestamp(endSecondsRounded),
                    style = HeroTimeStyle,
                    color = tokens.textPrimary,
                    maxLines = 1
                )
                Text(
                    text = "$endSecondsFormatted s",
                    style = TimestampSmallStyle,
                    color = tokens.textSecondary,
                    maxLines = 1
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TrimNudgeChip(
                    text = stringResource(R.string.nudge_minus_5),
                    enabled = enabled,
                    tag = "trim_end_minus_5",
                    onClick = { onNudgeEnd(-5) },
                    modifier = Modifier.weight(1f)
                )
                TrimNudgeChip(
                    text = stringResource(R.string.nudge_plus_5),
                    enabled = enabled,
                    tag = "trim_end_plus_5",
                    onClick = { onNudgeEnd(5) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun TrimNudgeChip(
    text: String,
    enabled: Boolean,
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
            .heightIn(min = 44.dp)
            .pressBounce(interactionSource = interaction, enabled = enabled)
            .raised(
                shape = ClipFinderShapes.Pill,
                level = DepthLevel.LEVEL_1,
                baseColor = tokens.surface3
            )
            .clip(ClipFinderShapes.Pill)
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.material3.ripple(color = tokens.accentEnd),
                enabled = enabled,
                role = Role.Button,
                onClick = handleClick
            )
            .alpha(if (enabled) 1f else 0.45f)
            .padding(vertical = 8.dp)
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

@Composable
private fun TrimNumericDialog(
    title: String,
    currentSeconds: Int,
    otherBoundSeconds: Int,
    isStart: Boolean,
    vodLengthSeconds: Double?,
    onDismiss: () -> Unit,
    onApplyValue: (String) -> Unit,
    onConfirm: (String) -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalClipFinderTokens.current
    val initialFormatted = remember(currentSeconds) { formatTimestamp(currentSeconds) }
    var fieldValue by remember(initialFormatted) {
        mutableStateOf(
            TextFieldValue(
                text = initialFormatted,
                selection = TextRange(0, initialFormatted.length)
            )
        )
    }
    var inlineError by remember(initialFormatted) { mutableStateOf<String?>(null) }
    var wasFocused by remember { mutableStateOf(false) }
    var isDismissed by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(80L)
        runCatching { focusRequester.requestFocus() }
    }

    fun validateInput(raw: String): Int? {
        val parsed = parseFlexibleTimestamp(raw)
        if (parsed == null) {
            inlineError = context.getString(R.string.trim_error_invalid_format)
            return null
        }
        val maxLen = vodLengthSeconds?.takeIf { it > 0.0 }
        if (maxLen != null && parsed.toDouble() > maxLen) {
            inlineError = context.getString(
                R.string.trim_error_beyond_vod_fmt,
                formatTimestamp(maxLen.toInt())
            )
            return null
        }
        val invalidDuration = if (isStart) {
            otherBoundSeconds <= parsed + 3
        } else {
            parsed <= otherBoundSeconds + 3
        }
        if (invalidDuration) {
            inlineError = context.getString(R.string.trim_error_min_duration)
            return null
        }
        inlineError = null
        return parsed
    }

    SheetScaffold(
        title = title,
        subtitle = stringResource(R.string.trim_timestamp_hint),
        primaryActionLabel = stringResource(R.string.btn_save),
        onPrimaryAction = {
            val parsed = validateInput(fieldValue.text)
            if (parsed != null) {
                isDismissed = true
                onConfirm(parsed.toString())
            }
        },
        primaryActionTestTag = "trim_dialog_confirm",
        onDismiss = {
            isDismissed = true
            onDismiss()
        },
        scrollable = false
    ) {
        SheetRowCard {
            OutlinedTextField(
                value = fieldValue,
                onValueChange = { next ->
                    val filtered = next.text.filter {
                        it.isDigit() || it == ':' || it == 'h' || it == 'H' ||
                            it == 'm' || it == 'M' || it == 's' || it == 'S' || it == ' '
                    }
                    val sel = if (filtered == next.text) {
                        next.selection
                    } else {
                        TextRange(filtered.length)
                    }
                    fieldValue = next.copy(text = filtered, selection = sel)
                    inlineError = null
                },
                singleLine = true,
                isError = inlineError != null,
                placeholder = {
                    Text(
                        text = stringResource(R.string.trim_timestamp_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )
                },
                supportingText = {
                    val err = inlineError
                    Text(
                        text = err ?: stringResource(R.string.trim_timestamp_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (err != null) tokens.errorText else tokens.textSecondary
                    )
                },
                textStyle = HeroTimeStyle.copy(
                    fontFamily = InterFontFamily,
                    color = tokens.textPrimary
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = tokens.surface3,
                    unfocusedContainerColor = tokens.surface3,
                    focusedBorderColor = tokens.accentEnd,
                    unfocusedBorderColor = tokens.hairline,
                    errorBorderColor = tokens.errorText,
                    cursorColor = tokens.accentEnd
                ),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        val parsed = validateInput(fieldValue.text)
                        if (parsed != null) {
                            isDismissed = true
                            onConfirm(parsed.toString())
                        }
                    }
                ),
                shape = ClipFinderShapes.Input,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onFocusChanged { focusState ->
                        if (focusState.isFocused && !wasFocused) {
                            wasFocused = true
                            val textToSelect = if (inlineError == null) {
                                formatTimestamp(currentSeconds)
                            } else {
                                fieldValue.text
                            }
                            fieldValue = TextFieldValue(
                                text = textToSelect,
                                selection = TextRange(0, textToSelect.length)
                            )
                        } else if (!focusState.isFocused && wasFocused) {
                            wasFocused = false
                            if (!isDismissed) {
                                val parsed = validateInput(fieldValue.text)
                                if (parsed != null) {
                                    onApplyValue(parsed.toString())
                                }
                            }
                        }
                    }
                    .testTag("trim_dialog_input")
            )
        }

        PillButton(
            text = stringResource(R.string.btn_cancel),
            onClick = {
                isDismissed = true
                onDismiss()
            },
            variant = PillButtonVariant.SECONDARY,
            size = PillButtonSize.COMPACT,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
