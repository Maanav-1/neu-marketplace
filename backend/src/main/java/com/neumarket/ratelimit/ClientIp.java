package com.neumarket.ratelimit;

import jakarta.servlet.http.HttpServletRequest;
import org.apache.catalina.AccessLog;

import java.util.Collections;
import java.util.List;

/**
 * Finds the address a request really came from.
 *
 * Azure App Service adds the caller's address to the END of X-Forwarded-For. Anything before it
 * was sent by the caller and may be forged.
 */
final class ClientIp {

  private ClientIp() {
  }

  static String of(HttpServletRequest request) {
    // On Azure, Spring Boot makes Tomcat read X-Forwarded-For. Tomcat then moves the last address
    // into getRemoteAddr() and leaves only the forgeable ones in the header, so the header must
    // not be read again. Tomcat sets this attribute whenever it has done that.
    if (request.getAttribute(AccessLog.REMOTE_ADDR_ATTRIBUTE) != null) {
      return withoutPort(request.getRemoteAddr());
    }

    List<String> headers = Collections.list(request.getHeaders("X-Forwarded-For"));
    if (headers.isEmpty()) {
      return request.getRemoteAddr();
    }
    String lastHeader = headers.get(headers.size() - 1);
    String lastAddress = lastHeader.substring(lastHeader.lastIndexOf(',') + 1).trim();
    return lastAddress.isEmpty() ? request.getRemoteAddr() : withoutPort(lastAddress);
  }

  /** Handles "1.2.3.4:5678" and "[2001:db8::1]:5678"; a bare IPv6 address has several colons and no port. */
  private static String withoutPort(String address) {
    if (address.startsWith("[")) {
      int end = address.indexOf(']');
      return end > 0 ? address.substring(1, end) : address;
    }
    int colon = address.indexOf(':');
    boolean hasPort = colon >= 0 && colon == address.lastIndexOf(':');
    return hasPort ? address.substring(0, colon) : address;
  }
}
