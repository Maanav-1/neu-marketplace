package com.neumarket.ratelimit;

import com.neumarket.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthRateLimitTest extends IntegrationTest {

  private static final Map<AuthAction, String> PATHS_WITH_AN_EMAIL = Map.of(
      AuthAction.LOGIN, "/api/auth/login",
      AuthAction.SIGNUP, "/api/auth/signup",
      AuthAction.VERIFY, "/api/auth/verify",
      AuthAction.RESEND_CODE, "/api/auth/resend-code",
      AuthAction.FORGOT_PASSWORD, "/api/auth/forgot-password",
      AuthAction.RESET_PASSWORD, "/api/auth/reset-password");

  @Autowired private RateLimitProperties properties;
  @Autowired private TestRestTemplate http;

  private static Map<String, String> bodyFor(String email) {
    return new HashMap<>(Map.of("email", email, "password", "some-password", "name", "Student",
        "code", "999999", "newPassword", "another-password"));
  }

  private MockHttpServletRequestBuilder request(AuthAction action, String email) throws Exception {
    return action == AuthAction.RESEND_CODE
        ? post(PATHS_WITH_AN_EMAIL.get(action)).param("email", email)
        : withJson(post(PATHS_WITH_AN_EMAIL.get(action)), bodyFor(email));
  }

  @Test
  void everyEndpointThatTakesAnEmailIsLimitedPerEmail() throws Exception {
    for (AuthAction action : PATHS_WITH_AN_EMAIL.keySet()) {
      String email = action.name().toLowerCase() + "@example.com";

      for (int i = 0; i < properties.limits().get(action).perEmail(); i++) {
        int status = mvc.perform(request(action, email)).andReturn().getResponse().getStatus();
        assertThat(status).as("%s attempt %d", action, i + 1).isNotEqualTo(429);
      }

      mvc.perform(request(action, email.toUpperCase()))
          .andExpect(status().isTooManyRequests())
          .andExpect(header().string(HttpHeaders.RETRY_AFTER, matchesPattern("[1-9]\\d*")))
          .andExpect(jsonPath("$.status").value(429))
          .andExpect(jsonPath("$.message").value("Too many attempts. Please try again later."));

      mvc.perform(request(action, "someone-else@example.com"))
          .andExpect(result -> assertThat(result.getResponse().getStatus()).isNotEqualTo(429));
    }
  }

  @Test
  void theCorrectPasswordIsAlsoRefusedOnceTheLimitIsReached() throws Exception {
    verifiedUser("student@example.com");
    for (int i = 0; i < properties.limits().get(AuthAction.LOGIN).perEmail(); i++) {
      mvc.perform(request(AuthAction.LOGIN, "student@example.com")).andExpect(status().isUnauthorized());
    }

    mvc.perform(withJson(post("/api/auth/login"), Map.of("email", "student@example.com", "password", PASSWORD)))
        .andExpect(status().isTooManyRequests());
  }

  @Test
  void googleCodeExchangeIsLimitedPerAddress() throws Exception {
    for (int i = 0; i < properties.limits().get(AuthAction.OAUTH_EXCHANGE).perIp(); i++) {
      mvc.perform(withJson(post("/api/auth/oauth/exchange"), Map.of("code", "guess"))).andExpect(status().isBadRequest());
    }

    mvc.perform(withJson(post("/api/auth/oauth/exchange"), Map.of("code", "guess")))
        .andExpect(status().isTooManyRequests());
  }

  /**
   * Uses the real embedded server, so Tomcat handles X-Forwarded-For the way it does on Azure. The
   * caller forges a different address every time, but the last entry is the one the platform added.
   */
  @Test
  void forgingForwardedAddressesDoesNotAvoidTheIpLimit() {
    int limit = properties.limits().get(AuthAction.FORGOT_PASSWORD).perIp();

    for (int i = 0; i < limit; i++) {
      assertThat(forgotPasswordFrom("10.9.8." + i + ", 9.9.9." + i + ", 203.0.113.9:" + (50000 + i), i).value())
          .isEqualTo(200);
    }
    assertThat(forgotPasswordFrom("8.8.8.8, 203.0.113.9:60000", limit).value()).isEqualTo(429);
    assertThat(forgotPasswordFrom("203.0.113.10:60000", limit).value()).as("another caller").isEqualTo(200);
  }

  private HttpStatusCode forgotPasswordFrom(String forwardedFor, int emailNumber) {
    HttpHeaders headers = new HttpHeaders();
    headers.set("X-Forwarded-For", forwardedFor);
    Map<String, String> body = Map.of("email", "person" + emailNumber + "@example.com");
    return http.postForEntity("/api/auth/forgot-password", new HttpEntity<>(body, headers), String.class)
        .getStatusCode();
  }
}
