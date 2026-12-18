import type { RoutePoint, Split } from '@fitora/tracking';

import { projectRoute, splitDeviations } from '../geometry';

describe('projectRoute', () => {
  it('returns null for fewer than two points', () => {
    expect(projectRoute([], 100, 100)).toBeNull();
    expect(projectRoute([[1, 1, 0]], 100, 100)).toBeNull();
  });

  it('keeps every projected point inside the padded box and north up', () => {
    const pts: RoutePoint[] = [[51.5, -0.12, 0], [51.51, -0.12, 1], [51.51, -0.1, 2], [51.5, -0.1, 3]];
    const r = projectRoute(pts, 200, 100, 10)!;
    const nums = r.path.match(/-?\d+(\.\d+)?/g)!.map(Number);
    nums.forEach((n) => {
      expect(n).toBeGreaterThanOrEqual(10 - 0.1);
      expect(n).toBeLessThanOrEqual(190.1);
    });
    const second = r.path.split(' L')[1]!.split(' ').map(Number); // point 2 is further north
    expect(second[1]).toBeLessThan(r.start[1]); // north is up: smaller y
    expect(r.end[0]).toBeGreaterThan(r.start[0]); // east is right
  });
});

describe('splitDeviations', () => {
  const s = (index: number, pace: number | null, quality: Split['quality'] = 'valid'): Split => ({ index, distanceM: 1000, durationMs: (pace ?? 0) * 1000, paceSecPerKm: pace, quality });
  it('computes signed deviation from average and flags unreliable splits', () => {
    const d = splitDeviations([s(1, 300), s(2, 330), s(3, 270, 'low_confidence'), s(4, null, 'partial')], 300);
    expect(d.map((x) => x.deviation)).toEqual([0, 0.1, -0.1, null]);
    expect(d.map((x) => x.reliable)).toEqual([true, true, false, false]);
  });
});
