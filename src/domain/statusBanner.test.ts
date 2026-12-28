import assert from 'node:assert/strict';
import { describe, it } from 'node:test';
import {
  clearStaleBannerOnNewAction,
  clearStaleBannerOnTabSwitch,
  createCompletedBanner,
  createIncompleteBanner,
  shouldAutoDismissBanner,
  STATUS_BANNER_AUTO_DISMISS_MS,
} from './statusBanner.ts';
import type { StatusPillState } from './types.ts';

describe('statusBanner lifecycle rules', () => {
  it('auto-dismisses terminal completion banners after a short timeout', () => {
    assert.ok(STATUS_BANNER_AUTO_DISMISS_MS >= 3000 && STATUS_BANNER_AUTO_DISMISS_MS <= 6000);
    const done = createCompletedBanner('Analyzed 849 messages');
    assert.equal(shouldAutoDismissBanner(done), true);
    assert.equal(shouldAutoDismissBanner({ kind: 'hidden' }), false);
    assert.equal(
      shouldAutoDismissBanner({
        kind: 'running',
        text: 'Loading chat...',
        progress: 0.4,
        cancellable: true,
      }),
      false
    );
  });

  it('keeps actionable incomplete/retry banners pinned across timeout and tab switches', () => {
    const incomplete = createIncompleteBanner(
      'Loaded 85% · 2 incomplete section(s)',
      'retry_chunks'
    );
    assert.equal(shouldAutoDismissBanner(incomplete), false);
    assert.deepEqual(clearStaleBannerOnTabSwitch(incomplete), incomplete);
  });

  it('clears stale completion banners on tab switch while keeping running jobs intact', () => {
    const done = createCompletedBanner('Analyzed 849 messages');
    const running: StatusPillState = {
      kind: 'running',
      text: 'Batch 1/3',
      progress: 0.25,
      cancellable: true,
    };
    assert.deepEqual(clearStaleBannerOnTabSwitch(done), { kind: 'hidden' });
    assert.deepEqual(clearStaleBannerOnTabSwitch(running), running);
  });

  it('clears any previous completed or persistent banner when starting a new action', () => {
    const done = createCompletedBanner('Loaded cached analysis');
    const incomplete = createIncompleteBanner('Loaded 70% · 1 incomplete section(s)', 'retry_chunks');
    assert.deepEqual(clearStaleBannerOnNewAction(done), { kind: 'hidden' });
    assert.deepEqual(clearStaleBannerOnNewAction(incomplete), { kind: 'hidden' });
  });

  it('assigns fresh stamps to repeated identical completion messages', () => {
    const first = createCompletedBanner('Analyzed 849 messages');
    const second = createCompletedBanner('Analyzed 849 messages');
    assert.equal(first.kind, 'completed');
    assert.equal(second.kind, 'completed');
    if (first.kind === 'completed' && second.kind === 'completed') {
      assert.notEqual(first.stamp, second.stamp);
    }
  });
});
