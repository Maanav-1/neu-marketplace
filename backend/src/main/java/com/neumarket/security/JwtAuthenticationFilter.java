package com.neumarket.security;

import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;

/**
 * Logs the caller in for this request when it carries a valid token. The user is loaded from the
 * database every time, so blocking, deleting, demoting or verifying someone takes effect at once.
 *
 * A bad token is never rejected here: the caller simply stays anonymous, and SecurityConfig
 * decides whether the endpoint allows that.
 */
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

  private final JwtTokenProvider tokenProvider;
  private final CustomUserDetailsService userDetailsService;

  @Override
  protected void doFilterInternal(HttpServletRequest request,
                                  HttpServletResponse response,
                                  FilterChain filterChain) throws ServletException, IOException {
    String jwt = getJwtFromRequest(request);

    if (StringUtils.hasText(jwt)) {
      tokenProvider.parseToken(jwt)
          .flatMap(this::findAllowedUser)
          .ifPresent(user -> authenticate(user, request));
    }

    filterChain.doFilter(request, response);
  }

  private Optional<UserPrincipal> findAllowedUser(Claims token) {
    return userDetailsService.findById(Long.valueOf(token.getSubject()))
        .filter(UserPrincipal::isAccountNonLocked)
        .filter(user -> !user.hasRevokedTokenIssuedAt(token.getIssuedAt().toInstant()));
  }

  private void authenticate(UserPrincipal user, HttpServletRequest request) {
    UsernamePasswordAuthenticationToken authentication =
        new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities());
    authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
    SecurityContextHolder.getContext().setAuthentication(authentication);
  }

  private String getJwtFromRequest(HttpServletRequest request) {
    String bearerToken = request.getHeader("Authorization");
    if (StringUtils.hasText(bearerToken) && bearerToken.startsWith("Bearer ")) {
      return bearerToken.substring(7);
    }
    return null;
  }
}