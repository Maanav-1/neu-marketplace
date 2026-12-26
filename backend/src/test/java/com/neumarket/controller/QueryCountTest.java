package com.neumarket.controller;

import com.neumarket.enums.ListingStatus;
import com.neumarket.enums.ReportReason;
import com.neumarket.enums.ReportType;
import com.neumarket.model.Conversation;
import com.neumarket.model.Listing;
import com.neumarket.model.Report;
import com.neumarket.model.SavedItem;
import com.neumarket.model.User;
import com.neumarket.support.IntegrationTest;
import com.neumarket.support.SqlRecorder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.oneOf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Every list must need the same number of queries whether it shows a few rows or many. */
class QueryCountTest extends IntegrationTest {

  private User admin;
  private Listing myListing;
  private int people;

  @BeforeEach
  void createAdmin() {
    admin = admin("admin@example.com");
    myListing = listing(admin, ListingStatus.ACTIVE);
    people = 0;
  }

  /** Someone with a listing the admin saved and asked about, who also asked about the admin's and reported it. */
  private void addPerson() {
    User person = verifiedUser("person" + people++ + "@example.com");
    Listing listing = listing(person, ListingStatus.ACTIVE);
    photo(listing, "second.jpg", 2);
    photo(listing, "first.jpg", 1);
    savedItems.save(SavedItem.builder().user(admin).listing(listing).build());
    reports.save(Report.builder().reporter(person).reviewedBy(verifiedUser("reviewer" + people + "@example.com"))
        .reportType(ReportType.LISTING).targetId(myListing.getId()).reason(ReportReason.SPAM).build());

    for (Conversation conversation : List.of(conversation(listing, admin), conversation(myListing, person))) {
      message(conversation, person, "Hello");
      message(conversation, person, "Newest");
    }
    // A second listing of the admin's own, so that the list of their listings grows too
    photo(listing(admin, ListingStatus.ACTIVE), "first.jpg", 1);
  }

  private String pathFor(String template) {
    return template.replace("{me}", admin.getId().toString()).replace("{listing}", myListing.getId().toString());
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "/api/listings",
      "/api/users/{me}/listings",
      "/api/saved",
      "/api/conversations",
      "/api/conversations/listing/{listing}",
      "/api/admin/users",
      "/api/admin/users/{me}",
      "/api/admin/listings",
      "/api/admin/reports",
      "/api/admin/conversations"
  })
  void queriesDoNotGrowWithTheNumberOfRows(String template) throws Exception {
    String path = pathFor(template);
    addPerson();
    addPerson();
    List<String> withFewRows = SqlRecorder.record(() ->
        mvc.perform(as(admin, get(path))).andExpect(status().isOk()));

    for (int i = 0; i < 6; i++) {
      addPerson();
    }
    List<String> withManyRows = SqlRecorder.record(() ->
        mvc.perform(as(admin, get(path).param("size", "100"))).andExpect(status().isOk()));

    assertThat(withManyRows).as("queries").hasSameSizeAs(withFewRows).hasSizeLessThanOrEqualTo(6);
  }

  @Test
  void userListCountsListingsAndConversations() throws Exception {
    addPerson();
    addPerson();
    listing(admin, ListingStatus.DELETED);

    mvc.perform(as(admin, get("/api/admin/users").param("search", "person0")))
        .andExpect(jsonPath("$.content[0].listingsCount").value(1))
        .andExpect(jsonPath("$.content[0].conversationsCount").value(2));
    mvc.perform(as(admin, get("/api/admin/users").param("search", "admin@")))
        .andExpect(jsonPath("$.content[0].listingsCount").value(3))
        .andExpect(jsonPath("$.content[0].conversationsCount").value(4));
    mvc.perform(as(admin, get("/api/admin/users").param("search", "reviewer1")))
        .andExpect(jsonPath("$.content[0].listingsCount").value(0))
        .andExpect(jsonPath("$.content[0].conversationsCount").value(0));
  }

  @ParameterizedTest
  @ValueSource(strings = {"/api/conversations", "/api/admin/conversations"})
  void eachConversationShowsItsOwnNewestMessageAndPhoto(String path) throws Exception {
    addPerson();
    addPerson();
    String rows = path.contains("admin") ? "$.content" : "$";

    mvc.perform(as(admin, get(path)))
        .andExpect(jsonPath(rows, hasSize(4)))
        .andExpect(jsonPath(rows + "[*].lastMessage", everyItem(is("Newest"))))
        .andExpect(jsonPath(rows + "[*].unreadCount", everyItem(is(path.contains("admin") ? 0 : 2))))
        .andExpect(jsonPath(rows + "[*].listing.thumbnailUrl", everyItem(is(oneOf("first.jpg", null)))))
        .andExpect(jsonPath(rows + "[?(@.listing.thumbnailUrl == 'first.jpg')]", hasSize(2)));
  }
}
