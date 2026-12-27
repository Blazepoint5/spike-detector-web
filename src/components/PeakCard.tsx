import { Check, Flame, Play, Scissors, Star } from 'lucide-react';
import { parsePeakTag } from '../domain/spikeDetector.ts';
import { formatCompactDuration, formatScore, formatTimestamp } from '../domain/timeFormat.ts';
import type { Peak } from '../domain/types.ts';

interface PeakCardProps {
  peak: Peak;
  number: number; // chronological #1, #2, ... (matches Android)
  isHighestScoring: boolean;
  isSelected: boolean;
  isMultiSelectMode: boolean;
  isChecked: boolean;
  onSelect: () => void;
  onToggleCheck: () => void;
  onPlay: () => void;
  onClip: () => void;
}

function heatBadgeStyle(score: number): { bg: string; color: string } {
  if (score >= 8) return { bg: 'rgba(226, 69, 122, 0.14)', color: 'var(--cf-heat-high-text)' };
  if (score >= 4) return { bg: 'rgba(232, 134, 12, 0.16)', color: 'var(--cf-heat-mid-text)' };
  return { bg: 'var(--cf-accent-soft)', color: 'var(--cf-heat-low-text)' };
}

export function PeakCard({
  peak,
  number,
  isHighestScoring,
  isSelected,
  isMultiSelectMode,
  isChecked,
  onSelect,
  onToggleCheck,
  onPlay,
  onClip,
}: PeakCardProps) {
  const { emoji, label } = parsePeakTag(peak.tag);
  const badge = heatBadgeStyle(peak.score);
  const durSec = Math.max(1, peak.end - peak.start);

  return (
    <article
      className={`cf-card p-3.5 transition-all ${
        isSelected || isChecked
          ? 'ring-2 ring-[var(--cf-accent-end)]/60'
          : 'hover:border-[var(--cf-accent-end)]/35'
      }`}
    >
      <div className="flex items-start gap-3">
        {isMultiSelectMode && (
          <button
            type="button"
            role="checkbox"
            aria-checked={isChecked}
            aria-label={`Select peak #${number}`}
            onClick={onToggleCheck}
            className={`mt-0.5 inline-flex h-11 w-11 shrink-0 items-center justify-center rounded-2xl border cursor-pointer transition-colors ${
              isChecked
                ? 'border-[var(--cf-accent-end)] bg-[var(--cf-accent-end)] text-white'
                : 'border-[var(--cf-hairline)] bg-[var(--cf-surface-3)] text-transparent'
            }`}
          >
            <Check className="h-5 w-5" />
          </button>
        )}

        <div className="min-w-0 flex-1 space-y-2">
          <button
            type="button"
            onClick={isMultiSelectMode ? onToggleCheck : onSelect}
            className="w-full text-left space-y-1.5 cursor-pointer"
          >
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div className="flex items-center gap-2 min-w-0">
                <span className="inline-flex items-center justify-center rounded-full bg-[var(--cf-surface-3)] px-2.5 py-0.5 text-[12px] font-bold text-[var(--cf-text-1)] tnum">
                  #{number}
                </span>
                <span className="text-[18px] font-semibold tracking-tight text-[var(--cf-text-1)] tnum">
                  {formatTimestamp(peak.t)}
                </span>
                {isHighestScoring && (
                  <span
                    className="inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[11px] font-bold text-[#14162A]"
                    style={{
                      background:
                        'linear-gradient(135deg, var(--cf-top-peak-start), var(--cf-top-peak-end))',
                    }}
                    title="Highest-scoring peak in this view"
                  >
                    <Star className="h-3 w-3 fill-current" />
                    Top
                  </span>
                )}
              </div>

              <span
                className="inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 text-[12px] font-bold tnum shrink-0"
                style={{ backgroundColor: badge.bg, color: badge.color }}
              >
                <Flame className="h-3.5 w-3.5" />
                {formatScore(peak.score)}x
              </span>
            </div>

            <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-[12px] font-medium text-[var(--cf-text-2)] tnum">
              <span>{peak.msgs} msgs</span>
              <span>
                {formatTimestamp(peak.start)} – {formatTimestamp(peak.end)} ({formatCompactDuration(durSec)})
              </span>
              {label && (
                <span className="inline-flex items-center gap-1 text-[var(--cf-text-1)]">
                  {emoji && <span aria-hidden="true">{emoji}</span>}
                  {label}
                </span>
              )}
            </div>

            {peak.topWords && (
              <p className="text-[11px] font-semibold tracking-[0.04em] text-[var(--cf-text-3)] truncate">
                {peak.topWords}
              </p>
            )}
          </button>

          {!isMultiSelectMode && (
            <div className="flex items-center gap-2 pt-0.5">
              <button
                type="button"
                onClick={onPlay}
                className="cf-cta inline-flex flex-1 items-center justify-center gap-1.5 rounded-full min-h-[44px] px-4 text-[13px] font-semibold hover:opacity-90 cursor-pointer"
              >
                <Play className="h-4 w-4 fill-current" />
                Play
              </button>
              <button
                type="button"
                onClick={onClip}
                className="cf-recessed inline-flex flex-1 items-center justify-center gap-1.5 rounded-full min-h-[44px] px-4 text-[13px] font-semibold text-[var(--cf-text-1)] hover:opacity-90 cursor-pointer"
              >
                <Scissors className="h-4 w-4" />
                Clip
              </button>
            </div>
          )}
        </div>
      </div>
    </article>
  );
}
