import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import {
  formatCompactDuration,
  formatTimestamp,
  parseFlexibleTimestamp,
  parseTimestamp,
  formatTwitchTimestampQuery,
} from './timeFormat.ts';
import {
  extendPeaksForWindow,
  findPeaks,
  isGreeting,
  isSpamOrGiveaway,
  parseVodId,
  readChatJson,
  sanitizeRangeForLength,
  searchKeywords,
  suggestBucket,
} from './spikeDetector.ts';
import {
  computePercentileAxisMax,
  downsampleCountsMaxPool,
  findHighestScoringPeakIndex,
} from './chartMath.ts';
import {
  computeCoverageFraction,
  computeMissingIntervals,
  computeNextChunkStep,
  deduplicateAndSortMessages,
  mergeIntervals,
  planChatChunks,
} from './chatCoverage.ts';
import {
  buildTwitchVodTimestampUrl,
  serializePeaksCsv,
  serializePeaksJson,
} from './exporters.ts';
import {
  isTimeframeBoundedInside,
  type ChatData,
  type ChatMessage,
} from './types.ts';

describe('timeFormat', () => {
  it('parseFlexibleTimestamp supports all Android formats', () => {
    assert.equal(parseFlexibleTimestamp('1:21:00'), 4860);
    assert.equal(parseFlexibleTimestamp('1h 21m'), 4860);
    assert.equal(parseFlexibleTimestamp('1h21m'), 4860);
    assert.equal(parseFlexibleTimestamp('h1 m21'), 4860);
    assert.equal(parseFlexibleTimestamp('4860'), 4860);
    assert.equal(parseFlexibleTimestamp('3h 15m'), 11700);
    assert.equal(parseFlexibleTimestamp('h3 m15 s10'), 11710);
    assert.equal(parseFlexibleTimestamp('07:40'), 460);
    assert.equal(parseFlexibleTimestamp('1m 35s'), 95);
    assert.equal(parseFlexibleTimestamp(''), null);
    assert.equal(parseFlexibleTimestamp('abc'), null);
    assert.equal(parseFlexibleTimestamp('1h 2h'), null);
    assert.equal(parseFlexibleTimestamp('1x 2y'), null);
  });

  it('formatCompactDuration and formatTimestamp format cleanly', () => {
    assert.equal(formatCompactDuration(4860), '1h 21m');
    assert.equal(formatCompactDuration(11700 - 4860), '1h 54m');
    assert.equal(formatCompactDuration(95), '1m 35s');
    assert.equal(formatCompactDuration(0), '0s');
    assert.equal(formatTimestamp(68860), '19:07:40');
    assert.equal(parseTimestamp('19:07:40'), 68860);
    assert.equal(formatTwitchTimestampQuery(4865), '1h21m5s');
  });
});

describe('timeframe bounds', () => {
  it('isTimeframeBoundedInside handles full and partial chat', () => {
    const fullChat: ChatData = {
      times: [10, 5000],
      videoLength: 18000,
      messages: [],
      fetchedStartSec: null,
      fetchedEndSec: null,
    };
    assert.equal(isTimeframeBoundedInside({ startSec: 4860, endSec: 11700 }, fullChat), true);
    assert.equal(isTimeframeBoundedInside({ startSec: null, endSec: null }, fullChat), true);

    const partialChat: ChatData = {
      times: [4860, 9000],
      videoLength: 18000,
      messages: [],
      fetchedStartSec: 4860,
      fetchedEndSec: 11700,
    };
    assert.equal(isTimeframeBoundedInside({ startSec: 4860, endSec: 11700 }, partialChat), true);
    assert.equal(isTimeframeBoundedInside({ startSec: 5400, endSec: 10800 }, partialChat), true);
    assert.equal(isTimeframeBoundedInside({ startSec: 3600, endSec: 11700 }, partialChat), false);
    assert.equal(isTimeframeBoundedInside({ startSec: 4860, endSec: 12600 }, partialChat), false);
    assert.equal(isTimeframeBoundedInside({ startSec: null, endSec: null }, partialChat), false);
  });

  it('sanitizeRangeForLength matches ViewModel rules', () => {
    assert.deepEqual(sanitizeRangeForLength({ startSec: 100, endSec: 105 }, 500), {
      startSec: 100,
      endSec: null,
    });
    assert.deepEqual(sanitizeRangeForLength({ startSec: 495, endSec: null }, 500), {
      startSec: null,
      endSec: null,
    });
  });
});

