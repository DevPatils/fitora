import { useEffect, useState } from 'react';

/**
 * Current wall-clock time as React state (keeps render pure). With `intervalMs`, re-renders
 * on that interval — presentation only, never used to drive tracking.
 */
export function useNow(intervalMs: number | null = null): number {
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    if (intervalMs == null) return;
    const id = setInterval(() => setNow(Date.now()), intervalMs);
    return () => clearInterval(id);
  }, [intervalMs]);
  return now;
}
