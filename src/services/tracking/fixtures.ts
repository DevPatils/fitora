/**
 * DEMO fixtures (development/test only). Deterministic, plausible recreational runs so that
 * History/Summary can be designed and tested before the native module is linked.
 * Never shown without the "Demo data" marker.
 */
import type { RoutePoint, RunDetail, RunSummary, Split } from '@fitora/tracking';

const DAY = 86_400_000;

function seeded(seed: number) {
  let s = seed;
  return () => {
    s = (s * 1664525 + 1013904223) % 4294967296;
    return s / 4294967296;
  };
}

interface DemoSpec {
  daysAgo: number;
  hour: number;
  distanceM: number;
  basePace: number; // sec/km
  drift: number; // sec/km added per km (positive = slowing)
  lowQuality?: boolean;
}

const SPECS: DemoSpec[] = [
  { daysAgo: 1, hour: 7, distanceM: 5_240, basePace: 352, drift: 4 },
  { daysAgo: 3, hour: 18, distanceM: 3_180, basePace: 341, drift: -2 },
  { daysAgo: 5, hour: 6, distanceM: 8_050, basePace: 368, drift: 6, lowQuality: true },
  { daysAgo: 8, hour: 7, distanceM: 5_010, basePace: 359, drift: 3 },
  { daysAgo: 12, hour: 19, distanceM: 10_120, basePace: 374, drift: 5 },
];

function splitsFor(spec: DemoSpec, rnd: () => number): Split[] {
  const splits: Split[] = [];
  let remaining = spec.distanceM;
  let i = 1;
  while (remaining > 0) {
    const d = Math.min(1000, remaining);
    const pace = spec.basePace + spec.drift * (i - 1) + (rnd() - 0.5) * 14;
    splits.push({
      index: i,
      distanceM: d,
      durationMs: Math.round((pace * d) / 1000) * 1000,
      paceSecPerKm: d >= 200 ? Math.round(pace) : null,
      quality: d < 1000 ? 'partial' : spec.lowQuality && i === 3 ? 'low_confidence' : 'valid',
    });
    remaining -= d;
    i += 1;
  }
  return splits;
}

function routeFor(distanceM: number, movingMs: number, rnd: () => number): RoutePoint[] {
  // Synthetic out-and-back loop around an arbitrary origin; not a real person's route.
  const points: RoutePoint[] = [];
  const n = Math.max(40, Math.round(distanceM / 25));
  const lat0 = 51.5;
  const lng0 = -0.12;
  const radiusDeg = distanceM / 2 / Math.PI / 111_000;
  for (let k = 0; k <= n; k++) {
    const t = k / n;
    const a = t * Math.PI * 2;
    const wobble = 1 + 0.25 * Math.sin(a * 3) + (rnd() - 0.5) * 0.02;
    points.push([lat0 + Math.sin(a) * radiusDeg * wobble, lng0 + (1 - Math.cos(a)) * radiusDeg * 1.6 * wobble, Math.round(t * movingMs)]);
  }
  return points;
}

export function demoRuns(nowMs: number): RunSummary[] {
  return SPECS.map((spec, idx) => {
    const rnd = seeded(idx + 7);
    const splits = splitsFor(spec, rnd);
    const movingMs = splits.reduce((s, x) => s + x.durationMs, 0);
    const day = new Date(nowMs - spec.daysAgo * DAY);
    day.setHours(spec.hour, 10, 0, 0);
    const startedAtMs = day.getTime();
    return {
      id: `demo-${idx + 1}`,
      status: 'completed' as const,
      startedAtMs,
      endedAtMs: startedAtMs + movingMs + 95_000,
      distanceM: spec.distanceM,
      movingMs,
      elapsedMs: movingMs + 95_000,
      averagePaceSecPerKm: Math.round(movingMs / 1000 / (spec.distanceM / 1000)),
      units: 'metric' as const,
      splitUnitM: 1000,
      algorithmVersion: 2,
      lowQuality: Boolean(spec.lowQuality),
      syncState: idx === 0 ? ('queued' as const) : ('local_only' as const),
    };
  }).sort((a, b) => b.startedAtMs - a.startedAtMs);
}

export function demoRunDetails(runs: RunSummary[]): Map<string, RunDetail> {
  const map = new Map<string, RunDetail>();
  runs.forEach((run) => {
    const idx = Number(run.id.replace('demo-', '')) - 1;
    const spec = SPECS[idx];
    if (!spec) return;
    const rnd = seeded(idx + 7);
    const splits = splitsFor(spec, rnd);
    map.set(run.id, {
      run,
      splits,
      route: routeFor(run.distanceM, run.movingMs, seeded(idx + 99)),
      coachingEvents: splits
        .filter((s) => s.distanceM >= 1000)
        .map((s) => ({
          id: `${run.id}-m${s.index}`,
          atMs: run.startedAtMs + splits.slice(0, s.index).reduce((a, x) => a + x.durationMs, 0),
          type: 'milestone' as const,
          reasonCode: 'split_completed',
          confidence: 1,
          messageKey: 'milestone.split',
          delivered: true,
          suppressionReason: null,
        })),
    });
  });
  return map;
}
