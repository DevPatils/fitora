import type { RunSummary } from '@fitora/tracking';

import { weekTotals } from '../runsStore';

const run = (startedAtMs: number, distanceM: number): RunSummary => ({
  id: String(startedAtMs), status: 'completed', startedAtMs, endedAtMs: startedAtMs + 1, distanceM, movingMs: 1_800_000, elapsedMs: 1_900_000,
  averagePaceSecPerKm: 360, units: 'metric', splitUnitM: 1000, algorithmVersion: 2, lowQuality: false, syncState: 'local_only',
});

describe('weekTotals', () => {
  it('buckets runs Monday-first and ignores last week', () => {
    const thu = new Date(2026, 11, 17, 12).getTime(); // Thursday
    const t = weekTotals([run(new Date(2026, 11, 14, 7).getTime(), 5000), run(new Date(2026, 11, 17, 7).getTime(), 3000), run(new Date(2026, 11, 13, 7).getTime(), 9000)], thu);
    expect(t.days).toEqual([5000, 0, 0, 3000, 0, 0, 0]);
    expect(t.distanceM).toBe(8000);
    expect(t.count).toBe(2);
    expect(t.todayIndex).toBe(3);
  });

  it('handles Sunday as the last day of the week', () => {
    const sun = new Date(2026, 11, 20, 18).getTime();
    expect(weekTotals([run(new Date(2026, 11, 20, 7).getTime(), 4000)], sun).days[6]).toBe(4000);
  });
});
