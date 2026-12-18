import { renderHook } from '@testing-library/react-native';

import { createDemoTrackingService } from '@/services/tracking/demoTrackingService';
import { setTrackingServiceForTests } from '@/services/tracking/trackingStore';
import type { TrackingService } from '@/services/tracking/trackingService';

import { useKeepScreenOn } from '../useKeepScreenOn';

let calls: boolean[];
let service: TrackingService;

beforeEach(() => {
  calls = [];
  service = { ...createDemoTrackingService(), setKeepScreenOn: async (on) => void calls.push(on) };
  setTrackingServiceForTests(service);
});

afterAll(() => setTrackingServiceForTests(null));

describe('useKeepScreenOn', () => {
  it('holds the screen while on and releases it when turned off', async () => {
    const view = await renderHook(({ on }: { on: boolean }) => useKeepScreenOn(on), { initialProps: { on: true } });
    expect(calls).toEqual([true]);
    await view.rerender({ on: false });
    expect(calls).toEqual([true, false]);
  });

  it('releases the screen when the run screen unmounts', async () => {
    const view = await renderHook(() => useKeepScreenOn(true));
    await view.unmount();
    expect(calls).toEqual([true, false]);
  });

  it('never touches the window when the preference is off', async () => {
    const view = await renderHook(() => useKeepScreenOn(false));
    await view.unmount();
    expect(calls).toEqual([]);
  });

  it('swallows native failures so the run screen keeps working', async () => {
    setTrackingServiceForTests({ ...service, setKeepScreenOn: () => Promise.reject(new Error('no activity')) });
    const view = await renderHook(() => useKeepScreenOn(true));
    await view.unmount();
  });
});
