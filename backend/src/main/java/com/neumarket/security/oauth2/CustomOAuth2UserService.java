package com.neumarket.security.oauth2;

import com.neumarket.enums.Role;
import com.neumarket.model.User;
import com.neumarket.repository.UserRepository;
import com.neumarket.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;

import java.util.Optional;
import java.util.UUID;

/**
 * Finds or creates the account for someone who signed in with Google.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CustomOAuth2UserService extends DefaultOAuth2UserService {

  static final String EMAIL_NOT_VERIFIED = "email_not_verified";

  private final UserRepository userRepository;
  private final PasswordEncoder passwordEncoder;

  @Override
  public OAuth2User loadUser(OAuth2UserRequest oAuth2UserRequest) throws OAuth2AuthenticationException {
    OAuth2User oAuth2User = super.loadUser(oAuth2UserRequest);
    try {
      return processOAuth2User(oAuth2User);
    } catch (DataAccessException | TransactionException ex) {
      // As an authentication failure it reaches the frontend instead of the server's error page
      throw new OAuth2AuthenticationException(new OAuth2Error(OAuth2ErrorCodes.SERVER_ERROR), ex);
    }
  }

  private OAuth2User processOAuth2User(OAuth2User oAuth2User) {
    String googleEmail = oAuth2User.getAttribute("email");
    if (googleEmail == null || !isEmailVerifiedByGoogle(oAuth2User)) {
      throw new OAuth2AuthenticationException(
          new OAuth2Error(EMAIL_NOT_VERIFIED), "Google has not verified this email address");
    }

    User user = findAccount(googleEmail).orElseGet(() -> newAccount(googleEmail));

    if (Boolean.TRUE.equals(user.getBlocked())) {
      throw new LockedException("This account has been blocked: " + user.getBlockReason());
    }
    if (!user.getEmailVerified()) {
      takeOver(user);
    }

    user.setName(oAuth2User.getAttribute("name"));
    user.setProfilePicUrl(oAuth2User.getAttribute("picture"));
    return UserPrincipal.create(userRepository.save(user), oAuth2User.getAttributes());
  }

  private boolean isEmailVerifiedByGoogle(OAuth2User oAuth2User) {
    // A boolean in Google's current API, a string in some older versions
    Object verified = oAuth2User.getAttribute("email_verified");
    return Boolean.parseBoolean(String.valueOf(verified));
  }

  /**
   * Emails are stored in lower case. Accounts created by older versions of this class kept
   * Google's capitalisation, so those are looked up as they are and corrected when possible.
   */
  private Optional<User> findAccount(String googleEmail) {
    String email = User.normalizeEmail(googleEmail);
    Optional<User> normalized = userRepository.findByEmail(email);
    if (googleEmail.equals(email)) {
      return normalized;
    }

    Optional<User> original = userRepository.findByEmail(googleEmail);
    if (original.isPresent() && normalized.isEmpty()) {
      original.get().setEmail(email);
    }
    return original.or(() -> normalized);
  }

  private User newAccount(String googleEmail) {
    return User.builder()
        .email(User.normalizeEmail(googleEmail))
        .passwordHash(unusablePasswordHash())
        .role(Role.USER)
        .emailVerified(true)
        .build();
  }

  /**
   * Google has just proved who owns this email, but whoever signed up with it never did and may be
   * somebody else. Their password, codes and tokens must all stop working.
   */
  private void takeOver(User user) {
    user.setEmailVerified(true);
    user.setPasswordHash(unusablePasswordHash());
    user.clearVerificationCode();
    user.clearPasswordResetCode();
    user.revokeIssuedTokens();
    log.info("Unverified account {} claimed through Google sign-in", user.getId());
  }

  /** The hash of a random value that is never stored, so no password can match it. */
  private String unusablePasswordHash() {
    return passwordEncoder.encode(UUID.randomUUID().toString());
  }
}
