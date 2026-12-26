import axios, { isAxiosError } from 'axios';
import { SessionExpiredError } from '@/lib/errors';
import { useAuthStore } from '@/store/authStore';

const api = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL,
  withCredentials: true,
});

// These never need a token, and a 401 from them means wrong details, not an expired session.
const PUBLIC_AUTH_PATHS = [
  '/auth/login',
  '/auth/signup',
  '/auth/verify',
  '/auth/resend-code',
  '/auth/forgot-password',
  '/auth/reset-password',
  '/auth/oauth/exchange',
];

api.interceptors.request.use((config) => {
  const { token } = useAuthStore.getState();
  const isPublicAuthCall = PUBLIC_AUTH_PATHS.includes(config.url ?? '');
  // The Google callback page sets its own header, for a token that is not stored yet.
  if (token && !isPublicAuthCall && !config.headers.Authorization) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

api.interceptors.response.use(undefined, (error: unknown) => {
  const sentToken = isAxiosError(error) && error.config?.headers.Authorization;
  if (!sentToken || error.response?.status !== 401) return Promise.reject(error);

  // Only the first 401 for the current token ends the session. Requests that fail alongside it,
  // or that arrive late after a new login, no longer match the stored token.
  const { token, expireSession } = useAuthStore.getState();
  if (sentToken === `Bearer ${token}`) expireSession();
  return Promise.reject(new SessionExpiredError());
});

export default api;
