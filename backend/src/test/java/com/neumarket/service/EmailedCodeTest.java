package com.neumarket.service;

import com.neumarket.dto.request.VerifyEmailRequest;
import com.neumarket.exception.BadRequestException;
import com.neumarket.model.User;
import com.neumarket.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class EmailedCodeTest extends IntegrationTest {

  private static final String EMAIL = "student@example.com";
  private static final String CODE = "123456";
  private static final String WRONG_CODE = "999999";
  private static final String NEW_PASSWORD = "brand-new-password";

  @Autowired private AuthService authService;

  private User userWithVerificationCode(LocalDateTime expiry) {
    User user = userBuilder(EMAIL).emailVerified(false).build();
    user.startVerification(CODE, expiry);
    return users.save(user);
  }

  private User userWithResetCode(LocalDateTime expiry) {
    User user = userBuilder(EMAIL).build();
    user.startPasswordReset(CODE, expiry);
    return users.save(user);
  }

  private static LocalDateTime inTenMinutes() {
    return LocalDateTime.now().plusMinutes(10);
  }

  private ResultActions verifyEmail(String code) throws Exception {
    return mvc.perform(withJson(post("/api/auth/verify"), Map.of("email", EMAIL, "code", code)));
  }

  private ResultActions resetPassword(String email, String code) throws Exception {
    return mvc.perform(withJson(post("/api/auth/reset-password"),
        Map.of("email", email, "code", code, "newPassword", NEW_PASSWORD)));
  }

  private ResultActions login(String password) throws Exception {
    return mvc.perform(withJson(post("/api/auth/login"), Map.of("email", EMAIL, "password", password)));
  }

  private ResultActions getProfile(String token) throws Exception {
    return mvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
  }

  private String forgotPassword(String email) throws Exception {
    return mvc.perform(withJson(post("/api/auth/forgot-password"), Map.of("email", email)))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
  }

  private String resendCode(String email) throws Exception {
    return mvc.perform(post("/api/auth/resend-code").param("email", email))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
  }

  // ==================== VERIFICATION ====================

  @Test
  void signupThenVerifyLogsTheUserIn() throws Exception {
    mvc.perform(withJson(post("/api/auth/signup"),
        Map.of("email", "Student@Example.com", "password", PASSWORD, "name", "Student"))).andExpect(status().isCreated());

    verifyEmail(users.findByEmail(EMAIL).orElseThrow().getVerificationCode())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.user.emailVerified").value(true));
  }

  @Test
  void aPasswordSentWithTheCodeReplacesTheOneFromSignup() throws Exception {
    User user = userWithVerificationCode(inTenMinutes()); // Signed up by someone else, with PASSWORD
    String strangersToken = tokenFor(user);
    Thread.sleep(1100); // Token issue times have one-second precision

    String body = mvc.perform(withJson(post("/api/auth/verify"),
            Map.of("email", EMAIL, "code", CODE, "password", NEW_PASSWORD)))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

    login(PASSWORD).andExpect(status().isUnauthorized());
    login(NEW_PASSWORD).andExpect(status().isOk());
    getProfile(strangersToken).andExpect(status().isUnauthorized());
    getProfile(json.readTree(body).get("token").asText()).andExpect(status().isOk());
  }

  @Test
  void withoutAPasswordTheOneFromSignupIsKept() throws Exception {
    User user = userWithVerificationCode(inTenMinutes());

    verifyEmail(CODE).andExpect(status().isOk());

    login(PASSWORD).andExpect(status().isOk());
    assertThat(reload(user).getCredentialsChangedAt()).isNull();
  }

  @Test
  void aWrongCodeOrAWeakPasswordChangesNothing() throws Exception {
    User user = userWithVerificationCode(inTenMinutes());

    mvc.perform(withJson(post("/api/auth/verify"),
        Map.of("email", EMAIL, "code", WRONG_CODE, "password", NEW_PASSWORD))).andExpect(status().isBadRequest());
    mvc.perform(withJson(post("/api/auth/verify"), Map.of("email", EMAIL, "code", CODE, "password", "short")))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors.password").value("Password must be at least 8 characters"));

    assertThat(reload(user).getEmailVerified()).isFalse();
    login(PASSWORD).andExpect(status().isOk());
  }

  @Test
  void fourWrongVerificationGuessesStillAllowTheRightOne() throws Exception {
    User user = userWithVerificationCode(inTenMinutes());

    for (int i = 0; i < 4; i++) {
      verifyEmail(WRONG_CODE).andExpect(status().isBadRequest());
    }
    assertThat(reload(user).getVerificationAttempts()).isEqualTo(4);

    verifyEmail(CODE).andExpect(status().isOk());
  }

  @Test
  void fiveWrongVerificationGuessesInvalidateTheCode() throws Exception {
    User user = userWithVerificationCode(inTenMinutes());

    for (int i = 0; i < 5; i++) {
      verifyEmail(WRONG_CODE).andExpect(status().isBadRequest());
    }
    verifyEmail(CODE).andExpect(status().isBadRequest());
    assertThat(reload(user).getEmailVerified()).isFalse();

    resendCode(EMAIL);
    verifyEmail(reload(user).getVerificationCode()).andExpect(status().isOk());
  }

  @Test
  void guessesMadeInParallelAreAllCounted() {
    User user = userWithVerificationCode(inTenMinutes());

    IntStream.range(0, 4).parallel().forEach(i ->
        assertThatThrownBy(() -> authService.verifyEmail(new VerifyEmailRequest(EMAIL, WRONG_CODE, null)))
            .isInstanceOf(BadRequestException.class));

    assertThat(reload(user).getVerificationAttempts()).isEqualTo(4);
  }

  @Test
  void expiredVerificationCodeIsRejected() throws Exception {
    userWithVerificationCode(LocalDateTime.now().minusMinutes(1));

    verifyEmail(CODE).andExpect(status().isBadRequest());
  }

  @Test
  void accountWithoutACodeIsRejectedCleanly() throws Exception {
    unverifiedUser(EMAIL);

    verifyEmail(CODE).andExpect(status().isBadRequest());
    resetPassword(EMAIL, CODE).andExpect(status().isBadRequest());
  }

  // ==================== PASSWORD RESET ====================

  @Test
  void resetCodeChangesThePasswordOnlyOnce() throws Exception {
    User user = userWithResetCode(inTenMinutes());

    resetPassword(EMAIL, CODE).andExpect(status().isOk());
    assertThat(passwordEncoder.matches(NEW_PASSWORD, reload(user).getPasswordHash())).isTrue();

    resetPassword(EMAIL, CODE).andExpect(status().isBadRequest());
  }

  @Test
  void fiveWrongResetGuessesInvalidateTheCode() throws Exception {
    User user = userWithResetCode(inTenMinutes());

    for (int i = 0; i < 5; i++) {
      resetPassword(EMAIL, WRONG_CODE).andExpect(status().isBadRequest());
    }
    resetPassword(EMAIL, CODE).andExpect(status().isBadRequest());
    assertThat(passwordEncoder.matches(PASSWORD, reload(user).getPasswordHash())).isTrue();

    forgotPassword(EMAIL);
    resetPassword(EMAIL, reload(user).getPasswordResetCode()).andExpect(status().isOk());
  }

  @Test
  void expiredResetCodeIsRejected() throws Exception {
    userWithResetCode(LocalDateTime.now().minusMinutes(1));

    resetPassword(EMAIL, CODE).andExpect(status().isBadRequest());
  }

  // ==================== ACCOUNT DISCOVERY ====================

  @Test
  void askingForACodeDoesNotRevealWhoHasAnAccount() throws Exception {
    unverifiedUser("unverified@example.com");
    verifiedUser("verified@example.com");

    assertThat(forgotPassword("nobody@example.com")).isEqualTo(forgotPassword("verified@example.com"));
    assertThat(resendCode("nobody@example.com"))
        .isEqualTo(resendCode("unverified@example.com"))
        .isEqualTo(resendCode("verified@example.com"));
  }

  @Test
  void noEmailIsSentToAnUnknownAddress() throws Exception {
    forgotPassword("nobody@example.com");
    resendCode("nobody@example.com");

    verify(mailSender, after(200).never()).send(argThat((SimpleMailMessage message) ->
        message != null && List.of(message.getTo()).contains("nobody@example.com")));
  }

  @Test
  void resettingAnUnknownAccountLooksLikeAWrongCode() throws Exception {
    userWithResetCode(inTenMinutes());

    String unknown = resetPassword("nobody@example.com", WRONG_CODE)
        .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();
    String known = resetPassword(EMAIL, WRONG_CODE)
        .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();

    assertThat(json.readTree(unknown).get("message")).isEqualTo(json.readTree(known).get("message"));
  }
}
