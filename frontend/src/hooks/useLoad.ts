import { useCallback, useEffect, useState } from 'react';
import { getErrorMessage } from '@/lib/errors';

interface Result<T> {
  load: () => Promise<T>;
  attempt: number;
  data?: T;
  error: string;
}

/**
 * Loads the data a page needs, when it opens and again whenever `load` changes, so `load` must be
 * a stable function (defined outside the component, or wrapped in useCallback).
 * `errorMessage` is shown when the server gives no reason of its own.
 */
export function useLoad<T>(load: () => Promise<T>, errorMessage: string) {
  const [attempt, setAttempt] = useState(0);
  const [result, setResult] = useState<Result<T>>();

  useEffect(() => {
    let outdated = false;
    load().then(
      (data) => {
        if (!outdated) setResult({ load, attempt, data, error: '' });
      },
      (err) => {
        if (!outdated) setResult({ load, attempt, error: getErrorMessage(err, errorMessage) });
      },
    );
    return () => {
      outdated = true;
    };
  }, [load, attempt, errorMessage]);

  // The last result only counts if it answers the current request
  const current = result?.load === load && result.attempt === attempt ? result : undefined;

  const reload = useCallback(() => setAttempt((n) => n + 1), []);
  /** Updates the loaded data after a change made on the page, without asking the server again. */
  const setData = (data: T) => setResult({ load, attempt, data, error: '' });

  return { data: current?.data, error: current?.error ?? '', loading: !current, reload, setData };
}
