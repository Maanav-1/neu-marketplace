package com.neumarket.service;

import com.neumarket.dto.request.*;
import com.neumarket.dto.response.AuthResponse;
import com.neumarket.exception.BadRequestException;
import com.neumarket.exception.ResourceNotFoundException;
import com.neumarket.exception.UnauthorizedException;
import com.neumarket.model.User;
import com.neumarket.repository.UserRepository;
import com.neumarket.security.JwtTokenProvider;
import com.neumarket.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

  private final UserRepository userRepository;
  private final PasswordEncoder passwordEncoder;
  private final JwtTokenProvider tokenProvider;
  private final AuthenticationManager authenticationManager;
  private final EmailService emailService;

  @Value("${app.allowed-email-domain}")
  private String allowedEmailDomain;

  @Value("${app.verification-code-expiry-minutes}")
  private int verificationCodeExpiryMinutes;

  @Transactional
  public void signup(SignupRequest request) {
    String email = request.getEmail().toLowerCase().trim();

    if (!email.endsWith(allowedEmailDomain)) {
      throw new BadRequestException("Only " + allowedEmailDomain + " emails are allowed");
    }

    if (userRepository.existsByEmail(email)) {
      throw new BadRequestException("Email already registered");
    }

    String verificationCode = generateVerificationCode();

    User user = User.builder()
        .email(email)
        .passwordHash(passwordEncoder.encode(request.getPassword()))
        .name(request.getName().trim())
        .emailVerified(false)
        .verificationCode(verificationCode)
        .verificationCodeExpiry(LocalDateTime.now().plusMinutes(verificationCodeExpiryMinutes))
        .build();

    userRepository.save(user);
    emailService.sendVerificationEmail(email, verificationCode);
    log.info("User registered: {}", email);
  }

  @Transactional
  public AuthResponse verifyEmail(VerifyEmailRequest request) {
    String email = request.getEmail().toLowerCase().trim();

    User user = userRepository.findByEmail(email)
        .orElseThrow(() -> new ResourceNotFoundException("User not found"));

    if (user.getEmailVerified()) {
      throw new BadRequestException("Email already verified");
    }

    if (!request.getCode().equals(user.getVerificationCode())) {
      throw new BadRequestException("Invalid verification code");
    }

    if (LocalDateTime.now().isAfter(user.getVerificationCodeExpiry())) {
      throw new BadRequestException("Verification code expired. Please request a new one.");
    }

    user.setEmailVerified(true);
    user.setVerificationCode(null);
    user.setVerificationCodeExpiry(null);
    userRepository.save(user);

    // Optimized: Generate token using UserPrincipal to include required claims
    String token = tokenProvider.generateToken(UserPrincipal.create(user));

    log.info("User verified: {}", email);
    return buildAuthResponse(user, token);
  }

  public AuthResponse login(LoginRequest request) {
    String email = request.getEmail().toLowerCase().trim();

    User user = userRepository.findByEmail(email)
        .orElseThrow(() -> new UnauthorizedException("Invalid email or password"));

    if (!user.getEmailVerified()) {
      throw new BadRequestException("Please verify your email first");
    }

    if (user.getBlocked()) {
      throw new BadRequestException("Your account has been blocked. Reason: " + user.getBlockReason());
    }

    Authentication authentication = authenticationManager.authenticate(
        new UsernamePasswordAuthenticationToken(email, request.getPassword())
    );

    SecurityContextHolder.getContext().setAuthentication(authentication);
    String token = tokenProvider.generateToken(authentication);

    log.info("User logged in: {}", email);
    return buildAuthResponse(user, token);
  }

  @Transactional
  public void resendVerificationCode(String email) {
    email = email.toLowerCase().trim();

    User user = userRepository.findByEmail(email)
        .orElseThrow(() -> new ResourceNotFoundException("User not found"));

    if (user.getEmailVerified()) {
      throw new BadRequestException("Email already verified");
    }

    String verificationCode = generateVerificationCode();
    user.setVerificationCode(verificationCode);
    user.setVerificationCodeExpiry(LocalDateTime.now().plusMinutes(verificationCodeExpiryMinutes));
    userRepository.save(user);

    emailService.sendVerificationEmail(email, verificationCode);
    log.info("Verification code resent to: {}", email);
  }

  @Transactional
  public void forgotPassword(ForgotPasswordRequest request) {
    String email = request.getEmail().toLowerCase().trim();

    User user = userRepository.findByEmail(email)
        .orElseThrow(() -> new ResourceNotFoundException("User not found with this email"));

    String resetCode = generateVerificationCode();
    user.setPasswordResetCode(resetCode);
    user.setPasswordResetCodeExpiry(LocalDateTime.now().plusMinutes(verificationCodeExpiryMinutes));
    userRepository.save(user);

    emailService.sendPasswordResetEmail(email, resetCode);
    log.info("Password reset code sent to: {}", email);
  }

  @Transactional
  public void resetPassword(ResetPasswordRequest request) {
    String email = request.getEmail().toLowerCase().trim();

    User user = userRepository.findByEmail(email)
        .orElseThrow(() -> new ResourceNotFoundException("User not found"));

    if (user.getPasswordResetCode() == null) {
      throw new BadRequestException("No password reset was requested. Please request a new reset code.");
    }

    if (!request.getCode().equals(user.getPasswordResetCode())) {
      throw new BadRequestException("Invalid reset code");
    }

    if (LocalDateTime.now().isAfter(user.getPasswordResetCodeExpiry())) {
      throw new BadRequestException("Reset code expired. Please request a new one.");
    }

    user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
    user.setPasswordResetCode(null);
    user.setPasswordResetCodeExpiry(null);
    userRepository.save(user);

    log.info("Password reset successful for: {}", email);
  }

  @Transactional
  public void changePassword(ChangePasswordRequest request, Long userId) {
    User user = userRepository.findById(userId)
        .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));

    if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPasswordHash())) {
      throw new BadRequestException("Current password is incorrect");
    }

    if (passwordEncoder.matches(request.getNewPassword(), user.getPasswordHash())) {
      throw new BadRequestException("New password must be different from current password");
    }

    user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
    userRepository.save(user);

    log.info("Password changed for user: {}", userId);
  }

  private String generateVerificationCode() {
    SecureRandom random = new SecureRandom();
    int code = 100000 + random.nextInt(900000); // 6 digits
    return String.valueOf(code);
  }

  private AuthResponse buildAuthResponse(User user, String token) {
    return AuthResponse.builder()
        .token(token)
        .tokenType("Bearer")
        .expiresIn(tokenProvider.getExpirationInSeconds())
        .user(AuthResponse.UserSummaryResponse.builder()
            .id(user.getId())
            .email(user.getEmail())
            .name(user.getName())
            .profilePicUrl(user.getProfilePicUrl())
            .emailVerified(user.getEmailVerified())
            .build())
        .build();
  }
}