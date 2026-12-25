package com.neumarket.security;

import com.neumarket.enums.Role;
import com.neumarket.model.User;
import com.neumarket.support.IntegrationTest;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TokenAuthenticationTest extends IntegrationTest {

  private static final String EMAIL = "student@example.com";

  @Value("${jwt.secret}") private String jwtSecret;

  private User user;
  private String token;

  @BeforeEach
  void logIn() {
    user = verifiedUser(EMAIL);
    token = tokenFor(user);
  }

  private ResultActions getProfile(String token) throws Exception {
    return mvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
  }

  private String tokenIssuedAt(Instant issuedAt, Instant expiresAt) {
    return Jwts.builder()
        .subject(user.getId().toString())
        .issuedAt(Date.from(issuedAt))
        .expiration(Date.from(expiresAt))
        .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8)))
        .compact();
  }

  @Test
  void validTokenIsAccepted() throws Exception {
    getProfile(token).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(EMAIL));
  }

  @Test
  void expiredTokenIsRefused() throws Exception {
    Instant now = Instant.now();
    getProfile(tokenIssuedAt(now.minusSeconds(7200), now.minusSeconds(3600))).andExpect(status().isUnauthorized());
  }

  @Test
  void blockedUserLosesAccessAtOnce() throws Exception {
    user.setBlocked(true);
    users.save(user);

    getProfile(token).andExpect(status().isUnauthorized());
    mvc.perform(get("/api/listings").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andExpect(status().isOk());
  }

  @Test
  void deletedUserLosesAccessAtOnce() throws Exception {
    users.delete(user);

    getProfile(token).andExpect(status().isUnauthorized());
  }

  @Test
  void roleChangesApplyToTokensAlreadyIssued() throws Exception {
    User admin = admin("admin@example.com");
    String adminToken = "Bearer " + tokenFor(admin);
    mvc.perform(get("/api/admin/dashboard").header(HttpHeaders.AUTHORIZATION, adminToken)).andExpect(status().isOk());

    admin.setRole(Role.USER);
    users.save(admin);

    mvc.perform(get("/api/admin/dashboard").header(HttpHeaders.AUTHORIZATION, adminToken))
        .andExpect(status().isForbidden());
  }

  @Test
  void tokensIssuedBeforeACredentialsChangeAreRefused() throws Exception {
    Instant now = Instant.now();
    String oldToken = tokenIssuedAt(now.minusSeconds(60), now.plusSeconds(3600));
    getProfile(oldToken).andExpect(status().isOk());

    user.revokeIssuedTokens();
    users.save(user);

    getProfile(oldToken).andExpect(status().isUnauthorized());
    getProfile(tokenFor(user)).andExpect(status().isOk());
  }

  @Test
  void aTokenIssuedInTheSameSecondAsTheChangeIsAccepted() {
    LocalDateTime changedAt = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
    UserPrincipal principal = UserPrincipal.builder().credentialsChangedAt(changedAt).build();
    Instant sameSecond = changedAt.atZone(ZoneId.systemDefault()).toInstant();

    assertThat(principal.hasRevokedTokenIssuedAt(sameSecond)).isFalse();
    assertThat(principal.hasRevokedTokenIssuedAt(sameSecond.minusSeconds(1))).isTrue();
  }

  @Test
  void resettingThePasswordRevokesOlderTokens() throws Exception {
    Instant now = Instant.now();
    String oldToken = tokenIssuedAt(now.minusSeconds(60), now.plusSeconds(3600));
    user.startPasswordReset("123456", LocalDateTime.now().plusMinutes(5));
    users.save(user);

    mvc.perform(withJson(post("/api/auth/reset-password"),
        Map.of("email", EMAIL, "code", "123456", "newPassword", "another-password"))).andExpect(status().isOk());

    getProfile(oldToken).andExpect(status().isUnauthorized());
  }

  @Test
  void changingThePasswordKeepsTheCurrentToken() throws Exception {
    Instant now = Instant.now();
    String oldToken = tokenIssuedAt(now.minusSeconds(60), now.plusSeconds(3600));

    mvc.perform(withJson(post("/api/auth/change-password").header(HttpHeaders.AUTHORIZATION, "Bearer " + oldToken),
        Map.of("currentPassword", PASSWORD, "newPassword", "another-password"))).andExpect(status().isOk());

    getProfile(oldToken).andExpect(status().isOk());
  }

  @Test
  void signingUpAgainRevokesTokensFromAnEarlierUnverifiedSignup() throws Exception {
    user.setEmailVerified(false);
    users.save(user);
    Instant now = Instant.now();
    String squatterToken = tokenIssuedAt(now.minusSeconds(60), now.plusSeconds(3600));

    mvc.perform(withJson(post("/api/auth/signup"),
        Map.of("email", EMAIL, "password", "the-real-owner", "name", "Real Owner"))).andExpect(status().isCreated());

    getProfile(squatterToken).andExpect(status().isUnauthorized());
  }
}