describe('parseVodId', () => {
  it('parses URLs and IDs and rejects concatenated IDs', () => {
    assert.equal(parseVodId('https://www.twitch.tv/videos/2345678901'), '2345678901');
    assert.equal(parseVodId('2345678901'), '2345678901');
    assert.throws(() => parseVodId('2345678901234'), /two VOD IDs/);
    assert.throws(() => parseVodId('not-a-vod'), /Could not find/);
  });
});

describe('SpikeDetector', () => {
  it('findPeaks filters to timeframe and clamps edges', () => {
    const times: number[] = [];
    const msgs: ChatMessage[] = [];
    const addBurst = (centerSec: number, count: number, text: string) => {
      for (let i = 0; i < count; i++) {
        const t = centerSec + (i % 5);
        times.push(t);
        msgs.push({ offsetSec: t, userHash: i + 1, hasEmote: true, text });
      }
    };

    for (let s = 0; s < 18000; s += 30) {
      times.push(s);
      msgs.push({ offsetSec: s, userHash: (s % 50) + 1000, hasEmote: false, text: 'chatting' });
    }
    addBurst(600, 80, 'KEKW');
    addBurst(16000, 90, 'POG');
    addBurst(4860, 30, 'insane pog');
    addBurst(8000, 40, 'lmao kekw');

    const chat: ChatData = {
      times,
      videoLength: 18000,
      messages: msgs,
      fetchedStartSec: null,
      fetchedEndSec: null,
    };

    const clamped = findPeaks(chat, {
      bucket: 10,
      top: 5,
      before: 20,
      after: 10,
      gap: 90,
      smartFilter: true,
      rangeStartSec: 4860,
      rangeEndSec: 11700,
      clampToRange: true,
    });

    assert.equal(clamped.rangeStartSec, 4860);
    assert.equal(clamped.rangeEndSec, 11700);
    assert.ok(clamped.peaks.length > 0);
    assert.ok(clamped.peaks.every((p) => p.t >= 4860 && p.t <= 11700));
    assert.ok(clamped.peaks.every((p) => p.start >= 4860 && p.end <= 11700 && p.end > p.start));
    assert.ok(clamped.messageCount < clamped.totalMessageCount);

    const unclamped = findPeaks(chat, {
      bucket: 10,
      top: 5,
      before: 20,
      after: 10,
      gap: 90,
      smartFilter: true,
      rangeStartSec: 4860,
      rangeEndSec: 11700,
      clampToRange: false,
    });
    const boundaryPeak = unclamped.peaks.find((p) => p.t === 4860);
    assert.ok(boundaryPeak && boundaryPeak.start === 4840);
  });

  it('partial fetch does not inflate boundary scores from leading zeros', () => {
    const times: number[] = [];
    for (let s = 4860; s <= 11700; s += 2) times.push(s);
    const partialChat: ChatData = {
      times,
      videoLength: 18000,
      messages: [],
      fetchedStartSec: 4860,
      fetchedEndSec: 11700,
    };
    const analysis = findPeaks(partialChat, {
      bucket: 10,
      top: 5,
      smartFilter: false,
      rangeStartSec: 4860,
      rangeEndSec: 11700,
      clampToRange: true,
    });
    const edgePeak = analysis.peaks.find((p) => p.t === 4860);
    if (edgePeak) {
      assert.ok(edgePeak.score < 2.0, `Expected edge score < 2.0, got ${edgePeak.score}`);
    }
  });

  it('searchKeywords respects timeframe bounds and clamps', () => {
    const msgs: ChatMessage[] = [
      { offsetSec: 100, userHash: 1, hasEmote: false, text: 'kekw' },
      { offsetSec: 102, userHash: 2, hasEmote: false, text: 'kekw' },
      { offsetSec: 4865, userHash: 1, hasEmote: false, text: 'kekw' },
      { offsetSec: 4867, userHash: 2, hasEmote: false, text: 'kekw' },
      { offsetSec: 15000, userHash: 1, hasEmote: false, text: 'kekw' },
      { offsetSec: 15002, userHash: 2, hasEmote: false, text: 'kekw' },
    ];
    const chat: ChatData = {
      times: msgs.map((m) => m.offsetSec),
      videoLength: 18000,
      messages: msgs,
      fetchedStartSec: null,
      fetchedEndSec: null,
    };
    const results = searchKeywords(chat, 'kekw', {
      bucket: 10,
      before: 20,
      after: 10,
      rangeStartSec: 4860,
      rangeEndSec: 11700,
      clampToRange: true,
    });
    assert.equal(results.length, 1);
    assert.equal(results[0].t, 4860);
    assert.equal(results[0].start, 4860);
    assert.ok(results[0].end <= 11700);
    assert.equal(results[0].tag, '🔎 2 users');
  });

  it('suggestBucket uses active timeframe span instead of full VOD', () => {
    const times = Array.from({ length: 60 }, (_, i) => 4860 + i * 2);
    const chat: ChatData = {
      times,
      videoLength: 18000,
      messages: [],
      fetchedStartSec: null,
      fetchedEndSec: null,
    };
    assert.equal(suggestBucket(chat), 40);
    assert.equal(suggestBucket(chat, 4860, 4980), 10);
  });

  it('smartFilter penalizes greetings, giveaways, and clone spam while boosting clip-it reactions', () => {
    assert.equal(isGreeting('hi chat'), true);
    assert.equal(isGreeting('hello kreek'), true);
    assert.equal(isGreeting('hi pog'), false);
    assert.equal(isSpamOrGiveaway('!join'), true);
    assert.equal(isSpamOrGiveaway('pick me giveaway'), true);
    assert.equal(isSpamOrGiveaway('w'), false);

    const msgs: ChatMessage[] = [];
    // Steady baseline
    for (let s = 0; s < 1200; s += 20) {
      msgs.push({ offsetSec: s, userHash: s + 10, hasEmote: false, text: 'nice stream' });
    }
    // Giveaway spam burst at 200s (20 msgs)
    for (let i = 0; i < 20; i++) {
      msgs.push({ offsetSec: 200 + (i % 4), userHash: 100 + i, hasEmote: false, text: 'pick me giveaway' });
    }
    // Greeting raid burst at 400s (20 msgs)
    for (let i = 0; i < 20; i++) {
      msgs.push({ offsetSec: 400 + (i % 4), userHash: 200 + i, hasEmote: false, text: 'hi chat' });
    }
    // Organic clip-it burst at 700s (16 msgs)
    for (let i = 0; i < 16; i++) {
      msgs.push({ offsetSec: 700 + (i % 4), userHash: 300 + i, hasEmote: true, text: 'INSANE CLIP IT POG' });
    }
    // Clone spam burst at 950s (20 msgs)
    for (let i = 0; i < 20; i++) {
      msgs.push({ offsetSec: 950 + (i % 4), userHash: 400 + i, hasEmote: false, text: 'option one vote' });
    }

    const chat: ChatData = {
      times: msgs.map((m) => m.offsetSec),
      videoLength: 1200,
      messages: msgs,
      fetchedStartSec: null,
      fetchedEndSec: null,
    };

    const res = findPeaks(chat, { bucket: 10, top: 2, smartFilter: true, gap: 90 });
    assert.ok(res.peaks.length >= 1);
    const topIdx = findHighestScoringPeakIndex(res.peaks);
    assert.ok(topIdx !== null);
    assert.equal(res.peaks[topIdx].t, 700);
    assert.equal(res.peaks[topIdx].tag, '🎬 Clip It');
  });

  it('keeps chronological ordering and supports extendPeaksForWindow', () => {
    const msgs: ChatMessage[] = [];
    // Smaller burst at 100s
    for (let i = 0; i < 10; i++) {
      msgs.push({ offsetSec: 100 + (i % 4), userHash: i + 1, hasEmote: true, text: 'kekw' });
    }
    // Bigger burst at 400s
    for (let i = 0; i < 30; i++) {
      msgs.push({ offsetSec: 400 + (i % 4), userHash: i + 50, hasEmote: true, text: 'pog insane' });
    }
    const chat: ChatData = {
      times: msgs.map((m) => m.offsetSec),
      videoLength: 600,
      messages: msgs,
      fetchedStartSec: null,
      fetchedEndSec: null,
    };
    const res = findPeaks(chat, { bucket: 20, top: 5, gap: 90 });
    assert.equal(res.peaks.length, 2);
    assert.ok(res.peaks[0].t < res.peaks[1].t); // chronological order
    assert.equal(findHighestScoringPeakIndex(res.peaks), 1); // #2 has highest score

    const extended = extendPeaksForWindow(res.peaks, 20, 415);
    assert.equal(extended[0].end, res.peaks[0].end + 10);
    assert.equal(extended[1].end, 415); // clamped
  });

  it('parses TwitchDownloader JSON files via readChatJson', () => {
    const json = JSON.stringify({
      video: { length: 120 },
      comments: [
        {
          _id: 'c1',
          content_offset_seconds: 15.5,
          commenter: { _id: 'u1' },
          message: { body: 'KEKW that was crazy', fragments: [{ text: 'KEKW', emoticon: { emoticon_id: '1' } }] },
        },
        {
          _id: 'c2',
          content_offset_seconds: 16.0,
          commenter: { id: 'u2' },
          message: { body: 'clip it!' },
        },
      ],
    });
    const chat = readChatJson(json);
    assert.equal(chat.messages.length, 2);
    assert.equal(chat.videoLength, 120);
    assert.equal(chat.messages[0].hasEmote, true);
    assert.equal(chat.messages[1].text, 'clip it!');
    assert.throws(() => readChatJson('{"comments":[]}'), /No chat messages/);
  });
});

