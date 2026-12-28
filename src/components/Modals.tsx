import React, { useEffect, useState } from 'react';
import { Check, ChevronDown, ChevronUp, RefreshCw, X } from 'lucide-react';
import {
  MIN_TIMEFRAME_SEC,
  estimateClipSizeMb,
  formatEstimatedMb,
  type AspectMode,
  type BatchClipTarget,
  type TimeframeRange,
  type VodQuality,
} from '../domain/types.ts';
import type { BatchSourceMode } from '../domain/workbenchState.ts';
import {
  formatCompactDuration,
  formatTimestamp,
  hms,
  parseFlexibleTimestamp,
} from '../domain/timeFormat.ts';

function ModalBackdrop({
  title,
  subtitle,
  onClose,
  children,
}: {
  title: string;
  subtitle?: string;
  onClose: () => void;
  children: React.ReactNode;
}) {
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [onClose]);

  return (
    <div
      className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-black/45 p-0 sm:p-4 backdrop-blur-[2px]"
      onMouseDown={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
      role="dialog"
      aria-modal="true"
      aria-label={title}
    >
      <div className="cf-card-elevated w-full sm:max-w-lg max-h-[90dvh] overflow-y-auto rounded-t-[32px] sm:rounded-[28px] p-5 space-y-4">
        <div className="flex items-start justify-between gap-3">
          <div className="min-w-0">
            <h2 className="text-[20px] font-semibold text-[var(--cf-text-1)]">{title}</h2>
            {subtitle && (
              <p className="text-[13px] text-[var(--cf-text-2)] mt-0.5">{subtitle}</p>
            )}
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close dialog"
            className="inline-flex h-11 w-11 shrink-0 items-center justify-center rounded-full bg-[var(--cf-surface-3)] text-[var(--cf-text-1)] hover:opacity-90 cursor-pointer"
          >
            <X className="h-5 w-5" />
          </button>
        </div>
        {children}
      </div>
    </div>
  );
}

