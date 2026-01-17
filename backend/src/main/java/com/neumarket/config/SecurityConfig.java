package com.neumarket.config;

import com.neumarket.security.CustomUserDetailsService;
import com.neumarket.security.JwtAuthenticationEntryPoint;
import com.neumarket.security.JwtAuthenticationFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

  private final CustomUserDetailsService userDetailsService;
  private final JwtAuthenticationEntryPoint unauthorizedHandler;
  private final JwtAuthenticationFilter jwtAuthenticationFilter;

  @Bean
  public PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder();
  }

  @Bean
  public DaoAuthenticationProvider authenticationProvider() {
    DaoAuthenticationProvider authProvider = new DaoAuthenticationProvider();
    authProvider.setUserDetailsService(userDetailsService);
    authProvider.setPasswordEncoder(passwordEncoder());
    return authProvider;
  }

  @Bean
  public AuthenticationManager authenticationManager(AuthenticationConfiguration authConfig) throws Exception {
    return authConfig.getAuthenticationManager();
  }

  @Bean
  public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
    http
        // Disable CSRF (we use JWT)
        .csrf(AbstractHttpConfigurer::disable)

        // Handle unauthorized requests
        .exceptionHandling(exception -> exception
            .authenticationEntryPoint(unauthorizedHandler)
        )

        // Stateless session (no cookies)
        .sessionManagement(session -> session
            .sessionCreationPolicy(SessionCreationPolicy.STATELESS)
        )

        // Configure endpoint access
        .authorizeHttpRequests(auth -> auth
            // Public endpoints - no auth needed
            .requestMatchers("/api/auth/**","/api/test/public").permitAll()
            .requestMatchers(HttpMethod.GET, "/api/listings").permitAll()
            .requestMatchers(HttpMethod.GET, "/api/listings/{slug}").permitAll()
            .requestMatchers(HttpMethod.GET, "/api/users/{id}").permitAll()
            .requestMatchers(HttpMethod.GET, "/api/users/{id}/listings").permitAll()

            // Admin endpoints - require ADMIN role
            .requestMatchers("/api/admin/**").hasRole("ADMIN")

            // H2 console (dev only)
            .requestMatchers("/h2-console/**").permitAll()

            // Health check endpoint
            .requestMatchers("/actuator/health").permitAll()

            // Everything else requires authentication
            .anyRequest().authenticated()
        )

        // Add JWT filter before UsernamePasswordAuthenticationFilter
        .authenticationProvider(authenticationProvider())
        .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

    // For H2 console (dev only) - allow frames
    http.headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()));

    return http.build();
  }
}