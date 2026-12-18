import type { RunDetail } from '@fitora/tracking';

import { buildActivityUpload, PayloadError } from '../payload';

const ID = '3f1c2a4e-5b6d-4e7f-8a9b-0c1d2e3f4a5b';

function detail(overrides: Partial<RunDetail['run']> = {}): RunDetail {
  return {
    run: {
      id: ID,
      status: 'completed',
      startedAtMs: Date.UTC(2026, 11, 18, 7, 0, 0),
      endedAtMs: Date.UTC(2026, 11, 18, 7, 31, 0),
      distanceM: 5012.4,
      movingMs: 1_740_000,
      elapsedMs: 1_860_000,
      averagePaceSecPerKm: 347.1,
      units: 'metric',
      splitUnitM: 1000,
      algorithmVersion: 2,
      lowQuality: false,
      syncState: 'queued',
      ...overrides,
    },
    splits: [
      { index: 1, distanceM: 1000, durationMs: 345_000, paceSecPerKm: 345, quality: 'valid' },
      { index: 6, distanceM: 12.4, durationMs: 4_000, paceSecPerKm: null, quality: 'partial' },
    ],
    route: [
      [51.5, -0.12, 0],
      [51.501, -0.121, 5_000],
    ],
    coachingEvents: [],
  };
}

describe('buildActivityUpload', () => {
  it('maps structured run data to cloud rows', () => {
    const u = buildActivityUpload(detail(), false);
    expect(u.activity).toMatchObject({
      id: ID,
      started_at: '2026-12-18T07:00:00.000Z',
      ended_at: '2026-12-18T07:31:00.000Z',
      distance_m: 5012.4,
      units: 'metric',
      split_unit_m: 1000,
      algorithm_version: 2,
      client_schema_version: 1,
    });
    expect(u.splits.map((s) => s.split_index)).toEqual([1, 6]);
    expect(u.route).toBeNull();
  });

  it('includes the route only when route sync is on', () => {
    expect(buildActivityUpload(detail(), true).route?.points).toHaveLength(2);
  });

  it.each([
    ['non-UUID id', { id: 'demo-1' }],
    ['unfinished run', { status: 'active' as const, endedAtMs: null }],
    ['negative distance', { distanceM: -1 }],
    ['NaN moving time', { movingMs: Number.NaN }],
    ['zero pace', { averagePaceSecPerKm: 0 }],
    ['time travel', { endedAtMs: Date.UTC(2026, 11, 18, 6, 0, 0) }],
    ['odd split unit', { splitUnitM: 500 }],
    ['missing algorithm version', { algorithmVersion: 0 }],
    ['fractional algorithm version', { algorithmVersion: 1.5 }],
  ])('rejects %s', (_label, overrides) => {
    expect(() => buildActivityUpload(detail(overrides), false)).toThrow(PayloadError);
  });

  it('rejects out-of-range route points', () => {
    const d = detail();
    d.route.push([95, 0, 10_000]);
    expect(() => buildActivityUpload(d, true)).toThrow(PayloadError);
  });
});
