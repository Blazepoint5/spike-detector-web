package com.example.ui.tabs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.AspectMode
import com.example.ClipFinderUiState
import com.example.ClipJobStatus
import com.example.ClipQueueJob
import com.example.ClipsSubTab
import com.example.R
import com.example.SavedClipEntry
import com.example.UnsavedClipEntry
import com.example.VodHistoryEntry
import com.example.formatFileSizeMb
import com.example.formatTimestamp
import com.example.ui.components.ClipCard
import com.example.ui.components.ClipCardAction
import com.example.ui.components.ClipCardState
import com.example.ui.components.EmptyState
import com.example.ui.components.PillButton
import com.example.ui.components.PillButtonVariant
import com.example.ui.components.SectionEyebrow
import com.example.ui.components.SegmentedOption
import com.example.ui.components.SegmentedToggle
import com.example.ui.theme.ClipFinderShapes
import com.example.ui.theme.DepthLevel
import com.example.ui.theme.LocalClipFinderTokens
import com.example.ui.theme.TimestampSmallStyle
import com.example.ui.theme.pressBounce
import com.example.ui.theme.raised
import com.example.ui.theme.rememberPressHapticTrigger
import com.example.ui.theme.rememberSharedListEntranceProgress
import com.example.ui.theme.staggeredEntrance
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

private data class VodClipGroup(
    val vodId: String,
    val title: String,
    val channelName: String,
    val thumbnailUrl: String,
    val jobs: List<ClipQueueJob>,
    val unsaved: List<UnsavedClipEntry>
)

private data class SavedVodClipGroup(
    val groupKey: String,
    val title: String,
    val thumbnailUrl: String,
    val entries: List<SavedClipEntry>
)

private val DIMENSION_X_REGEX = Regex("(\\d+)\\s*[xX]\\s*(\\d+)")

private fun normalizeResolutionText(raw: String): String {
    return raw.replace(DIMENSION_X_REGEX, "$1×$2")
}

