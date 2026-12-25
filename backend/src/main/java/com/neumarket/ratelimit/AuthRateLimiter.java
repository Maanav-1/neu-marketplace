package com.neumarket.ratelimit;

import com.neumarket.exception.TooManyRequestsException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.Locale;

/**
 * Slows down password and code guessing, and stops the app being used to flood someone's inbox.
 * Each action is limited per email (many addresses attacking one account) and per IP address
 * (one address attacking many accounts).
 */
@Component
public class AuthRateLimiter {

  private final RateLimitProperties properties;
  private final RequestCounter emails;
  private final RequestCounter addresses;

  public AuthRateLimiter(RateLimitProperties properties) {
    this.properties = properties;
    this.emails = new RequestCounter(Clock.systemUTC(), properties.window(), properties.maxTrackedKeys());
    this.addresses = new RequestCounter(Clock.systemUTC(), properties.window(), properties.maxTrackedKeys());
  }

  /**
   * @throws TooManyRequestsException if this caller or this email has used up its attempts
   */
  public void check(AuthAction action, String email, HttpServletRequest request) {
    RateLimitProperties.Limit limit = properties.limits().get(action);

    // The address goes first, so a blocked caller cannot also use up someone else's email limit
    count(addresses, action + ":" + ClientIp.of(request), limit.perIp());
    count(emails, action + ":" + email.trim().toLowerCase(Locale.ROOT), limit.perEmail());
  }

  /** Forgets every request counted so far. */
  public void reset() {
    emails.clear();
    addresses.clear();
  }

  private void count(RequestCounter counter, String key, int limit) {
    Duration wait = counter.count(key, limit);
    if (!wait.isZero()) {
      throw new TooManyRequestsException(wait.toSeconds() + 1); // Rounded up, so waiting is always enough
    }
  }
}