export function TimeframeSheet({
  initialRange,
  vodLengthSeconds,
  fetchOnlyTimeframe,
  onApply,
  onClear,
  onClose,
}: {
  initialRange: TimeframeRange;
  vodLengthSeconds: number | null;
  fetchOnlyTimeframe: boolean;
  onApply: (range: TimeframeRange, nextFetchOnly: boolean) => void;
  onClear: () => void;
  onClose: () => void;
}) {
  const [startText, setStartText] = useState(
    initialRange.startSec !== null ? formatTimestamp(initialRange.startSec) : ''
  );
  const [endText, setEndText] = useState(
    initialRange.endSec !== null ? formatTimestamp(initialRange.endSec) : ''
  );
  const [draftFetchOnly, setDraftFetchOnly] = useState(fetchOnlyTimeframe);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    setDraftFetchOnly(fetchOnlyTimeframe);
  }, [fetchOnlyTimeframe]);

  const handleApply = () => {
    const startSec = startText.trim() ? parseFlexibleTimestamp(startText) : null;
    if (startText.trim() && startSec === null) {
      setError('Invalid start time. Try 1:21:00, 1h 21m, or 4860.');
      return;
    }
    const endSec = endText.trim() ? parseFlexibleTimestamp(endText) : null;
    if (endText.trim() && endSec === null) {
      setError('Invalid end time. Try 3:15:00, 3h 15m, or 11700.');
      return;
    }
    if (vodLengthSeconds && vodLengthSeconds > 0) {
      if (startSec !== null && startSec >= vodLengthSeconds - MIN_TIMEFRAME_SEC) {
        setError(`Start time must be before ${formatTimestamp(vodLengthSeconds - MIN_TIMEFRAME_SEC)}.`);
        return;
      }
      if (endSec !== null && endSec > vodLengthSeconds + 1) {
        setError(`End time exceeds VOD length (${formatTimestamp(vodLengthSeconds)}).`);
        return;
      }
    }
    if (startSec !== null && endSec !== null && endSec - startSec < MIN_TIMEFRAME_SEC) {
      setError(`Range must be at least ${MIN_TIMEFRAME_SEC} seconds long.`);
      return;
    }
    setError(null);
    onApply({ startSec, endSec }, draftFetchOnly);
    onClose();
  };

  const applyPreset = (startSec: number | null, endSec: number | null) => {
    setStartText(startSec !== null ? formatTimestamp(startSec) : '');
    setEndText(endSec !== null ? formatTimestamp(endSec) : '');
    setError(null);
  };

  const totalLen = vodLengthSeconds && vodLengthSeconds > 0 ? Math.floor(vodLengthSeconds) : null;

  return (
    <ModalBackdrop
      title="Timeframe Range"
      subtitle="Supports 1:21:00, 1h 21m, h1 m21, or plain seconds."
      onClose={onClose}
    >
      <div className="grid grid-cols-2 gap-3">
        <label className="space-y-1.5">
          <span className="text-[12px] font-semibold text-[var(--cf-text-2)]">Start (optional)</span>
          <input
            type="text"
            value={startText}
            onChange={(e) => {
              setStartText(e.target.value);
              setError(null);
            }}
            placeholder="0:00:00"
            className="cf-recessed w-full rounded-[16px] px-3.5 min-h-[46px] text-[15px] font-medium text-[var(--cf-text-1)] tnum"
          />
        </label>
        <label className="space-y-1.5">
          <span className="text-[12px] font-semibold text-[var(--cf-text-2)]">End (optional)</span>
          <input
            type="text"
            value={endText}
            onChange={(e) => {
              setEndText(e.target.value);
              setError(null);
            }}
            placeholder={totalLen ? formatTimestamp(totalLen) : 'VOD end'}
            className="cf-recessed w-full rounded-[16px] px-3.5 min-h-[46px] text-[15px] font-medium text-[var(--cf-text-1)] tnum"
          />
        </label>
      </div>

      {totalLen && totalLen >= 1800 && (
        <div className="flex flex-wrap gap-2">
          <button
            type="button"
            onClick={() => applyPreset(0, Math.min(totalLen, 1800))}
            className="cf-recessed rounded-full px-3 min-h-[38px] text-[12px] font-semibold text-[var(--cf-text-1)] cursor-pointer"
          >
            First 30m
          </button>
          <button
            type="button"
            onClick={() => applyPreset(0, Math.min(totalLen, 3600))}
            className="cf-recessed rounded-full px-3 min-h-[38px] text-[12px] font-semibold text-[var(--cf-text-1)] cursor-pointer"
          >
            First 1h
          </button>
          <button
            type="button"
            onClick={() => applyPreset(Math.max(0, totalLen - 3600), totalLen)}
            className="cf-recessed rounded-full px-3 min-h-[38px] text-[12px] font-semibold text-[var(--cf-text-1)] cursor-pointer"
          >
            Last 1h
          </button>
          <button
            type="button"
            onClick={() => applyPreset(null, null)}
            className="cf-recessed rounded-full px-3 min-h-[38px] text-[12px] font-semibold text-[var(--cf-text-1)] cursor-pointer"
          >
            Full VOD
          </button>
        </div>
      )}

      <label className="cf-recessed flex items-center justify-between gap-3 rounded-[16px] px-3.5 py-2.5 cursor-pointer">
        <div className="min-w-0">
          <p className="text-[13px] font-semibold text-[var(--cf-text-1)]">Fetch only timeframe chat</p>
          <p className="text-[11px] text-[var(--cf-text-2)]">
            Skip downloading chat outside this range on Analyze
          </p>
        </div>
        <input
          type="checkbox"
          checked={draftFetchOnly}
          onChange={(e) => setDraftFetchOnly(e.target.checked)}
          className="h-4 w-4 accent-[var(--cf-accent-end)] cursor-pointer shrink-0"
        />
      </label>

      {error && (
        <p className="text-[13px] font-medium text-[var(--cf-error-text)]" role="alert">
          {error}
        </p>
      )}

      <div className="flex items-center gap-2.5 pt-1">
        <button
          type="button"
          onClick={() => {
            onClear();
            onClose();
          }}
          className="cf-recessed rounded-full px-4 min-h-[46px] text-[14px] font-semibold text-[var(--cf-text-1)] cursor-pointer"
        >
          Reset
        </button>
        <button
          type="button"
          onClick={handleApply}
          className="cf-cta flex-1 rounded-full px-5 min-h-[46px] text-[14px] font-semibold cursor-pointer"
        >
          Apply Range
        </button>
      </div>
    </ModalBackdrop>
  );
}

