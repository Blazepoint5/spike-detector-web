const MAX_INT32 = 2147483647;
const SUFFIX_HMS_TOKEN = /(\d+)\s*([hms])/g;
const PREFIX_HMS_TOKEN = /([hms])\s*(\d+)/g;
const FULL_SUFFIX_HMS = /^\s*(?:\d+\s*[hms]\s*)+$/;
const FULL_PREFIX_HMS = /^\s*(?:[hms]\s*\d+\s*)+$/;

/** Accepts "19:07:40", "07:40", or plain seconds "68860". Returns seconds or null if invalid. */
export function parseTimestamp(input: string): number | null {
  const trimmed = input.trim();
  if (!trimmed) return null;
  const parts = trimmed.split(':');
  if (parts.length === 0 || parts.length > 3) return null;
  if (parts.some((p) => p.length === 0 || !/^\d+$/.test(p))) return null;
  const nums = parts.map((p) => Number(p));
  if (nums.some((n) => !Number.isSafeInteger(n) || n < 0)) return null;
  const total =
    nums.length === 1
      ? nums[0]
      : nums.length === 2
        ? nums[0] * 60 + nums[1]
        : nums[0] * 3600 + nums[1] * 60 + nums[2];
  return total <= MAX_INT32 ? total : null;
}

/** Formats seconds to H:MM:SS, e.g. 68860 -> "19:07:40". */
export function formatTimestamp(totalSec: number): string {
  const s = Math.max(0, Math.floor(Number.isFinite(totalSec) ? totalSec : 0));
  const h = Math.floor(s / 3600);
  const m = Math.floor((s / 60) % 60);
  const sec = s % 60;
  return `${h}:${String(m).padStart(2, '0')}:${String(sec).padStart(2, '0')}`;
}

/** Formats seconds matching SpikeDetector.hms (rounded to nearest second). */
export function hms(seconds: number): string {
  const s = Math.max(0, Math.round(Number.isFinite(seconds) ? seconds : 0));
  const h = Math.floor(s / 3600);
  const m = Math.floor((s / 60) % 60);
  const sec = s % 60;
  return `${h}:${String(m).padStart(2, '0')}:${String(sec).padStart(2, '0')}`;
}

/** Formats seconds cleanly for human timeframe readouts, e.g. 4860 -> "1h 21m", 95 -> "1m 35s". */
export function formatCompactDuration(totalSec: number): string {
  const s = Math.max(0, Math.floor(Number.isFinite(totalSec) ? totalSec : 0));
  const h = Math.floor(s / 3600);
  const m = Math.floor((s / 60) % 60);
  const sec = s % 60;
  const parts: string[] = [];
  if (h > 0) parts.push(`${h}h`);
  if (m > 0) parts.push(`${m}m`);
  if (sec > 0 || parts.length === 0) parts.push(`${sec}s`);
  return parts.join(' ');
}

/**
 * Flexible timestamp parser for timeframe & trim fields.
 * Supports:
 * - "1:21:00", "07:40", "4860"
 * - "1h 21m", "1h21m30s", "3h 15m", "45m", "90s"
 * - "h1 m21", "h3 m15 s10"
 */
export function parseFlexibleTimestamp(input: string): number | null {
  const trimmed = input.trim();
  if (!trimmed) return null;

  const direct = parseTimestamp(trimmed);
  if (direct !== null) return direct;

  const lower = trimmed.toLowerCase();
  if (!/[hms]/.test(lower)) return null;

  const isSuffix = FULL_SUFFIX_HMS.test(lower);
  const isPrefix = !isSuffix && FULL_PREFIX_HMS.test(lower);
  if (!isSuffix && !isPrefix) return null;

  let total = 0;
  const seenUnits = new Set<string>();
  const regex = isSuffix ? SUFFIX_HMS_TOKEN : PREFIX_HMS_TOKEN;
  regex.lastIndex = 0;

  let match: RegExpExecArray | null;
  while ((match = regex.exec(lower)) !== null) {
    const valueStr = isSuffix ? match[1] : match[2];
    const unit = isSuffix ? match[2] : match[1];
    const value = Number(valueStr);
    if (!Number.isSafeInteger(value) || value < 0) return null;
    if (seenUnits.has(unit)) return null;
    seenUnits.add(unit);
    if (unit === 'h') total += value * 3600;
    else if (unit === 'm') total += value * 60;
    else total += value;
  }

  return total >= 0 && total <= MAX_INT32 ? total : null;
}

export function formatScore(score: number): string {
  if (!Number.isFinite(score)) return '0';
  return Number.isInteger(score) ? String(score) : score.toFixed(1);
}

export function formatCompactCount(count: number): string {
  if (!Number.isFinite(count)) return '0';
  if (count >= 1000) return `${(count / 1000).toFixed(1)}k`;
  return String(Math.round(count));
}

export function formatSecClean(sec: number): string {
  if (!Number.isFinite(sec)) return '0';
  return Number.isInteger(sec) ? String(sec) : sec.toFixed(1);
}

export function formatTwitchTimestampQuery(totalSec: number): string {
  const s = Math.max(0, Math.floor(Number.isFinite(totalSec) ? totalSec : 0));
  const h = Math.floor(s / 3600);
  const m = Math.floor((s / 60) % 60);
  const sec = s % 60;
  return `${h}h${m}m${sec}s`;
}
