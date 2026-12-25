package com.neumarket.security.oauth2;

import com.neumarket.model.User;
import com.neumarket.security.UserPrincipal;
import com.neumarket.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Runs the real sign-in code with a stand-in for Google's user info endpoint. */
class GoogleSignInTest extends IntegrationTest {

  private static final String EMAIL = "student@example.com";

  private UserPrincipal signIn(String email, Object emailVerified) throws Exception {
    ClientRegistration google = CommonOAuth2Provider.GOOGLE.getBuilder("google")
        .clientId("test").clientSecret("test").build();
    Map<String, Object> profile = new HashMap<>(Map.of(
        "sub", "1234567890", "email", email, "name", "Google Name", "picture", "https://example.com/me.jpg"));
    if (emailVerified != null) {
      profile.put("email_verified", emailVerified);
    }

    RestTemplate restTemplate = new RestTemplate();
    MockRestServiceServer.bindTo(restTemplate).build()
        .expect(requestTo(google.getProviderDetails().getUserInfoEndpoint().getUri()))
        .andRespond(withSuccess(json.writeValueAsString(profile), MediaType.APPLICATION_JSON));

    CustomOAuth2UserService service = new CustomOAuth2UserService(users, passwordEncoder);
    service.setRestOperations(restTemplate);

    OAuth2AccessToken accessToken = new OAuth2AccessToken(
        OAuth2AccessToken.TokenType.BEARER, "test", Instant.now(), Instant.now().plusSeconds(60));
    return (UserPrincipal) service.loadUser(new OAuth2UserRequest(google, accessToken));
  }

  private void expectPasswordLogin(String password, int expectedStatus) throws Exception {
    mvc.perform(withJson(post("/api/auth/login"), Map.of("email", EMAIL, "password", password)))
        .andExpect(status().is(expectedStatus));
  }

  @Test
  void newUserGetsAVerifiedAccountThatNoPasswordOpens() throws Exception {
    signIn("Student@Example.com", true);

    User user = users.findByEmail(EMAIL).orElseThrow();
    assertThat(user.getEmailVerified()).isTrue();
    assertThat(user.getName()).isEqualTo("Google Name");
    assertThat(user.getPasswordHash()).startsWith("$2").isNotEqualTo("OAUTH-USER");
    expectPasswordLogin("OAUTH-USER", 401);
  }

  @Test
  void unverifiedAccountIsTakenAwayFromWhoeverCreatedIt() throws Exception {
    User squatted = userBuilder(EMAIL).emailVerified(false).build();
    squatted.startVerification("111111", LocalDateTime.now().plusMinutes(10));
    squatted.startPasswordReset("222222", LocalDateTime.now().plusMinutes(10));
    users.save(squatted);
    expectPasswordLogin(PASSWORD, 200);

    signIn("Student@Example.com", true);

    User user = reload(squatted);
    assertThat(user.getEmailVerified()).isTrue();
    assertThat(user.getVerificationCode()).isNull();
    assertThat(user.getPasswordResetCode()).isNull();
    assertThat(user.getCredentialsChangedAt()).isNotNull();
    expectPasswordLogin(PASSWORD, 401);
    assertThat(users.count()).isEqualTo(1);
  }

  @Test
  void onlyTheNewTokenWorksAfterATakeover() throws Exception {
    User squatted = unverifiedUser(EMAIL);
    String squatterToken = tokenFor(squatted);
    Thread.sleep(1100); // Token issue times have one-second precision

    UserPrincipal owner = signIn(EMAIL, true);

    mvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + squatterToken))
        .andExpect(status().isUnauthorized());
    mvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenProvider.generateToken(owner)))
        .andExpect(status().isOk());
  }

  @Test
  void verifiedAccountKeepsItsPasswordAndTokens() throws Exception {
    User user = verifiedUser(EMAIL);

    signIn(EMAIL, true);

    assertThat(reload(user).getCredentialsChangedAt()).isNull();
    expectPasswordLogin(PASSWORD, 200);
  }

  @Test
  void emailNotVerifiedByGoogleIsRefused() throws Exception {
    User existing = unverifiedUser(EMAIL);

    assertThatThrownBy(() -> signIn(EMAIL, false)).isInstanceOf(OAuth2AuthenticationException.class);
    assertThatThrownBy(() -> signIn(EMAIL, null)).isInstanceOf(OAuth2AuthenticationException.class);
    assertThatThrownBy(() -> signIn("new@example.com", false)).isInstanceOf(OAuth2AuthenticationException.class);

    assertThat(reload(existing).getEmailVerified()).isFalse();
    assertThat(users.count()).isEqualTo(1);
  }

  @Test
  void blockedAccountStaysBlocked() {
    User blocked = users.save(userBuilder(EMAIL).emailVerified(false).blocked(true).build());

    assertThatThrownBy(() -> signIn(EMAIL, true)).isInstanceOf(LockedException.class);

    assertThat(reload(blocked).getEmailVerified()).isFalse();
  }

  @Test
  void olderAccountStoredWithCapitalsIsFoundAndCorrected() throws Exception {
    User older = verifiedUser("Student@Example.com");

    signIn("Student@Example.com", true);

    assertThat(users.count()).isEqualTo(1);
    assertThat(reload(older).getEmail()).isEqualTo(EMAIL);
  }
}
