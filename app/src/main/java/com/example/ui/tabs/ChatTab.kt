package com.example.ui.tabs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ClipFinderUiState
import com.example.R
import com.example.SearchSortMode
import com.example.TimeframeRange
import com.example.formatCompactDuration
import com.example.formatTimestamp
import com.example.ui.components.EmptyState
import com.example.ui.components.GlossBadge
import com.example.ui.components.MetricRing
import com.example.ui.components.MetricSkeletonCard
import com.example.ui.components.PeakCard
import com.example.ui.components.PeakMoodTone
import com.example.ui.components.PillButton
import com.example.ui.components.PillButtonSize
import com.example.ui.components.PillButtonVariant
import com.example.ui.components.SegmentedOption
import com.example.ui.components.SegmentedToggle
import com.example.ui.components.SkeletonBlock
import com.example.ui.components.SpikeGraphCard
import com.example.ui.components.parsePeakTag
import com.example.ui.theme.ChipTextStyle
import com.example.ui.theme.ClipFinderShapes
import com.example.ui.theme.DepthLevel
import com.example.ui.theme.LocalClipFinderTokens
import com.example.ui.theme.LocalEffects
import com.example.ui.theme.MotionTokens
import com.example.ui.theme.SectionEyebrowStyle
import com.example.ui.theme.TabularStatStyle
import com.example.ui.theme.TimestampSmallStyle
import com.example.ui.theme.pressBounce
import com.example.ui.theme.raised
import com.example.ui.theme.rememberPressHapticTrigger
import com.example.ui.theme.rememberSharedListEntranceProgress
import com.example.ui.theme.staggeredEntrance
import java.text.NumberFormat
import java.util.Locale

private data class SearchPresetChip(
    val labelRes: Int,
    val terms: String,
    val tag: String
)

private val SEARCH_PRESET_CHIPS = listOf(
    SearchPresetChip(R.string.chip_funny, "kekw, lul, lmao, 💀", "search_chip_funny"),
    SearchPresetChip(R.string.chip_hype, "pog, holy, insane, w", "search_chip_hype"),
    SearchPresetChip(R.string.chip_shock, "nah, no way, bruh, cooked", "search_chip_shock"),
    SearchPresetChip(R.string.chip_clip_it, "clip it, clipped", "search_chip_clip_it")
)

