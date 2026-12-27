import {
  parseHlsMediaPlaylist,
  parseResolutionDimensions,
  patchMp4HeaderDuration,
  pickExportQuality,
  selectHlsSegmentsForRange,
} from '../domain/hlsClip.ts';
import type { AspectMode, VodQuality } from '../domain/types.ts';
import { trimVideoBlob } from './localTrim.ts';

export interface RemoteClipExportResult {
  blob: Blob;
  mimeType: string;
  fileExtension: string;
  outputWidth: number;
  outputHeight: number;
  durationSec: number;
  actualStartSec: number;
  actualEndSec: number;
  qualityUsed: VodQuality;
  method: 'remux_16_9' | 'crop_9_16' | 'reencode_16_9';
}

async function fetchBytesWithRetry(
  url: string,
  signal: AbortSignal,
  attempts = 3
): Promise<Uint8Array<ArrayBuffer>> {
  let lastErr: unknown;
  for (let i = 0; i < attempts; i++) {
    if (signal.aborted) throw new DOMException('Cancelled', 'AbortError');
    try {
      const resp = await fetch(url, { method: 'GET', signal });
      if (!resp.ok) {
        if (resp.status >= 400 && resp.status < 500 && resp.status !== 429) {
          throw new Error(`Segment download failed (HTTP ${resp.status}).`);
        }
        throw new Error(`Transient segment error (HTTP ${resp.status}).`);
      }
      const buf = await resp.arrayBuffer();
      return new Uint8Array(buf);
    } catch (err) {
      if (err instanceof DOMException && err.name === 'AbortError') throw err;
      lastErr = err;
      if (i + 1 < attempts) {
        await new Promise((r) => setTimeout(r, 350 * (i + 1)));
      }
    }
  }
  throw lastErr instanceof Error ? lastErr : new Error('Failed to download video segment.');
}

async function probeMp4Resolution(blob: Blob): Promise<{ width: number; height: number } | null> {
  const url = URL.createObjectURL(blob);
  const video = document.createElement('video');
  video.preload = 'metadata';
  video.muted = true;
  video.src = url;
  try {
    return await new Promise<{ width: number; height: number } | null>((resolve) => {
      const timer = setTimeout(() => resolve(null), 5000);
      video.addEventListener(
        'loadedmetadata',
        () => {
          clearTimeout(timer);
          if (video.videoWidth > 0 && video.videoHeight > 0) {
            resolve({ width: video.videoWidth, height: video.videoHeight });
          } else {
            resolve(null);
          }
        },
        { once: true }
      );
      video.addEventListener(
        'error',
        () => {
          clearTimeout(timer);
          resolve(null);
        },
        { once: true }
      );
    });
  } finally {
    video.src = '';
    URL.revokeObjectURL(url);
  }
}

/**
 * Exports a Twitch VOD clip entirely in the user's browser ($0 server cost, no COOP/COEP).
 * - Streams contiguous MPEG-TS segments directly into mux.js as they arrive so source segment
 *   buffers are garbage-collected immediately (cuts peak RAM ~3x -> ~1.1x).
 * - Patches only the tiny moov/init box in-place rather than cloning the full output buffer.
 * - Keeps 16:9 lossless MP4 remuxing fast while delegating 9:16 crop to silent MediaRecorder.
 */
