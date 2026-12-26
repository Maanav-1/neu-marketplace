package com.neumarket.repository;

import com.neumarket.model.Message;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface MessageRepository extends JpaRepository<Message, Long> {

  // ==================== ONE CONVERSATION ====================

  @EntityGraph(attributePaths = "sender")
  List<Message> findByConversationIdOrderByCreatedAtAscIdAsc(Long conversationId);

  Optional<Message> findByIdAndConversationId(Long id, Long conversationId);

  @EntityGraph(attributePaths = "sender")
  @Query("SELECT m FROM Message m WHERE m.conversation.id = :conversationId " +
      "AND m.createdAt >= :since AND m.id <> :excludedId " +
      "ORDER BY m.createdAt, m.id")
  List<Message> findSince(
      @Param("conversationId") Long conversationId,
      @Param("since") LocalDateTime since,
      @Param("excludedId") Long excludedId);

  /** What the other person wrote that this user has not seen yet. */
  @Query("SELECT m.id FROM Message m " +
      "WHERE m.conversation.id = :conversationId " +
      "AND m.sender.id <> :userId " +
      "AND m.isRead = false")
  List<Long> findUnreadIds(@Param("conversationId") Long conversationId, @Param("userId") Long userId);

  @Modifying
  @Query("UPDATE Message m SET m.isRead = true WHERE m.id IN :ids")
  void markAsRead(@Param("ids") Collection<Long> ids);

  // ==================== MANY CONVERSATIONS ====================

  /** The newest message of each conversation, or more than one if several were sent at the same moment. */
  @Query("SELECT m FROM Message m WHERE (m.conversation.id, m.createdAt) IN (" +
      "SELECT latest.conversation.id, MAX(latest.createdAt) FROM Message latest " +
      "WHERE latest.conversation.id IN :conversationIds GROUP BY latest.conversation.id)")
  List<Message> findNewestOfEach(@Param("conversationIds") Collection<Long> conversationIds);

  @Query("SELECT m.conversation.id AS id, COUNT(m) AS total FROM Message m " +
      "WHERE m.conversation.id IN :conversationIds " +
      "AND m.sender.id <> :userId " +
      "AND m.isRead = false " +
      "GROUP BY m.conversation.id")
  List<CountById> countUnreadOfEach(
      @Param("conversationIds") Collection<Long> conversationIds, @Param("userId") Long userId);

  @Query("SELECT COUNT(m) FROM Message m " +
      "WHERE (m.conversation.buyer.id = :userId OR m.conversation.seller.id = :userId) " +
      "AND m.sender.id <> :userId " +
      "AND m.isRead = false")
  int countTotalUnreadMessages(@Param("userId") Long userId);
}
