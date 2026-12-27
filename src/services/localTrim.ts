import type { AspectMode } from '../domain/types.ts';

export interface ExportCapabilities {
  canRemoteMp4Export: boolean;
  remoteExportReason: string;
  canLocalFileTrim: boolean;
  preferredMimeType: string;
  localTrimNote: string;
}

export function detectExportCapabilities(): ExportCapabilities {
  const candidates = [
    'video/mp4;codecs=avc1.42E01E,mp4a.40.2',
    'video/mp4',
    'video/webm;codecs=vp9,opus',
    'video/webm;codecs=vp8,opus',
    'video/webm',
  ];
  let preferredMimeType = '';
  if (typeof MediaRecorder !== 'undefined' && typeof MediaRecorder.isTypeSupported === 'function') {
    for (const mime of candidates) {
      if (MediaRecorder.isTypeSupported(mime)) {
        preferredMimeType = mime;
        break;
      }
    }
  }
  const hasCapture =
    typeof HTMLCanvasElement !== 'undefined' &&
    typeof HTMLCanvasElement.prototype.captureStream === 'function';
  const canLocalFileTrim = Boolean(preferredMimeType && hasCapture);
  const canRemoteMp4Export = typeof fetch === 'function' && typeof Blob !== 'undefined';

  return {
    canRemoteMp4Export,
    remoteExportReason:
      'Runs 100% in your browser with no paid server: 16:9 uses fast lossless MP4 remuxing (keyframe-aligned, ~2s snap); 9:16 crops via MediaRecorder at actual resolution.',
    canLocalFileTrim,
    preferredMimeType,
    localTrimNote: canLocalFileTrim
      ? `Vertical 9:16 & local trimming encode cleanly in your browser (${preferredMimeType.split(';')[0]}) at actual source resolution without upscaling.`
      : 'Your browser does not support MediaRecorder canvas capture for 9:16 cropping or local video trimming. Fast 16:9 MP4 remuxing still works.',
  };
}

export interface LocalTrimResult {
  blob: Blob;
  mimeType: string;
  outputWidth: number;
  outputHeight: number;
  durationSec: number;
  fileExtension: string;
}

export function computeActualOutputSize(
  sourceWidth: number,
  sourceHeight: number,
  aspect: AspectMode
): { width: number; height: number; cropX: number; cropY: number; cropW: number; cropH: number } {
  const sw = Math.max(2, Math.floor(sourceWidth));
  const sh = Math.max(2, Math.floor(sourceHeight));

  if (aspect === '16:9') {
    const w = sw % 2 === 0 ? sw : sw - 1;
    const h = sh % 2 === 0 ? sh : sh - 1;
    return { width: w, height: h, cropX: 0, cropY: 0, cropW: sw, cropH: sh };
  }

  const targetRatio = 9 / 16;
  const sourceRatio = sw / sh;
  let cropW: number;
  let cropH: number;
  let cropX: number;
  let cropY: number;

  if (sourceRatio > targetRatio) {
    cropH = sh;
    cropW = Math.max(2, Math.floor(sh * targetRatio));
    cropX = Math.floor((sw - cropW) / 2);
    cropY = 0;
  } else {
    cropW = sw;
    cropH = Math.max(2, Math.floor(sw / targetRatio));
    cropX = 0;
    cropY = Math.floor((sh - cropH) / 2);
  }

  const outW = cropW % 2 === 0 ? cropW : cropW - 1;
  const outH = cropH % 2 === 0 ? cropH : cropH - 1;
  return { width: outW, height: outH, cropX, cropY, cropW, cropH };
}

/**
 * Performs an in-browser trim/crop of a Blob or File.
 * Uses Web Audio API MediaStreamDestination (silent speaker output) + captureStream fallback,
 * and requestVideoFrameCallback + background timer fallback so switching tabs will not stall.
 */
