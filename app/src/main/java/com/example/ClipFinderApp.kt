package com.example

import android.app.Activity
import android.content.Intent
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.components.BatchClipBottomSheet
import com.example.ui.components.FloatingNavBar
import com.example.ui.components.QualityPickerBottomSheet
import com.example.ui.components.StatusPill
import com.example.ui.components.StatusPillUiState
import com.example.ui.components.TimeframeBottomSheet
import com.example.ui.components.TopHeaderBar
import com.example.ui.screens.SettingsScreen
import com.example.ui.tabs.ChatTab
import com.example.ui.tabs.ClipsTab
import com.example.ui.tabs.VideoTab
import com.example.ui.theme.ClipFinderTheme
import com.example.ui.theme.DarkBgBottom
import com.example.ui.theme.LightBg
import com.example.ui.theme.LocalClipFinderTokens
import com.example.ui.theme.LocalEffects
import com.example.ui.theme.MotionTokens
import com.example.ui.theme.appCanvasBackground
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

@Composable
fun ClipFinderApp(
    viewModel: ClipFinderViewModel = viewModel(),
    onThemeChanged: (Boolean) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(uiState.isDarkTheme) {
        onThemeChanged(uiState.isDarkTheme)
    }

    var isResumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(uiState.keepScreenOn) {
        val window = (context as? Activity)?.window
        if (uiState.keepScreenOn) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val openJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        viewModel.importLocalJson(uri)
    }

    BackHandler(enabled = uiState.activeTab != AppTab.CHAT && !uiState.showTuneSheet) {
        viewModel.selectTab(AppTab.CHAT)
    }
    BackHandler(enabled = uiState.showTuneSheet) {
        viewModel.closeTuneSheet()
    }

    val studioDurationSec = (
        (uiState.endSecInput.toDoubleOrNull() ?: 30.0) -
            (uiState.startSecInput.toDoubleOrNull() ?: 0.0)
        ).coerceAtLeast(1.0)

    var navVisible by remember { mutableStateOf(true) }
    var scrollAccumY by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(uiState.activeTab) {
        navVisible = true
        scrollAccumY = 0f
    }

    val navScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val dy = available.y
                if (dy < -6f) {
                    scrollAccumY += dy
                    if (scrollAccumY < -28f && navVisible) {
                        navVisible = false
                    }
                } else if (dy > 6f) {
                    scrollAccumY = 0f
                    if (!navVisible) {
                        navVisible = true
                    }
                }
                return Offset.Zero
            }
        }
    }

    val isIdleAndResumed = isResumed && !uiState.isBusy && !uiState.hasActiveQueueJobs
    val statusPillUiState = when {
        uiState.errorText != null -> {
            val raw = uiState.errorText!!.trim()
            val newlineIdx = raw.indexOf('\n')
            if (newlineIdx > 0) {
                StatusPillUiState.Error(
                    title = raw.substring(0, newlineIdx).trim(),
                    details = raw.substring(newlineIdx + 1).trim().ifBlank { null }
                )
            } else {
                StatusPillUiState.Error(title = raw, details = null)
            }
        }
        uiState.statusPill is StatusPillState.Running -> {
            val running = uiState.statusPill as StatusPillState.Running
            StatusPillUiState.Working(
                text = running.text,
                progress = running.progress,
                cancellable = running.cancellable
            )
        }
        uiState.statusPill is StatusPillState.Completed -> {
            val completed = uiState.statusPill as StatusPillState.Completed
            StatusPillUiState.Success(text = completed.text)
        }
        else -> StatusPillUiState.Hidden
    }

    ClipFinderTheme(
        darkTheme = uiState.isDarkTheme,
        effectsLevel = uiState.effectsLevel
    ) {
        val hazeState = rememberHazeState()
        val tokens = LocalClipFinderTokens.current
        val effects = LocalEffects.current
        val sharedAxisSlidePx = with(LocalDensity.current) { MotionTokens.SharedAxisSlideDp.dp.roundToPx() }
        val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val scrimAlpha by animateFloatAsState(
            targetValue = if (navVisible) 1f else 0f,
            animationSpec = tween(durationMillis = MotionTokens.SharedAxisFadeMs),
            label = "bottom_scrim_alpha"
        )

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = if (uiState.isDarkTheme) DarkBgBottom else LightBg,
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                ) {
                    AnimatedContent(
                        targetState = uiState.showTuneSheet,
                        transitionSpec = {
                            if (!effects.entranceEnabled) {
                                EnterTransition.None togetherWith ExitTransition.None
                            } else if (targetState) {
                                (slideInHorizontally(
                                    animationSpec = tween(
                                        durationMillis = MotionTokens.SharedAxisSlideMs,
                                        easing = MotionTokens.EmphasizedEasing
                                    )
                                ) { sharedAxisSlidePx } + fadeIn(
                                    animationSpec = tween(durationMillis = MotionTokens.SharedAxisFadeMs)
                                )) togetherWith (slideOutHorizontally(
                                    animationSpec = tween(
                                        durationMillis = MotionTokens.SharedAxisSlideMs,
                                        easing = MotionTokens.EmphasizedEasing
                                    )
                                ) { -sharedAxisSlidePx } + fadeOut(
                                    animationSpec = tween(durationMillis = MotionTokens.SharedAxisFadeMs)
                                ))
                            } else {
                                (slideInHorizontally(
                                    animationSpec = tween(
                                        durationMillis = MotionTokens.SharedAxisSlideMs,
                                        easing = MotionTokens.EmphasizedEasing
                                    )
                                ) { -sharedAxisSlidePx } + fadeIn(
                                    animationSpec = tween(durationMillis = MotionTokens.SharedAxisFadeMs)
                                )) togetherWith (slideOutHorizontally(
                                    animationSpec = tween(
                                        durationMillis = MotionTokens.SharedAxisSlideMs,
                                        easing = MotionTokens.EmphasizedEasing
                                    )
                                ) { sharedAxisSlidePx } + fadeOut(
                                    animationSpec = tween(durationMillis = MotionTokens.SharedAxisFadeMs)
                                ))
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                        label = "settings_shared_axis"
                    ) { showSettings ->
                        if (showSettings) {
                            SettingsScreen(
                                isDarkTheme = uiState.isDarkTheme,
                                currentParams = uiState.tuneParams,
                                currentSuggestedBucket = uiState.suggestedBucketSec,
                                currentHistoryLimit = uiState.historyLimit,
                                currentFastLandscapeExport = uiState.fastLandscapeExport,
                                currentEffectsLevel = uiState.effectsLevel,
                                onToggleTheme = viewModel::toggleTheme,
                                onSelectEffectsLevel = viewModel::setEffectsLevel,
                                onBack = viewModel::closeTuneSheet,
                                onApply = viewModel::applyTuneSettings
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .appCanvasBackground(includeAmbientWash = true)
                            ) {
                                Crossfade(
                                    targetState = uiState.activeTab,
                                    animationSpec = tween(durationMillis = MotionTokens.SharedAxisFadeMs),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .hazeSource(state = hazeState)
                                        .nestedScroll(navScrollConnection),
                                    label = "tab_crossfade"
                                ) { tab ->
                                    when (tab) {
                                        AppTab.CHAT -> ChatTab(
                                            uiState = uiState,
                                            onVodInputChanged = viewModel::onVodInputChanged,
                                            onAnalyzeVod = viewModel::analyzeVodLink,
                                            onImportJsonClick = { openJsonLauncher.launch(arrayOf("*/*")) },
                                            onOpenTimeframeSheet = viewModel::openTimeframeSheet,
                                            onClearTimeframe = viewModel::clearTimeframe,
                                            onToggleChartZoom = viewModel::toggleChartZoomToTimeframe,
                                            onSearchQueryChanged = viewModel::onSearchQueryChanged,
                                            onRunSearch = { viewModel.runKeywordSearch() },
                                            onSelectSearchPreset = viewModel::applySearchPreset,
                                            onClearSearch = viewModel::clearKeywordSearch,
                                            onSearchSortModeChanged = viewModel::setSearchSortMode,
                                            onSelectPeak = viewModel::selectPeak,
                                            onPreviewPeak = viewModel::previewPeakLive,
                                            onClipPeak = viewModel::clipPeak,
                                            onToggleMultiSelect = viewModel::toggleMultiSelectMode,
                                            onTogglePeakSelection = viewModel::togglePeakSelection,
                                            onSelectAllOrClear = viewModel::selectAllOrClearPeaks,
                                            onOpenBatchSheet = viewModel::openBatchSheet,
                                            onShowError = viewModel::showError
                                        )

                                        AppTab.VIDEO -> VideoTab(
                                            uiState = uiState,
                                            onSelectAspect = viewModel::selectAspectMode,
                                            onOpenQualitySheet = viewModel::openQualitySheet,
                                            onStartSecChanged = viewModel::onStartSecChanged,
                                            onEndSecChanged = viewModel::onEndSecChanged,
                                            onNudgeStart = viewModel::nudgeStartSec,
                                            onNudgeEnd = viewModel::nudgeEndSec,
                                            onPreviewMomentLive = viewModel::previewStudioMomentLive,
                                            onStopLivePreview = viewModel::stopLivePreview,
                                            onCreateClip = viewModel::createClip,
                                            onSaveToGallery = viewModel::saveToGallery,
                                            onShareClip = {
                                                viewModel.shareStudioClip(context) { shareIntent ->
                                                    context.startActivity(
                                                        Intent.createChooser(
                                                            shareIntent,
                                                            context.getString(R.string.share_chooser_title)
                                                        )
                                                    )
                                                }
                                            }
                                        )

                                        AppTab.CLIPS -> ClipsTab(
                                            uiState = uiState,
                                            onSelectSubTab = viewModel::selectClipsSubTab,
                                            onCancelOrDismissJob = viewModel::cancelOrDismissBatchJob,
                                            onRetryJob = viewModel::retryFailedJob,
                                            onPreviewUnsaved = viewModel::previewUnsavedClip,
                                            onSaveUnsaved = viewModel::saveUnsavedClip,
                                            onSaveAllUnsaved = { viewModel.saveAllUnsavedClips() },
                                            onShareUnsaved = { entry ->
                                                val shareIntent = viewModel.buildShareIntentForUnsaved(context, entry)
                                                if (shareIntent != null) {
                                                    context.startActivity(
                                                        Intent.createChooser(
                                                            shareIntent,
                                                            context.getString(R.string.share_chooser_title)
                                                        )
                                                    )
                                                }
                                            },
                                            onDeleteUnsaved = viewModel::deleteUnsavedClip,
                                            onPreviewSaved = viewModel::previewSavedClip,
                                            onShareSaved = { entry ->
                                                viewModel.shareSavedClip(context, entry) { shareIntent ->
                                                    context.startActivity(
                                                        Intent.createChooser(
                                                            shareIntent,
                                                            context.getString(R.string.share_chooser_title)
                                                        )
                                                    )
                                                }
                                            },
                                            onRemoveSaved = viewModel::removeSavedClip,
                                            onLoadHistory = viewModel::loadHistoryEntry,
                                            onDeleteHistory = viewModel::deleteHistoryEntry
                                        )
                                    }
                                }

                                // Top floating frosted glass header bar over scrolling content
                                TopHeaderBar(
                                    isDarkTheme = uiState.isDarkTheme,
                                    onToggleTheme = viewModel::toggleTheme,
                                    onOpenTune = viewModel::openTuneSheet,
                                    hazeState = hazeState,
                                    modifier = Modifier.align(Alignment.TopCenter)
                                )

                                // 96dp bottom fade scrim under floating nav so scrolled content fades cleanly
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(96.dp + navBottomInset)
                                        .graphicsLayer { alpha = scrimAlpha }
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(
                                                    Color.Transparent,
                                                    tokens.bgBottom.copy(alpha = 0.90f),
                                                    tokens.bgBottom
                                                )
                                            )
                                        )
                                )

                                // 3-tab Floating Frosted Glass Pill Nav + Chat JSON Import companion button
                                FloatingNavBar(
                                    activeTab = uiState.activeTab,
                                    onSelectTab = viewModel::selectTab,
                                    hazeState = hazeState,
                                    hasActiveQueueJobs = uiState.hasActiveQueueJobs,
                                    activeQueueProgress = uiState.activeQueueProgress,
                                    clipsBadgeCount = uiState.clipsBadgeCount,
                                    showPrimaryActionButton = uiState.activeTab == AppTab.CHAT,
                                    onPrimaryActionClick = { openJsonLauncher.launch(arrayOf("*/*")) },
                                    isVisible = navVisible,
                                    isIdleAndResumed = isIdleAndResumed,
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .navigationBarsPadding()
                                        .padding(bottom = 20.dp)
                                )
                            }
                        }
                    }

                    // Top-center floating glass status / error pill (overlays both shell & Settings)
                    StatusPill(
                        state = statusPillUiState,
                        onCancel = viewModel::cancelActiveTask,
                        onDismissError = viewModel::dismissError,
                        hazeState = hazeState,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(top = 74.dp, start = 16.dp, end = 16.dp)
                    )
                }
            }
        }

        if (uiState.showQualitySheet) {
            QualityPickerBottomSheet(
                qualities = uiState.qualities,
                selectedQuality = uiState.selectedQuality,
                clipDurationSec = studioDurationSec,
                isLoading = uiState.isLoadingQualities,
                onSelectQuality = viewModel::selectQuality,
                onRefreshQualities = viewModel::refreshQualities,
                onDismiss = viewModel::closeQualitySheet
            )
        }

        if (uiState.showBatchSheet) {
            val peaks = uiState.displayedMoments
            val initialTargets = uiState.selectedPeakIndices
                .sorted()
                .mapNotNull { idx ->
                    val peak = peaks.getOrNull(idx) ?: return@mapNotNull null
                    BatchClipTarget(
                        peakIndex = idx,
                        rank = idx + 1,
                        peakTimestampSec = peak.t,
                        startSec = peak.start.toDouble().coerceAtLeast(0.0),
                        endSec = maxOf(peak.start + 1, peak.end).toDouble()
                    )
                }
            BatchClipBottomSheet(
                initialTargets = initialTargets,
                initialPreRollSec = uiState.tuneParams.before,
                initialPostRollSec = uiState.tuneParams.after,
                qualities = uiState.qualities,
                initialQuality = uiState.selectedQuality,
                isLoadingQualities = uiState.isLoadingQualities,
                onRefreshQualities = viewModel::refreshQualities,
                onQueueClips = viewModel::enqueueBatchClips,
                onDismiss = viewModel::closeBatchSheet
            )
        }

        if (uiState.showTimeframeSheet) {
            TimeframeBottomSheet(
                currentRange = uiState.timeframe,
                tuneParams = uiState.tuneParams,
                vodLengthSeconds = uiState.knownVodLengthSeconds,
                hasVodLink = uiState.vodInput.isNotBlank() || uiState.vodInfo != null,
                isLoadingVodDuration = uiState.isLoadingVodDuration,
                onFetchVodDuration = viewModel::fetchVodDurationOnly,
                onApply = viewModel::applyTimeframe,
                onClear = viewModel::clearTimeframe,
                onDismiss = viewModel::closeTimeframeSheet
            )
        }
    }
}
