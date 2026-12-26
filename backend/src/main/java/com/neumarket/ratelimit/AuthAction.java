package com.neumarket.ratelimit;

/**
 * The public account endpoints that are rate limited, each with its own limits in application.yml.
 */
public enum AuthAction {
  LOGIN,
  SIGNUP,
  VERIFY,
  OAUTH_EXCHANGE,
  RESEND_CODE,
  FORGOT_PASSWORD,
  RESET_PASSWORD
}
