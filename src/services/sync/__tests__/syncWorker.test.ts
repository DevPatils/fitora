import type { OutboxItem, RunDetail } from '@fitora/tracking';

import { BACKOFF_CAP_MS } from '../backoff';
import type { ActivityUpload } from '../payload';
import { runSyncOnce, type SyncTransport } from '../syncWorker';

const NOW = 1_766_000_000_000;

function runDetail(id: string): RunDetail {
  return {
    run: {
      id,
      status: 'completed',
      startedAtMs: NOW - 3_600_000,
      endedAtMs: NOW - 1_800_000,
      distanceM: 5000,
      movingMs: 1_700_000,
      elapsedMs: 1_800_000,
      averagePaceSecPerKm: 340,
      units: 'metric',
      splitUnitM: 1000,
      algorithmVersion: 2,
      lowQuality: false,
      syncState: 'queued',
    },
    splits: [],
    route: [[51.5, -0.12, 0]],
    coachingEvents: [],
  };
}

const uuid = (n: number) => `00000000-0000-4000-8000-${String(n).padStart(12, '0')}`;

function item(id: number, op: OutboxItem['op'] = 'upsert', attempts = 0): OutboxItem {
  return {
    id,
    entity: 'run',
    entityId: uuid(id),
    op,
    attempts,
    nextAttemptAtMs: NOW,
    lastError: null,
    state: 'pending',
    detail: op === 'upsert' ? runDetail(uuid(id)) : null,
  };
}

function fakeTracking(items: OutboxItem[]) {
  return {
    getPendingSync: jest.fn(async () => items),
    completeSync: jest.fn(async (_id: number) => undefined),
    failSync: jest.fn(async (_id: number, _code: string, _next: number, _park: boolean) => undefined),
  };
}

function fakeTransport(behaviour: (kind: 'upload' | 'delete', id: string) => void = () => undefined) {
  const uploads: ActivityUpload[] = [];
  const deletes: string[] = [];
  const transport: SyncTransport = {
    uploadActivity: jest.fn(async (u: ActivityUpload) => {
      behaviour('upload', u.activity.id);
      uploads.push(u);
    }),
    deleteActivity: jest.fn(async (id: string) => {
      behaviour('delete', id);
      deletes.push(id);
    }),
  };
  return { transport, uploads, deletes };
}

const opts = { now: () => NOW, random: () => 1, includeRoutes: false };

describe('runSyncOnce', () => {
  it('uploads and deletes due items, then acknowledges each', async () => {
    const tracking = fakeTracking([item(1), item(2, 'delete')]);
    const t = fakeTransport();
    const r = await runSyncOnce({ ...opts, tracking, transport: t.transport });
    expect(r).toEqual({ completed: 2, failed: 0, parked: 0, stoppedBy: null });
    expect(t.uploads[0]?.activity.id).toBe(uuid(1));
    expect(t.uploads[0]?.route).toBeNull();
    expect(t.deletes).toEqual([uuid(2)]);
    expect(tracking.completeSync.mock.calls.map((c) => c[0])).toEqual([1, 2]);
  });

  it('on a network error schedules a retry with backoff and stops the batch', async () => {
    const tracking = fakeTracking([item(1, 'upsert', 2), item(2)]);
    const t = fakeTransport(() => {
      throw Object.assign(new TypeError('Network request failed'), { name: 'TypeError' });
    });
    const r = await runSyncOnce({ ...opts, tracking, transport: t.transport });
    expect(r.stoppedBy).toBe('retry');
    expect(tracking.failSync).toHaveBeenCalledTimes(1);
    const [id, code, next, park] = tracking.failSync.mock.calls[0]!;
    expect([id, code, park]).toEqual([1, 'network', false]);
    expect(next).toBe(NOW + 120_000); // 30 s × 2^2, jitter at max
    expect(next - NOW).toBeLessThanOrEqual(BACKOFF_CAP_MS);
    expect(tracking.completeSync).not.toHaveBeenCalled();
  });

  it('parks invalid payloads and continues with the rest', async () => {
    const bad = item(1);
    bad.detail!.run.distanceM = Number.NaN;
    const tracking = fakeTracking([bad, item(2)]);
    const t = fakeTransport();
    const r = await runSyncOnce({ ...opts, tracking, transport: t.transport });
    expect(r).toMatchObject({ completed: 1, parked: 1, stoppedBy: null });
    expect(tracking.failSync.mock.calls[0]).toEqual([1, 'validation', expect.any(Number), true]);
  });

  it('parks after the maximum number of attempts', async () => {
    const tracking = fakeTracking([item(1, 'upsert', 11)]);
    const t = fakeTransport(() => {
      throw { status: 503 };
    });
    const r = await runSyncOnce({ ...opts, tracking, transport: t.transport });
    expect(r.parked).toBe(1);
    expect(tracking.failSync.mock.calls[0]?.[3]).toBe(true);
  });

  it('stops without consuming attempts when the session is not authorised', async () => {
    const tracking = fakeTracking([item(1), item(2)]);
    const t = fakeTransport(() => {
      throw { status: 401, message: 'JWT expired' };
    });
    const r = await runSyncOnce({ ...opts, tracking, transport: t.transport });
    expect(r.stoppedBy).toBe('auth');
    expect(tracking.failSync).not.toHaveBeenCalled();
    expect(tracking.completeSync).not.toHaveBeenCalled();
  });

  it('treats a server-side tombstone as done', async () => {
    const tracking = fakeTracking([item(1)]);
    const t = fakeTransport(() => {
      throw { code: 'P0001', message: 'activity_deleted' };
    });
    const r = await runSyncOnce({ ...opts, tracking, transport: t.transport });
    expect(r.completed).toBe(1);
    expect(tracking.completeSync).toHaveBeenCalledWith(1);
  });

  it('completes an upsert whose run was deleted locally (no detail)', async () => {
    const orphan = { ...item(1), detail: null };
    const tracking = fakeTracking([orphan]);
    const t = fakeTransport();
    await runSyncOnce({ ...opts, tracking, transport: t.transport });
    expect(t.uploads).toHaveLength(0);
    expect(tracking.completeSync).toHaveBeenCalledWith(1);
  });

  it('is single-flight', async () => {
    const tracking = fakeTracking([item(1)]);
    const t = fakeTransport();
    const [a, b] = await Promise.all([
      runSyncOnce({ ...opts, tracking, transport: t.transport }),
      runSyncOnce({ ...opts, tracking, transport: t.transport }),
    ]);
    expect(a).toBe(b);
    expect(tracking.getPendingSync).toHaveBeenCalledTimes(1);
  });
});
