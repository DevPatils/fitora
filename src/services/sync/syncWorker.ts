import type { OutboxItem } from '@fitora/tracking';

import { createLogger } from '@/lib/logger';
import type { TrackingService } from '@/services/tracking/trackingService';

import { backoffDelayMs, classifyError, MAX_ATTEMPTS } from './backoff';
import { buildActivityUpload, type ActivityUpload } from './payload';

const log = createLogger('sync');

/** Network boundary. The Supabase implementation lives behind this so the worker is testable. */
export interface SyncTransport {
  /** Must be idempotent: insert-or-ignore keyed by the device UUID. */
  uploadActivity(upload: ActivityUpload): Promise<void>;
  /** Must be idempotent: deleting an absent activity succeeds and leaves a tombstone. */
  deleteActivity(activityId: string): Promise<void>;
}

export interface SyncRunOptions {
  tracking: Pick<TrackingService, 'getPendingSync' | 'completeSync' | 'failSync'>;
  transport: SyncTransport;
  includeRoutes: boolean;
  now?: () => number;
  random?: () => number;
  batchSize?: number;
}

export interface SyncRunResult {
  completed: number;
  failed: number;
  parked: number;
  /** Why the batch ended early, if it did. */
  stoppedBy: 'auth' | 'retry' | null;
}

let inFlight: Promise<SyncRunResult> | null = null;

/**
 * Drains due outbox items once. Never called from the tracking path: it runs on app foreground,
 * after a run is saved, or on connectivity regained — and only when the runner is signed in
 * with backup enabled. Single-flight: concurrent calls share one run.
 */
export function runSyncOnce(options: SyncRunOptions): Promise<SyncRunResult> {
  if (!inFlight) {
    inFlight = drain(options).finally(() => {
      inFlight = null;
    });
  }
  return inFlight;
}

async function drain(o: SyncRunOptions): Promise<SyncRunResult> {
  const now = o.now ?? Date.now;
  const result: SyncRunResult = { completed: 0, failed: 0, parked: 0, stoppedBy: null };
  const items = await o.tracking.getPendingSync(o.batchSize ?? 10, now());

  for (const item of items) {
    try {
      await processItem(item, o);
      await o.tracking.completeSync(item.id);
      result.completed += 1;
    } catch (err) {
      const failure = classifyError(err);
      if (failure.kind === 'gone') {
        await o.tracking.completeSync(item.id);
        result.completed += 1;
        continue;
      }
      if (failure.kind === 'auth') {
        // Do not burn attempts on a signed-out session; leave the item due.
        result.stoppedBy = 'auth';
        break;
      }
      const park = failure.kind === 'park' || item.attempts + 1 >= MAX_ATTEMPTS;
      const next = now() + backoffDelayMs(item.attempts, o.random);
      await o.tracking.failSync(item.id, failure.code, next, park);
      log.warn('sync item failed', { op: item.op, code: failure.code, attempts: item.attempts + 1, park });
      if (park) result.parked += 1;
      else result.failed += 1;
      if (failure.kind === 'retry') {
        // Likely offline or server trouble: stop the batch, the rest keep their schedule.
        result.stoppedBy = 'retry';
        break;
      }
    }
  }
  return result;
}

async function processItem(item: OutboxItem, o: SyncRunOptions): Promise<void> {
  if (item.entity !== 'run') throw Object.assign(new Error('unknown entity'), { code: 'VALIDATION' });
  if (item.op === 'delete') {
    await o.transport.deleteActivity(item.entityId);
    return;
  }
  if (!item.detail) {
    // The run was deleted locally after this upsert was queued; nothing to send.
    throw new Error('activity_deleted');
  }
  const upload = buildActivityUpload(item.detail, o.includeRoutes);
  await o.transport.uploadActivity(upload);
}