@Composable
fun ClipsTab(
    uiState: ClipFinderUiState,
    onSelectSubTab: (ClipsSubTab) -> Unit,
    onCancelOrDismissJob: (String) -> Unit,
    onRetryJob: (String) -> Unit,
    onPreviewUnsaved: (UnsavedClipEntry) -> Unit,
    onSaveUnsaved: (String) -> Unit,
    onSaveAllUnsaved: () -> Unit,
    onShareUnsaved: (UnsavedClipEntry) -> Unit,
    onDeleteUnsaved: (String) -> Unit,
    onPreviewSaved: (SavedClipEntry) -> Unit,
    onShareSaved: (SavedClipEntry) -> Unit,
    onRemoveSaved: (String) -> Unit,
    onLoadHistory: (VodHistoryEntry) -> Unit,
    onDeleteHistory: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalClipFinderTokens.current
    val haptics = LocalHapticFeedback.current
    val expandedState = remember { mutableStateMapOf<String, Boolean>() }
    val expandedSavedState = remember { mutableStateMapOf<String, Boolean>() }
    val integerFormatter = remember { NumberFormat.getIntegerInstance(Locale.US) }

    val groups = remember(uiState.queueJobs, uiState.unsavedClips) {
        buildVodClipGroups(uiState.queueJobs, uiState.unsavedClips)
    }
    val savedGroups = remember(uiState.savedClips) {
        buildSavedVodClipGroups(uiState.savedClips)
    }
    val listEntranceProgress = rememberSharedListEntranceProgress(triggerKey = uiState.clipsSubTab)

    val topContentPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 76.dp
    val bottomContentPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 116.dp
    val queueCount = (uiState.queueJobs.size + uiState.unsavedClips.size).takeIf { it > 0 }
    val savedCount = uiState.savedClips.size.takeIf { it > 0 }
    val historyCount = uiState.historyEntries.size.takeIf { it > 0 }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = topContentPadding,
            bottom = bottomContentPadding
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "clips_subtab_pill", contentType = "subtab_toggle") {
            SegmentedToggle(
                options = listOf(
                    SegmentedOption(
                        value = ClipsSubTab.QUEUE_UNSAVED,
                        label = stringResource(R.string.subtab_queue_unsaved),
                        testTag = "clips_subtab_queue",
                        badgeCount = queueCount
                    ),
                    SegmentedOption(
                        value = ClipsSubTab.SAVED,
                        label = stringResource(R.string.subtab_saved),
                        testTag = "clips_subtab_saved",
                        badgeCount = savedCount
                    ),
                    SegmentedOption(
                        value = ClipsSubTab.VOD_HISTORY,
                        label = stringResource(R.string.subtab_vod_history),
                        testTag = "clips_subtab_history",
                        badgeCount = historyCount
                    )
                ),
                selected = uiState.clipsSubTab,
                onSelect = onSelectSubTab
            )
        }

        when (uiState.clipsSubTab) {
            ClipsSubTab.QUEUE_UNSAVED -> {
                if (uiState.unsavedClips.size > 1) {
                    item(key = "save_all_unsaved", contentType = "save_all_cta") {
                        PillButton(
                            text = "${stringResource(R.string.btn_save_all_unsaved)} (${uiState.unsavedClips.size})",
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSaveAllUnsaved()
                            },
                            variant = PillButtonVariant.TONAL_INDIGO,
                            leadingIcon = Icons.Rounded.SaveAlt,
                            enabled = !uiState.isForegroundBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("save_all_unsaved_button")
                        )
                    }
                }

                if (groups.isEmpty()) {
                    item(key = "empty_queue_state", contentType = "empty_state") {
                        EmptyState(
                            icon = Icons.Rounded.FolderCopy,
                            title = stringResource(R.string.clips_empty_queue_title),
                            body = stringResource(R.string.clips_empty_queue_subtitle),
                            badgeColor = tokens.badgeIndigo
                        )
                    }
                } else {
                    itemsIndexed(
                        items = groups,
                        key = { _, it -> "group_${it.vodId}" },
                        contentType = { _, _ -> "vod_group" }
                    ) { index, group ->
                        val expanded = expandedState[group.vodId] ?: true
                        VodGroupSection(
                            group = group,
                            expanded = expanded,
                            thumbnail = uiState.vodThumbnails[group.thumbnailUrl],
                            isBusySaving = uiState.isForegroundBusy,
                            onToggleExpand = { expandedState[group.vodId] = !expanded },
                            onCancelOrDismissJob = onCancelOrDismissJob,
                            onRetryJob = onRetryJob,
                            onPreviewUnsaved = onPreviewUnsaved,
                            onSaveUnsaved = onSaveUnsaved,
                            onShareUnsaved = onShareUnsaved,
                            onDeleteUnsaved = onDeleteUnsaved,
                            modifier = Modifier.staggeredEntrance(
                                index = index,
                                sharedProgress = listEntranceProgress
                            )
                        )
                    }
                }
            }

            ClipsSubTab.SAVED -> {
                if (savedGroups.isEmpty()) {
                    item(key = "empty_saved_state", contentType = "empty_state") {
                        EmptyState(
                            icon = Icons.Rounded.VideoLibrary,
                            title = stringResource(R.string.clips_empty_saved_title),
                            body = stringResource(R.string.clips_empty_saved_subtitle),
                            badgeColor = tokens.badgeGreen
                        )
                    }
                } else {
                    itemsIndexed(
                        items = savedGroups,
                        key = { _, it -> "saved_group_${it.groupKey}" },
                        contentType = { _, _ -> "saved_vod_group" }
                    ) { index, group ->
                        val expanded = expandedSavedState[group.groupKey] ?: true
                        SavedVodGroupSection(
                            group = group,
                            expanded = expanded,
                            thumbnail = uiState.vodThumbnails[group.thumbnailUrl],
                            onToggleExpand = { expandedSavedState[group.groupKey] = !expanded },
                            onPreviewSaved = onPreviewSaved,
                            onShareSaved = onShareSaved,
                            onRemoveSaved = { id ->
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onRemoveSaved(id)
                            },
                            modifier = Modifier.staggeredEntrance(
                                index = index,
                                sharedProgress = listEntranceProgress
                            )
                        )
                    }
                }
            }

            ClipsSubTab.VOD_HISTORY -> {
                if (uiState.historyEntries.isEmpty()) {
                    item(key = "empty_history_state", contentType = "empty_state") {
                        EmptyState(
                            icon = Icons.Rounded.History,
                            title = stringResource(R.string.clips_empty_history_title),
                            body = stringResource(R.string.clips_empty_history_subtitle),
                            badgeColor = tokens.badgeIndigo
                        )
                    }
                } else {
                    itemsIndexed(
                        items = uiState.historyEntries,
                        key = { _, it -> "history_${it.id}" },
                        contentType = { _, _ -> "history_entry" }
                    ) { index, entry ->
                        val formattedMsgs = remember(entry.messageCount) {
                            synchronized(integerFormatter) { integerFormatter.format(entry.messageCount) }
                        }
                        HistoryEntryCard(
                            entry = entry,
                            formattedMsgs = formattedMsgs,
                            thumbnail = uiState.vodThumbnails[entry.thumbnailUrl],
                            onLoad = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onLoadHistory(entry)
                            },
                            onDelete = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onDeleteHistory(entry.id)
                            },
                            modifier = Modifier.staggeredEntrance(
                                index = index,
                                sharedProgress = listEntranceProgress
                            )
                        )
                    }
                }
            }
        }
    }
}

