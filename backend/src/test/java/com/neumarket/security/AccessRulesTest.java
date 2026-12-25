package com.neumarket.security;

import com.neumarket.enums.ListingStatus;
import com.neumarket.model.Listing;
import com.neumarket.model.User;
import com.neumarket.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import java.util.Map;

import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AccessRulesTest extends IntegrationTest {

  @Test
  void readingListingsIsPublicButWritingNeedsALogin() throws Exception {
    Listing listing = listing(verifiedUser("owner@example.com"), ListingStatus.ACTIVE);
    String url = "/api/listings/" + listing.getId();

    mvc.perform(get("/api/listings")).andExpect(status().isOk());
    mvc.perform(get("/api/listings/" + listing.getSlug())).andExpect(status().isOk());

    mvc.perform(withJson(post("/api/listings"), Map.of())).andExpect(status().isUnauthorized());
    mvc.perform(withJson(put(url), Map.of())).andExpect(status().isUnauthorized());
    mvc.perform(delete(url)).andExpect(status().isUnauthorized());
    mvc.perform(patch(url + "/sold")).andExpect(status().isUnauthorized());
    mvc.perform(patch(url + "/bump")).andExpect(status().isUnauthorized());
    mvc.perform(multipart(url + "/images").file("files", new byte[]{1})).andExpect(status().isUnauthorized());
  }

  @Test
  void changingPasswordNeedsALogin() throws Exception {
    Map<String, String> body = Map.of("currentPassword", PASSWORD, "newPassword", "another-password");

    mvc.perform(withJson(post("/api/auth/change-password"), body))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.status").value(401))
        .andExpect(jsonPath("$.message", notNullValue()))
        .andExpect(jsonPath("$.timestamp", notNullValue()));
  }

  @Test
  void aBadTokenIsIgnoredOnPublicEndpoints() throws Exception {
    Listing listing = listing(verifiedUser("owner@example.com"), ListingStatus.ACTIVE);

    mvc.perform(get("/api/listings/" + listing.getSlug()).header(HttpHeaders.AUTHORIZATION, "Bearer rubbish"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.isSaved").value(false));
  }

  @Test
  void adminEndpointsAreForbiddenForNormalUsers() throws Exception {
    mvc.perform(as(verifiedUser("student@example.com"), get("/api/admin/dashboard")))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.status").value(403));
    mvc.perform(as(admin("admin@example.com"), get("/api/admin/dashboard"))).andExpect(status().isOk());
  }
}
