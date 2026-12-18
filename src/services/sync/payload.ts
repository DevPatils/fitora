import type { RoutePoint, RunDetail } from '@fitora/tracking';

/** Bumped when the upload payload shape changes (cloud column `client_schema_version`). */
export const CLIENT_SCHEMA_VERSION = 1;
export const MAX_ROUTE_POINTS = 2000;

export interface ActivityRow {
  id: string;
  started_at: string;
  ended_at: string;
  distance_m: number;
  moving_ms: number;
  elapsed_ms: number;
  avg_pace_s_per_km: number | null;
  units: 'metric' | 'imperial';
  split_unit_m: number;
  algorithm_version: number;
  low_quality: boolean;
  client_schema_version: number;
}

export interface SplitRow {
  activity_id: string;
  split_index: number;
  distance_m: number;
  duration_ms: number;
  pace_s_per_km: number | null;
  quality: 'valid' | 'partial' | 'low_confidence';
}

export interface ActivityUpload {
  activity: ActivityRow;
  splits: SplitRow[];
  /** Null unless the runner enabled route sync. */
  route: { activity_id: string; points: RoutePoint[] } | null;
}

export class PayloadError extends Error {
  readonly code = 'VALIDATION';
}

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;

function finiteNonNegative(name: string, v: number): number {
  if (!Number.isFinite(v) || v < 0) throw new PayloadError(`${name} must be a finite non-negative number`);
  return v;
}

function positiveOrNull(name: string, v: number | null): number | null {
  if (v == null) return null;
  if (!Number.isFinite(v) || v <= 0) throw new PayloadError(`${name} must be positive or null`);
  return v;
}

/**
 * Builds the cloud payload from structured local data only. Validates every number so a corrupt
 * local row is parked instead of being retried forever or stored as nonsense.
 */
export function buildActivityUpload(detail: RunDetail, includeRoute: boolean): ActivityUpload {
  const r = detail.run;
  if (!UUID.test(r.id)) throw new PayloadError('run id is not a UUID');
  if (!Number.isInteger(r.algorithmVersion) || r.algorithmVersion < 1) throw new PayloadError('algorithm_version must be a positive integer');
  if (r.status !== 'completed' || r.endedAtMs == null) throw new PayloadError('only completed runs are uploaded');
  if (r.endedAtMs < r.startedAtMs) throw new PayloadError('run ends before it starts');
  if (r.splitUnitM !== 1000 && r.splitUnitM !== 1609.344) throw new PayloadError('unknown split unit');

  const activity: ActivityRow = {
    id: r.id,
    started_at: new Date(r.startedAtMs).toISOString(),
    ended_at: new Date(r.endedAtMs).toISOString(),
    distance_m: finiteNonNegative('distance_m', r.distanceM),
    moving_ms: Math.round(finiteNonNegative('moving_ms', r.movingMs)),
    elapsed_ms: Math.round(finiteNonNegative('elapsed_ms', r.elapsedMs)),
    avg_pace_s_per_km: positiveOrNull('avg_pace_s_per_km', r.averagePaceSecPerKm),
    units: r.units,
    split_unit_m: r.splitUnitM,
    algorithm_version: r.algorithmVersion,
    low_quality: r.lowQuality,
    client_schema_version: CLIENT_SCHEMA_VERSION,
  };

  const splits: SplitRow[] = detail.splits.map((s) => {
    if (!Number.isInteger(s.index) || s.index < 1) throw new PayloadError('split index must be ≥ 1');
    if (!(s.distanceM > 0)) throw new PayloadError('split distance must be positive');
    return {
      activity_id: r.id,
      split_index: s.index,
      distance_m: s.distanceM,
      duration_ms: Math.round(finiteNonNegative('duration_ms', s.durationMs)),
      pace_s_per_km: positiveOrNull('pace_s_per_km', s.paceSecPerKm),
      quality: s.quality,
    };
  });

  let route: ActivityUpload['route'] = null;
  if (includeRoute && detail.route.length > 0) {
    if (detail.route.length > MAX_ROUTE_POINTS) throw new PayloadError('route has too many points');
    for (const [lat, lng, t] of detail.route) {
      if (!(Math.abs(lat) <= 90 && Math.abs(lng) <= 180 && Number.isFinite(t) && t >= 0)) {
        throw new PayloadError('route point out of range');
      }
    }
    route = { activity_id: r.id, points: detail.route };
  }

  return { activity, splits, route };
}
