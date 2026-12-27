import type { Peak, VodInfo } from './types.ts';
import { formatTimestamp, formatTwitchTimestampQuery } from './timeFormat.ts';

function csvEscape(value: string | number): string {
  const raw = String(value);
  const safe =
    typeof value === 'string' && /^[=+\-@\t\r]/.test(raw) ? `'${raw}` : raw;
  if (/[",\n\r]/.test(safe)) {
    return `"${safe.replace(/"/g, '""')}"`;
  }
  return safe;
}

export function buildTwitchVodTimestampUrl(vodId: string, startSec: number): string {
  const cleanId = vodId.trim();
  if (!/^\d{1,12}$/.test(cleanId)) return 'https://www.twitch.tv/';
  return `https://www.twitch.tv/videos/${cleanId}?t=${formatTwitchTimestampQuery(startSec)}`;
}

export function serializePeaksCsv(
  peaks: Peak[],
  vodInfo: VodInfo | null,
  bucketSec: number,
  highestScoreIndex: number | null
): string {
  const header = [
    'Peak',
    'HighestScore',
    'Timestamp',
    'TimestampSec',
    'Messages',
    'WindowSec',
    'Multiplier',
    'ClipStart',
    'ClipStartSec',
    'ClipEnd',
    'ClipEndSec',
    'DurationSec',
    'Category',
    'Keywords',
    'VodId',
    'Channel',
    'VodTitle',
    'TwitchUrl',
  ].join(',');

  const rows = peaks.map((p, idx) => {
    const isTop = highestScoreIndex === idx ? 'yes' : 'no';
    const dur = Math.max(1, p.end - p.start);
    const url = vodInfo ? buildTwitchVodTimestampUrl(vodInfo.vodId, p.start) : '';
    return [
      idx + 1,
      isTop,
      formatTimestamp(p.t),
      p.t,
      p.msgs,
      bucketSec,
      p.score,
      formatTimestamp(p.start),
      p.start,
      formatTimestamp(p.end),
      p.end,
      dur,
      p.tag,
      p.topWords,
      vodInfo?.vodId ?? '',
      vodInfo?.channelName ?? '',
      vodInfo?.title ?? '',
      url,
    ]
      .map(csvEscape)
      .join(',');
  });

  return [header, ...rows].join('\n');
}

export function serializePeaksJson(
  peaks: Peak[],
  vodInfo: VodInfo | null,
  bucketSec: number,
  highestScoreIndex: number | null
): string {
  const payload = {
    exportedAt: new Date().toISOString(),
    vod: vodInfo
      ? {
          vodId: vodInfo.vodId,
          title: vodInfo.title,
          channelName: vodInfo.channelName,
          lengthSeconds: vodInfo.lengthSeconds,
        }
      : null,
    windowSeconds: bucketSec,
    peaks: peaks.map((p, idx) => ({
      number: idx + 1,
      isHighestScoring: highestScoreIndex === idx,
      timestamp: formatTimestamp(p.t),
      timestampSeconds: p.t,
      messages: p.msgs,
      scoreMultiplier: p.score,
      clipStart: formatTimestamp(p.start),
      clipStartSeconds: p.start,
      clipEnd: formatTimestamp(p.end),
      clipEndSeconds: p.end,
      durationSeconds: Math.max(1, p.end - p.start),
      category: p.tag,
      keywords: p.topWords,
      twitchUrl: vodInfo ? buildTwitchVodTimestampUrl(vodInfo.vodId, p.start) : null,
    })),
  };
  return JSON.stringify(payload, null, 2);
}

export function triggerTextDownload(content: string, fileName: string, mimeType: string): void {
  const blob = new Blob([content], { type: mimeType });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = fileName;
  a.rel = 'noopener';
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
