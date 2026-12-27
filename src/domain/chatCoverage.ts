import type { ChatMessage, TimeInterval } from './types.ts';

export interface ChatChunkPlan {
  index: number;
  startSec: number;
  targetEndSec: number;
  stopAfterSec: number;
  hasUpperBound: boolean;
}

export interface ChatPageMessage {
  id: string;
  offsetSec: number;
  userId: string;
  userHash: number;
  hasEmote: boolean;
  text: string;
}

export interface ChatPageResponse {
  messages: ChatPageMessage[];
  lastCursor: string | null;
  hasNextPage: boolean;
  lastOffsetSec: number | null;
}

export interface NextChunkStep {
  done: boolean;
  nextCursor: string | null;
  nextOffsetSec: number | null;
  newStallCount: number;
  reachedTarget: boolean;
  loadedEndSec: number;
}

/**
 * Matches ChatFetcher.kt worker count rules:
 * <= 300s -> 1, <= 1800s -> 3, <= 7200s -> 5, else -> 8.
 */
export function planChatChunks(
  fetchStart: number,
  fetchEnd: number,
  hasBoundedEnd: boolean
): ChatChunkPlan[] {
  const start = Math.max(0, fetchStart);
  const end = Math.max(start + 1, fetchEnd);
  const spanLen = end - start;

  const workerCount =
    spanLen <= 300 ? 1 : spanLen <= 1800 ? 3 : spanLen <= 7200 ? 5 : 8;

  if (workerCount === 1) {
    return [
      {
        index: 0,
        startSec: Math.floor(start),
        targetEndSec: end,
        stopAfterSec: hasBoundedEnd ? end : Number.POSITIVE_INFINITY,
        hasUpperBound: hasBoundedEnd,
      },
    ];
  }

  const step = spanLen / workerCount;
  const chunks: ChatChunkPlan[] = [];
  for (let idx = 0; idx < workerCount; idx++) {
    const rawStart = Math.floor(start + idx * step);
    const chunkStart = idx === 0 ? Math.floor(start) : Math.max(Math.floor(start), rawStart - 2);
    const isLast = idx === workerCount - 1;
    const targetEnd = isLast ? end : start + (idx + 1) * step;
    const stopAfter = isLast && !hasBoundedEnd ? Number.POSITIVE_INFINITY : targetEnd + (isLast ? 0 : 2);
    chunks.push({
      index: idx,
      startSec: chunkStart,
      targetEndSec: targetEnd,
      stopAfterSec: stopAfter,
      hasUpperBound: !isLast || hasBoundedEnd,
    });
  }
  return chunks;
}

/**
 * Merges overlapping or adjacent time intervals (with small tolerance) and returns sorted disjoint intervals.
 */
export function mergeIntervals(intervals: TimeInterval[], toleranceSec = 2): TimeInterval[] {
  const valid = intervals
    .filter((iv) => Number.isFinite(iv.startSec) && Number.isFinite(iv.endSec) && iv.endSec > iv.startSec)
    .map((iv) => ({ startSec: Math.max(0, iv.startSec), endSec: Math.max(0, iv.endSec) }))
    .sort((a, b) => a.startSec - b.startSec);

  if (valid.length === 0) return [];
  const merged: TimeInterval[] = [{ ...valid[0] }];
  for (let i = 1; i < valid.length; i++) {
    const curr = valid[i];
    const prev = merged[merged.length - 1];
    if (curr.startSec <= prev.endSec + toleranceSec) {
      if (curr.endSec > prev.endSec) prev.endSec = curr.endSec;
    } else {
      merged.push({ ...curr });
    }
  }
  return merged;
}

/**
 * Computes intervals within [spanStart, spanEnd] that are NOT covered by `loadedIntervals`.
 */
export function computeMissingIntervals(
  spanStart: number,
  spanEnd: number,
  loadedIntervals: TimeInterval[],
  toleranceSec = 2
): TimeInterval[] {
  const lo = Math.max(0, spanStart);
  const hi = Math.max(lo, spanEnd);
  if (hi <= lo) return [];
  const merged = mergeIntervals(loadedIntervals, toleranceSec);
  const missing: TimeInterval[] = [];
  let cursor = lo;
  for (const iv of merged) {
    if (iv.endSec <= cursor) continue;
    if (iv.startSec > cursor + toleranceSec) {
      missing.push({ startSec: cursor, endSec: Math.min(hi, iv.startSec) });
    }
    cursor = Math.max(cursor, iv.endSec);
    if (cursor >= hi - toleranceSec) break;
  }
  if (cursor < hi - toleranceSec) {
    missing.push({ startSec: cursor, endSec: hi });
  }
  return missing;
}

export function computeCoverageFraction(
  spanStart: number,
  spanEnd: number,
  loadedIntervals: TimeInterval[],
  toleranceSec = 2
): number {
  const total = spanEnd - spanStart;
  if (total <= 0) return loadedIntervals.length > 0 ? 1 : 0;
  const missing = computeMissingIntervals(spanStart, spanEnd, loadedIntervals, toleranceSec);
  const missingSum = missing.reduce((acc, iv) => acc + Math.max(0, iv.endSec - iv.startSec), 0);
  return Math.max(0, Math.min(1, 1 - missingSum / total));
}

/**
 * Stable deduplication key: prefers Twitch message ID, otherwise falls back to composite
 * `offsetSec|userHash|text` so overlapping chunks never duplicate messages without IDs.
 */
