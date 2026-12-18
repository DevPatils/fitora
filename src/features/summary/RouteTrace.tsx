import { View } from 'react-native';
import Svg, { Circle, Path, Rect } from 'react-native-svg';

import { Text } from '@/design/Text';
import { useColors } from '@/design/theme';
import { space } from '@/design/tokens';
import type { RoutePoint } from '@fitora/tracking';

import { projectRoute } from './geometry';

/** Route as supporting evidence (ADR-005: no basemap/tiles; nothing leaves the device). */
export function RouteTrace({ points, width, height = 200 }: { points: RoutePoint[]; width: number; height?: number }) {
  const c = useColors();
  const projected = projectRoute(points, width, height);
  if (!projected) {
    return (
      <Text tone="muted" style={{ marginVertical: space.md }}>
        Not enough GPS points to draw the route.
      </Text>
    );
  }
  return (
    <View accessible accessibilityLabel="Route shape of this run. Filled dot marks the start, square marks the finish.">
      <Svg width={width} height={height}>
        <Rect x={0} y={0} width={width} height={height} fill={c.surfaceSunk} />
        <Path d={projected.path} stroke={c.text} strokeWidth={3} fill="none" strokeLinejoin="round" strokeLinecap="round" />
        <Circle cx={projected.start[0]} cy={projected.start[1]} r={6} fill={c.text} />
        <Rect x={projected.end[0] - 5} y={projected.end[1] - 5} width={10} height={10} fill={c.background} stroke={c.text} strokeWidth={2} />
      </Svg>
      <Text variant="caption" tone="muted" style={{ marginTop: space.xs }}>
        ● start · ■ finish · no map tiles
      </Text>
    </View>
  );
}
