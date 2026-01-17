package com.neumarket.security;

import com.neumarket.enums.Role;
import com.neumarket.model.User;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.Collections;

@AllArgsConstructor
@Getter
@Builder
public class UserPrincipal implements UserDetails {

  private Long id;
  private String email;
  private String password;
  private String name;
  private Boolean emailVerified;
  private Boolean blocked;
  private Role role;
  private Collection<? extends GrantedAuthority> authorities;

  public static UserPrincipal create(User user) {
    String roleAuthority = "ROLE_" + user.getRole().name();

    return new UserPrincipal(
        user.getId(),
        user.getEmail(),
        user.getPasswordHash(),
        user.getName(),
        user.getEmailVerified(),
        user.getBlocked(),
        user.getRole(),
        Collections.singletonList(new SimpleGrantedAuthority(roleAuthority))
    );
  }

  public boolean isAdmin() {
    return role == Role.ADMIN;
  }

  @Override
  public String getUsername() {
    return email;
  }

  @Override
  public String getPassword() {
    return password;
  }

  @Override
  public Collection<? extends GrantedAuthority> getAuthorities() {
    return authorities;
  }

  @Override
  public boolean isAccountNonExpired() {
    return true;
  }

  @Override
  public boolean isAccountNonLocked() {
    return !blocked; // Blocked users are locked
  }

  @Override
  public boolean isCredentialsNonExpired() {
    return true;
  }

  @Override
  public boolean isEnabled() {
    return emailVerified && !blocked;
  }
}