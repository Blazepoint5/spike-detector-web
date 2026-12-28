import {
  AlertCircle,
  ChevronDown,
  ChevronUp,
  Download,
  ExternalLink,
  FileVideo,
  Loader2,
  Play,
  Scissors,
  SlidersHorizontal,
} from 'lucide-react';
import { useEffect, useMemo, useRef, useState } from 'react';
import { buildTwitchVodTimestampUrl } from '../domain/exporters.ts';
import { formatCompactDuration, formatTimestamp } from '../domain/timeFormat.ts';
import {
  estimateClipSizeMb,
  formatEstimatedMb,
  type AspectMode,
  type VodInfo,
  type VodQuality,
} from '../domain/types.ts';
import { detectExportCapabilities } from '../services/localTrim.ts';
import { TrimNumericDialog } from './Modals.tsx';

interface VideoTabProps {
  vodInfo: VodInfo | null;
  activeTitle: string;
  activePeakNumber: number | null;
  startSec: number;
  endSec: number;
  onStartSecChange: (sec: number) => void;
  onEndSecChange: (sec: number) => void;
  aspectMode: AspectMode;
  onAspectModeChange: (mode: AspectMode) => void;
  qualities: VodQuality[];
  selectedQuality: VodQuality | null;
  previewStreamUrl: string | null;
  previewQualityLabel: string;
  isLoadingPreview: boolean;
  previewError: string | null;
  onLoadPreview: () => void;
  onOpenQualitySheet: () => void;
  localFile: File | null;
  localFileUrl: string | null;
  localFileResolution: string | null;
  onSelectLocalFile: (file: File) => void;
  onClearLocalFile: () => void;
  onTrimLocalFile: () => void;
  isTrimmingLocal: boolean;
  trimStatusText: string;
  onCreateRemoteClip: () => void;
  isExportingRemote: boolean;
  remoteExportStatusText: string;
  fastLandscapeExport: boolean;
  preRollSec: number;
  postRollSec: number;
  onApplyDefaultPadding: (beforeSec: number, afterSec: number) => void;
  onExportPeaksCsv: () => void;
  onExportPeaksJson: () => void;
  hasPeaks: boolean;
}