@Composable
fun ChatTab(
    uiState: ClipFinderUiState,
    onVodInputChanged: (String) -> Unit,
    onAnalyzeVod: () -> Unit,
    onImportJsonClick: () -> Unit,
    onOpenTimeframeSheet: () -> Unit,
    onClearTimeframe: () -> Unit,
    onToggleChartZoom: () -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onRunSearch: () -> Unit,
    onSelectSearchPreset: (String) -> Unit,
    onClearSearch: () -> Unit,
    onSearchSortModeChanged: (SearchSortMode) -> Unit,
    onSelectPeak: (Int) -> Unit,
    onPreviewPeak: (Int) -> Unit,
    onClipPeak: (Int) -> Unit,
    onToggleMultiSelect: () -> Unit,
    onTogglePeakSelection: (Int) -> Unit,
    onSelectAllOrClear: () -> Unit,
    onOpenBatchSheet: () -> Unit,
    onShowError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalClipFinderTokens.current
    val clipboard = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    val integerFormatter = remember { NumberFormat.getIntegerInstance(Locale.US) }

    val analysis = uiState.analysis
    val peaks = analysis?.peaks.orEmpty()
    val displayedMoments = uiState.displayedMoments
    val activeSelectionIndex = if (uiState.isSearchActive) {
        uiState.selectedSearchIndex
    } else {
        uiState.selectedPeakIndex
    }
    val showStickyBatchBar = uiState.isMultiSelectMode && uiState.selectedPeakIndices.isNotEmpty()
    val listEntranceProgress = rememberSharedListEntranceProgress(
        triggerKey = Triple(analysis, uiState.isSearchActive, uiState.searchSortMode)
    )

    val headerItemsCount = remember(
        uiState.vodInfo,
        uiState.importedFileName,
        analysis,
        uiState.isSearchActive,
        displayedMoments.size
    ) {
        var count = 2 // link_pill_bar + timeframe_bar
        if (analysis == null) {
            count += 1
        } else {
            if (uiState.vodInfo != null || uiState.importedFileName != null) count += 1
            count += 4 // stats + summary chips + spike graph + search card
            if (uiState.isSearchActive || displayedMoments.isNotEmpty()) count += 1
        }
        count
    }

    LaunchedEffect(
        uiState.selectedPeakIndex,
        uiState.selectedSearchIndex,
        uiState.isSearchActive,
        analysis,
        uiState.searchSortMode
    ) {
        if (uiState.isMultiSelectMode) return@LaunchedEffect
        val idx = activeSelectionIndex ?: return@LaunchedEffect
        if (analysis != null && idx in displayedMoments.indices) {
            val targetItem = headerItemsCount + idx
            val visible = listState.layoutInfo.visibleItemsInfo.any { it.index == targetItem }
            if (!visible) {
                listState.animateScrollToItem(targetItem)
            }
        }
    }

    val topContentPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 76.dp
    val bottomContentPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
        (if (showStickyBatchBar) 184.dp else 116.dp)

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = topContentPadding,
                bottom = bottomContentPadding
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. 56dp Link Pill Bar
            item(key = "link_pill_bar", contentType = "link_bar") {
                LinkPillBar(
                    vodInput = uiState.vodInput,
                    isBusy = uiState.isForegroundBusy,
                    onVodInputChanged = onVodInputChanged,
                    onPasteClick = {
                        val clipText = clipboard.getText()?.text?.trim().orEmpty()
                        if (clipText.isNotEmpty()) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onVodInputChanged(clipText)
                        } else {
                            onShowError("Clipboard does not contain text.")
                        }
                    },
                    onAnalyzeClick = onAnalyzeVod
                )
            }

            // 1b. Analysis Timeframe Bar (always accessible pre- and post-analysis)
            item(key = "timeframe_bar", contentType = "timeframe_bar") {
                TimeframeBar(
                    timeframe = uiState.timeframe,
                    knownVodLengthSeconds = uiState.knownVodLengthSeconds,
                    isPartialChatFetch = uiState.isPartialChatFetch,
                    isBusy = uiState.isForegroundBusy,
                    onOpenTimeframeSheet = onOpenTimeframeSheet,
                    onClearTimeframe = onClearTimeframe
                )
            }

            if (analysis == null) {
                item(key = "empty_or_loading_state", contentType = "empty_state") {
                    Crossfade(
                        targetState = uiState.isFetchingChat || uiState.isImportingJson,
                        animationSpec = tween(durationMillis = MotionTokens.SharedAxisFadeMs),
                        label = "chat_loading_empty_crossfade"
                    ) { isLoading ->
                        if (isLoading) {
                            ChatLoadingSkeleton()
                        } else {
                            EmptyState(
                                icon = Icons.Rounded.AutoGraph,
                                title = stringResource(R.string.empty_title),
                                body = stringResource(R.string.empty_subtitle),
                                ctaLabel = stringResource(R.string.empty_cta_import),
                                ctaIcon = Icons.Rounded.FileOpen,
                                ctaTestTag = "empty_import_json_button",
                                onCtaClick = {
                                    if (!uiState.isForegroundBusy) onImportJsonClick()
                                }
                            )
                        }
                    }
                }
            } else {
                // 2. VOD Info Card or Imported Local JSON Card
                if (uiState.vodInfo != null) {
                    item(key = "vod_info_card", contentType = "vod_info") {
                        VodInfoCard(
                            title = uiState.vodInfo.title,
                            channelName = uiState.vodInfo.channelName,
                            lengthSeconds = uiState.vodInfo.lengthSeconds,
                            thumbnail = uiState.vodThumbnail
                        )
                    }
                } else if (uiState.importedFileName != null) {
                    item(key = "imported_file_card", contentType = "imported_file") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .raised(
                                    shape = ClipFinderShapes.Card,
                                    level = DepthLevel.LEVEL_1,
                                    baseColor = tokens.surface2
                                )
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            GlossBadge(
                                icon = Icons.Rounded.FileOpen,
                                color = tokens.badgeIndigo,
                                size = 36.dp,
                                iconSize = 18.dp
                            )
                            Text(
                                text = uiState.importedFileName,
                                style = MaterialTheme.typography.titleSmall,
                                color = tokens.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // 3. Stats & Hero MetricRing Card
                item(key = "stat_summary_card", contentType = "stats") {
                    val topScore = peaks.maxOfOrNull { it.score } ?: 0.0
                    val hasRange = analysis.rangeStartSec != null || analysis.rangeEndSec != null
                    val totalLenSec = analysis.lengthSeconds.toInt().coerceAtLeast(0)
                    val sliceDurationText = if (hasRange && totalLenSec > 0) {
                        val rStart = (analysis.rangeStartSec ?: 0).coerceIn(0, totalLenSec)
                        val rEnd = (analysis.rangeEndSec ?: totalLenSec).coerceIn(rStart, totalLenSec)
                        formatCompactDuration((rEnd - rStart).coerceAtLeast(0))
                    } else {
                        formatTimestamp(totalLenSec)
                    }
                    ThreeStatSummaryCard(
                        messageCount = analysis.messageCount,
                        totalMessageCount = analysis.totalMessageCount,
                        integerFormatter = integerFormatter,
                        streamDuration = sliceDurationText,
                        totalStreamDuration = if (hasRange && totalLenSec > 0) {
                            formatTimestamp(totalLenSec)
                        } else {
                            null
                        },
                        topScore = topScore,
                        triggerKey = analysis
                    )
                }

                // 4. Detection Summary Chips with GlossBadge Icons (emoji-free)
                item(key = "summary_chips_row", contentType = "summary_chips") {
                    val dominantMood = peaks.firstOrNull { it.tag.isNotBlank() }?.tag
                    SummaryChipsRow(
                        smartFilter = uiState.tuneParams.smartFilter,
                        effectiveBucketSec = uiState.effectiveBucketSec,
                        autoBucket = uiState.tuneParams.autoBucket,
                        dominantMood = dominantMood
                    )
                }

                // 5. Level-2 Hero Activity Timeline Graph (synced with active peaks & selection)
                item(key = "spike_graph_card", contentType = "spike_graph") {
                    SpikeGraphCard(
                        analysis = analysis,
                        bucketSec = uiState.effectiveBucketSec,
                        peaks = displayedMoments,
                        selectedPeakIndex = activeSelectionIndex,
                        onSelectPeak = onSelectPeak,
                        isPartialFetch = uiState.isPartialChatFetch,
                        zoomToTimeframe = uiState.chartZoomToTimeframe,
                        onToggleZoom = onToggleChartZoom
                    )
                }

                // 6. Keyword Search Bar & Preset Chips
                item(key = "keyword_search_card", contentType = "search_bar") {
                    KeywordSearchSection(
                        searchQuery = uiState.searchQuery,
                        isSearchActive = uiState.isSearchActive,
                        hasSearchableMessages = uiState.hasSearchableMessages,
                        onQueryChanged = onSearchQueryChanged,
                        onSearchClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onRunSearch()
                        },
                        onPresetClick = { terms ->
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectSearchPreset(terms)
                        },
                        onClearClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onClearSearch()
                        }
                    )
                }

                // 7. Moments / Search Results Header + PeakCards
                val hasVodSource = uiState.vodInfo != null || uiState.vodInput.isNotBlank()
                if (uiState.isSearchActive) {
                    item(key = "search_results_header", contentType = "moments_header") {
                        SearchResultsHeader(
                            sortMode = uiState.searchSortMode,
                            hasResults = displayedMoments.isNotEmpty(),
                            isMultiSelectMode = uiState.isMultiSelectMode,
                            allSelected = uiState.selectedPeakIndices.size == displayedMoments.size &&
                                displayedMoments.isNotEmpty(),
                            onSortModeChanged = { mode ->
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSearchSortModeChanged(mode)
                            },
                            onToggleMultiSelect = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleMultiSelect()
                            },
                            onSelectAllOrClear = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectAllOrClear()
                            }
                        )
                    }

                    if (!uiState.hasSearchableMessages) {
                        item(key = "search_empty_reanalyze", contentType = "search_empty") {
                            EmptyState(
                                icon = Icons.Rounded.SearchOff,
                                title = stringResource(R.string.section_search_results),
                                body = stringResource(R.string.search_reanalyze_hint),
                                badgeColor = tokens.badgeAmber,
                                modifier = Modifier.testTag("search_empty_reanalyze")
                            )
                        }
                    } else if (displayedMoments.isEmpty()) {
                        item(key = "search_empty_state", contentType = "search_empty") {
                            EmptyState(
                                icon = Icons.Rounded.SearchOff,
                                title = stringResource(R.string.section_search_results),
                                body = stringResource(R.string.search_empty_results),
                                badgeColor = tokens.textTertiary,
                                modifier = Modifier.testTag("search_empty_state")
                            )
                        }
                    } else {
                        itemsIndexed(
                            items = displayedMoments,
                            key = { index, peak -> "search_${index}_${peak.t}_${peak.msgs}" },
                            contentType = { _, _ -> "peak_card" }
                        ) { index, peak ->
                            val rank = index + 1
                            PeakCard(
                                rank = rank,
                                peak = peak,
                                onClick = {
                                    if (uiState.isMultiSelectMode) {
                                        onTogglePeakSelection(index)
                                    } else {
                                        onSelectPeak(index)
                                    }
                                },
                                onClipClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onClipPeak(index)
                                },
                                onPreviewClick = if (hasVodSource && !uiState.isMultiSelectMode) {
                                    {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onPreviewPeak(index)
                                    }
                                } else {
                                    null
                                },
                                isSelected = index == uiState.selectedSearchIndex,
                                isMultiSelectMode = uiState.isMultiSelectMode,
                                isChecked = index in uiState.selectedPeakIndices,
                                isSearchResult = true,
                                showTimeRange = true,
                                testTag = "peak_row_$rank",
                                checkboxTestTag = "peak_checkbox_$rank",
                                previewTestTag = "preview_peak_button_$rank",
                                clipTestTag = "clip_peak_button_$rank",
                                modifier = Modifier.staggeredEntrance(
                                    index = index,
                                    sharedProgress = listEntranceProgress
                                )
                            )
                        }
                    }
                } else if (peaks.isNotEmpty()) {
                    item(key = "ranked_moments_header", contentType = "moments_header") {
                        PeakMomentsHeader(
                            isMultiSelectMode = uiState.isMultiSelectMode,
                            allSelected = uiState.selectedPeakIndices.size == peaks.size && peaks.isNotEmpty(),
                            onToggleMultiSelect = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleMultiSelect()
                            },
                            onSelectAllOrClear = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectAllOrClear()
                            }
                        )
                    }

                    itemsIndexed(
                        items = peaks,
                        key = { index, peak -> "${index}_${peak.t}_${peak.msgs}" },
                        contentType = { _, _ -> "peak_card" }
                    ) { index, peak ->
                        val rank = index + 1
                        PeakCard(
                            rank = rank,
                            peak = peak,
                            onClick = {
                                if (uiState.isMultiSelectMode) {
                                    onTogglePeakSelection(index)
                                } else {
                                    onSelectPeak(index)
                                }
                            },
                            onClipClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onClipPeak(index)
                            },
                            onPreviewClick = if (hasVodSource && !uiState.isMultiSelectMode) {
                                {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onPreviewPeak(index)
                                }
                            } else {
                                null
                            },
                            isSelected = index == uiState.selectedPeakIndex,
                            isMultiSelectMode = uiState.isMultiSelectMode,
                            isChecked = index in uiState.selectedPeakIndices,
                            isSearchResult = false,
                            showTimeRange = true,
                            testTag = "peak_row_$rank",
                            checkboxTestTag = "peak_checkbox_$rank",
                            previewTestTag = "preview_peak_button_$rank",
                            clipTestTag = "clip_peak_button_$rank",
                            modifier = Modifier.staggeredEntrance(
                                index = index,
                                sharedProgress = listEntranceProgress
                            )
                        )
                    }
                } else {
                    item(key = "timeframe_empty_peaks", contentType = "empty_peaks") {
                        EmptyState(
                            icon = Icons.Rounded.Schedule,
                            title = stringResource(R.string.timeframe_empty_peaks_title),
                            body = stringResource(R.string.timeframe_empty_peaks_body),
                            ctaLabel = stringResource(R.string.timeframe_adjust_cta),
                            ctaIcon = Icons.Rounded.Schedule,
                            ctaTestTag = "empty_adjust_timeframe_button",
                            onCtaClick = onOpenTimeframeSheet,
                            modifier = Modifier.testTag("timeframe_empty_peaks_state")
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showStickyBatchBar,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 96.dp)
        ) {
            PillButton(
                text = stringResource(R.string.btn_clip_selected_fmt, uiState.selectedPeakIndices.size),
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onOpenBatchSheet()
                },
                variant = PillButtonVariant.PRIMARY,
                leadingIcon = Icons.Rounded.ContentCut,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("clip_selected_sticky_button")
            )
        }
    }
}