export function messageDedupKey(msg: Pick<ChatMessage, 'id' | 'offsetSec' | 'userHash' | 'text'>): string {
  if (msg.id && msg.id.length > 0) return `id:${msg.id}`;
  return `fb:${msg.offsetSec.toFixed(3)}|${msg.userHash}|${msg.text}`;
}

export function deduplicateAndSortMessages(messages: ChatMessage[]): ChatMessage[] {
  const seen = new Map<string, ChatMessage>();
  for (let i = 0; i < messages.length; i++) {
    const m = messages[i];
    const key = messageDedupKey(m);
    if (!seen.has(key)) {
      seen.set(key, m);
    }
  }
  const out = [...seen.values()];
  out.sort((a, b) => a.offsetSec - b.offsetSec);
  return out;
}

/**
 * Decides the next pagination step for a chunk — fixing the Android ChatFetcher.kt bug where
 * `fetchSlice` stopped early on `hasNextPage=false` or `cursor=null` before reaching `targetEndSec`.
 *
 * If cursor pagination terminates before `targetEndSec`, we advance `offsetSec = Math.floor(lastOffset) + 1`
 * to continue paging until the next chunk's start (guarded against empty/stalled responses).
 */
export function computeNextChunkStep(params: {
  currentOffsetSec: number;
  targetEndSec: number;
  stopAfterSec: number;
  page: ChatPageResponse;
  pageAddedCount: number;
  stallCount: number;
  maxStalls?: number;
  emptyAdvanceSec?: number;
  maxOffsetJumpWithoutData?: number;
}): NextChunkStep {
  const maxStalls = params.maxStalls ?? 4;
  const lastOffset = params.page.lastOffsetSec;
  const effectiveOffset =
    lastOffset !== null && Number.isFinite(lastOffset)
      ? Math.max(params.currentOffsetSec, lastOffset)
      : params.currentOffsetSec;

  // Did we cross into the next chunk or end of requested span?
  if (
    lastOffset !== null &&
    Number.isFinite(params.stopAfterSec) &&
    lastOffset >= params.stopAfterSec
  ) {
    return {
      done: true,
      nextCursor: null,
      nextOffsetSec: null,
      newStallCount: 0,
      reachedTarget: true,
      loadedEndSec: Math.min(params.targetEndSec, Math.max(params.currentOffsetSec, lastOffset)),
    };
  }

  // Normal cursor continuation
  if (params.page.hasNextPage && params.page.lastCursor && params.page.messages.length > 0) {
    const madeProgress =
      params.pageAddedCount > 0 ||
      (lastOffset !== null && lastOffset > params.currentOffsetSec);
    const nextStalls = madeProgress ? 0 : params.stallCount + 1;
    if (nextStalls > maxStalls) {
      return {
        done: true,
        nextCursor: null,
        nextOffsetSec: null,
        newStallCount: nextStalls,
        reachedTarget: effectiveOffset >= params.targetEndSec - 2,
        loadedEndSec: Math.min(params.targetEndSec, effectiveOffset),
      };
    }
    return {
      done: false,
      nextCursor: params.page.lastCursor,
      nextOffsetSec: null,
      newStallCount: nextStalls,
      reachedTarget: false,
      loadedEndSec: Math.min(params.targetEndSec, effectiveOffset),
    };
  }

  // Bug-fix fallback: Twitch reported hasNextPage=false or missing cursor BEFORE targetEndSec.
  // Advance by offsetSec to resume past any gap or early cursor stop.
  if (Number.isFinite(params.targetEndSec) && effectiveOffset < params.targetEndSec - 2) {
    // If the page returned messages, advance right past the last message timestamp.
    if (params.page.messages.length > 0 && lastOffset !== null && lastOffset >= params.currentOffsetSec) {
      const nextOff = Math.floor(lastOffset) + 1;
      if (nextOff > params.currentOffsetSec && nextOff < params.targetEndSec) {
        return {
          done: false,
          nextCursor: null,
          nextOffsetSec: nextOff,
          newStallCount: 0,
          reachedTarget: false,
          loadedEndSec: Math.min(params.targetEndSec, lastOffset),
        };
      }
    }

    // Empty page before targetEnd: probe forward cautiously to skip quiet gaps, up to maxStalls.
    const nextStalls = params.stallCount + 1;
    if (nextStalls <= maxStalls) {
      const jump = params.emptyAdvanceSec ?? Math.max(30, Math.min(180, Math.floor((params.targetEndSec - effectiveOffset) / 4)));
      const nextOff = Math.floor(effectiveOffset + jump);
      if (nextOff < params.targetEndSec && (!params.maxOffsetJumpWithoutData || jump <= params.maxOffsetJumpWithoutData)) {
        return {
          done: false,
          nextCursor: null,
          nextOffsetSec: nextOff,
          newStallCount: nextStalls,
          reachedTarget: false,
          loadedEndSec: Math.min(params.targetEndSec, effectiveOffset),
        };
      }
    }

    return {
      done: true,
      nextCursor: null,
      nextOffsetSec: null,
      newStallCount: nextStalls,
      reachedTarget: false,
      loadedEndSec: Math.min(params.targetEndSec, effectiveOffset),
    };
  }

  return {
    done: true,
    nextCursor: null,
    nextOffsetSec: null,
    newStallCount: 0,
    reachedTarget: true,
    loadedEndSec: Math.min(params.targetEndSec, Math.max(params.currentOffsetSec, effectiveOffset)),
  };
}
