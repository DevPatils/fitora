import type { GpsQuality, SessionSnapshot, SessionState } from '@fitora/tracking';

/**
 * Presentation-only interpolation: the native snapshot arrives ≤ 1 Hz, so the clock is
 * advanced locally between snapshots while running. This never feeds back into tracking.
 */
export function displayMovingMs(s: SessionSnapshot, nowMs: number): number {
  if (s.state !== 'running' && s.state !== 'tracking_degraded') return s.movingMs;
  const delta = Math.max(0, Math.min(nowMs - s.updatedAtMs, 5_000)); // cap drift if events stop
  return s.movingMs + delta;
}

/**
 * Home's one-line status for a run that is not finished. Must match what native is doing: a
 * recovering run is not recording (seen on the emulator after a permission revoke, 2026-12-18).
 */
export function activeRunStatus(state: SessionState): string {
  switch (state) {
    case 'paused':
      return 'paused.';
    case 'recovering':
      return 'recording stopped — open the run to resume or finish.';
    case 'finishing':
      return 'saving.';
    case 'tracking_degraded':
      return 'still recording, GPS is weak.';
    default:
      return 'still recording.';
  }
}

/**
 * "Keep screen on" applies only while a run is in progress on Active Run (including paused, when
 * the runner is likely glancing at the phone). Recovering, saving and finished runs let the screen
 * sleep normally.
 */
export function shouldKeepScreenOn(preferenceOn: boolean, state: SessionState): boolean {
  return preferenceOn && (state === 'starting' || state === 'running' || state === 'tracking_degraded' || state === 'paused');
}

export function stateLabel(state: SessionState): string {
  switch (state) {
    case 'starting':
      return 'Starting';
    case 'running':
      return 'Recording';
    case 'paused':
      return 'Paused';
    case 'tracking_degraded':
      return 'Weak GPS';
    case 'finishing':
      return 'Saving';
    case 'completed':
      return 'Saved';
    case 'recovering':
      return 'Recovering';
    default:
      return 'Ready';
  }
}

export function gpsLabel(q: GpsQuality, accuracyM: number | null): string {
  const acc = accuracyM != null ? ` · ±${Math.round(accuracyM)} m` : '';
  switch (q) {
    case 'good':
      return `GPS good${acc}`;
    case 'fair':
      return `GPS fair${acc}`;
    case 'poor':
      return `GPS weak${acc}`;
    case 'searching':
      return 'Finding GPS…';
    case 'unavailable':
      return 'No GPS signal';
    default:
      return 'GPS —';
  }
}

/** 0–4 bars; text label always accompanies it (never colour/shape alone). */
export function gpsBars(q: GpsQuality): number {
  return { good: 4, fair: 3, poor: 1, searching: 0, unavailable: 0, unknown: 0 }[q];
}
