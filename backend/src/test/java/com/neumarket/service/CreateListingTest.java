package com.neumarket.service;

import com.neumarket.model.User;
import com.neumarket.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CreateListingTest extends IntegrationTest {

  private static final Map<String, Object> LISTING = Map.of(
      "title", "Desk lamp", "price", 15, "category", "FURNITURE", "condition", "GOOD");

  @Test
  void anyVerifiedEmailCanPost() throws Exception {
    mvc.perform(withJson(as(verifiedUser("someone@gmail.com"), post("/api/listings")), LISTING))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.title").value("Desk lamp"));
  }

  @Test
  void unverifiedUserCannotPost() throws Exception {
    mvc.perform(withJson(as(unverifiedUser("student@northeastern.edu"), post("/api/listings")), LISTING))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.message").value("Please verify your email before posting a listing."));

    assertThat(listings.count()).isZero();
  }

  @Test
  void verifyingCountsImmediatelyForATokenAlreadyIssued() throws Exception {
    User user = unverifiedUser("student@example.com");
    String token = "Bearer " + tokenFor(user);
    user.setEmailVerified(true);
    users.save(user);

    mvc.perform(withJson(post("/api/listings").header(HttpHeaders.AUTHORIZATION, token), LISTING))
        .andExpect(status().isCreated());
  }
}
