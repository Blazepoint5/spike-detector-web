import assert from 'node:assert/strict';
import { describe, it } from 'node:test';
import {
  concatByteArrays,
  parseHlsMediaPlaylist,
  parseResolutionDimensions,
  patchMp4HeaderDuration,
  pickExportQuality,
  selectHlsSegmentsForRange,
} from './hlsClip.ts';
import type { VodQuality } from './types.ts';

describe('hlsClip', () => {
  it('parses MPEG-TS Twitch media playlists with accurate cumulative timestamps', () => {
    const m3u8 = [
      '#EXTM3U',
      '#EXT-X-VERSION:3',
      '#EXT-X-TARGETDURATION:10',
      '#EXTINF:10.000,',
      '/api/twitch/hls?url=https%3A%2F%2Fvod.ttvnw.net%2F0.ts',
      '#EXTINF:10.500,',
      '/api/twitch/hls?url=https%3A%2F%2Fvod.ttvnw.net%2F1.ts',
      '#EXT-X-DISCONTINUITY',
      '#EXTINF:9.500,',
      '/api/twitch/hls?url=https%3A%2F%2Fvod.ttvnw.net%2F2.ts',
      '#EXT-X-ENDLIST',
    ].join('\n');

    const playlist = parseHlsMediaPlaylist(m3u8);
    assert.equal(playlist.isFmp4, false);
    assert.equal(playlist.initUri, null);
    assert.equal(playlist.segments.length, 3);
    assert.equal(playlist.totalDurationSec, 30);
    assert.equal(playlist.segments[1].startSec, 10);
    assert.equal(playlist.segments[1].endSec, 20.5);
    assert.equal(playlist.segments[2].discontinuity, true);
  });

  it('detects fMP4 playlists via EXT-X-MAP and .m4s segment URLs', () => {
    const m3u8 = [
      '#EXTM3U',
      '#EXT-X-MAP:URI="/api/twitch/hls?url=https%3A%2F%2Fvod.ttvnw.net%2Finit-0.mp4"',
      '#EXTINF:2.000,',
      '/api/twitch/hls?url=https%3A%2F%2Fvod.ttvnw.net%2F0.m4s',
      '#EXTINF:2.000,',
      '/api/twitch/hls?url=https%3A%2F%2Fvod.ttvnw.net%2F1.m4s',
    ].join('\n');

    const playlist = parseHlsMediaPlaylist(m3u8);
    assert.equal(playlist.isFmp4, true);
    assert.ok(playlist.initUri?.includes('init-0.mp4'));
    assert.equal(playlist.segments.length, 2);
  });

  it('selects only segments overlapping the requested range', () => {
    const m3u8 = [
      '#EXTM3U',
      '#EXTINF:10.0,',
      '/api/twitch/hls?url=seg0.ts',
      '#EXTINF:10.0,',
      '/api/twitch/hls?url=seg1.ts',
      '#EXTINF:10.0,',
      '/api/twitch/hls?url=seg2.ts',
      '#EXTINF:10.0,',
      '/api/twitch/hls?url=seg3.ts',
    ].join('\n');
    const playlist = parseHlsMediaPlaylist(m3u8);

    const clip = selectHlsSegmentsForRange(playlist, 12, 28);
    assert.deepEqual(
      clip.segments.map((s) => s.index),
      [1, 2]
    );
    assert.equal(clip.actualStartSec, 10);
    assert.equal(clip.actualEndSec, 30);
    assert.equal(clip.actualDurationSec, 20);
  });

  it('prefers matching H.264 quality over HEVC for browser MP4 compatibility', () => {
    const qualities: VodQuality[] = [
      {
        name: '1080p60 (HEVC)',
        groupId: 'chunked',
        resolution: '1920x1080',
        fps: 60,
        bandwidth: 8000000,
        codecs: 'hvc1.1.6.L123.B0,mp4a.40.2',
        url: 'https://vod.ttvnw.net/hevc.m3u8',
        proxiedUrl: '/api/twitch/hls?url=hevc',
      },
      {
        name: '1080p60',
        groupId: '1080p60',
        resolution: '1920x1080',
        fps: 60,
        bandwidth: 6000000,
        codecs: 'avc1.64002A,mp4a.40.2',
        url: 'https://vod.ttvnw.net/h264.m3u8',
        proxiedUrl: '/api/twitch/hls?url=h264',
      },
    ];
    const picked = pickExportQuality(qualities, qualities[0]);
    assert.equal(picked?.groupId, '1080p60');
  });

  it('parses resolution strings and concatenates byte arrays cleanly', () => {
    assert.deepEqual(parseResolutionDimensions('1920x1080'), { width: 1920, height: 1080 });
    assert.deepEqual(parseResolutionDimensions('1280×720'), { width: 1280, height: 720 });
    assert.equal(parseResolutionDimensions('unknown'), null);
    assert.deepEqual(
      Array.from(concatByteArrays([new Uint8Array([1, 2]), new Uint8Array([3, 4, 5])])),
      [1, 2, 3, 4, 5]
    );
  });

  it('patches mvhd version-0 duration inside an MP4 moov box', () => {
    // Minimal ftyp (8) + moov (8 + mvhd(28)) = 44 bytes
    const buf = new Uint8Array(44);
    const view = new DataView(buf.buffer);
    // ftyp box
    view.setUint32(0, 8, false);
    buf.set([0x66, 0x74, 0x79, 0x70], 4);
    // moov box (size 36)
    view.setUint32(8, 36, false);
    buf.set([0x6d, 0x6f, 0x6f, 0x76], 12);
    // mvhd box (size 28)
    view.setUint32(16, 28, false);
    buf.set([0x6d, 0x76, 0x68, 0x64], 20);
    // version = 0 at offset 24, timescale = 1000 at offset 36, duration = 0 at offset 40
    view.setUint32(36, 1000, false);
    view.setUint32(40, 0, false);

    const patched = patchMp4HeaderDuration(buf, 25.5);
    const pView = new DataView(patched.buffer);
    assert.equal(pView.getUint32(40, false), 25500);
    assert.notEqual(patched, buf);

    const sameRef = patchMp4HeaderDuration(buf, 12.25, true);
    assert.equal(sameRef, buf);
    assert.equal(new DataView(buf.buffer).getUint32(40, false), 12250);
  });
});
