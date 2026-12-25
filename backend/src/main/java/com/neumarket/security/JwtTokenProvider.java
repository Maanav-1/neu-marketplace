package com.neumarket.security;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Optional;

@Component
@Slf4j
public class JwtTokenProvider {

  @Value("${jwt.secret}")
  private String jwtSecret;

  @Value("${jwt.expiration}")
  private long jwtExpiration;

  private SecretKey key;

  @PostConstruct
  public void init() {
    this.key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
  }

  /**
   * Main token generation logic using UserPrincipal
   */
  public String generateToken(UserPrincipal userPrincipal) {
    Date now = new Date();
    Date expiryDate = new Date(now.getTime() + jwtExpiration);

    return Jwts.builder()
        .subject(Long.toString(userPrincipal.getId()))
        .claim("email", userPrincipal.getEmail())
        .claim("name", userPrincipal.getName())
        .claim("role", userPrincipal.getRole().name())
        .claim("verified", userPrincipal.getEmailVerified())
        .issuedAt(now)
        .expiration(expiryDate)
        .signWith(key)
        .compact();
  }

  public String generateToken(Authentication authentication) {
    UserPrincipal userPrincipal = (UserPrincipal) authentication.getPrincipal();
    return generateToken(userPrincipal);
  }

  /**
   * Checks the signature and expiry. Returns the claims, or empty if the token is not valid.
   */
  public Optional<Claims> parseToken(String token) {
    try {
      return Optional.of(Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload());
    } catch (JwtException | IllegalArgumentException ex) {
      log.debug("JWT validation failed: {}", ex.getMessage());
      return Optional.empty();
    }
  }

  public long getExpirationInSeconds() {
    return jwtExpiration / 1000;
  }
}