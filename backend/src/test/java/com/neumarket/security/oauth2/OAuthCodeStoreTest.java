package com.neumarket.security.oauth2;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OAuthCodeStoreTest {

  private final Instant start = Instant.parse("2025-01-01T00:00:00Z");
  private final Clock clock = mock(Clock.class);
  private final OAuthCodeStore store = new OAuthCodeStore(clock);

  private void passTime(Duration sinceStart) {
    when(clock.instant()).thenReturn(start.plus(sinceStart));
  }

  @Test
  void aCodeWorksOnce() {
    passTime(Duration.ZERO);
    String code = store.issue(7L);

    assertThat(store.redeem(code)).contains(7L);
    assertThat(store.redeem(code)).isEmpty();
  }

  @Test
  void aCodeExpiresAfterAMinute() {
    passTime(Duration.ZERO);
    String inTime = store.issue(7L);
    String tooLate = store.issue(7L);

    passTime(Duration.ofSeconds(59));
    assertThat(store.redeem(inTime)).contains(7L);
    passTime(Duration.ofSeconds(60));
    assertThat(store.redeem(tooLate)).isEmpty();
  }

  @Test
  void codesAreLongAndDifferent() {
    passTime(Duration.ZERO);

    assertThat(store.issue(7L)).hasSize(43).matches("[A-Za-z0-9_-]+").isNotEqualTo(store.issue(7L));
  }

  @Test
  void theOldestCodeIsForgottenWhenTheStoreIsFull() {
    passTime(Duration.ZERO);
    String oldest = store.issue(1L);
    String second = store.issue(2L);
    for (int i = 0; i < OAuthCodeStore.MAX_CODES - 1; i++) {
      store.issue(3L);
    }

    assertThat(store.redeem(oldest)).isEmpty();
    assertThat(store.redeem(second)).contains(2L);
  }
}
