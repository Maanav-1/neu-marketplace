package com.neumarket;

import com.neumarket.support.IntegrationTest;
import org.junit.jupiter.api.Test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class NeuMarketplaceApplicationTests extends IntegrationTest {

  @Test
  void applicationStartsAndKeepAliveEndpointIsPublic() throws Exception {
    mvc.perform(get("/api/test/public"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("success"));
  }
}
