import { AppError } from '@/lib/errors';

import { createDemoTrackingService, IDLE_SNAPSHOT } from '../demoTrackingService';
import { setTrackingServiceForTests, useTrackingStore } from '../trackingStore';

beforeEach(() => {
  setTrackingServiceForTests(createDemoTrackingService(() => 1_000));
  useTrackingStore.setState({ snapshot: IDLE_SNAPSHOT, pendingCommand: null, lastError: null });
});

describe('trackingStore', () => {
  it('drops out-of-order snapshots (native is the authority)', () => {
    const { setSnapshot } = useTrackingStore.getState();
    setSnapshot({ ...IDLE_SNAPSHOT, state: 'running', updatedAtMs: 200 });
    setSnapshot({ ...IDLE_SNAPSHOT, state: 'paused', updatedAtMs: 100 });
    expect(useTrackingStore.getState().snapshot.state).toBe('running');
  });

  it('refuses to start in demo mode and surfaces NATIVE_UNAVAILABLE', async () => {
    const res = await useTrackingStore.getState().runCommand('start', (s) => s.start({ units: 'metric', voiceEnabled: true, milestonesEnabled: true, adaptiveCoachingEnabled: true }));
    expect(res).toBeNull();
    expect(useTrackingStore.getState().lastError?.code).toBe('NATIVE_UNAVAILABLE');
    expect(useTrackingStore.getState().pendingCommand).toBeNull();
  });

  it('ignores a second command while one is in flight (double tap)', async () => {
    let release: () => void = () => undefined;
    const first = useTrackingStore.getState().runCommand('pause', () => new Promise<null>((r) => (release = () => r(null))));
    const second = await useTrackingStore.getState().runCommand('pause', async () => {
      throw new AppError('UNKNOWN', 'should not run');
    });
    expect(second).toBeNull();
    expect(useTrackingStore.getState().lastError).toBeNull();
    release();
    await first;
  });
});