describe('chartMath', () => {
  it('computes p95 * 1.10 axis scale and flags clipped outliers', () => {
    const samples = Array.from({ length: 100 }, (_, i) => (i === 99 ? 500 : 10));
    const scale = computePercentileAxisMax(samples, []);
    assert.equal(scale.hasOutlier, true);
    assert.ok(scale.axisMax < 20 && scale.axisMax > 10);
  });

  it('max-pools counts down to maxBuckets', () => {
    const counts = Array.from({ length: 1000 }, (_, i) => (i === 501 ? 99 : 1));
    const pooled = downsampleCountsMaxPool(counts, 0, counts.length, 100);
    assert.equal(pooled.length, 100);
    assert.equal(Math.max(...pooled), 99);
  });
});

describe('chatCoverage (8-chunk bug fix)', () => {
  it('plans 8 overlapping chunks for spans > 2 hours', () => {
    const chunks = planChatChunks(0, 15056, true); // ~4h11m -> step ~1882s (31m22s)
    assert.equal(chunks.length, 8);
    assert.equal(chunks[0].startSec, 0);
    for (let i = 1; i < chunks.length; i++) {
      assert.ok(chunks[i].startSec <= chunks[i - 1].targetEndSec);
    }
    assert.equal(chunks[7].targetEndSec, 15056);
  });

  it('resumes by advancing offsetSec when Twitch returns hasNextPage=false before chunk end', () => {
    const step = computeNextChunkStep({
      currentOffsetSec: 0,
      targetEndSec: 1882,
      stopAfterSec: 1884,
      page: {
        messages: [
          { id: 'm1', offsetSec: 42.5, userId: 'u1', userHash: 1, hasEmote: false, text: 'hi' },
        ],
        lastCursor: null,
        hasNextPage: false, // premature stop bug from ChatFetcher.kt!
        lastOffsetSec: 42.5,
      },
      pageAddedCount: 1,
      stallCount: 0,
    });
    assert.equal(step.done, false);
    assert.equal(step.nextCursor, null);
    assert.equal(step.nextOffsetSec, 43); // advances past early stop instead of breaking!
    assert.equal(step.reachedTarget, false);
  });

  it('stops cleanly when lastOffsetSec crosses stopAfterSec', () => {
    const step = computeNextChunkStep({
      currentOffsetSec: 1800,
      targetEndSec: 1882,
      stopAfterSec: 1884,
      page: {
        messages: [
          { id: 'm2', offsetSec: 1885, userId: 'u1', userHash: 1, hasEmote: false, text: 'yo' },
        ],
        lastCursor: 'cur',
        hasNextPage: true,
        lastOffsetSec: 1885,
      },
      pageAddedCount: 1,
      stallCount: 0,
    });
    assert.equal(step.done, true);
    assert.equal(step.reachedTarget, true);
  });

  it('deduplicates messages both with IDs and without IDs', () => {
    const deduped = deduplicateAndSortMessages([
      { id: 'a', offsetSec: 10, userHash: 1, hasEmote: false, text: 'pog' },
      { id: 'a', offsetSec: 10, userHash: 1, hasEmote: false, text: 'pog' },
      { offsetSec: 20, userHash: 2, hasEmote: false, text: 'kekw' },
      { offsetSec: 20, userHash: 2, hasEmote: false, text: 'kekw' },
      { offsetSec: 5, userHash: 3, hasEmote: false, text: 'first' },
    ]);
    assert.equal(deduped.length, 3);
    assert.equal(deduped[0].text, 'first');
  });

  it('computes missing intervals and coverage fraction accurately', () => {
    const merged = mergeIntervals([
      { startSec: 0, endSec: 50 },
      { startSec: 49, endSec: 100 },
      { startSec: 200, endSec: 300 },
    ]);
    assert.equal(merged.length, 2);
    const missing = computeMissingIntervals(0, 400, merged);
    assert.deepEqual(missing, [
      { startSec: 100, endSec: 200 },
      { startSec: 300, endSec: 400 },
    ]);
    assert.equal(computeCoverageFraction(0, 400, merged), 0.5);
  });
});

