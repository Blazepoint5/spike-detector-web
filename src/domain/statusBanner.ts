import type { StatusPillState } from './types.ts';

export const STATUS_BANNER_AUTO_DISMISS_MS = 4500;

let nextStamp = 1;

export function createCompletedBanner(text: string): StatusPillState {
  return {
    kind: 'completed',
    text,
    tone: 'success',
    persistent: false,
    stamp: nextStamp++,
  };
}

export function createIncompleteBanner(
  text: string,
  action?: 'retry_chunks'
): StatusPillState {
  return {
    kind: 'completed',
    text,
    tone: 'warning',
    persistent: true,
    action,
    stamp: nextStamp++,
  };
}

export function shouldAutoDismissBanner(state: StatusPillState): boolean {
  return state.kind === 'completed' && state.persistent !== true;
}

export function clearStaleBannerOnTabSwitch(state: StatusPillState): StatusPillState {
  if (state.kind === 'completed' && state.persistent !== true) {
    return { kind: 'hidden' };
  }
  return state;
}

export function clearStaleBannerOnNewAction(state: StatusPillState): StatusPillState {
  if (state.kind === 'completed') {
    return { kind: 'hidden' };
  }
  return state;
}
