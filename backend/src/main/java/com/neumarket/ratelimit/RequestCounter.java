package com.neumarket.ratelimit;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Counts requests per key in fixed time windows. Kept in memory, which is enough because the app
 * runs as a single instance. When full, the key that was used longest ago is forgotten.
 */
class RequestCounter {

  private record Window(Instant endsAt, int count) {
  }

  private final Clock clock;
  private final Duration windowLength;
  private final Map<String, Window> windows;

  RequestCounter(Clock clock, Duration windowLength, int maxKeys) {
    this.clock = clock;
    this.windowLength = windowLength;
    this.windows = new LinkedHashMap<>(16, 0.75f, true) { // true = ordered by last use
      @Override
      protected boolean removeEldestEntry(Map.Entry<String, Window> eldest) {
        return size() > maxKeys;
      }
    };
  }

  /**
   * Counts one request for the key.
   *
   * @return zero if it is within the limit, otherwise how long until the key may try again
   */
  synchronized Duration count(String key, int limit) {
    Instant now = clock.instant();
    Window window = windows.get(key);

    if (window == null || !now.isBefore(window.endsAt())) {
      window = new Window(now.plus(windowLength), 0);
    }
    if (window.count() >= limit) {
      return Duration.between(now, window.endsAt());
    }
    windows.put(key, new Window(window.endsAt(), window.count() + 1));
    return Duration.ZERO;
  }

  synchronized void clear() {
    windows.clear();
  }

  synchronized int size() {
    return windows.size();
  }
}
