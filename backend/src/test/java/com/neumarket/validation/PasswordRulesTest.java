package com.neumarket.validation;

import com.neumarket.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PasswordRulesTest extends IntegrationTest {

  private ResultActions signup(String password) throws Exception {
    return mvc.perform(withJson(post("/api/auth/signup"),
        Map.of("email", "student@example.com", "password", password, "name", "Student")));
  }

  @Test
  void theLongestPasswordBCryptCanHashIsAccepted() throws Exception {
    signup("x".repeat(72)).andExpect(status().isCreated());
  }

  @Test
  void aLongerPasswordIsRefusedInsteadOfFailing() throws Exception {
    signup("x".repeat(73)).andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors.password", containsString("too long")));
    signup("é".repeat(37)).andExpect(status().isBadRequest()); // Two bytes each
  }

  @Test
  void shortAndBlankPasswordsAreRefused() throws Exception {
    signup("1234567").andExpect(status().isBadRequest());
    signup(" ".repeat(10)).andExpect(status().isBadRequest());
  }
}