export async function trimVideoBlob(params: {
  source: Blob;
  startSec: number;
  endSec: number;
  aspect: AspectMode;
  signal: AbortSignal;
  onProgress: (fraction: number, statusText: string) => void;
  labelPrefix?: string;
}): Promise<LocalTrimResult> {
  const caps = detectExportCapabilities();
  if (!caps.canLocalFileTrim) {
    throw new Error(caps.localTrimNote);
  }

  const objectUrl = URL.createObjectURL(params.source);
  const video = document.createElement('video');
  video.src = objectUrl;
  video.muted = false;
  video.playsInline = true;
  video.preload = 'auto';

  let audioCtx: AudioContext | null = null;
  const cleanup = () => {
    video.pause();
    video.src = '';
    URL.revokeObjectURL(objectUrl);
    if (audioCtx) {
      audioCtx.close().catch(() => {});
      audioCtx = null;
    }
  };

  try {
    await new Promise<void>((resolve, reject) => {
      const onMeta = () => resolve();
      const onErr = () => reject(new Error('Could not decode video stream in this browser.'));
      video.addEventListener('loadedmetadata', onMeta, { once: true });
      video.addEventListener('error', onErr, { once: true });
      if (params.signal.aborted) reject(new DOMException('Cancelled', 'AbortError'));
    });

    const maxDur = Number.isFinite(video.duration) && video.duration > 0 ? video.duration : params.endSec;
    const startSec = Math.max(0, Math.min(Math.max(0, maxDur - 0.5), params.startSec));
    const endSec = Math.max(startSec + 0.5, Math.min(maxDur, params.endSec));
    const trimDuration = Math.max(0.5, endSec - startSec);

    const dims = computeActualOutputSize(video.videoWidth, video.videoHeight, params.aspect);
    const canvas = document.createElement('canvas');
    canvas.width = dims.width;
    canvas.height = dims.height;
    const ctx = canvas.getContext('2d');
    if (!ctx) throw new Error('Could not initialize canvas 2D context.');

    await new Promise<void>((resolve, reject) => {
      const onSeeked = () => resolve();
      const onErr = () => reject(new Error('Could not seek video to clip start.'));
      video.addEventListener('seeked', onSeeked, { once: true });
      video.addEventListener('error', onErr, { once: true });
      video.currentTime = startSec;
    });

    const canvasStream = canvas.captureStream(30);

    // Route audio silently via Web Audio so clip doesn't blast through speakers while exporting
    let attachedAudio = false;
    try {
      const AudioCtx =
        window.AudioContext ||
        (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
      if (AudioCtx) {
        audioCtx = new AudioCtx();
        const sourceNode = audioCtx.createMediaElementSource(video);
        const destNode = audioCtx.createMediaStreamDestination();
        sourceNode.connect(destNode);
        for (const track of destNode.stream.getAudioTracks()) {
          canvasStream.addTrack(track);
          attachedAudio = true;
        }
      }
    } catch {
      attachedAudio = false;
    }

    if (!attachedAudio) {
      const mediaEl = video as HTMLVideoElement & {
        captureStream?: () => MediaStream;
        mozCaptureStream?: () => MediaStream;
      };
      const audioStream = mediaEl.captureStream?.() ?? mediaEl.mozCaptureStream?.();
      if (audioStream) {
        for (const track of audioStream.getAudioTracks()) {
          canvasStream.addTrack(track);
        }
      }
    }

    const mimeType = caps.preferredMimeType;
    const recorder = new MediaRecorder(canvasStream, {
      mimeType,
      videoBitsPerSecond: Math.max(1_500_000, Math.min(8_000_000, dims.width * dims.height * 4)),
    });
    const chunks: BlobPart[] = [];
    recorder.ondataavailable = (ev) => {
      if (ev.data && ev.data.size > 0) chunks.push(ev.data);
    };

    const donePromise = new Promise<Blob>((resolve, reject) => {
      recorder.onstop = () => {
        if (chunks.length === 0) reject(new Error('Recorder produced an empty file.'));
        else resolve(new Blob(chunks, { type: mimeType }));
      };
      recorder.onerror = () => reject(new Error('MediaRecorder failed while encoding.'));
    });

    let rafId = 0;
    let rvfcId = 0;
    let bgTimer = 0;
    let stopped = false;

    const prefix = params.labelPrefix ?? 'Trimming';
    const rvfcVideo = video as HTMLVideoElement & {
      requestVideoFrameCallback?: (cb: () => void) => number;
      cancelVideoFrameCallback?: (id: number) => void;
    };

    const stopAll = () => {
      if (stopped) return;
      stopped = true;
      cancelAnimationFrame(rafId);
      if (rvfcId && rvfcVideo.cancelVideoFrameCallback) {
        rvfcVideo.cancelVideoFrameCallback(rvfcId);
      }
      clearInterval(bgTimer);
      video.pause();
      if (recorder.state !== 'inactive') recorder.stop();
    };

    const abortHandler = () => {
      stopAll();
    };
    params.signal.addEventListener('abort', abortHandler, { once: true });

    const drawFrame = () => {
      if (stopped || params.signal.aborted) return;
      ctx.drawImage(
        video,
        dims.cropX,
        dims.cropY,
        dims.cropW,
        dims.cropH,
        0,
        0,
        dims.width,
        dims.height
      );
      const frac = Math.max(0, Math.min(1, (video.currentTime - startSec) / trimDuration));
      params.onProgress(frac, `${prefix} ${Math.round(frac * 100)}% (${dims.width}×${dims.height})`);
      if (video.currentTime >= endSec || video.ended) {
        stopAll();
        return;
      }
    };

    const scheduleNext = () => {
      if (stopped || params.signal.aborted) return;
      drawFrame();
      if (stopped) return;
      if (rvfcVideo.requestVideoFrameCallback) {
        rvfcId = rvfcVideo.requestVideoFrameCallback(scheduleNext);
      } else {
        rafId = requestAnimationFrame(scheduleNext);
      }
    };

    // Backup timer ensures progress & stop condition trigger even if the tab is backgrounded
    bgTimer = window.setInterval(() => {
      if (document.hidden && !stopped) {
        drawFrame();
      }
    }, 80);

    recorder.start(250);
    await video.play();
    scheduleNext();

    const blob = await donePromise;
    params.signal.removeEventListener('abort', abortHandler);
    stopAll();

    if (params.signal.aborted) {
      throw new DOMException('Cancelled', 'AbortError');
    }

    const fileExtension = mimeType.includes('mp4') ? 'mp4' : 'webm';
    return {
      blob,
      mimeType,
      outputWidth: dims.width,
      outputHeight: dims.height,
      durationSec: trimDuration,
      fileExtension,
    };
  } finally {
    cleanup();
  }
}

export async function trimLocalVideoFile(params: {
  file: File;
  startSec: number;
  endSec: number;
  aspect: AspectMode;
  signal: AbortSignal;
  onProgress: (fraction: number, statusText: string) => void;
}): Promise<LocalTrimResult> {
  return trimVideoBlob({
    source: params.file,
    startSec: params.startSec,
    endSec: params.endSec,
    aspect: params.aspect,
    signal: params.signal,
    onProgress: params.onProgress,
    labelPrefix: 'Trimming',
  });
}
