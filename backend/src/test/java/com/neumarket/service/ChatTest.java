package com.neumarket.service;

import com.neumarket.enums.ListingStatus;
import com.neumarket.model.Conversation;
import com.neumarket.model.Message;
import com.neumarket.model.User;
import com.neumarket.support.IntegrationTest;
import com.neumarket.support.SqlRecorder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ChatTest extends IntegrationTest {

  private User seller;
  private User buyer;
  private Conversation conversation;

  @BeforeEach
  void startConversation() {
    seller = verifiedUser("seller@example.com");
    buyer = verifiedUser("buyer@example.com");
    conversation = conversation(listing(seller, ListingStatus.ACTIVE), buyer);
  }

  private String messagesPath() {
    return "/api/conversations/" + conversation.getId() + "/messages";
  }

  private ResultActions poll(User user, Long afterId) throws Exception {
    return mvc.perform(as(user, get(messagesPath()).param("afterId", afterId.toString()))).andExpect(status().isOk());
  }

  private Message messageSentAt(String content, int secondsAgo) {
    Message message = message(conversation, buyer, content);
    jdbc.update("UPDATE messages SET created_at = ? WHERE id = ?",
        LocalDateTime.now().minusSeconds(secondsAgo), message.getId());
    return message;
  }

  private boolean isRead(Message message) {
    return messages.findById(message.getId()).orElseThrow().getIsRead();
  }

  @Test
  void withoutAfterIdTheWholeConversationIsReturnedAndRead() throws Exception {
    Message question = message(conversation, buyer, "Is it available?");
    Message answer = message(conversation, seller, "Yes");

    mvc.perform(as(seller, get(messagesPath())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[*].content", contains("Is it available?", "Yes")))
        .andExpect(jsonPath("$[*].isRead", contains(true, false)))
        .andExpect(jsonPath("$[*].isOwnMessage", contains(false, true)));

    assertThat(isRead(question)).isTrue();
    assertThat(isRead(answer)).as("only the buyer can read the seller's answer").isFalse();
  }

  @Test
  void afterIdReturnsOnlyNewerMessagesAndMarksThemRead() throws Exception {
    messageSentAt("Old", 300);
    Message first = messageSentAt("First", 200);
    Message second = messageSentAt("Second", 100);

    poll(seller, first.getId())
        .andExpect(jsonPath("$[*].content", contains("Second")))
        .andExpect(jsonPath("$[0].isRead").value(true));
    assertThat(isRead(second)).isTrue();

    poll(seller, second.getId()).andExpect(jsonPath("$", empty()));
  }

  /** TiDB hands out ids in batches per server, so they are unique but not always increasing. */
  @Test
  void aNewerMessageWithASmallerIdIsNotMissed() throws Exception {
    Message newest = messageSentAt("Newest", 50);
    Message older = messageSentAt("Older", 100);
    assertThat(newest.getId()).isLessThan(older.getId());

    poll(seller, older.getId()).andExpect(jsonPath("$[*].content", contains("Newest")));
    mvc.perform(as(seller, get(messagesPath()))).andExpect(jsonPath("$[*].content", contains("Older", "Newest")));
    mvc.perform(as(seller, get("/api/conversations"))).andExpect(jsonPath("$[0].lastMessage").value("Newest"));
  }

  @Test
  void aMessageSavedSlightlyLateIsNotMissed() throws Exception {
    Message known = messageSentAt("Known", 100);
    messageSentAt("Saved late", 102);

    poll(seller, known.getId()).andExpect(jsonPath("$[*].content", contains("Saved late")));
  }

  @Test
  void anAfterIdFromElsewhereReturnsTheWholeConversation() throws Exception {
    messageSentAt("First", 200);
    messageSentAt("Second", 100);
    Conversation other = conversation(listing(seller, ListingStatus.ACTIVE), buyer);
    Message elsewhere = message(other, buyer, "Elsewhere");

    poll(seller, elsewhere.getId()).andExpect(jsonPath("$[*].content", contains("First", "Second")));
    poll(seller, 999_999L).andExpect(jsonPath("$[*].content", contains("First", "Second")));
  }

  @Test
  void nothingIsWrittenWhenThereIsNothingNewToRead() throws Exception {
    Message message = message(conversation, buyer, "Hello");

    List<String> firstPoll = SqlRecorder.record(() -> poll(seller, 0L));
    List<String> secondPoll = SqlRecorder.record(() -> poll(seller, message.getId()));
    List<String> markAsRead = SqlRecorder.record(() -> mvc.perform(
        as(seller, patch("/api/conversations/" + conversation.getId() + "/read"))).andExpect(status().isOk()));

    assertThat(firstPoll).anyMatch(sql -> sql.startsWith("update"));
    assertThat(secondPoll).noneMatch(sql -> sql.startsWith("update"));
    assertThat(markAsRead).noneMatch(sql -> sql.startsWith("update"));
  }

  @Test
  void aStrangerCannotPollAConversation() throws Exception {
    message(conversation, buyer, "Private");

    mvc.perform(as(verifiedUser("stranger@example.com"), get(messagesPath()).param("afterId", "0")))
        .andExpect(status().isForbidden());
  }

  @Test
  void unreadCountsLeaveOutOnesOwnMessages() throws Exception {
    message(conversation, buyer, "One");
    message(conversation, buyer, "Two");
    message(conversation, seller, "Three");
    String path = "/api/conversations/" + conversation.getId();

    mvc.perform(as(seller, get(path + "/unread"))).andExpect(jsonPath("$.unreadCount").value(2));
    mvc.perform(as(buyer, get(path))).andExpect(jsonPath("$.unreadCount").value(1))
        .andExpect(jsonPath("$.lastMessage").value("Three"));
    mvc.perform(as(seller, get("/api/conversations/total-unread"))).andExpect(jsonPath("$.totalUnread").value(2));
  }
}
