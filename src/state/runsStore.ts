import { create } from 'zustand';

import type { RunSummary } from '@fitora/tracking';

import { toAppError, type AppError } from '@/lib/errors';
import { getTrackingService } from '@/services/tracking/trackingStore';

type Status = 'idle' | 'loading' | 'ready' | 'error';

interface RunsState {
  runs: RunSummary[];
  status: Status;
  error: AppError | null;
  refresh(): Promise<void>;
  remove(id: string): Promise<boolean>;
  removeAll(): Promise<number>;
}

const PAGE = 100;

export const useRunsStore = create<RunsState>((set, get) => ({
  runs: [],
  status: 'idle',
  error: null,
  refresh: async () => {
    set({ status: get().runs.length ? 'ready' : 'loading', error: null });
    try {
      const runs = await getTrackingService().listRuns(PAGE);
      set({ runs: runs.filter((r) => r.status === 'completed'), status: 'ready' });
    } catch (err) {
      set({ status: 'error', error: toAppError(err) });
    }
  },
  remove: async (id) => {
    try {
      const n = await getTrackingService().deleteRun(id);
      set({ runs: get().runs.filter((r) => r.id !== id) });
      return n > 0;
    } catch (err) {
      set({ error: toAppError(err) });
      return false;
    }
  },
  removeAll: async () => {
    try {
      const n = await getTrackingService().deleteAllRuns();
      set({ runs: [] });
      return n;
    } catch (err) {
      set({ error: toAppError(err) });
      return 0;
    }
  },
}));

/** Monday-start week totals, used by Home. Pure for testing. */
export function weekTotals(runs: RunSummary[], nowMs: number) {
  const now = new Date(nowMs);
  const dow = (now.getDay() + 6) % 7; // Monday = 0
  const weekStart = new Date(now.getFullYear(), now.getMonth(), now.getDate() - dow).getTime();
  const days = Array.from({ length: 7 }, () => 0);
  let distanceM = 0;
  let movingMs = 0;
  let count = 0;
  for (const r of runs) {
    if (r.startedAtMs < weekStart) continue;
    const d = new Date(r.startedAtMs);
    const idx = Math.floor((new Date(d.getFullYear(), d.getMonth(), d.getDate()).getTime() - weekStart) / 86_400_000);
    if (idx < 0 || idx > 6) continue;
    days[idx] = (days[idx] ?? 0) + r.distanceM;
    distanceM += r.distanceM;
    movingMs += r.movingMs;
    count += 1;
  }
  return { days, distanceM, movingMs, count, todayIndex: dow };
}
