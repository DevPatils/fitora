// Kept in its own file: after this press flow, expo-router's test store leaks into later
// tests in the same module registry (each test passes in isolation). Jest isolates per file.
import { cleanup, fireEvent, renderRouter, screen } from 'expo-router/testing-library';

import { HistoryScreen } from '@/features/history/HistoryScreen';
import { HomeScreen } from '@/features/home/HomeScreen';
import { ActiveRunScreen } from '@/features/run/ActiveRunScreen';
import { SettingsScreen } from '@/features/settings/SettingsScreen';
import { RunSummaryScreen } from '@/features/summary/RunSummaryScreen';
import { createDemoTrackingService, IDLE_SNAPSHOT } from '@/services/tracking/demoTrackingService';
import { setTrackingServiceForTests, useTrackingStore } from '@/services/tracking/trackingStore';
import { useRunsStore } from '@/state/runsStore';

const routes = {
  index: HomeScreen,
  history: HistoryScreen,
  settings: SettingsScreen,
  run: ActiveRunScreen,
  'activity/[id]': RunSummaryScreen,
};

beforeEach(() => {
  setTrackingServiceForTests(createDemoTrackingService());
  useTrackingStore.setState({ snapshot: IDLE_SNAPSHOT, isDemo: true, lastError: null, pendingCommand: null });
  useRunsStore.setState({ runs: [], status: 'idle', error: null });
});

afterEach(() => {
  cleanup();
});

describe('start flow (demo adapter)', () => {
  it('Start in demo mode explains that native tracking is unavailable instead of faking a run', async () => {
    await renderRouter(routes, { initialUrl: '/' });
    fireEvent.press(await screen.findByRole('button', { name: 'Start run' }));
    expect(await screen.findByText('Tracking needs the Fitora build')).toBeTruthy();
  });

});
