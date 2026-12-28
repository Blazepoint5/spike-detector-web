import { useEffect, useState } from 'react';
import {
  AlertTriangle,
  CalendarClock,
  ChevronDown,
  ChevronUp,
  ClipboardPaste,
  Download,
  FileJson,
  Filter,
  Layers,
  Loader2,
  RefreshCw,
  Search,
  SlidersHorizontal,
  Sparkles,
  X,
} from 'lucide-react';
import { findHighestScoringPeakIndex } from '../domain/chartMath.ts';
import { formatCompactCount, formatCompactDuration, formatScore, formatTimestamp } from '../domain/timeFormat.ts';
import {
  SEARCH_PRESET_CHIPS,
  isTimeframeActive,
  type Analysis,
  type ChatData,
  type Peak,
  type SearchSortMode,
  type TimeframeRange,
  type TuneParams,
  type VodInfo,
} from '../domain/types.ts';
import { buildThumbnailProxyUrl } from '../services/vodService.ts';
import { MetricRing } from './MetricRing.tsx';
import { PeakCard } from './PeakCard.tsx';
import { SpikeGraphCard } from './SpikeGraphCard.tsx';

export interface ChatTabProps {
  vodInput: string;
  onVodInputChange: (val: string) => void;
  onPasteVod: () => void;
  onAnalyze: () => void;
  onImportJson: () => void;
  isFetchingChat: boolean;
  isBusy: boolean;
  failedChunksCount: number;
  onRetryFailedChunks: () => void;
  timeframe: TimeframeRange;
  knownVodLengthSeconds: number | null;
  isPartialChatFetch: boolean;
  onOpenTimeframe: () => void;
  onClearTimeframe: () => void;
  vodInfo: VodInfo | null;
  importedFileName: string | null;
  chatData: ChatData | null;
  analysis: Analysis | null;
  tuneParams: TuneParams;
  effectiveBucketSec: number;
  onApplyInlineDetection: (next: TuneParams) => void;
  chartZoomToTimeframe: boolean;
  onToggleZoom: (zoomed: boolean) => void;
  selectedPeakIndex: number | null;
  onSelectPeak: (idx: number) => void;
  searchQuery: string;
  activeSearchQuery: string | null;
  searchSortMode: SearchSortMode;
  onSearchQueryChange: (q: string) => void;
  onRunSearch: (q?: string) => void;
  onClearSearch: () => void;
  onSearchSortChange: (mode: SearchSortMode) => void;
  displayedMoments: Peak[];
  isMultiSelectMode: boolean;
  selectedPeakIndices: Set<number>;
  onToggleMultiSelect: () => void;
  onToggleCheckPeak: (idx: number) => void;
  onSelectAllOrClear: () => void;
  onOpenBatchSheet: () => void;
  onPlayPeak: (idx: number) => void;
  onClipPeak: (idx: number) => void;
  onExportCsv: () => void;
  onExportJson: () => void;
  hasCachedChat: boolean;
  needsReanalyzeForTimeframe: boolean;
  onOpenSettings: () => void;
}

