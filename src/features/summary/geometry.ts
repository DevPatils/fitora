import type { RoutePoint, Split } from '@fitora/tracking';

/**
 * Projects lat/lng to an SVG box with an equirectangular approximation (adequate for the
 * few-km extent of a run), preserving aspect ratio and padding. Returns null for < 2 points.
 */
export function projectRoute(points: RoutePoint[], width: number, height: number, pad = 12): { path: string; start: [number, number]; end: [number, number] } | null {
  if (points.length < 2) return null;
  let minLat = Infinity, maxLat = -Infinity, minLng = Infinity, maxLng = -Infinity;
  for (const [lat, lng] of points) {
    if (lat < minLat) minLat = lat;
    if (lat > maxLat) maxLat = lat;
    if (lng < minLng) minLng = lng;
    if (lng > maxLng) maxLng = lng;
  }
  const midLat = ((minLat + maxLat) / 2) * (Math.PI / 180);
  const kx = Math.cos(midLat); // shrink longitude by latitude so shapes are not stretched
  const spanX = Math.max((maxLng - minLng) * kx, 1e-9);
  const spanY = Math.max(maxLat - minLat, 1e-9);
  const scale = Math.min((width - pad * 2) / spanX, (height - pad * 2) / spanY);
  const offX = (width - spanX * scale) / 2;
  const offY = (height - spanY * scale) / 2;
  const xy = ([lat, lng]: RoutePoint): [number, number] => [
    +(offX + (lng - minLng) * kx * scale).toFixed(1),
    +(offY + (maxLat - lat) * scale).toFixed(1),
  ];
  const projected = points.map(xy);
  const path = projected.map(([x, y], i) => `${i === 0 ? 'M' : 'L'}${x} ${y}`).join(' ');
  return { path, start: projected[0]!, end: projected[projected.length - 1]! };
}

/**
 * Per-split deviation from the run's average pace, as a fraction (+0.05 = 5 % slower).
 * Partial/low-confidence splits are returned but flagged so the UI can mark them.
 */
export function splitDeviations(splits: Split[], averagePaceSecPerKm: number | null) {
  return splits.map((s) => {
    const dev = s.paceSecPerKm != null && averagePaceSecPerKm ? (s.paceSecPerKm - averagePaceSecPerKm) / averagePaceSecPerKm : null;
    return { ...s, deviation: dev, reliable: s.quality === 'valid' && dev != null };
  });
}
