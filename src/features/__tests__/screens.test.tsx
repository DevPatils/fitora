import { cleanup, renderRouter, screen, waitFor } from 'expo-router/testing-library';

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

describe('screens (demo adapter)', () => {
  it('Home shows the demo marker, start action and last run', async () => {
    await renderRouter(routes, { initialUrl: '/' });
    expect(await screen.findByLabelText(/Demo data/)).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Start run' })).toBeTruthy();
    expect(await screen.findByText('View summary →')).toBeTruthy();
  });

  it('History lists runs newest first', async () => {
    await renderRouter(routes, { initialUrl: '/history' });
    await waitFor(() => expect(screen.getAllByText(/km/).length).toBeGreaterThan(3));
    expect(screen.getByText('Yesterday')).toBeTruthy();
  });

  it('Active Run with no session offers a way back instead of controls', async () => {
    await renderRouter(routes, { initialUrl: '/run' });
    expect(await screen.findByText('No run is recording.')).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Pause' })).toBeNull();
  });

  it('Active Run while running shows Pause and the weak-GPS notice when degraded', async () => {
    useTrackingStore.setState({ snapshot: { ...IDLE_SNAPSHOT, state: 'tracking_degraded', runId: 'r1', gpsQuality: 'poor', distanceM: 2345, updatedAtMs: Date.now() } });
    await renderRouter(routes, { initialUrl: '/run' });
    expect(await screen.findByRole('button', { name: 'Pause' })).toBeTruthy();
    expect(screen.getByText('GPS is weak here')).toBeTruthy();
    expect(screen.getByText('2.35')).toBeTruthy();
  });

  it('Run Summary shows splits, honest GPS note and storage state', async () => {
    await renderRouter(routes, { initialUrl: '/activity/demo-3' });
    expect(await screen.findByText('GPS was weak for part of this run')).toBeTruthy();
    expect(screen.getByText('Splits')).toBeTruthy();
    expect(screen.getByText(/does not measure heart rate/)).toBeTruthy();
  });

  it('Run Summary handles a missing run', async () => {
    await renderRouter(routes, { initialUrl: '/activity/nope' });
    expect(await screen.findByText('Run not found')).toBeTruthy();
  });

  it('Settings says backup is not set up when no Supabase config exists', async () => {
    await renderRouter(routes, { initialUrl: '/settings' });
    expect(await screen.findByText(/Backup is not set up in this build/)).toBeTruthy();
    expect(screen.getByRole('radio', { name: 'Kilometres' })).toBeTruthy();
  });
});
