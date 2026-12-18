import { router } from 'expo-router';
import { useCallback, useRef, useState } from 'react';
import { Linking } from 'react-native';

import { AppError } from '@/lib/errors';
import { requestRunPermissions } from '@/services/tracking/permissions';
import { getTrackingService, useTrackingStore } from '@/services/tracking/trackingStore';
import { usePreferencesStore } from '@/state/preferencesStore';

export type StartBlocker =
  | { kind: 'permission_denied' }
  | { kind: 'permission_blocked'; openSettings: () => void }
  | { kind: 'location_off' }
  | { kind: 'notifications_denied' } // informational only; tracking still starts
  | null;

/**
 * Start flow, run only on an explicit tap: permissions in context → environment check →
 * native start (from a visible activity, as Android requires for location FGS) → run screen.
 */
export function useStartRun() {
  const [blocker, setBlocker] = useState<StartBlocker>(null);
  const [starting, setStarting] = useState(false);
  // A second tap before the permission dialog appears would start a parallel flow: Android drops
  // the second permission request ("Can request only one set of permissions at a time").
  const inFlight = useRef(false);
  const runCommand = useTrackingStore((s) => s.runCommand);
  const isDemo = useTrackingStore((s) => s.isDemo);

  const start = useCallback(async () => {
    if (inFlight.current) return;
    inFlight.current = true;
    setStarting(true);
    try {
      setBlocker(null);
      if (isDemo) {
        useTrackingStore.setState({ lastError: new AppError('NATIVE_UNAVAILABLE', 'Native tracking module not linked') });
        return;
      }
      const perm = await requestRunPermissions();
      if (perm.kind === 'denied') return setBlocker({ kind: 'permission_denied' });
      if (perm.kind === 'blocked') return setBlocker({ kind: 'permission_blocked', openSettings: () => void Linking.openSettings() });
      const env = await getTrackingService().getEnvironment().catch(() => null);
      if (env && !env.locationServicesEnabled) return setBlocker({ kind: 'location_off' });
      if (perm.notifications === 'denied') setBlocker({ kind: 'notifications_denied' });
      const p = usePreferencesStore.getState().prefs;
      const snapshot = await runCommand('start', (s) =>
        s.start({ units: p.units, voiceEnabled: p.voiceEnabled, milestonesEnabled: p.milestonesEnabled, adaptiveCoachingEnabled: p.adaptiveCoachingEnabled }),
      );
      if (snapshot) router.push('/run');
    } finally {
      inFlight.current = false;
      setStarting(false);
    }
  }, [isDemo, runCommand]);

  return { start, starting, blocker, clearBlocker: () => setBlocker(null) };
}

export function blockerCopy(b: Exclude<StartBlocker, null>): { title: string; body: string } {
  switch (b.kind) {
    case 'permission_denied':
      return {
        title: 'Fitora needs your precise location to measure the run',
        body: 'Choose "Precise" when Android asks — approximate location cannot measure distance. Location is used only while a run is active and stays on this phone unless you turn on backup.',
      };
    case 'permission_blocked':
      return {
        title: 'Location is blocked for Fitora',
        body: 'Open Android settings › Permissions › Location, choose "Allow only while using the app" and turn on "Use precise location".',
      };
    case 'location_off':
      return { title: 'Location services are off', body: 'Turn on location in quick settings, then tap Start again.' };
    case 'notifications_denied':
      return { title: 'Tracking notification hidden', body: 'Your run is still recorded. Without notifications you will not see pause/finish controls in the notification shade.' };
  }
}
