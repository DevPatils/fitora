import { router } from 'expo-router';
import { useEffect, useState } from 'react';
import { Linking, View } from 'react-native';

import { Text } from '@/design/Text';
import { Button, HoldToConfirmButton, Notice, Rule, Screen } from '@/design/primitives';
import { SchemeOverride, useColors } from '@/design/theme';
import { space } from '@/design/tokens';
import { errorCopy } from '@/lib/errors';
import {
  distanceUnit,
  durationAccessibilityLabel,
  formatDistance,
  formatDuration,
  formatPace,
  paceAccessibilityLabel,
  paceUnit,
} from '@/lib/format';
import { useNow } from '@/lib/useNow';
import { ensureLocationPermission } from '@/services/tracking/permissions';
import { useTrackingStore } from '@/services/tracking/trackingStore';
import { usePreferencesStore } from '@/state/preferencesStore';

import { displayMovingMs, gpsBars, gpsLabel, shouldKeepScreenOn, stateLabel } from './runDisplay';
import { useKeepScreenOn } from './useKeepScreenOn';
import { blockerCopy } from './useStartRun';

export function ActiveRunScreen() {
  return (
    <SchemeOverride scheme="dark">
      <ActiveRun />
    </SchemeOverride>
  );
}

function GpsIndicator({ quality, accuracy }: { quality: Parameters<typeof gpsBars>[0]; accuracy: number | null }) {
  const c = useColors();
  const bars = gpsBars(quality);
  return (
    <View accessible accessibilityLabel={gpsLabel(quality, accuracy)} style={{ flexDirection: 'row', alignItems: 'center', gap: space.sm }}>
      <View style={{ flexDirection: 'row', alignItems: 'flex-end', gap: 2 }}>
        {[1, 2, 3, 4].map((i) => (
          <View key={i} style={{ width: 4, height: 4 + i * 3, backgroundColor: i <= bars ? (bars <= 1 ? c.alert : c.text) : c.rule }} />
        ))}
      </View>
      <Text variant="label" tone={quality === 'poor' || quality === 'unavailable' ? 'alert' : 'muted'}>
        {gpsLabel(quality, accuracy)}
      </Text>
    </View>
  );
}

