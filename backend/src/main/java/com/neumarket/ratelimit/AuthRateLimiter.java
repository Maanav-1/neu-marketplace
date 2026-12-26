package com.neumarket.ratelimit;

import com.neumarket.exception.TooManyRequestsException;
import com.neumarket.model.User;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;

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
    // The address goes first, so a blocked caller cannot also use up someone else's email limit
    check(action, request);
    count(emails, action + ":" + User.normalizeEmail(email), properties.limits().get(action).perEmail());
  }

  /**
   * For actions that do not involve an email.
   *
   * @throws TooManyRequestsException if this caller has used up its attempts
   */
  public void check(AuthAction action, HttpServletRequest request) {
    count(addresses, action + ":" + ClientIp.of(request), properties.limits().get(action).perIp());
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
