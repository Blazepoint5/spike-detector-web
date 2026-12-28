import { useEffect, useState } from 'react';
import {
  Bookmark,
  Download,
  ExternalLink,
  Film,
  History,
  Play,
  Trash2,
  X,
} from 'lucide-react';
import { buildTwitchVodTimestampUrl } from '../domain/exporters.ts';
import { formatCompactCount, formatCompactDuration, formatTimestamp } from '../domain/timeFormat.ts';
import {
  formatFileSizeMb,
  type ClipQueueJob,
  type ClipsSubTab,
  type StoredClipEntry,
  type VodHistoryEntry,
} from '../domain/types.ts';
import { buildThumbnailProxyUrl } from '../services/vodService.ts';

interface ClipsTabProps {
  subTab: ClipsSubTab;
  onSubTabChange: (tab: ClipsSubTab) => void;
  queueJobs: ClipQueueJob[];
  clips: StoredClipEntry[];
  historyEntries: VodHistoryEntry[];
  onDeleteQueueJob: (jobId: string) => void;
  onSaveClip: (clipId: string) => void;
  onSaveAllUnsaved: () => void;
  onDeleteClip: (clipId: string) => void;
  onDownloadClip: (clip: StoredClipEntry) => void;
  onLoadHistory: (entry: VodHistoryEntry) => void;
  onDeleteHistory: (id: string) => void;
  onOpenQueueInEditor: (job: ClipQueueJob) => void;
}

