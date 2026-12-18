import type { Units } from '@fitora/tracking';

export const METERS_PER_MILE = 1609.344;

/** 0:42, 12:05, 1:02:09 — elapsed/moving durations. */
export function formatDuration(ms: number): string {
  const total = Math.max(0, Math.floor(ms / 1000));
  const h = Math.floor(total / 3600);
  const m = Math.floor((total % 3600) / 60);
  const s = total % 60;
  const ss = String(s).padStart(2, '0');
  return h > 0 ? `${h}:${String(m).padStart(2, '0')}:${ss}` : `${m}:${ss}`;
}

/** Distance value without unit, e.g. "5.02". Two decimals below 100, one above. */
export function formatDistance(meters: number, units: Units): string {
  const v = units === 'imperial' ? meters / METERS_PER_MILE : meters / 1000;
  const safe = Math.max(0, v);
  return safe >= 100 ? safe.toFixed(1) : safe.toFixed(2);
}

export function distanceUnit(units: Units): string {
  return units === 'imperial' ? 'mi' : 'km';
}

/** Pace unit label. Spelled "min/km", not "/km": a bare "/km" next to "14:05" was read as km/h on device. */
export function paceUnit(units: Units): string {
  return units === 'imperial' ? 'min/mi' : 'min/km';
}

/** Pace in min:ss per km or mile; "–:––" when not meaningful. */
export function formatPace(secPerKm: number | null, units: Units): string {
  if (secPerKm == null || !Number.isFinite(secPerKm) || secPerKm <= 0) return '–:––';
  const secPerUnit = units === 'imperial' ? secPerKm * (METERS_PER_MILE / 1000) : secPerKm;
  if (secPerUnit >= 60 * 60) return '–:––'; // slower than 60 min/unit is not a running pace
  const rounded = Math.round(secPerUnit);
  const m = Math.floor(rounded / 60);
  const s = rounded % 60;
  return `${m}:${String(s).padStart(2, '0')}`;
}

/** Spoken-free accessibility text, e.g. "5 minutes 12 seconds per kilometre". */
export function paceAccessibilityLabel(secPerKm: number | null, units: Units): string {
  const text = formatPace(secPerKm, units);
  if (text === '–:––') return 'Pace not available';
  const [m, s] = text.split(':');
  return `${Number(m)} minutes ${Number(s)} seconds per ${units === 'imperial' ? 'mile' : 'kilometre'}`;
}

export function durationAccessibilityLabel(ms: number): string {
  const total = Math.max(0, Math.floor(ms / 1000));
  const h = Math.floor(total / 3600);
  const m = Math.floor((total % 3600) / 60);
  const s = total % 60;
  const parts = [h ? `${h} hours` : '', m ? `${m} minutes` : '', `${s} seconds`].filter(Boolean);
  return parts.join(' ');
}

const DAY = 24 * 60 * 60 * 1000;

/** "Today", "Yesterday", weekday within a week, else "12 Dec". Locale-independent for tests. */
export function formatRunDate(startedAtMs: number, nowMs: number): string {
  const start = new Date(startedAtMs);
  const now = new Date(nowMs);
  const startDay = new Date(start.getFullYear(), start.getMonth(), start.getDate()).getTime();
  const today = new Date(now.getFullYear(), now.getMonth(), now.getDate()).getTime();
  const diffDays = Math.round((today - startDay) / DAY);
  if (diffDays === 0) return 'Today';
  if (diffDays === 1) return 'Yesterday';
  const weekdays = ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday'];
  if (diffDays > 1 && diffDays < 7) return weekdays[start.getDay()] ?? '';
  const months = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
  const sameYear = start.getFullYear() === now.getFullYear();
  return `${start.getDate()} ${months[start.getMonth()]}${sameYear ? '' : ` ${start.getFullYear()}`}`;
}

export function formatClockTime(ms: number): string {
  const d = new Date(ms);
  return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
}
