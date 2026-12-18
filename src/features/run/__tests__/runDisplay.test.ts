import { IDLE_SNAPSHOT } from '@/services/tracking/demoTrackingService';

import { activeRunStatus, displayMovingMs, gpsBars, gpsLabel, shouldKeepScreenOn } from '../runDisplay';

describe('runDisplay', () => {
  it('keeps the screen on only for an in-progress run the runner opted into', () => {
    for (const s of ['starting', 'running', 'tracking_degraded', 'paused'] as const) {
      expect(shouldKeepScreenOn(true, s)).toBe(true);
      expect(shouldKeepScreenOn(false, s)).toBe(false);
    }
    for (const s of ['idle', 'recovering', 'finishing', 'completed'] as const) {
      expect(shouldKeepScreenOn(true, s)).toBe(false);
    }
  });

  it('never claims a run is recording when native has stopped it', () => {
    expect(activeRunStatus('running')).toBe('still recording.');
    expect(activeRunStatus('paused')).toBe('paused.');
    expect(activeRunStatus('recovering')).not.toMatch(/still recording/);
    expect(activeRunStatus('finishing')).toBe('saving.');
  });

  it('interpolates the clock only while moving, capped at 5 s', () => {
    const base = { ...IDLE_SNAPSHOT, movingMs: 60_000, updatedAtMs: 1_000 };
    expect(displayMovingMs({ ...base, state: 'running' }, 2_500)).toBe(61_500);
    expect(displayMovingMs({ ...base, state: 'running' }, 60_000)).toBe(65_000);
    expect(displayMovingMs({ ...base, state: 'paused' }, 60_000)).toBe(60_000);
  });

  it('describes GPS quality in words with accuracy', () => {
    expect(gpsLabel('good', 6.4)).toBe('GPS good · ±6 m');
    expect(gpsLabel('searching', null)).toBe('Finding GPS…');
    expect(gpsBars('poor')).toBe(1);
  });
});
