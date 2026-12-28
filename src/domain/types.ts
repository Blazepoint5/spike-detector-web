export type AppTab = 'chat' | 'video' | 'clips';
export type ClipsSubTab = 'queue' | 'saved' | 'history';
export type SearchSortMode = 'rank' | 'time';
export type AspectMode = '16:9' | '9:16';
export type EffectsLevel = 'rich' | 'balanced' | 'lite';
export type ThemePreference = 'system' | 'light' | 'dark';
export type ClipJobStatus = 'queued' | 'downloading' | 'cutting' | 'completed' | 'failed';

export const APP_VERSION = '3.0';
export const MIN_TIMEFRAME_SEC = 10;
export const DEFAULT_HISTORY_LIMIT = 10;
export const HISTORY_LIMIT_OPTIONS = [5, 10, 20, 50] as const;
export const PC_HISTORY_LIMIT_OPTIONS = [10, 25, 50, 0] as const;

export interface TimeInterval {
  startSec: number;
  endSec: number;
}

export interface ChatMessage {
  id?: string;
  offsetSec: number;
  userHash: number;
  hasEmote: boolean;
  text: string;
}

export interface ChatData {
  times: number[];
  videoLength: number;
  messages: ChatMessage[];
  fetchedStartSec: number | null;
  fetchedEndSec: number | null;
  loadedIntervals?: TimeInterval[];
  missingIntervals?: TimeInterval[];
  coverageFraction?: number;
}

export interface Peak {
  t: number;
  msgs: number;
  score: number;
  start: number;
  end: number;
  tag: string;
  topWords: string;
}

export interface Analysis {
  messageCount: number;
  lengthSeconds: number;
  counts: number[];
  peaks: Peak[];
  totalMessageCount: number;
  rangeStartSec: number | null;
  rangeEndSec: number | null;
}

export interface VodInfo {
  vodId: string;
  title: string;
  channelName: string;
  thumbnailUrl: string;
  lengthSeconds: number;
}

export interface VodQuality {
  name: string;
  groupId: string;
  resolution: string;
  fps: number;
  bandwidth: number;
  codecs: string;
  url: string;
  proxiedUrl?: string;
}

export interface TimeframeRange {
  startSec: number | null;
  endSec: number | null;
}

export function isTimeframeActive(range: TimeframeRange): boolean {
  return range.startSec !== null || range.endSec !== null;
}

export function isTimeframeBoundedInside(range: TimeframeRange, chatData: ChatData | null): boolean {
  if (!chatData) return false;
  const fetchedStart = chatData.fetchedStartSec;
  const fetchedEnd = chatData.fetchedEndSec;
  if (fetchedStart === null && fetchedEnd === null) return true;
  const reqStart = range.startSec ?? 0;
  const reqEnd = range.endSec;
  if (fetchedStart !== null && reqStart < fetchedStart - 1.0) return false;
  if (fetchedEnd !== null && (reqEnd === null || reqEnd > fetchedEnd + 1.0)) return false;
  return true;
}

export interface TuneParams {
  top: number;
  bucket: number;
  autoBucket: boolean;
  gap: number;
  before: number;
  after: number;
  smartFilter: boolean;
  maxGap: number;
  clampToTimeframe: boolean;
  fetchOnlyTimeframe: boolean;
}

export const DEFAULT_TUNE_PARAMS: TuneParams = {
  top: 10,
  bucket: 10,
  autoBucket: true,
  gap: 90,
  before: 20,
  after: 10,
  smartFilter: true,
  maxGap: 0,
  clampToTimeframe: true,
  fetchOnlyTimeframe: true,
};

export interface SearchPresetChip {
  id: string;
  label: string;
  terms: string;
}

export const SEARCH_PRESET_CHIPS: SearchPresetChip[] = [
  { id: 'funny', label: 'Funny', terms: 'kekw, lul, lmao, 💀' },
  { id: 'hype', label: 'Hype', terms: 'pog, holy, insane, w' },
  { id: 'shock', label: 'Shock', terms: 'nah, no way, bruh, cooked' },
  { id: 'clip_it', label: 'Clip it', terms: 'clip it, clipped' },
];

export interface BatchClipTarget {
  peakIndex: number;
  rank: number;
  peakTimestampSec: number;
  startSec: number;
  endSec: number;
}

export interface ClipQueueJob {
  jobId: string;
  vodId: string;
  vodTitle: string;
  channelName: string;
  thumbnailUrl: string;
  clipLabel: string;
  startSec: number;
  endSec: number;
  aspect: AspectMode;
  qualityPreferred?: string;
  qualityResolution: string;
  qualityName: string;
  status: ClipJobStatus;
  progressText: string;
  progressFraction: number | null;
  errorMessage?: string;
  sourceType: 'remote_vod' | 'local_file';
  createdAt: number;
}

export interface StoredClipEntry {
  id: string;
  vodId: string;
  vodTitle: string;
  channelName: string;
  thumbnailUrl: string;
  clipLabel: string;
  startSec: number;
  endSec: number;
  durationSec: number;
  aspect: AspectMode;
  outputResolution: string;
  mimeType: string;
  fileSizeBytes: number;
  fileName: string;
  sourceType: 'local_file' | 'remote_vod';
  saved: boolean;
  createdAt: number;
  blob?: Blob;
}

export interface VodHistoryEntry {
  id: string;
  vodId: string;
  title: string;
  channelName: string;
  thumbnailUrl: string;
  lengthSeconds: number;
  messageCount: number;
  totalMessageCount: number;
  peakCount: number;
  topScore: number;
  bucketSec: number;
  rangeStartSec: number | null;
  rangeEndSec: number | null;
  isPartial: boolean;
  coverageFraction: number;
  importedFileName?: string | null;
  analyzedAt: number;
  analysis: Analysis;
  loadedIntervals?: TimeInterval[];
  missingIntervals?: TimeInterval[];
}

export type StatusPillState =
  | { kind: 'hidden' }
  | { kind: 'running'; text: string; progress: number | null; cancellable: boolean }
  | {
      kind: 'completed';
      text: string;
      tone?: 'success' | 'warning';
      persistent?: boolean;
      action?: 'retry_chunks';
      stamp?: number;
    };

export function estimateClipSizeMb(quality: VodQuality | null | undefined, durationSec: number): number | null {
  if (!quality || quality.bandwidth <= 0 || durationSec <= 0) return null;
  return (quality.bandwidth / 8.0) * durationSec / (1024.0 * 1024.0);
}

export function formatEstimatedMb(mb: number | null | undefined): string | null {
  if (mb == null || mb <= 0 || !Number.isFinite(mb)) return null;
  return mb >= 10 ? `~${mb.toFixed(0)} MB` : `~${mb.toFixed(1)} MB`;
}

export function formatFileSizeMb(bytes: number): string {
  const mb = Math.max(0, bytes) / (1024.0 * 1024.0);
  return `${mb.toFixed(1)} MB`;
}

export function javaStringHashCode(str: string): number {
  let h = 0;
  for (let i = 0; i < str.length; i++) {
    h = (Math.imul(31, h) + str.charCodeAt(i)) | 0;
  }
  return h;
}