export function QualityPickerSheet({
  qualities,
  selectedQuality,
  clipDurationSec,
  isLoading,
  onSelect,
  onRefresh,
  onClose,
}: {
  qualities: VodQuality[];
  selectedQuality: VodQuality | null;
  clipDurationSec: number;
  isLoading: boolean;
  onSelect: (q: VodQuality) => void;
  onRefresh: () => void;
  onClose: () => void;
}) {
  return (
    <ModalBackdrop
      title="Stream Quality"
      subtitle="Estimated size assumes Twitch HLS bitrate for the current trim duration."
      onClose={onClose}
    >
      <p className="text-[12px] text-[var(--cf-text-2)] text-center">
        Note: Web preview plays the selected HLS stream; local file trims preserve the file&apos;s actual resolution without upscaling.
      </p>

      {isLoading ? (
        <div className="py-8 text-center text-sm text-[var(--cf-text-2)]">Loading qualities...</div>
      ) : qualities.length === 0 ? (
        <div className="py-4 text-center space-y-3">
          <p className="text-sm text-[var(--cf-text-2)]">No qualities loaded yet for this VOD.</p>
          <button
            type="button"
            onClick={onRefresh}
            className="cf-recessed inline-flex items-center gap-2 rounded-full px-4 min-h-[44px] text-sm font-semibold text-[var(--cf-text-1)] cursor-pointer"
          >
            <RefreshCw className="h-4 w-4" />
            Fetch qualities
          </button>
        </div>
      ) : (
        <div className="space-y-2">
          {qualities.map((q) => {
            const active =
              selectedQuality?.groupId === q.groupId && selectedQuality?.name === q.name;
            const est = formatEstimatedMb(estimateClipSizeMb(q, clipDurationSec));
            const cleanRes = q.resolution.replace(/[xX]/g, '×');
            const meta = [cleanRes, q.fps > 0 ? `${Math.round(q.fps)}fps` : '', est]
              .filter(Boolean)
              .join(' · ');
            return (
              <button
                key={`${q.groupId}-${q.name}`}
                type="button"
                onClick={() => {
                  onSelect(q);
                  onClose();
                }}
                className={`w-full flex items-center justify-between gap-3 rounded-[18px] px-4 py-3 text-left min-h-[54px] cursor-pointer transition-colors ${
                  active
                    ? 'bg-[var(--cf-accent-soft)] ring-1 ring-[var(--cf-accent-end)]/60'
                    : 'cf-recessed hover:opacity-90'
                }`}
              >
                <div className="min-w-0">
                  <div className="text-[14px] font-semibold text-[var(--cf-text-1)]">
                    {q.name.replace(/(\d+)\s*[xX]\s*(\d+)/g, '$1×$2')}
                  </div>
                  {meta && (
                    <div className="text-[12px] text-[var(--cf-text-2)] tnum">{meta}</div>
                  )}
                </div>
                {active && <Check className="h-5 w-5 text-[var(--cf-indigo-text)] shrink-0" />}
              </button>
            );
          })}
        </div>
      )}
    </ModalBackdrop>
  );
}

