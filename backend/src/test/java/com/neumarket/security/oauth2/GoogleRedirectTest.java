package com.neumarket.security.oauth2;

import com.neumarket.model.User;
import com.neumarket.security.UserPrincipal;
import com.neumarket.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** What the browser is told after Google sign-in, and the exchange that completes it. */
class GoogleRedirectTest extends IntegrationTest {

  @Autowired private OAuth2AuthenticationSuccessHandler successHandler;
  @Autowired private OAuth2AuthenticationFailureHandler failureHandler;
  @Value("${app.oauth2.authorized-redirect-uri}") private String callback;

  private String codeFor(User user) throws Exception {
    MockHttpServletResponse response = new MockHttpServletResponse();
    successHandler.onAuthenticationSuccess(new MockHttpServletRequest(), response,
        new TestingAuthenticationToken(UserPrincipal.create(user), null));

    assertThat(response.getRedirectedUrl()).startsWith(callback + "?code=").doesNotContain("token");
    return UriComponentsBuilder.fromUriString(response.getRedirectedUrl()).build().getQueryParams().getFirst("code");
  }

  private ResultActions exchange(String code) throws Exception {
    return mvc.perform(withJson(post("/api/auth/oauth/exchange"), Map.of("code", code)));
  }

  private String redirectAfter(AuthenticationException failure) throws Exception {
    MockHttpServletResponse response = new MockHttpServletResponse();
    failureHandler.onAuthenticationFailure(new MockHttpServletRequest(), response, failure);
    return response.getRedirectedUrl();
  }

  @Test
  void theCodeIsExchangedOnceForAWorkingToken() throws Exception {
    User user = verifiedUser("student@example.com");
    String code = codeFor(user);

    String body = exchange(code).andExpect(status().isOk())
        .andExpect(jsonPath("$.tokenType").value("Bearer"))
        .andExpect(jsonPath("$.user.email").value("student@example.com"))
        .andReturn().getResponse().getContentAsString();
    mvc.perform(get("/api/users/me")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + json.readTree(body).get("token").asText()))
        .andExpect(status().isOk());

    exchange(code).andExpect(status().isBadRequest());
  }

  @Test
  void unknownAndMissingCodesAreBadRequests() throws Exception {
    exchange("made-up").andExpect(status().isBadRequest());
    exchange("").andExpect(status().isBadRequest());
  }

  @Test
  void someoneBlockedAfterSigningInGetsNoToken() throws Exception {
    User user = verifiedUser("student@example.com");
    String code = codeFor(user);
    user.setBlocked(true);
    users.save(user);

    exchange(code).andExpect(status().isForbidden()).andExpect(jsonPath("$.token").doesNotExist());
  }

  @Test
  void failuresAreExplainedWithoutDetails() throws Exception {
    assertThat(redirectAfter(new LockedException("blocked: sold fake tickets"))).isEqualTo(callback + "?error=blocked");
    assertThat(redirectAfter(new OAuth2AuthenticationException(new OAuth2Error(CustomOAuth2UserService.EMAIL_NOT_VERIFIED))))
        .isEqualTo(callback + "?error=email_not_verified");
    assertThat(redirectAfter(new OAuth2AuthenticationException(new OAuth2Error("access_denied", "secret detail", null))))
        .isEqualTo(callback + "?error=failed");
  }

  /** Goes through the real security filters: Google's answer does not belong to any sign-in started here. */
  @Test
  void anUnexpectedAnswerFromGoogleReturnsToTheFrontend() throws Exception {
    mvc.perform(get("/login/oauth2/code/google?code=abc&state=xyz")).andExpect(redirectedUrl(callback + "?error=failed"));
  }
}
