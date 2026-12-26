package com.neumarket.security.oauth2;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * One-time codes that stand in for a login token in the address the browser is sent to after
 * Google sign-in. Addresses end up in browser history and logs; a code found there later is
 * useless, because it works once and only for a minute.
 *
 * Kept in memory, which is enough because the app runs as a single instance.
 */
@Component
public class OAuthCodeStore {

  static final Duration LIFETIME = Duration.ofSeconds(60);
  static final int MAX_CODES = 10_000;

  private record IssuedCode(Long userId, Instant expiresAt) {
  }

  private final Clock clock;
  private final SecureRandom random = new SecureRandom();
  // In the order they were issued, which is also the order in which they expire
  private final Map<String, IssuedCode> codes = new LinkedHashMap<>() {
    @Override
    protected boolean removeEldestEntry(Map.Entry<String, IssuedCode> eldest) {
      return size() > MAX_CODES || hasExpired(eldest.getValue());
    }
  };

  public OAuthCodeStore() {
    this(Clock.systemUTC());
  }

  OAuthCodeStore(Clock clock) {
    this.clock = clock;
  }

  public synchronized String issue(Long userId) {
    byte[] bytes = new byte[32];
    random.nextBytes(bytes);
    String code = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    codes.put(code, new IssuedCode(userId, clock.instant().plus(LIFETIME)));
    return code;
  }

  /** Returns the user the code was issued for, or empty if it is unknown, expired or already used. */
  public synchronized Optional<Long> redeem(String code) {
    return Optional.ofNullable(codes.remove(code))
        .filter(issued -> !hasExpired(issued))
        .map(IssuedCode::userId);
  }

  private boolean hasExpired(IssuedCode issued) {
    return !clock.instant().isBefore(issued.expiresAt());
  }
}
