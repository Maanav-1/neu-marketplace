package com.neumarket.repository;

import com.neumarket.enums.Role;
import com.neumarket.model.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

  Optional<User> findByEmail(String email);

  /**
   * Loads the user and locks the row until the transaction ends, so that codes guessed in
   * parallel are counted one at a time.
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT u FROM User u WHERE u.email = :email")
  Optional<User> findByEmailForUpdate(@Param("email") String email);

  boolean existsByEmail(String email);

  // Admin: Search users
  @Query("SELECT u FROM User u WHERE " +
      "LOWER(u.name) LIKE LOWER(CONCAT('%', :search, '%')) OR " +
      "LOWER(u.email) LIKE LOWER(CONCAT('%', :search, '%'))")
  Page<User> searchUsers(@Param("search") String search, Pageable pageable);

  // Admin: Get blocked users
  Page<User> findByBlockedTrue(Pageable pageable);

  // Admin: Get users by role
  List<User> findByRole(Role role);

  // Admin: Count stats
  long countByEmailVerifiedTrue();

  long countByBlockedTrue();

  long countByRole(Role role);

  @Query("SELECT COUNT(u) FROM User u WHERE u.createdAt >= :since")
  long countNewUsersSince(@Param("since") LocalDateTime since);

  // ==================== CLEANUP QUERIES ====================

  /**
   * Unverified users older than the cutoff who left nothing behind that other people or the
   * admins may still need: no listings, no conversations, and no reports by or about them
   */
  @Query("SELECT u.id FROM User u WHERE u.emailVerified = false AND u.createdAt < :cutoffTime " +
      "AND NOT EXISTS (SELECT l.id FROM Listing l WHERE l.user = u) " +
      "AND NOT EXISTS (SELECT c.id FROM Conversation c WHERE c.buyer = u OR c.seller = u) " +
      "AND NOT EXISTS (SELECT r.id FROM Report r WHERE r.reporter = u OR r.reviewedBy = u " +
      "OR (r.reportType = 'USER' AND r.targetId = u.id))")
  List<Long> findRemovableUnverifiedUserIds(@Param("cutoffTime") LocalDateTime cutoffTime);

  /**
   * Deletes the user unless they have verified in the meantime
   * Returns number of deleted users (0 or 1)
   */
  @Modifying
  @Query("DELETE FROM User u WHERE u.id = :id AND u.emailVerified = false")
  int deleteUnverifiedById(@Param("id") Long id);

  /**
   * Clear expired verification codes
   */
  @Modifying
  @Query("UPDATE User u SET u.verificationCode = null, u.verificationCodeExpiry = null " +
      "WHERE u.verificationCodeExpiry < :now AND u.verificationCode IS NOT NULL")
  int clearExpiredVerificationCodes(@Param("now") LocalDateTime now);

  /**
   * Clear expired password reset codes
   */
  @Modifying
  @Query("UPDATE User u SET u.passwordResetCode = null, u.passwordResetCodeExpiry = null " +
      "WHERE u.passwordResetCodeExpiry < :now AND u.passwordResetCode IS NOT NULL")
  int clearExpiredPasswordResetCodes(@Param("now") LocalDateTime now);

  /**
   * Count unverified users (for stats)
   */
  long countByEmailVerifiedFalse();
}