export function BatchClipSheet({
  initialTargets,
  initialPreRollSec,
  initialPostRollSec,
  initialAspect,
  qualities,
  initialQuality,
  isLoadingQualities,
  sourceMode,
  localFileName,
  onRefreshQualities,
  onQueue,
  onClose,
}: {
  initialTargets: BatchClipTarget[];
  initialPreRollSec: number;
  initialPostRollSec: number;
  initialAspect: AspectMode;
  qualities: VodQuality[];
  initialQuality: VodQuality | null;
  isLoadingQualities: boolean;
  sourceMode: BatchSourceMode;
  localFileName?: string | null;
  onRefreshQualities: () => void;
  onQueue: (targets: BatchClipTarget[], aspect: AspectMode, quality: VodQuality | null) => void;
  onClose: () => void;
}) {
  const [targets, setTargets] = useState(initialTargets);
  const [preRoll, setPreRoll] = useState(initialPreRollSec);
  const [postRoll, setPostRoll] = useState(initialPostRollSec);
  const [aspect, setAspect] = useState<AspectMode>(initialAspect);
  const [selectedQualKey, setSelectedQualKey] = useState<string>(
    initialQuality ? `${initialQuality.groupId}-${initialQuality.name}` : ''
  );
  const [expanded, setExpanded] = useState<number | null>(null);

  const chosenQuality =
    qualities.find((q) => `${q.groupId}-${q.name}` === selectedQualKey) ??
    initialQuality ??
    qualities[0] ??
    null;

  const adjustPreRoll = (delta: number) => {
    const next = Math.max(0, preRoll + delta);
    const applied = next - preRoll;
    if (applied === 0) return;
    setPreRoll(next);
    setTargets((prev) =>
      prev.map((t) => ({
        ...t,
        startSec: Math.max(0, Math.min(t.endSec - 1, t.startSec - applied)),
      }))
    );
  };

  const adjustPostRoll = (delta: number) => {
    const next = Math.max(0, postRoll + delta);
    const applied = next - postRoll;
    if (applied === 0) return;
    setPostRoll(next);
    setTargets((prev) =>
      prev.map((t) => ({
        ...t,
        endSec: Math.max(t.startSec + 1, t.endSec + applied),
      }))
    );
  };

  return (
    <ModalBackdrop
      title="Batch Clip"
      subtitle={`${targets.length} selected peak${targets.length === 1 ? '' : 's'} — exports sequentially in your browser and saves to Clips.`}
      onClose={onClose}
    >
      <div className="space-y-3">
        <div className="cf-recessed rounded-[18px] p-3.5 space-y-3">
          <div className="flex items-center justify-between gap-2">
            <span className="text-[13px] font-semibold text-[var(--cf-text-1)]">All pre-roll</span>
            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={() => adjustPreRoll(-5)}
                className="cf-card rounded-full px-3 min-h-[38px] text-[12px] font-semibold cursor-pointer"
              >
                -5s
              </button>
              <span className="w-10 text-center text-[13px] font-semibold tnum">{preRoll}s</span>
              <button
                type="button"
                onClick={() => adjustPreRoll(5)}
                className="cf-card rounded-full px-3 min-h-[38px] text-[12px] font-semibold cursor-pointer"
              >
                +5s
              </button>
            </div>
          </div>
          <div className="flex items-center justify-between gap-2">
            <span className="text-[13px] font-semibold text-[var(--cf-text-1)]">All post-roll</span>
            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={() => adjustPostRoll(-5)}
                className="cf-card rounded-full px-3 min-h-[38px] text-[12px] font-semibold cursor-pointer"
              >
                -5s
              </button>
              <span className="w-10 text-center text-[13px] font-semibold tnum">{postRoll}s</span>
              <button
                type="button"
                onClick={() => adjustPostRoll(5)}
                className="cf-card rounded-full px-3 min-h-[38px] text-[12px] font-semibold cursor-pointer"
              >
                +5s
              </button>
            </div>
          </div>
        </div>

        <div className="cf-recessed rounded-full p-1 grid grid-cols-2 gap-1">
          {(['16:9', '9:16'] as AspectMode[]).map((mode) => (
            <button
              key={mode}
              type="button"
              onClick={() => setAspect(mode)}
              className={`rounded-full min-h-[40px] text-[13px] font-semibold cursor-pointer transition-colors ${
                aspect === mode
                  ? 'bg-[var(--cf-surface-2)] text-[var(--cf-text-1)] shadow-sm'
                  : 'text-[var(--cf-text-2)]'
              }`}
            >
              {mode === '16:9' ? '16:9 Landscape' : '9:16 Vertical'}
            </button>
          ))}
        </div>

        {sourceMode === 'remote_vod' && (
          <div className="cf-recessed rounded-[16px] px-3.5 py-2.5 flex items-center justify-between gap-2">
            <span className="text-[12px] font-semibold text-[var(--cf-text-2)] shrink-0">Quality</span>
            {qualities.length > 0 ? (
              <select
                aria-label="Batch export quality"
                value={chosenQuality ? `${chosenQuality.groupId}-${chosenQuality.name}` : ''}
                onChange={(e) => setSelectedQualKey(e.target.value)}
                className="bg-transparent text-[13px] font-semibold text-[var(--cf-text-1)] text-right focus:outline-none cursor-pointer min-w-0 truncate"
              >
                {qualities.map((q) => {
                  const key = `${q.groupId}-${q.name}`;
                  return (
                    <option key={key} value={key} className="bg-[var(--cf-surface-2)] text-[var(--cf-text-1)]">
                      {q.name.replace(/(\d+)\s*[xX]\s*(\d+)/g, '$1×$2')}
                    </option>
                  );
                })}
              </select>
            ) : (
              <button
                type="button"
                onClick={onRefreshQualities}
                disabled={isLoadingQualities}
                className="text-[12px] font-semibold text-[var(--cf-indigo-text)] cursor-pointer disabled:opacity-50"
              >
                {isLoadingQualities ? 'Loading...' : 'Load qualities'}
              </button>
            )}
          </div>
        )}

        {sourceMode === 'local_file' && (
          <p className="cf-recessed rounded-[14px] px-3.5 py-2 text-[12px] text-[var(--cf-text-2)]">
            Sequentially trims {targets.length} clip{targets.length === 1 ? '' : 's'} from{' '}
            <span className="font-semibold text-[var(--cf-text-1)]">{localFileName || 'your local video'}</span> in browser.
          </p>
        )}

        {sourceMode === 'none' && (
          <p
            role="alert"
            className="rounded-[14px] px-3.5 py-2.5 text-[12px] font-medium bg-[var(--cf-error-bg)] text-[var(--cf-error-text)]"
          >
            Attach a Twitch VOD or a local video (in Video tab) before batch exporting.
          </p>
        )}

        <div className="space-y-2 max-h-[240px] overflow-y-auto cf-pane-scroll pr-1">
          {targets.map((t) => {
            const isOpen = expanded === t.peakIndex;
            const dur = Math.max(1, t.endSec - t.startSec);
            return (
              <div
                key={t.peakIndex}
                className="cf-recessed rounded-[16px] overflow-hidden"
              >
                <button
                  type="button"
                  onClick={() => setExpanded(isOpen ? null : t.peakIndex)}
                  className="w-full flex items-center justify-between px-3.5 min-h-[46px] text-left text-[13px] font-medium text-[var(--cf-text-1)] tnum cursor-pointer"
                >
                  <span>
                    #{t.rank} · {hms(t.peakTimestampSec)} · {formatCompactDuration(dur)}
                  </span>
                  {isOpen ? <ChevronUp className="h-4 w-4" /> : <ChevronDown className="h-4 w-4" />}
                </button>
                {isOpen && (
                  <div className="px-3.5 pb-3 space-y-2 text-[12px]">
                    <div className="flex items-center justify-between">
                      <span className="tnum text-[var(--cf-text-2)]">Start: {hms(t.startSec)}</span>
                      <div className="flex gap-1.5">
                        <button
                          type="button"
                          onClick={() =>
                            setTargets((prev) =>
                              prev.map((x) =>
                                x.peakIndex === t.peakIndex
                                  ? { ...x, startSec: Math.max(0, x.startSec - 5) }
                                  : x
                              )
                            )
                          }
                          className="cf-card rounded-full px-2.5 min-h-[34px] font-semibold cursor-pointer"
                        >
                          -5s
                        </button>
                        <button
                          type="button"
                          onClick={() =>
                            setTargets((prev) =>
                              prev.map((x) =>
                                x.peakIndex === t.peakIndex
                                  ? { ...x, startSec: Math.min(x.endSec - 1, x.startSec + 5) }
                                  : x
                              )
                            )
                          }
                          className="cf-card rounded-full px-2.5 min-h-[34px] font-semibold cursor-pointer"
                        >
                          +5s
                        </button>
                      </div>
                    </div>
                    <div className="flex items-center justify-between">
                      <span className="tnum text-[var(--cf-text-2)]">End: {hms(t.endSec)}</span>
                      <div className="flex gap-1.5">
                        <button
                          type="button"
                          onClick={() =>
                            setTargets((prev) =>
                              prev.map((x) =>
                                x.peakIndex === t.peakIndex
                                  ? { ...x, endSec: Math.max(x.startSec + 1, x.endSec - 5) }
                                  : x
                              )
                            )
                          }
                          className="cf-card rounded-full px-2.5 min-h-[34px] font-semibold cursor-pointer"
                        >
                          -5s
                        </button>
                        <button
                          type="button"
                          onClick={() =>
                            setTargets((prev) =>
                              prev.map((x) =>
                                x.peakIndex === t.peakIndex
                                  ? { ...x, endSec: x.endSec + 5 }
                                  : x
                              )
                            )
                          }
                          className="cf-card rounded-full px-2.5 min-h-[34px] font-semibold cursor-pointer"
                        >
                          +5s
                        </button>
                      </div>
                    </div>
                  </div>
                )}
              </div>
            );
          })}
        </div>

        <button
          type="button"
          onClick={() => {
            onQueue(targets, aspect, chosenQuality);
            onClose();
          }}
          disabled={targets.length === 0 || sourceMode === 'none'}
          className="cf-cta w-full rounded-full min-h-[48px] px-5 text-[14px] font-semibold disabled:opacity-45 cursor-pointer"
        >
          {sourceMode === 'remote_vod'
            ? `Batch clip (${targets.length})`
            : sourceMode === 'local_file'
              ? `Batch trim local video (${targets.length})`
              : 'Batch clip (VOD or video needed)'}
        </button>
      </div>
    </ModalBackdrop>
  );
}

