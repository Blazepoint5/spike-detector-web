package com.example

import android.graphics.Bitmap
import java.util.Locale

enum class AppTab {
    CHAT,
    VIDEO,
    CLIPS
}

enum class ClipsSubTab {
    QUEUE_UNSAVED,
    SAVED,
    VOD_HISTORY
}

enum class SearchSortMode {
    RANK,
    TIME
}

enum class ClipJobStatus {
    QUEUED,
    DOWNLOADING,
    CUTTING,
    FAILED
}

enum class EffectsLevel(val prefValue: String) {
    RICH("rich"),
    BALANCED("balanced"),
    LITE("lite");

    companion object {
        fun fromPref(raw: String?): EffectsLevel {
            return entries.firstOrNull { it.prefValue == raw } ?: RICH
        }
    }
}

data class ClipQueueJob(
    val jobId: String,
    val vodId: String,
    val vodTitle: String,
    val channelName: String,
    val thumbnailUrl: String,
    val clipLabel: String,
    val startSec: Double,
    val endSec: Double,
    val aspect: AspectMode,
    val qualityPreferred: String? = null,
    val qualityGroupId: String? = null,
    val qualityResolution: String = "",
    val qualityName: String,
    val status: ClipJobStatus = ClipJobStatus.QUEUED,
    val progressText: String = "Queued",
    val progressFraction: Float? = null,
    val errorMessage: String? = null,
    val segmentDiagnostics: String? = null,
    val exportErrorCode: String? = null,
    val exportErrorCause: String? = null,
    val exportPath: String? = null,
    val loadIntoStudioOnComplete: Boolean = false
)

data class BatchClipTarget(
    val peakIndex: Int,
    val rank: Int,
    val peakTimestampSec: Int,
    val startSec: Double,
    val endSec: Double
)

data class TimeframeRange(
    val startSec: Int? = null,
    val endSec: Int? = null
) {
    val isActive: Boolean
        get() = startSec != null || endSec != null

    fun isBoundedInside(chatData: ChatData?): Boolean {
        if (chatData == null) return false
        val fetchedStart = chatData.fetchedStartSec
        val fetchedEnd = chatData.fetchedEndSec
        if (fetchedStart == null && fetchedEnd == null) return true
        val reqStart = (startSec ?: 0).toDouble()
        val reqEnd = endSec?.toDouble()
        if (fetchedStart != null && reqStart < fetchedStart - 1.0) return false
        if (fetchedEnd != null && (reqEnd == null || reqEnd > fetchedEnd + 1.0)) return false
        return true
    }
}

data class TuneParams(
    val top: Int = 10,
    val bucket: Int = 10,
    val autoBucket: Boolean = true,
    val gap: Int = 90,
    val before: Int = 20,
    val after: Int = 10,
    val smartFilter: Boolean = true,
    val maxGap: Int = 0,
    val clampToTimeframe: Boolean = true,
    val fetchOnlyTimeframe: Boolean = true
)

data class LivePreviewState(
    val vodId: String = "",
    val streamUrl: String? = null,
    val qualityLabel: String = "",
    val startSec: Double = 0.0,
    val endSec: Double = 30.0,
    val isLoading: Boolean = false,
    val version: Long = 0L
) {
    val isActive: Boolean
        get() = !streamUrl.isNullOrBlank()
}

sealed interface StatusPillState {
    data object Hidden : StatusPillState
    data class Running(
        val text: String,
        val progress: Float? = null,
        val cancellable: Boolean = true
    ) : StatusPillState
    data class Completed(val text: String) : StatusPillState
}

