package com.neumarket.ratelimit;

/**
 * The public account endpoints that are rate limited, each with its own limits in application.yml.
 */
public enum AuthAction {
  LOGIN,
  SIGNUP,
  VERIFY,
  RESEND_CODE,
  FORGOT_PASSWORD,
  RESET_PASSWORD
}
