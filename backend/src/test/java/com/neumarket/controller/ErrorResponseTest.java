package com.neumarket.controller;

import com.neumarket.enums.ListingStatus;
import com.neumarket.model.Listing;
import com.neumarket.model.User;
import com.neumarket.support.IntegrationTest;
import jakarta.servlet.DispatcherType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(OutputCaptureExtension.class)
class ErrorResponseTest extends IntegrationTest {

  @Autowired private TestRestTemplate http;

  private void expectError(ResultActions result, int status, String messagePart) throws Exception {
    result.andExpect(status().is(status))
        .andExpect(jsonPath("$.status").value(status))
        .andExpect(jsonPath("$.message", containsString(messagePart)))
        .andExpect(jsonPath("$.timestamp", notNullValue()))
        .andExpect(jsonPath("$").value(hasKey("errors")));
  }

  @Test
  void malformedJsonAndUnknownEnumValuesAreBadRequests() throws Exception {
    User user = verifiedUser("student@example.com");

    expectError(mvc.perform(post("/api/auth/login")
        .contentType(MediaType.APPLICATION_JSON).content("{not json")), 400, "malformed");

    expectError(mvc.perform(withJson(as(user, post("/api/listings")), Map.of(
        "title", "Desk lamp", "price", 5, "category", "SPACESHIPS", "condition", "GOOD"))), 400, "invalid value");
  }

  @Test
  void badOrMissingParametersAreBadRequests() throws Exception {
    User user = verifiedUser("student@example.com");

    expectError(mvc.perform(get("/api/listings?category=SPACESHIPS")), 400, "category");
    expectError(mvc.perform(get("/api/listings?minPrice=cheap")), 400, "minPrice");
    expectError(mvc.perform(as(user, get("/api/conversations/not-a-number"))), 400, "id");
    expectError(mvc.perform(as(user, post("/api/conversations"))), 400, "listingId");
  }

  @Test
  void invalidPagingIsABadRequestThatNamesTheParameter() throws Exception {
    mvc.perform(get("/api/listings?page=-1&size=0"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Validation failed"))
        .andExpect(jsonPath("$.errors.page", notNullValue()))
        .andExpect(jsonPath("$.errors.size", notNullValue()));
  }

  @Test
  void invalidFieldsAreListedByName() throws Exception {
    mvc.perform(withJson(post("/api/auth/signup"), Map.of("email", "nope", "password", "short", "name", "Al")))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Validation failed"))
        .andExpect(jsonPath("$.errors.email").value("Invalid email format"))
        .andExpect(jsonPath("$.errors.password").value("Password must be at least 8 characters"));
  }

  @Test
  void unknownPathIs404AndWrongMethodIs405() throws Exception {
    User user = verifiedUser("student@example.com");

    expectError(mvc.perform(as(user, get("/api/no-such-thing"))), 404, "nothing at this address");
    expectError(mvc.perform(as(user, patch("/api/users/me"))), 405, "PATCH");
  }

  @Test
  void clientErrorsAreNotLoggedAsErrors(CapturedOutput output) throws Exception {
    mvc.perform(get("/api/listings/does-not-exist")).andExpect(status().isNotFound());
    mvc.perform(get("/api/users/me")).andExpect(status().isUnauthorized());
    mvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer rubbish"))
        .andExpect(status().isUnauthorized());

    assertThat(output.getAll()).doesNotContain(" ERROR ");
  }

  @Test
  void serverErrorPageIsNotTurnedInto401() throws Exception {
    mvc.perform(get("/error").with(request -> {
      request.setDispatcherType(DispatcherType.ERROR);
      return request;
    })).andExpect(status().isInternalServerError());
  }

  /** Runs against the real embedded server, because MockMvc does not enforce upload limits. */
  @Test
  void oversizedUploadIs413() {
    User owner = verifiedUser("student@example.com");
    Listing listing = listing(owner, ListingStatus.ACTIVE);

    MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
    form.add("files", new ByteArrayResource(new byte[12 * 1024 * 1024]) {
      @Override
      public String getFilename() {
        return "huge.jpg";
      }
    });
    HttpHeaders headers = new HttpHeaders();
    headers.setBearerAuth(tokenFor(owner));
    headers.setContentType(MediaType.MULTIPART_FORM_DATA);

    ResponseEntity<Map> response = http.postForEntity(
        "/api/listings/" + listing.getId() + "/images", new HttpEntity<>(form, headers), Map.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);
    assertThat(response.getBody()).containsEntry("status", 413).containsKeys("message", "timestamp", "errors");
  }
}
