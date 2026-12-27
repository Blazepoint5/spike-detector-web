import {
  computeCoverageFraction,
  computeMissingIntervals,
  computeNextChunkStep,
  deduplicateAndSortMessages,
  mergeIntervals,
  messageDedupKey,
  planChatChunks,
  type ChatChunkPlan,
  type ChatPageResponse,
} from '../domain/chatCoverage.ts';
import type { ChatData, ChatMessage, TimeInterval, VodInfo } from '../domain/types.ts';

export interface ChunkLoadState {
  plan: ChatChunkPlan;
  status: 'pending' | 'loading' | 'done' | 'failed' | 'cancelled';
  cursor: string | null;
  offsetSec: number;
  loadedEndSec: number;
  pagesFetched: number;
  messageCount: number;
  error?: string;
}

export interface ChatLoadProgress {
  messageCount: number;
  loadedChunks: number;
  totalChunks: number;
  failedChunks: number;
  coverageFraction: number;
  maxOffsetSec: number;
  loadedIntervals: TimeInterval[];
  missingIntervals: TimeInterval[];
  statusText: string;
}

export interface ChatLoadSession {
  vodInfo: VodInfo;
  fetchStart: number;
  fetchEnd: number;
  isPartial: boolean;
  chunks: ChunkLoadState[];
  messages: ChatMessage[];
  seenKeys: Set<string>;
}

async function fetchChatPage(
  vodId: string,
  offsetSec: number | null,
  cursor: string | null,
  signal: AbortSignal
): Promise<ChatPageResponse> {
  let attempt = 0;
  while (true) {
    if (signal.aborted) {
      throw new DOMException('Cancelled', 'AbortError');
    }
    try {
      const resp = await fetch('/api/twitch/chat-page', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ vodId, offsetSec, cursor }),
        signal,
      });
      const data = (await resp.json().catch(() => ({}))) as Partial<ChatPageResponse> & {
        error?: string;
        emptyPage?: boolean;
      };
      if (!resp.ok) {
        if ((resp.status >= 500 || resp.status === 429) && attempt < 4) {
          attempt++;
          await new Promise((r) => setTimeout(r, 450 * attempt));
          continue;
        }
        throw new Error(data.error || `Chat page failed (HTTP ${resp.status})`);
      }
      return {
        messages: Array.isArray(data.messages) ? data.messages : [],
        lastCursor: typeof data.lastCursor === 'string' ? data.lastCursor : null,
        hasNextPage: Boolean(data.hasNextPage),
        lastOffsetSec: typeof data.lastOffsetSec === 'number' ? data.lastOffsetSec : null,
      };
    } catch (err) {
      if (err instanceof DOMException && err.name === 'AbortError') throw err;
      if (attempt < 4) {
        attempt++;
        await new Promise((r) => setTimeout(r, 500 * attempt));
        continue;
      }
      throw err instanceof Error ? err : new Error('Failed to load chat page');
    }
  }
}

export function createChatLoadSession(
  vodInfo: VodInfo,
  rangeStartSec: number | null,
  rangeEndSec: number | null
): ChatLoadSession {
  const totalLen = Math.max(0, vodInfo.lengthSeconds);
  const hasBoundedStart = rangeStartSec !== null && rangeStartSec > 0;
  const hasBoundedEnd = rangeEndSec !== null && (totalLen <= 0 || rangeEndSec < totalLen - 1);

  const fetchStart = hasBoundedStart
    ? Math.max(0, Math.min(Math.max(0, totalLen - 1), rangeStartSec))
    : 0;
  const fetchEnd =
    rangeEndSec !== null
      ? Math.max(
          fetchStart + 1,
          Math.min(totalLen > 0 ? totalLen : Math.max(fetchStart + 1, rangeEndSec), rangeEndSec)
        )
      : Math.max(fetchStart + 1, totalLen);

  const isPartial = hasBoundedStart || hasBoundedEnd;
  const plans = planChatChunks(fetchStart, fetchEnd, hasBoundedEnd);
  const chunks: ChunkLoadState[] = plans.map((plan) => ({
    plan,
    status: 'pending',
    cursor: null,
    offsetSec: plan.startSec,
    loadedEndSec: plan.startSec,
    pagesFetched: 0,
    messageCount: 0,
  }));

  return {
    vodInfo,
    fetchStart,
    fetchEnd,
    isPartial,
    chunks,
    messages: [],
    seenKeys: new Set<string>(),
  };
}

function buildProgress(session: ChatLoadSession, statusOverride?: string): ChatLoadProgress {
  const loadedRaw: TimeInterval[] = [];
  let loadedChunks = 0;
  let failedChunks = 0;
  let maxOffsetSec = session.fetchStart;

  for (const ch of session.chunks) {
    if (ch.loadedEndSec > ch.plan.startSec) {
      loadedRaw.push({ startSec: ch.plan.startSec, endSec: ch.loadedEndSec });
    }
    if (ch.loadedEndSec > maxOffsetSec) maxOffsetSec = ch.loadedEndSec;
    if (ch.status === 'done') loadedChunks++;
    if (ch.status === 'failed' || ch.status === 'cancelled') failedChunks++;
  }

  const loadedIntervals = mergeIntervals(loadedRaw, 3);
  const missingIntervals = computeMissingIntervals(
    session.fetchStart,
    session.fetchEnd,
    loadedIntervals,
    3
  );
  const coverageFraction = computeCoverageFraction(
    session.fetchStart,
    session.fetchEnd,
    loadedIntervals,
    3
  );

  const statusText =
    statusOverride ??
    `Loading chat · ${session.messages.length.toLocaleString()} msgs · ${Math.round(coverageFraction * 100)}%`;

  return {
    messageCount: session.messages.length,
    loadedChunks,
    totalChunks: session.chunks.length,
    failedChunks,
    coverageFraction,
    maxOffsetSec,
    loadedIntervals,
    missingIntervals,
    statusText,
  };
}

