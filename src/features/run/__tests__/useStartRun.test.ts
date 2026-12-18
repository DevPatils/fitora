import { act, renderHook } from '@testing-library/react-native';

import type { PermissionOutcome } from '@/services/tracking/permissions';
import { requestRunPermissions } from '@/services/tracking/permissions';
import { createDemoTrackingService, IDLE_SNAPSHOT } from '@/services/tracking/demoTrackingService';
import { setTrackingServiceForTests, useTrackingStore } from '@/services/tracking/trackingStore';

import { useStartRun } from '../useStartRun';

jest.mock('@/services/tracking/permissions', () => ({ requestRunPermissions: jest.fn() }));
const requestMock = requestRunPermissions as jest.MockedFunction<typeof requestRunPermissions>;

beforeEach(() => {
  requestMock.mockReset();
  setTrackingServiceForTests(createDemoTrackingService());
  // Behave like the native build: the permission flow runs instead of the demo explanation.
  useTrackingStore.setState({ snapshot: IDLE_SNAPSHOT, isDemo: false, lastError: null, pendingCommand: null });
});

describe('useStartRun', () => {
  it('ignores a second tap while the first start flow is still asking for permission', async () => {
    let answer: (o: PermissionOutcome) => void = () => {};
    requestMock.mockImplementation(() => new Promise((resolve) => (answer = resolve)));
    const { result } = await renderHook(() => useStartRun());

    let first: Promise<void> = Promise.resolve();
    await act(async () => {
      first = result.current.start();
      await result.current.start(); // double tap: returns immediately
    });
    expect(requestMock).toHaveBeenCalledTimes(1);
    expect(result.current.starting).toBe(true);

    await act(async () => {
      answer({ kind: 'denied' });
      await first;
    });
    expect(result.current.starting).toBe(false);
    expect(result.current.blocker).toEqual({ kind: 'permission_denied' });

    // The guard is released: the runner can try again.
    requestMock.mockResolvedValue({ kind: 'denied' });
    await act(async () => {
      await result.current.start();
    });
    expect(requestMock).toHaveBeenCalledTimes(2);
  });
});
