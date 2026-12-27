/**
 * Web-standard Twitch API & media proxy handlers shared by:
 * - Cloudflare Pages Functions (/functions/api/twitch/*.ts)
 * - AI Studio preview / Node Express adapter (/server.ts)
 *
 * Uses ONLY Web-standard Request, Response, URL, Headers, and fetch.
 * Zero Express, fs, app.listen, or native ffmpeg dependencies.
 */

export interface TwitchEnv {
  TWITCH_WEB_CLIENT_ID?: string;
  TWITCH_CHAT_CLIENT_ID?: string;
  TWITCH_COMMENTS_QUERY_HASH?: string;
}

const GQL_URL = 'https://gql.twitch.tv/gql';
const DEFAULT_WEB_CLIENT_ID = 'kimne78kx3ncx6brgo4mv6wki5h1ko';
const DEFAULT_CHAT_CLIENT_ID = 'kd1unb4b3q4t58fwlpcbzcbnm76a8fp';
const DEFAULT_COMMENTS_HASH = 'b70a3591ff0f4e0313d126c6a1502d79a1c02baebb288227c582044aa76adf6a';

const ALLOWED_EXACT_HOSTS = new Set(['gql.twitch.tv', 'usher.ttvnw.net']);
const ALLOWED_HOST_SUFFIXES = ['.ttvnw.net', '.jtvnw.net', '.cloudfront.net'];

function jsonResponse(data: unknown, status = 200): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      'Content-Type': 'application/json; charset=utf-8',
      'Cache-Control': 'no-store',
      'X-Content-Type-Options': 'nosniff',
    },
  });
}

function errorResponse(message: string, status = 400): Response {
  return jsonResponse({ error: message }, status);
}

function isIpLiteralOrPrivateHost(hostname: string): boolean {
  const h = hostname.toLowerCase().replace(/^\[|\]$/g, '');
  if (!h) return true;
  if (h === 'localhost' || h.endsWith('.local') || h.endsWith('.internal')) return true;
  // IPv4 literal check
  if (/^\d{1,3}(?:\.\d{1,3}){3}$/.test(h)) return true;
  // IPv6 literal check
  if (h.includes(':')) return true;
  return false;
}

export function validateUpstreamUrl(rawUrl: string): URL | null {
  let parsed: URL;
  try {
    parsed = new URL(rawUrl);
  } catch {
    return null;
  }
  if (parsed.protocol !== 'https:') return null;
  if (parsed.username || parsed.password) return null;
  const host = parsed.hostname.toLowerCase();
  if (isIpLiteralOrPrivateHost(host)) return null;
  if (ALLOWED_EXACT_HOSTS.has(host)) return parsed;
  if (ALLOWED_HOST_SUFFIXES.some((suffix) => host.endsWith(suffix) && host.length > suffix.length)) {
    return parsed;
  }
  return null;
}

export function validateVodId(raw: string | null | undefined): string | null {
  if (!raw) return null;
  const s = raw.trim();
  const urlMatch = s.match(/videos\/(\d+)/);
  if (urlMatch) {
    const id = urlMatch[1];
    return /^\d{1,12}$/.test(id) ? id : null;
  }
  if (/^\d{1,12}$/.test(s)) return s;
  return null;
}

function javaStringHashCode(str: string): number {
  let h = 0;
  for (let i = 0; i < str.length; i++) {
    h = (Math.imul(31, h) + str.charCodeAt(i)) | 0;
  }
  return h;
}

function parseRoot(text: string): Record<string, unknown> {
  const trimmed = text.trim();
  const parsed = JSON.parse(trimmed);
  if (Array.isArray(parsed)) {
    return (parsed[0] ?? {}) as Record<string, unknown>;
  }
  return (parsed ?? {}) as Record<string, unknown>;
}

