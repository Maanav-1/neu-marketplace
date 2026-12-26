package com.neumarket.controller;

import com.neumarket.enums.ListingStatus;
import com.neumarket.model.SavedItem;
import com.neumarket.model.User;
import com.neumarket.support.IntegrationTest;
import org.hamcrest.Matcher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BrowseAndSearchTest extends IntegrationTest {

  private User admin;

  @BeforeEach
  void createAdmin() {
    admin = admin("admin@example.com");
  }

  private void listing(String title, String description) {
    listings.save(listingBuilder(admin).title(title).description(description).build());
  }

  private void expectTitles(String search, Matcher<?> titles) throws Exception {
    for (String path : List.of("/api/listings", "/api/admin/listings")) {
      mvc.perform(as(admin, get(path).param("search", search)))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.content[*].title", titles));
    }
  }

  // ==================== SEARCH ====================

  @Test
  void listingSearchIgnoresCaseAndSurroundingSpaces() throws Exception {
    listing("iPhone 15", null);
    listing("Phone case", "Fits every IPHONE");
    listing("Desk", "Wooden");

    expectTitles("  IPhone ", containsInAnyOrder("iPhone 15", "Phone case"));
    expectTitles("wooden", contains("Desk"));
  }

  @Test
  void wildcardsTypedByUsersMeanThemselves() throws Exception {
    listing("100% cotton shirt", null);
    listing("100 books", null);
    listing("snake_case mug!", null);
    listing("snakes and ladders", null);

    expectTitles("100%", contains("100% cotton shirt"));
    expectTitles("snake_", contains("snake_case mug!"));
    expectTitles("mug!", contains("snake_case mug!"));
    expectTitles("\\", empty());
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "   "})
  void blankSearchShowsEverything(String search) throws Exception {
    listing("Desk", null);
    listing("Chair", null);

    expectTitles(search, hasSize(2));
    mvc.perform(as(admin, get("/api/admin/users").param("search", search)))
        .andExpect(jsonPath("$.content", hasSize(1)));
  }

  @Test
  void adminUserSearchMatchesNameOrEmailInAnyCase() throws Exception {
    users.save(userBuilder("jane_doe@example.com").name("Jane").build());
    users.save(userBuilder("janexdoe@example.com").name("Someone Else").build());

    mvc.perform(as(admin, get("/api/admin/users").param("search", "JANE_")))
        .andExpect(jsonPath("$.content[*].email", contains("jane_doe@example.com")));
    mvc.perform(as(admin, get("/api/admin/users").param("search", "someone")))
        .andExpect(jsonPath("$.content[*].email", contains("janexdoe@example.com")));
  }

  // ==================== PAGING ====================

  @ParameterizedTest
  @ValueSource(strings = {"/api/listings", "/api/admin/listings", "/api/admin/users", "/api/admin/reports",
      "/api/admin/conversations"})
  void pageSizeIsLimitedTo100(String path) throws Exception {
    mvc.perform(as(admin, get(path + "?size=100000&page=" + Integer.MAX_VALUE)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.size").value(100))
        .andExpect(jsonPath("$.content", empty()));
  }

  @Test
  void rowsWithEqualPricesAreSplitCleanlyAcrossPages() throws Exception {
    List<Long> expected = IntStream.range(0, 7)
        .mapToObj(i -> listings.save(listingBuilder(admin).price(BigDecimal.TEN).build()).getId()).toList();

    List<Long> seen = new ArrayList<>();
    for (int page = 0; page < 3; page++) {
      String body = mvc.perform(get("/api/listings?sort=price_asc&size=3&page=" + page))
          .andReturn().getResponse().getContentAsString();
      json.readTree(body).get("content").forEach(row -> seen.add(row.get("id").asLong()));
    }
    assertThat(seen).isEqualTo(expected);
  }

  @Test
  void savedListingsLeaveOutDeletedOnes() throws Exception {
    User seller = verifiedUser("seller@example.com");
    for (ListingStatus status : List.of(ListingStatus.ACTIVE, ListingStatus.DELETED, ListingStatus.SOLD)) {
      savedItems.save(SavedItem.builder().user(admin).listing(listing(seller, status)).build());
    }

    mvc.perform(as(admin, get("/api/saved")))
        .andExpect(jsonPath("$[*].listing.status", contains("SOLD", "ACTIVE")));
  }
}
