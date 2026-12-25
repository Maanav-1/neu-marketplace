package com.neumarket.ratelimit;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class RequestCounterTest {

  private static final Duration WINDOW = Duration.ofMinutes(15);

  private final TestClock clock = new TestClock();
  private final RequestCounter counter = new RequestCounter(clock, WINDOW, 3);

  @Test
  void allowsUpToTheLimitThenReportsTheWait() {
    assertThat(counter.count("a", 2)).isZero();
    assertThat(counter.count("a", 2)).isZero();

    clock.advance(Duration.ofMinutes(5));
    assertThat(counter.count("a", 2)).isEqualTo(Duration.ofMinutes(10));
  }

  @Test
  void keysAreCountedSeparately() {
    counter.count("a", 1);

    assertThat(counter.count("b", 1)).isZero();
    assertThat(counter.count("a", 1)).isPositive();
  }

  @Test
  void startsAgainWhenTheWindowEnds() {
    counter.count("a", 1);
    assertThat(counter.count("a", 1)).isPositive();

    clock.advance(WINDOW);
    assertThat(counter.count("a", 1)).isZero();
  }

  @Test
  void neverRemembersMoreThanTheMaximumAndForgetsTheLeastRecentlyUsedFirst() {
    counter.count("blocked", 1);
    for (int i = 0; i < 100; i++) {
      counter.count("other-" + i, 1);
      assertThat(counter.count("blocked", 1)).as("a key still being used stays blocked").isPositive();
    }

    assertThat(counter.size()).isEqualTo(3);
    assertThat(counter.count("other-0", 1)).as("an old key was forgotten").isZero();
  }

  private static class TestClock extends Clock {

    private Instant now = Instant.parse("2025-01-01T00:00:00Z");

    void advance(Duration duration) {
      now = now.plus(duration);
    }

    @Override
    public Instant instant() {
      return now;
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }
  }
}
