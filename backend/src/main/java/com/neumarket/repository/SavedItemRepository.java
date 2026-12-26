package com.neumarket.repository;

import com.neumarket.enums.ListingStatus;
import com.neumarket.model.SavedItem;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SavedItemRepository extends JpaRepository<SavedItem, Long> {

  @EntityGraph(attributePaths = {"listing", "listing.user"})
  List<SavedItem> findByUserIdAndListingStatusNotOrderByCreatedAtDesc(Long userId, ListingStatus status);

  Optional<SavedItem> findByUserIdAndListingId(Long userId, Long listingId);

  boolean existsByUserIdAndListingId(Long userId, Long listingId);

  @Modifying
  @Query("DELETE FROM SavedItem s WHERE s.user.id = :userId")
  void deleteAllByUserId(@Param("userId") Long userId);
}