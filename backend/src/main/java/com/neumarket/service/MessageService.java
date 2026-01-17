package com.neumarket.service;

import com.neumarket.dto.request.MessageRequest;
import com.neumarket.dto.response.ChatMessageResponse;
import com.neumarket.exception.ForbiddenException;
import com.neumarket.exception.ResourceNotFoundException;
import com.neumarket.model.Conversation;
import com.neumarket.model.Message;
import com.neumarket.model.User;
import com.neumarket.repository.ConversationRepository;
import com.neumarket.repository.MessageRepository;
import com.neumarket.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class MessageService {

  private final MessageRepository messageRepository;
  private final ConversationRepository conversationRepository;
  private final UserRepository userRepository;

  /**
   * Get all messages in a conversation
   */
  @Transactional
  public List<ChatMessageResponse> getMessages(Long conversationId, Long userId) {
    Conversation conversation = getConversationWithAccessCheck(conversationId, userId);
    messageRepository.markMessagesAsRead(conversationId, userId);

    List<Message> messages = messageRepository.findByConversationIdOrderByCreatedAtAsc(conversationId);

    return messages.stream()
        .map(msg -> ChatMessageResponse.fromEntity(msg, userId))
        .toList();
  }

  /**
   * Get messages for admin oversight (no access check)
   */
  @Transactional(readOnly = true)
  public List<ChatMessageResponse> getMessagesForAdmin(Long conversationId) {
    if (!conversationRepository.existsById(conversationId)) {
      throw new ResourceNotFoundException("Conversation", "id", conversationId);
    }

    return messageRepository.findByConversationIdOrderByCreatedAtAsc(conversationId).stream()
        .map(msg -> ChatMessageResponse.fromEntity(msg, null))
        .toList();
  }

  /**
   * Send a message in a conversation
   */
  @Transactional
  public ChatMessageResponse sendMessage(Long conversationId, MessageRequest request, Long senderId) {
    Conversation conversation = getConversationWithAccessCheck(conversationId, senderId);

    User sender = userRepository.findById(senderId)
        .orElseThrow(() -> new ResourceNotFoundException("User", "id", senderId));

    Message message = Message.builder()
        .conversation(conversation)
        .sender(sender)
        .content(request.getContent().trim())
        .isRead(false)
        .build();

    Message saved = messageRepository.save(message);
    conversation.setUpdatedAt(java.time.LocalDateTime.now());
    conversationRepository.save(conversation);

    log.info("Message sent in conversation {} by user {}", conversationId, senderId);
    return ChatMessageResponse.fromEntity(saved, senderId);
  }

  @Transactional
  public void markAsRead(Long conversationId, Long userId) {
    getConversationWithAccessCheck(conversationId, userId);
    messageRepository.markMessagesAsRead(conversationId, userId);
  }

  @Transactional(readOnly = true)
  public int getUnreadCount(Long conversationId, Long userId) {
    getConversationWithAccessCheck(conversationId, userId);
    return messageRepository.countUnreadMessages(conversationId, userId);
  }

  private Conversation getConversationWithAccessCheck(Long conversationId, Long userId) {
    Conversation conversation = conversationRepository.findById(conversationId)
        .orElseThrow(() -> new ResourceNotFoundException("Conversation", "id", conversationId));

    if (!conversation.isParticipant(userId)) {
      throw new ForbiddenException("You are not a participant in this conversation");
    }

    return conversation;
  }
}