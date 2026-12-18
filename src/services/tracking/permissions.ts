import { PermissionsAndroid, Platform } from 'react-native';

export type PermissionOutcome =
  | { kind: 'granted'; notifications: 'granted' | 'denied' | 'not_required' }
  | { kind: 'denied' }
  | { kind: 'blocked' }; // "Don't ask again" — must go to Android settings

/**
 * Contextual permission flow run when the runner taps Start (never at launch).
 * Location (fine) is required. Notifications (Android 13+) are requested so the tracking
 * notification is visible; denial does not block tracking (ADR-003).
 * No ACCESS_BACKGROUND_LOCATION: the foreground service is started from a visible activity.
 */
export async function requestRunPermissions(): Promise<PermissionOutcome> {
  if (Platform.OS !== 'android') return { kind: 'denied' };
  const location = await requestLocation();
  if (location !== 'granted') return { kind: location };
  const P = PermissionsAndroid.PERMISSIONS;
  if (Number(Platform.Version) < 33) return { kind: 'granted', notifications: 'not_required' };
  const notif = await PermissionsAndroid.request(P.POST_NOTIFICATIONS);
  return { kind: 'granted', notifications: notif === PermissionsAndroid.RESULTS.GRANTED ? 'granted' : 'denied' };
}

/**
 * Before resuming a run: location may have been revoked mid-run (native then parks the run in
 * `recovering`). Asks again only when it is missing, and never re-asks for notifications.
 */
export async function ensureLocationPermission(): Promise<'granted' | 'denied' | 'blocked'> {
  if (Platform.OS !== 'android') return 'denied';
  if (await PermissionsAndroid.check(PermissionsAndroid.PERMISSIONS.ACCESS_FINE_LOCATION)) return 'granted';
  return requestLocation();
}

async function requestLocation(): Promise<'granted' | 'denied' | 'blocked'> {
  const P = PermissionsAndroid.PERMISSIONS;
  const R = PermissionsAndroid.RESULTS;
  const result = await PermissionsAndroid.requestMultiple([P.ACCESS_FINE_LOCATION, P.ACCESS_COARSE_LOCATION]);
  const fine = result[P.ACCESS_FINE_LOCATION];
  if (fine === R.GRANTED) return 'granted';
  return fine === R.NEVER_ASK_AGAIN ? 'blocked' : 'denied';
}