export function ChatAnalysisSection(props: ChatTabProps) {
  const {
    vodInput,
    onVodInputChange,
    onPasteVod,
    onAnalyze,
    onImportJson,
    isFetchingChat,
    isBusy,
    failedChunksCount,
    onRetryFailedChunks,
    timeframe,
    knownVodLengthSeconds,
    isPartialChatFetch,
    onOpenTimeframe,
    onClearTimeframe,
    vodInfo,
    importedFileName,
    chatData,
    analysis,
    tuneParams,
    effectiveBucketSec,
    onApplyInlineDetection,
    chartZoomToTimeframe,
    onToggleZoom,
    selectedPeakIndex,
    onSelectPeak,
    searchQuery,
    activeSearchQuery,
    onSearchQueryChange,
    onRunSearch,
    onClearSearch,
    displayedMoments,
    hasCachedChat,
    needsReanalyzeForTimeframe,
    onOpenSettings,
  } = props;

  const [showFiltersBar, setShowFiltersBar] = useState(false);
  const [showMoreTuning, setShowMoreTuning] = useState(false);
  const [draftSmart, setDraftSmart] = useState(tuneParams.smartFilter);
  const [draftTop, setDraftTop] = useState(String(tuneParams.top));
  const [draftAutoBucket, setDraftAutoBucket] = useState(tuneParams.autoBucket);
  const [draftBucket, setDraftBucket] = useState(String(tuneParams.bucket));
  const [draftGap, setDraftGap] = useState(String(tuneParams.gap));
  const [draftMaxGap, setDraftMaxGap] = useState(String(tuneParams.maxGap));
  const [draftClamp, setDraftClamp] = useState(tuneParams.clampToTimeframe);

  useEffect(() => {
    setDraftSmart(tuneParams.smartFilter);
    setDraftTop(String(tuneParams.top));
    setDraftAutoBucket(tuneParams.autoBucket);
    setDraftBucket(String(tuneParams.bucket));
    setDraftGap(String(tuneParams.gap));
    setDraftMaxGap(String(tuneParams.maxGap));
    setDraftClamp(tuneParams.clampToTimeframe);
  }, [tuneParams]);

  const toInt = (raw: string, fallback: number, min: number) => {
    const n = Number.parseInt(raw, 10);
    return Number.isFinite(n) ? Math.max(min, n) : fallback;
  };

  const inlineDirty =
    draftSmart !== tuneParams.smartFilter ||
    toInt(draftTop, tuneParams.top, 1) !== tuneParams.top ||
    draftAutoBucket !== tuneParams.autoBucket ||
    toInt(draftBucket, tuneParams.bucket, 1) !== tuneParams.bucket ||
    toInt(draftGap, tuneParams.gap, 0) !== tuneParams.gap ||
    toInt(draftMaxGap, tuneParams.maxGap, 0) !== tuneParams.maxGap ||
    draftClamp !== tuneParams.clampToTimeframe;

  const tfActive = isTimeframeActive(timeframe);
  const vodLenInt = knownVodLengthSeconds && knownVodLengthSeconds > 0 ? Math.floor(knownVodLengthSeconds) : null;

  const rangeSummary = !tfActive
    ? 'Full VOD'
    : (() => {
        const s = timeframe.startSec ?? 0;
        const e = timeframe.endSec ?? vodLenInt;
        const startStr = formatTimestamp(s);
        const endStr = e !== null ? formatTimestamp(e) : 'VOD end';
        const span = e !== null && e > s ? formatCompactDuration(e - s) : null;
        return span ? `${startStr} – ${endStr} · ${span}` : `${startStr} – ${endStr}`;
      })();

  const topPeak = analysis?.peaks.reduce<Peak | null>(
    (best, p) => (!best || p.score > best.score ? p : best),
    null
  );
  const topScore = topPeak?.score ?? 0;
  const topScoreText = formatScore(topScore);
  const ringProgress = topScore > 0 ? Math.min(1, topScore / 15) : 0;

  const coverageFrac = chatData?.coverageFraction ?? (chatData ? 1 : 0);
  const coveragePct = Math.round(coverageFrac * 100);
  const missingIntervals = chatData?.missingIntervals ?? [];
  const hasMissing = missingIntervals.length > 0 && coverageFrac < 0.999;

  const displayStreamDur = (() => {
    if (!analysis) return vodLenInt ? formatCompactDuration(vodLenInt) : '—';
    if (analysis.rangeStartSec !== null || analysis.rangeEndSec !== null) {
      const s = analysis.rangeStartSec ?? 0;
      const e = analysis.rangeEndSec ?? Math.floor(analysis.lengthSeconds);
      return formatCompactDuration(Math.max(0, e - s));
    }
    return formatCompactDuration(Math.floor(analysis.lengthSeconds));
  })();

  const totalDurNote =
    analysis &&
    (analysis.rangeStartSec !== null || analysis.rangeEndSec !== null) &&
    analysis.lengthSeconds > 0
      ? `of ${formatCompactDuration(Math.floor(analysis.lengthSeconds))}`
      : null;

  const thumbUrl = vodInfo?.thumbnailUrl ? buildThumbnailProxyUrl(vodInfo.thumbnailUrl) : '';

  return (
    <div className="space-y-3">
      {/* VOD Input Card */}
      <div className="cf-card p-3.5 space-y-2.5">
        <label htmlFor="cf-vod-input" className="block text-[12px] font-semibold uppercase tracking-[0.06em] text-[var(--cf-text-2)] px-1">
          Twitch VOD Link or ID
        </label>
        <div className="flex items-center gap-2">
          <div className="cf-recessed flex-1 flex items-center rounded-full pl-4 pr-1.5 min-h-[48px] min-w-0">
            <input
              id="cf-vod-input"
              type="text"
              value={vodInput}
              onChange={(e) => onVodInputChange(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === 'Enter' && vodInput.trim() && !isBusy) onAnalyze();
              }}
              placeholder="Paste twitch.tv/videos/... or ID"
              className="w-full bg-transparent text-[14px] text-[var(--cf-text-1)] placeholder:text-[var(--cf-text-3)] focus:outline-none min-w-0"
              disabled={isBusy}
            />
            {vodInput && (
              <button
                type="button"
                onClick={() => onVodInputChange('')}
                aria-label="Clear VOD input"
                className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-full text-[var(--cf-text-2)] hover:text-[var(--cf-text-1)] cursor-pointer"
              >
                <X className="h-4 w-4" />
              </button>
            )}
          </div>

          <button
            type="button"
            onClick={onPasteVod}
            disabled={isBusy}
            aria-label="Paste from clipboard"
            title="Paste"
            className="lg:hidden cf-recessed inline-flex h-[48px] w-[48px] shrink-0 items-center justify-center rounded-full text-[var(--cf-text-1)] hover:opacity-90 disabled:opacity-45 cursor-pointer"
          >
            <ClipboardPaste className="h-4 w-4" />
          </button>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={onAnalyze}
            disabled={isBusy || !vodInput.trim()}
            className="cf-cta flex-1 min-w-[100px] inline-flex items-center justify-center gap-2 rounded-full min-h-[46px] px-3 sm:px-4 text-[14px] font-semibold hover:opacity-90 disabled:opacity-45 cursor-pointer"
          >
            {isFetchingChat ? (
              <>
                <Loader2 className="h-4 w-4 animate-spin" />
                Analyzing...
              </>
            ) : (
              <>
                <Sparkles className="h-4 w-4 shrink-0" />
                Analyze
              </>
            )}
          </button>

          <button
            type="button"
            onClick={onImportJson}
            disabled={isBusy}
            title="Import TwitchDownloader chat .json"
            aria-label="Import offline TwitchDownloader chat JSON"
            className="hidden sm:inline-flex cf-recessed items-center justify-center gap-1.5 rounded-full min-h-[46px] px-3 text-[13px] font-semibold text-[var(--cf-text-1)] hover:opacity-90 disabled:opacity-45 cursor-pointer whitespace-nowrap shrink-0"
          >
            <FileJson className="h-4 w-4 shrink-0" />
            Import .json
          </button>
        </div>
      </div>

      {/* Dismissible Timeframe Range Bar */}
      <div
        className={`flex items-center gap-2 rounded-full pl-3.5 pr-1.5 py-1.5 min-h-[50px] border transition-colors ${
          tfActive
            ? 'bg-[var(--cf-accent-soft)] border-[var(--cf-accent-end)]/45'
            : 'cf-card border-[var(--cf-hairline)]'
        }`}
      >
        <button
          type="button"
          onClick={onOpenTimeframe}
          disabled={isBusy}
          className="flex flex-1 items-center gap-2.5 text-left min-w-0 cursor-pointer"
        >
          <CalendarClock
            className={`h-[18px] w-[18px] shrink-0 ${
              tfActive ? 'text-[var(--cf-indigo-text)]' : 'text-[var(--cf-text-2)]'
            }`}
          />
          <div className="min-w-0 flex-1">
            <div className="flex items-center gap-1.5">
              <span className="text-[13px] font-semibold text-[var(--cf-text-1)]">Timeframe</span>
              {isPartialChatFetch && (
                <span className="rounded-full bg-[var(--cf-surface-2)] px-2 py-0.5 text-[10px] font-semibold text-[var(--cf-indigo-text)] whitespace-nowrap">
                  range only
                </span>
              )}
            </div>
            <p
              className={`text-[12px] font-medium truncate tnum ${
                tfActive ? 'text-[var(--cf-indigo-text)]' : 'text-[var(--cf-text-2)]'
              }`}
            >
              {rangeSummary}
            </p>
          </div>
        </button>

        {tfActive ? (
          <button
            type="button"
            onClick={onClearTimeframe}
            disabled={isBusy}
            aria-label="Clear timeframe range"
            className="inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-full text-[var(--cf-text-2)] hover:bg-[var(--cf-surface-2)]/70 cursor-pointer"
          >
            <X className="h-4 w-4" />
          </button>
        ) : (
          <button
            type="button"
            onClick={onOpenTimeframe}
            disabled={isBusy}
            className="cf-recessed rounded-full px-3 min-h-[34px] text-[12px] font-semibold text-[var(--cf-text-1)] whitespace-nowrap cursor-pointer"
          >
            Set range
          </button>
        )}
      </div>

      {/* Explicit prompt when timeframe widened past a partial chat fetch */}
      {needsReanalyzeForTimeframe && (
        <div
          role="status"
          className="cf-card p-3 flex flex-wrap items-center justify-between gap-2.5 border border-[var(--cf-warning)]/45"
        >
          <div className="flex items-start gap-2 min-w-0 flex-1">
            <AlertTriangle className="h-4 w-4 text-[var(--cf-warning-text)] shrink-0 mt-0.5" />
            <p className="text-[12px] font-medium text-[var(--cf-text-1)]">
              Timeframe extends beyond the loaded chat slice. Re-analyze to load the updated range.
            </p>
          </div>
          {vodInput.trim() && (
            <button
              type="button"
              onClick={onAnalyze}
              disabled={isBusy}
              className="cf-cta inline-flex items-center gap-1.5 rounded-full px-3.5 min-h-[36px] text-[12px] font-semibold cursor-pointer disabled:opacity-45 shrink-0"
            >
              <RefreshCw className="h-3.5 w-3.5" />
              Re-analyze
            </button>
          )}
        </div>
      )}

      {/* VOD Info Card */}
      {(vodInfo || importedFileName) && (
        <div className="cf-card p-3 flex items-center gap-3 overflow-hidden">
          {thumbUrl ? (
            <img
              src={thumbUrl}
              alt=""
              className="h-[56px] w-[88px] lg:h-[64px] lg:w-[112px] shrink-0 rounded-[14px] object-cover bg-[var(--cf-surface-3)]"
              loading="lazy"
            />
          ) : (
            <div className="h-[56px] w-[76px] lg:h-[64px] lg:w-[96px] shrink-0 rounded-[14px] bg-[var(--cf-surface-3)] flex items-center justify-center text-[var(--cf-text-3)]">
              <FileJson className="h-6 w-6" />
            </div>
          )}
          <div className="min-w-0 flex-1 space-y-0.5">
            <h2 className="text-[14px] font-semibold text-[var(--cf-text-1)] leading-snug line-clamp-2">
              {vodInfo?.title || importedFileName || 'Imported Chat'}
            </h2>
            <p className="text-[12px] font-medium text-[var(--cf-text-2)] truncate tnum">
              {[
                vodInfo?.channelName,
                vodLenInt ? formatCompactDuration(vodLenInt) : null,
                vodInfo ? `ID ${vodInfo.vodId}` : null,
              ]
                .filter(Boolean)
                .join(' · ')}
            </p>
          </div>
        </div>
      )}

      {/* Retry banner when any chat chunks stopped early or failed */}
      {(hasMissing || failedChunksCount > 0) && chatData && (
        <div className="cf-card p-3 flex flex-wrap items-center justify-between gap-2.5 border border-[var(--cf-warning)]/45">
          <div className="flex items-center gap-2 min-w-0">
            <AlertTriangle className="h-4 w-4 text-[var(--cf-warning-text)] shrink-0" />
            <p className="text-[12px] font-medium text-[var(--cf-text-1)] tnum">
              Chat loaded: <span className="font-bold">{coveragePct}%</span>
              {failedChunksCount > 0 ? ` · ${failedChunksCount} section${failedChunksCount === 1 ? '' : 's'} incomplete` : ''}
            </p>
          </div>
          {failedChunksCount > 0 && (
            <button
              type="button"
              onClick={onRetryFailedChunks}
              disabled={isBusy}
              className="cf-recessed inline-flex items-center gap-1.5 rounded-full px-3 min-h-[36px] text-[12px] font-semibold text-[var(--cf-text-1)] cursor-pointer"
            >
              <RefreshCw className="h-3.5 w-3.5" />
              Retry missing
            </button>
          )}
        </div>
      )}

      {/* Stats + Top-Peak Ring (with dynamic sizing so 154.2x never clips!) */}
      {analysis && (
        <div className="cf-card p-4 flex items-center justify-between gap-4">
          <div className="space-y-3 min-w-0">
            <div>
              <p className="text-[11px] font-semibold uppercase tracking-[0.08em] text-[var(--cf-text-3)]">
                Messages
              </p>
              <p className="text-[22px] font-bold tracking-tight text-[var(--cf-text-1)] tnum leading-tight">
                {formatCompactCount(analysis.messageCount)}
              </p>
              {analysis.totalMessageCount !== analysis.messageCount && (
                <p className="text-[11px] font-medium text-[var(--cf-text-2)] tnum">
                  of {formatCompactCount(analysis.totalMessageCount)} loaded
                </p>
              )}
            </div>

            <div>
              <p className="text-[11px] font-semibold uppercase tracking-[0.08em] text-[var(--cf-text-3)]">
                Stream
              </p>
              <p className="text-[20px] font-bold tracking-tight text-[var(--cf-text-1)] tnum leading-tight">
                {displayStreamDur}
              </p>
              {totalDurNote && (
                <p className="text-[11px] font-medium text-[var(--cf-text-2)] tnum">
                  {totalDurNote}
                </p>
              )}
            </div>
          </div>

          <MetricRing
            progress={ringProgress}
            valueText={topScoreText}
            unitText="x"
            label="Top Peak"
            size={116}
          />
        </div>
      )}

      {/* Status Chips + Desktop Inline Filters Accordion */}
      {analysis && (
        <div className="space-y-2">
          <div className="flex flex-wrap items-center gap-2">
            <span className="cf-recessed inline-flex items-center gap-1.5 rounded-full px-3 py-1.5 text-[12px] font-semibold text-[var(--cf-text-1)]">
              <Filter className="h-3.5 w-3.5 text-[var(--cf-indigo-text)]" />
              Smart filter: {tuneParams.smartFilter ? 'On' : 'Off'}
            </span>
            <span className="cf-recessed inline-flex items-center rounded-full px-3 py-1.5 text-[12px] font-semibold text-[var(--cf-text-1)] tnum">
              Window: {effectiveBucketSec}s{tuneParams.autoBucket ? ' (auto)' : ''}
            </span>
            <span
              className={`cf-recessed inline-flex items-center rounded-full px-3 py-1.5 text-[12px] font-semibold tnum ${
                hasMissing ? 'text-[var(--cf-warning-text)]' : 'text-[var(--cf-success-text)]'
              }`}
            >
              Loaded: {coveragePct}%
            </span>
            {tuneParams.maxGap > 0 && (
              <span className="cf-recessed inline-flex items-center rounded-full px-3 py-1.5 text-[12px] font-semibold text-[var(--cf-text-2)] tnum">
                Max gap: {tuneParams.maxGap}s
              </span>
            )}
            <span className="cf-recessed inline-flex items-center rounded-full px-3 py-1.5 text-[12px] font-semibold text-[var(--cf-text-2)] tnum">
              {analysis.peaks.length} peaks
            </span>

            <button
              type="button"
              onClick={() => setShowFiltersBar((p) => !p)}
              className="hidden lg:inline-flex items-center gap-1 rounded-full bg-[var(--cf-accent-soft)] text-[var(--cf-indigo-text)] px-3 py-1.5 text-[12px] font-semibold cursor-pointer hover:opacity-90"
            >
              <SlidersHorizontal className="h-3.5 w-3.5" />
              Filters
              {showFiltersBar ? <ChevronUp className="h-3 w-3" /> : <ChevronDown className="h-3 w-3" />}
            </button>

            <button
              type="button"
              onClick={onOpenSettings}
              className="lg:hidden inline-flex items-center gap-1 rounded-full bg-[var(--cf-accent-soft)] text-[var(--cf-indigo-text)] px-3 py-1.5 text-[12px] font-semibold cursor-pointer hover:opacity-90"
            >
              <SlidersHorizontal className="h-3.5 w-3.5" />
              Tune
            </button>
          </div>

          {showFiltersBar && (
            <div className="hidden lg:block cf-card p-3.5 space-y-3">
              <div className="flex items-center justify-between gap-2">
                <span className="text-[12px] font-semibold text-[var(--cf-text-1)]">Smart filter</span>
                <input
                  type="checkbox"
                  checked={draftSmart}
                  onChange={(e) => setDraftSmart(e.target.checked)}
                  aria-label="Toggle smart filter"
                  className="h-4 w-4 accent-[var(--cf-accent-end)] cursor-pointer"
                />
              </div>

              <div className="grid grid-cols-3 gap-2 text-[12px]">
                <label className="space-y-1">
                  <span className="font-semibold text-[var(--cf-text-2)] block">Top peaks</span>
                  <input
                    type="text"
                    inputMode="numeric"
                    value={draftTop}
                    onChange={(e) => setDraftTop(e.target.value.replace(/\D/g, ''))}
                    className="cf-recessed w-full h-9 rounded-[12px] text-center font-semibold tnum"
                  />
                </label>

                <label className="space-y-1">
                  <span className="font-semibold text-[var(--cf-text-2)] flex items-center justify-between">
                    Window
                    <button
                      type="button"
                      onClick={() => setDraftAutoBucket((p) => !p)}
                      className="text-[10px] font-bold text-[var(--cf-indigo-text)] cursor-pointer"
                    >
                      {draftAutoBucket ? 'Auto' : 'Manual'}
                    </button>
                  </span>
                  <input
                    type="text"
                    inputMode="numeric"
                    disabled={draftAutoBucket}
                    value={draftAutoBucket ? String(effectiveBucketSec) : draftBucket}
                    onChange={(e) => setDraftBucket(e.target.value.replace(/\D/g, ''))}
                    className="cf-recessed w-full h-9 rounded-[12px] text-center font-semibold tnum disabled:opacity-55"
                  />
                </label>

                <label className="space-y-1">
                  <span className="font-semibold text-[var(--cf-text-2)] block">Gap (s)</span>
                  <input
                    type="text"
                    inputMode="numeric"
                    value={draftGap}
                    onChange={(e) => setDraftGap(e.target.value.replace(/\D/g, ''))}
                    className="cf-recessed w-full h-9 rounded-[12px] text-center font-semibold tnum"
                  />
                </label>
              </div>

              <button
                type="button"
                onClick={() => setShowMoreTuning((p) => !p)}
                className="text-[11px] font-semibold text-[var(--cf-text-2)] hover:text-[var(--cf-text-1)] inline-flex items-center gap-1 cursor-pointer"
              >
                {showMoreTuning ? 'Hide advanced' : 'More options (Max gap, Clamp)'}
                {showMoreTuning ? <ChevronUp className="h-3 w-3" /> : <ChevronDown className="h-3 w-3" />}
              </button>

              {showMoreTuning && (
                <div className="grid grid-cols-2 gap-2 pt-1 border-t border-[var(--cf-hairline)] text-[12px]">
                  <label className="space-y-1">
                    <span className="font-semibold text-[var(--cf-text-2)] block">Max quiet gap (s)</span>
                    <input
                      type="text"
                      inputMode="numeric"
                      value={draftMaxGap}
                      onChange={(e) => setDraftMaxGap(e.target.value.replace(/\D/g, ''))}
                      className="cf-recessed w-full h-9 rounded-[12px] text-center font-semibold tnum"
                    />
                  </label>
                  <label className="flex items-center justify-between gap-2 pt-5 cursor-pointer">
                    <span className="font-semibold text-[var(--cf-text-2)]">Clamp clips</span>
                    <input
                      type="checkbox"
                      checked={draftClamp}
                      onChange={(e) => setDraftClamp(e.target.checked)}
                      className="h-4 w-4 accent-[var(--cf-accent-end)] cursor-pointer"
                    />
                  </label>
                </div>
              )}

              <button
                type="button"
                disabled={!inlineDirty}
                onClick={() =>
                  onApplyInlineDetection({
                    ...tuneParams,
                    smartFilter: draftSmart,
                    top: toInt(draftTop, tuneParams.top, 1),
                    autoBucket: draftAutoBucket,
                    bucket: toInt(draftBucket, tuneParams.bucket, 1),
                    gap: toInt(draftGap, tuneParams.gap, 0),
                    maxGap: toInt(draftMaxGap, tuneParams.maxGap, 0),
                    clampToTimeframe: draftClamp,
                  })
                }
                className="cf-cta w-full rounded-full min-h-[38px] text-[12px] font-semibold disabled:opacity-45 cursor-pointer"
              >
                Apply filters
              </button>
            </div>
          )}
        </div>
      )}

      {/* Activity Chart */}
      {analysis && (
        <SpikeGraphCard
          analysis={analysis}
          peaks={displayedMoments}
          bucketSec={effectiveBucketSec}
          selectedPeakIndex={selectedPeakIndex}
          onSelectPeak={onSelectPeak}
          missingIntervals={missingIntervals}
          coverageFraction={coverageFrac}
          chartZoomToTimeframe={chartZoomToTimeframe}
          onToggleZoom={onToggleZoom}
          isSearchMode={activeSearchQuery !== null}
        />
      )}

      {/* Chat Keyword Search + Preset Chips */}
      {analysis && (
        <div className="space-y-2.5">
          <div className="cf-card flex items-center gap-2 rounded-full pl-3.5 pr-1.5 py-1.5 min-h-[50px]">
            <Search className="h-[18px] w-[18px] text-[var(--cf-text-2)] shrink-0" />
            <input
              type="text"
              value={searchQuery}
              onChange={(e) => onSearchQueryChange(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === 'Enter' && searchQuery.trim() && hasCachedChat) onRunSearch();
              }}
              disabled={!hasCachedChat}
              placeholder={hasCachedChat ? 'Search chat (e.g. kekw, clip it)' : 'Analyze or import chat to search'}
              aria-label="Search chat keywords"
              className="flex-1 bg-transparent text-[14px] text-[var(--cf-text-1)] placeholder:text-[var(--cf-text-3)] focus:outline-none min-w-0"
            />
            {(searchQuery || activeSearchQuery) && (
              <button
                type="button"
                onClick={onClearSearch}
                aria-label="Clear search"
                className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-full text-[var(--cf-text-2)] cursor-pointer"
              >
                <X className="h-4 w-4" />
              </button>
            )}
            <button
              type="button"
              onClick={() => onRunSearch()}
              disabled={!hasCachedChat || !searchQuery.trim()}
              className="rounded-full bg-[var(--cf-accent-soft)] text-[var(--cf-indigo-text)] px-3.5 min-h-[38px] text-[13px] font-semibold disabled:opacity-40 cursor-pointer"
            >
              Search
            </button>
          </div>

          {hasCachedChat && (
            <div className="flex items-center gap-2 overflow-x-auto cf-no-scrollbar pb-0.5">
              {SEARCH_PRESET_CHIPS.map((preset) => {
                const active =
                  activeSearchQuery !== null &&
                  searchQuery.trim().toLowerCase() === preset.terms.toLowerCase();
                return (
                  <button
                    key={preset.id}
                    type="button"
                    onClick={() => onRunSearch(preset.terms)}
                    className={`shrink-0 rounded-full px-3.5 min-h-[38px] text-[13px] font-semibold transition-colors cursor-pointer ${
                      active
                        ? 'bg-[var(--cf-accent-soft)] text-[var(--cf-indigo-text)] ring-1 ring-[var(--cf-accent-end)]/55'
                        : 'cf-card text-[var(--cf-text-1)] hover:opacity-90'
                    }`}
                  >
                    {preset.label}
                  </button>
                );
              })}
            </div>
          )}
        </div>
      )}

      {/* Empty Welcome State before analysis */}
      {!analysis && !isFetchingChat && (
        <div className="cf-card p-6 text-center space-y-3.5">
          <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-2xl bg-[var(--cf-accent-soft)] text-[var(--cf-indigo-text)]">
            <Sparkles className="h-6 w-6" />
          </div>
          <h2 className="text-[18px] font-semibold text-[var(--cf-text-1)]">
            Find your best moments
          </h2>
          <p className="text-[14px] text-[var(--cf-text-2)] max-w-sm mx-auto">
            Paste a Twitch VOD link or ID above to scan chat spikes, or import a TwitchDownloader chat <span className="font-semibold">.json</span> file offline.
          </p>
          <div className="pt-0.5 sm:hidden">
            <button
              type="button"
              onClick={onImportJson}
              disabled={isBusy}
              className="cf-recessed inline-flex items-center justify-center gap-2 rounded-full min-h-[44px] px-4 text-[13px] font-semibold text-[var(--cf-text-1)] hover:opacity-90 disabled:opacity-45 cursor-pointer"
            >
              <FileJson className="h-4 w-4 text-[var(--cf-indigo-text)]" />
              Import chat .json
            </button>
          </div>
        </div>
      )}
    </div>
  );
}