@Composable
private fun ChatLoadingSkeleton() {
    val tokens = LocalClipFinderTokens.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MetricSkeletonCard(
                label = stringResource(R.string.stat_messages),
                modifier = Modifier.weight(1f)
            )
            MetricSkeletonCard(
                label = stringResource(R.string.stat_stream),
                modifier = Modifier.weight(1f)
            )
            MetricSkeletonCard(
                label = stringResource(R.string.stat_top_peak),
                modifier = Modifier.weight(1f)
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .raised(
                    shape = ClipFinderShapes.Card,
                    level = DepthLevel.LEVEL_1,
                    baseColor = tokens.surface2
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SkeletonBlock(modifier = Modifier.width(132.dp).height(18.dp))
            SkeletonBlock(modifier = Modifier.fillMaxWidth().height(160.dp))
        }
    }
}

@Composable
private fun SummaryChipsRow(
    smartFilter: Boolean,
    effectiveBucketSec: Int,
    autoBucket: Boolean,
    dominantMood: String?
) {
    val tokens = LocalClipFinderTokens.current
    val parsedMood = remember(dominantMood) {
        dominantMood?.let(::parsePeakTag)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SummaryGlossChip(
            icon = Icons.Rounded.AutoAwesome,
            badgeColor = if (smartFilter) tokens.badgeGreen else tokens.textTertiary,
            label = stringResource(
                if (smartFilter) R.string.summary_chip_smart_on else R.string.summary_chip_smart_off
            )
        )
        SummaryGlossChip(
            icon = Icons.Rounded.Schedule,
            badgeColor = tokens.badgeIndigo,
            label = if (autoBucket) {
                stringResource(R.string.summary_chip_window_auto, effectiveBucketSec)
            } else {
                stringResource(R.string.summary_chip_window_manual, effectiveBucketSec)
            }
        )
        if (parsedMood != null) {
            val moodBadgeColor = when (parsedMood.tone) {
                PeakMoodTone.INDIGO -> tokens.badgeIndigo
                PeakMoodTone.HEAT_LOW -> tokens.heatLow
                PeakMoodTone.HEAT_MID -> tokens.badgeAmber
                PeakMoodTone.HEAT_HIGH -> tokens.badgeCoral
                PeakMoodTone.SUCCESS -> tokens.badgeGreen
            }
            SummaryGlossChip(
                icon = parsedMood.icon,
                badgeColor = moodBadgeColor,
                label = stringResource(R.string.summary_chip_mood, parsedMood.label)
            )
        }
    }
}

