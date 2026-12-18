import { BACKOFF_BASE_MS, BACKOFF_CAP_MS, backoffDelayMs, classifyError } from '../backoff';

describe('backoffDelayMs', () => {
  it('grows exponentially from 30 s with jitter in [exp/2, exp]', () => {
    expect(backoffDelayMs(0, () => 0)).toBe(BACKOFF_BASE_MS / 2);
    expect(backoffDelayMs(0, () => 1)).toBe(BACKOFF_BASE_MS);
    expect(backoffDelayMs(3, () => 1)).toBe(BACKOFF_BASE_MS * 8);
  });

  it('is capped at 6 hours', () => {
    expect(backoffDelayMs(40, () => 1)).toBe(BACKOFF_CAP_MS);
    expect(backoffDelayMs(1000, () => 0.5)).toBeLessThanOrEqual(BACKOFF_CAP_MS);
  });
});

describe('classifyError', () => {
  it.each([
    [{ name: 'TypeError', message: 'Network request failed' }, 'retry'],
    [{ status: 503 }, 'retry'],
    [{ status: 429 }, 'retry'],
    [{ status: 401 }, 'auth'],
    [{ code: 'PGRST301' }, 'auth'],
    [{ code: '42501', status: 403 }, 'park'],
    [{ code: '23514', status: 400 }, 'park'],
    [{ code: 'VALIDATION' }, 'park'],
    [{ code: 'P0001', message: 'activity_deleted' }, 'gone'],
    [new Error('something odd'), 'retry'],
    [null, 'retry'],
  ])('%j → %s', (err, kind) => {
    expect(classifyError(err).kind).toBe(kind);
  });

  it('never echoes the error message into the stored code', () => {
    expect(classifyError({ status: 400, message: 'lat 51.5 lng -0.1' }).code).toBe('http_400');
  });
});
