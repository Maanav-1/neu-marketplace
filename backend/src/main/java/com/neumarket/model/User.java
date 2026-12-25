package com.neumarket.model;

import com.neumarket.enums.Role;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(unique = true, nullable = false)
  private String email;

  @Column(nullable = false)
  private String passwordHash;

  @Column(nullable = false)
  private String name;

  private String phone;

  private String profilePicUrl;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  @Builder.Default
  private Role role = Role.USER;

  @Column(nullable = false)
  @Builder.Default
  private Boolean emailVerified = false;

  @Column(nullable = false)
  @Builder.Default
  private Boolean blocked = false;

  private String blockReason;

  private LocalDateTime blockedAt;

  private String verificationCode;

  private LocalDateTime verificationCodeExpiry;

  // Wrong guesses at the current code. Null on accounts created before this column existed.
  private Integer verificationAttempts;

  // Password reset fields
  private String passwordResetCode;

  private LocalDateTime passwordResetCodeExpiry;

  private Integer passwordResetAttempts;

  // Tokens issued before this moment are refused. Null means no token has been revoked.
  private LocalDateTime credentialsChangedAt;

  @Column(nullable = false, updatable = false)
  private LocalDateTime createdAt;

  private LocalDateTime updatedAt;

  // Relationships
  @OneToMany(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true)
  @Builder.Default
  private List<Listing> listings = new ArrayList<>();

  @OneToMany(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true)
  @Builder.Default
  private List<SavedItem> savedItems = new ArrayList<>();

  @PrePersist
  protected void onCreate() {
    createdAt = LocalDateTime.now();
    updatedAt = LocalDateTime.now();
  }

  @PreUpdate
  protected void onUpdate() {
    updatedAt = LocalDateTime.now();
  }

  /** The form every email is stored and looked up in. */
  public static String normalizeEmail(String email) {
    return email.trim().toLowerCase(Locale.ROOT);
  }

  /**
   * Logs the user out everywhere. Rounded down to the second because that is as precise as a
   * token's issue time, so a token issued straight after this call is still accepted.
   */
  public void revokeIssuedTokens() {
    credentialsChangedAt = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
  }

  // ==================== EMAILED CODES ====================

  public void startVerification(String code, LocalDateTime expiry) {
    verificationCode = code;
    verificationCodeExpiry = expiry;
    verificationAttempts = 0;
  }

  public void clearVerificationCode() {
    verificationCode = null;
    verificationCodeExpiry = null;
    verificationAttempts = null;
  }

  /** Counts a wrong guess and throws the code away once the limit is reached. */
  public void recordWrongVerificationCode(int maxAttempts) {
    verificationAttempts = (verificationAttempts == null ? 0 : verificationAttempts) + 1;
    if (verificationAttempts >= maxAttempts) {
      clearVerificationCode();
    }
  }

  public void startPasswordReset(String code, LocalDateTime expiry) {
    passwordResetCode = code;
    passwordResetCodeExpiry = expiry;
    passwordResetAttempts = 0;
  }

  public void clearPasswordResetCode() {
    passwordResetCode = null;
    passwordResetCodeExpiry = null;
    passwordResetAttempts = null;
  }

  /** Counts a wrong guess and throws the code away once the limit is reached. */
  public void recordWrongPasswordResetCode(int maxAttempts) {
    passwordResetAttempts = (passwordResetAttempts == null ? 0 : passwordResetAttempts) + 1;
    if (passwordResetAttempts >= maxAttempts) {
      clearPasswordResetCode();
    }
  }
}