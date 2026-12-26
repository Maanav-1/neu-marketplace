package com.neumarket.security.oauth2;

import com.neumarket.security.UserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;

/**
 * Sends the browser back to the frontend with a one-time code, which the frontend exchanges for a
 * token at POST /api/auth/oauth/exchange.
 */
@Component
@RequiredArgsConstructor
public class OAuth2AuthenticationSuccessHandler extends SimpleUrlAuthenticationSuccessHandler {

  private final OAuthCodeStore codeStore;

  @Value("${app.oauth2.authorized-redirect-uri}")
  private String redirectUri;

  @Override
  public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response, Authentication authentication) throws IOException {
    UserPrincipal user = (UserPrincipal) authentication.getPrincipal();
    String targetUrl = UriComponentsBuilder.fromUriString(redirectUri)
        .queryParam("code", codeStore.issue(user.getId()))
        .build().toUriString();

    getRedirectStrategy().sendRedirect(request, response, targetUrl);
  }
}
