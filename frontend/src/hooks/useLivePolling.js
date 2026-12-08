import { useEffect, useRef } from 'react';

export function useLivePolling(callback, intervalMs = 2000, enabled = true) {
  const savedCb = useRef(callback);
  const inFlightRef = useRef(false);

  useEffect(() => {
    savedCb.current = callback;
  }, [callback]);

  useEffect(() => {
    if (!enabled) return;
    const tick = async () => {
      if (typeof document !== 'undefined' && document.hidden) return;
      if (inFlightRef.current) return;
      inFlightRef.current = true;
      try {
        await savedCb.current?.();
      } finally {
        inFlightRef.current = false;
      }
    };
    const id = setInterval(tick, intervalMs);
    return () => clearInterval(id);
  }, [intervalMs, enabled]);
}
