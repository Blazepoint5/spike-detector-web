@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.example

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.transformer.ExportException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max

class ClipFinderViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val historyStore = HistoryStore(application.filesDir)
    private val unsavedStore = UnsavedClipsStore(application.filesDir)
    private val savedStore = SavedClipsStore(application.filesDir)

    private val _uiState = MutableStateFlow(
        ClipFinderUiState(
            isDarkTheme = prefs.getBoolean(KEY_DARK_THEME, false),
            effectsLevel = EffectsLevel.fromPref(prefs.getString(KEY_EFFECTS_LEVEL, null)),
            historyLimit = prefs.getInt(KEY_HISTORY_LIMIT, DEFAULT_HISTORY_LIMIT),
            fastLandscapeExport = prefs.getBoolean(KEY_FAST_LANDSCAPE_EXPORT, true),
            tuneParams = TuneParams(
                bucket = prefs.getInt(KEY_BUCKET_SEC, 10).coerceAtLeast(1),
                autoBucket = prefs.getBoolean(KEY_AUTO_BUCKET, true),
                smartFilter = prefs.getBoolean(KEY_SMART_FILTER, true),
                maxGap = prefs.getInt(KEY_MAX_GAP, 0).coerceAtLeast(0),
                clampToTimeframe = prefs.getBoolean(KEY_CLAMP_TO_TIMEFRAME, true),
                fetchOnlyTimeframe = prefs.getBoolean(KEY_FETCH_ONLY_TIMEFRAME, true)
            )
        )
    )
    val uiState: StateFlow<ClipFinderUiState> = _uiState.asStateFlow()

    private val cancelFlag = AtomicBoolean(false)
    private val jobChannel = Channel<ClipQueueJob>(Channel.UNLIMITED)
    private val cancelledJobIds = ConcurrentHashMap.newKeySet<String>()
    private val jobCancelFlags = ConcurrentHashMap<String, AtomicBoolean>()
    private val exportMutex = Mutex()

    private var pillAutoHideJob: Job? = null
    private var livePreviewJob: Job? = null
    private var qualitiesVodId: String? = null
    private var hasUserEditedVodInput: Boolean = false

    init {
        startBatchWorker()
        restorePersistedState()
    }

    private fun restorePersistedState() {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val (unsaved, saved, history) = withContext(Dispatchers.IO) {
                val u = unsavedStore.loadEntries()
                val rawSaved = savedStore.loadEntries()
                val missingSavedIds = rawSaved
                    .filterNot { MediaGalleryHelper.isMediaUriReadable(app, it.mediaStoreUri) }
                    .map { it.id }
                    .toSet()
                val validSaved = if (missingSavedIds.isNotEmpty()) {
                    savedStore.removeEntries(missingSavedIds)
                } else {
                    rawSaved
                }
                val h = historyStore.loadIndex()
                Triple(u, validSaved, h)
            }
            _uiState.update {
                it.copy(
                    unsavedClips = unsaved,
                    savedClips = saved,
                    historyEntries = history
                )
            }

            // Preload thumbnails for history, unsaved, and saved cards off main thread
            val urls = (
                history.map { it.thumbnailUrl } +
                    unsaved.map { it.thumbnailUrl } +
                    saved.map { it.thumbnailUrl }
                )
                .filter { it.isNotBlank() }
                .distinct()
            urls.forEach { url -> preloadThumbnailIfNeeded(url) }

            // Auto-restore most recent VOD into Chat tab
            val latest = history.firstOrNull()
            if (latest != null && _uiState.value.chatData == null) {
                loadHistoryEntryInternal(latest, switchToChat = false)
            }
        }
    }

    fun toggleTheme() {
        val next = !_uiState.value.isDarkTheme
        prefs.edit().putBoolean(KEY_DARK_THEME, next).apply()
        _uiState.update { it.copy(isDarkTheme = next) }
    }

    fun setEffectsLevel(level: EffectsLevel) {
        prefs.edit().putString(KEY_EFFECTS_LEVEL, level.prefValue).apply()
        _uiState.update { it.copy(effectsLevel = level) }
    }

    fun selectTab(tab: AppTab) {
        if (tab != AppTab.VIDEO) {
            stopLivePreview()
        }
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun selectClipsSubTab(subTab: ClipsSubTab) {
        _uiState.update { it.copy(clipsSubTab = subTab) }
    }

    fun onVodInputChanged(value: String) {
        hasUserEditedVodInput = true
        _uiState.update { it.copy(vodInput = value, errorText = null) }
    }

    fun openTuneSheet() = _uiState.update { it.copy(showTuneSheet = true) }
    fun closeTuneSheet() = _uiState.update { it.copy(showTuneSheet = false) }

    fun openTimeframeSheet() = _uiState.update { it.copy(showTimeframeSheet = true, errorText = null) }
    fun closeTimeframeSheet() = _uiState.update { it.copy(showTimeframeSheet = false) }

    fun toggleChartZoomToTimeframe() {
        _uiState.update { it.copy(chartZoomToTimeframe = !it.chartZoomToTimeframe) }
    }

    fun fetchVodDurationOnly() {
        val state = _uiState.value
        if (state.isLoadingVodDuration || state.isFetchingChat) return
        val app = getApplication<Application>()
        val rawInput = resolveVodLinkOrId(state)
        if (rawInput.isBlank()) {
            _uiState.update { it.copy(errorText = app.getString(R.string.error_no_vod)) }
            return
        }
        _uiState.update { it.copy(isLoadingVodDuration = true, errorText = null) }
        viewModelScope.launch {
            try {
                val (info, thumb) = withContext(Dispatchers.IO) {
                    val fetchedInfo = ChatFetcher.fetchVodInfo(rawInput)
                    val decodedThumb = MediaGalleryHelper.decodeThumbnail(fetchedInfo.thumbnailUrl)
                    fetchedInfo to decodedThumb
                }
                _uiState.update { current ->
                    val nextThumbs = if (thumb != null && info.thumbnailUrl.isNotBlank()) {
                        current.vodThumbnails + (info.thumbnailUrl to thumb)
                    } else {
                        current.vodThumbnails
                    }
                    current.copy(
                        vodInfo = info,
                        vodThumbnail = thumb ?: current.vodThumbnail,
                        vodThumbnails = nextThumbs,
                        isLoadingVodDuration = false,
                        errorText = null
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _uiState.update { it.copy(isLoadingVodDuration = false) }
                setError(t)
            }
        }
    }

    fun applyTimeframe(
        startSec: Int?,
        endSec: Int?,
        clampToTimeframe: Boolean = _uiState.value.tuneParams.clampToTimeframe,
        fetchOnlyTimeframe: Boolean = _uiState.value.tuneParams.fetchOnlyTimeframe,
        topOverride: Int? = null,
        gapOverride: Int? = null
    ) {
        val state = _uiState.value
        val app = getApplication<Application>()
        val knownLen = state.knownVodLengthSeconds?.toInt()?.takeIf { it > 0 }

        var cleanStart = startSec?.takeIf { it > 0 }
        var cleanEnd = endSec?.let { rawEnd ->
            if (knownLen != null && rawEnd >= knownLen) null else rawEnd
        }

        if (cleanStart != null && knownLen != null && cleanStart >= knownLen - MIN_TIMEFRAME_SEC) {
            _uiState.update {
                it.copy(
                    errorText = app.getString(
                        R.string.timeframe_error_start_past_vod,
                        formatTimestamp(knownLen)
                    )
                )
            }
            return
        }

        if (cleanEnd != null && cleanEnd < MIN_TIMEFRAME_SEC) {
            _uiState.update {
                it.copy(errorText = app.getString(R.string.timeframe_error_min_span))
            }
            return
        }

        if (cleanStart != null && cleanEnd != null && cleanEnd - cleanStart < MIN_TIMEFRAME_SEC) {
            _uiState.update {
                it.copy(errorText = app.getString(R.string.timeframe_error_min_span))
            }
            return
        }

        if (cleanStart == 0) cleanStart = null
        if (cleanEnd != null && knownLen != null && cleanEnd >= knownLen) cleanEnd = null

        val nextRange = TimeframeRange(startSec = cleanStart, endSec = cleanEnd)
        val nextParams = state.tuneParams.copy(
            clampToTimeframe = clampToTimeframe,
            fetchOnlyTimeframe = fetchOnlyTimeframe,
            top = topOverride?.coerceAtLeast(1) ?: state.tuneParams.top,
            gap = gapOverride?.coerceAtLeast(0) ?: state.tuneParams.gap
        )

        prefs.edit()
            .putBoolean(KEY_CLAMP_TO_TIMEFRAME, nextParams.clampToTimeframe)
            .putBoolean(KEY_FETCH_ONLY_TIMEFRAME, nextParams.fetchOnlyTimeframe)
            .apply()

        val existingChat = state.chatData
        if (existingChat == null) {
            _uiState.update {
                it.copy(
                    timeframe = nextRange,
                    tuneParams = nextParams,
                    showTimeframeSheet = false,
                    errorText = null
                )
            }
            return
        }

        // If chat was partially fetched and the user widened outside fetched bounds, re-fetch if VOD link exists.
        if (!nextRange.isBoundedInside(existingChat) && resolveVodLinkOrId(state).isNotBlank()) {
            _uiState.update {
                it.copy(
                    timeframe = nextRange,
                    tuneParams = nextParams,
                    showTimeframeSheet = false,
                    errorText = null
                )
            }
            analyzeVodLink()
            return
        }

        val activeQuery = state.activeSearchQuery
        val currentVodInfo = state.vodInfo
        val currentImportedFile = state.importedFileName
        viewModelScope.launch {
            val (recomputed, recomputedSearch, suggestedBucket, updatedHistory) = withContext(Dispatchers.Default) {
                val suggested = SpikeDetector.suggestBucket(
                    chat = existingChat,
                    rangeStartSec = nextRange.startSec,
                    rangeEndSec = nextRange.endSec
                )
                val effectiveBucket = if (nextParams.autoBucket) suggested else nextParams.bucket
                val rawAnalysis = SpikeDetector.findPeaks(
                    chat = existingChat,
                    bucket = effectiveBucket,
                    top = nextParams.top,
                    before = nextParams.before,
                    after = nextParams.after,
                    gap = nextParams.gap,
                    smartFilter = nextParams.smartFilter,
                    maxGap = nextParams.maxGap,
                    rangeStartSec = nextRange.startSec,
                    rangeEndSec = nextRange.endSec,
                    clampToRange = nextParams.clampToTimeframe
                )
                val clampEnd = if (nextParams.clampToTimeframe) nextRange.endSec ?: knownLen else null
                val analysis = extendAnalysisForWindow(rawAnalysis, effectiveBucket, clampEnd)
                val searchList = if (activeQuery != null && existingChat.messages.isNotEmpty()) {
                    val rawSearch = SpikeDetector.searchKeywords(
                        chat = existingChat,
                        query = activeQuery,
                        bucket = effectiveBucket,
                        top = nextParams.top,
                        before = nextParams.before,
                        after = nextParams.after,
                        rangeStartSec = nextRange.startSec,
                        rangeEndSec = nextRange.endSec,
                        clampToRange = nextParams.clampToTimeframe
                    )
                    extendPeaksForWindow(rawSearch, effectiveBucket, clampEnd)
                } else {
                    emptyList()
                }
                val history = withContext(Dispatchers.IO) {
                    historyStore.updateEntryMetadata(currentVodInfo, currentImportedFile, analysis)
                }
                Quad(analysis, searchList, suggested, history)
            }

            val firstPeak = recomputed.peaks.firstOrNull()
            val fallbackStart = (nextRange.startSec ?: 0)
            val fallbackEnd = nextRange.endSec?.let { minOf(it, fallbackStart + 30) } ?: (fallbackStart + 30)
            _uiState.update { current ->
                current.copy(
                    timeframe = nextRange,
                    tuneParams = nextParams,
                    suggestedBucketSec = suggestedBucket,
                    showTimeframeSheet = false,
                    analysis = recomputed,
                    historyEntries = updatedHistory,
                    searchResults = if (current.isSearchActive) recomputedSearch else current.searchResults,
                    selectedPeakIndex = if (recomputed.peaks.isNotEmpty()) 0 else null,
                    selectedSearchIndex = if (current.isSearchActive && recomputedSearch.isNotEmpty()) 0 else null,
                    selectedPeakIndices = emptySet(),
                    activeMomentPeakNumber = if (firstPeak != null) 1 else null,
                    activeMomentTimestampSec = firstPeak?.t,
                    startSecInput = firstPeak?.start?.toString() ?: fallbackStart.toString(),
                    endSecInput = firstPeak?.end?.toString() ?: fallbackEnd.toString(),
                    errorText = null
                )
            }
        }
    }

    fun clearTimeframe() {
        applyTimeframe(startSec = null, endSec = null)
    }

    fun openQualitySheet() {
        _uiState.update { it.copy(showQualitySheet = true) }
        val state = _uiState.value
        val candidateVod = resolveVodLinkOrId(state)
        if (candidateVod.isNotBlank() && state.qualities.isEmpty() && !state.isLoadingQualities) {
            loadQualitiesInBackground(candidateVod)
        }
    }

    fun closeQualitySheet() = _uiState.update { it.copy(showQualitySheet = false) }

    fun openBatchSheet() {
        val state = _uiState.value
        if (state.selectedPeakIndices.isEmpty()) return
        _uiState.update { it.copy(showBatchSheet = true) }
        val candidateVod = resolveVodLinkOrId(state)
        if (candidateVod.isNotBlank() && state.qualities.isEmpty() && !state.isLoadingQualities) {
            loadQualitiesInBackground(candidateVod)
        }
    }

    fun closeBatchSheet() = _uiState.update { it.copy(showBatchSheet = false) }

    fun toggleMultiSelectMode() {
        _uiState.update { current ->
            val nextMode = !current.isMultiSelectMode
            current.copy(
                isMultiSelectMode = nextMode,
                selectedPeakIndices = if (nextMode) current.selectedPeakIndices else emptySet()
            )
        }
    }

    fun togglePeakSelection(index: Int) {
        val peaks = _uiState.value.displayedMoments
        if (index !in peaks.indices) return
        _uiState.update { current ->
            val next = current.selectedPeakIndices.toMutableSet()
            if (!next.add(index)) next.remove(index)
            if (current.isSearchActive) {
                current.copy(selectedPeakIndices = next, selectedSearchIndex = index)
            } else {
                current.copy(selectedPeakIndices = next, selectedPeakIndex = index)
            }
        }
    }

    fun selectAllOrClearPeaks() {
        val peaks = _uiState.value.displayedMoments
        _uiState.update { current ->
            val allSelected = current.selectedPeakIndices.size == peaks.size && peaks.isNotEmpty()
            current.copy(
                selectedPeakIndices = if (allSelected) emptySet() else peaks.indices.toSet()
            )
        }
    }

    fun refreshQualities() {
        val candidateVod = resolveVodLinkOrId(_uiState.value)
        if (candidateVod.isBlank()) {
            _uiState.update { it.copy(errorText = getApplication<Application>().getString(R.string.error_no_vod)) }
            return
        }
        loadQualitiesInBackground(candidateVod)
    }

    fun selectQuality(quality: VodQuality) {
        _uiState.update {
            it.copy(
                selectedQuality = quality,
                showQualitySheet = false,
                errorText = null
            )
        }
    }

    fun dismissError() = _uiState.update { it.copy(errorText = null) }
    fun showError(message: String) = _uiState.update { it.copy(errorText = message) }

    fun analyzeVodLink() {
        val state = _uiState.value
        if (state.isForegroundBusy) return

        val app = getApplication<Application>()
        val rawInput = state.vodInput.trim()
        if (rawInput.isEmpty()) {
            _uiState.update { it.copy(errorText = app.getString(R.string.error_no_vod)) }
            return
        }

        val params = state.tuneParams
        val requestedRange = state.timeframe
        val limit = state.historyLimit
        cancelFlag.set(false)
        pillAutoHideJob?.cancel()
        _uiState.update {
            it.copy(
                isFetchingChat = true,
                errorText = null,
                statusPill = StatusPillState.Running(
                    text = app.getString(R.string.status_fetching_starting),
                    progress = null,
                    cancellable = true
                )
            )
        }

        viewModelScope.launch {
            try {
                val (fetchResult, resolvedRange, peaksAnalysis, suggestedBucket, thumb, updatedHistory) = withContext(Dispatchers.IO) {
                    val fetchRangeStart = if (params.fetchOnlyTimeframe) requestedRange.startSec else null
                    val fetchRangeEnd = if (params.fetchOnlyTimeframe) requestedRange.endSec else null
                    val fetchResult = ChatFetcher.fetchChatWithInfo(
                        vodLinkOrId = rawInput,
                        rangeStartSec = fetchRangeStart,
                        rangeEndSec = fetchRangeEnd,
                        onProgress = { count, lastSec ->
                            val statusText = app.getString(
                                R.string.status_fetching_chat,
                                formatCompactCount(count),
                                SpikeDetector.hms(lastSec)
                            )
                            _uiState.update { current ->
                                if (current.isFetchingChat) {
                                    current.copy(
                                        statusPill = StatusPillState.Running(
                                            text = statusText,
                                            progress = null,
                                            cancellable = true
                                        )
                                    )
                                } else {
                                    current
                                }
                            }
                        },
                        isCancelled = { cancelFlag.get() }
                    )
                    val vodLenSec = fetchResult.vodInfo.lengthSeconds.toInt().takeIf { it > 0 }
                    val effectiveRange = sanitizeRangeForLength(requestedRange, vodLenSec)
                    val suggested = SpikeDetector.suggestBucket(
                        chat = fetchResult.chatData,
                        rangeStartSec = effectiveRange.startSec,
                        rangeEndSec = effectiveRange.endSec
                    )
                    val effectiveBucket = if (params.autoBucket) suggested else params.bucket
                    val rawAnalysis = SpikeDetector.findPeaks(
                        chat = fetchResult.chatData,
                        bucket = effectiveBucket,
                        top = params.top,
                        before = params.before,
                        after = params.after,
                        gap = params.gap,
                        smartFilter = params.smartFilter,
                        maxGap = params.maxGap,
                        rangeStartSec = effectiveRange.startSec,
                        rangeEndSec = effectiveRange.endSec,
                        clampToRange = params.clampToTimeframe
                    )
                    val clampEnd = if (params.clampToTimeframe) effectiveRange.endSec ?: vodLenSec else null
                    val peaksAnalysis = extendAnalysisForWindow(rawAnalysis, effectiveBucket, clampEnd)
                    val thumb = MediaGalleryHelper.decodeThumbnail(fetchResult.vodInfo.thumbnailUrl)
                    val history = historyStore.saveEntry(
                        vodInfo = fetchResult.vodInfo,
                        importedFileName = null,
                        chatData = fetchResult.chatData,
                        analysis = peaksAnalysis,
                        limit = limit
                    )
                    Sextet(fetchResult, effectiveRange, peaksAnalysis, suggested, thumb, history)
                }

                val firstPeak = peaksAnalysis.peaks.firstOrNull()
                val sameVod = qualitiesVodId == fetchResult.vodInfo.vodId
                val fallbackStart = resolvedRange.startSec ?: 0
                val fallbackEnd = resolvedRange.endSec?.let { minOf(it, fallbackStart + 30) } ?: (fallbackStart + 30)
                _uiState.update { current ->
                    val nextThumbs = if (thumb != null && fetchResult.vodInfo.thumbnailUrl.isNotBlank()) {
                        current.vodThumbnails + (fetchResult.vodInfo.thumbnailUrl to thumb)
                    } else {
                        current.vodThumbnails
                    }
                    current.copy(
                        vodInfo = fetchResult.vodInfo,
                        vodThumbnail = thumb,
                        vodThumbnails = nextThumbs,
                        importedFileName = null,
                        chatData = fetchResult.chatData,
                        analysis = peaksAnalysis,
                        timeframe = resolvedRange,
                        suggestedBucketSec = suggestedBucket,
                        historyEntries = updatedHistory,
                        selectedPeakIndex = if (peaksAnalysis.peaks.isNotEmpty()) 0 else null,
                        searchQuery = "",
                        activeSearchQuery = null,
                        searchResults = emptyList(),
                        searchSortMode = SearchSortMode.RANK,
                        selectedSearchIndex = null,
                        isMultiSelectMode = false,
                        selectedPeakIndices = emptySet(),
                        activeMomentPeakNumber = if (firstPeak != null) 1 else null,
                        activeMomentTimestampSec = firstPeak?.t,
                        activePreviewTitle = null,
                        previewingUnsavedId = null,
                        previewingSavedClip = null,
                        exportedClip = null,
                        livePreview = LivePreviewState(),
                        startSecInput = firstPeak?.start?.toString() ?: fallbackStart.toString(),
                        endSecInput = firstPeak?.end?.toString() ?: fallbackEnd.toString(),
                        qualities = if (sameVod) current.qualities else emptyList(),
                        selectedQuality = if (sameVod) current.selectedQuality else null,
                        statusPill = StatusPillState.Hidden,
                        errorText = null
                    )
                }
                if (!sameVod) {
                    loadQualitiesInBackground(fetchResult.vodInfo.vodId)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                setError(t)
                _uiState.update { it.copy(statusPill = StatusPillState.Hidden) }
            } finally {
                _uiState.update { it.copy(isFetchingChat = false) }
            }
        }
    }

    fun importLocalJson(uri: Uri?) {
        if (uri == null) return
        val state = _uiState.value
        if (state.isForegroundBusy) return

        val app = getApplication<Application>()
        val params = state.tuneParams
        val requestedRange = state.timeframe
        val limit = state.historyLimit
        pillAutoHideJob?.cancel()
        _uiState.update {
            it.copy(
                isImportingJson = true,
                errorText = null,
                statusPill = StatusPillState.Running(
                    text = app.getString(R.string.status_reading_json),
                    progress = null,
                    cancellable = false
                )
            )
        }

        viewModelScope.launch {
            try {
                val (fileName, chatData, resolvedRange, peaksAnalysis, suggestedBucket, updatedHistory) = withContext(Dispatchers.IO) {
                    val name = MediaGalleryHelper.resolveDisplayName(app, uri)
                        ?: uri.lastPathSegment
                        ?: "chat.json"
                    val stream = app.contentResolver.openInputStream(uri)
                        ?: throw IllegalStateException(app.getString(R.string.error_open_stream))
                    val parsedChat = stream.use { SpikeDetector.readChat(it) }
                    val jsonLenSec = parsedChat.times.fold(parsedChat.videoLength) { m, t -> max(m, t) }
                        .toInt().takeIf { it > 0 }
                    val effectiveRange = sanitizeRangeForLength(requestedRange, jsonLenSec)
                    val suggested = SpikeDetector.suggestBucket(
                        chat = parsedChat,
                        rangeStartSec = effectiveRange.startSec,
                        rangeEndSec = effectiveRange.endSec
                    )
                    val effectiveBucket = if (params.autoBucket) suggested else params.bucket
                    val rawResult = SpikeDetector.findPeaks(
                        chat = parsedChat,
                        bucket = effectiveBucket,
                        top = params.top,
                        before = params.before,
                        after = params.after,
                        gap = params.gap,
                        smartFilter = params.smartFilter,
                        maxGap = params.maxGap,
                        rangeStartSec = effectiveRange.startSec,
                        rangeEndSec = effectiveRange.endSec,
                        clampToRange = params.clampToTimeframe
                    )
                    val clampEnd = if (params.clampToTimeframe) effectiveRange.endSec ?: jsonLenSec else null
                    val result = extendAnalysisForWindow(rawResult, effectiveBucket, clampEnd)
                    val history = historyStore.saveEntry(
                        vodInfo = null,
                        importedFileName = name,
                        chatData = parsedChat,
                        analysis = result,
                        limit = limit
                    )
                    Sextet(name, parsedChat, effectiveRange, result, suggested, history)
                }

                val firstPeak = peaksAnalysis.peaks.firstOrNull()
                val fallbackStart = resolvedRange.startSec ?: 0
                val fallbackEnd = resolvedRange.endSec?.let { minOf(it, fallbackStart + 30) } ?: (fallbackStart + 30)
                _uiState.update { current ->
                    current.copy(
                        vodInfo = null,
                        vodThumbnail = null,
                        importedFileName = fileName,
                        chatData = chatData,
                        analysis = peaksAnalysis,
                        timeframe = resolvedRange,
                        suggestedBucketSec = suggestedBucket,
                        historyEntries = updatedHistory,
                        selectedPeakIndex = if (peaksAnalysis.peaks.isNotEmpty()) 0 else null,
                        searchQuery = "",
                        activeSearchQuery = null,
                        searchResults = emptyList(),
                        searchSortMode = SearchSortMode.RANK,
                        selectedSearchIndex = null,
                        isMultiSelectMode = false,
                        selectedPeakIndices = emptySet(),
                        activeMomentPeakNumber = if (firstPeak != null) 1 else null,
                        activeMomentTimestampSec = firstPeak?.t,
                        activePreviewTitle = null,
                        previewingUnsavedId = null,
                        previewingSavedClip = null,
                        exportedClip = null,
                        livePreview = LivePreviewState(),
                        startSecInput = firstPeak?.start?.toString() ?: fallbackStart.toString(),
                        endSecInput = firstPeak?.end?.toString() ?: fallbackEnd.toString(),
                        statusPill = StatusPillState.Hidden,
                        errorText = null
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                setError(t)
                _uiState.update { it.copy(statusPill = StatusPillState.Hidden) }
            } finally {
                _uiState.update { it.copy(isImportingJson = false) }
            }
        }
    }

    fun onSearchQueryChanged(value: String) {
        _uiState.update { it.copy(searchQuery = value) }
    }

    fun applySearchPreset(terms: String) {
        runKeywordSearch(queryOverride = terms)
    }

    fun runKeywordSearch(queryOverride: String? = null) {
        val state = _uiState.value
        val rawQuery = (queryOverride ?: state.searchQuery).trim()
        if (rawQuery.isEmpty()) {
            clearKeywordSearch()
            return
        }
        val chat = state.chatData ?: return
        if (chat.messages.isEmpty()) {
            _uiState.update {
                it.copy(
                    searchQuery = rawQuery,
                    activeSearchQuery = rawQuery,
                    searchResults = emptyList(),
                    selectedSearchIndex = null,
                    isMultiSelectMode = false,
                    selectedPeakIndices = emptySet()
                )
            }
            return
        }

        val params = state.tuneParams
        val tf = state.timeframe
        val suggested = state.suggestedBucketSec ?: SpikeDetector.suggestBucket(chat, tf.startSec, tf.endSec)
        val effectiveBucket = if (params.autoBucket) suggested else params.bucket
        val knownLen = state.knownVodLengthSeconds?.toInt()?.takeIf { it > 0 }
        val clampEnd = if (params.clampToTimeframe) tf.endSec ?: knownLen else null
        viewModelScope.launch {
            val results = withContext(Dispatchers.Default) {
                val rawResults = SpikeDetector.searchKeywords(
                    chat = chat,
                    query = rawQuery,
                    bucket = effectiveBucket,
                    top = params.top,
                    before = params.before,
                    after = params.after,
                    rangeStartSec = tf.startSec,
                    rangeEndSec = tf.endSec,
                    clampToRange = params.clampToTimeframe
                )
                extendPeaksForWindow(rawResults, effectiveBucket, clampEnd)
            }
            _uiState.update {
                it.copy(
                    suggestedBucketSec = suggested,
                    searchQuery = rawQuery,
                    activeSearchQuery = rawQuery,
                    searchResults = results,
                    selectedSearchIndex = if (results.isNotEmpty()) 0 else null,
                    isMultiSelectMode = false,
                    selectedPeakIndices = emptySet()
                )
            }
        }
    }

    fun setSearchSortMode(mode: SearchSortMode) {
        _uiState.update { current ->
            current.copy(
                searchSortMode = mode,
                selectedSearchIndex = if (current.searchResults.isNotEmpty()) 0 else null,
                selectedPeakIndices = emptySet()
            )
        }
    }

    fun clearKeywordSearch() {
        _uiState.update {
            it.copy(
                searchQuery = "",
                activeSearchQuery = null,
                searchResults = emptyList(),
                selectedSearchIndex = null,
                isMultiSelectMode = false,
                selectedPeakIndices = emptySet()
            )
        }
    }

    fun selectPeak(index: Int) {
        val state = _uiState.value
        if (state.isSearchActive) {
            val list = state.displayedSearchResults
            if (index !in list.indices) return
            _uiState.update { it.copy(selectedSearchIndex = index) }
        } else {
            val peaks = state.analysis?.peaks ?: return
            if (index !in peaks.indices) return
            _uiState.update { it.copy(selectedPeakIndex = index) }
        }
    }

    fun clipPeak(index: Int) {
        val state = _uiState.value
        val peaks = state.displayedMoments
        if (index !in peaks.indices) return
        val peak = peaks[index]

        stopLivePreview()
        _uiState.update {
            it.copy(
                selectedPeakIndex = if (state.isSearchActive) it.selectedPeakIndex else index,
                selectedSearchIndex = if (state.isSearchActive) index else it.selectedSearchIndex,
                activeMomentPeakNumber = index + 1,
                activeMomentTimestampSec = peak.t,
                activePreviewTitle = null,
                previewingUnsavedId = null,
                previewingSavedClip = null,
                exportedClip = null,
                startSecInput = peak.start.toString(),
                endSecInput = peak.end.toString(),
                activeTab = AppTab.VIDEO,
                errorText = null
            )
        }

        val candidateVod = resolveVodLinkOrId(_uiState.value)
        if (candidateVod.isNotBlank() && (_uiState.value.qualities.isEmpty() || qualitiesVodId != state.vodInfo?.vodId)) {
            loadQualitiesInBackground(candidateVod)
        }
    }

    fun previewPeakLive(index: Int) {
        val state = _uiState.value
        val peaks = state.displayedMoments
        if (index !in peaks.indices) return
        val peak = peaks[index]
        val startSec = peak.start.toDouble().coerceAtLeast(0.0)
        val endSec = max(startSec + 1.0, peak.end.toDouble())

        _uiState.update {
            it.copy(
                selectedPeakIndex = if (state.isSearchActive) it.selectedPeakIndex else index,
                selectedSearchIndex = if (state.isSearchActive) index else it.selectedSearchIndex,
                activeMomentPeakNumber = index + 1,
                activeMomentTimestampSec = peak.t,
                activePreviewTitle = null,
                previewingUnsavedId = null,
                previewingSavedClip = null,
                exportedClip = null,
                startSecInput = formatSecClean(startSec),
                endSecInput = formatSecClean(endSec),
                activeTab = AppTab.VIDEO,
                errorText = null
            )
        }

        launchLivePreviewForRange(startSec, endSec)
    }

    fun previewStudioMomentLive() {
        val state = _uiState.value
        val app = getApplication<Application>()
        val startSec = parseDoubleField(state.startSecInput, app.getString(R.string.label_start_sec)) ?: return
        val endSec = parseDoubleField(state.endSecInput, app.getString(R.string.label_end_sec)) ?: return
        if (endSec <= startSec) {
            _uiState.update { it.copy(errorText = app.getString(R.string.error_end_after_start)) }
            return
        }
        launchLivePreviewForRange(startSec, endSec)
    }

    fun stopLivePreview() {
        livePreviewJob?.cancel()
        livePreviewJob = null
        _uiState.update { current ->
            if (current.livePreview.isLoading || current.livePreview.isActive) {
                current.copy(livePreview = LivePreviewState())
            } else {
                current
            }
        }
    }

    private fun launchLivePreviewForRange(startSec: Double, endSec: Double) {
        val app = getApplication<Application>()
        val state = _uiState.value
        val vodLink = resolveVodLinkOrId(state)
        if (vodLink.isBlank()) {
            _uiState.update { it.copy(errorText = app.getString(R.string.error_no_vod_for_preview)) }
            return
        }
        val parsedVodId = try {
            ChatFetcher.parseVodId(vodLink)
        } catch (t: Throwable) {
            setError(t)
            return
        }

        livePreviewJob?.cancel()
        _uiState.update { current ->
            current.copy(
                exportedClip = null,
                previewingUnsavedId = null,
                previewingSavedClip = null,
                errorText = null,
                livePreview = LivePreviewState(
                    vodId = parsedVodId,
                    streamUrl = null,
                    qualityLabel = "",
                    startSec = startSec,
                    endSec = endSec,
                    isLoading = true,
                    version = current.livePreview.version
                )
            )
        }

        livePreviewJob = viewModelScope.launch {
            try {
                val existingQualities = _uiState.value.qualities.takeIf {
                    qualitiesVodId == parsedVodId && it.isNotEmpty()
                }
                val resolvedQualities = existingQualities ?: withContext(Dispatchers.IO) {
                    VodDownloader.fetchQualities(parsedVodId)
                }
                qualitiesVodId = parsedVodId
                val previewQuality = VodDownloader.pickPreviewQuality(resolvedQualities)

                _uiState.update { current ->
                    val keptSelection = current.selectedQuality?.let { prev ->
                        resolvedQualities.firstOrNull {
                            it.groupId == prev.groupId && it.name == prev.name && it.resolution == prev.resolution
                        }
                    } ?: resolvedQualities.firstOrNull()
                    current.copy(
                        qualities = resolvedQualities,
                        selectedQuality = keptSelection,
                        isLoadingQualities = false,
                        livePreview = LivePreviewState(
                            vodId = parsedVodId,
                            streamUrl = previewQuality.url,
                            qualityLabel = previewQuality.name.ifBlank { previewQuality.resolution },
                            startSec = startSec,
                            endSec = endSec,
                            isLoading = false,
                            version = current.livePreview.version + 1L
                        )
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _uiState.update { it.copy(livePreview = LivePreviewState()) }
                setError(t)
            }
        }
    }

    fun enqueueBatchClips(
        targets: List<BatchClipTarget>,
        aspect: AspectMode,
        quality: VodQuality?
    ) {
        val state = _uiState.value
        val app = getApplication<Application>()
        if (targets.isEmpty()) return

        val vodLink = resolveVodLinkOrId(state)
        if (vodLink.isBlank()) {
            _uiState.update { it.copy(showBatchSheet = false, errorText = app.getString(R.string.error_no_vod_for_batch)) }
            return
        }

        val vodId = try {
            ChatFetcher.parseVodId(vodLink)
        } catch (t: Throwable) {
            _uiState.update { it.copy(showBatchSheet = false) }
            setError(t)
            return
        }

        val resolvedQuality = quality ?: state.selectedQuality ?: state.qualities.firstOrNull()
        val preferredParam = resolvedQuality?.preferredQualityParam()?.takeIf { it.isNotBlank() }
        val vodTitle = state.vodInfo?.title?.ifBlank { "VOD $vodId" } ?: "VOD $vodId"
        val channelName = state.vodInfo?.channelName.orEmpty()
        val thumbUrl = state.vodInfo?.thumbnailUrl.orEmpty()

        val newJobs = targets.map { target ->
            val startSec = target.startSec.coerceAtLeast(0.0)
            val endSec = max(startSec + 1.0, target.endSec)
            ClipQueueJob(
                jobId = UUID.randomUUID().toString().replace("-", "").take(12),
                vodId = vodId,
                vodTitle = vodTitle,
                channelName = channelName,
                thumbnailUrl = thumbUrl,
                clipLabel = "Peak #${target.rank} · ${SpikeDetector.hms(target.peakTimestampSec.toDouble())}",
                startSec = startSec,
                endSec = endSec,
                aspect = aspect,
                qualityPreferred = preferredParam,
                qualityGroupId = resolvedQuality?.groupId?.takeIf { it.isNotBlank() },
                qualityResolution = resolvedQuality?.resolution.orEmpty(),
                qualityName = resolvedQuality?.name ?: app.getString(R.string.quality_auto),
                status = ClipJobStatus.QUEUED,
                progressText = app.getString(R.string.status_queued),
                progressFraction = null,
                loadIntoStudioOnComplete = false
            )
        }

        _uiState.update { current ->
            val filteredQueue = current.queueJobs.filterNot { existing ->
                existing.status == ClipJobStatus.FAILED && newJobs.any { isSameJobKey(existing, it) }
            }
            current.copy(
                queueJobs = filteredQueue + newJobs,
                isMultiSelectMode = false,
                selectedPeakIndices = emptySet(),
                showBatchSheet = false,
                errorText = null
            )
        }

        newJobs.forEach { job -> jobChannel.trySend(job) }
    }

    fun retryFailedJob(jobId: String) {
        val state = _uiState.value
        val failedJob = state.queueJobs.firstOrNull {
            it.jobId == jobId && it.status == ClipJobStatus.FAILED
        } ?: return
        if (failedJob.loadIntoStudioOnComplete && (state.isForegroundBusy || state.isStudioJobActive)) return

        val app = getApplication<Application>()
        val retriedJob = failedJob.copy(
            jobId = UUID.randomUUID().toString().replace("-", "").take(12),
            status = ClipJobStatus.QUEUED,
            progressText = app.getString(R.string.status_queued),
            progressFraction = null,
            errorMessage = null,
            segmentDiagnostics = null,
            exportErrorCode = null,
            exportErrorCause = null,
            exportPath = null
        )

        pillAutoHideJob?.cancel()
        _uiState.update { current ->
            val updatedQueue = buildList(current.queueJobs.size) {
                for (existing in current.queueJobs) {
                    if (existing.jobId == jobId) {
                        add(retriedJob)
                    } else if (!(existing.status == ClipJobStatus.FAILED && isSameJobKey(existing, failedJob))) {
                        add(existing)
                    }
                }
            }
            current.copy(
                queueJobs = updatedQueue,
                errorText = if (retriedJob.loadIntoStudioOnComplete) null else current.errorText
            )
        }
        jobChannel.trySend(retriedJob)
    }

    fun cancelOrDismissBatchJob(jobId: String) {
        val job = _uiState.value.queueJobs.firstOrNull { it.jobId == jobId } ?: return
        when (job.status) {
            ClipJobStatus.QUEUED -> {
                cancelledJobIds.add(jobId)
                _uiState.update { current ->
                    current.copy(queueJobs = current.queueJobs.filterNot { it.jobId == jobId })
                }
            }
            ClipJobStatus.DOWNLOADING, ClipJobStatus.CUTTING -> {
                jobCancelFlags[jobId]?.set(true)
                val app = getApplication<Application>()
                _uiState.update { current ->
                    if (!current.isForegroundBusy) {
                        current.copy(
                            statusPill = StatusPillState.Running(
                                text = app.getString(R.string.status_cancelling),
                                progress = null,
                                cancellable = false
                            )
                        )
                    } else {
                        current
                    }
                }
            }
            ClipJobStatus.FAILED -> {
                _uiState.update { current ->
                    current.copy(queueJobs = current.queueJobs.filterNot { it.jobId == jobId })
                }
            }
        }
    }

    private fun startBatchWorker() {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            for (job in jobChannel) {
                if (cancelledJobIds.remove(job.jobId)) continue

                val jobCancel = AtomicBoolean(false)
                jobCancelFlags[job.jobId] = jobCancel
                val workDir = if (job.loadIntoStudioOnComplete) {
                    File(app.cacheDir, "clip_segment")
                } else {
                    File(app.cacheDir, "batch_work_${job.jobId}")
                }
                val outMp4 = unsavedStore.outputFileForJob(job.jobId)
                val aspectShort = if (job.aspect == AspectMode.LANDSCAPE) "16:9" else "9:16"

                var activeSegment: DownloadedSegment? = null
                var lastResolvedPath: String? = null
                try {
                    val stateSnapshot = _uiState.value
                    val oldCached = stateSnapshot.cachedSegment
                    val oldCachedQuality = stateSnapshot.cachedSegmentQuality
                    val cacheHit = oldCached != null &&
                        oldCached.playlistFile.exists() &&
                        oldCached.vodId == job.vodId &&
                        oldCached.requestedStartSec == job.startSec &&
                        oldCached.requestedEndSec == job.endSec &&
                        isSameCachedQuality(oldCachedQuality, oldCached.qualityName, job)

                    val segment = if (cacheHit && oldCached != null) {
                        oldCached
                    } else {
                        updateQueueJob(job.jobId) {
                            it.copy(
                                status = ClipJobStatus.DOWNLOADING,
                                progressText = app.getString(R.string.status_downloading, 0, 1, "0"),
                                progressFraction = 0f
                            )
                        }
                        updateBatchStatusPill(
                            app.getString(R.string.status_downloading, 0, 1, "0"),
                            progress = 0f
                        )

                        val downloaded = VodDownloader.downloadMoment(
                            vodLinkOrId = job.vodId,
                            startSec = job.startSec,
                            endSec = job.endSec,
                            outDir = workDir,
                            preferredQuality = job.qualityPreferred,
                            onProgress = { done, total, bytes ->
                                val mb = String.format(Locale.US, "%.0f", bytes / (1024.0 * 1024.0))
                                val frac = if (total > 0) done.toFloat() / total.toFloat() else null
                                val text = app.getString(R.string.status_downloading, done, total, mb)
                                updateQueueJob(job.jobId) {
                                    it.copy(status = ClipJobStatus.DOWNLOADING, progressText = text, progressFraction = frac)
                                }
                                updateBatchStatusPill(text, frac)
                            },
                            isCancelled = { jobCancel.get() }
                        )
                        if (job.loadIntoStudioOnComplete) {
                            val matchedQuality = findMatchingQuality(_uiState.value.qualities, job, downloaded.qualityName)
                            _uiState.update {
                                it.copy(
                                    cachedSegment = downloaded,
                                    cachedSegmentQuality = matchedQuality
                                )
                            }
                        }
                        downloaded
                    }
                    activeSegment = segment

                    updateQueueJob(job.jobId) {
                        it.copy(
                            status = ClipJobStatus.CUTTING,
                            progressText = app.getString(R.string.status_cutting, aspectShort, 0),
                            progressFraction = 0f
                        )
                    }
                    updateBatchStatusPill(app.getString(R.string.status_cutting, aspectShort, 0), 0f)

                    val useFastTrim = job.aspect == AspectMode.LANDSCAPE && _uiState.value.fastLandscapeExport
                    var usedFallbackReencode = false
                    val exported = exportMutex.withLock {
                        try {
                            ClipExporter.exportClip(
                                context = app,
                                segment = segment,
                                aspect = job.aspect,
                                outFile = outMp4,
                                trimOptimization = useFastTrim,
                                onPathResolved = { path -> lastResolvedPath = path },
                                onProgress = { percent ->
                                    val text = app.getString(R.string.status_cutting, aspectShort, percent)
                                    val frac = percent / 100f
                                    updateQueueJob(job.jobId) {
                                        it.copy(status = ClipJobStatus.CUTTING, progressText = text, progressFraction = frac)
                                    }
                                    updateBatchStatusPill(text, frac)
                                },
                                isCancelled = { jobCancel.get() }
                            )
                        } catch (ex: ExportException) {
                            if (job.aspect == AspectMode.LANDSCAPE && useFastTrim && !jobCancel.get()) {
                                outMp4.delete()
                                usedFallbackReencode = true
                                lastResolvedPath = null
                                val startReencodeText = app.getString(R.string.status_reencoding, aspectShort, 0)
                                updateQueueJob(job.jobId) {
                                    it.copy(
                                        status = ClipJobStatus.CUTTING,
                                        progressText = startReencodeText,
                                        progressFraction = 0f
                                    )
                                }
                                updateBatchStatusPill(startReencodeText, 0f)
                                ClipExporter.exportClip(
                                    context = app,
                                    segment = segment,
                                    aspect = job.aspect,
                                    outFile = outMp4,
                                    trimOptimization = false,
                                    onPathResolved = { path -> lastResolvedPath = path },
                                    onProgress = { percent ->
                                        val text = app.getString(R.string.status_reencoding, aspectShort, percent)
                                        val frac = percent / 100f
                                        updateQueueJob(job.jobId) {
                                            it.copy(status = ClipJobStatus.CUTTING, progressText = text, progressFraction = frac)
                                        }
                                        updateBatchStatusPill(text, frac)
                                    },
                                    isCancelled = { jobCancel.get() }
                                )
                            } else {
                                throw ex
                            }
                        }
                    }

                    val resolvedExportPath = exported.exportPath.ifBlank { lastResolvedPath.orEmpty() }
                    val entry = UnsavedClipEntry(
                        jobId = job.jobId,
                        vodId = job.vodId,
                        vodTitle = job.vodTitle,
                        channelName = job.channelName,
                        thumbnailUrl = job.thumbnailUrl,
                        clipLabel = job.clipLabel,
                        aspect = job.aspect,
                        qualityName = segment.qualityName,
                        filePath = exported.file.absolutePath,
                        width = exported.width,
                        height = exported.height,
                        durationMs = exported.durationMs,
                        sizeBytes = exported.sizeBytes,
                        createdAtMs = System.currentTimeMillis(),
                        reencodedFallback = usedFallbackReencode,
                        exportPath = resolvedExportPath
                    )
                    val updatedUnsaved = unsavedStore.addEntry(entry)
                    _uiState.update { current ->
                        val base = current.copy(
                            queueJobs = current.queueJobs.filterNot { it.jobId == job.jobId },
                            unsavedClips = updatedUnsaved
                        )
                        if (job.loadIntoStudioOnComplete) {
                            base.copy(
                                exportedClip = exported,
                                previewingUnsavedId = entry.jobId,
                                previewingSavedClip = null,
                                livePreview = LivePreviewState(),
                                activePreviewTitle = entry.clipLabel,
                                exportVersion = current.exportVersion + 1L,
                                errorText = null
                            )
                        } else {
                            base
                        }
                    }

                    if (!_uiState.value.hasActiveQueueJobs && !_uiState.value.isForegroundBusy) {
                        withContext(Dispatchers.Main) {
                            showCompletedPill(app.getString(R.string.status_clip_ready))
                        }
                    }
                } catch (t: Throwable) {
                    val isCancelled = jobCancel.get() || t is CancellationException
                    outMp4.delete()
                    if (isCancelled) {
                        _uiState.update { current ->
                            current.copy(queueJobs = current.queueJobs.filterNot { it.jobId == job.jobId })
                        }
                        if (!_uiState.value.hasActiveQueueJobs && !_uiState.value.isForegroundBusy) {
                            _uiState.update { it.copy(statusPill = StatusPillState.Hidden) }
                        }
                    } else {
                        val errMsg = t.message?.takeIf { it.isNotBlank() } ?: app.getString(R.string.error_generic)
                        val exportEx = t as? ExportException ?: (t.cause as? ExportException)
                        val exportErrorCode = exportEx?.errorCodeName?.takeIf { it.isNotBlank() }
                        val exportErrorCause = exportEx?.cause?.message?.takeIf { it.isNotBlank() }
                        Log.e(
                            TAG,
                            "Queue job ${job.jobId} failed: errorCodeName=$exportErrorCode, cause=$exportErrorCause, message=$errMsg",
                            t
                        )
                        val segmentDiagnostics = activeSegment?.let { seg ->
                            val streamSpec = listOf(seg.qualityName, seg.resolution, seg.codecs)
                                .filter { it.isNotBlank() }
                                .joinToString(" ")
                            "$streamSpec · ${seg.chunkCount} chunks · ${seg.discontinuities} discontinuities · ${seg.distinctInits} inits"
                        }
                        updateQueueJob(job.jobId) {
                            it.copy(
                                status = ClipJobStatus.FAILED,
                                progressText = app.getString(R.string.status_failed),
                                progressFraction = null,
                                errorMessage = errMsg,
                                segmentDiagnostics = segmentDiagnostics,
                                exportErrorCode = exportErrorCode,
                                exportErrorCause = exportErrorCause,
                                exportPath = lastResolvedPath
                            )
                        }
                        if (job.loadIntoStudioOnComplete) {
                            _uiState.update { it.copy(errorText = errMsg) }
                        }
                        if (!_uiState.value.hasActiveQueueJobs && !_uiState.value.isForegroundBusy) {
                            _uiState.update { it.copy(statusPill = StatusPillState.Hidden) }
                        }
                    }
                } finally {
                    jobCancelFlags.remove(job.jobId)
                    if (!job.loadIntoStudioOnComplete) {
                        workDir.deleteRecursively()
                    }
                }
            }
        }
    }

    private fun isSameJobKey(a: ClipQueueJob, b: ClipQueueJob): Boolean {
        return a.vodId == b.vodId &&
            a.startSec == b.startSec &&
            a.endSec == b.endSec &&
            a.aspect == b.aspect &&
            isSameJobQuality(a, b)
    }

    private fun isSameJobQuality(a: ClipQueueJob, b: ClipQueueJob): Boolean {
        if (!a.qualityGroupId.isNullOrBlank() || !b.qualityGroupId.isNullOrBlank()) {
            return a.qualityGroupId == b.qualityGroupId &&
                a.qualityName.equals(b.qualityName, ignoreCase = true) &&
                a.qualityResolution == b.qualityResolution
        }
        if (!a.qualityPreferred.isNullOrBlank() || !b.qualityPreferred.isNullOrBlank()) {
            return a.qualityPreferred.equals(b.qualityPreferred, ignoreCase = true) &&
                a.qualityName.equals(b.qualityName, ignoreCase = true) &&
                a.qualityResolution == b.qualityResolution
        }
        return a.qualityName.equals(b.qualityName, ignoreCase = true) &&
            a.qualityResolution == b.qualityResolution
    }

    private fun isSameCachedQuality(
        cachedQuality: VodQuality?,
        cachedQualityName: String,
        job: ClipQueueJob
    ): Boolean {
        if (cachedQuality != null) {
            if (!job.qualityGroupId.isNullOrBlank()) {
                return cachedQuality.groupId == job.qualityGroupId &&
                    cachedQuality.name == job.qualityName &&
                    cachedQuality.resolution == job.qualityResolution
            }
            if (!job.qualityPreferred.isNullOrBlank()) {
                return cachedQuality.preferredQualityParam().equals(job.qualityPreferred, ignoreCase = true) ||
                    (cachedQuality.name.equals(job.qualityName, ignoreCase = true) &&
                        cachedQuality.resolution.equals(job.qualityResolution, ignoreCase = true))
            }
            return cachedQuality.name.equals(job.qualityName, ignoreCase = true)
        }
        return job.qualityPreferred.isNullOrBlank() ||
            cachedQualityName.equals(job.qualityName, ignoreCase = true) ||
            (job.qualityResolution.isNotBlank() && cachedQualityName.equals(job.qualityResolution, ignoreCase = true))
    }

    private fun findMatchingQuality(
        qualities: List<VodQuality>,
        job: ClipQueueJob,
        downloadedQualityName: String
    ): VodQuality? {
        return qualities.firstOrNull { q ->
            (!job.qualityGroupId.isNullOrBlank() && q.groupId == job.qualityGroupId) ||
                q.name.equals(downloadedQualityName, ignoreCase = true) ||
                (q.resolution.isNotBlank() && q.resolution.equals(downloadedQualityName, ignoreCase = true))
        } ?: _uiState.value.selectedQuality
    }

    private fun updateQueueJob(jobId: String, transform: (ClipQueueJob) -> ClipQueueJob) {
        _uiState.update { current ->
            current.copy(
                queueJobs = current.queueJobs.map { if (it.jobId == jobId) transform(it) else it }
            )
        }
    }

    private fun updateBatchStatusPill(text: String, progress: Float?) {
        _uiState.update { current ->
            if (!current.isForegroundBusy) {
                current.copy(
                    statusPill = StatusPillState.Running(
                        text = text,
                        progress = progress,
                        cancellable = true
                    )
                )
            } else {
                current
            }
        }
    }

    fun applyTuneSettings(
        topStr: String,
        bucketStr: String,
        autoBucket: Boolean,
        gapStr: String,
        maxGapStr: String,
        beforeStr: String,
        afterStr: String,
        smartFilter: Boolean,
        historyLimit: Int,
        fastLandscapeExport: Boolean,
        clampToTimeframe: Boolean = _uiState.value.tuneParams.clampToTimeframe,
        fetchOnlyTimeframe: Boolean = _uiState.value.tuneParams.fetchOnlyTimeframe
    ) {
        val app = getApplication<Application>()
        val top = parseIntParam(topStr, app.getString(R.string.tune_label_top), min = 1) ?: return
        val bucket = if (autoBucket) {
            bucketStr.trim().toIntOrNull()?.takeIf { it >= 1 } ?: _uiState.value.tuneParams.bucket
        } else {
            parseIntParam(bucketStr, app.getString(R.string.tune_label_bucket), min = 1) ?: return
        }
        val gap = parseIntParam(gapStr, app.getString(R.string.tune_label_gap), min = 0) ?: return
        val maxGap = parseIntParam(maxGapStr, app.getString(R.string.tune_label_max_gap), min = 0) ?: return
        val before = parseIntParam(beforeStr, app.getString(R.string.tune_label_before), min = 0) ?: return
        val after = parseIntParam(afterStr, app.getString(R.string.tune_label_after), min = 0) ?: return

        prefs.edit()
            .putInt(KEY_HISTORY_LIMIT, historyLimit)
            .putInt(KEY_BUCKET_SEC, bucket)
            .putBoolean(KEY_AUTO_BUCKET, autoBucket)
            .putBoolean(KEY_SMART_FILTER, smartFilter)
            .putInt(KEY_MAX_GAP, maxGap)
            .putBoolean(KEY_FAST_LANDSCAPE_EXPORT, fastLandscapeExport)
            .putBoolean(KEY_CLAMP_TO_TIMEFRAME, clampToTimeframe)
            .putBoolean(KEY_FETCH_ONLY_TIMEFRAME, fetchOnlyTimeframe)
            .apply()

        val updated = TuneParams(
            top = top,
            bucket = bucket,
            autoBucket = autoBucket,
            gap = gap,
            before = before,
            after = after,
            smartFilter = smartFilter,
            maxGap = maxGap,
            clampToTimeframe = clampToTimeframe,
            fetchOnlyTimeframe = fetchOnlyTimeframe
        )
        val existingChat = _uiState.value.chatData

        viewModelScope.launch {
            val trimmedHistory = withContext(Dispatchers.IO) {
                historyStore.applyLimit(historyLimit)
            }

            if (existingChat == null) {
                _uiState.update {
                    it.copy(
                        tuneParams = updated,
                        historyLimit = historyLimit,
                        fastLandscapeExport = fastLandscapeExport,
                        historyEntries = trimmedHistory,
                        showTuneSheet = false,
                        errorText = null
                    )
                }
                return@launch
            }

            val activeQuery = _uiState.value.activeSearchQuery
            val tf = _uiState.value.timeframe
            val knownLen = _uiState.value.knownVodLengthSeconds?.toInt()?.takeIf { it > 0 }
            val clampEnd = if (updated.clampToTimeframe) tf.endSec ?: knownLen else null
            val (recomputed, recomputedSearch, suggestedBucket) = withContext(Dispatchers.Default) {
                val suggested = SpikeDetector.suggestBucket(
                    chat = existingChat,
                    rangeStartSec = tf.startSec,
                    rangeEndSec = tf.endSec
                )
                val effectiveBucket = if (updated.autoBucket) suggested else updated.bucket
                val rawAnalysis = SpikeDetector.findPeaks(
                    chat = existingChat,
                    bucket = effectiveBucket,
                    top = updated.top,
                    before = updated.before,
                    after = updated.after,
                    gap = updated.gap,
                    smartFilter = updated.smartFilter,
                    maxGap = updated.maxGap,
                    rangeStartSec = tf.startSec,
                    rangeEndSec = tf.endSec,
                    clampToRange = updated.clampToTimeframe
                )
                val analysis = extendAnalysisForWindow(rawAnalysis, effectiveBucket, clampEnd)
                val searchList = if (activeQuery != null && existingChat.messages.isNotEmpty()) {
                    val rawSearch = SpikeDetector.searchKeywords(
                        chat = existingChat,
                        query = activeQuery,
                        bucket = effectiveBucket,
                        top = updated.top,
                        before = updated.before,
                        after = updated.after,
                        rangeStartSec = tf.startSec,
                        rangeEndSec = tf.endSec,
                        clampToRange = updated.clampToTimeframe
                    )
                    extendPeaksForWindow(rawSearch, effectiveBucket, clampEnd)
                } else {
                    emptyList()
                }
                Triple(analysis, searchList, suggested)
            }
            val firstPeak = recomputed.peaks.firstOrNull()
            _uiState.update { current ->
                current.copy(
                    tuneParams = updated,
                    suggestedBucketSec = suggestedBucket,
                    historyLimit = historyLimit,
                    fastLandscapeExport = fastLandscapeExport,
                    historyEntries = trimmedHistory,
                    showTuneSheet = false,
                    analysis = recomputed,
                    searchResults = if (current.isSearchActive) recomputedSearch else current.searchResults,
                    selectedPeakIndex = if (recomputed.peaks.isNotEmpty()) 0 else null,
                    selectedSearchIndex = if (current.isSearchActive && recomputedSearch.isNotEmpty()) 0 else null,
                    selectedPeakIndices = emptySet(),
                    activeMomentPeakNumber = if (firstPeak != null) 1 else null,
                    activeMomentTimestampSec = firstPeak?.t,
                    startSecInput = firstPeak?.start?.toString() ?: current.startSecInput,
                    endSecInput = firstPeak?.end?.toString() ?: current.endSecInput,
                    errorText = null
                )
            }
        }
    }

    fun selectAspectMode(mode: AspectMode) {
        _uiState.update { it.copy(aspectMode = mode) }
    }

    fun onStartSecChanged(value: String) {
        val filtered = filterDecimalInput(value)
        val parsed = filtered.toDoubleOrNull()
        _uiState.update { current ->
            val updatedLive = if (parsed != null && current.livePreview.isActive) {
                current.livePreview.copy(startSec = parsed.coerceAtLeast(0.0))
            } else {
                current.livePreview
            }
            current.copy(
                startSecInput = filtered,
                livePreview = updatedLive,
                activeMomentPeakNumber = null,
                activeMomentTimestampSec = null,
                activePreviewTitle = null,
                errorText = null
            )
        }
    }

    fun onEndSecChanged(value: String) {
        val filtered = filterDecimalInput(value)
        val parsed = filtered.toDoubleOrNull()
        _uiState.update { current ->
            val updatedLive = if (parsed != null && current.livePreview.isActive) {
                current.livePreview.copy(endSec = max(current.livePreview.startSec + 1.0, parsed))
            } else {
                current.livePreview
            }
            current.copy(
                endSecInput = filtered,
                livePreview = updatedLive,
                activeMomentPeakNumber = null,
                activeMomentTimestampSec = null,
                activePreviewTitle = null,
                errorText = null
            )
        }
    }

    fun nudgeStartSec(deltaSec: Int) {
        val currentStart = _uiState.value.startSecInput.toDoubleOrNull() ?: 0.0
        val currentEnd = _uiState.value.endSecInput.toDoubleOrNull() ?: (currentStart + 30.0)
        val maxStart = (currentEnd - 1.0).coerceAtLeast(0.0)
        val next = (currentStart + deltaSec).coerceIn(0.0, maxStart)
        _uiState.update { current ->
            val updatedLive = if (current.livePreview.isActive) {
                current.livePreview.copy(startSec = next)
            } else {
                current.livePreview
            }
            current.copy(
                startSecInput = formatSecClean(next),
                livePreview = updatedLive,
                activeMomentPeakNumber = null,
                activeMomentTimestampSec = null,
                activePreviewTitle = null,
                errorText = null
            )
        }
    }

    fun nudgeEndSec(deltaSec: Int) {
        val currentStart = _uiState.value.startSecInput.toDoubleOrNull() ?: 0.0
        val currentEnd = _uiState.value.endSecInput.toDoubleOrNull() ?: (currentStart + 30.0)
        val next = max(currentStart + 1.0, currentEnd + deltaSec)
        _uiState.update { current ->
            val updatedLive = if (current.livePreview.isActive) {
                current.livePreview.copy(endSec = next)
            } else {
                current.livePreview
            }
            current.copy(
                endSecInput = formatSecClean(next),
                livePreview = updatedLive,
                activeMomentPeakNumber = null,
                activeMomentTimestampSec = null,
                activePreviewTitle = null,
                errorText = null
            )
        }
    }

    fun createClip() {
        val state = _uiState.value
        if (state.isForegroundBusy || state.isStudioJobActive) return

        val app = getApplication<Application>()
        val vodLink = resolveVodLinkOrId(state)
        if (vodLink.isBlank()) {
            _uiState.update { it.copy(errorText = app.getString(R.string.error_no_vod)) }
            return
        }

        val startSec = parseDoubleField(state.startSecInput, app.getString(R.string.label_start_sec)) ?: return
        val endSec = parseDoubleField(state.endSecInput, app.getString(R.string.label_end_sec)) ?: return
        if (endSec <= startSec) {
            _uiState.update { it.copy(errorText = app.getString(R.string.error_end_after_start)) }
            return
        }

        val parsedVodId = try {
            ChatFetcher.parseVodId(vodLink)
        } catch (t: Throwable) {
            setError(t)
            return
        }

        // Release/stop live preview ExoPlayer cleanly before starting download & export
        stopLivePreview()

        val resolvedQuality = state.selectedQuality ?: state.qualities.firstOrNull()
        val preferredParam = resolvedQuality?.preferredQualityParam()?.takeIf { it.isNotBlank() }
        val vodTitle = state.vodInfo?.title?.ifBlank { "VOD $parsedVodId" } ?: "VOD $parsedVodId"
        val channelName = state.vodInfo?.channelName.orEmpty()
        val thumbUrl = state.vodInfo?.thumbnailUrl.orEmpty()
        val clipLabel = if (state.activeMomentPeakNumber != null && state.activeMomentTimestampSec != null) {
            "Peak #${state.activeMomentPeakNumber} · ${SpikeDetector.hms(state.activeMomentTimestampSec.toDouble())}"
        } else {
            "Custom · ${SpikeDetector.hms(startSec)}"
        }

        val job = ClipQueueJob(
            jobId = UUID.randomUUID().toString().replace("-", "").take(12),
            vodId = parsedVodId,
            vodTitle = vodTitle,
            channelName = channelName,
            thumbnailUrl = thumbUrl,
            clipLabel = clipLabel,
            startSec = startSec,
            endSec = endSec,
            aspect = state.aspectMode,
            qualityPreferred = preferredParam,
            qualityGroupId = resolvedQuality?.groupId?.takeIf { it.isNotBlank() },
            qualityResolution = resolvedQuality?.resolution.orEmpty(),
            qualityName = resolvedQuality?.name ?: app.getString(R.string.quality_auto),
            status = ClipJobStatus.QUEUED,
            progressText = app.getString(R.string.status_queued),
            progressFraction = null,
            loadIntoStudioOnComplete = true
        )

        pillAutoHideJob?.cancel()
        _uiState.update { current ->
            val filteredQueue = current.queueJobs.filterNot { existing ->
                existing.status == ClipJobStatus.FAILED && isSameJobKey(existing, job)
            }
            current.copy(
                exportedClip = null,
                previewingUnsavedId = null,
                previewingSavedClip = null,
                livePreview = LivePreviewState(),
                activePreviewTitle = null,
                errorText = null,
                queueJobs = filteredQueue + job
            )
        }
        jobChannel.trySend(job)
    }

    fun saveToGallery() {
        val state = _uiState.value
        if (state.isForegroundBusy) return

        val app = getApplication<Application>()
        val clip = state.exportedClip
        if (clip == null || !clip.file.exists()) {
            _uiState.update { it.copy(errorText = app.getString(R.string.error_no_exported_clip)) }
            return
        }

        val unsavedId = state.previewingUnsavedId
        val unsavedMeta = unsavedId?.let { id -> state.unsavedClips.firstOrNull { it.jobId == id } }
        val fallbackVodId = unsavedMeta?.vodId ?: state.vodInfo?.vodId ?: state.cachedSegment?.vodId.orEmpty()
        val fallbackTitle = unsavedMeta?.vodTitle
            ?: state.vodInfo?.title?.ifBlank { "VOD $fallbackVodId" }
            ?: if (fallbackVodId.isNotBlank()) "VOD $fallbackVodId" else "Twitch Clip"
        val fallbackChannel = unsavedMeta?.channelName ?: state.vodInfo?.channelName.orEmpty()
        val fallbackThumb = unsavedMeta?.thumbnailUrl ?: state.vodInfo?.thumbnailUrl.orEmpty()
        val fallbackPeakLabel = unsavedMeta?.clipLabel
            ?: state.activePreviewTitle
            ?: if (state.activeMomentPeakNumber != null && state.activeMomentTimestampSec != null) {
                "Peak #${state.activeMomentPeakNumber} · ${SpikeDetector.hms(state.activeMomentTimestampSec.toDouble())}"
            } else {
                "Clip"
            }
        val fallbackQuality = unsavedMeta?.qualityName
            ?: state.selectedQuality?.name
            ?: state.cachedSegment?.qualityName.orEmpty()

        pillAutoHideJob?.cancel()
        _uiState.update {
            it.copy(
                isSavingToGallery = true,
                errorText = null,
                statusPill = StatusPillState.Running(
                    text = app.getString(R.string.status_saving),
                    progress = null,
                    cancellable = false
                )
            )
        }

        viewModelScope.launch {
            try {
                val (savedEntry, updatedSaved, updatedUnsaved) = withContext(Dispatchers.IO) {
                    val mediaUri = MediaGalleryHelper.copyClipToMovies(app, clip.file)
                    val entry = SavedClipEntry(
                        id = unsavedId ?: UUID.randomUUID().toString().replace("-", "").take(12),
                        vodId = fallbackVodId,
                        vodTitle = fallbackTitle,
                        channelName = fallbackChannel,
                        thumbnailUrl = fallbackThumb,
                        peakLabel = fallbackPeakLabel,
                        aspect = clip.aspect,
                        qualityName = fallbackQuality,
                        width = clip.width,
                        height = clip.height,
                        durationMs = clip.durationMs,
                        sizeBytes = clip.sizeBytes,
                        savedAt = System.currentTimeMillis(),
                        mediaStoreUri = mediaUri.toString(),
                        reencodedFallback = unsavedMeta?.reencodedFallback == true,
                        exportPath = unsavedMeta?.exportPath?.ifBlank { clip.exportPath } ?: clip.exportPath
                    )
                    val savedList = savedStore.addEntry(entry)
                    val unsavedList = if (unsavedId != null) {
                        unsavedStore.removeEntry(unsavedId, deleteFile = true)
                    } else {
                        null
                    }
                    Triple(entry, savedList, unsavedList)
                }

                _uiState.update { current ->
                    current.copy(
                        savedClips = updatedSaved,
                        unsavedClips = updatedUnsaved ?: current.unsavedClips,
                        exportedClip = null,
                        previewingUnsavedId = null,
                        previewingSavedClip = savedEntry,
                        activePreviewTitle = savedEntry.peakLabel,
                        exportVersion = current.exportVersion + 1L
                    )
                }
                showCompletedPill(app.getString(R.string.status_saved_gallery))
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                setError(t)
                _uiState.update { it.copy(statusPill = StatusPillState.Hidden) }
            } finally {
                _uiState.update { it.copy(isSavingToGallery = false) }
            }
        }
    }

    fun previewUnsavedClip(entry: UnsavedClipEntry) {
        val file = File(entry.filePath)
        if (!file.exists()) {
            deleteUnsavedClip(entry.jobId)
            return
        }
        stopLivePreview()
        _uiState.update { current ->
            current.copy(
                exportedClip = ExportedClip(
                    file = file,
                    aspect = entry.aspect,
                    width = entry.width,
                    height = entry.height,
                    durationMs = entry.durationMs,
                    sizeBytes = entry.sizeBytes,
                    exportPath = entry.exportPath
                ),
                aspectMode = entry.aspect,
                activePreviewTitle = entry.clipLabel,
                previewingUnsavedId = entry.jobId,
                previewingSavedClip = null,
                livePreview = LivePreviewState(),
                activeMomentPeakNumber = null,
                activeMomentTimestampSec = null,
                exportVersion = current.exportVersion + 1L,
                activeTab = AppTab.VIDEO,
                errorText = null
            )
        }
    }

    fun previewSavedClip(entry: SavedClipEntry) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val readable = withContext(Dispatchers.IO) {
                MediaGalleryHelper.isMediaUriReadable(app, entry.mediaStoreUri)
            }
            if (!readable) {
                val updatedSaved = withContext(Dispatchers.IO) { savedStore.removeEntry(entry.id) }
                _uiState.update { current ->
                    val cleared = current.previewingSavedClip?.id == entry.id
                    current.copy(
                        savedClips = updatedSaved,
                        previewingSavedClip = if (cleared) null else current.previewingSavedClip,
                        errorText = app.getString(R.string.error_saved_clip_missing)
                    )
                }
                return@launch
            }

            stopLivePreview()
            _uiState.update { current ->
                current.copy(
                    exportedClip = null,
                    previewingUnsavedId = null,
                    previewingSavedClip = entry,
                    livePreview = LivePreviewState(),
                    aspectMode = entry.aspect,
                    activePreviewTitle = entry.peakLabel,
                    activeMomentPeakNumber = null,
                    activeMomentTimestampSec = null,
                    exportVersion = current.exportVersion + 1L,
                    activeTab = AppTab.VIDEO,
                    errorText = null
                )
            }
        }
    }

    fun saveUnsavedClip(jobId: String) {
        val state = _uiState.value
        if (state.isForegroundBusy) return
        val entry = state.unsavedClips.firstOrNull { it.jobId == jobId } ?: return
        val file = File(entry.filePath)
        if (!file.exists()) {
            deleteUnsavedClip(jobId)
            return
        }

        val app = getApplication<Application>()
        pillAutoHideJob?.cancel()
        _uiState.update {
            it.copy(
                isSavingToGallery = true,
                errorText = null,
                statusPill = StatusPillState.Running(
                    text = app.getString(R.string.status_saving),
                    progress = null,
                    cancellable = false
                )
            )
        }

        viewModelScope.launch {
            try {
                val (savedEntry, updatedSaved, updatedUnsaved) = withContext(Dispatchers.IO) {
                    val mediaUri = MediaGalleryHelper.copyClipToMovies(app, file)
                    val sEntry = SavedClipEntry(
                        id = entry.jobId,
                        vodId = entry.vodId,
                        vodTitle = entry.vodTitle,
                        channelName = entry.channelName,
                        thumbnailUrl = entry.thumbnailUrl,
                        peakLabel = entry.clipLabel,
                        aspect = entry.aspect,
                        qualityName = entry.qualityName,
                        width = entry.width,
                        height = entry.height,
                        durationMs = entry.durationMs,
                        sizeBytes = entry.sizeBytes,
                        savedAt = System.currentTimeMillis(),
                        mediaStoreUri = mediaUri.toString(),
                        reencodedFallback = entry.reencodedFallback,
                        exportPath = entry.exportPath
                    )
                    val savedList = savedStore.addEntry(sEntry)
                    val unsavedList = unsavedStore.removeEntry(jobId, deleteFile = true)
                    Triple(sEntry, savedList, unsavedList)
                }
                _uiState.update { current ->
                    val wasPreviewingThis = current.previewingUnsavedId == jobId
                    current.copy(
                        savedClips = updatedSaved,
                        unsavedClips = updatedUnsaved,
                        exportedClip = if (wasPreviewingThis) null else current.exportedClip,
                        previewingUnsavedId = if (wasPreviewingThis) null else current.previewingUnsavedId,
                        previewingSavedClip = if (wasPreviewingThis) savedEntry else current.previewingSavedClip,
                        exportVersion = if (wasPreviewingThis) current.exportVersion + 1L else current.exportVersion
                    )
                }
                showCompletedPill(app.getString(R.string.status_saved_gallery))
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                setError(t)
                _uiState.update { it.copy(statusPill = StatusPillState.Hidden) }
            } finally {
                _uiState.update { it.copy(isSavingToGallery = false) }
            }
        }
    }

    fun saveAllUnsavedClips(vodIdFilter: String? = null) {
        val state = _uiState.value
        if (state.isForegroundBusy) return
        val targets = if (vodIdFilter != null) {
            state.unsavedClips.filter { it.vodId == vodIdFilter }
        } else {
            state.unsavedClips
        }
        if (targets.isEmpty()) return

        val app = getApplication<Application>()
        pillAutoHideJob?.cancel()
        _uiState.update {
            it.copy(
                isSavingToGallery = true,
                errorText = null,
                statusPill = StatusPillState.Running(
                    text = app.getString(R.string.status_saving),
                    progress = null,
                    cancellable = false
                )
            )
        }

        viewModelScope.launch {
            try {
                val targetIds = targets.map { it.jobId }.toSet()
                val (newSavedList, updatedSaved, updatedUnsaved) = withContext(Dispatchers.IO) {
                    val created = ArrayList<SavedClipEntry>(targets.size)
                    targets.forEach { entry ->
                        val f = File(entry.filePath)
                        if (f.exists()) {
                            val mediaUri = MediaGalleryHelper.copyClipToMovies(app, f)
                            created.add(
                                SavedClipEntry(
                                    id = entry.jobId,
                                    vodId = entry.vodId,
                                    vodTitle = entry.vodTitle,
                                    channelName = entry.channelName,
                                    thumbnailUrl = entry.thumbnailUrl,
                                    peakLabel = entry.clipLabel,
                                    aspect = entry.aspect,
                                    qualityName = entry.qualityName,
                                    width = entry.width,
                                    height = entry.height,
                                    durationMs = entry.durationMs,
                                    sizeBytes = entry.sizeBytes,
                                    savedAt = System.currentTimeMillis(),
                                    mediaStoreUri = mediaUri.toString(),
                                    reencodedFallback = entry.reencodedFallback,
                                    exportPath = entry.exportPath
                                )
                            )
                        }
                    }
                    val savedList = savedStore.addEntries(created)
                    val unsavedList = unsavedStore.removeAll(targetIds, deleteFiles = true)
                    Triple(created, savedList, unsavedList)
                }
                _uiState.update { current ->
                    val clearedPreview = current.previewingUnsavedId in targetIds
                    val replacementSaved = if (clearedPreview) {
                        newSavedList.firstOrNull { it.id == current.previewingUnsavedId }
                    } else {
                        current.previewingSavedClip
                    }
                    current.copy(
                        savedClips = updatedSaved,
                        unsavedClips = updatedUnsaved,
                        exportedClip = if (clearedPreview) null else current.exportedClip,
                        previewingUnsavedId = if (clearedPreview) null else current.previewingUnsavedId,
                        previewingSavedClip = replacementSaved,
                        exportVersion = if (clearedPreview) current.exportVersion + 1L else current.exportVersion
                    )
                }
                showCompletedPill(app.getString(R.string.status_saved_gallery))
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                setError(t)
                _uiState.update { it.copy(statusPill = StatusPillState.Hidden) }
            } finally {
                _uiState.update { it.copy(isSavingToGallery = false) }
            }
        }
    }

    fun deleteUnsavedClip(jobId: String) {
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) {
                unsavedStore.removeEntry(jobId, deleteFile = true)
            }
            _uiState.update { current ->
                val clearedPreview = current.previewingUnsavedId == jobId
                current.copy(
                    unsavedClips = updated,
                    exportedClip = if (clearedPreview) null else current.exportedClip,
                    previewingUnsavedId = if (clearedPreview) null else current.previewingUnsavedId
                )
            }
        }
    }

    fun removeSavedClip(id: String) {
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) {
                savedStore.removeEntry(id)
            }
            _uiState.update { current ->
                val clearedPreview = current.previewingSavedClip?.id == id
                current.copy(
                    savedClips = updated,
                    previewingSavedClip = if (clearedPreview) null else current.previewingSavedClip
                )
            }
        }
    }

    fun loadHistoryEntry(entry: VodHistoryEntry) {
        viewModelScope.launch {
            loadHistoryEntryInternal(entry, switchToChat = true)
        }
    }

    private suspend fun loadHistoryEntryInternal(entry: VodHistoryEntry, switchToChat: Boolean) {
        val params = _uiState.value.tuneParams
        val savedRange = TimeframeRange(startSec = entry.rangeStartSec, endSec = entry.rangeEndSec)
        val loaded = withContext(Dispatchers.IO) {
            val chat = historyStore.loadChatData(entry) ?: return@withContext null
            val vodLenSec = entry.lengthSeconds.toInt().takeIf { it > 0 }
                ?: chat.videoLength.toInt().takeIf { it > 0 }
            val effectiveRange = sanitizeRangeForLength(savedRange, vodLenSec)
            val suggested = SpikeDetector.suggestBucket(
                chat = chat,
                rangeStartSec = effectiveRange.startSec,
                rangeEndSec = effectiveRange.endSec
            )
            val effectiveBucket = if (params.autoBucket) suggested else params.bucket
            val rawAnalysis = SpikeDetector.findPeaks(
                chat = chat,
                bucket = effectiveBucket,
                top = params.top,
                before = params.before,
                after = params.after,
                gap = params.gap,
                smartFilter = params.smartFilter,
                maxGap = params.maxGap,
                rangeStartSec = effectiveRange.startSec,
                rangeEndSec = effectiveRange.endSec,
                clampToRange = params.clampToTimeframe
            )
            val clampEnd = if (params.clampToTimeframe) effectiveRange.endSec ?: vodLenSec else null
            val peaksAnalysis = extendAnalysisForWindow(rawAnalysis, effectiveBucket, clampEnd)
            val thumb = _uiState.value.vodThumbnails[entry.thumbnailUrl]
                ?: MediaGalleryHelper.decodeThumbnail(entry.thumbnailUrl)
            Quint(chat, effectiveRange, peaksAnalysis, suggested, thumb)
        } ?: return

        val (chat, resolvedRange, peaksAnalysis, suggestedBucket, thumb) = loaded
        val firstPeak = peaksAnalysis.peaks.firstOrNull()
        val restoredVodInfo = entry.vodId?.let { vid ->
            VodInfo(
                vodId = vid,
                title = entry.title,
                channelName = entry.channelName,
                thumbnailUrl = entry.thumbnailUrl,
                lengthSeconds = entry.lengthSeconds
            )
        }
        val sameVod = entry.vodId != null && qualitiesVodId == entry.vodId
        val fallbackStart = resolvedRange.startSec ?: 0
        val fallbackEnd = resolvedRange.endSec?.let { minOf(it, fallbackStart + 30) } ?: (fallbackStart + 30)

        _uiState.update { current ->
            val nextThumbs = if (thumb != null && entry.thumbnailUrl.isNotBlank()) {
                current.vodThumbnails + (entry.thumbnailUrl to thumb)
            } else {
                current.vodThumbnails
            }
            val keepExistingInput = !switchToChat && (hasUserEditedVodInput || current.vodInput.isNotBlank())
            current.copy(
                activeTab = if (switchToChat) AppTab.CHAT else current.activeTab,
                vodInput = if (keepExistingInput) current.vodInput else entry.vodId.orEmpty(),
                vodInfo = restoredVodInfo,
                vodThumbnail = thumb,
                vodThumbnails = nextThumbs,
                importedFileName = entry.importedFileName,
                chatData = chat,
                analysis = peaksAnalysis,
                timeframe = resolvedRange,
                suggestedBucketSec = suggestedBucket,
                selectedPeakIndex = if (peaksAnalysis.peaks.isNotEmpty()) 0 else null,
                searchQuery = "",
                activeSearchQuery = null,
                searchResults = emptyList(),
                searchSortMode = SearchSortMode.RANK,
                selectedSearchIndex = null,
                isMultiSelectMode = false,
                selectedPeakIndices = emptySet(),
                activeMomentPeakNumber = if (firstPeak != null) 1 else null,
                activeMomentTimestampSec = firstPeak?.t,
                startSecInput = firstPeak?.start?.toString() ?: fallbackStart.toString(),
                endSecInput = firstPeak?.end?.toString() ?: fallbackEnd.toString(),
                qualities = if (sameVod) current.qualities else emptyList(),
                selectedQuality = if (sameVod) current.selectedQuality else null,
                errorText = null
            )
        }
        if (entry.vodId != null && !sameVod) {
            loadQualitiesInBackground(entry.vodId)
        }
    }

    fun deleteHistoryEntry(id: String) {
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) {
                historyStore.deleteEntry(id)
            }
            _uiState.update { it.copy(historyEntries = updated) }
        }
    }

    fun shareStudioClip(context: Context, onReady: (Intent) -> Unit) {
        val state = _uiState.value
        val clip = state.exportedClip
        if (clip != null && clip.file.exists()) {
            onReady(MediaGalleryHelper.buildShareIntentForFile(context, clip.file))
            return
        }
        val saved = state.previewingSavedClip
        if (saved != null) {
            shareSavedClip(context, saved, onReady)
            return
        }
        showError(context.getString(R.string.error_no_exported_clip))
    }

    fun buildShareIntentForUnsaved(context: Context, entry: UnsavedClipEntry): Intent? {
        val file = File(entry.filePath)
        if (!file.exists()) {
            deleteUnsavedClip(entry.jobId)
            return null
        }
        return MediaGalleryHelper.buildShareIntentForFile(context, file)
    }

    fun shareSavedClip(context: Context, entry: SavedClipEntry, onReady: (Intent) -> Unit) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val readable = withContext(Dispatchers.IO) {
                MediaGalleryHelper.isMediaUriReadable(app, entry.mediaStoreUri)
            }
            if (!readable) {
                val updated = withContext(Dispatchers.IO) { savedStore.removeEntry(entry.id) }
                _uiState.update { current ->
                    val cleared = current.previewingSavedClip?.id == entry.id
                    current.copy(
                        savedClips = updated,
                        previewingSavedClip = if (cleared) null else current.previewingSavedClip,
                        errorText = app.getString(R.string.error_saved_clip_missing)
                    )
                }
                return@launch
            }
            val intent = MediaGalleryHelper.buildShareIntentForUri(context, entry.mediaStoreUri)
            if (intent != null) {
                onReady(intent)
            }
        }
    }

    fun cancelActiveTask() {
        val state = _uiState.value
        val app = getApplication<Application>()
        if (state.isFetchingChat || state.isDownloadingSegment || state.isExportingClip) {
            cancelFlag.set(true)
            _uiState.update {
                it.copy(
                    statusPill = StatusPillState.Running(
                        text = app.getString(R.string.status_cancelling),
                        progress = null,
                        cancellable = false
                    )
                )
            }
            return
        }
        val activeBatch = state.queueJobs.firstOrNull {
            it.status == ClipJobStatus.DOWNLOADING || it.status == ClipJobStatus.CUTTING
        }
        if (activeBatch != null) {
            cancelOrDismissBatchJob(activeBatch.jobId)
        }
    }

    override fun onCleared() {
        cancelFlag.set(true)
        livePreviewJob?.cancel()
        jobCancelFlags.values.forEach { it.set(true) }
        jobChannel.close()
        pillAutoHideJob?.cancel()
        super.onCleared()
    }

    private fun showCompletedPill(text: String) {
        pillAutoHideJob?.cancel()
        _uiState.update { it.copy(statusPill = StatusPillState.Completed(text)) }
        pillAutoHideJob = viewModelScope.launch {
            delay(3000L)
            _uiState.update { current ->
                if (current.statusPill is StatusPillState.Completed) {
                    current.copy(statusPill = StatusPillState.Hidden)
                } else {
                    current
                }
            }
        }
    }

    private fun loadQualitiesInBackground(vodLinkOrId: String) {
        val parsedId = runCatching { ChatFetcher.parseVodId(vodLinkOrId) }.getOrNull() ?: return
        _uiState.update { it.copy(isLoadingQualities = true) }
        viewModelScope.launch {
            try {
                val list = withContext(Dispatchers.IO) { VodDownloader.fetchQualities(parsedId) }
                qualitiesVodId = parsedId
                _uiState.update { current ->
                    val keptSelection = current.selectedQuality?.let { prev ->
                        list.firstOrNull {
                            it.groupId == prev.groupId && it.name == prev.name && it.resolution == prev.resolution
                        } ?: list.firstOrNull { it.groupId == prev.groupId || it.name == prev.name }
                    }
                    current.copy(
                        qualities = list,
                        selectedQuality = keptSelection ?: list.firstOrNull(),
                        isLoadingQualities = false
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                _uiState.update { it.copy(isLoadingQualities = false) }
            }
        }
    }

    private fun preloadThumbnailIfNeeded(url: String) {
        if (url.isBlank() || _uiState.value.vodThumbnails.containsKey(url)) return
        viewModelScope.launch(Dispatchers.IO) {
            val bmp: Bitmap = MediaGalleryHelper.decodeThumbnail(url) ?: return@launch
            _uiState.update { current ->
                current.copy(vodThumbnails = current.vodThumbnails + (url to bmp))
            }
        }
    }

    private fun resolveVodLinkOrId(state: ClipFinderUiState): String {
        return state.vodInput.trim().ifBlank { state.vodInfo?.vodId.orEmpty() }
    }

    private fun setError(t: Throwable) {
        val app = getApplication<Application>()
        val msg = t.message?.takeIf { it.isNotBlank() }
            ?: t::class.simpleName
            ?: app.getString(R.string.error_generic)
        _uiState.update { it.copy(errorText = msg) }
    }

    private fun parseIntParam(raw: String, label: String, min: Int): Int? {
        val app = getApplication<Application>()
        val parsed = raw.trim().toIntOrNull()
        if (parsed == null) {
            _uiState.update { it.copy(errorText = app.getString(R.string.error_invalid_int, label)) }
            return null
        }
        if (parsed < min) {
            val resId = if (min == 1) R.string.error_positive_required else R.string.error_non_negative_required
            _uiState.update { it.copy(errorText = app.getString(resId, label)) }
            return null
        }
        return parsed
    }

    private fun parseDoubleField(raw: String, label: String): Double? {
        val app = getApplication<Application>()
        val parsed = raw.trim().toDoubleOrNull()
        if (parsed == null || parsed.isNaN() || parsed.isInfinite()) {
            _uiState.update { it.copy(errorText = app.getString(R.string.error_invalid_number, label)) }
            return null
        }
        if (parsed < 0.0) {
            _uiState.update { it.copy(errorText = app.getString(R.string.error_non_negative_required, label)) }
            return null
        }
        return parsed
    }

    private fun filterDecimalInput(raw: String): String {
        var seenDot = false
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            if (ch.isDigit()) sb.append(ch)
            else if (ch == '.' && !seenDot) {
                seenDot = true
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun formatSecClean(sec: Double): String {
        return if (sec % 1.0 == 0.0) sec.toLong().toString() else String.format(Locale.US, "%.1f", sec)
    }

    private fun formatCompactCount(count: Int): String {
        return if (count >= 1000) String.format(Locale.US, "%.1fk", count / 1000.0) else count.toString()
    }

    private fun sanitizeRangeForLength(range: TimeframeRange, lengthSec: Int?): TimeframeRange {
        if (!range.isActive || lengthSec == null || lengthSec <= 0) return range
        val start = range.startSec?.takeIf { it > 0 }
        var end = range.endSec?.takeIf { it < lengthSec }
        if (start != null && start >= lengthSec - MIN_TIMEFRAME_SEC) {
            return TimeframeRange()
        }
        if (end != null && end < MIN_TIMEFRAME_SEC) {
            end = null
        }
        if (start != null && end != null && end - start < MIN_TIMEFRAME_SEC) {
            end = null
        }
        return TimeframeRange(startSec = start, endSec = end)
    }

    private fun extendPeaksForWindow(
        peaks: List<Peak>,
        bucketSec: Int,
        clampEndSec: Int? = null
    ): List<Peak> {
        val extraEnd = (bucketSec - 10).coerceAtLeast(0)
        if (extraEnd <= 0 || peaks.isEmpty()) return peaks
        return peaks.map { p ->
            val rawEnd = p.end + extraEnd
            val boundedEnd = if (clampEndSec != null && clampEndSec > p.start) {
                rawEnd.coerceAtMost(clampEndSec)
            } else {
                rawEnd
            }
            Peak(
                t = p.t,
                msgs = p.msgs,
                score = p.score,
                start = p.start,
                end = boundedEnd,
                tag = p.tag,
                topWords = p.topWords
            )
        }
    }

    private fun extendAnalysisForWindow(
        analysis: Analysis,
        bucketSec: Int,
        clampEndSec: Int? = null
    ): Analysis {
        val extended = extendPeaksForWindow(analysis.peaks, bucketSec, clampEndSec)
        return if (extended === analysis.peaks) {
            analysis
        } else {
            Analysis(
                messageCount = analysis.messageCount,
                lengthSeconds = analysis.lengthSeconds,
                counts = analysis.counts,
                peaks = extended,
                totalMessageCount = analysis.totalMessageCount,
                rangeStartSec = analysis.rangeStartSec,
                rangeEndSec = analysis.rangeEndSec
            )
        }
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
    private data class Quint<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E)
    private data class Sextet<A, B, C, D, E, F>(val a: A, val b: B, val c: C, val d: D, val e: E, val f: F)

    companion object {
        private const val TAG = "ClipFinderViewModel"
        private const val PREFS_NAME = "clipfinder_prefs"
        private const val KEY_DARK_THEME = "is_dark_theme"
        private const val KEY_EFFECTS_LEVEL = "effects_level"
        private const val KEY_HISTORY_LIMIT = "history_limit"
        private const val KEY_BUCKET_SEC = "bucket_sec"
        private const val KEY_AUTO_BUCKET = "auto_bucket"
        private const val KEY_SMART_FILTER = "smart_filter"
        private const val KEY_MAX_GAP = "max_gap"
        private const val KEY_FAST_LANDSCAPE_EXPORT = "fast_landscape_export"
        private const val KEY_CLAMP_TO_TIMEFRAME = "clamp_to_timeframe"
        private const val KEY_FETCH_ONLY_TIMEFRAME = "fetch_only_timeframe"
        private const val DEFAULT_HISTORY_LIMIT = 10
        private const val MIN_TIMEFRAME_SEC = 10
    }
}