export function ClipsTab({
  subTab,
  onSubTabChange,
  queueJobs,
  clips,
  historyEntries,
  onDeleteQueueJob,
  onSaveClip,
  onSaveAllUnsaved,
  onDeleteClip,
  onDownloadClip,
  onLoadHistory,
  onDeleteHistory,
  onOpenQueueInEditor,
}: ClipsTabProps) {
  const unsavedClips = clips.filter((c) => !c.saved);
  const savedClips = clips.filter((c) => c.saved);
  const queueCount = queueJobs.length + unsavedClips.length;

  const [previewClip, setPreviewClip] = useState<StoredClipEntry | null>(null);
  const [previewUrl, setPreviewUrl] = useState<string | null>(null);

  useEffect(() => {
    if (!previewClip?.blob) {
      setPreviewUrl(null);
      return;
    }
    const url = URL.createObjectURL(previewClip.blob);
    setPreviewUrl(url);
    return () => {
      URL.revokeObjectURL(url);
    };
  }, [previewClip]);

  useEffect(() => {
    if (!previewClip) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setPreviewClip(null);
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [previewClip]);

  return (
    <div className="space-y-4">
      {/* Sub-tab segmented switch with counts */}
      <div className="cf-recessed rounded-full p-1 grid grid-cols-3 gap-1">
        {(
          [
            { id: 'queue', label: `Queue (${queueCount})` },
            { id: 'saved', label: `Saved (${savedClips.length})` },
            { id: 'history', label: `History (${historyEntries.length})` },
          ] as Array<{ id: ClipsSubTab; label: string }>
        ).map((tab) => (
          <button
            key={tab.id}
            type="button"
            onClick={() => onSubTabChange(tab.id)}
            className={`rounded-full min-h-[42px] px-2 text-[12px] sm:text-[13px] font-semibold tnum transition-colors cursor-pointer whitespace-nowrap ${
              subTab === tab.id
                ? 'bg-[var(--cf-surface-2)] text-[var(--cf-text-1)] shadow-sm'
                : 'text-[var(--cf-text-2)]'
            }`}
          >
            {tab.label}
          </button>
        ))}
      </div>

      {/* Queue + Unsaved */}
      {subTab === 'queue' && (
        <div className="space-y-3">
          {queueJobs.length === 0 && unsavedClips.length === 0 ? (
            <div className="cf-card p-6 text-center space-y-2">
              <Film className="h-7 w-7 mx-auto text-[var(--cf-text-3)]" />
              <p className="text-[14px] font-semibold text-[var(--cf-text-1)]">Queue is empty</p>
              <p className="text-[13px] text-[var(--cf-text-2)]">
                Select peaks for a batch plan or trim a local video file to see items here.
              </p>
            </div>
          ) : (
            <>
              {queueJobs.map((job) => {
                const dur = Math.max(1, job.endSec - job.startSec);
                const twitchUrl =
                  job.sourceType === 'remote_vod'
                    ? buildTwitchVodTimestampUrl(job.vodId, job.startSec)
                    : null;
                return (
                  <article key={job.jobId} className="cf-card p-3.5 space-y-2.5">
                    <div className="flex items-start justify-between gap-2">
                      <div className="min-w-0">
                        <p className="text-[14px] font-semibold text-[var(--cf-text-1)] truncate">
                          {job.clipLabel} · {job.channelName || `VOD ${job.vodId}`}
                        </p>
                        <p className="text-[12px] font-medium text-[var(--cf-text-2)] tnum">
                          {formatTimestamp(job.startSec)} – {formatTimestamp(job.endSec)} ({formatCompactDuration(dur)}) · {job.aspect}
                        </p>
                      </div>
                      <span className="rounded-full bg-[var(--cf-surface-3)] px-2.5 py-0.5 text-[11px] font-semibold text-[var(--cf-text-2)] shrink-0 capitalize">
                        {job.status}
                      </span>
                    </div>

                    <p className="text-[12px] text-[var(--cf-text-2)]">
                      {job.errorMessage || job.progressText}
                    </p>

                    {job.progressFraction !== null && job.status !== 'failed' && (
                      <div className="h-1.5 w-full rounded-full bg-[var(--cf-surface-3)] overflow-hidden">
                        <div
                          className="h-full rounded-full bg-[var(--cf-accent-end)] transition-[width] duration-200"
                          style={{ width: `${Math.max(4, Math.min(100, Math.round(job.progressFraction * 100)))}%` }}
                        />
                      </div>
                    )}

                    <div className="flex flex-wrap items-center gap-2">
                      <button
                        type="button"
                        onClick={() => onOpenQueueInEditor(job)}
                        className="cf-cta inline-flex items-center gap-1.5 rounded-full px-3.5 min-h-[40px] text-[12px] font-semibold cursor-pointer"
                      >
                        <Play className="h-3.5 w-3.5 fill-current" />
                        Open in Editor
                      </button>
                      {twitchUrl && (
                        <a
                          href={twitchUrl}
                          target="_blank"
                          rel="noopener noreferrer"
                          className="cf-recessed inline-flex items-center gap-1.5 rounded-full px-3.5 min-h-[40px] text-[12px] font-semibold text-[var(--cf-text-1)]"
                        >
                          <ExternalLink className="h-3.5 w-3.5" />
                          Twitch
                        </a>
                      )}
                      <button
                        type="button"
                        onClick={() => onDeleteQueueJob(job.jobId)}
                        aria-label="Remove queued job"
                        className="ml-auto inline-flex h-10 w-10 items-center justify-center rounded-full bg-[var(--cf-error-bg)] text-[var(--cf-error-text)] cursor-pointer"
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                    </div>
                  </article>
                );
              })}

              {unsavedClips.length > 1 && (
                <div className="cf-recessed rounded-[18px] px-3.5 py-2 flex items-center justify-between gap-2">
                  <span className="text-[12px] font-medium text-[var(--cf-text-2)] tnum">
                    {unsavedClips.length} exported clip{unsavedClips.length === 1 ? '' : 's'} awaiting save
                  </span>
                  <button
                    type="button"
                    onClick={onSaveAllUnsaved}
                    className="cf-cta inline-flex items-center gap-1.5 rounded-full px-3.5 min-h-[34px] text-[12px] font-semibold cursor-pointer"
                  >
                    <Bookmark className="h-3.5 w-3.5" />
                    Save all ({unsavedClips.length})
                  </button>
                </div>
              )}

              {unsavedClips.map((clip) => (
                <ClipItemCard
                  key={clip.id}
                  clip={clip}
                  onSave={() => onSaveClip(clip.id)}
                  onPreview={() => setPreviewClip(clip)}
                  onDownload={() => onDownloadClip(clip)}
                  onDelete={() => onDeleteClip(clip.id)}
                />
              ))}
            </>
          )}
        </div>
      )}

      {/* Saved Clips */}
      {subTab === 'saved' && (
        <div className="space-y-3">
          {savedClips.length === 0 ? (
            <div className="cf-card p-6 text-center space-y-2">
              <Bookmark className="h-7 w-7 mx-auto text-[var(--cf-text-3)]" />
              <p className="text-[14px] font-semibold text-[var(--cf-text-1)]">No saved clips yet</p>
              <p className="text-[13px] text-[var(--cf-text-2)]">
                Exported VOD clips and trimmed local clips saved in this browser are stored in IndexedDB and survive refreshes.
              </p>
            </div>
          ) : (
            savedClips.map((clip) => (
              <ClipItemCard
                key={clip.id}
                clip={clip}
                onPreview={() => setPreviewClip(clip)}
                onDownload={() => onDownloadClip(clip)}
                onDelete={() => onDeleteClip(clip.id)}
              />
            ))
          )}
        </div>
      )}

      {/* History */}
      {subTab === 'history' && (
        <div className="space-y-3">
          {historyEntries.length === 0 ? (
            <div className="cf-card p-6 text-center space-y-2">
              <History className="h-7 w-7 mx-auto text-[var(--cf-text-3)]" />
              <p className="text-[14px] font-semibold text-[var(--cf-text-1)]">No history yet</p>
              <p className="text-[13px] text-[var(--cf-text-2)]">
                Analyzed Twitch VODs and imported chats are saved locally for quick re-scoring.
              </p>
            </div>
          ) : (
            historyEntries.map((entry) => {
              const thumb = entry.thumbnailUrl ? buildThumbnailProxyUrl(entry.thumbnailUrl) : '';
              const rangeLabel =
                entry.rangeStartSec !== null || entry.rangeEndSec !== null
                  ? `${formatTimestamp(entry.rangeStartSec ?? 0)} – ${formatTimestamp(entry.rangeEndSec ?? entry.lengthSeconds)}`
                  : 'Full VOD';
              const covPct = Math.round(entry.coverageFraction * 100);

              return (
                <article key={entry.id} className="cf-card p-3 flex gap-3">
                  {thumb ? (
                    <img
                      src={thumb}
                      alt=""
                      className="h-[74px] w-[118px] shrink-0 rounded-[14px] object-cover bg-[var(--cf-surface-3)]"
                      loading="lazy"
                    />
                  ) : (
                    <div className="h-[74px] w-[96px] shrink-0 rounded-[14px] bg-[var(--cf-surface-3)] flex items-center justify-center text-[var(--cf-text-3)]">
                      <History className="h-6 w-6" />
                    </div>
                  )}

                  <div className="min-w-0 flex-1 space-y-1.5">
                    <button
                      type="button"
                      onClick={() => onLoadHistory(entry)}
                      className="w-full text-left cursor-pointer space-y-0.5"
                    >
                      <h3 className="text-[14px] font-semibold text-[var(--cf-text-1)] leading-snug line-clamp-1">
                        {entry.title || entry.importedFileName || `VOD ${entry.vodId}`}
                      </h3>
                      <p className="text-[12px] font-medium text-[var(--cf-text-2)] truncate tnum">
                        {[
                          entry.channelName,
                          formatCompactDuration(Math.floor(entry.lengthSeconds)),
                          `${formatCompactCount(entry.messageCount)} msgs`,
                        ]
                          .filter(Boolean)
                          .join(' · ')}
                      </p>
                      <p className="text-[11px] font-medium text-[var(--cf-text-3)] truncate tnum">
                        {entry.peakCount} peaks · {rangeLabel} · {covPct}% loaded
                      </p>
                    </button>

                    <div className="flex items-center gap-2 pt-0.5">
                      <button
                        type="button"
                        onClick={() => onLoadHistory(entry)}
                        className="cf-recessed rounded-full px-3 min-h-[36px] text-[12px] font-semibold text-[var(--cf-text-1)] cursor-pointer"
                      >
                        Open
                      </button>
                      <button
                        type="button"
                        onClick={() => onDeleteHistory(entry.id)}
                        aria-label={`Delete history entry ${entry.title}`}
                        className="ml-auto inline-flex h-9 w-9 items-center justify-center rounded-full bg-[var(--cf-error-bg)] text-[var(--cf-error-text)] cursor-pointer"
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                    </div>
                  </div>
                </article>
              );
            })
          )}
        </div>
      )}
      {previewClip && previewUrl && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/65 p-4 backdrop-blur-[2px]"
          onMouseDown={(e) => {
            if (e.target === e.currentTarget) setPreviewClip(null);
          }}
          role="dialog"
          aria-modal="true"
          aria-label={`Preview ${previewClip.clipLabel}`}
        >
          <div className="cf-card-elevated w-full max-w-2xl rounded-[24px] p-4 space-y-3">
            <div className="flex items-start justify-between gap-3">
              <div className="min-w-0">
                <h3 className="text-[16px] font-semibold text-[var(--cf-text-1)] truncate">
                  {previewClip.clipLabel}
                </h3>
                <p className="text-[12px] text-[var(--cf-text-2)] tnum">
                  {formatTimestamp(previewClip.startSec)} – {formatTimestamp(previewClip.endSec)} · {previewClip.outputResolution}
                </p>
              </div>
              <button
                type="button"
                onClick={() => setPreviewClip(null)}
                aria-label="Close preview"
                className="inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-[var(--cf-surface-3)] text-[var(--cf-text-1)] cursor-pointer"
              >
                <X className="h-4 w-4" />
              </button>
            </div>
            <div className="rounded-[16px] bg-black overflow-hidden flex items-center justify-center max-h-[65dvh]">
              <video
                src={previewUrl}
                controls
                autoPlay
                playsInline
                className="w-full max-h-[65dvh] object-contain"
              />
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

function ClipItemCard({
  clip,
  onSave,
  onPreview,
  onDownload,
  onDelete,
}: {
  clip: StoredClipEntry;
  onSave?: () => void;
  onPreview: () => void;
  onDownload: () => void;
  onDelete: () => void;
}) {
  return (
    <article className="cf-card p-3.5 space-y-2.5">
      <div className="flex items-start justify-between gap-2">
        <div className="min-w-0">
          <h3 className="text-[14px] font-semibold text-[var(--cf-text-1)] truncate">
            {clip.clipLabel}
          </h3>
          <p className="text-[12px] font-medium text-[var(--cf-text-2)] tnum">
            {formatTimestamp(clip.startSec)} – {formatTimestamp(clip.endSec)} · {clip.outputResolution} · {formatFileSizeMb(clip.fileSizeBytes)}
          </p>
          <p className="text-[11px] text-[var(--cf-text-3)]">
            {clip.aspect} · {clip.mimeType.split(';')[0]} ·{' '}
            {clip.sourceType === 'local_file' ? 'Local file' : 'Remote VOD'}
            {onSave ? ' · Downloaded · Save to keep in library' : ''}
          </p>
        </div>
      </div>

      <div className="flex flex-wrap items-center gap-2">
        {onSave && (
          <button
            type="button"
            onClick={onSave}
            className="cf-cta inline-flex items-center gap-1.5 rounded-full px-3.5 min-h-[40px] text-[12px] font-semibold cursor-pointer"
          >
            <Bookmark className="h-3.5 w-3.5" />
            Save
          </button>
        )}
        <button
          type="button"
          onClick={onPreview}
          disabled={!clip.blob}
          className="cf-recessed inline-flex items-center gap-1.5 rounded-full px-3.5 min-h-[40px] text-[12px] font-semibold text-[var(--cf-text-1)] disabled:opacity-45 cursor-pointer"
        >
          <Play className="h-3.5 w-3.5 fill-current" />
          Preview
        </button>
        <button
          type="button"
          onClick={onDownload}
          disabled={!clip.blob}
          className="cf-recessed inline-flex items-center gap-1.5 rounded-full px-3.5 min-h-[40px] text-[12px] font-semibold text-[var(--cf-text-1)] disabled:opacity-45 cursor-pointer"
        >
          <Download className="h-3.5 w-3.5" />
          Download
        </button>
        <button
          type="button"
          onClick={onDelete}
          aria-label={`Delete clip ${clip.clipLabel}`}
          className="ml-auto inline-flex h-10 w-10 items-center justify-center rounded-full bg-[var(--cf-error-bg)] text-[var(--cf-error-text)] cursor-pointer"
        >
          <Trash2 className="h-4 w-4" />
        </button>
      </div>
    </article>
  );
}
