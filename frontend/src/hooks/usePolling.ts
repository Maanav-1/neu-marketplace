import { useCallback, useEffect, useRef } from 'react';

/**
 * Calls `poll` right away and then every `intervalMs`. Pauses while the tab is hidden, catches up
 * as soon as it is visible again, and never starts a poll while the previous one is still running.
 * Returns a function that polls immediately.
 */
export function usePolling(poll: () => Promise<void>, intervalMs: number) {
  const running = useRef(false);

  const pollNow = useCallback(async () => {
    if (running.current || document.hidden) return;
    running.current = true;
    try {
      await poll();
    } finally {
      running.current = false;
    }
  }, [poll]);

  useEffect(() => {
    pollNow();
    const timer = setInterval(pollNow, intervalMs);
    document.addEventListener('visibilitychange', pollNow);
    return () => {
      clearInterval(timer);
      document.removeEventListener('visibilitychange', pollNow);
    };
  }, [pollNow, intervalMs]);

  return pollNow;
}
