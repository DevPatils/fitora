/**
 * Outbox retry policy (ADR-010, .claude/rules/supabase-sync.md): exponential backoff from 30 s,
 * capped at 6 h, with "full jitter" so many devices do not retry in lockstep.
 */
export const BACKOFF_BASE_MS = 30_000;
export const BACKOFF_CAP_MS = 6 * 60 * 60 * 1000;
/** After this many failures an item is parked and shown as "needs attention". */
export const MAX_ATTEMPTS = 12;

export function backoffDelayMs(attempts: number, random: () => number = Math.random): number {
  const exp = Math.min(BACKOFF_CAP_MS, BACKOFF_BASE_MS * 2 ** Math.max(0, attempts));
  // full jitter in [exp/2, exp] keeps a floor so retries never hammer immediately
  return Math.round(exp / 2 + random() * (exp / 2));
}

export type FailureKind =
  /** Transient: offline, timeout, 5xx, 429. Retry with backoff; stop this batch. */
  | 'retry'
  /** The request itself is wrong (validation, 4xx): retrying cannot help. Park it. */
  | 'park'
  /** Session missing/expired: stop syncing until the runner signs in again. */
  | 'auth'
  /** The server says the activity was deleted: the local intent is moot. Complete it. */
  | 'gone';

export interface SyncFailure {
  kind: FailureKind;
  code: string;
}

interface ErrorLike {
  code?: unknown;
  status?: unknown;
  message?: unknown;
  name?: unknown;
}

/** Maps PostgREST/Supabase/fetch errors to a retry decision without leaking payloads. */
export function classifyError(err: unknown): SyncFailure {
  const e = (typeof err === 'object' && err !== null ? err : {}) as ErrorLike;
  const code = typeof e.code === 'string' ? e.code : '';
  const status = typeof e.status === 'number' ? e.status : 0;
  const message = typeof e.message === 'string' ? e.message : '';

  if (message.includes('activity_deleted')) return { kind: 'gone', code: 'activity_deleted' };
  if (status === 401 || code === 'PGRST301' || code === '28000' || message.includes('JWT')) {
    return { kind: 'auth', code: code || `http_${status || 401}` };
  }
  if (status === 429 || status >= 500 || status === 408) return { kind: 'retry', code: `http_${status}` };
  if (e.name === 'TypeError' || e.name === 'AbortError' || message.includes('Network request failed')) {
    return { kind: 'retry', code: 'network' };
  }
  if (code === 'VALIDATION') return { kind: 'park', code: 'validation' };
  if (code === '42501') return { kind: 'park', code: 'rls_denied' };
  if (code.startsWith('22') || code.startsWith('23')) return { kind: 'park', code: `pg_${code}` };
  if (status >= 400 && status < 500) return { kind: 'park', code: `http_${status}` };
  return { kind: 'retry', code: 'unknown' };
}
