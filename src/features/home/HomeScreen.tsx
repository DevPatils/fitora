import { router, useFocusEffect } from 'expo-router';
import { useCallback, useMemo } from 'react';
import { Pressable, View } from 'react-native';

import { Text } from '@/design/Text';
import { Button, DemoBanner, Notice, Rule, Screen, SectionLabel, Stat } from '@/design/primitives';
import { useColors } from '@/design/theme';
import { space } from '@/design/tokens';
import { errorCopy } from '@/lib/errors';
import { distanceUnit, formatDistance, formatDuration, formatPace, formatRunDate, paceUnit } from '@/lib/format';
import { useTrackingStore } from '@/services/tracking/trackingStore';
import { useNow } from '@/lib/useNow';
import { usePreferencesStore } from '@/state/preferencesStore';
import { useRunsStore, weekTotals } from '@/state/runsStore';

import { activeRunStatus } from '../run/runDisplay';
import { blockerCopy, useStartRun } from '../run/useStartRun';
import { WeekStrip } from './WeekStrip';

const ACTIVE = new Set(['starting', 'running', 'paused', 'tracking_degraded', 'recovering', 'finishing']);

export function HomeScreen() {
  const c = useColors();
  const units = usePreferencesStore((s) => s.prefs.units);
  const { runs, status, refresh } = useRunsStore();
  const snapshot = useTrackingStore((s) => s.snapshot);
  const isDemo = useTrackingStore((s) => s.isDemo);
  const lastError = useTrackingStore((s) => s.lastError);
  const pending = useTrackingStore((s) => s.pendingCommand);
  const { start, starting, blocker } = useStartRun();

  useFocusEffect(
    useCallback(() => {
      void refresh();
    }, [refresh]),
  );

  const now = useNow(60_000);
  const week = useMemo(() => weekTotals(runs, now), [runs, now]);
  const last = runs[0];
  const activeRun = ACTIVE.has(snapshot.state);

  return (
    <Screen>
      <View style={{ flexDirection: 'row', justifyContent: 'space-between', alignItems: 'baseline', marginTop: space.lg }}>
        <Text variant="label">Fitora</Text>
        <Text variant="label" tone="muted">
          {formatRunDate(now, now)}
        </Text>
      </View>
      {isDemo ? <DemoBanner /> : null}

      {activeRun ? (
        <View style={{ marginTop: space.xxl, gap: space.md }}>
          <Text variant="headline">Run in progress</Text>
          <Text tone="muted">
            {formatDistance(snapshot.distanceM, units)} {distanceUnit(units)} · {formatDuration(snapshot.movingMs)} — {activeRunStatus(snapshot.state)}
          </Text>
          <Button label="Return to run" size="large" onPress={() => router.push('/run')} />
        </View>
      ) : (
        <View style={{ marginTop: space.xxl, gap: space.lg }}>
          <Text variant="headline" accessibilityRole="header">
            {runs.length ? 'Out the door.' : 'Your first run starts here.'}
          </Text>
          <Text tone="muted">
            {runs.length
              ? 'Fitora tracks with your phone alone and speaks up only when it is useful.'
              : 'Start a run and Fitora records distance, time and pace — and calls out each kilometre. No watch or account needed.'}
          </Text>
          <Button
            label="Start run"
            size="large"
            busy={starting || pending === 'start'}
            accessibilityHint="Asks for location if needed, then begins recording"
            onPress={() => void start()}
          />
          {blocker ? <Notice tone={blocker.kind === 'notifications_denied' ? 'default' : 'alert'} {...blockerCopy(blocker)} action={blocker.kind === 'permission_blocked' ? { label: 'Open settings', onPress: blocker.openSettings } : undefined} /> : null}
          {lastError ? <Notice tone="alert" {...errorCopy(lastError.code)} /> : null}
        </View>
      )}

      <SectionLabel>This week</SectionLabel>
      <Rule strong />
      <View style={{ flexDirection: 'row', gap: space.xl, marginTop: space.md, marginBottom: space.lg }}>
        <Stat label="Distance" value={formatDistance(week.distanceM, units)} unit={distanceUnit(units)} size="metricLarge" />
        <Stat label="Runs" value={String(week.count)} />
        <Stat label="Time" value={formatDuration(week.movingMs)} />
      </View>
      <WeekStrip days={week.days} todayIndex={week.todayIndex} units={units} />

      <SectionLabel>Last run</SectionLabel>
      <Rule strong />
      {status === 'loading' ? (
        <Text tone="muted" style={{ marginTop: space.md }}>
          Loading your runs…
        </Text>
      ) : status === 'error' ? (
        <Notice tone="alert" title="Could not load your runs" body="They are still saved on this phone." action={{ label: 'Try again', onPress: () => void refresh() }} />
      ) : last ? (
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={`Last run, ${formatRunDate(last.startedAtMs, now)}, ${formatDistance(last.distanceM, units)} ${distanceUnit(units)}. Open summary`}
          onPress={() => router.push({ pathname: '/activity/[id]', params: { id: last.id } })}
          style={({ pressed }) => ({ paddingVertical: space.md, opacity: pressed ? 0.7 : 1 })}
        >
          <Text variant="label" tone="muted">
            {formatRunDate(last.startedAtMs, now)}
          </Text>
          <View style={{ flexDirection: 'row', alignItems: 'baseline', gap: space.sm, marginTop: space.xs }}>
            <Text variant="metricLarge" numeric>
              {formatDistance(last.distanceM, units)}
            </Text>
            <Text tone="muted">{distanceUnit(units)}</Text>
          </View>
          <Text tone="muted" numeric>
            {formatDuration(last.movingMs)} · {formatPace(last.averagePaceSecPerKm, units)} {paceUnit(units)}
          </Text>
          <Text variant="bodyStrong" tone="accent" style={{ marginTop: space.sm, color: c.accent }}>
            View summary →
          </Text>
        </Pressable>
      ) : (
        <Text tone="muted" style={{ marginTop: space.md }}>
          Nothing yet. Your first run will appear here with splits and a route trace.
        </Text>
      )}
    </Screen>
  );
}