data class ClipFinderUiState(
    val isDarkTheme: Boolean = false,
    val effectsLevel: EffectsLevel = EffectsLevel.RICH,
    val activeTab: AppTab = AppTab.CHAT,
    val clipsSubTab: ClipsSubTab = ClipsSubTab.QUEUE_UNSAVED,
    val vodInput: String = "",
    val vodInfo: VodInfo? = null,
    val vodThumbnail: Bitmap? = null,
    val importedFileName: String? = null,
    val chatData: ChatData? = null,
    val analysis: Analysis? = null,
    val selectedPeakIndex: Int? = null,
    val searchQuery: String = "",
    val activeSearchQuery: String? = null,
    val searchResults: List<Peak> = emptyList(),
    val searchSortMode: SearchSortMode = SearchSortMode.RANK,
    val selectedSearchIndex: Int? = null,
    val isMultiSelectMode: Boolean = false,
    val selectedPeakIndices: Set<Int> = emptySet(),
    val tuneParams: TuneParams = TuneParams(),
    val timeframe: TimeframeRange = TimeframeRange(),
    val chartZoomToTimeframe: Boolean = true,
    val suggestedBucketSec: Int? = null,
    val historyLimit: Int = 10,
    val fastLandscapeExport: Boolean = true,
    val showTuneSheet: Boolean = false,
    val showTimeframeSheet: Boolean = false,
    val isLoadingVodDuration: Boolean = false,
    val showQualitySheet: Boolean = false,
    val showBatchSheet: Boolean = false,
    // Studio Video tab state
    val activeMomentPeakNumber: Int? = null,
    val activeMomentTimestampSec: Int? = null,
    val activePreviewTitle: String? = null,
    val previewingUnsavedId: String? = null,
    val previewingSavedClip: SavedClipEntry? = null,
    val livePreview: LivePreviewState = LivePreviewState(),
    val startSecInput: String = "0",
    val endSecInput: String = "30",
    val aspectMode: AspectMode = AspectMode.LANDSCAPE,
    val qualities: List<VodQuality> = emptyList(),
    val selectedQuality: VodQuality? = null,
    val isLoadingQualities: Boolean = false,
    val cachedSegment: DownloadedSegment? = null,
    val cachedSegmentQuality: VodQuality? = null,
    val exportedClip: ExportedClip? = null,
    val exportVersion: Long = 0L,
    // Clips & History state
    val queueJobs: List<ClipQueueJob> = emptyList(),
    val unsavedClips: List<UnsavedClipEntry> = emptyList(),
    val savedClips: List<SavedClipEntry> = emptyList(),
    val historyEntries: List<VodHistoryEntry> = emptyList(),
    val vodThumbnails: Map<String, Bitmap> = emptyMap(),
    // Task & feedback state
    val isFetchingChat: Boolean = false,
    val isImportingJson: Boolean = false,
    val isDownloadingSegment: Boolean = false,
    val isExportingClip: Boolean = false,
    val isSavingToGallery: Boolean = false,
    val statusPill: StatusPillState = StatusPillState.Hidden,
    val errorText: String? = null
) {
    val isForegroundBusy: Boolean
        get() = isFetchingChat || isImportingJson || isDownloadingSegment || isExportingClip || isSavingToGallery

    val isStudioJobActive: Boolean
        get() = queueJobs.any { it.loadIntoStudioOnComplete && it.status != ClipJobStatus.FAILED }

    val isBusy: Boolean
        get() = isForegroundBusy

    val hasActiveQueueJobs: Boolean
        get() = queueJobs.any {
            it.status == ClipJobStatus.QUEUED ||
                it.status == ClipJobStatus.DOWNLOADING ||
                it.status == ClipJobStatus.CUTTING
        }

    val activeQueueProgress: Float?
        get() = queueJobs.firstOrNull {
            it.status == ClipJobStatus.DOWNLOADING || it.status == ClipJobStatus.CUTTING
        }?.progressFraction

    val clipsBadgeCount: Int
        get() = queueJobs.count { it.status != ClipJobStatus.FAILED } + unsavedClips.size

    val isSearchActive: Boolean
        get() = activeSearchQuery != null

    val hasSearchableMessages: Boolean
        get() = chatData?.messages?.isNotEmpty() == true

    val displayedSearchResults: List<Peak>
        get() = when (searchSortMode) {
            SearchSortMode.RANK -> searchResults
            SearchSortMode.TIME -> searchResults.sortedBy { it.t }
        }

    val displayedMoments: List<Peak>
        get() = if (isSearchActive) displayedSearchResults else analysis?.peaks.orEmpty()

    val knownVodLengthSeconds: Double?
        get() = vodInfo?.lengthSeconds?.takeIf { it > 0.0 }
            ?: analysis?.lengthSeconds?.takeIf { it > 0.0 }
            ?: chatData?.videoLength?.takeIf { it > 0.0 }

    val effectiveBucketSec: Int
        get() = if (tuneParams.autoBucket) (suggestedBucketSec ?: tuneParams.bucket) else tuneParams.bucket

    val keepScreenOn: Boolean
        get() = isFetchingChat || isDownloadingSegment || isExportingClip || hasActiveQueueJobs

    val isPartialChatFetch: Boolean
        get() = chatData?.fetchedStartSec != null || chatData?.fetchedEndSec != null
}

fun VodQuality.preferredQualityParam(): String {
    return groupId.ifEmpty { resolution.ifEmpty { name } }
}

fun estimateClipSizeMb(quality: VodQuality?, durationSec: Double): Double? {
    if (quality == null || quality.bandwidth <= 0 || durationSec <= 0.0) return null
    return (quality.bandwidth / 8.0) * durationSec / (1024.0 * 1024.0)
}

fun formatEstimatedMb(mb: Double?): String? {
    if (mb == null || mb <= 0.0) return null
    return if (mb >= 10.0) {
        String.format(Locale.US, "~%.0f MB", mb)
    } else {
        String.format(Locale.US, "~%.1f MB", mb)
    }
}

fun formatFileSizeMb(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}
