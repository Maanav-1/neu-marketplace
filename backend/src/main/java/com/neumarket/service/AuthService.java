package com.neumarket.service;

import com.neumarket.enums.Role;
import com.neumarket.dto.request.*;
import com.neumarket.dto.response.AuthResponse;
import com.neumarket.exception.BadRequestException;
import com.neumarket.exception.ForbiddenException;
import com.neumarket.exception.ResourceNotFoundException;
import com.neumarket.exception.UnauthorizedException;
import com.neumarket.model.User;
import com.neumarket.repository.UserRepository;
import com.neumarket.security.JwtTokenProvider;
import com.neumarket.security.UserPrincipal;
import com.neumarket.security.oauth2.OAuthCodeStore;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

  // One message for wrong, expired and used-up codes and for unknown emails, so it reveals nothing
  private static final String INVALID_CODE = "Invalid or expired code. Please check it or request a new one.";

  private static final String BLOCKED = "Your account has been blocked.";

  private final UserRepository userRepository;
  private final PasswordEncoder passwordEncoder;
  private final JwtTokenProvider tokenProvider;
  private final EmailService emailService;
  private final OAuthCodeStore oAuthCodeStore;

  @Value("${app.verification-code-expiry-minutes}")
  private int verificationCodeExpiryMinutes;

  @Value("${app.max-code-attempts}")
  private int maxCodeAttempts;

  private final SecureRandom secureRandom = new SecureRandom();

  private String unknownUserPasswordHash;

  @PostConstruct
  void init() {
    unknownUserPasswordHash = passwordEncoder.encode(UUID.randomUUID().toString());
  }

  @Transactional
  public void signup(SignupRequest request) {
    String email = User.normalizeEmail(request.getEmail());

    // Check if the user already exists
    Optional<User> existingUser = userRepository.findByEmailForUpdate(email);

    if (existingUser.isPresent()) {
      User user = existingUser.get();

      // If the user is already verified, block the signup
      if (user.getEmailVerified()) {
        throw new BadRequestException("Email already registered");
      }

      // If not verified, update their details and resend the code
      // This handles cases where they might have entered a wrong name or password first
      user.setName(request.getName().trim());
      user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
      // The earlier signup may have been someone else using this person's email
      user.revokeIssuedTokens();

      String newCode = generateCode();
      user.startVerification(newCode, codeExpiry());

      userRepository.save(user);
      emailService.sendVerificationEmail(email, newCode);

      log.info("Unverified user updated details and resent code to: {}", email);
      return; // Exit early so we don't try to create a duplicate row
    }

    // Original logic for completely new users
    String verificationCode = generateCode();

    User user = User.builder()
        .email(email)
        .passwordHash(passwordEncoder.encode(request.getPassword()))
        .name(request.getName().trim())
        .emailVerified(false)
        .role(Role.USER)
        .build();
    user.startVerification(verificationCode, codeExpiry());

    userRepository.save(user);
    emailService.sendVerificationEmail(email, verificationCode);
    log.info("New user registered: {}", email);
  }

  // noRollbackFor: the count of wrong guesses must be saved even though the request fails
  @Transactional(noRollbackFor = BadRequestException.class)
  public AuthResponse verifyEmail(VerifyEmailRequest request) {
    String email = User.normalizeEmail(request.getEmail());
    User user = userRepository.findByEmailForUpdate(email)
        .orElseThrow(() -> new BadRequestException(INVALID_CODE));

    if (user.getEmailVerified()) {
      throw new BadRequestException("Email already verified");
    }
    if (!isValidCode(request.getCode(), user.getVerificationCode(), user.getVerificationCodeExpiry())) {
      user.recordWrongVerificationCode(maxCodeAttempts);
      throw new BadRequestException(INVALID_CODE);
    }

    user.setEmailVerified(true);
    user.clearVerificationCode();
    if (request.getPassword() != null) {
      // Only the owner of the email has the code, so their password replaces the one from signup,
      // and whoever signed up is logged out
      user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
      user.revokeIssuedTokens();
    }
    userRepository.save(user);

    return logIn(user);
  }

  public AuthResponse login(LoginRequest request) {
    String email = User.normalizeEmail(request.getEmail());
    Optional<User> account = userRepository.findByEmail(email);

    // Always check a hash, so an unknown email takes as long to answer as a wrong password
    String passwordHash = account.map(User::getPasswordHash).orElse(unknownUserPasswordHash);
    boolean passwordMatches = passwordEncoder.matches(request.getPassword(), passwordHash);

    if (account.isEmpty() || !passwordMatches) {
      throw new UnauthorizedException("Invalid email or password");
    }

    // Only someone who knows the password may learn that the account is blocked
    User user = account.get();
    if (user.getBlocked()) {
      throw new ForbiddenException(BLOCKED);
    }

    return logIn(user);
  }

  /** The last step of a Google sign-in. The code was issued by OAuth2AuthenticationSuccessHandler. */
  public AuthResponse exchangeOAuthCode(OAuthExchangeRequest request) {
    User user = oAuthCodeStore.redeem(request.getCode())
        .flatMap(userRepository::findById)
        .orElseThrow(() -> new BadRequestException("This sign-in link is no longer valid. Please sign in again."));

    // They may have been blocked since the code was issued
    if (user.getBlocked()) {
      throw new ForbiddenException(BLOCKED);
    }
    return logIn(user);
  }

  /**
   * Does nothing when there is no unverified account for the email. The caller is told the same
   * thing either way, so this cannot be used to find out who has an account.
   */
  @Transactional
  public void resendVerificationCode(String email) {
    userRepository.findByEmailForUpdate(User.normalizeEmail(email))
        .filter(user -> !user.getEmailVerified())
        .ifPresent(user -> {
          String code = generateCode();
          user.startVerification(code, codeExpiry());
          userRepository.save(user);
          emailService.sendVerificationEmail(user.getEmail(), code);
        });
  }

  /**
   * Does nothing when the email has no account, for the same reason as above.
   */
  @Transactional
  public void forgotPassword(ForgotPasswordRequest request) {
    userRepository.findByEmailForUpdate(User.normalizeEmail(request.getEmail()))
        .ifPresent(user -> {
          String code = generateCode();
          user.startPasswordReset(code, codeExpiry());
          userRepository.save(user);
          emailService.sendPasswordResetEmail(user.getEmail(), code);
        });
  }

  @Transactional(noRollbackFor = BadRequestException.class)
  public void resetPassword(ResetPasswordRequest request) {
    User user = userRepository.findByEmailForUpdate(User.normalizeEmail(request.getEmail()))
        .orElseThrow(() -> new BadRequestException(INVALID_CODE));

    if (!isValidCode(request.getCode(), user.getPasswordResetCode(), user.getPasswordResetCodeExpiry())) {
      user.recordWrongPasswordResetCode(maxCodeAttempts);
      throw new BadRequestException(INVALID_CODE);
    }

    user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
    user.clearPasswordResetCode();
    user.revokeIssuedTokens();
    userRepository.save(user);
  }

  @Transactional
  public void changePassword(ChangePasswordRequest request, Long userId) {
    User user = userRepository.findById(userId)
        .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));

    if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPasswordHash())) {
      throw new BadRequestException("Incorrect current password");
    }

    user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
    userRepository.save(user);
  }

  private String generateCode() {
    return String.valueOf(100000 + secureRandom.nextInt(900000));
  }

  private LocalDateTime codeExpiry() {
    return LocalDateTime.now().plusMinutes(verificationCodeExpiryMinutes);
  }

  private boolean isValidCode(String submitted, String expected, LocalDateTime expiry) {
    if (expected == null || expiry == null || LocalDateTime.now().isAfter(expiry)) {
      return false;
    }
    // Takes the same time however many digits are right
    return MessageDigest.isEqual(submitted.getBytes(StandardCharsets.UTF_8), expected.getBytes(StandardCharsets.UTF_8));
  }

  private AuthResponse logIn(User user) {
    return AuthResponse.builder()
        .token(tokenProvider.generateToken(UserPrincipal.create(user)))
        .tokenType("Bearer")
        .expiresIn(tokenProvider.getExpirationInSeconds())
        .user(AuthResponse.UserSummaryResponse.builder()
            .id(user.getId())
            .email(user.getEmail())
            .name(user.getName())
            .profilePicUrl(user.getProfilePicUrl())
            .role(user.getRole())
            .emailVerified(user.getEmailVerified())
            .build())
        .build();
  }
}