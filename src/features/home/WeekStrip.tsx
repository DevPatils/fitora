import { View } from 'react-native';

import { Text } from '@/design/Text';
import { useColors } from '@/design/theme';
import { space } from '@/design/tokens';
import { distanceUnit, formatDistance } from '@/lib/format';
import type { Units } from '@fitora/tracking';

const DAYS = ['M', 'T', 'W', 'T', 'F', 'S', 'S'];
const FULL = ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'];

/**
 * Answers one question: "how much have I run on each day this week?" Bars are labelled and
 * days without runs are drawn as a baseline tick, so missing data is never implied.
 */
export function WeekStrip({ days, todayIndex, units }: { days: number[]; todayIndex: number; units: Units }) {
  const c = useColors();
  const max = Math.max(...days, 1);
  const H = 56;
  const summary = days
    .map((d, i) => (d > 0 ? `${FULL[i]} ${formatDistance(d, units)} ${distanceUnit(units)}` : null))
    .filter(Boolean)
    .join(', ');
  return (
    <View accessible accessibilityLabel={summary ? `This week: ${summary}` : 'No runs yet this week'} style={{ flexDirection: 'row', gap: space.sm, alignItems: 'flex-end' }}>
      {days.map((d, i) => (
        <View key={i} style={{ flex: 1, alignItems: 'center', gap: space.xs }}>
          <View style={{ height: H, justifyContent: 'flex-end', width: '100%' }}>
            <View
              style={{
                height: d > 0 ? Math.max(4, (d / max) * H) : 2,
                backgroundColor: d > 0 ? c.text : c.rule,
                width: '100%',
              }}
            />
          </View>
          <Text variant="label" tone={i === todayIndex ? 'default' : 'muted'} style={i === todayIndex ? { textDecorationLine: 'underline' } : undefined}>
            {DAYS[i] ?? ''}
          </Text>
        </View>
      ))}
    </View>
  );
}
