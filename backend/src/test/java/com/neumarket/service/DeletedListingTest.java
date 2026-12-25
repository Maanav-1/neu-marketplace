package com.neumarket.service;

import com.neumarket.enums.ListingStatus;
import com.neumarket.model.Conversation;
import com.neumarket.model.Listing;
import com.neumarket.model.ListingImage;
import com.neumarket.model.Message;
import com.neumarket.model.User;
import com.neumarket.repository.ConversationRepository;
import com.neumarket.repository.ListingImageRepository;
import com.neumarket.repository.MessageRepository;
import com.neumarket.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DeletedListingTest extends IntegrationTest {

  private static final Map<String, Object> EDIT =
      Map.of("title", "New title", "price", 5, "category", "OTHER", "condition", "GOOD");

  @Autowired private ConversationRepository conversations;
  @Autowired private MessageRepository messages;
  @Autowired private ListingImageRepository images;

  private User seller;
  private User buyer;
  private User admin;
  private Listing listing;
  private String url;

  @BeforeEach
  void createListing() {
    seller = verifiedUser("seller@example.com");
    buyer = verifiedUser("buyer@example.com");
    admin = admin("admin@example.com");
    listing = listing(seller, ListingStatus.ACTIVE);
    url = "/api/listings/" + listing.getId();
  }

  private void expectNotFoundEverywhere() throws Exception {
    ListingImage image = images.save(ListingImage.builder().listing(listing).imageUrl("https://example.com/a.jpg").build());

    mvc.perform(get("/api/listings/" + listing.getSlug())).andExpect(status().isNotFound());
    mvc.perform(as(seller, get("/api/listings/" + listing.getSlug()))).andExpect(status().isNotFound());
    mvc.perform(withJson(as(seller, put(url)), EDIT)).andExpect(status().isNotFound());
    mvc.perform(as(seller, patch(url + "/bump"))).andExpect(status().isNotFound());
    mvc.perform(as(seller, patch(url + "/sold"))).andExpect(status().isNotFound());
    mvc.perform(as(seller, delete(url))).andExpect(status().isNotFound());
    mvc.perform(multipart(url + "/images")
            .file(new MockMultipartFile("files", "a.jpg", "image/jpeg", new byte[]{1}))
            .header("Authorization", "Bearer " + tokenFor(seller)))
        .andExpect(status().isNotFound());
    mvc.perform(as(seller, delete("/api/images/" + image.getId()))).andExpect(status().isNotFound());
    mvc.perform(as(buyer, post("/api/saved/" + listing.getId()))).andExpect(status().isNotFound());
    mvc.perform(as(buyer, post("/api/conversations?listingId=" + listing.getId()))).andExpect(status().isNotFound());

    assertThat(reload(listing).getStatus()).isEqualTo(ListingStatus.DELETED);
  }

  @Test
  void listingDeletedByItsOwnerIsNotFound() throws Exception {
    mvc.perform(as(seller, delete(url))).andExpect(status().isOk());

    expectNotFoundEverywhere();
  }

  @Test
  void listingDeletedByAnAdminCannotBeBroughtBack() throws Exception {
    mvc.perform(as(admin, delete("/api/admin/listings/" + listing.getId()))).andExpect(status().isOk());

    expectNotFoundEverywhere();
  }

  @Test
  void adminsStillSeeDeletedListings() throws Exception {
    mvc.perform(as(seller, delete(url))).andExpect(status().isOk());

    mvc.perform(as(admin, get("/api/admin/listings?status=DELETED")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content[0].id").value(listing.getId()));
  }

  @Test
  void existingConversationsStayReadable() throws Exception {
    Conversation conversation = conversations.save(
        Conversation.builder().listing(listing).buyer(buyer).seller(seller).build());
    messages.save(Message.builder().conversation(conversation).sender(seller).content("Still available").build());
    mvc.perform(as(seller, delete(url))).andExpect(status().isOk());

    for (User participant : new User[]{buyer, seller}) {
      mvc.perform(as(participant, get("/api/conversations"))).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));
      mvc.perform(as(participant, get("/api/conversations/" + conversation.getId()))).andExpect(status().isOk());
      mvc.perform(as(participant, get("/api/conversations/" + conversation.getId() + "/messages")))
          .andExpect(status().isOk()).andExpect(jsonPath("$[0].content").value("Still available"));
    }
    mvc.perform(as(buyer, post("/api/conversations?listingId=" + listing.getId())))
        .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(conversation.getId()));
  }

  @Test
  void activeListingCanBeBumpedButASoldOneCannot() throws Exception {
    mvc.perform(as(seller, patch(url + "/bump"))).andExpect(status().isOk());
    mvc.perform(as(seller, patch(url + "/sold"))).andExpect(status().isOk());

    mvc.perform(as(seller, patch(url + "/bump"))).andExpect(status().isBadRequest());
    assertThat(reload(listing).getStatus()).isEqualTo(ListingStatus.SOLD);
  }

  @Test
  void sellerCannotMessageThemselves() throws Exception {
    mvc.perform(as(seller, post("/api/conversations?listingId=" + listing.getId())))
        .andExpect(status().isBadRequest());
  }
}