function parseAttrs(line: string): Record<string, string> {
  const map: Record<string, string> = {};
  const attrRegex = /([A-Z0-9-]+)=("([^"]*)"|([^,]*))/g;
  let m: RegExpExecArray | null;
  while ((m = attrRegex.exec(line)) !== null) {
    const key = m[1];
    map[key] = m[2].startsWith('"') ? m[3] : m[4];
  }
  return map;
}

function getConfig(env?: TwitchEnv) {
  return {
    webClientId: env?.TWITCH_WEB_CLIENT_ID?.trim() || DEFAULT_WEB_CLIENT_ID,
    chatClientId: env?.TWITCH_CHAT_CLIENT_ID?.trim() || DEFAULT_CHAT_CLIENT_ID,
    commentsHash: env?.TWITCH_COMMENTS_QUERY_HASH?.trim() || DEFAULT_COMMENTS_HASH,
  };
}

async function fetchWithRetry(
  url: string,
  init: RequestInit,
  attempts = 3,
  timeoutMs = 15000
): Promise<Response> {
  let lastErr: unknown;
  for (let i = 0; i < attempts; i++) {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), timeoutMs);
    try {
      const resp = await fetch(url, { ...init, signal: controller.signal });
      if (resp.status >= 500 || resp.status === 429) {
        if (i < attempts - 1) {
          await new Promise((r) => setTimeout(r, 350 * (i + 1)));
          continue;
        }
      }
      return resp;
    } catch (err) {
      lastErr = err;
      if (i < attempts - 1) {
        await new Promise((r) => setTimeout(r, 350 * (i + 1)));
        continue;
      }
    } finally {
      clearTimeout(timer);
    }
  }
  throw lastErr instanceof Error ? lastErr : new Error('Upstream request failed');
}

