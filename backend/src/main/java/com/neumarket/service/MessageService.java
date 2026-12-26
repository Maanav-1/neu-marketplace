package com.neumarket.service;

import com.neumarket.dto.request.MessageRequest;
import com.neumarket.dto.response.ChatMessageResponse;
import com.neumarket.exception.BadRequestException;
import com.neumarket.exception.ForbiddenException;
import com.neumarket.exception.ResourceNotFoundException;
import com.neumarket.model.Conversation;
import com.neumarket.model.Message;
import com.neumarket.model.User;
import com.neumarket.repository.ConversationRepository;
import com.neumarket.repository.CountById;
import com.neumarket.repository.MessageRepository;
import com.neumarket.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BinaryOperator;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class MessageService {

  private final MessageRepository messageRepository;
  private final ConversationRepository conversationRepository;
  private final UserRepository userRepository;

  // How far back polling looks before the caller's newest message
  private static final Duration POLL_OVERLAP = Duration.ofSeconds(5);

  /**
   * Get the messages in a conversation and mark the other person's as read
   *
   * @param afterId the newest message the caller already has, or null to get the whole conversation
   * @return with afterId, the messages from slightly before that one onwards. A few may be repeats,
   *     so the caller has to merge them by id.
   */
  @Transactional
  public List<ChatMessageResponse> getMessages(Long conversationId, Long afterId, Long userId) {
    getConversationWithAccessCheck(conversationId, userId);
    markIncomingAsRead(conversationId, userId);

    return findMessages(conversationId, afterId).stream()
        .map(msg -> ChatMessageResponse.fromEntity(msg, userId))
        .toList();
  }

  /**
   * Compares times and not ids: each TiDB server hands out ids from its own batch, so a newer
   * message can have a smaller id. The overlap catches messages that were saved slightly late.
   */
  private List<Message> findMessages(Long conversationId, Long afterId) {
    return Optional.ofNullable(afterId)
        .flatMap(id -> messageRepository.findByIdAndConversationId(id, conversationId))
        .map(last -> messageRepository.findSince(
            conversationId, last.getCreatedAt().minus(POLL_OVERLAP), last.getId()))
        .orElseGet(() -> messageRepository.findByConversationIdOrderByCreatedAtAscIdAsc(conversationId));
  }

  /**
   * Send a message in a conversation
   */
  @Transactional
  public ChatMessageResponse sendMessage(Long conversationId, MessageRequest request, Long senderId) {
    User sender = userRepository.findById(senderId)
        .orElseThrow(() -> new ResourceNotFoundException("User", "id", senderId));

    // Restriction: User must be verified to send messages
    if (!sender.getEmailVerified()) {
      throw new BadRequestException("Verification required to send messages.");
    }

    Conversation conversation = getConversationWithAccessCheck(conversationId, senderId);

    // Create message
    Message message = Message.builder()
        .conversation(conversation)
        .sender(sender)
        .content(request.getContent().trim())
        .isRead(false)
        .build();

    Message saved = messageRepository.save(message);

    // Update conversation's updatedAt timestamp
    conversation.setUpdatedAt(java.time.LocalDateTime.now());
    conversationRepository.save(conversation);

    log.info("Message sent in conversation {} by user {}", conversationId, senderId);

    return ChatMessageResponse.fromEntity(saved, senderId);
  }

  /**
   * Mark all messages in conversation as read
   */
  @Transactional
  public void markAsRead(Long conversationId, Long userId) {
    getConversationWithAccessCheck(conversationId, userId);
    markIncomingAsRead(conversationId, userId);
  }

  /** Writes nothing if everything was read already, which is the usual case while a chat is open. */
  private void markIncomingAsRead(Long conversationId, Long userId) {
    List<Long> unreadIds = messageRepository.findUnreadIds(conversationId, userId);
    if (!unreadIds.isEmpty()) {
      messageRepository.markAsRead(unreadIds);
    }
  }

  /**
   * Get unread message count for a conversation
   */
  @Transactional(readOnly = true)
  public int getUnreadCount(Long conversationId, Long userId) {
    getConversationWithAccessCheck(conversationId, userId);
    return getUnreadCounts(List.of(conversationId), userId).getOrDefault(conversationId, 0);
  }

  /**
   * Unread messages per conversation id, in one query. Conversations with none are left out.
   */
  @Transactional(readOnly = true)
  public Map<Long, Integer> getUnreadCounts(List<Long> conversationIds, Long userId) {
    return messageRepository.countUnreadOfEach(conversationIds, userId).stream()
        .collect(Collectors.toMap(CountById::getId, CountById::getTotal));
  }

  /**
   * The newest message per conversation id, in one query. Conversations without messages are left out.
   */
  @Transactional(readOnly = true)
  public Map<Long, Message> getNewestMessages(List<Long> conversationIds) {
    return messageRepository.findNewestOfEach(conversationIds).stream()
        .collect(Collectors.toMap(
            message -> message.getConversation().getId(),
            Function.identity(),
            // Only messages sent at the same moment get here, and the id orders those
            BinaryOperator.maxBy(Comparator.comparing(Message::getId))));
  }

  /**
   * Helper: Get conversation with access check
   */
  private Conversation getConversationWithAccessCheck(Long conversationId, Long userId) {
    Conversation conversation = conversationRepository.findById(conversationId)
        .orElseThrow(() -> new ResourceNotFoundException("Conversation", "id", conversationId));

    if (!conversation.isParticipant(userId)) {
      throw new ForbiddenException("You are not a participant in this conversation");
    }

    return conversation;
  }

  /**
   * Get all messages in a conversation for admin oversight (bypasses participant checks)
   */
  @Transactional(readOnly = true)
  public List<ChatMessageResponse> getMessagesForAdmin(Long conversationId) {
    // Check if conversation exists
    if (!conversationRepository.existsById(conversationId)) {
      throw new ResourceNotFoundException("Conversation", "id", conversationId);
    }

    List<Message> messages = messageRepository.findByConversationIdOrderByCreatedAtAscIdAsc(conversationId);

    // Map to response DTOs. Pass null for userId so that 'isOwnMessage' is false for all
    return messages.stream()
        .map(msg -> ChatMessageResponse.fromEntity(msg, null))
        .toList();
  }

  @Transactional(readOnly = true)
  public int getTotalUnreadCount(Long userId) {
    return messageRepository.countTotalUnreadMessages(userId);
  }
}