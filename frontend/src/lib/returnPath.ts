const STORAGE_KEY = 'returnPath';
const AUTH_PAGES = ['/login', '/signup', '/forgot-password', '/reset-password', '/oauth/callback'];

/** Returns a path that is safe to open after login. Anything outside the app becomes the home page. */
export function safeReturnPath(path: unknown): string {
  // Browsers treat "//host" and "/\host" as links to another site.
  const isInApp = typeof path === 'string' && /^\/(?![/\\])\S*$/.test(path);
  if (!isInApp || AUTH_PAGES.includes(path.split(/[?#]/)[0])) return '/';
  return path;
}

/** Leaves the app to sign in with Google, remembering the page to come back to. */
export function startGoogleLogin(returnPath = '/') {
  sessionStorage.setItem(STORAGE_KEY, returnPath);
  const authUrl = import.meta.env.VITE_AUTH_URL || 'http://localhost:8080';
  window.location.href = `${authUrl}/oauth2/authorization/google`;
}

/** Reads and clears the page remembered by startGoogleLogin. */
export function takeGoogleReturnPath(): string {
  const path = sessionStorage.getItem(STORAGE_KEY);
  sessionStorage.removeItem(STORAGE_KEY);
  return safeReturnPath(path);
}