export async function handleVodInfo(request: Request, env?: TwitchEnv): Promise<Response> {
  if (request.method === 'OPTIONS') {
    return new Response(null, { status: 204 });
  }
  try {
    let rawVod: string | null = null;
    const reqUrl = new URL(request.url);
    if (request.method === 'GET') {
      rawVod = reqUrl.searchParams.get('vodId');
    } else if (request.method === 'POST') {
      const body = (await request.json().catch(() => ({}))) as { vodId?: string };
      rawVod = body.vodId ?? reqUrl.searchParams.get('vodId');
    } else {
      return errorResponse('Method not allowed', 405);
    }

    const vodId = validateVodId(rawVod);
    if (!vodId) {
      return errorResponse('Invalid VOD ID. Provide a Twitch VOD URL or numeric ID (max 12 digits).', 400);
    }

    const cfg = getConfig(env);
    const query = `query{video(id:"${vodId}"){title,thumbnailURLs(height:360,width:640),lengthSeconds,owner{displayName}}}`;
    const resp = await fetchWithRetry(GQL_URL, {
      method: 'POST',
      headers: {
        'Client-ID': cfg.webClientId,
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({ query, variables: {} }),
    });

    const text = await resp.text();
    if (!resp.ok) {
      return errorResponse(`Twitch API returned HTTP ${resp.status}.`, 502);
    }

    const root = parseRoot(text);
    if (Array.isArray(root.errors) && root.errors.length > 0) {
      return errorResponse('Twitch rejected the VOD metadata query.', 502);
    }
    const video = (root.data as Record<string, unknown> | undefined)?.video as
      | Record<string, unknown>
      | null
      | undefined;
    if (!video) {
      return errorResponse('VOD not found (expired, deleted, or sub-only).', 404);
    }

    const thumbs = Array.isArray(video.thumbnailURLs) ? video.thumbnailURLs : [];
    const rawThumb = typeof thumbs[0] === 'string' ? thumbs[0] : '';
    const validThumb = rawThumb && validateUpstreamUrl(rawThumb) ? rawThumb : '';
    const owner = video.owner as Record<string, unknown> | undefined;

    return jsonResponse({
      vodId,
      title: typeof video.title === 'string' ? video.title : 'Untitled VOD',
      channelName: typeof owner?.displayName === 'string' ? owner.displayName : '',
      thumbnailUrl: validThumb,
      lengthSeconds: typeof video.lengthSeconds === 'number' ? video.lengthSeconds : 0,
    });
  } catch (err) {
    const msg = err instanceof Error ? err.message : 'Failed to load VOD info';
    return errorResponse(msg, 502);
  }
}

export async function handleChatPage(request: Request, env?: TwitchEnv): Promise<Response> {
  if (request.method === 'OPTIONS') {
    return new Response(null, { status: 204 });
  }
  if (request.method !== 'POST') {
    return errorResponse('Method not allowed', 405);
  }

  try {
    const body = (await request.json().catch(() => null)) as {
      vodId?: string;
      offsetSec?: number | null;
      cursor?: string | null;
    } | null;

    const vodId = validateVodId(body?.vodId);
    if (!vodId) {
      return errorResponse('Invalid VOD ID.', 400);
    }

    const cursor = typeof body?.cursor === 'string' && body.cursor.trim() ? body.cursor.trim() : null;
    const rawOffset = typeof body?.offsetSec === 'number' && Number.isFinite(body.offsetSec)
      ? Math.max(0, Math.floor(body.offsetSec))
      : 0;

    const variables: Record<string, unknown> = { videoID: vodId };
    if (cursor) {
      variables.cursor = cursor;
    } else {
      variables.contentOffsetSeconds = rawOffset;
    }

    const cfg = getConfig(env);
    const payload = {
      operationName: 'VideoCommentsByOffsetOrCursor',
      variables,
      extensions: {
        persistedQuery: {
          version: 1,
          sha256Hash: cfg.commentsHash,
        },
      },
    };

    const resp = await fetchWithRetry(GQL_URL, {
      method: 'POST',
      headers: {
        'Client-ID': cfg.chatClientId,
        'Content-Type': 'application/json',
      },
      body: JSON.stringify(payload),
    });

    const text = await resp.text();
    if (!resp.ok) {
      return errorResponse(`Twitch chat API returned HTTP ${resp.status}.`, 502);
    }

    const root = parseRoot(text);
    if (Array.isArray(root.errors) && root.errors.length > 0) {
      return errorResponse('Twitch rejected the chat page query.', 502);
    }
    const video = (root.data as Record<string, unknown> | undefined)?.video as
      | Record<string, unknown>
      | null
      | undefined;
    if (!video) {
      return errorResponse('VOD not found (expired, deleted, or sub-only).', 404);
    }

    const comments = video.comments as Record<string, unknown> | null | undefined;
    const edges = Array.isArray(comments?.edges) ? (comments.edges as Array<Record<string, unknown>>) : null;
    if (!comments || !edges) {
      return jsonResponse({
        messages: [],
        lastCursor: null,
        hasNextPage: false,
        lastOffsetSec: null,
        emptyPage: true,
      });
    }

    const messages: Array<{
      id: string;
      offsetSec: number;
      userId: string;
      userHash: number;
      hasEmote: boolean;
      text: string;
    }> = [];

    let lastCursor: string | null = null;
    let lastOffsetSec: number | null = null;

    for (const edge of edges) {
      if (typeof edge.cursor === 'string' && edge.cursor.length > 0) {
        lastCursor = edge.cursor;
      }
      const node = edge.node as Record<string, unknown> | null | undefined;
      if (!node || node.commenter === null || node.commenter === undefined) continue;
      if (typeof node.contentOffsetSeconds !== 'number' || !Number.isFinite(node.contentOffsetSeconds)) {
        continue;
      }
      const offsetSec = node.contentOffsetSeconds;
      lastOffsetSec = offsetSec;

      const commenter = node.commenter as Record<string, unknown>;
      const userId = typeof commenter.id === 'string' ? commenter.id : '';
      let hasEmote = false;
      let textOut = '';
      const msg = node.message as Record<string, unknown> | undefined;
      const frags = Array.isArray(msg?.fragments) ? (msg.fragments as Array<Record<string, unknown>>) : null;
      if (frags && frags.length > 0) {
        const parts: string[] = [];
        for (const f of frags) {
          if (f.emote !== null && f.emote !== undefined) hasEmote = true;
          if (typeof f.text === 'string') parts.push(f.text);
        }
        textOut = parts.join('').trim().replace(/\s+/g, ' ').slice(0, 100);
      }

      const id = typeof node.id === 'string' ? node.id : '';
      messages.push({
        id,
        offsetSec,
        userId,
        userHash: userId ? javaStringHashCode(userId) : 0,
        hasEmote,
        text: textOut,
      });
    }

    const pageInfo = comments.pageInfo as Record<string, unknown> | undefined;
    const hasNextPage = Boolean(pageInfo?.hasNextPage);

    return jsonResponse({
      messages,
      lastCursor,
      hasNextPage,
      lastOffsetSec,
      emptyPage: false,
    });
  } catch (err) {
    const msg = err instanceof Error ? err.message : 'Failed to load chat page';
    return errorResponse(msg, 502);
  }
}

export async function handleQualities(request: Request, env?: TwitchEnv): Promise<Response> {
  if (request.method === 'OPTIONS') {
    return new Response(null, { status: 204 });
  }
  if (request.method !== 'GET') {
    return errorResponse('Method not allowed', 405);
  }

  try {
    const reqUrl = new URL(request.url);
    const vodId = validateVodId(reqUrl.searchParams.get('vodId'));
    if (!vodId) {
      return errorResponse('Invalid VOD ID.', 400);
    }

    const cfg = getConfig(env);
    const query =
      'query PlaybackAccessToken_Template($login: String!, $isLive: Boolean!, $vodID: ID!, $isVod: Boolean!, $playerType: String!) { ' +
      'streamPlaybackAccessToken(channelName: $login, params: {platform: "web", playerBackend: "mediaplayer", playerType: $playerType}) @include(if: $isLive) { value signature __typename } ' +
      'videoPlaybackAccessToken(id: $vodID, params: {platform: "web", playerBackend: "mediaplayer", playerType: $playerType}) @include(if: $isVod) { value signature __typename }}';

    const tokenResp = await fetchWithRetry(GQL_URL, {
      method: 'POST',
      headers: {
        'Client-ID': cfg.webClientId,
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({
        operationName: 'PlaybackAccessToken_Template',
        query,
        variables: {
          isLive: false,
          login: '',
          isVod: true,
          vodID: vodId,
          playerType: 'embed',
        },
      }),
    });

    const tokenText = await tokenResp.text();
    if (!tokenResp.ok) {
      return errorResponse(`Playback token request failed (HTTP ${tokenResp.status}).`, 502);
    }
    const tokenRoot = parseRoot(tokenText);
    const tok = (tokenRoot.data as Record<string, unknown> | undefined)?.videoPlaybackAccessToken as
      | Record<string, unknown>
      | null
      | undefined;
    const tokenVal = typeof tok?.value === 'string' ? tok.value : '';
    const sig = typeof tok?.signature === 'string' ? tok.signature : '';
    if (!tokenVal || !sig) {
      return errorResponse('No playback token returned for this VOD (deleted, expired, or private).', 404);
    }

    const masterUrl =
      `https://usher.ttvnw.net/vod/v2/${vodId}.m3u8` +
      `?sig=${encodeURIComponent(sig)}&token=${encodeURIComponent(tokenVal)}` +
      '&allow_source=true&allow_audio_only=false&include_unavailable=true' +
      '&platform=web&player_backend=mediaplayer&playlist_include_framerate=true' +
      '&supported_codecs=h265,h264';

    const m3u8Resp = await fetchWithRetry(masterUrl, { method: 'GET' });
    const m3u8 = await m3u8Resp.text();
    if (
      m3u8Resp.status === 403 &&
      (m3u8.includes('vod_manifest_restricted') || m3u8.includes('unauthorized_entitlements'))
    ) {
      return errorResponse('Sub-only VOD (requires subscriber authorization).', 403);
    }
    if (!m3u8Resp.ok) {
      return errorResponse(`Failed to load master playlist (HTTP ${m3u8Resp.status}).`, 502);
    }

    const mediaNames = new Map<string, string>();
    const qualities: Array<{
      name: string;
      groupId: string;
      resolution: string;
      fps: number;
      bandwidth: number;
      codecs: string;
      url: string;
      proxiedUrl: string;
    }> = [];

    let pendingAttrs: Record<string, string> | null = null;
    for (const raw of m3u8.split(/\r?\n/)) {
      const line = raw.trim();
      if (!line) continue;
      if (line.startsWith('#EXT-X-MEDIA:')) {
        const attrs = parseAttrs(line.slice('#EXT-X-MEDIA:'.length));
        if (attrs.TYPE === 'VIDEO' && attrs['GROUP-ID']) {
          mediaNames.set(attrs['GROUP-ID'], attrs.NAME || attrs['GROUP-ID']);
        }
      } else if (line.startsWith('#EXT-X-STREAM-INF:')) {
        pendingAttrs = parseAttrs(line.slice('#EXT-X-STREAM-INF:'.length));
      } else if (!line.startsWith('#') && pendingAttrs) {
        const attrs = pendingAttrs;
        pendingAttrs = null;
        const gid = attrs.VIDEO || '';
        if (gid === 'audio_only') continue;
        if (!validateUpstreamUrl(line)) continue;
        const resolution = attrs.RESOLUTION || '';
        const bandwidth = Number.parseInt(attrs.BANDWIDTH || '0', 10) || 0;
        const fps = Number.parseFloat(attrs['FRAME-RATE'] || '0') || 0;
        const codecs = attrs.CODECS || '';
        const name = mediaNames.get(gid) || resolution || gid;
        qualities.push({
          name,
          groupId: gid,
          resolution,
          fps,
          bandwidth,
          codecs,
          url: line,
          proxiedUrl: `/api/twitch/hls?url=${encodeURIComponent(line)}`,
        });
      }
    }

    if (qualities.length === 0) {
      return errorResponse('No playable video qualities found in VOD playlist.', 404);
    }

    qualities.sort((a, b) => {
      const aSource = a.groupId === 'chunked' || a.name.toLowerCase().includes('source') ? 1 : 0;
      const bSource = b.groupId === 'chunked' || b.name.toLowerCase().includes('source') ? 1 : 0;
      if (aSource !== bSource) return bSource - aSource;
      return b.bandwidth - a.bandwidth;
    });

    return jsonResponse({ vodId, qualities });
  } catch (err) {
    const msg = err instanceof Error ? err.message : 'Failed to load VOD qualities';
    return errorResponse(msg, 502);
  }
}

function rewritePlaylistUrls(m3u8: string, baseUrl: URL): string {
  const lines = m3u8.split(/\r?\n/);
  const out: string[] = [];
  for (const line of lines) {
    const trimmed = line.trim();
    if (!trimmed) {
      out.push(line);
      continue;
    }
    if (trimmed.startsWith('#')) {
      // Rewrite URI="..." inside EXT-X-MAP / EXT-X-MEDIA tags
      const rewritten = line.replace(/URI="([^"]+)"/g, (_match, uri: string) => {
        try {
          const resolved = new URL(uri, baseUrl).toString();
          if (!validateUpstreamUrl(resolved)) return `URI="${uri}"`;
          return `URI="/api/twitch/hls?url=${encodeURIComponent(resolved)}"`;
        } catch {
          return `URI="${uri}"`;
        }
      });
      out.push(rewritten);
    } else {
      try {
        const resolved = new URL(trimmed, baseUrl).toString();
        if (validateUpstreamUrl(resolved)) {
          out.push(`/api/twitch/hls?url=${encodeURIComponent(resolved)}`);
        } else {
          out.push(line);
        }
      } catch {
        out.push(line);
      }
    }
  }
  return out.join('\n');
}

