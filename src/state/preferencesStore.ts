import { create } from 'zustand';

import type { Preferences } from '@fitora/tracking';

import { toAppError, type AppError } from '@/lib/errors';
import { DEFAULT_PREFERENCES } from '@/services/tracking/demoTrackingService';
import { getTrackingService } from '@/services/tracking/trackingStore';

/**
 * Preferences cache. Source of truth is the native SQLite store (one store for everything
 * the tracking service needs, ADR-004); this mirrors it for rendering.
 */
interface PreferencesState {
  prefs: Preferences;
  loaded: boolean;
  error: AppError | null;
  load(): Promise<void>;
  update(patch: Partial<Omit<Preferences, 'updatedAtMs'>>): Promise<void>;
}

export const usePreferencesStore = create<PreferencesState>((set, get) => ({
  prefs: DEFAULT_PREFERENCES,
  loaded: false,
  error: null,
  load: async () => {
    try {
      set({ prefs: await getTrackingService().getPreferences(), loaded: true, error: null });
    } catch (err) {
      set({ loaded: true, error: toAppError(err) });
    }
  },
  update: async (patch) => {
    const previous = get().prefs;
    set({ prefs: { ...previous, ...patch } }); // optimistic; reverted on failure
    try {
      set({ prefs: await getTrackingService().updatePreferences(patch), error: null });
    } catch (err) {
      set({ prefs: previous, error: toAppError(err) });
    }
  },
}));
