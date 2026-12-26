package com.neumarket.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.Map;

/**
 * Settings under app.rate-limit in application.yml.
 *
 * @param window         how long requests are counted before starting again from zero
 * @param maxTrackedKeys most emails and addresses remembered at once, which bounds the memory used
 * @param limits         requests allowed per window for each action
 */
@ConfigurationProperties("app.rate-limit")
public record RateLimitProperties(Duration window, int maxTrackedKeys, Map<AuthAction, Limit> limits) {

  /** @param perEmail unused, and left out, for actions that do not involve an email */
  public record Limit(int perEmail, int perIp) {
  }

  public RateLimitProperties {
    for (AuthAction action : AuthAction.values()) {
      if (limits == null || !limits.containsKey(action)) {
        throw new IllegalArgumentException("app.rate-limit.limits has no entry for " + action);
      }
    }
  }
}
