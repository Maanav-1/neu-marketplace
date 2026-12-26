package com.neumarket.repository;

import com.neumarket.model.Conversation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ConversationRepository extends JpaRepository<Conversation, Long> {

  Optional<Conversation> findByListingIdAndBuyerId(Long listingId, Long buyerId);

  @EntityGraph(attributePaths = {"listing", "buyer", "seller"})
  @Query("SELECT c FROM Conversation c " +
      "WHERE c.buyer.id = :userId OR c.seller.id = :userId " +
      "ORDER BY c.updatedAt DESC")
  List<Conversation> findByUserIdOrderByUpdatedAtDesc(@Param("userId") Long userId);

  // Two queries because one cannot group by buyer and seller at once. Nobody is both in a conversation.
  @Query("SELECT c.buyer.id AS id, COUNT(c) AS total FROM Conversation c " +
      "WHERE c.buyer.id IN :userIds GROUP BY c.buyer.id")
  List<CountById> countByBuyerIds(@Param("userIds") Collection<Long> userIds);

  @Query("SELECT c.seller.id AS id, COUNT(c) AS total FROM Conversation c " +
      "WHERE c.seller.id IN :userIds GROUP BY c.seller.id")
  List<CountById> countBySellerIds(@Param("userIds") Collection<Long> userIds);

  @EntityGraph(attributePaths = {"listing", "buyer", "seller"})
  @Query("SELECT c FROM Conversation c " +
      "WHERE c.listing.id = :listingId " +
      "ORDER BY c.updatedAt DESC")
  List<Conversation> findByListingId(@Param("listingId") Long listingId);

  // Admin: every conversation
  @Override
  @EntityGraph(attributePaths = {"listing", "buyer", "seller"})
  Page<Conversation> findAll(Pageable pageable);
}