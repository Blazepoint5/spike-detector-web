import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import {
  buildBatchTargetsFromKeys,
  buildVodStubFromQueueJob,
  didDetectionParamsChange,
  findPreferredPeakAfterRescore,
  getPeakSelectionKey,
  needsReanalyzeAfterTimeframeChange,
  resolveBatchSourceMode,
  resolveSelectedIndicesSet,
  resolveSelectedPeakIndex,
  validateNumericTuneDraft,
} from './workbenchState.ts';
import { DEFAULT_TUNE_PARAMS, type ChatData, type ClipQueueJob, type Peak, type VodInfo } from './types.ts';

const samplePeaks: Peak[] = [
  { t: 120, msgs: 40, score: 8.5, start: 100, end: 130, tag: '🔥 Hype', topWords: 'POG' },
  { t: 480, msgs: 90, score: 15.2, start: 460, end: 490, tag: '🎬 Clip It', topWords: 'CLIP IT' },
  { t: 900, msgs: 25, score: 5.1, start: 880, end: 910, tag: '😂 Funny', topWords: 'KEKW' },
];

describe('workbenchState selection identity across sort toggles', () => {
  it('tracks selected peak and batch set accurately when switching rank vs time order', () => {
    const rankSorted = [samplePeaks[1], samplePeaks[0], samplePeaks[2]];
    const timeSorted = [...samplePeaks];

    const selectedKey = getPeakSelectionKey(rankSorted[0]); // peak at 480s (15.2x)
    const checkedKeys = new Set<string>([
      getPeakSelectionKey(rankSorted[0]),
      getPeakSelectionKey(rankSorted[2]),
    ]);

    assert.equal(resolveSelectedPeakIndex(rankSorted, selectedKey), 0);
    assert.equal(resolveSelectedPeakIndex(timeSorted, selectedKey), 1);

    const timeIndices = resolveSelectedIndicesSet(timeSorted, checkedKeys);
    assert.deepEqual([...timeIndices].sort((a, b) => a - b), [1, 2]);

    const targets = buildBatchTargetsFromKeys(timeSorted, checkedKeys);
    assert.equal(targets.length, 2);
    assert.equal(targets[0].peakTimestampSec, 480);
    assert.equal(targets[1].peakTimestampSec, 900);
  });
});

describe('workbenchState timeframe partial fetch detection', () => {
  it('flags re-analyze needed only when partial chat cannot satisfy new range', () => {
    const partialChat: ChatData = {
      times: [0, 1800],
      videoLength: 7200,
      messages: [],
      fetchedStartSec: 0,
      fetchedEndSec: 1800,
    };
    assert.equal(needsReanalyzeAfterTimeframeChange({ startSec: 0, endSec: 1200 }, partialChat), false);
    assert.equal(needsReanalyzeAfterTimeframeChange({ startSec: null, endSec: null }, partialChat), true);
    assert.equal(needsReanalyzeAfterTimeframeChange({ startSec: 0, endSec: 3600 }, partialChat), true);

    const fullChat: ChatData = {
      ...partialChat,
      fetchedStartSec: null,
      fetchedEndSec: null,
    };
    assert.equal(needsReanalyzeAfterTimeframeChange({ startSec: null, endSec: null }, fullChat), false);
  });
});

describe('workbenchState settings validation and non-destructive apply', () => {
  it('distinguishes detection changes from history/export preference updates', () => {
    assert.equal(didDetectionParamsChange(DEFAULT_TUNE_PARAMS, { ...DEFAULT_TUNE_PARAMS }), false);
    assert.equal(
      didDetectionParamsChange(DEFAULT_TUNE_PARAMS, { ...DEFAULT_TUNE_PARAMS, fetchOnlyTimeframe: false }),
      false
    );
    assert.equal(
      didDetectionParamsChange(DEFAULT_TUNE_PARAMS, { ...DEFAULT_TUNE_PARAMS, top: 15 }),
      true
    );
    assert.equal(
      didDetectionParamsChange(DEFAULT_TUNE_PARAMS, { ...DEFAULT_TUNE_PARAMS, before: 30 }),
      true
    );
  });

  it('rejects empty or out-of-range numeric fields instead of falling back', () => {
    const bad = validateNumericTuneDraft(
      { top: '', autoBucket: false, bucket: '0', gap: '90', maxGap: '', before: '20', after: '10' },
      10
    );
    assert.equal(bad.valid, false);
    assert.ok(bad.errors.top);
    assert.ok(bad.errors.bucket);
    assert.ok(bad.errors.maxGap);

    const goodAuto = validateNumericTuneDraft(
      { top: '12', autoBucket: true, bucket: '', gap: '90', maxGap: '0', before: '20', after: '10' },
      20
    );
    assert.equal(goodAuto.valid, true);
    assert.equal(goodAuto.parsed.top, 12);
    assert.equal(goodAuto.parsed.bucket, 20);
  });

  it('preserves matching peak timestamp after rescore when nearby', () => {
    const key = getPeakSelectionKey(samplePeaks[1]); // 480s
    const matched = findPreferredPeakAfterRescore(samplePeaks, key);
    assert.ok(matched);
    assert.equal(matched.index, 1);
    assert.equal(matched.peak.t, 480);
  });
});

describe('workbenchState batch source & queue restoration', () => {
  it('resolves batch source cleanly and builds remote VOD stub from queue job', () => {
    const vod: VodInfo = {
      vodId: '2345678901',
      title: 'Test Stream',
      channelName: 'Streamer',
      thumbnailUrl: '',
      lengthSeconds: 3600,
    };
    assert.equal(resolveBatchSourceMode(vod, null), 'remote_vod');
    assert.equal(resolveBatchSourceMode(null, null), 'none');
    assert.equal(resolveBatchSourceMode(null, {} as File), 'local_file');

    const remoteJob: ClipQueueJob = {
      jobId: 'j1',
      vodId: '2345678901',
      vodTitle: 'Test Stream',
      channelName: 'Streamer',
      thumbnailUrl: '',
      clipLabel: 'Peak #1',
      startSec: 100,
      endSec: 130,
      aspect: '16:9',
      qualityResolution: '1080x1920',
      qualityName: '1080p60',
      status: 'failed',
      progressText: 'Interrupted',
      progressFraction: null,
      sourceType: 'remote_vod',
      createdAt: 1,
    };
    const stub = buildVodStubFromQueueJob(remoteJob);
    assert.ok(stub);
    assert.equal(stub.vodId, '2345678901');

    const localJob: ClipQueueJob = { ...remoteJob, vodId: 'local', sourceType: 'local_file' };
    assert.equal(buildVodStubFromQueueJob(localJob), null);
  });
});
