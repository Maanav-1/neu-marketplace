import { isAxiosError } from 'axios';

/** Replaces the API error when a 401 ends the current session. */
export class SessionExpiredError extends Error {
  constructor() {
    super('Your session has expired. Please sign in again.');
  }
}

/** The body the backend sends with every error. `errors` maps field names to messages. */
interface ApiErrorBody {
  message?: unknown;
  errors?: Record<string, string> | null;
}

/**
 * Turns anything thrown by an API call into a message that is safe to show.
 * `fallback` is used when the server gave no reason a user could act on.
 */
export function getErrorMessage(error: unknown, fallback = 'Something went wrong. Please try again.'): string {
  if (error instanceof SessionExpiredError) return error.message;
  if (!isAxiosError<ApiErrorBody>(error)) return fallback;
  if (!error.response) return "We couldn't reach the server. Check your connection and try again.";

  const { status, data } = error.response;
  if (status >= 500) return fallback;

  const fieldMessages = Object.values(data?.errors ?? {});
  if (fieldMessages.length > 0) return fieldMessages.join('. ');
  if (typeof data?.message === 'string' && data.message.trim()) return data.message;

  if (status === 413) return 'That upload is too large.';
  if (status === 429) return 'Too many attempts. Please wait a few minutes and try again.';
  return fallback;
}

/** Explains the `error` code in the address after a failed Google sign-in, without showing the code itself. */
export function getSignInErrorMessage(code: string): string {
  const reason = code.toLowerCase();
  if (reason.includes('blocked')) return 'Your account has been blocked. Please contact support.';
  if (reason.includes('email_not_verified')) {
    return "Google hasn't verified this email address yet. Verify it with Google, or sign up with a password.";
  }
  if (reason.includes('disabled')) return 'Your account has been disabled.';
  return "We couldn't complete your sign-in. Please try again.";
}
