import { formatDistance, formatDuration, formatPace, formatRunDate, paceAccessibilityLabel, paceUnit } from '../format';

describe('format', () => {
  it('formats durations', () => {
    expect(formatDuration(0)).toBe('0:00');
    expect(formatDuration(42_000)).toBe('0:42');
    expect(formatDuration(725_000)).toBe('12:05');
    expect(formatDuration(3_729_000)).toBe('1:02:09');
    expect(formatDuration(-5)).toBe('0:00');
  });

  it('formats distance in km and miles', () => {
    expect(formatDistance(5_020, 'metric')).toBe('5.02');
    expect(formatDistance(1609.344, 'imperial')).toBe('1.00');
    expect(formatDistance(123_456, 'metric')).toBe('123.5');
  });

  it('formats pace and converts to per-mile', () => {
    expect(formatPace(312, 'metric')).toBe('5:12');
    expect(formatPace(300, 'imperial')).toBe('8:03'); // 300 s/km × 1.609 = 482.8 s/mi
    expect(formatPace(null, 'metric')).toBe('–:––');
    expect(formatPace(0, 'metric')).toBe('–:––');
    expect(formatPace(Infinity, 'metric')).toBe('–:––');
    expect(formatPace(4000, 'metric')).toBe('–:––'); // walking-stop noise is not a pace
  });

  it('labels pace as minutes per unit, never a bare "/km" that reads like a speed', () => {
    expect(paceUnit('metric')).toBe('min/km');
    expect(paceUnit('imperial')).toBe('min/mi');
  });

  it('has a spoken pace label', () => {
    expect(paceAccessibilityLabel(312, 'metric')).toBe('5 minutes 12 seconds per kilometre');
    expect(paceAccessibilityLabel(null, 'metric')).toBe('Pace not available');
  });

  it('formats relative run dates', () => {
    const now = new Date(2026, 11, 18, 9, 0).getTime();
    expect(formatRunDate(new Date(2026, 11, 18, 7, 0).getTime(), now)).toBe('Today');
    expect(formatRunDate(new Date(2026, 11, 17, 7, 0).getTime(), now)).toBe('Yesterday');
    expect(formatRunDate(new Date(2026, 11, 15, 7, 0).getTime(), now)).toBe('Tuesday');
    expect(formatRunDate(new Date(2026, 10, 2, 7, 0).getTime(), now)).toBe('2 Nov');
    expect(formatRunDate(new Date(2025, 10, 2, 7, 0).getTime(), now)).toBe('2 Nov 2025');
  });
});