/**
 * Plain section header directly on the page background (no card-inside-card);
 * each ClipCard inside stands on its own with F1 depth.
 */
@Composable
private fun VodGroupSection(
    group: VodClipGroup,
    expanded: Boolean,
    thumbnail: android.graphics.Bitmap?,
    isBusySaving: Boolean,
    onToggleExpand: () -> Unit,
    onCancelOrDismissJob: (String) -> Unit,
    onRetryJob: (String) -> Unit,
    onPreviewUnsaved: (UnsavedClipEntry) -> Unit,
    onSaveUnsaved: (String) -> Unit,
    onShareUnsaved: (UnsavedClipEntry) -> Unit,
    onDeleteUnsaved: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalClipFinderTokens.current
    val haptics = LocalHapticFeedback.current
    val activeCount = group.jobs.count { it.status != ClipJobStatus.FAILED }
    val unsavedCount = group.unsaved.size

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("vod_group_${group.vodId}"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(ClipFinderShapes.Input)
                .clickable(onClick = onToggleExpand)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(68.dp)
                    .height(40.dp)
                    .clip(ClipFinderShapes.Thumbnail)
                    .background(tokens.surface3),
                contentAlignment = Alignment.Center
            ) {
                if (thumbnail != null) {
                    Image(
                        bitmap = thumbnail.asImageBitmap(),
                        contentDescription = stringResource(R.string.cd_vod_thumbnail),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.LiveTv,
                        contentDescription = null,
                        tint = tokens.textTertiary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = group.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.clips_group_subtitle_fmt, activeCount, unsavedCount),
                    style = MaterialTheme.typography.labelLarge,
                    color = tokens.textSecondary
                )
            }

            Icon(
                imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = stringResource(R.string.cd_expand_group),
                tint = tokens.textSecondary
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                group.jobs.forEach { job ->
                    val isFailed = job.status == ClipJobStatus.FAILED
                    val aspectShort = if (job.aspect == AspectMode.LANDSCAPE) "16:9" else "9:16"
                    val cardState = when (job.status) {
                        ClipJobStatus.QUEUED -> ClipCardState.QUEUED
                        ClipJobStatus.DOWNLOADING -> ClipCardState.DOWNLOADING
                        ClipJobStatus.CUTTING -> ClipCardState.CUTTING
                        ClipJobStatus.FAILED -> ClipCardState.FAILED
                    }
                    val exportDetail = if (isFailed) {
                        listOfNotNull(
                            job.exportErrorCode?.takeIf { it.isNotBlank() },
                            job.exportErrorCause?.takeIf { it.isNotBlank() }
                        ).joinToString(": ").ifBlank { null }
                    } else {
                        null
                    }
                    val metaLine = if (isFailed) {
                        listOfNotNull(
                            job.errorMessage?.takeIf { it.isNotBlank() },
                            aspectShort
                        ).joinToString(" · ")
                    } else {
                        listOfNotNull(
                            job.qualityName.takeIf { it.isNotBlank() }?.let(::normalizeResolutionText),
                            aspectShort,
                            job.progressText.takeIf { it.isNotBlank() }
                        ).joinToString(" · ")
                    }

                    ClipCard(
                        title = job.clipLabel,
                        durationText = formatCompactDuration((job.endSec - job.startSec).coerceAtLeast(1.0)),
                        aspect = job.aspect,
                        state = cardState,
                        metaLine = metaLine,
                        thumbnail = thumbnail,
                        progressFraction = job.progressFraction,
                        errorNote = exportDetail,
                        errorTestTag = "job_export_error_${job.jobId}",
                        exportPathText = job.exportPath?.takeIf { it.isNotBlank() }?.let {
                            stringResource(R.string.clips_path_fmt, it)
                        },
                        exportPathTestTag = "job_export_path_${job.jobId}",
                        diagnosticsText = job.segmentDiagnostics?.takeIf { it.isNotBlank() },
                        diagnosticsTestTag = "job_segment_diagnostics_${job.jobId}",
                        cornerAction = ClipCardAction(
                            icon = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_cancel_task),
                            onClick = { onCancelOrDismissJob(job.jobId) },
                            tint = tokens.textSecondary,
                            testTag = "cancel_job_${job.jobId}"
                        ),
                        actions = if (isFailed) {
                            listOf(
                                ClipCardAction(
                                    icon = Icons.Rounded.Refresh,
                                    contentDescription = stringResource(R.string.btn_retry),
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onRetryJob(job.jobId)
                                    },
                                    tint = tokens.indigoText,
                                    testTag = "retry_job_${job.jobId}"
                                )
                            )
                        } else {
                            emptyList()
                        },
                        modifier = Modifier.testTag("queue_job_${job.jobId}")
                    )
                }

                if (group.unsaved.isNotEmpty()) {
                    SectionEyebrow(
                        text = stringResource(R.string.clips_unsaved_heading),
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }

                group.unsaved.forEach { entry ->
                    val aspectShort = if (entry.aspect == AspectMode.LANDSCAPE) "16:9" else "9:16"
                    val actualDims = if (entry.width > 0 && entry.height > 0) {
                        "${entry.width}×${entry.height}"
                    } else {
                        null
                    }
                    val normalizedQuality = entry.qualityName.takeIf { it.isNotBlank() }?.let(::normalizeResolutionText)
                    val metaLine = listOfNotNull(
                        actualDims ?: normalizedQuality,
                        formatFileSizeMb(entry.sizeBytes),
                        aspectShort
                    ).joinToString(" · ")
                    val requestedVsActual = if (actualDims != null && normalizedQuality != null) {
                        stringResource(R.string.clips_details_res_fmt, normalizedQuality, actualDims)
                    } else {
                        null
                    }

                    ClipCard(
                        title = entry.clipLabel,
                        durationText = formatMsDuration(entry.durationMs),
                        aspect = entry.aspect,
                        state = ClipCardState.DONE,
                        metaLine = metaLine,
                        thumbnail = thumbnail,
                        secondaryBadgeText = if (entry.reencodedFallback) {
                            stringResource(R.string.badge_reencoded)
                        } else {
                            null
                        },
                        requestedVsActualText = requestedVsActual,
                        exportPathText = entry.exportPath.takeIf { it.isNotBlank() }?.let {
                            stringResource(R.string.clips_path_fmt, it)
                        },
                        exportPathTestTag = "unsaved_export_path_${entry.jobId}",
                        cornerAction = ClipCardAction(
                            icon = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete_entry),
                            onClick = { onDeleteUnsaved(entry.jobId) },
                            tint = tokens.errorText,
                            enabled = !isBusySaving,
                            isDestructive = true,
                            testTag = "delete_unsaved_${entry.jobId}"
                        ),
                        actions = listOf(
                            ClipCardAction(
                                icon = Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(R.string.btn_preview),
                                onClick = { onPreviewUnsaved(entry) },
                                tint = tokens.indigoText,
                                enabled = !isBusySaving,
                                testTag = "preview_unsaved_${entry.jobId}"
                            ),
                            ClipCardAction(
                                icon = Icons.Rounded.SaveAlt,
                                contentDescription = stringResource(R.string.btn_save_to_gallery),
                                onClick = { onSaveUnsaved(entry.jobId) },
                                tint = tokens.successText,
                                enabled = !isBusySaving,
                                testTag = "save_unsaved_${entry.jobId}"
                            ),
                            ClipCardAction(
                                icon = Icons.Rounded.Share,
                                contentDescription = stringResource(R.string.btn_share),
                                onClick = { onShareUnsaved(entry) },
                                tint = tokens.textPrimary,
                                enabled = !isBusySaving,
                                testTag = "share_unsaved_${entry.jobId}"
                            )
                        ),
                        onCardClick = if (!isBusySaving) {
                            { onPreviewUnsaved(entry) }
                        } else {
                            null
                        },
                        modifier = Modifier.testTag("unsaved_clip_${entry.jobId}")
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedVodGroupSection(
    group: SavedVodClipGroup,
    expanded: Boolean,
    thumbnail: android.graphics.Bitmap?,
    onToggleExpand: () -> Unit,
    onPreviewSaved: (SavedClipEntry) -> Unit,
    onShareSaved: (SavedClipEntry) -> Unit,
    onRemoveSaved: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalClipFinderTokens.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("saved_vod_group_${group.groupKey}"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(ClipFinderShapes.Input)
                .clickable(onClick = onToggleExpand)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(68.dp)
                    .height(40.dp)
                    .clip(ClipFinderShapes.Thumbnail)
                    .background(tokens.surface3),
                contentAlignment = Alignment.Center
            ) {
                if (thumbnail != null) {
                    Image(
                        bitmap = thumbnail.asImageBitmap(),
                        contentDescription = stringResource(R.string.cd_vod_thumbnail),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.LiveTv,
                        contentDescription = null,
                        tint = tokens.textTertiary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = group.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.clips_saved_group_subtitle_fmt, group.entries.size),
                    style = MaterialTheme.typography.labelLarge,
                    color = tokens.textSecondary
                )
            }

            Icon(
                imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = stringResource(R.string.cd_expand_group),
                tint = tokens.textSecondary
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                group.entries.forEach { entry ->
                    val aspectShort = if (entry.aspect == AspectMode.LANDSCAPE) "16:9" else "9:16"
                    val actualDims = if (entry.width > 0 && entry.height > 0) {
                        "${entry.width}×${entry.height}"
                    } else {
                        null
                    }
                    val normalizedQuality = entry.qualityName.takeIf { it.isNotBlank() }?.let(::normalizeResolutionText)
                    val metaLine = listOfNotNull(
                        actualDims ?: normalizedQuality,
                        formatFileSizeMb(entry.sizeBytes),
                        aspectShort
                    ).joinToString(" · ")
                    val requestedVsActual = if (actualDims != null && normalizedQuality != null) {
                        stringResource(R.string.clips_details_res_fmt, normalizedQuality, actualDims)
                    } else {
                        null
                    }

                    ClipCard(
                        title = entry.peakLabel,
                        durationText = if (entry.durationMs > 0L) formatMsDuration(entry.durationMs) else "",
                        aspect = entry.aspect,
                        state = ClipCardState.DONE,
                        metaLine = metaLine,
                        thumbnail = thumbnail,
                        secondaryBadgeText = if (entry.reencodedFallback) {
                            stringResource(R.string.badge_reencoded)
                        } else {
                            null
                        },
                        requestedVsActualText = requestedVsActual,
                        exportPathText = entry.exportPath.takeIf { it.isNotBlank() }?.let {
                            stringResource(R.string.clips_path_fmt, it)
                        },
                        exportPathTestTag = "saved_export_path_${entry.id}",
                        cornerAction = ClipCardAction(
                            icon = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.btn_remove),
                            onClick = { onRemoveSaved(entry.id) },
                            tint = tokens.errorText,
                            isDestructive = true,
                            testTag = "remove_saved_${entry.id}"
                        ),
                        actions = listOf(
                            ClipCardAction(
                                icon = Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(R.string.btn_preview),
                                onClick = { onPreviewSaved(entry) },
                                tint = tokens.indigoText,
                                testTag = "preview_saved_${entry.id}"
                            ),
                            ClipCardAction(
                                icon = Icons.Rounded.Share,
                                contentDescription = stringResource(R.string.btn_share),
                                onClick = { onShareSaved(entry) },
                                tint = tokens.textPrimary,
                                testTag = "share_saved_${entry.id}"
                            )
                        ),
                        onCardClick = { onPreviewSaved(entry) },
                        modifier = Modifier.testTag("saved_clip_${entry.id}")
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryEntryCard(
    entry: VodHistoryEntry,
    formattedMsgs: String,
    thumbnail: android.graphics.Bitmap?,
    onLoad: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalClipFinderTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    val handleClick = rememberPressHapticTrigger(onLoad)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .pressBounce(interactionSource = interactionSource)
            .raised(
                shape = ClipFinderShapes.Card,
                level = DepthLevel.LEVEL_1,
                baseColor = tokens.surface2
            )
            .clip(ClipFinderShapes.Card)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(color = tokens.accentEnd),
                onClick = handleClick
            )
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("history_entry_${entry.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .width(92.dp)
                .height(54.dp)
                .clip(ClipFinderShapes.Thumbnail)
                .background(tokens.surface3),
            contentAlignment = Alignment.Center
        ) {
            when {
                thumbnail != null -> {
                    Image(
                        bitmap = thumbnail.asImageBitmap(),
                        contentDescription = stringResource(R.string.cd_vod_thumbnail),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                entry.vodId == null -> {
                    Icon(
                        imageVector = Icons.Rounded.FileOpen,
                        contentDescription = null,
                        tint = tokens.indigoText,
                        modifier = Modifier.size(22.dp)
                    )
                }
                else -> {
                    Icon(
                        imageVector = Icons.Rounded.LiveTv,
                        contentDescription = null,
                        tint = tokens.textTertiary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.titleMedium,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (entry.channelName.isNotBlank()) {
                    Text(
                        text = entry.channelName,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = tokens.indigoText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = formatTimestamp(entry.lengthSeconds.toInt()),
                    style = TimestampSmallStyle,
                    color = tokens.textSecondary
                )
            }
            Text(
                text = stringResource(R.string.clips_history_meta_fmt, formattedMsgs, entry.peakCount),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textSecondary
            )
            if (entry.rangeStartSec != null || entry.rangeEndSec != null) {
                val rStart = formatTimestamp(entry.rangeStartSec ?: 0)
                val rEnd = entry.rangeEndSec?.let(::formatTimestamp)
                    ?: entry.lengthSeconds.toInt().takeIf { it > 0 }?.let(::formatTimestamp)
                    ?: stringResource(R.string.timeframe_vod_end)
                Text(
                    text = stringResource(R.string.history_range_badge_fmt, "$rStart – $rEnd"),
                    style = TimestampSmallStyle,
                    color = tokens.indigoText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else if (entry.fetchedStartSec != null || entry.fetchedEndSec != null) {
                Text(
                    text = stringResource(R.string.history_partial_badge),
                    style = TimestampSmallStyle,
                    color = tokens.indigoText,
                    maxLines = 1
                )
            }
        }

        IconButton(
            onClick = onDelete,
            modifier = Modifier
                .size(48.dp)
                .testTag("delete_history_${entry.id}")
        ) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = stringResource(R.string.cd_delete_entry),
                tint = tokens.errorText,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

private fun formatCompactDuration(sec: Double): String {
    val total = sec.roundToInt().coerceAtLeast(0)
    val mins = total / 60
    val rem = total % 60
    return if (mins > 0) String.format(Locale.US, "%d:%02d", mins, rem) else "${total}s"
}

private fun formatMsDuration(durationMs: Long): String {
    if (durationMs <= 0L) return ""
    val sec = (durationMs / 1000.0)
    return formatCompactDuration(sec)
}

private fun buildVodClipGroups(
    jobs: List<ClipQueueJob>,
    unsaved: List<UnsavedClipEntry>
): List<VodClipGroup> {
    val map = LinkedHashMap<String, VodClipGroup>()
    for (job in jobs) {
        val existing = map[job.vodId]
        if (existing == null) {
            map[job.vodId] = VodClipGroup(
                vodId = job.vodId,
                title = job.vodTitle,
                channelName = job.channelName,
                thumbnailUrl = job.thumbnailUrl,
                jobs = listOf(job),
                unsaved = emptyList()
            )
        } else {
            map[job.vodId] = existing.copy(jobs = existing.jobs + job)
        }
    }
    for (entry in unsaved) {
        val existing = map[entry.vodId]
        if (existing == null) {
            map[entry.vodId] = VodClipGroup(
                vodId = entry.vodId,
                title = entry.vodTitle,
                channelName = entry.channelName,
                thumbnailUrl = entry.thumbnailUrl,
                jobs = emptyList(),
                unsaved = listOf(entry)
            )
        } else {
            map[entry.vodId] = existing.copy(unsaved = existing.unsaved + entry)
        }
    }
    return map.values.toList()
}

private fun buildSavedVodClipGroups(saved: List<SavedClipEntry>): List<SavedVodClipGroup> {
    val map = LinkedHashMap<String, SavedVodClipGroup>()
    for (entry in saved) {
        val key = entry.vodId.ifBlank { entry.vodTitle.ifBlank { entry.id } }
        val existing = map[key]
        if (existing == null) {
            map[key] = SavedVodClipGroup(
                groupKey = key,
                title = entry.vodTitle.ifBlank { "Twitch Clip" },
                thumbnailUrl = entry.thumbnailUrl,
                entries = listOf(entry)
            )
        } else {
            map[key] = existing.copy(entries = existing.entries + entry)
        }
    }
    return map.values.toList()
}
