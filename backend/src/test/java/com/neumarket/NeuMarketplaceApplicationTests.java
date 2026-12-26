package com.neumarket;

import com.neumarket.model.User;
import com.neumarket.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.json.JsonCompareMode;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class NeuMarketplaceApplicationTests extends IntegrationTest {

  @Test
  void applicationStartsAndKeepAliveEndpointIsPublic() throws Exception {
    mvc.perform(get("/api/test/public"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("success"));
  }

  @Test
  void healthIsPublicWithoutDetailsAndNothingElseIsExposed() throws Exception {
    mvc.perform(get("/actuator/health"))
        .andExpect(status().isOk())
        .andExpect(content().json("{\"status\":\"UP\"}", JsonCompareMode.STRICT));

    User admin = admin("admin@example.com");
    for (String path : List.of("/actuator", "/actuator/env", "/actuator/health/db", "/api/test/protected")) {
      mvc.perform(get(path)).andExpect(status().isUnauthorized());
      mvc.perform(as(admin, get(path))).andExpect(status().isNotFound());
    }
  }
}
