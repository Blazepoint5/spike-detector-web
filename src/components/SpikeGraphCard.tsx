import { useMemo, useState } from 'react';
import {
  clipIntervalsToWindow,
  computePercentileAxisMax,
  downsampleCountsMaxPool,
  findHighestScoringPeakIndex,
  isTimeInMissingInterval,
} from '../domain/chartMath.ts';
import { formatScore, formatTimestamp, hms } from '../domain/timeFormat.ts';
import type { Analysis, Peak, TimeInterval } from '../domain/types.ts';

interface SpikeGraphCardProps {
  analysis: Analysis;
  peaks: Peak[];
  bucketSec: number;
  selectedPeakIndex: number | null;
  onSelectPeak: (idx: number) => void;
  missingIntervals?: TimeInterval[];
  coverageFraction?: number;
  chartZoomToTimeframe: boolean;
  onToggleZoom: (zoomed: boolean) => void;
  isSearchMode?: boolean;
}

function heatScoreColor(score: number): string {
  if (score >= 8) return 'var(--cf-heat-high)';
  if (score >= 4) return 'var(--cf-heat-mid)';
  return 'var(--cf-heat-low)';
}

export function SpikeGraphCard({
  analysis,
  peaks,
  bucketSec,
  selectedPeakIndex,
  onSelectPeak,
  missingIntervals,
  coverageFraction = 1,
  chartZoomToTimeframe,
  onToggleZoom,
  isSearchMode = false,
}: SpikeGraphCardProps) {
  const [hoveredIdx, setHoveredIdx] = useState<number | null>(null);
  const counts = analysis.counts;
  const totalLen = Math.max(analysis.lengthSeconds, counts.length * bucketSec, 1);

  const hasRange = analysis.rangeStartSec !== null || analysis.rangeEndSec !== null;
  const rangeStart = analysis.rangeStartSec ?? 0;
  const rangeEnd = analysis.rangeEndSec ?? totalLen;

  const visStartSec = hasRange && chartZoomToTimeframe ? rangeStart : 0;
  const visEndSec = hasRange && chartZoomToTimeframe ? Math.max(rangeStart + 1, rangeEnd) : totalLen;
  const visSpanSec = Math.max(1, visEndSec - visStartSec);

  const highestIdx = useMemo(() => findHighestScoringPeakIndex(peaks), [peaks]);

  const viewBoxW = 640;
  const viewBoxH = 228;
  const leftPad = 14;
  const rightPad = 14;
  const topPad = 36;
  const bottomPad = 28;
  const plotW = viewBoxW - leftPad - rightPad;
  const plotH = viewBoxH - topPad - bottomPad;
  const baselineY = topPad + plotH;

  const chartData = useMemo(() => {
    if (counts.length === 0) {
      return {
        segments: [] as string[],
        areaPaths: [] as string[],
        axisMax: 1,
        hasOutlier: false,
        outlierX: null as number | null,
        missingRects: [] as Array<{ x: number; w: number; startSec: number; endSec: number }>,
      };
    }

    const sliceStart = Math.max(0, Math.min(counts.length - 1, Math.floor(visStartSec / bucketSec)));
    const sliceEnd = Math.max(sliceStart + 1, Math.min(counts.length, Math.ceil(visEndSec / bucketSec) + 1));
    const samples = downsampleCountsMaxPool(counts, sliceStart, sliceEnd, 240);
    const scale = computePercentileAxisMax(samples, peaks);
    const clippedMissing = clipIntervalsToWindow(missingIntervals, visStartSec, visEndSec);

    const missingRects = clippedMissing.map((iv) => {
      const x1 = leftPad + ((iv.startSec - visStartSec) / visSpanSec) * plotW;
      const x2 = leftPad + ((iv.endSec - visStartSec) / visSpanSec) * plotW;
      return {
        x: Math.max(leftPad, x1),
        w: Math.max(2, Math.min(leftPad + plotW, x2) - Math.max(leftPad, x1)),
        startSec: iv.startSec,
        endSec: iv.endSec,
      };
    });

    // Split curve paths across "not loaded" gaps so missing sections NEVER plot as zero activity!
    const segments: string[] = [];
    const areaPaths: string[] = [];
    let currentPts: Array<{ x: number; y: number }> = [];
    let outlierX: number | null = null;
    let highestOutlierVal = 0;

    const flushSegment = () => {
      if (currentPts.length === 0) return;
      if (currentPts.length === 1) {
        const p = currentPts[0];
        segments.push(`M ${p.x.toFixed(1)} ${p.y.toFixed(1)} L ${(p.x + 1).toFixed(1)} ${p.y.toFixed(1)}`);
        currentPts = [];
        return;
      }
      const lineD = currentPts
        .map((p, idx) => `${idx === 0 ? 'M' : 'L'} ${p.x.toFixed(1)} ${p.y.toFixed(1)}`)
        .join(' ');
      const first = currentPts[0];
      const last = currentPts[currentPts.length - 1];
      const areaD = `${lineD} L ${last.x.toFixed(1)} ${baselineY.toFixed(1)} L ${first.x.toFixed(1)} ${baselineY.toFixed(1)} Z`;
      segments.push(lineD);
      areaPaths.push(areaD);
      currentPts = [];
    };

    for (let i = 0; i < samples.length; i++) {
      const frac = samples.length === 1 ? 0 : i / (samples.length - 1);
      const sec = visStartSec + frac * visSpanSec;
      if (isTimeInMissingInterval(sec, clippedMissing)) {
        flushSegment();
        continue;
      }
      const val = samples[i];
      const clampedVal = Math.min(val, scale.axisMax);
      const x = leftPad + frac * plotW;
      const y = baselineY - (clampedVal / scale.axisMax) * plotH;
      if (val > scale.axisMax && val > highestOutlierVal) {
        highestOutlierVal = val;
        outlierX = x;
      }
      currentPts.push({ x, y });
    }
    flushSegment();

    return {
      segments,
      areaPaths,
      axisMax: scale.axisMax,
      hasOutlier: scale.hasOutlier,
      outlierX,
      missingRects,
    };
  }, [counts, visStartSec, visEndSec, visSpanSec, bucketSec, peaks, missingIntervals, baselineY, plotW, plotH]);

  const activeIdx = hoveredIdx ?? selectedPeakIndex;
  const activePeak = activeIdx !== null && activeIdx >= 0 && activeIdx < peaks.length ? peaks[activeIdx] : null;
  const activeX = activePeak
    ? leftPad + Math.max(0, Math.min(1, (activePeak.t - visStartSec) / visSpanSec)) * plotW
    : null;

  const missingPct = Math.max(0, Math.min(100, Math.round((1 - coverageFraction) * 100)));

  return (
    <div className="cf-card p-4 space-y-2.5">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="min-w-0">
          <h3 className="text-[13px] font-semibold uppercase tracking-[0.06em] text-[var(--cf-text-2)]">
            {isSearchMode ? 'Search Matches Over Time' : 'Chat Activity'}
          </h3>
          {chartData.missingRects.length > 0 && (
            <p className="text-[11px] font-medium text-[var(--cf-warning-text)] mt-0.5 tnum">
              {missingPct}% not loaded (shown striped, never plotted as zero)
            </p>
          )}
        </div>

        <div className="flex items-center gap-2">
          {chartData.hasOutlier && (
            <span
              title="Y-axis capped at 95th percentile + 10% headroom so giant bursts don't flatten smaller spikes."
              className="rounded-full bg-[var(--cf-surface-3)] px-2.5 py-1 text-[11px] font-medium text-[var(--cf-text-2)] whitespace-nowrap"
            >
              axis capped
            </span>
          )}
          {hasRange && (
            <div className="cf-recessed inline-flex rounded-full p-0.5 text-[11px] font-semibold">
              <button
                type="button"
                onClick={() => onToggleZoom(true)}
                className={`rounded-full px-2.5 min-h-[30px] cursor-pointer transition-colors ${
                  chartZoomToTimeframe
                    ? 'bg-[var(--cf-surface-2)] text-[var(--cf-text-1)] shadow-sm'
                    : 'text-[var(--cf-text-2)]'
                }`}
              >
                Zoomed
              </button>
              <button
                type="button"
                onClick={() => onToggleZoom(false)}
                className={`rounded-full px-2.5 min-h-[30px] cursor-pointer transition-colors ${
                  !chartZoomToTimeframe
                    ? 'bg-[var(--cf-surface-2)] text-[var(--cf-text-1)] shadow-sm'
                    : 'text-[var(--cf-text-2)]'
                }`}
              >
                Full
              </button>
            </div>
          )}
        </div>
      </div>

      <div className="relative w-full overflow-hidden">
        <svg
          viewBox={`0 0 ${viewBoxW} ${viewBoxH}`}
          className="w-full h-auto block select-none"
          role="img"
          aria-label="Chat activity spike chart"
        >
          <defs>
            <linearGradient id="cf-chart-area" x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" stopColor="var(--cf-accent-start)" stopOpacity="0.28" />
              <stop offset="100%" stopColor="var(--cf-accent-end)" stopOpacity="0.02" />
            </linearGradient>
            <linearGradient id="cf-chart-line" x1="0" y1="0" x2="1" y2="0">
              <stop offset="0%" stopColor="var(--cf-accent-start)" />
              <stop offset="100%" stopColor="var(--cf-accent-end)" />
            </linearGradient>
            <pattern
              id="cf-not-loaded-hatch"
              width="8"
              height="8"
              patternTransform="rotate(45 0 0)"
              patternUnits="userSpaceOnUse"
            >
              <line x1="0" y1="0" x2="0" y2="8" stroke="var(--cf-warning)" strokeWidth="2.2" strokeOpacity="0.35" />
            </pattern>
          </defs>

          {/* Horizontal subtle gridlines */}
          {[0, 0.5, 1].map((frac) => {
            const gy = topPad + frac * plotH;
            return (
              <line
                key={frac}
                x1={leftPad}
                y1={gy}
                x2={leftPad + plotW}
                y2={gy}
                stroke="var(--cf-hairline)"
                strokeWidth={1}
                strokeDasharray={frac === 1 ? undefined : '4 4'}
              />
            );
          })}

          {/* Unloaded / missing sections marked explicitly as "not loaded" */}
          {chartData.missingRects.map((rect, idx) => (
            <g key={idx}>
              <rect
                x={rect.x}
                y={topPad}
                width={rect.w}
                height={plotH}
                fill="url(#cf-not-loaded-hatch)"
                rx={4}
              />
              {rect.w >= 64 && (
                <text
                  x={rect.x + rect.w / 2}
                  y={topPad + plotH / 2 + 4}
                  textAnchor="middle"
                  fontSize="11"
                  fontWeight="600"
                  fill="var(--cf-warning-text)"
                >
                  not loaded
                </text>
              )}
            </g>
          ))}

          {/* Activity area fill & line (split across missing gaps) */}
          {chartData.areaPaths.map((d, idx) => (
            <path key={`a-${idx}`} d={d} fill="url(#cf-chart-area)" />
          ))}
          {chartData.segments.map((d, idx) => (
            <path
              key={`l-${idx}`}
              d={d}
              fill="none"
              stroke="url(#cf-chart-line)"
              strokeWidth={2}
              strokeLinejoin="round"
              strokeLinecap="round"
            />
          ))}

          {/* Clipped cap marker (value exceeded p95 * 1.10 Y-axis ceiling) */}
          {chartData.hasOutlier && chartData.outlierX !== null && (
            <g>
              <line
                x1={Math.max(leftPad, chartData.outlierX - 8)}
                x2={Math.min(leftPad + plotW, chartData.outlierX + 8)}
                y1={topPad}
                y2={topPad}
                stroke="var(--cf-accent-start)"
                strokeWidth={2.5}
                strokeLinecap="round"
              />
              {(() => {
                const boxW = 46;
                const boxH = 18;
                const bx = Math.max(
                  leftPad,
                  Math.min(leftPad + plotW - boxW, chartData.outlierX + 8)
                );
                const by = topPad + 5;
                return (
                  <>
                    <rect
                      x={bx}
                      y={by}
                      width={boxW}
                      height={boxH}
                      rx={6}
                      fill="var(--cf-surface-3)"
                      opacity={0.95}
                    />
                    <text
                      x={bx + boxW / 2}
                      y={by + 12.5}
                      textAnchor="middle"
                      fontSize="10"
                      fontWeight="600"
                      fill="var(--cf-text-2)"
                    >
                      clipped
                    </text>
                  </>
                );
              })()}
            </g>
          )}

          {/* Active peak vertical crosshair & tooltip pill pinned above top gridline */}
          {activePeak && activeX !== null && activeIdx !== null && (
            <g pointerEvents="none">
              <line
                x1={activeX}
                y1={topPad}
                x2={activeX}
                y2={baselineY}
                stroke={heatScoreColor(activePeak.score)}
                strokeOpacity={0.7}
                strokeWidth={1.5}
                strokeDasharray="4 4"
              />
              {(() => {
                const isTop = highestIdx === activeIdx;
                const label = `${isTop ? '★ ' : ''}#${activeIdx + 1} · ${formatTimestamp(activePeak.t)} · ${formatScore(activePeak.score)}x`;
                const boxW = Math.min(plotW, Math.max(126, label.length * 6.9 + 20));
                const boxH = 22;
                const bx = Math.max(leftPad, Math.min(viewBoxW - rightPad - boxW, activeX - boxW / 2));
                const by = Math.max(2, topPad - boxH - 6);
                return (
                  <>
                    <rect
                      x={bx}
                      y={by}
                      width={boxW}
                      height={boxH}
                      rx={10}
                      fill="var(--cf-cta-bg)"
                    />
                    <text
                      x={bx + boxW / 2}
                      y={by + 14.5}
                      textAnchor="middle"
                      fontSize="11"
                      fontWeight="600"
                      fill="var(--cf-cta-fg)"
                    >
                      {label}
                    </text>
                  </>
                );
              })()}
            </g>
          )}

          {/* Interactive Peak Dots */}
          {peaks.map((p, idx) => {
            if (p.t < visStartSec - bucketSec || p.t > visEndSec + bucketSec) return null;
            const frac = Math.max(0, Math.min(1, (p.t - visStartSec) / visSpanSec));
            const px = leftPad + frac * plotW;
            const clampedVal = Math.min(p.msgs, chartData.axisMax);
            const py = baselineY - (clampedVal / chartData.axisMax) * plotH;
            const isSelected = selectedPeakIndex === idx;
            const isHighest = highestIdx === idx;
            const dotColor = heatScoreColor(p.score);

            return (
              <g
                key={`${p.t}-${idx}`}
                role="button"
                tabIndex={0}
                aria-label={`Select peak #${idx + 1} at ${formatTimestamp(p.t)}, ${p.msgs} messages, ${formatScore(p.score)}x${isHighest ? ', highest scoring peak' : ''}`}
                className="cursor-pointer outline-none"
                onClick={() => onSelectPeak(idx)}
                onMouseEnter={() => setHoveredIdx(idx)}
                onMouseLeave={() => setHoveredIdx(null)}
                onFocus={() => setHoveredIdx(idx)}
                onBlur={() => setHoveredIdx(null)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter' || e.key === ' ') {
                    e.preventDefault();
                    onSelectPeak(idx);
                  } else if (e.key === 'ArrowRight' && idx < peaks.length - 1) {
                    e.preventDefault();
                    onSelectPeak(idx + 1);
                  } else if (e.key === 'ArrowLeft' && idx > 0) {
                    e.preventDefault();
                    onSelectPeak(idx - 1);
                  }
                }}
              >
                {/* Invisible generous hit target */}
                <circle cx={px} cy={py} r={14} fill="transparent" />
                {isSelected && (
                  <circle cx={px} cy={py} r={9.5} fill={dotColor} fillOpacity={0.22} />
                )}
                {isHighest && (
                  <circle
                    cx={px}
                    cy={py}
                    r={isSelected ? 7 : 6}
                    fill="none"
                    stroke="var(--cf-top-peak-end)"
                    strokeWidth={1.8}
                  />
                )}
                <circle
                  cx={px}
                  cy={py}
                  r={isSelected ? 5 : 4}
                  fill="var(--cf-surface-2)"
                  stroke={dotColor}
                  strokeWidth={isSelected ? 3 : 2.2}
                />
              </g>
            );
          })}

          {/* Time axis ticks */}
          {[0, 1 / 3, 2 / 3, 1].map((frac, idx) => {
            const sec = visStartSec + visSpanSec * frac;
            const x = leftPad + frac * plotW;
            const anchor = idx === 0 ? 'start' : idx === 3 ? 'end' : 'middle';
            return (
              <text
                key={idx}
                x={x}
                y={viewBoxH - 8}
                textAnchor={anchor}
                fontSize="11"
                fontWeight="500"
                fill="var(--cf-text-2)"
              >
                {hms(sec)}
              </text>
            );
          })}
        </svg>
      </div>
    </div>
  );
}