describe('exporters', () => {
  it('builds Twitch timestamp URL and serializes CSV/JSON', () => {
    const vod = {
      vodId: '123456',
      title: 'Epic "Stream", Part 1',
      channelName: 'Streamer',
      thumbnailUrl: '',
      lengthSeconds: 3600,
    };
    const peaks = [
      { t: 120, msgs: 40, score: 6.5, start: 100, end: 130, tag: '🔥 Hype', topWords: 'POG · W' },
    ];
    assert.equal(buildTwitchVodTimestampUrl('123456', 100), 'https://www.twitch.tv/videos/123456?t=0h1m40s');
    const csv = serializePeaksCsv(peaks, vod, 10, 0);
    assert.ok(csv.includes('"Epic ""Stream"", Part 1"'));
    assert.ok(csv.includes('yes'));
    const json = JSON.parse(serializePeaksJson(peaks, vod, 10, 0));
    assert.equal(json.peaks[0].isHighestScoring, true);
    assert.equal(json.peaks[0].number, 1);

    const dangerousVod = {
      ...vod,
      title: '=CMD("calc")',
      channelName: '@attacker',
    };
    const dangerousPeaks = [
      { ...peaks[0], tag: '+Hype', topWords: '-TEST' },
    ];
    const safeCsv = serializePeaksCsv(dangerousPeaks, dangerousVod, 10, 0);
    assert.ok(safeCsv.includes(`"'=CMD(""calc"")"`));
    assert.ok(safeCsv.includes("'@attacker"));
    assert.ok(safeCsv.includes("'+Hype"));
    assert.ok(safeCsv.includes("'-TEST"));
  });
});
