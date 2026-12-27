import type { Peak, TimeInterval } from './types.ts';

export interface ChartAxisScale {
  axisMax: number;
  hasOutlier: boolean;
}

/**
 * Matches SpikeGraphCard.kt computePercentileAxisMax:
 * Scales the Y-axis to the 95th percentile of non-zero plotted values + 10% headroom
 * so a massive raid/arrival burst doesn't flatten the rest of the chart.
 */
export function computePercentileAxisMax(samples: number[], peaks: Peak[]): ChartAxisScale {
  const plotted: number[] = [];
  for (const s of samples) {
    if (s > 0) plotted.push(s);
  }
  for (const p of peaks) {
    if (p.msgs > 0) plotted.push(p.msgs);
  }
  if (plotted.length === 0) {
    return { axisMax: 1, hasOutlier: false };
  }
  plotted.sort((a, b) => a - b);
  const rawMax = plotted[plotted.length - 1];
  const p95Index = Math.max(0, Math.min(plotted.length - 1, Math.floor((plotted.length - 1) * 0.95)));
  const p95Value = Math.max(1, plotted[p95Index]);
  const scaledMax = Math.max(1, p95Value * 1.1);
  return {
    axisMax: scaledMax,
    hasOutlier: rawMax > scaledMax,
  };
}

/**
 * Matches SpikeGraphCard.kt downsampleCountsMaxPool:
 * Max-pools a slice of bucket counts into at most `maxBuckets` points so spikes remain visible.
 */
export function downsampleCountsMaxPool(
  counts: number[],
  sliceStart = 0,
  sliceEnd = counts.length,
  maxBuckets = 240
): number[] {
  if (counts.length === 0) return [];
  const safeStart = Math.max(0, Math.min(counts.length - 1, sliceStart));
  const safeEnd = Math.max(safeStart + 1, Math.min(counts.length, sliceEnd));
  const span = safeEnd - safeStart;
  if (span <= maxBuckets) {
    return counts.slice(safeStart, safeEnd);
  }
  const result: number[] = [];
  const step = span / maxBuckets;
  for (let i = 0; i < maxBuckets; i++) {
    const start = safeStart + Math.max(0, Math.min(span - 1, Math.floor(i * step)));
    const end = safeStart + Math.max(start - safeStart + 1, Math.min(span, Math.floor((i + 1) * step)));
    let bucketMax = 0;
    for (let j = start; j < end; j++) {
      if (counts[j] > bucketMax) bucketMax = counts[j];
    }
    result.push(bucketMax);
  }
  return result;
}

/**
 * Finds the index of the highest-scoring peak (breaking ties by message count, then earlier timestamp).
 * Because Android numbers peaks chronologically (#1, #2, ...), we visually badge this peak separately.
 */
export function findHighestScoringPeakIndex(peaks: Peak[]): number | null {
  if (peaks.length === 0) return null;
  let bestIdx = 0;
  for (let i = 1; i < peaks.length; i++) {
    const curr = peaks[i];
    const best = peaks[bestIdx];
    if (
      curr.score > best.score ||
      (curr.score === best.score && curr.msgs > best.msgs)
    ) {
      bestIdx = i;
    }
  }
  return bestIdx;
}

export function isTimeInMissingInterval(sec: number, missing: TimeInterval[] | undefined): boolean {
  if (!missing || missing.length === 0) return false;
  for (const iv of missing) {
    if (sec >= iv.startSec && sec < iv.endSec) return true;
  }
  return false;
}

export function clipIntervalsToWindow(
  intervals: TimeInterval[] | undefined,
  winStart: number,
  winEnd: number
): TimeInterval[] {
  if (!intervals || intervals.length === 0 || winEnd <= winStart) return [];
  const out: TimeInterval[] = [];
  for (const iv of intervals) {
    const s = Math.max(winStart, iv.startSec);
    const e = Math.min(winEnd, iv.endSec);
    if (e > s) out.push({ startSec: s, endSec: e });
  }
  return out;
}
