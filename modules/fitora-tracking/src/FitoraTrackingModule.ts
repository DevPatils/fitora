import { NativeModule, requireOptionalNativeModule } from 'expo';

import type {
  FitoraTrackingEvents,
  OutboxItem,
  Preferences,
  RunDetail,
  RunSummary,
  SessionSnapshot,
  StartOptions,
  TrackingEnvironment,
} from './FitoraTracking.types';

export declare class FitoraTrackingNativeModule extends NativeModule<FitoraTrackingEvents> {
  contractVersion: number;
  getSnapshot(): Promise<SessionSnapshot>;
  getEnvironment(): Promise<TrackingEnvironment>;
  start(options: StartOptions): Promise<SessionSnapshot>;
  pause(): Promise<SessionSnapshot>;
  resume(): Promise<SessionSnapshot>;
  finish(): Promise<{ runId: string }>;
  discardActive(): Promise<SessionSnapshot>;
  listRuns(options: { limit: number; beforeStartedAtMs?: number | null }): Promise<RunSummary[]>;
  getRun(id: string): Promise<RunDetail | null>;
  deleteRun(id: string): Promise<{ deleted: number }>;
  deleteAllRuns(): Promise<{ deleted: number }>;
  getPreferences(): Promise<Preferences>;
  updatePreferences(prefs: Partial<Omit<Preferences, 'updatedAtMs'>>): Promise<Preferences>;
  /** Sets or clears FLAG_KEEP_SCREEN_ON on the app window. False when there is no activity. */
  setKeepScreenOn(on: boolean): Promise<boolean>;
  getPendingSync(limit: number, nowMs: number): Promise<OutboxItem[]>;
  completeSync(id: number): Promise<void>;
  failSync(id: number, errorCode: string, nextAttemptAtMs: number, park: boolean): Promise<void>;
}

/**
 * Null when the native module is not linked (Jest, Expo Go, web). Callers must handle null
 * explicitly — see src/services/tracking/trackingService.ts.
 */
export default requireOptionalNativeModule<FitoraTrackingNativeModule>('FitoraTracking');