@Composable
private fun SummaryGlossChip(
    icon: ImageVector,
    badgeColor: Color,
    label: String
) {
    val tokens = LocalClipFinderTokens.current
    Row(
        modifier = Modifier
            .raised(
                shape = ClipFinderShapes.Pill,
                level = DepthLevel.LEVEL_1,
                baseColor = tokens.surface2
            )
            .padding(start = 6.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        GlossBadge(
            icon = icon,
            color = badgeColor,
            size = 28.dp,
            iconSize = 15.dp,
            shape = RoundedCornerShape(10.dp)
        )
        Text(
            text = label,
            style = ChipTextStyle.copy(fontWeight = FontWeight.Medium),
            color = tokens.textPrimary,
            maxLines = 1
        )
    }
}

@Composable
private fun LinkPillBar(
    vodInput: String,
    isBusy: Boolean,
    onVodInputChanged: (String) -> Unit,
    onPasteClick: () -> Unit,
    onAnalyzeClick: () -> Unit
) {
    val tokens = LocalClipFinderTokens.current
    val clipboard = LocalClipboardManager.current
    var textFieldValue by remember {
        mutableStateOf(TextFieldValue(text = vodInput, selection = TextRange(vodInput.length)))
    }
    LaunchedEffect(vodInput) {
        if (vodInput != textFieldValue.text) {
            textFieldValue = TextFieldValue(text = vodInput, selection = TextRange(vodInput.length))
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .raised(
                shape = ClipFinderShapes.Pill,
                level = DepthLevel.LEVEL_1,
                baseColor = tokens.surface2
            )
            .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
            if (vodInput.isEmpty()) {
                Text(
                    text = stringResource(R.string.hint_paste_vod),
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = textFieldValue,
                onValueChange = { incoming ->
                    val oldText = textFieldValue.text
                    val newText = incoming.text
                    if (newText == oldText) {
                        textFieldValue = incoming
                    } else {
                        val pasted = extractReplacedPasteOrNull(
                            oldText = oldText,
                            newText = newText,
                            clipboardText = clipboard.getText()?.text?.trim().orEmpty()
                        )
                        if (pasted != null) {
                            textFieldValue = TextFieldValue(pasted, TextRange(pasted.length))
                            onVodInputChanged(pasted)
                        } else {
                            textFieldValue = incoming
                            onVodInputChanged(newText)
                        }
                    }
                },
                enabled = !isBusy,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = tokens.textPrimary),
                cursorBrush = SolidColor(tokens.accentEnd),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Search
                ),
                keyboardActions = KeyboardActions(onSearch = { onAnalyzeClick() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vod_link_input")
            )
        }

        val pasteInteraction = remember { MutableInteractionSource() }
        val handlePaste = rememberPressHapticTrigger(onPasteClick)
        Row(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .heightIn(min = 40.dp)
                .pressBounce(interactionSource = pasteInteraction, enabled = !isBusy)
                .clip(ClipFinderShapes.Pill)
                .background(tokens.surface3)
                .clickable(
                    interactionSource = pasteInteraction,
                    indication = androidx.compose.material3.ripple(color = tokens.accentEnd),
                    enabled = !isBusy,
                    onClick = handlePaste
                )
                .padding(horizontal = 11.dp, vertical = 8.dp)
                .testTag("paste_vod_chip"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.ContentPaste,
                contentDescription = null,
                tint = tokens.textSecondary,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = stringResource(R.string.btn_paste),
                style = ChipTextStyle,
                color = tokens.textPrimary
            )
        }

        PillButton(
            text = stringResource(R.string.btn_analyze),
            onClick = onAnalyzeClick,
            variant = PillButtonVariant.PRIMARY,
            size = PillButtonSize.COMPACT,
            enabled = !isBusy,
            modifier = Modifier.testTag("analyze_vod_button")
        )
    }
}

private fun extractReplacedPasteOrNull(
    oldText: String,
    newText: String,
    clipboardText: String
): String? {
    if (oldText.isEmpty() || newText.length <= oldText.length + 1) return null
    val maxPrefix = minOf(oldText.length, newText.length)
    var prefix = 0
    while (prefix < maxPrefix && oldText[prefix] == newText[prefix]) {
        prefix++
    }
    var suffix = 0
    val oldRem = oldText.length - prefix
    val newRem = newText.length - prefix
    val maxSuffix = minOf(oldRem, newRem)
    while (suffix < maxSuffix && oldText[oldText.length - 1 - suffix] == newText[newText.length - 1 - suffix]) {
        suffix++
    }
    val inserted = newText.substring(prefix, newText.length - suffix).trim()
    if (inserted.isEmpty()) return null
    if (clipboardText.isNotEmpty() && inserted == clipboardText) {
        return inserted
    }
    if (inserted.length >= 4 && (
            inserted.all { it.isDigit() } ||
                inserted.contains("twitch", ignoreCase = true) ||
                inserted.contains("videos/", ignoreCase = true) ||
                inserted.startsWith("http", ignoreCase = true)
            )
    ) {
        return inserted
    }
    return null
}

@Composable
private fun VodInfoCard(
    title: String,
    channelName: String,
    lengthSeconds: Double,
    thumbnail: android.graphics.Bitmap?
) {
    val tokens = LocalClipFinderTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .raised(
                shape = ClipFinderShapes.Card,
                level = DepthLevel.LEVEL_1,
                baseColor = tokens.surface2
            )
            .padding(14.dp)
            .testTag("vod_info_card"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .width(114.dp)
                .height(64.dp)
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
                    contentDescription = stringResource(R.string.cd_live_badge),
                    tint = tokens.textTertiary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title.ifBlank { "Untitled VOD" },
                style = MaterialTheme.typography.titleMedium,
                color = tokens.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (channelName.isNotBlank()) {
                    Text(
                        text = channelName,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = tokens.indigoText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(tokens.accentSoft)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = formatTimestamp(lengthSeconds.toInt()),
                        style = TimestampSmallStyle,
                        color = tokens.indigoText,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun ThreeStatSummaryCard(
    messageCount: Int,
    totalMessageCount: Int,
    integerFormatter: NumberFormat,
    streamDuration: String,
    totalStreamDuration: String?,
    topScore: Double,
    triggerKey: Any?
) {
    val tokens = LocalClipFinderTokens.current
    val effects = LocalEffects.current
    val countProgress = remember(triggerKey) {
        Animatable(if (effects.entranceEnabled) 0f else 1f)
    }
    LaunchedEffect(triggerKey, effects.entranceEnabled) {
        if (!effects.entranceEnabled) {
            countProgress.snapTo(1f)
        } else {
            countProgress.snapTo(0f)
            countProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = MotionTokens.CountUpMs,
                    easing = MotionTokens.EmphasizedEasing
                )
            )
        }
    }

    val hasTopPeak = topScore > 0.0
    val frac = countProgress.value.coerceIn(0f, 1f)
    val displayMsgCount = if (frac >= 0.999f) {
        messageCount
    } else {
        (messageCount * frac).toInt()
    }
    val messages = synchronized(integerFormatter) { integerFormatter.format(displayMsgCount) }
    val totalMessagesFormatted = remember(totalMessageCount, messageCount, integerFormatter) {
        if (totalMessageCount > messageCount) {
            synchronized(integerFormatter) { integerFormatter.format(totalMessageCount) }
        } else {
            null
        }
    }
    val displayScore = if (frac >= 0.999f) topScore else topScore * frac.toDouble()
    val topPeakValueText = if (hasTopPeak) formatScore(displayScore) else "-"
    val topPeakUnit = if (hasTopPeak) "x" else ""
    val ringStart = if (hasTopPeak) tokens.topPeakStart else tokens.textTertiary
    val ringEnd = if (hasTopPeak) tokens.topPeakEnd else tokens.textTertiary
    val ringProgress = if (hasTopPeak) (topScore / 15.0).toFloat().coerceIn(0.12f, 1f) else 0f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .raised(
                shape = ClipFinderShapes.Card,
                level = DepthLevel.LEVEL_2,
                baseColor = tokens.surface2
            )
            .padding(16.dp)
            .testTag("three_stat_card"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = stringResource(R.string.stat_messages).uppercase(),
                    style = SectionEyebrowStyle,
                    color = tokens.textTertiary,
                    maxLines = 1
                )
                Text(
                    text = messages,
                    style = TabularStatStyle,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (totalMessagesFormatted != null) {
                    Text(
                        text = stringResource(R.string.timeframe_of_total_fmt, totalMessagesFormatted),
                        style = TimestampSmallStyle,
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(tokens.hairline)
            )
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = stringResource(R.string.stat_stream).uppercase(),
                    style = SectionEyebrowStyle,
                    color = tokens.textTertiary,
                    maxLines = 1
                )
                Text(
                    text = streamDuration,
                    style = TabularStatStyle,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (totalStreamDuration != null) {
                    Text(
                        text = stringResource(R.string.timeframe_of_total_fmt, totalStreamDuration),
                        style = TimestampSmallStyle,
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        MetricRing(
            progress = ringProgress,
            valueText = topPeakValueText,
            unitText = topPeakUnit,
            label = stringResource(R.string.stat_top_peak),
            ringColor = ringStart,
            ringEndColor = ringEnd,
            size = 112.dp,
            strokeWidth = 8.dp
        )
    }
}

@Composable
private fun TimeframeBar(
    timeframe: TimeframeRange,
    knownVodLengthSeconds: Double?,
    isPartialChatFetch: Boolean,
    isBusy: Boolean,
    onOpenTimeframeSheet: () -> Unit,
    onClearTimeframe: () -> Unit
) {
    val tokens = LocalClipFinderTokens.current
    val interaction = remember { MutableInteractionSource() }
    val handleOpen = rememberPressHapticTrigger(onOpenTimeframeSheet)

    val vodLenInt = knownVodLengthSeconds?.toInt()?.takeIf { it > 0 }
    val rangeSummary = if (!timeframe.isActive) {
        stringResource(R.string.timeframe_full_vod)
    } else {
        val startStr = formatTimestamp(timeframe.startSec ?: 0)
        val endStr = timeframe.endSec?.let(::formatTimestamp)
            ?: vodLenInt?.let(::formatTimestamp)
            ?: stringResource(R.string.timeframe_vod_end)
        val effEnd = timeframe.endSec ?: vodLenInt
        val span = if (effEnd != null && effEnd > (timeframe.startSec ?: 0)) {
            formatCompactDuration(effEnd - (timeframe.startSec ?: 0))
        } else {
            null
        }
        if (span != null) "$startStr – $endStr · $span" else "$startStr – $endStr"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .pressBounce(interactionSource = interaction, enabled = !isBusy)
            .raised(
                shape = ClipFinderShapes.Pill,
                level = DepthLevel.LEVEL_1,
                baseColor = if (timeframe.isActive) tokens.accentSoft else tokens.surface2
            )
            .then(
                if (timeframe.isActive) {
                    Modifier.border(
                        BorderStroke(1.dp, tokens.accentEnd.copy(alpha = 0.45f)),
                        ClipFinderShapes.Pill
                    )
                } else {
                    Modifier
                }
            )
            .clip(ClipFinderShapes.Pill)
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.material3.ripple(color = tokens.accentEnd),
                enabled = !isBusy,
                onClick = handleOpen
            )
            .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
            .testTag("timeframe_bar_button"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.Schedule,
            contentDescription = null,
            tint = if (timeframe.isActive) tokens.indigoText else tokens.textSecondary,
            modifier = Modifier.size(18.dp)
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.timeframe_label),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.textPrimary,
                    maxLines = 1
                )
                if (isPartialChatFetch) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(tokens.surface2)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.timeframe_range_only_badge),
                            style = TimestampSmallStyle,
                            color = tokens.indigoText,
                            maxLines = 1
                        )
                    }
                }
            }
            Text(
                text = rangeSummary,
                style = TimestampSmallStyle,
                color = if (timeframe.isActive) tokens.indigoText else tokens.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (timeframe.isActive) {
            IconButton(
                onClick = onClearTimeframe,
                enabled = !isBusy,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("timeframe_clear_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.cd_clear_timeframe),
                    tint = tokens.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(tokens.surface3)
                    .padding(horizontal = 11.dp, vertical = 6.dp)
            ) {
                Text(
                    text = stringResource(R.string.timeframe_set_range),
                    style = ChipTextStyle,
                    color = tokens.textPrimary
                )
            }
        }
    }
}

@Composable
private fun KeywordSearchSection(
    searchQuery: String,
    isSearchActive: Boolean,
    hasSearchableMessages: Boolean,
    onQueryChanged: (String) -> Unit,
    onSearchClick: () -> Unit,
    onPresetClick: (String) -> Unit,
    onClearClick: () -> Unit
) {
    val tokens = LocalClipFinderTokens.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .raised(
                    shape = ClipFinderShapes.Pill,
                    level = DepthLevel.LEVEL_1,
                    baseColor = tokens.surface2
                )
                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = tokens.textSecondary,
                modifier = Modifier.size(20.dp)
            )

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = stringResource(R.string.hint_search_chat),
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = onQueryChanged,
                    enabled = hasSearchableMessages,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = tokens.textPrimary),
                    cursorBrush = SolidColor(tokens.accentEnd),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearchClick() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chat_search_input")
                )
            }

            if (searchQuery.isNotBlank() || isSearchActive) {
                IconButton(
                    onClick = onClearClick,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("chat_search_clear")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_clear_search),
                        tint = tokens.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            PillButton(
                text = stringResource(R.string.btn_search),
                onClick = onSearchClick,
                variant = PillButtonVariant.TONAL_INDIGO,
                size = PillButtonSize.COMPACT,
                enabled = hasSearchableMessages && searchQuery.isNotBlank(),
                modifier = Modifier.testTag("chat_search_button")
            )
        }

        if (!hasSearchableMessages) {
            Text(
                text = stringResource(R.string.search_reanalyze_hint),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textSecondary,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SEARCH_PRESET_CHIPS.forEach { preset ->
                    val active = isSearchActive &&
                        searchQuery.trim().equals(preset.terms, ignoreCase = true)
                    val chipInteraction = remember { MutableInteractionSource() }
                    val handlePreset = rememberPressHapticTrigger { onPresetClick(preset.terms) }
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 38.dp)
                            .pressBounce(interactionSource = chipInteraction)
                            .raised(
                                shape = ClipFinderShapes.Pill,
                                level = DepthLevel.LEVEL_1,
                                baseColor = if (active) tokens.accentSoft else tokens.surface2
                            )
                            .then(
                                if (active) {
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
                                interactionSource = chipInteraction,
                                indication = androidx.compose.material3.ripple(color = tokens.accentEnd),
                                onClick = handlePreset
                            )
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                            .testTag(preset.tag),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(preset.labelRes),
                            style = ChipTextStyle.copy(
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = if (active) tokens.indigoText else tokens.textPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultsHeader(
    sortMode: SearchSortMode,
    hasResults: Boolean,
    isMultiSelectMode: Boolean,
    allSelected: Boolean,
    onSortModeChanged: (SearchSortMode) -> Unit,
    onToggleMultiSelect: () -> Unit,
    onSelectAllOrClear: () -> Unit
) {
    val tokens = LocalClipFinderTokens.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.section_search_results),
                style = MaterialTheme.typography.headlineSmall,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            if (hasResults) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isMultiSelectMode) {
                        PillButton(
                            text = if (allSelected) stringResource(R.string.btn_clear) else stringResource(R.string.btn_select_all),
                            onClick = onSelectAllOrClear,
                            variant = PillButtonVariant.SECONDARY,
                            size = PillButtonSize.COMPACT,
                            modifier = Modifier.testTag("peak_select_all_clear")
                        )
                    }
                    PillButton(
                        text = if (isMultiSelectMode) stringResource(R.string.btn_done) else stringResource(R.string.btn_select),
                        onClick = onToggleMultiSelect,
                        variant = if (isMultiSelectMode) PillButtonVariant.TONAL_INDIGO else PillButtonVariant.SECONDARY,
                        size = PillButtonSize.COMPACT,
                        modifier = Modifier.testTag("peak_select_toggle")
                    )
                }
            }
        }

        if (hasResults) {
            SegmentedToggle(
                options = listOf(
                    SegmentedOption(
                        value = SearchSortMode.RANK,
                        label = stringResource(R.string.sort_rank),
                        testTag = "search_sort_rank"
                    ),
                    SegmentedOption(
                        value = SearchSortMode.TIME,
                        label = stringResource(R.string.sort_time),
                        testTag = "search_sort_time"
                    )
                ),
                selected = sortMode,
                onSelect = onSortModeChanged
            )
        }
    }
}

