/**
 * DEMO adapter — development and test only. Used when the native module is not linked
 * (Jest, Expo Go, web). Every screen that renders demo data shows a visible "Demo data"
 * marker (see DemoBanner). It never claims to track GPS: `start` is rejected with
 * NATIVE_UNAVAILABLE so the UI cannot be mistaken for live tracking.
 */
import { CONTRACT_VERSION, type FitoraTrackingEvents, type Preferences, type SessionSnapshot } from '@fitora/tracking';

import { AppError } from '@/lib/errors';

import { demoRunDetails, demoRuns } from './fixtures';
import type { TrackingService } from './trackingService';

export const IDLE_SNAPSHOT: SessionSnapshot = {
  contractVersion: CONTRACT_VERSION,
  state: 'idle',
  runId: null,
  startedAtMs: null,
  movingMs: 0,
  elapsedMs: 0,
  distanceM: 0,
  currentPaceSecPerKm: null,
  averagePaceSecPerKm: null,
  gpsQuality: 'unknown',
  lastAccuracyM: null,
  lastFixAgeMs: null,
  splitsCompleted: 0,
  lastSplit: null,
  splitUnitM: 1000,
  recoveryNotice: null,
  updatedAtMs: 0,
};

export const DEFAULT_PREFERENCES: Preferences = {
  units: 'metric',
  voiceEnabled: true,
  milestonesEnabled: true,
  adaptiveCoachingEnabled: true,
  keepScreenOn: false,
  cloudBackupEnabled: false,
  cloudRouteSyncEnabled: false,
  updatedAtMs: 0,
};

export function createDemoTrackingService(nowMs: () => number = Date.now): TrackingService {
  let runs = demoRuns(nowMs());
  let details = demoRunDetails(runs);
  let prefs: Preferences = { ...DEFAULT_PREFERENCES };
  const unavailable = () => Promise.reject(new AppError('NATIVE_UNAVAILABLE', 'Native tracking module is not linked'));
  return {
    kind: 'demo',
    getSnapshot: async () => ({ ...IDLE_SNAPSHOT, updatedAtMs: nowMs() }),
    getEnvironment: async () => ({
      locationPermission: 'undetermined',
      notificationPermission: 'undetermined',
      locationServicesEnabled: false,
      playServicesAvailable: false,
    }),
    start: unavailable,
    pause: unavailable,
    resume: unavailable,
    finish: unavailable,
    discardActive: unavailable,
    listRuns: async (limit, before) =>
      runs.filter((r) => before == null || r.startedAtMs < before).slice(0, limit),
    getRun: async (id) => details.get(id) ?? null,
    deleteRun: async (id) => {
      const had = runs.some((r) => r.id === id);
      runs = runs.filter((r) => r.id !== id);
      details = demoRunDetails(runs);
      return had ? 1 : 0;
    },
    deleteAllRuns: async () => {
      const n = runs.length;
      runs = [];
      details = new Map();
      return n;
    },
    getPreferences: async () => prefs,
    updatePreferences: async (p) => {
      prefs = { ...prefs, ...p, updatedAtMs: nowMs() };
      return prefs;
    },
    setKeepScreenOn: async () => undefined,
    getPendingSync: async () => [],
    completeSync: async () => undefined,
    failSync: async () => undefined,
    subscribe: <E extends keyof FitoraTrackingEvents>(_e: E, _l: FitoraTrackingEvents[E]) => () => undefined,
  };
}
