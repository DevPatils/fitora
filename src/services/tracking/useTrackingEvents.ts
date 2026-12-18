import { useEffect } from 'react';
import { AppState } from 'react-native';

import { getTrackingService, useTrackingStore } from './trackingStore';

/**
 * Mount once at the root. Subscribes to native snapshots and re-reads the authoritative
 * snapshot whenever the app returns to the foreground (events may be missed while JS was
 * suspended — the service never depends on them).
 */
export function useTrackingEvents(): void {
  useEffect(() => {
    const svc = getTrackingService();
    const { setSnapshot, refresh } = useTrackingStore.getState();
    void refresh();
    const unsubscribe = svc.subscribe('onSnapshot', setSnapshot);
    const appState = AppState.addEventListener('change', (s) => {
      if (s === 'active') void refresh();
    });
    return () => {
      unsubscribe();
      appState.remove();
    };
  }, []);
}
