import { create } from 'zustand';

import type { SessionSnapshot, TrackingEnvironment } from '@fitora/tracking';

import { AppError, toAppError } from '@/lib/errors';

import { createDemoTrackingService, IDLE_SNAPSHOT } from './demoTrackingService';
import { createNativeTrackingService, type TrackingService } from './trackingService';

/** Single service instance per JS runtime. Native if linked, otherwise the labelled demo adapter. */
let service: TrackingService | null = null;
export function getTrackingService(): TrackingService {
  if (!service) service = createNativeTrackingService() ?? createDemoTrackingService();
  return service;
}
/** Test seam. */
export function setTrackingServiceForTests(next: TrackingService | null): void {
  service = next;
}

function isSnapshot(v: unknown): v is SessionSnapshot {
  return typeof v === 'object' && v !== null && 'state' in v && 'contractVersion' in v && 'updatedAtMs' in v;
}

type Command = 'start' | 'pause' | 'resume' | 'finish' | 'discard' | null;

interface TrackingStoreState {
  /** Mirror of the native snapshot. Native is the authority; never mutate fields locally. */
  snapshot: SessionSnapshot;
  environment: TrackingEnvironment | null;
  pendingCommand: Command;
  lastError: AppError | null;
  isDemo: boolean;
  setSnapshot(s: SessionSnapshot): void;
  refresh(): Promise<void>;
  runCommand<T>(cmd: Exclude<Command, null>, fn: (s: TrackingService) => Promise<T>): Promise<T | null>;
  clearError(): void;
}

export const useTrackingStore = create<TrackingStoreState>((set, get) => ({
  snapshot: IDLE_SNAPSHOT,
  environment: null,
  pendingCommand: null,
  lastError: null,
  isDemo: false,
  setSnapshot: (s) => {
    // Drop out-of-order events: the newest native update wins.
    if (s.updatedAtMs >= get().snapshot.updatedAtMs) set({ snapshot: s });
  },
  refresh: async () => {
    const svc = getTrackingService();
    set({ isDemo: svc.kind === 'demo' });
    try {
      const [snapshot, environment] = await Promise.all([svc.getSnapshot(), svc.getEnvironment()]);
      get().setSnapshot(snapshot);
      set({ environment });
    } catch (err) {
      set({ lastError: toAppError(err) });
    }
  },
  runCommand: async (cmd, fn) => {
    if (get().pendingCommand) return null; // ignore double taps while a command is in flight
    set({ pendingCommand: cmd, lastError: null });
    try {
      const result = await fn(getTrackingService());
      if (isSnapshot(result)) get().setSnapshot(result);
      return result;
    } catch (err) {
      set({ lastError: toAppError(err) });
      // Re-sync with native: after a rejected command the UI must reflect the real state.
      await getTrackingService()
        .getSnapshot()
        .then((s) => get().setSnapshot(s))
        .catch(() => undefined);
      return null;
    } finally {
      set({ pendingCommand: null });
    }
  },
  clearError: () => set({ lastError: null }),
}));
