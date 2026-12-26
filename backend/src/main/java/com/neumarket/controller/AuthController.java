package com.neumarket.controller;

import com.neumarket.dto.request.*;
import com.neumarket.dto.response.ApiResponse;
import com.neumarket.dto.response.AuthResponse;
import com.neumarket.ratelimit.AuthAction;
import com.neumarket.ratelimit.AuthRateLimiter;
import com.neumarket.security.CurrentUser;
import com.neumarket.security.UserPrincipal;
import com.neumarket.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

  private final AuthService authService;
  private final AuthRateLimiter rateLimiter;

  /**
   * Register a new user with NEU email
   * POST /api/auth/signup
   */
  @PostMapping("/signup")
  public ResponseEntity<ApiResponse> signup(
      @Valid @RequestBody SignupRequest request,
      HttpServletRequest http) {
    rateLimiter.check(AuthAction.SIGNUP, request.getEmail(), http);
    authService.signup(request);
    return ResponseEntity
        .status(HttpStatus.CREATED)
        .body(ApiResponse.success("Verification code sent to your email. Please check your inbox."));
  }

  /**
   * Verify email with 6-digit code, and optionally set the password
   * POST /api/auth/verify
   */
  @PostMapping("/verify")
  public ResponseEntity<AuthResponse> verifyEmail(
      @Valid @RequestBody VerifyEmailRequest request,
      HttpServletRequest http) {
    rateLimiter.check(AuthAction.VERIFY, request.getEmail(), http);
    AuthResponse response = authService.verifyEmail(request);
    return ResponseEntity.ok(response);
  }

  /**
   * Login with email and password
   * POST /api/auth/login
   */
  @PostMapping("/login")
  public ResponseEntity<AuthResponse> login(
      @Valid @RequestBody LoginRequest request,
      HttpServletRequest http) {
    rateLimiter.check(AuthAction.LOGIN, request.getEmail(), http);
    AuthResponse response = authService.login(request);
    return ResponseEntity.ok(response);
  }

  /**
   * Finish a Google sign-in: exchange the one-time code from the redirect for a token
   * POST /api/auth/oauth/exchange
   */
  @PostMapping("/oauth/exchange")
  public ResponseEntity<AuthResponse> exchangeOAuthCode(
      @Valid @RequestBody OAuthExchangeRequest request,
      HttpServletRequest http) {
    rateLimiter.check(AuthAction.OAUTH_EXCHANGE, http);
    AuthResponse response = authService.exchangeOAuthCode(request);
    return ResponseEntity.ok(response);
  }

  /**
   * Resend verification code
   * POST /api/auth/resend-code?email=xxx
   */
  @PostMapping("/resend-code")
  public ResponseEntity<ApiResponse> resendVerificationCode(
      @RequestParam @NotBlank(message = "Email is required") @Email(message = "Invalid email format") String email,
      HttpServletRequest http) {
    rateLimiter.check(AuthAction.RESEND_CODE, email, http);
    authService.resendVerificationCode(email);
    return ResponseEntity.ok(ApiResponse.success("If this email has an account waiting to be verified, a new code has been sent."));
  }

  /**
   * Request password reset
   * POST /api/auth/forgot-password
   */
  @PostMapping("/forgot-password")
  public ResponseEntity<ApiResponse> forgotPassword(
      @Valid @RequestBody ForgotPasswordRequest request,
      HttpServletRequest http) {
    rateLimiter.check(AuthAction.FORGOT_PASSWORD, request.getEmail(), http);
    authService.forgotPassword(request);
    return ResponseEntity.ok(ApiResponse.success("If an account exists for this email, a password reset code has been sent."));
  }

  /**
   * Reset password with code
   * POST /api/auth/reset-password
   */
  @PostMapping("/reset-password")
  public ResponseEntity<ApiResponse> resetPassword(
      @Valid @RequestBody ResetPasswordRequest request,
      HttpServletRequest http) {
    rateLimiter.check(AuthAction.RESET_PASSWORD, request.getEmail(), http);
    authService.resetPassword(request);
    return ResponseEntity.ok(ApiResponse.success("Password reset successful. You can now login with your new password."));
  }

  /**
   * Change password (authenticated users)
   * POST /api/auth/change-password
   */
  @PostMapping("/change-password")
  public ResponseEntity<ApiResponse> changePassword(
      @Valid @RequestBody ChangePasswordRequest request,
      @CurrentUser UserPrincipal currentUser) {
    authService.changePassword(request, currentUser.getId());
    return ResponseEntity.ok(ApiResponse.success("Password changed successfully."));
  }
}