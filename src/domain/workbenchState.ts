import {
  isTimeframeBoundedInside,
  type BatchClipTarget,
  type ChatData,
  type ClipQueueJob,
  type Peak,
  type TimeframeRange,
  type TuneParams,
  type VodInfo,
} from './types.ts';

export const UNIFIED_HISTORY_LIMIT_OPTIONS = [5, 10, 20, 25, 50, 0] as const;

export type BatchSourceMode = 'remote_vod' | 'local_file' | 'none';

/**
 * Deterministic identity key for a Peak across rank-sort vs chronological re-ordering.
 */
export function getPeakSelectionKey(peak: Peak): string {
  return `${peak.t}:${peak.msgs}:${Math.round(peak.score * 100)}`;
}

export function resolveSelectedPeakIndex(
  moments: Peak[],
  selectedKey: string | null
): number | null {
  if (!selectedKey) return null;
  const idx = moments.findIndex((p) => getPeakSelectionKey(p) === selectedKey);
  return idx >= 0 ? idx : null;
}

export function resolveSelectedIndicesSet(
  moments: Peak[],
  selectedKeys: Set<string>
): Set<number> {
  const out = new Set<number>();
  if (selectedKeys.size === 0) return out;
  for (let i = 0; i < moments.length; i++) {
    if (selectedKeys.has(getPeakSelectionKey(moments[i]))) {
      out.add(i);
    }
  }
  return out;
}

export function buildBatchTargetsFromKeys(
  moments: Peak[],
  selectedKeys: Set<string>
): BatchClipTarget[] {
  const out: BatchClipTarget[] = [];
  for (let idx = 0; idx < moments.length; idx++) {
    const p = moments[idx];
    if (!selectedKeys.has(getPeakSelectionKey(p))) continue;
    out.push({
      peakIndex: idx,
      rank: idx + 1,
      peakTimestampSec: p.t,
      startSec: p.start,
      endSec: p.end,
    });
  }
  return out;
}

/**
 * True when chatData was fetched for only a sub-range and the requested timeframe
 * now extends outside what was downloaded from Twitch.
 */
export function needsReanalyzeAfterTimeframeChange(
  range: TimeframeRange,
  chatData: ChatData | null
): boolean {
  if (!chatData) return false;
  const isPartial =
    chatData.fetchedStartSec !== null || chatData.fetchedEndSec !== null;
  if (!isPartial) return false;
  return !isTimeframeBoundedInside(range, chatData);
}

/**
 * True if applying settings only altered non-detection fields (history limit,
 * fast landscape mode, or fetch-only-timeframe flag) so cached peaks do not
 * need to be re-scored or re-selected.
 */
export function didDetectionParamsChange(a: TuneParams, b: TuneParams): boolean {
  return (
    a.smartFilter !== b.smartFilter ||
    a.top !== b.top ||
    a.autoBucket !== b.autoBucket ||
    (!a.autoBucket && a.bucket !== b.bucket) ||
    a.gap !== b.gap ||
    a.maxGap !== b.maxGap ||
    a.before !== b.before ||
    a.after !== b.after ||
    a.clampToTimeframe !== b.clampToTimeframe
  );
}

export interface NumericFieldDraft {
  top: string;
  autoBucket: boolean;
  bucket: string;
  gap: string;
  maxGap: string;
  before: string;
  after: string;
}

export interface SettingsValidationResult {
  valid: boolean;
  parsed: {
    top: number;
    bucket: number;
    gap: number;
    maxGap: number;
    before: number;
    after: number;
  };
  errors: Partial<Record<'top' | 'bucket' | 'gap' | 'maxGap' | 'before' | 'after', string>>;
}

function parseStrictNonNegativeInt(
  raw: string,
  min: number,
  max: number
): { ok: true; value: number } | { ok: false; error: string } {
  const trimmed = raw.trim();
  if (!trimmed || !/^\d+$/.test(trimmed)) {
    return { ok: false, error: `Enter a whole number (${min} or higher).` };
  }
  const n = Number.parseInt(trimmed, 10);
  if (!Number.isFinite(n) || n < min || n > max) {
    return { ok: false, error: `Must be between ${min} and ${max}.` };
  }
  return { ok: true, value: n };
}

export function validateNumericTuneDraft(
  draft: NumericFieldDraft,
  fallbackBucket: number
): SettingsValidationResult {
  const errors: SettingsValidationResult['errors'] = {};

  const topR = parseStrictNonNegativeInt(draft.top, 1, 200);
  if (!topR.ok) errors.top = topR.error;

  const bucketR = draft.autoBucket
    ? ({ ok: true, value: Math.max(1, fallbackBucket) } as const)
    : parseStrictNonNegativeInt(draft.bucket, 1, 600);
  if (!bucketR.ok) errors.bucket = bucketR.error;

  const gapR = parseStrictNonNegativeInt(draft.gap, 0, 3600);
  if (!gapR.ok) errors.gap = gapR.error;

  const maxGapR = parseStrictNonNegativeInt(draft.maxGap, 0, 7200);
  if (!maxGapR.ok) errors.maxGap = maxGapR.error;

  const beforeR = parseStrictNonNegativeInt(draft.before, 0, 600);
  if (!beforeR.ok) errors.before = beforeR.error;

  const afterR = parseStrictNonNegativeInt(draft.after, 0, 600);
  if (!afterR.ok) errors.after = afterR.error;

  return {
    valid: Object.keys(errors).length === 0,
    parsed: {
      top: topR.ok ? topR.value : 10,
      bucket: bucketR.ok ? bucketR.value : Math.max(1, fallbackBucket),
      gap: gapR.ok ? gapR.value : 90,
      maxGap: maxGapR.ok ? maxGapR.value : 0,
      before: beforeR.ok ? beforeR.value : 20,
      after: afterR.ok ? afterR.value : 10,
    },
    errors,
  };
}

export function resolveBatchSourceMode(
  vodInfo: VodInfo | null,
  localFile: File | null
): BatchSourceMode {
  if (vodInfo) return 'remote_vod';
  if (localFile) return 'local_file';
  return 'none';
}

export function findPreferredPeakAfterRescore(
  moments: Peak[],
  prevSelectedKey: string | null
): { peak: Peak; index: number } | null {
  if (moments.length === 0) return null;
  if (prevSelectedKey) {
    const exactIdx = moments.findIndex((p) => getPeakSelectionKey(p) === prevSelectedKey);
    if (exactIdx >= 0) return { peak: moments[exactIdx], index: exactIdx };
    const prevTStr = prevSelectedKey.split(':')[0];
    const prevT = Number.parseFloat(prevTStr);
    if (Number.isFinite(prevT)) {
      let bestIdx = 0;
      let bestDist = Math.abs(moments[0].t - prevT);
      for (let i = 1; i < moments.length; i++) {
        const d = Math.abs(moments[i].t - prevT);
        if (d < bestDist) {
          bestDist = d;
          bestIdx = i;
        }
      }
      if (bestDist <= 30) {
        return { peak: moments[bestIdx], index: bestIdx };
      }
    }
  }
  return { peak: moments[0], index: 0 };
}

export function buildVodStubFromQueueJob(job: ClipQueueJob): VodInfo | null {
  if (job.sourceType !== 'remote_vod' || !/^\d{1,12}$/.test(job.vodId)) {
    return null;
  }
  return {
    vodId: job.vodId,
    title: job.vodTitle || `VOD ${job.vodId}`,
    channelName: job.channelName,
    thumbnailUrl: job.thumbnailUrl,
    lengthSeconds: 0,
  };
}
