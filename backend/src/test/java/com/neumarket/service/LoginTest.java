package com.neumarket.service;

import com.neumarket.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import java.util.Map;

import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LoginTest extends IntegrationTest {

  private ResultActions login(String email, String password) throws Exception {
    return mvc.perform(withJson(post("/api/auth/login"), Map.of("email", email, "password", password)));
  }

  @Test
  void correctPasswordReturnsATokenEvenWhenUnverified() throws Exception {
    unverifiedUser("new@example.com");

    login("New@Example.com", PASSWORD)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.token", notNullValue()))
        .andExpect(jsonPath("$.user.emailVerified").value(false));
  }

  @Test
  void wrongPasswordAndUnknownEmailLookTheSame() throws Exception {
    verifiedUser("known@example.com");

    login("known@example.com", "wrong-password")
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.message").value("Invalid email or password"));
    login("unknown@example.com", "wrong-password")
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.message").value("Invalid email or password"));
  }

  @Test
  void aBlockIsOnlyRevealedAfterTheCorrectPassword() throws Exception {
    users.save(userBuilder("blocked@example.com").blocked(true).build());

    login("blocked@example.com", "wrong-password")
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.message").value("Invalid email or password"));
    login("blocked@example.com", PASSWORD)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.message").value("Your account has been blocked."));
  }
}
