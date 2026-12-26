package com.neumarket.security.oauth2;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationFailureHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;

/**
 * Sends the browser back to the frontend with a short reason when Google sign-in fails. The
 * details are only logged.
 */
@Component
@Slf4j
public class OAuth2AuthenticationFailureHandler extends SimpleUrlAuthenticationFailureHandler {

  @Value("${app.oauth2.authorized-redirect-uri}")
  private String redirectUri;

  @Override
  public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response, AuthenticationException exception) throws IOException {
    String reason = reasonFor(exception);
    if (reason.equals("failed")) {
      log.warn("Google sign-in failed", exception);
    }

    String targetUrl = UriComponentsBuilder.fromUriString(redirectUri)
        .queryParam("error", reason)
        .build().toUriString();
    getRedirectStrategy().sendRedirect(request, response, targetUrl);
  }

  private String reasonFor(AuthenticationException exception) {
    if (exception instanceof LockedException) {
      return "blocked";
    }
    if (exception instanceof OAuth2AuthenticationException oauth2Exception
        && CustomOAuth2UserService.EMAIL_NOT_VERIFIED.equals(oauth2Exception.getError().getErrorCode())) {
      return "email_not_verified";
    }
    return "failed"; // Includes cancelling on Google's page
  }
}
