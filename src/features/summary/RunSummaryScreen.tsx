import { router, useLocalSearchParams } from 'expo-router';
import { useEffect, useState } from 'react';
import { Alert, Pressable, useWindowDimensions, View } from 'react-native';

import { Text } from '@/design/Text';
import { Button, DemoBanner, Notice, Rule, Screen, SectionLabel, Stat } from '@/design/primitives';
import { space, touch } from '@/design/tokens';
import { errorCopy, toAppError, type AppError } from '@/lib/errors';
import { distanceUnit, formatClockTime, formatDistance, formatDuration, formatPace, formatRunDate, paceUnit } from '@/lib/format';
import { useNow } from '@/lib/useNow';
import { getTrackingService, useTrackingStore } from '@/services/tracking/trackingStore';
import { useRunsStore } from '@/state/runsStore';
import type { RunDetail } from '@fitora/tracking';

import { RouteTrace } from './RouteTrace';
import { SplitsChart } from './SplitsChart';
import { deleteRunMessage, SYNC_COPY } from './summaryCopy';

type Load = { status: 'loading' } | { status: 'ready'; detail: RunDetail } | { status: 'missing' } | { status: 'error'; error: AppError };

export function RunSummaryScreen() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const { width } = useWindowDimensions();
  const isDemo = useTrackingStore((s) => s.isDemo);
  const remove = useRunsStore((s) => s.remove);
  const [load, setLoad] = useState<Load>({ status: 'loading' });
  const now = useNow();

  useEffect(() => {
    let alive = true;
    getTrackingService()
      .getRun(String(id))
      .then((detail) => alive && setLoad(detail ? { status: 'ready', detail } : { status: 'missing' }))
      .catch((err) => alive && setLoad({ status: 'error', error: toAppError(err) }));
    return () => {
      alive = false;
    };
  }, [id]);

  const back = (
    <Pressable accessibilityRole="button" accessibilityLabel="Back" onPress={() => (router.canGoBack() ? router.back() : router.replace('/'))} hitSlop={8} style={{ minHeight: touch.min, justifyContent: 'center' }}>
      <Text variant="label">← Back</Text>
    </Pressable>
  );

  if (load.status !== 'ready') {
    return (
      <Screen>
        {back}
        <View style={{ marginTop: space.xl }}>
          {load.status === 'loading' ? <Text tone="muted">Loading run…</Text> : null}
          {load.status === 'missing' ? <Notice {...errorCopy('NOT_FOUND')} /> : null}
          {load.status === 'error' ? <Notice tone="alert" {...errorCopy(load.error.code)} /> : null}
        </View>
      </Screen>
    );
  }

  const { run, splits, route, coachingEvents } = load.detail;
  const u = run.units;
  const milestones = coachingEvents.filter((e) => e.type === 'milestone' && e.delivered).length;
  const interventions = coachingEvents.filter((e) => e.type === 'pace_drift' && e.delivered).length;
  const suppressed = coachingEvents.filter((e) => !e.delivered).length;

  const confirmDelete = () =>
    Alert.alert('Delete this run?', deleteRunMessage(run.syncState), [
      { text: 'Cancel', style: 'cancel' },
      {
        text: 'Delete',
        style: 'destructive',
        onPress: async () => {
          if (!(await remove(run.id))) return;
          if (router.canGoBack()) router.back();
          else router.replace('/');
        },
      },
    ]);

  return (
    <Screen>
      {back}
      {isDemo ? <DemoBanner /> : null}
      <Text variant="label" tone="muted" style={{ marginTop: space.lg }}>
        {formatRunDate(run.startedAtMs, now)} · {formatClockTime(run.startedAtMs)}
      </Text>
      <View style={{ flexDirection: 'row', alignItems: 'baseline', gap: space.sm }} accessible accessibilityLabel={`Distance ${formatDistance(run.distanceM, u)} ${distanceUnit(u)}`}>
        <Text variant="metricHero" numeric>
          {formatDistance(run.distanceM, u)}
        </Text>
        <Text variant="title" tone="muted">
          {distanceUnit(u)}
        </Text>
      </View>
      <Rule strong />
      <View style={{ flexDirection: 'row', justifyContent: 'space-between', marginTop: space.md }}>
        <Stat label="Moving time" value={formatDuration(run.movingMs)} />
        <Stat label={`Avg pace ${paceUnit(u)}`} value={formatPace(run.averagePaceSecPerKm, u)} />
        <Stat label="Elapsed" value={formatDuration(run.elapsedMs)} />
      </View>
      {run.lowQuality ? (
        <View style={{ marginTop: space.lg }}>
          <Notice title="GPS was weak for part of this run" body="Fitora paused distance while the signal was poor, so the total may be a little short. Splits marked “weak GPS” are less reliable." />
        </View>
      ) : null}

      <SectionLabel>Splits</SectionLabel>
      <Rule />
      <View style={{ marginTop: space.md }}>
        {splits.length ? <SplitsChart splits={splits} averagePaceSecPerKm={run.averagePaceSecPerKm} units={u} /> : <Text tone="muted">Run was shorter than one split.</Text>}
      </View>

      <SectionLabel>Route</SectionLabel>
      <RouteTrace points={route} width={width - space.lg * 2} />

      <SectionLabel>What Fitora said</SectionLabel>
      <Rule />
      <Text style={{ marginTop: space.md }}>
        {milestones} split announcement{milestones === 1 ? '' : 's'}
        {interventions ? ` · ${interventions} pacing note${interventions === 1 ? '' : 's'}` : ''}
        {suppressed ? ` · ${suppressed} held back (weak GPS, cooldown or voice off)` : ''}
      </Text>
      <Text variant="caption" tone="muted" style={{ marginTop: space.xs }}>
        Measured: distance, time and pace from GPS. Fitora does not measure heart rate or effort.
      </Text>

      <SectionLabel>Storage</SectionLabel>
      <Rule />
      <Text tone="muted" style={{ marginTop: space.md }}>
        {SYNC_COPY[run.syncState]}
      </Text>
      <Button label="Delete run" kind="danger" style={{ marginTop: space.xl }} onPress={confirmDelete} />
    </Screen>
  );
}