export function finalizeChatSession(session: ChatLoadSession): ChatData {
  const progress = buildProgress(session);
  const deduped = deduplicateAndSortMessages(session.messages);
  const times = deduped.map((m) => m.offsetSec);
  const totalLen = Math.max(
    session.vodInfo.lengthSeconds,
    times[times.length - 1] ?? 0
  );

  return {
    times,
    videoLength: totalLen,
    messages: deduped,
    fetchedStartSec: session.isPartial ? session.fetchStart : null,
    fetchedEndSec: session.isPartial ? session.fetchEnd : null,
    loadedIntervals: progress.loadedIntervals,
    missingIntervals: progress.missingIntervals,
    coverageFraction: progress.coverageFraction,
  };
}

export async function runChatLoadSession(
  session: ChatLoadSession,
  signal: AbortSignal,
  onProgress: (progress: ChatLoadProgress) => void,
  onlyFailedOrPending = true
): Promise<{ chatData: ChatData; session: ChatLoadSession; progress: ChatLoadProgress; cancelled: boolean }> {
  const queue = session.chunks.filter((c) =>
    onlyFailedOrPending ? c.status !== 'done' : true
  );
  for (const ch of queue) {
    if (ch.status === 'failed' || ch.status === 'cancelled') {
      ch.status = 'pending';
      ch.error = undefined;
    }
  }

  let cancelled = false;
  const maxConcurrency = Math.min(3, Math.max(1, queue.length));
  let cursorIdx = 0;

  async function runChunk(ch: ChunkLoadState): Promise<void> {
    ch.status = 'loading';
    let stallCount = 0;
    const MAX_PAGES_PER_CHUNK = 500;

    while (ch.pagesFetched < MAX_PAGES_PER_CHUNK) {
      if (signal.aborted) {
        ch.status = 'cancelled';
        cancelled = true;
        return;
      }
      try {
        const page = await fetchChatPage(
          session.vodInfo.vodId,
          ch.cursor ? null : ch.offsetSec,
          ch.cursor,
          signal
        );
        ch.pagesFetched++;

        let addedInPage = 0;
        let reachedUpper = false;
        for (const msg of page.messages) {
          if (ch.plan.hasUpperBound && msg.offsetSec > ch.plan.stopAfterSec) {
            reachedUpper = true;
            break;
          }
          if (msg.offsetSec < session.fetchStart) continue;
          if (session.isPartial && msg.offsetSec > session.fetchEnd) {
            reachedUpper = true;
            break;
          }

          const domainMsg: ChatMessage = {
            id: msg.id || undefined,
            offsetSec: msg.offsetSec,
            userHash: msg.userHash,
            hasEmote: msg.hasEmote,
            text: msg.text,
          };
          const key = messageDedupKey(domainMsg);
          if (!session.seenKeys.has(key)) {
            session.seenKeys.add(key);
            session.messages.push(domainMsg);
            ch.messageCount++;
            addedInPage++;
          }
        }

        if (reachedUpper) {
          ch.loadedEndSec = Math.max(ch.loadedEndSec, ch.plan.targetEndSec);
          ch.status = 'done';
          ch.cursor = null;
          onProgress(buildProgress(session));
          return;
        }

        const nextStep = computeNextChunkStep({
          currentOffsetSec: ch.offsetSec,
          targetEndSec: ch.plan.targetEndSec,
          stopAfterSec: ch.plan.stopAfterSec,
          page,
          pageAddedCount: addedInPage,
          stallCount,
        });

        ch.loadedEndSec = Math.max(ch.loadedEndSec, nextStep.loadedEndSec);
        stallCount = nextStep.newStallCount;

        if (nextStep.done) {
          ch.cursor = null;
          // Only mark done if we actually reached target end or there are no more pages at VOD end
          if (nextStep.reachedTarget || !ch.plan.hasUpperBound) {
            ch.loadedEndSec = Math.max(ch.loadedEndSec, ch.plan.targetEndSec);
            ch.status = 'done';
          } else {
            // Stopped early before chunk boundary -> keep missing interval visible and allow retry
            ch.status = 'failed';
            ch.error = 'Chunk stopped before reaching next section';
          }
          onProgress(buildProgress(session));
          return;
        }

        ch.cursor = nextStep.nextCursor;
        if (nextStep.nextOffsetSec !== null) {
          ch.offsetSec = nextStep.nextOffsetSec;
        }
        onProgress(buildProgress(session));
      } catch (err) {
        if (err instanceof DOMException && err.name === 'AbortError') {
          ch.status = 'cancelled';
          cancelled = true;
          onProgress(buildProgress(session, 'Chat loading cancelled'));
          return;
        }
        ch.status = 'failed';
        ch.error = err instanceof Error ? err.message : 'Chunk load error';
        onProgress(buildProgress(session));
        return;
      }
    }

    ch.status = ch.loadedEndSec >= ch.plan.targetEndSec - 2 ? 'done' : 'failed';
    if (ch.status === 'failed') {
      ch.error = 'Reached page safety limit before chunk end';
    }
    onProgress(buildProgress(session));
  }

  const workers = Array.from({ length: maxConcurrency }, async () => {
    while (!signal.aborted) {
      const idx = cursorIdx++;
      if (idx >= queue.length) break;
      await runChunk(queue[idx]);
    }
  });
  await Promise.all(workers);

  const progress = buildProgress(
    session,
    cancelled
      ? `Cancelled · ${session.messages.length.toLocaleString()} msgs loaded`
      : undefined
  );
  const chatData = finalizeChatSession(session);
  return { chatData, session, progress, cancelled };
}
