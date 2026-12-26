package com.neumarket.repository;

import com.neumarket.enums.Category;
import com.neumarket.enums.Condition;
import com.neumarket.enums.ListingStatus;
import com.neumarket.model.Listing;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ListingRepository extends JpaRepository<Listing, Long> {

  // Deleted listings stay in the table for a while, so everything except the admin views and
  // existing conversations should use these instead of findById.
  @Query("SELECT l FROM Listing l WHERE l.id = :id AND l.status <> 'DELETED'")
  Optional<Listing> findNotDeletedById(@Param("id") Long id);

  /** Also locks the row until the transaction ends. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT l FROM Listing l WHERE l.id = :id AND l.status <> 'DELETED'")
  Optional<Listing> findNotDeletedByIdForUpdate(@Param("id") Long id);

  @Query("SELECT l FROM Listing l WHERE l.slug = :slug AND l.status <> 'DELETED'")
  Optional<Listing> findNotDeletedBySlug(@Param("slug") String slug);

  boolean existsBySlug(String slug);

  // The seller is loaded in the same query wherever a list of listings is shown. Their photos
  // follow in one more query for the whole page (see @BatchSize on Listing.images).
  @EntityGraph(attributePaths = "user")
  List<Listing> findByUserIdAndStatusNotOrderByCreatedAtAscIdAsc(Long userId, ListingStatus status);

  /** Listings per user, not counting deleted ones. */
  @Query("SELECT l.user.id AS id, COUNT(l) AS total FROM Listing l " +
      "WHERE l.user.id IN :userIds AND l.status <> 'DELETED' GROUP BY l.user.id")
  List<CountById> countByUserIds(@Param("userIds") Collection<Long> userIds);

  /** The search term must come from {@link com.neumarket.util.LikePattern}. */
  @EntityGraph(attributePaths = "user")
  @Query("SELECT l FROM Listing l WHERE l.status = :status " +
      "AND (:category IS NULL OR l.category = :category) " +
      "AND (:condition IS NULL OR l.condition = :condition) " +
      "AND (:minPrice IS NULL OR l.price >= :minPrice) " +
      "AND (:maxPrice IS NULL OR l.price <= :maxPrice) " +
      "AND (:search IS NULL OR LOWER(l.title) LIKE :search ESCAPE '!' OR LOWER(l.description) LIKE :search ESCAPE '!')")
  Page<Listing> findWithFilters(
      @Param("status") ListingStatus status,
      @Param("category") Category category,
      @Param("condition") Condition condition,
      @Param("minPrice") BigDecimal minPrice,
      @Param("maxPrice") BigDecimal maxPrice,
      @Param("search") String search,
      Pageable pageable
  );


  /** Admin: every listing, including deleted ones. The search term must come from LikePattern. */
  @EntityGraph(attributePaths = "user")
  @Query("SELECT l FROM Listing l WHERE " +
      "(:status IS NULL OR l.status = :status) AND " +
      "(:search IS NULL OR LOWER(l.title) LIKE :search ESCAPE '!' OR LOWER(l.description) LIKE :search ESCAPE '!')")
  Page<Listing> findAllWithFilters(
      @Param("status") ListingStatus status,
      @Param("search") String search,
      Pageable pageable
  );

  // Admin: Count stats
  long countByStatus(ListingStatus status);

  @Query("SELECT COUNT(l) FROM Listing l WHERE l.createdAt >= :since")
  long countNewListingsSince(@Param("since") LocalDateTime since);

  @Query("SELECT l.category, COUNT(l) FROM Listing l WHERE l.status = 'ACTIVE' GROUP BY l.category")
  List<Object[]> countByCategory();

  @Query("SELECT AVG(l.price) FROM Listing l WHERE l.status = 'ACTIVE'")
  BigDecimal getAveragePrice();

  // ==================== CLEANUP QUERIES ====================

  /**
   * Mark expired listings as EXPIRED
   * Returns number of updated listings
   */
  @Modifying
  @Query("UPDATE Listing l SET l.status = 'EXPIRED' " +
      "WHERE l.status = 'ACTIVE' AND l.expiresAt < :now")
  int markExpiredListings(@Param("now") LocalDateTime now);

  /**
   * Listings that were deleted (updatedAt is when) before the cutoff
   */
  @Query("SELECT l.id FROM Listing l WHERE l.status = 'DELETED' AND l.updatedAt < :cutoffTime")
  List<Long> findIdsDeletedBefore(@Param("cutoffTime") LocalDateTime cutoffTime);

  /**
   * Loads and locks a listing for purging, only if it is still DELETED
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT l FROM Listing l WHERE l.id = :id AND l.status = 'DELETED'")
  Optional<Listing> findDeletedByIdForUpdate(@Param("id") Long id);
}