export async function handleHlsProxy(request: Request): Promise<Response> {
  if (request.method === 'OPTIONS') {
    return new Response(null, { status: 204 });
  }
  if (request.method !== 'GET' && request.method !== 'HEAD') {
    return errorResponse('Method not allowed', 405);
  }

  const reqUrl = new URL(request.url);
  const rawTarget = reqUrl.searchParams.get('url');
  if (!rawTarget) return errorResponse('Missing url parameter.', 400);

  const target = validateUpstreamUrl(rawTarget);
  if (!target) {
    return errorResponse('Disallowed upstream media host.', 403);
  }

  try {
    const forwardHeaders: Record<string, string> = {};
    const range = request.headers.get('range');
    if (range) forwardHeaders.Range = range;

    const upstream = await fetchWithRetry(
      target.toString(),
      { method: request.method, headers: forwardHeaders, redirect: 'manual' },
      2,
      20000
    );

    if (upstream.status >= 300 && upstream.status < 400) {
      return errorResponse('Unexpected redirect from upstream media host.', 502);
    }

    const contentType = upstream.headers.get('content-type') || '';
    const isPlaylist =
      target.pathname.toLowerCase().endsWith('.m3u8') ||
      contentType.toLowerCase().includes('mpegurl');

    if (isPlaylist && upstream.ok && request.method === 'GET') {
      const text = await upstream.text();
      const rewritten = rewritePlaylistUrls(text, target);
      return new Response(rewritten, {
        status: 200,
        headers: {
          'Content-Type': 'application/vnd.apple.mpegurl; charset=utf-8',
          'Cache-Control': 'private, max-age=30',
          'X-Content-Type-Options': 'nosniff',
        },
      });
    }

    const headers = new Headers();
    headers.set('Content-Type', contentType || 'application/octet-stream');
    headers.set('X-Content-Type-Options', 'nosniff');
    const contentLength = upstream.headers.get('content-length');
    if (contentLength) headers.set('Content-Length', contentLength);
    const contentRange = upstream.headers.get('content-range');
    if (contentRange) headers.set('Content-Range', contentRange);
    const acceptRanges = upstream.headers.get('accept-ranges');
    if (acceptRanges) headers.set('Accept-Ranges', acceptRanges);
    headers.set('Cache-Control', 'private, max-age=300');

    return new Response(upstream.body, {
      status: upstream.status,
      headers,
    });
  } catch (err) {
    const msg = err instanceof Error ? err.message : 'Failed to proxy media';
    return errorResponse(msg, 502);
  }
}

