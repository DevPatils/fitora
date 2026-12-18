import { View } from 'react-native';

import { Text } from '@/design/Text';
import { useColors } from '@/design/theme';
import { space } from '@/design/tokens';
import { formatDuration, formatPace, paceUnit } from '@/lib/format';
import type { Split, Units } from '@fitora/tracking';

import { splitDeviations } from './geometry';

/**
 * Answers "where was I faster or slower than my average?". Bars extend right for slower,
 * left for faster, around a centre line labelled with the average. Each row also prints the
 * pace, so the bar is never the only carrier of meaning.
 */
export function SplitsChart({ splits, averagePaceSecPerKm, units }: { splits: Split[]; averagePaceSecPerKm: number | null; units: Units }) {
  const c = useColors();
  const rows = splitDeviations(splits, averagePaceSecPerKm);
  const maxDev = Math.max(0.08, ...rows.map((r) => Math.abs(r.deviation ?? 0)));
  const unitWord = units === 'imperial' ? 'Mile' : 'Km';
  return (
    <View>
      <View style={{ flexDirection: 'row', justifyContent: 'space-between', marginBottom: space.sm }}>
        <Text variant="caption" tone="muted">
          ← faster
        </Text>
        <Text variant="caption" tone="muted">
          avg {formatPace(averagePaceSecPerKm, units)} {paceUnit(units)}
        </Text>
        <Text variant="caption" tone="muted">
          slower →
        </Text>
      </View>
      {rows.map((r) => {
        const frac = r.deviation == null ? 0 : Math.min(1, Math.abs(r.deviation) / maxDev);
        const slower = (r.deviation ?? 0) > 0;
        const note = r.quality === 'partial' ? 'partial' : r.quality === 'low_confidence' ? 'weak GPS' : '';
        return (
          <View
            key={r.index}
            accessible
            accessibilityLabel={`${unitWord} ${r.index}: ${formatPace(r.paceSecPerKm, units)}, ${formatDuration(r.durationMs)}${note ? `, ${note}` : ''}`}
            style={{ flexDirection: 'row', alignItems: 'center', minHeight: 36, gap: space.sm }}
          >
            <Text variant="bodyStrong" numeric style={{ width: 28 }}>
              {r.index}
            </Text>
            <View style={{ flex: 1, flexDirection: 'row', height: 14 }}>
              <View style={{ flex: 1, alignItems: 'flex-end' }}>
                {!slower && r.deviation != null ? <View style={{ width: `${frac * 100}%`, height: '100%', backgroundColor: c.accent }} /> : null}
              </View>
              <View style={{ width: 2, backgroundColor: c.text }} />
              <View style={{ flex: 1 }}>
                {slower ? (
                  <View style={{ width: `${frac * 100}%`, height: '100%', backgroundColor: r.reliable ? c.text : c.rule, borderWidth: r.reliable ? 0 : 1, borderColor: c.textMuted }} />
                ) : null}
              </View>
            </View>
            <Text numeric style={{ width: 52, textAlign: 'right' }}>
              {formatPace(r.paceSecPerKm, units)}
            </Text>
            <Text variant="caption" tone="muted" style={{ width: 56 }}>
              {note}
            </Text>
          </View>
        );
      })}
    </View>
  );
}
