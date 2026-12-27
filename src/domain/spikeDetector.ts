import {
  MIN_TIMEFRAME_SEC,
  javaStringHashCode,
  type Analysis,
  type ChatData,
  type ChatMessage,
  type Peak,
  type TimeframeRange,
} from './types.ts';
import { hms } from './timeFormat.ts';

const SPACE_REGEX = /\s+/g;
const TOKEN_SPLIT = /[^a-z0-9']+/;

const GIVEAWAY_PHRASES = [
  'giveaway', 'pick me', 'choose me', 'me pls', 'please me', 'hope i win',
  'good luck', 'gl everyone', 'gl all', 'my user', 'username', 'roblox',
  'count me', 'entered', 'free robux', 'drop your',
];

const CLIP_IT_PHRASES = ['clip it', 'clip that', 'clipped', 'clipp'];

const FUNNY_WORDS = new Set([
  'kekw', 'lul', 'lulw', 'omegalul', 'lmao', 'lmfao', 'haha', 'hahaha',
  'hahahaha', 'icant', 'pepelaugh', '4head', 'dead', 'crying', 'hilarious',
]);

const HYPE_WORDS = new Set([
  'pog', 'poggers', 'pogu', 'pogchamp', 'holy', 'insane', 'crazy', 'noway',
  'omg', 'wtf', 'goat', 'clutch', 'cinema', 'peak', 'w', 'ww', 'www', 'wwww',
  'fire', 'goated', 'unreal', 'legendary', 'massive', 'huge',
]);

const SHOCK_WORDS = new Set([
  'monkas', 'monkaw', 'huh', 'ayo', 'ayoo', 'nah', 'bruh', 'rip', 'oof',
  'scuffed', 'pepehands', 'notlikethis', 'l', 'll', 'lll', 'f', 'cooked', 'yikes', 'bro',
  'no', 'noo', 'nooo', 'noooo',
]);

const REACTION_WORDS = new Set([
  ...FUNNY_WORDS,
  ...HYPE_WORDS,
  ...SHOCK_WORDS,
  'clip', 'clipped', 'yes', 'no way', 'lets go',
]);

const STOP_WORDS = new Set([
  'the', 'and', 'that', 'this', 'for', 'you', 'are', 'was', 'with', 'have',
  'not', 'but', 'what', 'just', 'its', "it's", 'your', 'can', 'all', 'get',
  'out', 'got', 'how', 'why', 'she', 'him', 'his', 'her', 'they', 'them',
  'from', 'into', 'about', 'like', 'here', 'there', 'when', 'who', 'did',
  'does', 'will', 'been', 'has', 'had', 'one', 'two', 'too', 'very',
]);

const GREET_CORE = /^(h+i+|h+e+y+|he+l+o+|hola|o7|gm|gn|wb|welcome)[!.,]*$/;
const GREET_FILLER = new Set(['chat', 'guys', 'everyone', 'all', 'boys', 'fam', 'again', 'back']);

export function parseVodId(input: string): string {
  const s = input.trim();
  const urlMatch = s.match(/videos\/(\d+)/);
  if (urlMatch) {
    if (urlMatch[1].length > 12) {
      throw new Error('That looks like two VOD IDs stuck together. Clear the box and paste one.');
    }
    return urlMatch[1];
  }
  if (s.length > 0 && /^\d+$/.test(s)) {
    if (s.length > 12) {
      throw new Error('That looks like two VOD IDs stuck together. Clear the box and paste one.');
    }
    return s;
  }
  throw new Error(`Could not find a VOD id in: ${input}`);
}

export function isGreeting(norm: string): boolean {
  const toks = norm.split(' ').filter((t) => t.length > 0);
  if (toks.length === 0 || toks.length > 3) return false;
  if (!toks.some((t) => GREET_CORE.test(t))) return false;
  if (toks.some((t) => REACTION_WORDS.has(t))) return false;
  const unknown = toks.filter((t) => !GREET_CORE.test(t) && !GREET_FILLER.has(t)).length;
  return unknown <= 1;
}

export function isSpamOrGiveaway(norm: string): boolean {
  if (norm.length === 0) return false;
  if (norm.startsWith('!')) return true;
  if (norm === 'im in' || norm === "i'm in") return true;
  if (norm === 'me' || norm === 'mememe' || norm === 'y' || norm === 'n') return true;
  if (norm.length <= 3 && /^\d+$/.test(norm)) return true;
  if (norm.length === 1 && norm >= 'a' && norm <= 'z' && norm !== 'w' && norm !== 'l' && norm !== 'f') {
    return true;
  }
  if (norm.startsWith('@') && !norm.includes(' ')) return true;
  return GIVEAWAY_PHRASES.some((p) => norm.includes(p));
}

function hasCapsOrPunctEnergy(raw: string): boolean {
  if (raw.includes('!!') || raw.includes('??')) return true;
  let letters = 0;
  let upper = 0;
  for (let i = 0; i < raw.length; i++) {
    const c = raw[i];
    const lo = c.toLowerCase();
    const hi = c.toUpperCase();
    if (lo !== hi) {
      letters++;
      if (c === hi) upper++;
    }
  }
  return letters >= 4 && upper / letters >= 0.7;
}

function containsReaction(norm: string): boolean {
  if (norm.includes('no way') || norm.includes("let's go") || norm.includes('lets go')) return true;
  if (
    norm.includes('💀') || norm.includes('😂') || norm.includes('🤣') || norm.includes('😭') ||
    norm.includes('🔥') || norm.includes('😱') || norm.includes('🤯') || norm.includes('😨')
  ) {
    return true;
  }
  const toks = norm.split(TOKEN_SPLIT);
  for (let i = 0; i < toks.length; i++) {
    if (REACTION_WORDS.has(toks[i])) return true;
  }
  return false;
}

function clamp(v: number, lo: number, hi: number): number {
  if (v < lo) return lo;
  if (v > hi) return hi;
  return v;
}

function medianNumber(arr: number[], from: number, toExclusive: number): number {
  if (from >= toExclusive) return 0;
  const slice = arr.slice(from, toExclusive).sort((a, b) => a - b);
  return slice[Math.floor(slice.length / 2)];
}

export function summarizePeak(msgs: ChatMessage[]): { tag: string; topWords: string } {
  if (msgs.length === 0) return { tag: '', topWords: '' };
  let funny = 0;
  let hype = 0;
  let shock = 0;
  let clipIt = 0;
  let spam = 0;
  let greet = 0;
  const phraseCounts = new Map<string, number>();

  for (const m of msgs) {
    const raw = m.text;
    const norm = raw.toLowerCase().trim();
    if (!norm) continue;
    if (isSpamOrGiveaway(norm)) {
      spam++;
      continue;
    }
    if (isGreeting(norm)) {
      greet++;
      continue;
    }
    if (CLIP_IT_PHRASES.some((p) => norm.includes(p))) clipIt++;
    if (norm.includes('💀') || norm.includes('😂') || norm.includes('🤣') || norm.includes('😭')) funny++;
    if (norm.includes('🔥') || norm.includes('😱') || norm.includes('🤯') || norm.includes('🐐')) hype++;
    if (norm.includes('😨') || norm.includes('😳')) shock++;
    if (norm.includes('no way') || norm.includes('lets go') || norm.includes("let's go")) hype++;

    const toks = norm.split(TOKEN_SPLIT);
    for (const tok of toks) {
      if (!tok) continue;
      if (FUNNY_WORDS.has(tok)) funny++;
      else if (HYPE_WORDS.has(tok)) hype++;
      else if (SHOCK_WORDS.has(tok)) shock++;
      if (tok.length >= 2 && !STOP_WORDS.has(tok) && !/^\d+$/.test(tok)) {
        phraseCounts.set(tok, (phraseCounts.get(tok) ?? 0) + 1);
      }
    }
  }

  let tag: string;
  if (spam > msgs.length * 0.6) tag = '🎁 Giveaway';
  else if (greet > msgs.length * 0.4) tag = '👋 Greetings';
  else if (clipIt >= 3) tag = '🎬 Clip It';
  else if (funny >= hype && funny >= shock && funny >= 3) tag = '😂 Funny';
  else if (shock > hype && shock >= 3) tag = '🤯 Shock';
  else if (hype >= 3) tag = '🔥 Hype';
  else tag = '💬 Burst';

  const topWords = [...phraseCounts.entries()]
    .sort((a, b) => b[1] - a[1])
    .slice(0, 3)
    .map(([word]) => word.toUpperCase())
    .join(' · ');

  return { tag, topWords };
}

export interface FindPeaksOptions {
  bucket?: number;
  top?: number;
  before?: number;
  after?: number;
  gap?: number;
  smartFilter?: boolean;
  maxGap?: number;
  rangeStartSec?: number | null;
  rangeEndSec?: number | null;
  clampToRange?: boolean;
}

export function findPeaks(chat: ChatData, opts: FindPeaksOptions = {}): Analysis {
  const bucket = Math.max(1, opts.bucket ?? 10);
  const top = Math.max(1, opts.top ?? 5);
  const before = Math.max(0, opts.before ?? 20);
  const after = Math.max(0, opts.after ?? 10);
  const gap = Math.max(0, opts.gap ?? 90);
  const smartFilter = opts.smartFilter ?? true;
  const maxGap = Math.max(0, opts.maxGap ?? 0);
  const rangeStartSec = opts.rangeStartSec ?? null;
  const rangeEndSec = opts.rangeEndSec ?? null;
  const clampToRange = opts.clampToRange ?? true;

  const times = chat.times;
  let rawLength = chat.videoLength;
  for (let i = 0; i < times.length; i++) {
    if (times[i] > rawLength) rawLength = times[i];
  }
  const length = Math.max(rawLength, rangeEndSec ?? 0);
  const size = Math.max(1, Math.ceil(length / bucket) + 1);
  const counts = new Array<number>(size).fill(0);

  for (let i = 0; i < times.length; i++) {
    const t = times[i];
    if (t < 0) continue;
    const b = clamp(Math.floor(t / bucket), 0, size - 1);
    counts[b]++;
  }

  const hasRange = rangeStartSec !== null || rangeEndSec !== null;
  const effectiveRangeStart =
    rangeStartSec !== null ? clamp(rangeStartSec, 0, Math.max(0, Math.floor(length))) : null;
  const rangeMinEnd = (effectiveRangeStart ?? 0) + 1;
  const effectiveRangeEnd =
    rangeEndSec !== null
      ? clamp(rangeEndSec, rangeMinEnd, Math.max(rangeMinEnd, Math.ceil(length)))
      : null;

  const boundsStartSec = effectiveRangeStart ?? 0;
  const boundsEndSec = effectiveRangeEnd ?? Math.max(boundsStartSec + 1, Math.ceil(length));

  const dataStartBucket =
    chat.fetchedStartSec !== null
      ? clamp(Math.floor(chat.fetchedStartSec / bucket), 0, size - 1)
      : 0;
  const dataEndBucket =
    chat.fetchedEndSec !== null
      ? clamp(Math.floor(chat.fetchedEndSec / bucket), dataStartBucket, size - 1)
      : size - 1;

  const useSmart = smartFilter && chat.messages.length > 0;
  const effective = counts.map((c) => c);
  const bucketsMsgs: ChatMessage[][] | null = useSmart
    ? Array.from({ length: size }, () => [])
    : null;

  if (useSmart && bucketsMsgs) {
    for (let i = 0; i < chat.messages.length; i++) {
      const m = chat.messages[i];
      if (m.offsetSec < 0) continue;
      const b = clamp(Math.floor(m.offsetSec / bucket), 0, size - 1);
      bucketsMsgs[b].push(m);
    }

    for (let i = 0; i < size; i++) {
      const list = bucketsMsgs[i];
      if (list.length === 0) {
        effective[i] = 0;
        continue;
      }
      const total = list.length;
      const users = new Set<number>();
      const normFreq = new Map<string, number>();
      let spamCount = 0;
      let greetCount = 0;
      let organicCount = 0;
      let clipItCount = 0;
      let emoteCount = 0;

      for (const m of list) {
        if (m.userHash !== 0) users.add(m.userHash);
        if (m.hasEmote) emoteCount++;
        const norm = m.text.toLowerCase().trim();
        if (norm) {
          normFreq.set(norm, (normFreq.get(norm) ?? 0) + 1);
        }
        if (isSpamOrGiveaway(norm)) {
          spamCount++;
        } else if (isGreeting(norm)) {
          greetCount++;
        } else {
          const isClip = CLIP_IT_PHRASES.some((p) => norm.includes(p));
          if (isClip) clipItCount++;
          if (isClip || m.hasEmote || hasCapsOrPunctEnergy(m.text) || containsReaction(norm)) {
            organicCount++;
          }
        }
      }

      const uniqueN = users.size > 0 ? users.size : total;
      const basePeople = 0.8 * uniqueN + 0.2 * total;

      const spamRatio = spamCount / total;
      const spamFactor = Math.max(0.1, 1.0 - 0.85 * spamRatio);

      const greetRatio = greetCount / total;
      const greetFactor = Math.max(0.15, 1.0 - 3.0 * greetRatio);

      const organicRatio = organicCount / total;
      const clipBoost = Math.min(0.6, clipItCount / total);
      const organicBoost = 1.0 + 0.8 * organicRatio + 0.6 * clipBoost;

      let clonePenalty = 1.0;
      if (total >= 6) {
        const top3 = [...normFreq.entries()].sort((a, b) => b[1] - a[1]).slice(0, 3);
        const emoteRatio = emoteCount / total;
        const reactive = top3.some(([k]) => containsReaction(k));
        const top1Share = (top3[0]?.[1] ?? 0) / total;
        const top3Share = top3.reduce((acc, [, v]) => acc + v, 0) / total;
        if (!reactive && emoteRatio < 0.15 && (top1Share >= 0.35 || (total >= 8 && top3Share >= 0.6))) {
          clonePenalty = 0.2;
        }
      }

      effective[i] = basePeople * spamFactor * greetFactor * organicBoost * clonePenalty;
    }
  }

  const around = Math.round(300.0 / bucket);
  const windowMin =
    hasRange && chat.fetchedStartSec !== null
      ? Math.max(dataStartBucket, Math.floor(boundsStartSec / bucket))
      : dataStartBucket;
  const windowMax =
    hasRange && chat.fetchedEndSec !== null
      ? Math.min(dataEndBucket, Math.floor(boundsEndSec / bucket))
      : dataEndBucket;

  const score = new Array<number>(size);
  for (let i = 0; i < size; i++) {
    const from = Math.max(windowMin, i - around);
    const to = Math.max(from + 1, Math.min(windowMax + 1, i + around + 1));
    score[i] = effective[i] / (medianNumber(effective, from, to) + 1.0);
  }

  const isBucketInTimeframe = (idx: number): boolean => {
    if (!hasRange) return true;
    const bucketStart = idx * bucket;
    const bucketEnd = bucketStart + bucket;
    if (boundsEndSec - boundsStartSec < bucket) {
      return bucketEnd > boundsStartSec && bucketStart < boundsEndSec;
    }
    return bucketStart >= boundsStartSec && bucketStart <= boundsEndSec;
  };

  const order: number[] = [];
  for (let i = 0; i < size; i++) {
    if (isBucketInTimeframe(i)) order.push(i);
  }
  order.sort((a, b) => score[b] - score[a]);

  const selectedBuckets: number[] = [];
  for (const i of order) {
    if (selectedBuckets.length >= top) break;
    const t = i * bucket;
    if (counts[i] < 5) continue;
    if (useSmart && effective[i] < 3.0) continue;
    if (selectedBuckets.some((prev) => Math.abs(prev * bucket - t) < gap)) continue;
    selectedBuckets.push(i);
  }

  const activeSpanSec = boundsEndSec - boundsStartSec;
  if (maxGap > gap && activeSpanSec > maxGap) {
    let guard = 0;
    while (guard++ < 50) {
      const sortedT = selectedBuckets.map((idx) => idx * bucket).sort((a, b) => a - b);
      const intervals: Array<[number, number]> = [];
      let prev = boundsStartSec;
      for (const pt of sortedT) {
        if (pt - prev > maxGap) intervals.push([prev, pt]);
        prev = pt;
      }
      if (boundsEndSec - prev > maxGap) intervals.push([prev, boundsEndSec]);
      if (intervals.length === 0) break;

      let added = false;
      for (const [a, b] of intervals) {
        const best = order.find((idx) => {
          const t = idx * bucket;
          return (
            t >= a + gap &&
            t <= b - gap &&
            counts[idx] >= 5 &&
            (!useSmart || effective[idx] >= 3.0) &&
            selectedBuckets.every((sel) => Math.abs(sel * bucket - t) >= gap)
          );
        });
        if (best !== undefined) {
          selectedBuckets.push(best);
          added = true;
        }
      }
      if (!added) break;
    }
  }

  // Matches Kotlin SpikeDetector.kt: chronological order (#1, #2, ...)
  selectedBuckets.sort((a, b) => a - b);

  const peaks: Peak[] = selectedBuckets.map((i) => {
    const t = i * bucket;
    const rawS = Math.max(0, t - before);
    const rawE = Math.max(rawS + 1, t + after);
    let s: number;
    let e: number;
    if (hasRange && clampToRange) {
      const minAllowed = effectiveRangeStart ?? 0;
      const maxAllowed = effectiveRangeEnd ?? Number.MAX_SAFE_INTEGER;
      s = clamp(rawS, minAllowed, Math.max(minAllowed, maxAllowed - 1));
      e = clamp(rawE, s + 1, Math.max(s + 1, maxAllowed));
    } else {
      s = rawS;
      e = rawE;
    }

    let tag = '';
    let topWords = '';
    if (useSmart && bucketsMsgs) {
      const windowMsgs: ChatMessage[] = [];
      const fromB = Math.max(0, Math.floor(s / bucket));
      const toB = Math.min(size - 1, Math.floor(e / bucket));
      for (let bi = fromB; bi <= toB; bi++) {
        windowMsgs.push(...bucketsMsgs[bi]);
      }
      const summary = summarizePeak(windowMsgs);
      tag = summary.tag;
      topWords = summary.topWords;
    }

    return {
      t,
      msgs: counts[i],
      score: Math.round(score[i] * 10) / 10,
      start: s,
      end: e,
      tag,
      topWords,
    };
  });

  let inRangeMsgCount: number;
  if (!hasRange) {
    inRangeMsgCount = times.length;
  } else {
    const lo = effectiveRangeStart ?? 0;
    const hi = effectiveRangeEnd ?? Number.MAX_SAFE_INTEGER;
    inRangeMsgCount = 0;
    for (let i = 0; i < times.length; i++) {
      if (times[i] >= lo && times[i] <= hi) inRangeMsgCount++;
    }
  }

  return {
    messageCount: inRangeMsgCount,
    lengthSeconds: length,
    counts,
    peaks,
    totalMessageCount: times.length,
    rangeStartSec: effectiveRangeStart,
    rangeEndSec: effectiveRangeEnd,
  };
}

export interface SearchKeywordsOptions {
  bucket?: number;
  top?: number;
  before?: number;
  after?: number;
  gap?: number;
  minUsers?: number;
  rangeStartSec?: number | null;
  rangeEndSec?: number | null;
  clampToRange?: boolean;
}

export function searchKeywords(
  chat: ChatData,
  query: string,
  opts: SearchKeywordsOptions = {}
): Peak[] {
  if (chat.messages.length === 0) return [];
  const terms = query
    .toLowerCase()
    .split(/[,;]/)
    .map((t) => t.trim())
    .filter((t) => t.length > 0);
  if (terms.length === 0) return [];

  const bucket = Math.max(1, opts.bucket ?? 10);
  const top = Math.max(1, opts.top ?? 15);
  const before = Math.max(0, opts.before ?? 20);
  const after = Math.max(0, opts.after ?? 10);
  const gap = Math.max(0, opts.gap ?? 60);
  const minUsers = Math.max(1, opts.minUsers ?? 2);
  const rangeStartSec = opts.rangeStartSec ?? null;
  const rangeEndSec = opts.rangeEndSec ?? null;
  const clampToRange = opts.clampToRange ?? true;

  let rawLength = chat.videoLength;
  for (let i = 0; i < chat.times.length; i++) {
    if (chat.times[i] > rawLength) rawLength = chat.times[i];
  }
  const length = Math.max(rawLength, rangeEndSec ?? 0);
  const size = Math.max(1, Math.ceil(length / bucket) + 1);
  const totals = new Array<number>(size).fill(0);
  const hitCount = new Array<number>(size).fill(0);
  const hitUsers = new Map<number, Set<number>>();
  const samples = new Map<number, string[]>();

  const hasRange = rangeStartSec !== null || rangeEndSec !== null;
  const effectiveStart =
    rangeStartSec !== null ? clamp(rangeStartSec, 0, Math.max(0, Math.floor(length))) : null;
  const minEnd = (effectiveStart ?? 0) + 1;
  const effectiveEnd =
    rangeEndSec !== null ? clamp(rangeEndSec, minEnd, Math.max(minEnd, Math.ceil(length))) : null;
  const boundsStartSec = effectiveStart ?? 0;
  const boundsEndSec = effectiveEnd ?? Math.max(boundsStartSec + 1, Math.ceil(length));

  const isPlain = (t: string) => /^[a-z0-9']+$/.test(t);

  for (let idx = 0; idx < chat.messages.length; idx++) {
    const m = chat.messages[idx];
    if (m.offsetSec < 0) continue;
    if (hasRange && (m.offsetSec < boundsStartSec || m.offsetSec > boundsEndSec)) continue;
    const b = clamp(Math.floor(m.offsetSec / bucket), 0, size - 1);
    totals[b]++;
    const norm = m.text.toLowerCase();
    const tokens = norm.split(TOKEN_SPLIT).filter((t) => t.length > 0);
    const hit = terms.some((term) => {
      if (isPlain(term)) {
        return tokens.some((tok) => tok === term || (term.length >= 4 && tok.startsWith(term)));
      }
      return norm.includes(term);
    });
    if (hit) {
      hitCount[b]++;
      let userSet = hitUsers.get(b);
      if (!userSet) {
        userSet = new Set();
        hitUsers.set(b, userSet);
      }
      userSet.add(m.userHash !== 0 ? m.userHash : -idx - 1);

      let list = samples.get(b);
      if (!list) {
        list = [];
        samples.set(b, list);
      }
      const snippet = m.text.slice(0, 24);
      if (list.length < 3 && !list.includes(snippet)) {
        list.push(snippet);
      }
    }
  }

  const scored: Array<{ b: number; sc: number; usersCount: number }> = [];
  for (const [b, users] of hitUsers.entries()) {
    const t = b * bucket;
    const inBounds = !hasRange
      ? true
      : boundsEndSec - boundsStartSec < bucket
        ? t + bucket > boundsStartSec && t < boundsEndSec
        : t >= boundsStartSec && t <= boundsEndSec;
    if (!inBounds || users.size < minUsers) continue;
    const share = hitCount[b] / Math.max(1, totals[b]);
    scored.push({ b, sc: users.size * (0.5 + share), usersCount: users.size });
  }
  scored.sort((a, b) => b.sc - a.sc);

  const peaks: Peak[] = [];
  for (const { b, sc, usersCount } of scored) {
    if (peaks.length >= top) break;
    const t = b * bucket;
    if (peaks.some((p) => Math.abs(p.t - t) < gap)) continue;
    const rawS = Math.max(0, t - before);
    const rawE = Math.max(rawS + 1, t + after);
    let s: number;
    let e: number;
    if (hasRange && clampToRange) {
      const minAllowed = effectiveStart ?? 0;
      const maxAllowed = effectiveEnd ?? Number.MAX_SAFE_INTEGER;
      s = clamp(rawS, minAllowed, Math.max(minAllowed, maxAllowed - 1));
      e = clamp(rawE, s + 1, Math.max(s + 1, maxAllowed));
    } else {
      s = rawS;
      e = rawE;
    }
    peaks.push({
      t,
      msgs: hitCount[b],
      score: Math.round(sc * 10) / 10,
      start: s,
      end: e,
      tag: `🔎 ${usersCount} users`,
      topWords: (samples.get(b) ?? []).join(' · '),
    });
  }
  return peaks;
}

export function suggestBucket(
  chat: ChatData,
  rangeStartSec: number | null = null,
  rangeEndSec: number | null = null
): number {
  let fullLength = chat.videoLength;
  for (let i = 0; i < chat.times.length; i++) {
    if (chat.times[i] > fullLength) fullLength = chat.times[i];
  }
  if (fullLength <= 0) return 10;

  const effectiveStart =
    rangeStartSec !== null
      ? clamp(rangeStartSec, 0, fullLength)
      : chat.fetchedStartSec !== null
        ? clamp(chat.fetchedStartSec, 0, fullLength)
        : 0;
  const maxStartPlus1 = Math.max(effectiveStart + 1, fullLength);
  const effectiveEnd =
    rangeEndSec !== null
      ? clamp(rangeEndSec, effectiveStart + 1, maxStartPlus1)
      : chat.fetchedEndSec !== null
        ? clamp(chat.fetchedEndSec, effectiveStart + 1, maxStartPlus1)
        : fullLength;

  const spanSec = Math.max(1, effectiveEnd - effectiveStart);
  let countInSpan: number;
  if (effectiveStart <= 0 && effectiveEnd >= fullLength - 1) {
    countInSpan = chat.times.length;
  } else {
    countInSpan = 0;
    for (let i = 0; i < chat.times.length; i++) {
      if (chat.times[i] >= effectiveStart && chat.times[i] <= effectiveEnd) {
        countInSpan++;
      }
    }
  }
  const perMin = countInSpan / (spanSec / 60.0);
  if (perMin >= 20) return 10;
  if (perMin >= 10) return 20;
  if (perMin >= 5) return 30;
  return 40;
}

export function extendPeaksForWindow(
  peaks: Peak[],
  bucketSec: number,
  clampEndSec: number | null = null
): Peak[] {
  const extraEnd = Math.max(0, bucketSec - 10);
  if (extraEnd <= 0 || peaks.length === 0) return peaks;
  return peaks.map((p) => {
    const rawEnd = p.end + extraEnd;
    const boundedEnd = clampEndSec !== null && clampEndSec > p.start ? Math.min(rawEnd, clampEndSec) : rawEnd;
    return { ...p, end: boundedEnd };
  });
}

export function extendAnalysisForWindow(
  analysis: Analysis,
  bucketSec: number,
  clampEndSec: number | null = null
): Analysis {
  const extended = extendPeaksForWindow(analysis.peaks, bucketSec, clampEndSec);
  if (extended === analysis.peaks) return analysis;
  return { ...analysis, peaks: extended };
}

export function sanitizeRangeForLength(range: TimeframeRange, lengthSec: number | null): TimeframeRange {
  if ((range.startSec === null && range.endSec === null) || lengthSec === null || lengthSec <= 0) {
    return range;
  }
  const start = range.startSec !== null && range.startSec > 0 ? range.startSec : null;
  let end = range.endSec !== null && range.endSec < lengthSec ? range.endSec : null;
  if (start !== null && start >= lengthSec - MIN_TIMEFRAME_SEC) {
    return { startSec: null, endSec: null };
  }
  if (end !== null && end < MIN_TIMEFRAME_SEC) {
    end = null;
  }
  if (start !== null && end !== null && end - start < MIN_TIMEFRAME_SEC) {
    end = null;
  }
  return { startSec: start, endSec: end };
}

export function parsePeakTag(tag: string): { emoji: string; label: string } {
  const trimmed = tag.trim();
  if (!trimmed) return { emoji: '', label: '' };
  const idx = trimmed.indexOf(' ');
  if (idx === -1) return { emoji: '', label: trimmed };
  return { emoji: trimmed.slice(0, idx), label: trimmed.slice(idx + 1).trim() };
}

export function readChatJson(jsonText: string): ChatData {
  let parsed: unknown;
  try {
    parsed = JSON.parse(jsonText);
  } catch {
    throw new Error('Could not parse JSON file. Is this a TwitchDownloader chat .json?');
  }
  if (!parsed || typeof parsed !== 'object') {
    throw new Error('No chat messages found. Is this a TwitchDownloader chat .json?');
  }
  const root = parsed as Record<string, unknown>;
  const videoObj = root.video && typeof root.video === 'object' ? (root.video as Record<string, unknown>) : null;
  const videoLength = typeof videoObj?.length === 'number' && Number.isFinite(videoObj.length) ? videoObj.length : 0;

  const comments = Array.isArray(root.comments) ? root.comments : [];
  const messages: ChatMessage[] = [];
  for (let i = 0; i < comments.length; i++) {
    const c = comments[i];
    if (!c || typeof c !== 'object') continue;
    const item = c as Record<string, unknown>;
    const offset = item.content_offset_seconds;
    if (typeof offset !== 'number' || !Number.isFinite(offset) || offset < 0) continue;

    let userHash = 0;
    if (item.commenter && typeof item.commenter === 'object') {
      const commenter = item.commenter as Record<string, unknown>;
      const uid =
        typeof commenter._id === 'string'
          ? commenter._id
          : typeof commenter.id === 'string'
            ? commenter.id
            : '';
      if (uid) userHash = javaStringHashCode(uid);
    }

    let body = '';
    let hasEmote = false;
    if (item.message && typeof item.message === 'object') {
      const msg = item.message as Record<string, unknown>;
      if (typeof msg.body === 'string') {
        body = msg.body.trim().replace(SPACE_REGEX, ' ').slice(0, 100);
      }
      if (Array.isArray(msg.fragments)) {
        for (const f of msg.fragments) {
          if (f && typeof f === 'object') {
            const frag = f as Record<string, unknown>;
            if (frag.emoticon !== undefined && frag.emoticon !== null) {
              hasEmote = true;
              break;
            }
          }
        }
      }
    }

    const id = typeof item._id === 'string' ? item._id : typeof item.id === 'string' ? item.id : undefined;
    messages.push({ id, offsetSec: offset, userHash, hasEmote, text: body });
  }

  if (messages.length === 0) {
    throw new Error('No chat messages found. Is this a TwitchDownloader chat .json?');
  }

  messages.sort((a, b) => a.offsetSec - b.offsetSec);
  const times = messages.map((m) => m.offsetSec);
  const maxTime = times[times.length - 1] ?? 0;
  return {
    times,
    videoLength: Math.max(videoLength, maxTime),
    messages,
    fetchedStartSec: null,
    fetchedEndSec: null,
    loadedIntervals: [{ startSec: 0, endSec: Math.max(videoLength, maxTime) }],
    missingIntervals: [],
    coverageFraction: 1,
  };
}

export function formatReport(a: Analysis, bucket = 10): string {
  const lines = [`${a.messageCount} chat messages, ${hms(a.lengthSeconds)} of stream`, ''];
  a.peaks.forEach((p, idx) => {
    const extra = p.tag ? `  [${p.tag}]` : '';
    const scoreStr = Number.isInteger(p.score) ? String(p.score) : String(p.score);
    lines.push(
      `#${idx + 1}  ${hms(p.t)}  ${p.msgs} msgs in ${bucket}s  (${scoreStr}x)${extra}  -> clip ${hms(p.start)} to ${hms(p.end)}`
    );
  });
  return lines.join('\n');
}
