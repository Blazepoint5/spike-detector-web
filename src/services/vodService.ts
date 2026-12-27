import type { VodInfo, VodQuality } from '../domain/types.ts';

export function buildThumbnailProxyUrl(rawUrl: string | null | undefined): string {
  if (!rawUrl) return '';
  if (rawUrl.startsWith('/api/twitch/thumbnail')) return rawUrl;
  try {
    const parsed = new URL(rawUrl);
    if (parsed.protocol !== 'https:') return '';
    return `/api/twitch/thumbnail?url=${encodeURIComponent(rawUrl)}`;
  } catch {
    return '';
  }
}

export async function fetchVodInfo(vodIdOrUrl: string, signal?: AbortSignal): Promise<VodInfo> {
  const resp = await fetch(`/api/twitch/vod-info?vodId=${encodeURIComponent(vodIdOrUrl.trim())}`, {
    method: 'GET',
    signal,
  });
  const data = (await resp.json().catch(() => ({}))) as Partial<VodInfo> & { error?: string };
  if (!resp.ok) {
    throw new Error(data.error || `Failed to load VOD metadata (HTTP ${resp.status})`);
  }
  if (!data.vodId) {
    throw new Error('Twitch returned invalid VOD metadata.');
  }
  return {
    vodId: data.vodId,
    title: data.title || 'Untitled VOD',
    channelName: data.channelName || '',
    thumbnailUrl: data.thumbnailUrl || '',
    lengthSeconds: typeof data.lengthSeconds === 'number' ? data.lengthSeconds : 0,
  };
}

export async function fetchVodQualities(vodId: string, signal?: AbortSignal): Promise<VodQuality[]> {
  const resp = await fetch(`/api/twitch/qualities?vodId=${encodeURIComponent(vodId.trim())}`, {
    method: 'GET',
    signal,
  });
  const data = (await resp.json().catch(() => ({}))) as { qualities?: VodQuality[]; error?: string };
  if (!resp.ok) {
    throw new Error(data.error || `Failed to load video qualities (HTTP ${resp.status})`);
  }
  const qualities = Array.isArray(data.qualities) ? data.qualities : [];
  if (qualities.length === 0) {
    throw new Error('No playable video qualities found for this VOD.');
  }
  return qualities;
}

/** Matches VodDownloader.kt pickPreviewQuality: prefers 360p, then 480p, then lowest available. */
export function pickPreviewQuality(qualities: VodQuality[]): VodQuality | null {
  if (qualities.length === 0) return null;
  return (
    qualities.find((q) => q.resolution.endsWith('x360') || q.name.includes('360')) ??
    qualities.find((q) => q.resolution.endsWith('x480') || q.name.includes('480')) ??
    qualities[qualities.length - 1]
  );
}

/** Matches VodDownloader.kt matchQuality. */
export function matchQuality(qualities: VodQuality[], preferred?: string | null): VodQuality | null {
  if (qualities.length === 0) return null;
  if (!preferred || !preferred.trim()) return qualities[0];
  const p = preferred.trim().toLowerCase();
  const exact = qualities.find(
    (q) =>
      q.groupId.toLowerCase() === p ||
      q.name.toLowerCase() === p ||
      q.resolution.toLowerCase() === p
  );
  if (exact) return exact;

  const contains = qualities.find(
    (q) =>
      q.name.toLowerCase().includes(p) ||
      (q.resolution && p.includes(q.resolution.toLowerCase())) ||
      (q.groupId && p.includes(q.groupId.toLowerCase()))
  );
  if (contains) return contains;

  const hMatch = p.match(/(\d{3,4})p/);
  if (hMatch) {
    const h = hMatch[1];
    const byH = qualities.find(
      (q) => q.resolution.endsWith(`x${h}`) || q.name.includes(h) || q.groupId.includes(h)
    );
    if (byH) return byH;
  }
  return qualities[0];
}
