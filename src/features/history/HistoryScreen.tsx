import { router, useFocusEffect } from 'expo-router';
import { useCallback } from 'react';
import { FlatList, Pressable, RefreshControl, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import { Text } from '@/design/Text';
import { DemoBanner, Notice, Rule } from '@/design/primitives';
import { useColors } from '@/design/theme';
import { space } from '@/design/tokens';
import { distanceUnit, formatDistance, formatDuration, formatPace, formatRunDate, paceUnit } from '@/lib/format';
import { useNow } from '@/lib/useNow';
import { useTrackingStore } from '@/services/tracking/trackingStore';
import { usePreferencesStore } from '@/state/preferencesStore';
import { useRunsStore } from '@/state/runsStore';
import type { RunSummary } from '@fitora/tracking';

const SYNC_MARK: Record<RunSummary['syncState'], string> = { local_only: '', queued: 'Backup queued', synced: 'Backed up', needs_attention: 'Backup issue' };

function Row({ run, units, now }: { run: RunSummary; units: 'metric' | 'imperial'; now: number }) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={`${formatRunDate(run.startedAtMs, now)}, ${formatDistance(run.distanceM, units)} ${distanceUnit(units)}, ${formatDuration(run.movingMs)}`}
      onPress={() => router.push({ pathname: '/activity/[id]', params: { id: run.id } })}
      style={({ pressed }) => ({ paddingVertical: space.md, opacity: pressed ? 0.7 : 1 })}
    >
      <View style={{ flexDirection: 'row', justifyContent: 'space-between' }}>
        <Text variant="label" tone="muted">
          {formatRunDate(run.startedAtMs, now)}
        </Text>
        <Text variant="caption" tone={run.syncState === 'needs_attention' ? 'alert' : 'muted'}>
          {run.lowQuality ? 'Weak GPS  ' : ''}
          {SYNC_MARK[run.syncState]}
        </Text>
      </View>
      <View style={{ flexDirection: 'row', alignItems: 'baseline', justifyContent: 'space-between' }}>
        <View style={{ flexDirection: 'row', alignItems: 'baseline', gap: space.xs }}>
          <Text variant="metric" numeric>
            {formatDistance(run.distanceM, units)}
          </Text>
          <Text tone="muted">{distanceUnit(units)}</Text>
        </View>
        <Text numeric>
          {formatDuration(run.movingMs)} · {formatPace(run.averagePaceSecPerKm, units)} {paceUnit(units)}
        </Text>
      </View>
    </Pressable>
  );
}

export function HistoryScreen() {
  const c = useColors();
  const { runs, status, error, refresh } = useRunsStore();
  const units = usePreferencesStore((s) => s.prefs.units);
  const isDemo = useTrackingStore((s) => s.isDemo);
  useFocusEffect(
    useCallback(() => {
      void refresh();
    }, [refresh]),
  );
  const now = useNow(60_000);
  return (
    <SafeAreaView edges={['top']} style={{ flex: 1, backgroundColor: c.background }}>
      <FlatList
        data={runs}
        keyExtractor={(r) => r.id}
        contentContainerStyle={{ paddingHorizontal: space.lg, paddingBottom: space.xxl }}
        refreshControl={<RefreshControl refreshing={status === 'loading'} onRefresh={() => void refresh()} />}
        ListHeaderComponent={
          <View style={{ marginTop: space.lg, marginBottom: space.md }}>
            <Text variant="headline" accessibilityRole="header">
              History
            </Text>
            {isDemo ? <DemoBanner /> : null}
            <Rule strong style={{ marginTop: space.md }} />
          </View>
        }
        ItemSeparatorComponent={() => <Rule />}
        renderItem={({ item }) => <Row run={item} units={units} now={now} />}
        ListEmptyComponent={
          status === 'error' ? (
            <Notice tone="alert" title="Could not load your runs" body={error?.message ? 'They are still saved on this phone.' : undefined} action={{ label: 'Try again', onPress: () => void refresh() }} />
          ) : status === 'loading' || status === 'idle' ? (
            <Text tone="muted">Loading…</Text>
          ) : (
            <Text tone="muted">No runs yet. Finished runs are listed here, newest first.</Text>
          )
        }
      />
    </SafeAreaView>
  );
}
