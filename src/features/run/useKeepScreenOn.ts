import { useEffect } from 'react';

import { getTrackingService } from '@/services/tracking/trackingStore';

/**
 * Holds the app window awake while `on` is true and releases it when `on` turns false or the
 * screen unmounts. Best effort and display-only: a failure is logged by the service and never
 * touches the run, which the native service records with the screen off either way.
 */
export function useKeepScreenOn(on: boolean): void {
  useEffect(() => {
    if (!on) return;
    const service = getTrackingService();
    service.setKeepScreenOn(true).catch(() => undefined);
    return () => {
      service.setKeepScreenOn(false).catch(() => undefined);
    };
  }, [on]);
}