function ActiveRun() {
  const snapshot = useTrackingStore((s) => s.snapshot);
  const pending = useTrackingStore((s) => s.pendingCommand);
  const lastError = useTrackingStore((s) => s.lastError);
  const runCommand = useTrackingStore((s) => s.runCommand);
  const units = usePreferencesStore((s) => s.prefs.units);
  const keepScreenOnPref = usePreferencesStore((s) => s.prefs.keepScreenOn);
  const { state } = snapshot;
  useKeepScreenOn(shouldKeepScreenOn(keepScreenOnPref, state));
  const moving = state === 'running' || state === 'tracking_degraded';
  const now = useNow(moving ? 1000 : null);
  const movingMs = displayMovingMs(snapshot, now);

  // Leave the screen once the native service reports the run is saved.
  useEffect(() => {
    if (state === 'completed' && snapshot.runId) {
      router.replace({ pathname: '/activity/[id]', params: { id: snapshot.runId } });
    }
  }, [state, snapshot.runId]);

  const finish = async () => {
    const res = await runCommand('finish', (s) => s.finish());
    if (res?.runId) router.replace({ pathname: '/activity/[id]', params: { id: res.runId } });
  };

  // After a mid-run revoke, Resume must ask for location again instead of only reporting the error.
  const [locationBlocker, setLocationBlocker] = useState<'denied' | 'blocked' | null>(null);
  const resume = async () => {
    setLocationBlocker(null);
    const location = await ensureLocationPermission();
    if (location !== 'granted') return setLocationBlocker(location);
    await runCommand('resume', (s) => s.resume());
  };

  const idle = state === 'idle';

  return (
    <Screen scroll={false} edges={['top', 'bottom']} contentStyle={{ justifyContent: 'space-between' }}>
      <View>
        <View style={{ flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', marginTop: space.md, minHeight: 48 }}>
          <Text variant="label" tone={state === 'tracking_degraded' ? 'alert' : 'accent'} accessibilityLiveRegion="polite">
            {stateLabel(state)}
          </Text>
          <GpsIndicator quality={snapshot.gpsQuality} accuracy={snapshot.lastAccuracyM} />
        </View>
        <Rule />
        {snapshot.recoveryNotice ? (
          <View style={{ marginTop: space.md }}>
            <Notice
              title={snapshot.recoveryNotice === 'reboot_gap' ? 'Your phone restarted during the run' : snapshot.recoveryNotice === 'permission_lost' ? 'Location permission was removed' : 'Run recovered'}
              body={
                snapshot.recoveryNotice === 'reboot_gap'
                  ? 'Time while the phone was off is not counted. Resume or finish when ready.'
                  : snapshot.recoveryNotice === 'permission_lost'
                    ? 'Recording is paused. Allow location again to resume.'
                    : 'Fitora restarted and picked up where it left off.'
              }
            />
          </View>
        ) : null}
        {state === 'tracking_degraded' ? (
          <View style={{ marginTop: space.md }}>
            <Notice tone="alert" title="GPS is weak here" body="Distance is paused until the signal improves. Coaching is muted." />
          </View>
        ) : null}
      </View>

      <View accessible accessibilityLabel={`Distance ${formatDistance(snapshot.distanceM, units)} ${units === 'imperial' ? 'miles' : 'kilometres'}`}>
        <Text variant="label" tone="muted">
          Distance · {distanceUnit(units)}
        </Text>
        <Text variant="metricHero" numeric style={{ fontSize: 128, lineHeight: 128 }}>
          {formatDistance(snapshot.distanceM, units)}
        </Text>
      </View>

      <View>
        <Rule />
        <View style={{ flexDirection: 'row', paddingVertical: space.lg }}>
          <View style={{ flex: 1 }} accessible accessibilityLabel={`Time ${durationAccessibilityLabel(movingMs)}`}>
            <Text variant="label" tone="muted">
              Time
            </Text>
            <Text variant="metricLarge" numeric>
              {formatDuration(movingMs)}
            </Text>
          </View>
          <View style={{ flex: 1 }} accessible accessibilityLabel={`Current pace ${paceAccessibilityLabel(snapshot.currentPaceSecPerKm, units)}`}>
            <Text variant="label" tone="muted">
              Pace {paceUnit(units)}
            </Text>
            <Text variant="metricLarge" numeric>
              {formatPace(snapshot.currentPaceSecPerKm, units)}
            </Text>
          </View>
        </View>
        <Rule />
        <View style={{ flexDirection: 'row', justifyContent: 'space-between', paddingVertical: space.md }}>
          <Text tone="muted" numeric>
            Avg {formatPace(snapshot.averagePaceSecPerKm, units)} {paceUnit(units)}
          </Text>
          <Text tone="muted" numeric>
            {snapshot.lastSplit
              ? `${units === 'imperial' ? 'Mile' : 'Km'} ${snapshot.lastSplit.index} · ${formatPace(snapshot.lastSplit.paceSecPerKm, units)}`
              : 'First split pending'}
          </Text>
        </View>
      </View>

      <View style={{ gap: space.md, marginBottom: space.md }}>
        {locationBlocker ? (
          <Notice
            tone="alert"
            {...blockerCopy(locationBlocker === 'blocked' ? { kind: 'permission_blocked', openSettings: () => void Linking.openSettings() } : { kind: 'permission_denied' })}
            action={locationBlocker === 'blocked' ? { label: 'Open settings', onPress: () => void Linking.openSettings() } : undefined}
          />
        ) : lastError ? (
          <Notice tone="alert" {...errorCopy(lastError.code)} />
        ) : null}
        {idle ? (
          <>
            <Text tone="muted">No run is recording.</Text>
            <Button label="Back to home" kind="secondary" onPress={() => router.back()} />
          </>
        ) : state === 'paused' || state === 'recovering' ? (
          <>
            <Button label="Resume" size="large" busy={pending === 'resume'} onPress={() => void resume()} />
            <HoldToConfirmButton label="Hold to finish" holdingLabel="Keep holding…" disabled={!!pending} onConfirm={() => void finish()} />
          </>
        ) : (
          <>
            <Button
              label="Pause"
              size="large"
              busy={pending === 'pause'}
              disabled={state === 'starting' || state === 'finishing'}
              onPress={() => void runCommand('pause', (s) => s.pause())}
            />
            <Button label="Minimise" kind="quiet" accessibilityHint="Recording continues in the background" onPress={() => router.back()} />
          </>
        )}
      </View>
    </Screen>
  );
}
