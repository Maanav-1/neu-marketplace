package com.neumarket.repository;

import com.neumarket.model.ListingImage;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ListingImageRepository extends JpaRepository<ListingImage, Long> {

  List<ListingImage> findByListingIdOrderByDisplayOrderAsc(Long listingId);

  /**
   * The locking read matters on TiDB: a plain read would show the photos as they were when the
   * transaction began, and miss any that another upload added while this one waited its turn.
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT i FROM ListingImage i WHERE i.listing.id = :listingId")
  List<ListingImage> findByListingIdForUpdate(@Param("listingId") Long listingId);
}
