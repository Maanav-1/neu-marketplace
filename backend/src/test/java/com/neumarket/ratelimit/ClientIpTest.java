package com.neumarket.ratelimit;

import org.apache.catalina.AccessLog;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class ClientIpTest {

  private static MockHttpServletRequest request(String... forwardedFor) {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.setRemoteAddr("169.254.1.1");
    for (String header : forwardedFor) {
      request.addHeader("X-Forwarded-For", header);
    }
    return request;
  }

  @Test
  void usesTheConnectionAddressWithoutAProxy() {
    assertThat(ClientIp.of(request())).isEqualTo("169.254.1.1");
  }

  @Test
  void trustsOnlyTheLastForwardedAddress() {
    assertThat(ClientIp.of(request("1.1.1.1, 2.2.2.2, 203.0.113.9"))).isEqualTo("203.0.113.9");
    assertThat(ClientIp.of(request("1.1.1.1", "203.0.113.9"))).isEqualTo("203.0.113.9");
  }

  @Test
  void ignoresThePort() {
    assertThat(ClientIp.of(request("203.0.113.9:51234"))).isEqualTo("203.0.113.9");
    assertThat(ClientIp.of(request("[2001:db8::1]:51234"))).isEqualTo("2001:db8::1");
    assertThat(ClientIp.of(request("2001:db8::1"))).isEqualTo("2001:db8::1");
  }

  @Test
  void ignoresTheLeftoverHeaderOnceTomcatHasResolvedTheAddress() {
    MockHttpServletRequest request = request("1.1.1.1");
    request.setRemoteAddr("203.0.113.9:51234");
    request.setAttribute(AccessLog.REMOTE_ADDR_ATTRIBUTE, "203.0.113.9:51234");

    assertThat(ClientIp.of(request)).isEqualTo("203.0.113.9");
  }
}
