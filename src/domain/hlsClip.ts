import type { VodQuality } from './types.ts';

export interface HlsSegment {
  index: number;
  uri: string;
  startSec: number;
  endSec: number;
  durationSec: number;
  discontinuity: boolean;
}

export interface HlsMediaPlaylist {
  initUri: string | null;
  segments: HlsSegment[];
  totalDurationSec: number;
  isFmp4: boolean;
}

export interface SelectedHlsClip {
  initUri: string | null;
  segments: HlsSegment[];
  actualStartSec: number;
  actualEndSec: number;
  actualDurationSec: number;
  isFmp4: boolean;
  hasDiscontinuity: boolean;
}

/**
 * Resolves a possibly relative URI from an HLS media playlist.
 * Already-proxied `/api/...` or absolute `http(s)://` URLs are preserved cleanly.
 */
function resolvePlaylistUri(rawUri: string, basePlaylistUrl?: string): string {
  const trimmed = rawUri.trim();
  if (!trimmed) return '';
  if (trimmed.startsWith('/api/') || trimmed.startsWith('http://') || trimmed.startsWith('https://')) {
    return trimmed;
  }
  if (!basePlaylistUrl) return trimmed;
  try {
    return new URL(trimmed, basePlaylistUrl).toString();
  } catch {
    return trimmed;
  }
}

function isFmp4Path(uri: string): boolean {
  const lower = uri.toLowerCase();
  // Inspect inner target URL if proxied via /api/twitch/hls?url=...
  const check = (() => {
    const idx = lower.indexOf('url=');
    if (idx !== -1) {
      try {
        return decodeURIComponent(lower.slice(idx + 4).split('&')[0]);
      } catch {
        return lower;
      }
    }
    return lower;
  })();
  const pathOnly = check.split('?')[0].split('#')[0];
  return pathOnly.endsWith('.m4s') || pathOnly.endsWith('.mp4') || pathOnly.endsWith('.cmfv') || pathOnly.endsWith('.cmfa');
}

/**
 * Parses an HLS media playlist (.m3u8) into timestamped segments.
 * Handles #EXT-X-MAP (fMP4 init segment), #EXT-X-DISCONTINUITY, and #EXTINF durations.
 */
export function parseHlsMediaPlaylist(m3u8Text: string, basePlaylistUrl?: string): HlsMediaPlaylist {
  const lines = m3u8Text.split(/\r?\n/);
  const segments: HlsSegment[] = [];
  let initUri: string | null = null;
  let pendingDuration: number | null = null;
  let pendingDiscontinuity = false;
  let cursorSec = 0;

  for (const raw of lines) {
    const line = raw.trim();
    if (!line) continue;

    if (line.startsWith('#EXT-X-MAP:')) {
      const match = line.match(/URI="([^"]+)"/);
      if (match?.[1]) {
        initUri = resolvePlaylistUri(match[1], basePlaylistUrl);
      }
      continue;
    }

    if (line === '#EXT-X-DISCONTINUITY') {
      pendingDiscontinuity = true;
      continue;
    }

    if (line.startsWith('#EXTINF:')) {
      const body = line.slice('#EXTINF:'.length);
      const durStr = body.split(',')[0]?.trim() ?? '';
      const dur = Number.parseFloat(durStr);
      if (Number.isFinite(dur) && dur > 0) {
        pendingDuration = dur;
      }
      continue;
    }

    if (line.startsWith('#')) continue;

    if (pendingDuration !== null) {
      const uri = resolvePlaylistUri(line, basePlaylistUrl);
      const startSec = cursorSec;
      const endSec = cursorSec + pendingDuration;
      segments.push({
        index: segments.length,
        uri,
        startSec,
        endSec,
        durationSec: pendingDuration,
        discontinuity: pendingDiscontinuity,
      });
      cursorSec = endSec;
      pendingDuration = null;
      pendingDiscontinuity = false;
    }
  }

  const isFmp4 =
    Boolean(initUri) ||
    segments.some((s) => isFmp4Path(s.uri));

  return {
    initUri,
    segments,
    totalDurationSec: cursorSec,
    isFmp4,
  };
}

/**
 * Selects the minimal contiguous set of HLS segments covering [startSec, endSec].
 * Snaps outward to whole segment boundaries (keyframe-aligned).
 */
export function selectHlsSegmentsForRange(
  playlist: HlsMediaPlaylist,
  startSec: number,
  endSec: number
): SelectedHlsClip {
  if (playlist.segments.length === 0) {
    throw new Error('The VOD playlist did not contain any playable video segments.');
  }

  const clampedStart = Math.max(0, Math.min(startSec, playlist.totalDurationSec));
  const clampedEnd = Math.max(clampedStart + 0.5, Math.min(endSec, playlist.totalDurationSec));

  const selected = playlist.segments.filter(
    (seg) => seg.endSec > clampedStart + 1e-6 && seg.startSec < clampedEnd - 1e-6
  );

  // Fallback to nearest segment if the range falls past the very end
  const finalSegments =
    selected.length > 0 ? selected : [playlist.segments[playlist.segments.length - 1]];

  const actualStartSec = finalSegments[0].startSec;
  const actualEndSec = finalSegments[finalSegments.length - 1].endSec;

  return {
    initUri: playlist.initUri,
    segments: finalSegments,
    actualStartSec,
    actualEndSec,
    actualDurationSec: Math.max(0.5, actualEndSec - actualStartSec),
    isFmp4: playlist.isFmp4,
    hasDiscontinuity: finalSegments.some((s, idx) => idx > 0 && s.discontinuity),
  };
}

