import { useEffect, useRef } from 'react';

/**
 * Reusable interval polling hook that avoids stale closures and cleans up cleanly.
 */
export function useLivePolling(callback, intervalMs = 2000, enabled = true) {
  const savedCb = useRef(callback);

  useEffect(() => {
    savedCb.current = callback;
  }, [callback]);

  useEffect(() => {
    if (!enabled) return undefined;
    const id = setInterval(() => {
      savedCb.current();
    }, intervalMs);
    return () => clearInterval(id);
  }, [intervalMs, enabled]);
}