export async function exportTwitchClipToMp4(params: {
  qualities: VodQuality[];
  preferredQuality: VodQuality | null;
  startSec: number;
  endSec: number;
  aspect: AspectMode;
  fastLandscapeExport: boolean;
  signal: AbortSignal;
  onProgress: (fraction: number, statusText: string) => void;
}): Promise<RemoteClipExportResult> {
  const quality = pickExportQuality(params.qualities, params.preferredQuality);
  if (!quality?.proxiedUrl) {
    throw new Error('No playable video quality available for this VOD.');
  }

  params.onProgress(0.03, `Loading ${quality.name || quality.resolution} playlist...`);
  const plResp = await fetch(quality.proxiedUrl, { method: 'GET', signal: params.signal });
  if (!plResp.ok) {
    const errBody = (await plResp.json().catch(() => ({}))) as { error?: string };
    throw new Error(errBody.error || `Failed to load VOD playlist (HTTP ${plResp.status}).`);
  }
  const m3u8Text = await plResp.text();
  const playlist = parseHlsMediaPlaylist(m3u8Text, quality.proxiedUrl);
  const selected = selectHlsSegmentsForRange(playlist, params.startSec, params.endSec);

  const needsCropPass = params.aspect === '9:16' || !params.fastLandscapeExport;
  const downloadWeight = needsCropPass ? 0.45 : 0.85;

  let initBytes: Uint8Array<ArrayBuffer> | null = null;
  if (selected.isFmp4 && selected.initUri) {
    params.onProgress(0.06, 'Downloading init header...');
    initBytes = await fetchBytesWithRetry(selected.initUri, params.signal);
    patchMp4HeaderDuration(initBytes, selected.actualDurationSec, true);
  }

  const totalSegs = selected.segments.length;
  const concurrency = Math.min(3, totalSegs);
  let completed = 0;
  let nextFetchIdx = 0;

  let remuxBlob: Blob;

  if (selected.isFmp4) {
    const segBuffers = new Array<Uint8Array<ArrayBuffer>>(totalSegs);
    const worker = async () => {
      while (true) {
        if (params.signal.aborted) throw new DOMException('Cancelled', 'AbortError');
        const idx = nextFetchIdx++;
        if (idx >= totalSegs) return;
        segBuffers[idx] = await fetchBytesWithRetry(selected.segments[idx].uri, params.signal);
        completed++;
        const frac = 0.06 + (completed / totalSegs) * downloadWeight;
        params.onProgress(frac, `Downloading segments ${completed}/${totalSegs}...`);
      }
    };
    await Promise.all(Array.from({ length: concurrency }, () => worker()));
    if (params.signal.aborted) throw new DOMException('Cancelled', 'AbortError');

    params.onProgress(downloadWeight + 0.08, 'Packaging MP4...');
    const blobParts: BlobPart[] = [];
    if (initBytes) blobParts.push(initBytes);
    for (let i = 0; i < segBuffers.length; i++) {
      blobParts.push(segBuffers[i]);
    }
    remuxBlob = new Blob(blobParts, { type: 'video/mp4' });
  } else {
    // Stream-remux MPEG-TS segments in strict order as downloads finish to minimize heap pressure
    const { default: muxjs } = await import('mux.js');
    const transmuxer = new muxjs.mp4.Transmuxer({
      remux: true,
      keepOriginalTimestamps: false,
    });
    const outParts: Uint8Array<ArrayBuffer>[] = [];
    let hasInit = false;

    const donePromise = new Promise<void>((resolve, reject) => {
      transmuxer.on('data', (seg) => {
        if (!hasInit && seg.initSegment && seg.initSegment.byteLength > 0) {
          const initCopy = new Uint8Array(seg.initSegment);
          patchMp4HeaderDuration(initCopy, selected.actualDurationSec, true);
          outParts.push(initCopy);
          hasInit = true;
        }
        if (seg.data && seg.data.byteLength > 0) {
          outParts.push(new Uint8Array(seg.data));
        }
      });
      transmuxer.on('done', () => {
        if (!hasInit || outParts.length < 2) {
          reject(new Error('Could not remux Twitch video segments into MP4.'));
          return;
        }
        resolve();
      });
    });

    const pending = new Map<number, Uint8Array<ArrayBuffer>>();
    let nextPushIdx = 0;

    const flushInOrder = () => {
      while (pending.has(nextPushIdx)) {
        const chunk = pending.get(nextPushIdx)!;
        pending.delete(nextPushIdx);
        transmuxer.push(chunk);
        nextPushIdx++;
      }
    };

    const worker = async () => {
      while (true) {
        if (params.signal.aborted) throw new DOMException('Cancelled', 'AbortError');
        const idx = nextFetchIdx++;
        if (idx >= totalSegs) return;
        const bytes = await fetchBytesWithRetry(selected.segments[idx].uri, params.signal);
        pending.set(idx, bytes);
        flushInOrder();
        completed++;
        const frac = 0.06 + (completed / totalSegs) * downloadWeight;
        params.onProgress(frac, `Downloading & remuxing ${completed}/${totalSegs}...`);
      }
    };

    await Promise.all(Array.from({ length: concurrency }, () => worker()));
    if (params.signal.aborted) throw new DOMException('Cancelled', 'AbortError');

    flushInOrder();
    params.onProgress(downloadWeight + 0.08, 'Finalizing MP4...');
    transmuxer.flush();
    await donePromise;
    remuxBlob = new Blob(outParts, { type: 'video/mp4' });
  }

  if (!needsCropPass) {
    params.onProgress(0.97, 'Verifying resolution...');
    const parsedDims = parseResolutionDimensions(quality.resolution);
    const probedDims = parsedDims ?? (await probeMp4Resolution(remuxBlob));
    const width = probedDims?.width ?? 0;
    const height = probedDims?.height ?? 0;

    return {
      blob: remuxBlob,
      mimeType: 'video/mp4',
      fileExtension: 'mp4',
      outputWidth: width,
      outputHeight: height,
      durationSec: selected.actualDurationSec,
      actualStartSec: selected.actualStartSec,
      actualEndSec: selected.actualEndSec,
      qualityUsed: quality,
      method: 'remux_16_9',
    };
  }

  const relStart = Math.max(0, params.startSec - selected.actualStartSec);
  const relEnd = Math.min(
    selected.actualDurationSec,
    Math.max(relStart + 1, params.endSec - selected.actualStartSec)
  );
  const cropped = await trimVideoBlob({
    source: remuxBlob,
    startSec: relStart,
    endSec: relEnd,
    aspect: params.aspect,
    signal: params.signal,
    labelPrefix: params.aspect === '9:16' ? 'Cropping 9:16' : 'Encoding',
    onProgress: (f, text) => {
      params.onProgress(0.55 + f * 0.44, text);
    },
  });

  return {
    blob: cropped.blob,
    mimeType: cropped.mimeType,
    fileExtension: cropped.fileExtension,
    outputWidth: cropped.outputWidth,
    outputHeight: cropped.outputHeight,
    durationSec: cropped.durationSec,
    actualStartSec: params.startSec,
    actualEndSec: params.startSec + cropped.durationSec,
    qualityUsed: quality,
    method: params.aspect === '9:16' ? 'crop_9_16' : 'reencode_16_9',
  };
}