export function TrimNumericDialog({
  title,
  currentSeconds,
  otherBoundSeconds,
  isStart,
  vodLengthSeconds,
  onConfirm,
  onClose,
}: {
  title: string;
  currentSeconds: number;
  otherBoundSeconds: number;
  isStart: boolean;
  vodLengthSeconds: number | null;
  onConfirm: (sec: number) => void;
  onClose: () => void;
}) {
  const [value, setValue] = useState(formatTimestamp(currentSeconds));
  const [error, setError] = useState<string | null>(null);

  const handleSave = () => {
    const parsed = parseFlexibleTimestamp(value);
    if (parsed === null) {
      setError('Enter a valid time like 1:21:00, 1m 35s, or 4860.');
      return;
    }
    if (vodLengthSeconds && vodLengthSeconds > 0 && parsed > vodLengthSeconds) {
      setError(`Time exceeds VOD length (${formatTimestamp(vodLengthSeconds)}).`);
      return;
    }
    if (isStart ? otherBoundSeconds <= parsed + 3 : parsed <= otherBoundSeconds + 3) {
      setError('Clip must be at least 4 seconds long.');
      return;
    }
    onConfirm(parsed);
    onClose();
  };

  return (
    <ModalBackdrop title={title} subtitle="Use H:MM:SS, 1h 21m, or seconds." onClose={onClose}>
      <div className="space-y-3">
        <input
          type="text"
          value={value}
          autoFocus
          onChange={(e) => {
            setValue(e.target.value);
            setError(null);
          }}
          onKeyDown={(e) => {
            if (e.key === 'Enter') handleSave();
          }}
          className="cf-recessed w-full rounded-[16px] px-4 min-h-[52px] text-[22px] font-semibold text-[var(--cf-text-1)] tnum text-center"
        />
        {error && (
          <p className="text-[13px] font-medium text-[var(--cf-error-text)]" role="alert">
            {error}
          </p>
        )}
        <div className="flex gap-2.5">
          <button
            type="button"
            onClick={onClose}
            className="cf-recessed rounded-full px-5 min-h-[46px] text-[14px] font-semibold text-[var(--cf-text-1)] cursor-pointer"
          >
            Cancel
          </button>
          <button
            type="button"
            onClick={handleSave}
            className="cf-cta flex-1 rounded-full px-5 min-h-[46px] text-[14px] font-semibold cursor-pointer"
          >
            Save
          </button>
        </div>
      </div>
    </ModalBackdrop>
  );
}