export async function handleThumbnailProxy(request: Request): Promise<Response> {
  if (request.method === 'OPTIONS') {
    return new Response(null, { status: 204 });
  }
  if (request.method !== 'GET') {
    return errorResponse('Method not allowed', 405);
  }

  const reqUrl = new URL(request.url);
  const rawTarget = reqUrl.searchParams.get('url');
  if (!rawTarget) return errorResponse('Missing url parameter.', 400);

  const target = validateUpstreamUrl(rawTarget);
  if (!target) {
    return errorResponse('Disallowed thumbnail host.', 403);
  }

  try {
    const upstream = await fetchWithRetry(
      target.toString(),
      { method: 'GET', redirect: 'manual' },
      2,
      10000
    );
    if (!upstream.ok) {
      return errorResponse(`Thumbnail fetch failed (HTTP ${upstream.status}).`, upstream.status === 404 ? 404 : 502);
    }
    const contentType = upstream.headers.get('content-type') || 'image/jpeg';
    if (!contentType.startsWith('image/')) {
      return errorResponse('Upstream response was not an image.', 502);
    }
    return new Response(upstream.body, {
      status: 200,
      headers: {
        'Content-Type': contentType,
        'Cache-Control': 'public, max-age=3600',
        'X-Content-Type-Options': 'nosniff',
      },
    });
  } catch (err) {
    const msg = err instanceof Error ? err.message : 'Failed to load thumbnail';
    return errorResponse(msg, 502);
  }
}