/**
 * Parses a Twitch resolution string like "1920x1080" or "1280×720".
 */
export function parseResolutionDimensions(
  resolution: string | null | undefined
): { width: number; height: number } | null {
  if (!resolution) return null;
  const m = resolution.match(/(\d{2,5})\s*[xX×]\s*(\d{2,5})/);
  if (!m) return null;
  const width = Number.parseInt(m[1], 10);
  const height = Number.parseInt(m[2], 10);
  if (!Number.isFinite(width) || !Number.isFinite(height) || width <= 0 || height <= 0) {
    return null;
  }
  return { width, height };
}

/**
 * Picks the best quality variant for browser-side MP4 export.
 * Strongly prefers H.264 (avc1) over HEVC/H.265 for universal browser playback & mux.js compatibility.
 */
export function pickExportQuality(
  qualities: VodQuality[],
  preferred: VodQuality | null
): VodQuality | null {
  if (qualities.length === 0) return preferred;
  const target = preferred ?? qualities[0];
  const isHevc = (q: VodQuality) => /hvc1|hev1|h\.?265/i.test(q.codecs);
  if (!isHevc(target)) return target;

  // Try matching the same resolution in H.264 first
  const sameResH264 = qualities.find(
    (q) => !isHevc(q) && q.resolution && q.resolution === target.resolution
  );
  if (sameResH264) return sameResH264;

  // Otherwise pick the highest-bitrate H.264 stream available
  const anyH264 = qualities.find((q) => !isHevc(q));
  return anyH264 ?? target;
}

/**
 * Concatenates multiple Uint8Array chunks into a single Uint8Array.
 */
export function concatByteArrays(chunks: Uint8Array[]): Uint8Array {
  let total = 0;
  for (const c of chunks) total += c.byteLength;
  const out = new Uint8Array(total);
  let offset = 0;
  for (const c of chunks) {
    out.set(c, offset);
    offset += c.byteLength;
  }
  return out;
}

/**
 * Patches the duration field in a fragmented MP4's moov -> mvhd box (and optional mvex -> mehd)
 * so desktop players and browser controls show the clip duration immediately.
 * Safely no-ops if boxes are missing or unrecognized.
 */
export function patchMp4HeaderDuration(
  bytes: Uint8Array,
  durationSec: number,
  inPlace = false
): Uint8Array {
  if (bytes.byteLength < 16 || !Number.isFinite(durationSec) || durationSec <= 0) {
    return bytes;
  }
  const copy = inPlace ? bytes : new Uint8Array(bytes);
  const view = new DataView(copy.buffer, copy.byteOffset, copy.byteLength);

  const readType = (offset: number): string =>
    String.fromCharCode(
      copy[offset],
      copy[offset + 1],
      copy[offset + 2],
      copy[offset + 3]
    );

  const findBox = (start: number, end: number, target: string): { pos: number; size: number; headerSize: number } | null => {
    let pos = start;
    while (pos + 8 <= end) {
      let size = view.getUint32(pos, false);
      const type = readType(pos + 4);
      let headerSize = 8;
      if (size === 1) {
        if (pos + 16 > end) return null;
        const hi = view.getUint32(pos + 8, false);
        const lo = view.getUint32(pos + 12, false);
        size = hi * 0x100000000 + lo;
        headerSize = 16;
      } else if (size === 0) {
        size = end - pos;
      }
      if (size < headerSize || pos + size > end) return null;
      if (type === target) return { pos, size, headerSize };
      pos += size;
    }
    return null;
  };

  const moov = findBox(0, copy.byteLength, 'moov');
  if (!moov) return copy;

  const moovStart = moov.pos + moov.headerSize;
  const moovEnd = moov.pos + moov.size;

  const mvhd = findBox(moovStart, moovEnd, 'mvhd');
  if (mvhd) {
    const p = mvhd.pos + mvhd.headerSize;
    if (p + 20 <= moovEnd) {
      const version = view.getUint8(p);
      if (version === 0 && p + 20 <= moovEnd) {
        const timescale = view.getUint32(p + 12, false);
        if (timescale > 0) {
          view.setUint32(p + 16, Math.round(durationSec * timescale), false);
        }
      } else if (version === 1 && p + 32 <= moovEnd) {
        const timescale = view.getUint32(p + 20, false);
        if (timescale > 0) {
          const scaled = Math.round(durationSec * timescale);
          view.setUint32(p + 24, Math.floor(scaled / 0x100000000), false);
          view.setUint32(p + 28, scaled >>> 0, false);
        }
      }
    }
  }

  return copy;
}
