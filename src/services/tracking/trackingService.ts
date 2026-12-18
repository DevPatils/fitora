import NativeTracking, {
  CONTRACT_VERSION,
  type FitoraTrackingEvents,
  type OutboxItem,
  type Preferences,
  type RunDetail,
  type RunSummary,
  type SessionSnapshot,
  type StartOptions,
  type TrackingEnvironment,
} from '@fitora/tracking';

import { AppError, toAppError } from '@/lib/errors';
import { createLogger } from '@/lib/logger';

const log = createLogger('tracking');

/**
 * The app-facing tracking API. The native module is the authority for session state;
 * this interface only forwards commands and exposes snapshots/events.
 */
export interface TrackingService {
  readonly kind: 'native' | 'demo';
  getSnapshot(): Promise<SessionSnapshot>;
  getEnvironment(): Promise<TrackingEnvironment>;
  start(options: StartOptions): Promise<SessionSnapshot>;
  pause(): Promise<SessionSnapshot>;
  resume(): Promise<SessionSnapshot>;
  finish(): Promise<{ runId: string }>;
  discardActive(): Promise<SessionSnapshot>;
  listRuns(limit: number, beforeStartedAtMs?: number | null): Promise<RunSummary[]>;
  getRun(id: string): Promise<RunDetail | null>;
  deleteRun(id: string): Promise<number>;
  deleteAllRuns(): Promise<number>;
  getPreferences(): Promise<Preferences>;
  updatePreferences(prefs: Partial<Omit<Preferences, 'updatedAtMs'>>): Promise<Preferences>;
  /** Display-only: keeps the screen awake on Active Run. Never affects tracking. */
  setKeepScreenOn(on: boolean): Promise<void>;
  getPendingSync(limit: number, nowMs: number): Promise<OutboxItem[]>;
  completeSync(id: number): Promise<void>;
  failSync(id: number, errorCode: string, nextAttemptAtMs: number, park: boolean): Promise<void>;
  subscribe<E extends keyof FitoraTrackingEvents>(event: E, listener: FitoraTrackingEvents[E]): () => void;
}

async function call<T>(name: string, fn: () => Promise<T>): Promise<T> {
  try {
    return await fn();
  } catch (err) {
    const appErr = toAppError(err);
    log.warn(`${name} failed`, { code: appErr.code });
    throw appErr;
  }
}

export function createNativeTrackingService(): TrackingService | null {
  const m = NativeTracking;
  if (!m) return null;
  if (m.contractVersion !== CONTRACT_VERSION) {
    // A JS/native mismatch is a build error, not a runtime condition to paper over.
    throw new AppError(
      'UNKNOWN',
      `FitoraTracking contract mismatch: JS ${CONTRACT_VERSION}, native ${m.contractVersion}. Rebuild the dev client.`,
    );
  }
  return {
    kind: 'native',
    getSnapshot: () => call('getSnapshot', () => m.getSnapshot()),
    getEnvironment: () => call('getEnvironment', () => m.getEnvironment()),
    start: (o) => call('start', () => m.start(o)),
    pause: () => call('pause', () => m.pause()),
    resume: () => call('resume', () => m.resume()),
    finish: () => call('finish', () => m.finish()),
    discardActive: () => call('discardActive', () => m.discardActive()),
    listRuns: (limit, before) => call('listRuns', () => m.listRuns({ limit, beforeStartedAtMs: before ?? null })),
    getRun: (id) => call('getRun', () => m.getRun(id)),
    deleteRun: async (id) => (await call('deleteRun', () => m.deleteRun(id))).deleted,
    deleteAllRuns: async () => (await call('deleteAllRuns', () => m.deleteAllRuns())).deleted,
    getPreferences: () => call('getPreferences', () => m.getPreferences()),
    updatePreferences: (p) => call('updatePreferences', () => m.updatePreferences(p)),
    setKeepScreenOn: async (on) => {
      await call('setKeepScreenOn', () => m.setKeepScreenOn(on));
    },
    getPendingSync: (limit, now) => call('getPendingSync', () => m.getPendingSync(limit, now)),
    completeSync: (id) => call('completeSync', () => m.completeSync(id)),
    failSync: (id, code, next, park) => call('failSync', () => m.failSync(id, code, next, park)),
    subscribe: (event, listener) => {
      const sub = m.addListener(event, listener);
      return () => sub.remove();
    },
  };
}