export function VideoTab({
  vodInfo,
  activeTitle,
  activePeakNumber,
  startSec,
  endSec,
  onStartSecChange,
  onEndSecChange,
  aspectMode,
  onAspectModeChange,
  selectedQuality,
  previewStreamUrl,
  previewQualityLabel,
  isLoadingPreview,
  previewError,
  onLoadPreview,
  onOpenQualitySheet,
  localFile,
  localFileUrl,
  localFileResolution,
  onSelectLocalFile,
  onClearLocalFile,
  onTrimLocalFile,
  isTrimmingLocal,
  trimStatusText,
  onCreateRemoteClip,
  isExportingRemote,
  remoteExportStatusText,
  fastLandscapeExport,
  preRollSec,
  postRollSec,
  onApplyDefaultPadding,
  onExportPeaksCsv,
  onExportPeaksJson,
  hasPeaks,
}: VideoTabProps) {
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const [editingBound, setEditingBound] = useState<'start' | 'end' | null>(null);
  const [showPadding, setShowPadding] = useState(false);
  const [draftPreRoll, setDraftPreRoll] = useState(preRollSec);
  const [draftPostRoll, setDraftPostRoll] = useState(postRollSec);

  useEffect(() => {
    setDraftPreRoll(preRollSec);
  }, [preRollSec]);

  useEffect(() => {
    setDraftPostRoll(postRollSec);
  }, [postRollSec]);

  const caps = useMemo(() => detectExportCapabilities(), []);
  const durationSec = Math.max(1, endSec - startSec);
  const maxVodLen = vodInfo?.lengthSeconds && vodInfo.lengthSeconds > 0 ? Math.floor(vodInfo.lengthSeconds) : null;

  const estMb = formatEstimatedMb(estimateClipSizeMb(selectedQuality, durationSec));
  const resText = localFile
    ? localFileResolution || 'Source resolution'
    : selectedQuality
      ? `${selectedQuality.name.replace(/(\d+)\s*[xX]\s*(\d+)/g, '$1×$2')}${estMb ? ` · ${estMb}` : ''}`
      : 'Select quality';

  const twitchUrl = vodInfo ? buildTwitchVodTimestampUrl(vodInfo.vodId, startSec) : null;

  // Attach hls.js for remote Twitch VOD preview when no local file is selected
  useEffect(() => {
    const video = videoRef.current;
    if (!video || localFileUrl) return;
    if (!previewStreamUrl) return;

    let cancelled = false;
    let hls: import('hls.js').default | null = null;

    if (video.canPlayType('application/vnd.apple.mpegurl')) {
      video.src = previewStreamUrl;
      video.addEventListener(
        'loadedmetadata',
        () => {
          video.currentTime = Math.max(0, startSec);
        },
        { once: true }
      );
      return;
    }

    void import('hls.js').then(({ default: Hls }) => {
      if (cancelled || !Hls.isSupported()) return;
      hls = new Hls({
        startPosition: Math.max(0, startSec),
        maxBufferLength: 30,
      });
      hls.loadSource(previewStreamUrl);
      hls.attachMedia(video);
      hls.on(Hls.Events.MANIFEST_PARSED, () => {
        video.currentTime = Math.max(0, startSec);
      });
    });

    return () => {
      cancelled = true;
      if (hls) hls.destroy();
    };
  }, [previewStreamUrl, localFileUrl]);

  // Seek preview when user nudges startSec
  useEffect(() => {
    const video = videoRef.current;
    if (!video || !Number.isFinite(video.duration) || video.duration <= 0) return;
    if (Math.abs(video.currentTime - startSec) > 1.5 && video.paused) {
      video.currentTime = Math.max(0, Math.min(video.duration, startSec));
    }
  }, [startSec]);

  // Loop preview within [startSec, endSec]
  const handleTimeUpdate = () => {
    const video = videoRef.current;
    if (!video) return;
    if (endSec > startSec && video.currentTime >= endSec) {
      video.currentTime = startSec;
      if (!video.paused) {
        video.play().catch(() => {});
      }
    }
  };

  const nudgeStart = (delta: number) => {
    const next = Math.max(0, Math.min(endSec - 4, startSec + delta));
    onStartSecChange(next);
  };

  const nudgeEnd = (delta: number) => {
    const cap = maxVodLen ?? Number.MAX_SAFE_INTEGER;
    const next = Math.min(cap, Math.max(startSec + 4, endSec + delta));
    onEndSecChange(next);
  };

  const hasVideoSource = Boolean(localFileUrl || previewStreamUrl);

  return (
    <div className="space-y-4">
      {/* Header: Peak Title, Timeframe, Quality Picker */}
      <div className="cf-card p-4 space-y-2.5">
        <div className="flex flex-wrap items-start justify-between gap-2">
          <div className="min-w-0 flex-1">
            <p className="text-[11px] font-semibold uppercase tracking-[0.08em] text-[var(--cf-text-3)]">
              {activePeakNumber ? `Peak #${activePeakNumber}` : 'Clip Editor'}
            </p>
            <h2 className="text-[18px] font-semibold text-[var(--cf-text-1)] leading-snug truncate">
              {activeTitle || vodInfo?.title || 'Select a peak to edit'}
            </h2>
            <p className="text-[12px] font-medium text-[var(--cf-text-2)] tnum mt-0.5">
              {formatTimestamp(startSec)} – {formatTimestamp(endSec)} · {formatCompactDuration(durationSec)}
            </p>
          </div>

          <button
            type="button"
            onClick={onOpenQualitySheet}
            disabled={!vodInfo || Boolean(localFile)}
            className="cf-recessed inline-flex items-center gap-1.5 rounded-full px-3 min-h-[38px] text-[12px] font-semibold text-[var(--cf-text-1)] disabled:opacity-55 cursor-pointer shrink-0"
          >
            <SlidersHorizontal className="h-3.5 w-3.5 text-[var(--cf-indigo-text)]" />
            <span className="tnum">{resText}</span>
          </button>
        </div>
      </div>

      {/* Preview Stage */}
      <div className="rounded-[24px] bg-[var(--cf-video-black)] border border-[var(--cf-hairline)] overflow-hidden relative isolate transform-gpu [contain:layout_paint] flex items-center justify-center">
        <div
          className={`relative w-full overflow-hidden flex items-center justify-center ${
            aspectMode === '9:16' ? 'max-w-[260px] aspect-[9/16] mx-auto my-2 rounded-[16px] bg-black' : 'aspect-video'
          }`}
        >
          {hasVideoSource ? (
            <video
              ref={videoRef}
              src={localFileUrl ?? undefined}
              controls
              playsInline
              onTimeUpdate={handleTimeUpdate}
              className={`h-full w-full ${aspectMode === '9:16' ? 'object-cover' : 'object-contain'}`}
            />
          ) : (
            <div className="px-6 py-10 text-center space-y-3 text-white/85">
              <p className="text-[13px] font-medium">
                {previewError
                  ? previewError
                  : vodInfo
                    ? 'Load the Twitch HLS preview (360p/480p preferred) or pick a local video file to trim.'
                    : 'Analyze a VOD or pick a local video file to preview and trim.'}
              </p>
              <div className="flex flex-wrap items-center justify-center gap-2">
                {vodInfo && (
                  <button
                    type="button"
                    onClick={onLoadPreview}
                    disabled={isLoadingPreview}
                    className="inline-flex items-center gap-1.5 rounded-full bg-white text-[#14162A] px-4 min-h-[44px] text-[13px] font-semibold cursor-pointer disabled:opacity-60"
                  >
                    {isLoadingPreview ? (
                      <>
                        <Loader2 className="h-4 w-4 animate-spin" />
                        Loading...
                      </>
                    ) : (
                      <>
                        <Play className="h-4 w-4 fill-current" />
                        Load preview
                      </>
                    )}
                  </button>
                )}
                <button
                  type="button"
                  onClick={() => fileInputRef.current?.click()}
                  className="inline-flex items-center gap-1.5 rounded-full bg-white/15 border border-white/20 text-white px-4 min-h-[44px] text-[13px] font-semibold cursor-pointer hover:bg-white/20"
                >
                  <FileVideo className="h-4 w-4" />
                  Open local video
                </button>
              </div>
            </div>
          )}
        </div>

        {(previewQualityLabel || localFile) && hasVideoSource && (
          <div className="absolute top-2.5 right-2.5 flex items-center gap-1.5">
            <span className="rounded-full bg-black/70 px-2.5 py-1 text-[11px] font-semibold text-white tnum">
              {localFile ? `Local · ${localFileResolution || 'actual'}` : `Preview · ${previewQualityLabel}`}
            </span>
          </div>
        )}
      </div>

      <input
        ref={fileInputRef}
        type="file"
        accept="video/*"
        className="hidden"
        onChange={(e) => {
          const f = e.target.files?.[0];
          if (f) onSelectLocalFile(f);
          e.target.value = '';
        }}
      />

      {localFile && (
        <div className="cf-card px-3.5 py-2.5 flex items-center justify-between gap-2 text-[12px]">
          <div className="min-w-0">
            <p className="truncate font-semibold text-[var(--cf-text-1)]">{localFile.name}</p>
            <p className="text-[11px] text-[var(--cf-text-2)]">
              Trimming attached local video — Twitch VOD preview &amp; remote export paused
            </p>
          </div>
          <button
            type="button"
            onClick={onClearLocalFile}
            className="text-[var(--cf-error-text)] font-semibold px-2 min-h-[36px] cursor-pointer shrink-0"
          >
            Remove
          </button>
        </div>
      )}

      {/* Aspect Toggle (16:9 / 9:16) */}
      <div className="cf-recessed rounded-full p-1 grid grid-cols-2 gap-1 isolate overflow-hidden">
        {(['16:9', '9:16'] as AspectMode[]).map((mode) => (
          <button
            key={mode}
            type="button"
            onClick={() => onAspectModeChange(mode)}
            className={`rounded-full min-h-[42px] text-[13px] font-semibold cursor-pointer transition-colors ${
              aspectMode === mode
                ? 'bg-[var(--cf-surface-2)] text-[var(--cf-text-1)] shadow-sm'
                : 'text-[var(--cf-text-2)]'
            }`}
          >
            {mode === '16:9' ? '16:9 Landscape' : '9:16 Vertical'}
          </button>
        ))}
      </div>

      {/* Start / End Trim Controls with -5s / +5s */}
      <div className="grid grid-cols-2 gap-3">
        <div className="cf-card p-3.5 space-y-2.5">
          <button
            type="button"
            onClick={() => setEditingBound('start')}
            className="w-full text-center cursor-pointer rounded-xl py-1 hover:bg-[var(--cf-surface-3)]/40"
          >
            <p className="text-[11px] font-semibold uppercase tracking-[0.08em] text-[var(--cf-text-3)]">
              Start
            </p>
            <p className="text-[22px] font-semibold text-[var(--cf-text-1)] tnum leading-tight">
              {formatTimestamp(startSec)}
            </p>
            <p className="text-[11px] font-medium text-[var(--cf-text-2)] tnum">{startSec}s</p>
          </button>
          <div className="grid grid-cols-2 gap-2">
            <button
              type="button"
              onClick={() => nudgeStart(-5)}
              className="cf-recessed rounded-full min-h-[44px] text-[13px] font-semibold text-[var(--cf-text-1)] cursor-pointer"
            >
              -5s
            </button>
            <button
              type="button"
              onClick={() => nudgeStart(5)}
              className="cf-recessed rounded-full min-h-[44px] text-[13px] font-semibold text-[var(--cf-text-1)] cursor-pointer"
            >
              +5s
            </button>
          </div>
        </div>

        <div className="cf-card p-3.5 space-y-2.5">
          <button
            type="button"
            onClick={() => setEditingBound('end')}
            className="w-full text-center cursor-pointer rounded-xl py-1 hover:bg-[var(--cf-surface-3)]/40"
          >
            <p className="text-[11px] font-semibold uppercase tracking-[0.08em] text-[var(--cf-text-3)]">
              End
            </p>
            <p className="text-[22px] font-semibold text-[var(--cf-text-1)] tnum leading-tight">
              {formatTimestamp(endSec)}
            </p>
            <p className="text-[11px] font-medium text-[var(--cf-text-2)] tnum">{endSec}s</p>
          </button>
          <div className="grid grid-cols-2 gap-2">
            <button
              type="button"
              onClick={() => nudgeEnd(-5)}
              className="cf-recessed rounded-full min-h-[44px] text-[13px] font-semibold text-[var(--cf-text-1)] cursor-pointer"
            >
              -5s
            </button>
            <button
              type="button"
              onClick={() => nudgeEnd(5)}
              className="cf-recessed rounded-full min-h-[44px] text-[13px] font-semibold text-[var(--cf-text-1)] cursor-pointer"
            >
              +5s
            </button>
          </div>
        </div>
      </div>

      {/* Live duration readout */}
      <div className="cf-recessed rounded-full px-4 py-2 flex items-center justify-between text-[13px] font-semibold tnum">
        <span className="text-[var(--cf-text-2)]">Clip duration</span>
        <span className="text-[var(--cf-text-1)]">
          {formatCompactDuration(durationSec)} ({durationSec}s)
        </span>
      </div>

      {/* Desktop NLE Inspector: Default Clip Padding (Pre-roll / Post-roll) */}
      <div className="hidden lg:block cf-card overflow-hidden">
        <button
          type="button"
          onClick={() => setShowPadding((p) => !p)}
          className="w-full px-3.5 py-2.5 flex items-center justify-between gap-2 text-left cursor-pointer hover:bg-[var(--cf-surface-3)]/25"
        >
          <span className="text-[12px] font-semibold text-[var(--cf-text-2)]">
            Default padding
          </span>
          <span className="inline-flex items-center gap-1.5 text-[12px] font-semibold text-[var(--cf-text-1)] tnum">
            -{preRollSec}s / +{postRollSec}s
            {showPadding ? <ChevronUp className="h-3.5 w-3.5" /> : <ChevronDown className="h-3.5 w-3.5" />}
          </span>
        </button>

        {showPadding && (
          <div className="px-3.5 pb-3.5 pt-2 border-t border-[var(--cf-hairline)] space-y-2.5">
            <div className="flex items-center justify-between gap-2 text-[12px]">
              <span className="font-semibold text-[var(--cf-text-2)]">Pre-roll</span>
              <div className="flex items-center gap-1.5">
                <button
                  type="button"
                  onClick={() => setDraftPreRoll((v) => Math.max(0, v - 5))}
                  className="cf-recessed rounded-full px-2.5 min-h-[32px] font-semibold cursor-pointer"
                >
                  -5s
                </button>
                <span className="w-9 text-center font-semibold tnum">{draftPreRoll}s</span>
                <button
                  type="button"
                  onClick={() => setDraftPreRoll((v) => v + 5)}
                  className="cf-recessed rounded-full px-2.5 min-h-[32px] font-semibold cursor-pointer"
                >
                  +5s
                </button>
              </div>
            </div>

            <div className="flex items-center justify-between gap-2 text-[12px]">
              <span className="font-semibold text-[var(--cf-text-2)]">Post-roll</span>
              <div className="flex items-center gap-1.5">
                <button
                  type="button"
                  onClick={() => setDraftPostRoll((v) => Math.max(0, v - 5))}
                  className="cf-recessed rounded-full px-2.5 min-h-[32px] font-semibold cursor-pointer"
                >
                  -5s
                </button>
                <span className="w-9 text-center font-semibold tnum">{draftPostRoll}s</span>
                <button
                  type="button"
                  onClick={() => setDraftPostRoll((v) => v + 5)}
                  className="cf-recessed rounded-full px-2.5 min-h-[32px] font-semibold cursor-pointer"
                >
                  +5s
                </button>
              </div>
            </div>

            <button
              type="button"
              disabled={draftPreRoll === preRollSec && draftPostRoll === postRollSec}
              onClick={() => onApplyDefaultPadding(draftPreRoll, draftPostRoll)}
              className="cf-cta w-full rounded-full min-h-[36px] text-[12px] font-semibold disabled:opacity-45 cursor-pointer"
            >
              Apply padding to peaks
            </button>
            <p className="text-[11px] text-[var(--cf-text-3)]">
              Applies -{draftPreRoll}s / +{draftPostRoll}s globally to peaks; keeps active Start/End edits when customized.
            </p>
          </div>
        )}
      </div>

      {/* Primary Clip Export (Browser-side MP4 Remux / Crop — $0 server cost) */}
      {localFile ? (
        <button
          type="button"
          onClick={onTrimLocalFile}
          disabled={isTrimmingLocal || !caps.canLocalFileTrim}
          className="cf-cta w-full inline-flex items-center justify-center gap-2 rounded-full min-h-[50px] px-5 text-[15px] font-semibold disabled:opacity-50 cursor-pointer"
        >
          {isTrimmingLocal ? (
            <>
              <Loader2 className="h-4 w-4 animate-spin" />
              {trimStatusText || 'Trimming...'}
            </>
          ) : (
            <>
              <Scissors className="h-4 w-4" />
              Create clip from local file
            </>
          )}
        </button>
      ) : (
        <div className="space-y-3">
          <button
            type="button"
            onClick={onCreateRemoteClip}
            disabled={
              !vodInfo ||
              isExportingRemote ||
              !caps.canRemoteMp4Export ||
              ((aspectMode === '9:16' || !fastLandscapeExport) && !caps.canLocalFileTrim)
            }
            className="cf-cta w-full inline-flex items-center justify-center gap-2 rounded-full min-h-[50px] px-5 text-[15px] font-semibold disabled:opacity-50 disabled:cursor-not-allowed cursor-pointer"
          >
            {isExportingRemote ? (
              <>
                <Loader2 className="h-4 w-4 animate-spin" />
                {remoteExportStatusText || 'Creating clip...'}
              </>
            ) : (
              <>
                <Scissors className="h-4 w-4" />
                {aspectMode === '9:16'
                  ? 'Create 9:16 clip'
                  : fastLandscapeExport
                    ? 'Create clip (MP4)'
                    : 'Create clip (exact trim)'}
              </>
            )}
          </button>

          <div className="cf-card p-3.5 space-y-2.5">
            <div className="flex items-start gap-2 text-[12px] text-[var(--cf-text-2)]">
              <AlertCircle className="h-4 w-4 text-[var(--cf-indigo-text)] shrink-0 mt-0.5" />
              <p>
                {aspectMode === '9:16' || !fastLandscapeExport
                  ? caps.localTrimNote
                  : 'Fast browser MP4 remux downloads only the selected segments (zero server cost, lossless 16:9). Cut points snap to nearest segment (~2s).'}
              </p>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
              {twitchUrl && (
                <a
                  href={twitchUrl}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="cf-recessed inline-flex items-center justify-center gap-1.5 rounded-full min-h-[42px] px-4 text-[12px] font-semibold text-[var(--cf-text-1)] hover:opacity-90"
                >
                  <ExternalLink className="h-3.5 w-3.5" />
                  Open VOD at {formatTimestamp(startSec)}
                </a>
              )}
              <button
                type="button"
                onClick={() => fileInputRef.current?.click()}
                className="cf-recessed inline-flex items-center justify-center gap-1.5 rounded-full min-h-[42px] px-4 text-[12px] font-semibold text-[var(--cf-text-1)] hover:opacity-90 cursor-pointer"
              >
                <FileVideo className="h-3.5 w-3.5" />
                Trim local video file
              </button>
            </div>
          </div>
        </div>
      )}

      {hasPeaks && (
        <div className="cf-card p-3 flex items-center gap-2">
          <button
            type="button"
            onClick={onExportPeaksCsv}
            className="cf-recessed flex-1 inline-flex items-center justify-center gap-1.5 rounded-full min-h-[40px] px-3 text-[12px] font-semibold text-[var(--cf-text-1)] whitespace-nowrap cursor-pointer"
          >
            <Download className="h-3.5 w-3.5" />
            Peaks CSV
          </button>
          <button
            type="button"
            onClick={onExportPeaksJson}
            className="cf-recessed flex-1 inline-flex items-center justify-center gap-1.5 rounded-full min-h-[40px] px-3 text-[12px] font-semibold text-[var(--cf-text-1)] whitespace-nowrap cursor-pointer"
          >
            <Download className="h-3.5 w-3.5" />
            Peaks JSON
          </button>
        </div>
      )}

      {editingBound && (
        <TrimNumericDialog
          title={editingBound === 'start' ? 'Set Start Time' : 'Set End Time'}
          currentSeconds={editingBound === 'start' ? startSec : endSec}
          otherBoundSeconds={editingBound === 'start' ? endSec : startSec}
          isStart={editingBound === 'start'}
          vodLengthSeconds={maxVodLen}
          onConfirm={(sec) => {
            if (editingBound === 'start') onStartSecChange(sec);
            else onEndSecChange(sec);
          }}
          onClose={() => setEditingBound(null)}
        />
      )}
    </div>
  );
}