export function PeakListSection(props: ChatTabProps) {
  const {
    analysis,
    activeSearchQuery,
    searchSortMode,
    onSearchSortChange,
    displayedMoments,
    selectedPeakIndex,
    onSelectPeak,
    isMultiSelectMode,
    selectedPeakIndices,
    onToggleMultiSelect,
    onToggleCheckPeak,
    onSelectAllOrClear,
    onOpenBatchSheet,
    onPlayPeak,
    onClipPeak,
    onExportCsv,
    onExportJson,
    timeframe,
    onClearTimeframe,
    onOpenSettings,
  } = props;

  if (!analysis) {
    return (
      <div className="lg:pt-4">
        <div className="cf-card p-6 text-center text-[14px] text-[var(--cf-text-2)]">
          Peak moments will appear here after analyzing a VOD or importing chat JSON.
        </div>
      </div>
    );
  }

  const isSearchActive = activeSearchQuery !== null;
  const highestIdx = findHighestScoringPeakIndex(displayedMoments);
  const allSelected =
    displayedMoments.length > 0 && selectedPeakIndices.size === displayedMoments.length;
  const tfActive = isTimeframeActive(timeframe);

  return (
    <div className={`space-y-3 ${isMultiSelectMode ? 'pb-24 lg:pb-0' : ''}`}>
      <div className="lg:sticky lg:top-0 lg:z-10 cf-pane-sticky-header lg:pt-4 lg:pb-2.5 lg:-mx-2 lg:px-2 space-y-2.5">
        <div className="flex flex-wrap items-center justify-between gap-x-3 gap-y-2 px-0.5">
          <div className="min-w-[175px] flex-1">
            <h2 className="text-[20px] font-semibold tracking-[-0.02em] text-[var(--cf-text-1)] leading-tight">
              {isSearchActive ? 'Search Results' : 'Peak Moments'}
            </h2>
            {!isSearchActive && displayedMoments.length > 0 && (
              <p className="text-[11px] font-medium text-[var(--cf-text-2)] mt-0.5">
                Ordered chronologically · ★ marks highest score
              </p>
            )}
          </div>

          <div className="flex items-center gap-1.5 shrink-0">
            {displayedMoments.length > 0 && (
              <>
                <button
                  type="button"
                  onClick={onExportCsv}
                  title="Export detected peaks as CSV"
                  aria-label="Export peaks CSV"
                  className="cf-recessed inline-flex items-center gap-1 rounded-full px-2.5 min-h-[38px] text-[12px] font-semibold text-[var(--cf-text-1)] cursor-pointer whitespace-nowrap"
                >
                  <Download className="h-3.5 w-3.5" />
                  Peaks CSV
                </button>
                <button
                  type="button"
                  onClick={onExportJson}
                  title="Export detected peaks as JSON"
                  aria-label="Export peaks JSON"
                  className="cf-recessed inline-flex items-center gap-1 rounded-full px-2.5 min-h-[38px] text-[12px] font-semibold text-[var(--cf-text-1)] cursor-pointer whitespace-nowrap"
                >
                  <Download className="h-3.5 w-3.5" />
                  Peaks JSON
                </button>
              </>
            )}
          </div>
        </div>

        {displayedMoments.length > 0 && (
          <div className="cf-card p-2 flex flex-wrap items-center gap-2">
            {!isMultiSelectMode ? (
              <button
                type="button"
                onClick={onToggleMultiSelect}
                className="cf-recessed w-full inline-flex items-center justify-center gap-2 rounded-full min-h-[44px] px-4 text-[13px] font-semibold text-[var(--cf-text-1)] hover:opacity-90 cursor-pointer"
              >
                <Layers className="h-4 w-4 text-[var(--cf-indigo-text)]" />
                Batch clip
              </button>
            ) : (
              <>
                <div className="lg:hidden w-full flex items-center justify-between gap-2 px-2 py-1 text-[12px]">
                  <span className="font-semibold text-[var(--cf-text-1)] tnum">
                    {selectedPeakIndices.size} of {displayedMoments.length} selected
                  </span>
                  <span className="text-[var(--cf-text-2)]">Use bar below to batch</span>
                </div>
                <div className="hidden lg:flex w-full flex-wrap items-center gap-2">
                  <button
                    type="button"
                    onClick={onOpenBatchSheet}
                    disabled={selectedPeakIndices.size === 0}
                    className="cf-cta flex-1 min-w-[120px] inline-flex items-center justify-center gap-1.5 rounded-full min-h-[44px] px-4 text-[13px] font-semibold disabled:opacity-45 disabled:cursor-not-allowed cursor-pointer whitespace-nowrap"
                  >
                    <Layers className="h-4 w-4" />
                    Batch ({selectedPeakIndices.size})
                  </button>
                  <button
                    type="button"
                    onClick={onSelectAllOrClear}
                    className="cf-recessed inline-flex items-center justify-center rounded-full px-3.5 min-h-[44px] text-[13px] font-semibold text-[var(--cf-text-1)] cursor-pointer shrink-0 whitespace-nowrap"
                  >
                    {allSelected ? 'Deselect' : 'Select all'}
                  </button>
                  <button
                    type="button"
                    onClick={onToggleMultiSelect}
                    className="cf-recessed inline-flex items-center justify-center rounded-full px-3.5 min-h-[44px] text-[13px] font-semibold text-[var(--cf-text-2)] hover:text-[var(--cf-error-text)] cursor-pointer shrink-0 whitespace-nowrap"
                  >
                    Cancel
                  </button>
                </div>
              </>
            )}
          </div>
        )}
      </div>

      {isSearchActive && displayedMoments.length > 0 && (
        <div className="cf-recessed rounded-full p-1 grid grid-cols-2 gap-1">
          {(['rank', 'time'] as SearchSortMode[]).map((mode) => (
            <button
              key={mode}
              type="button"
              onClick={() => onSearchSortChange(mode)}
              className={`rounded-full min-h-[38px] text-[13px] font-semibold cursor-pointer transition-colors ${
                searchSortMode === mode
                  ? 'bg-[var(--cf-surface-2)] text-[var(--cf-text-1)] shadow-sm'
                  : 'text-[var(--cf-text-2)]'
              }`}
            >
              {mode === 'rank' ? 'By Rank' : 'By Time'}
            </button>
          ))}
        </div>
      )}

      {displayedMoments.length === 0 ? (
        <div className="cf-card p-6 text-center space-y-3 text-[14px] text-[var(--cf-text-2)]">
          <p>
            {isSearchActive
              ? `No moments matched "${activeSearchQuery}". Try different keywords or expand your timeframe.`
              : 'No peaks passed the current filter threshold. Adjust Smart filter in Settings or expand your timeframe.'}
          </p>
          {!isSearchActive && (
            <div className="flex flex-wrap items-center justify-center gap-2 pt-1">
              <button
                type="button"
                onClick={onOpenSettings}
                className="cf-recessed rounded-full px-4 min-h-[40px] text-[13px] font-semibold text-[var(--cf-text-1)] cursor-pointer"
              >
                Open Settings
              </button>
              {tfActive && (
                <button
                  type="button"
                  onClick={onClearTimeframe}
                  className="cf-recessed rounded-full px-4 min-h-[40px] text-[13px] font-semibold text-[var(--cf-indigo-text)] cursor-pointer"
                >
                  Reset timeframe
                </button>
              )}
            </div>
          )}
        </div>
      ) : (
        <div className="space-y-2.5">
          {displayedMoments.map((peak, idx) => (
            <PeakCard
              key={`${peak.t}-${peak.msgs}-${idx}`}
              peak={peak}
              number={idx + 1}
              isHighestScoring={highestIdx === idx}
              isSelected={selectedPeakIndex === idx}
              isMultiSelectMode={isMultiSelectMode}
              isChecked={selectedPeakIndices.has(idx)}
              onSelect={() => onSelectPeak(idx)}
              onToggleCheck={() => onToggleCheckPeak(idx)}
              onPlay={() => onPlayPeak(idx)}
              onClip={() => onClipPeak(idx)}
            />
          ))}
        </div>
      )}

      {/* Sticky mobile/tablet (<1024px) multi-select action bar */}
      {isMultiSelectMode && displayedMoments.length > 0 && (
        <div
          role="region"
          aria-label="Batch selection actions"
          className="lg:hidden fixed left-3 right-3 sm:left-[88px] sm:right-5 bottom-[84px] sm:bottom-4 z-30 cf-glass-float rounded-[24px] p-2 flex items-center gap-2"
        >
          <button
            type="button"
            onClick={onOpenBatchSheet}
            disabled={selectedPeakIndices.size === 0}
            className="cf-cta flex-1 min-w-[110px] inline-flex items-center justify-center gap-1.5 rounded-full min-h-[44px] px-3.5 text-[13px] font-semibold disabled:opacity-45 disabled:cursor-not-allowed cursor-pointer whitespace-nowrap"
          >
            <Layers className="h-4 w-4 shrink-0" />
            Batch ({selectedPeakIndices.size})
          </button>
          <button
            type="button"
            onClick={onSelectAllOrClear}
            className="cf-recessed inline-flex items-center justify-center rounded-full px-3 min-h-[44px] text-[13px] font-semibold text-[var(--cf-text-1)] cursor-pointer shrink-0 whitespace-nowrap"
          >
            {allSelected ? 'Deselect' : 'Select all'}
          </button>
          <button
            type="button"
            onClick={onToggleMultiSelect}
            className="cf-recessed inline-flex items-center justify-center rounded-full px-3 min-h-[44px] text-[13px] font-semibold text-[var(--cf-text-2)] hover:text-[var(--cf-error-text)] cursor-pointer shrink-0 whitespace-nowrap"
          >
            Cancel
          </button>
        </div>
      )}
    </div>
  );
}