@Composable
private fun PeakMomentsHeader(
    isMultiSelectMode: Boolean,
    allSelected: Boolean,
    onToggleMultiSelect: () -> Unit,
    onSelectAllOrClear: () -> Unit
) {
    val tokens = LocalClipFinderTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = stringResource(R.string.section_ranked_moments),
            style = MaterialTheme.typography.headlineSmall,
            color = tokens.textPrimary
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isMultiSelectMode) {
                PillButton(
                    text = if (allSelected) stringResource(R.string.btn_clear) else stringResource(R.string.btn_select_all),
                    onClick = onSelectAllOrClear,
                    variant = PillButtonVariant.SECONDARY,
                    size = PillButtonSize.COMPACT,
                    modifier = Modifier.testTag("peak_select_all_clear")
                )
            }
            PillButton(
                text = if (isMultiSelectMode) stringResource(R.string.btn_done) else stringResource(R.string.btn_select),
                onClick = onToggleMultiSelect,
                variant = if (isMultiSelectMode) PillButtonVariant.TONAL_INDIGO else PillButtonVariant.SECONDARY,
                size = PillButtonSize.COMPACT,
                modifier = Modifier.testTag("peak_select_toggle")
            )
        }
    }
}

private fun formatScore(score: Double): String {
    return if (score % 1.0 == 0.0) score.toLong().toString() else String.format(Locale.US, "%.1f", score)
}
