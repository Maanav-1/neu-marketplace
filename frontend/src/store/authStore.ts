import { create } from 'zustand';
import type { User } from '../types';

interface AuthState {
  user: User | null;
  token: string | null;
  isOAuthUser: boolean;
  /** The page the user was on when their session ended, or null. Cleared by the next login. */
  sessionExpiredOn: string | null;
  setAuth: (user: User, token: string) => void;
  setIsOAuthUser: (isOAuth: boolean) => void;
  logout: () => void;
  expireSession: () => void;
}

const readStoredAuth = () => ({
  user: JSON.parse(localStorage.getItem('user') || 'null') as User | null,
  token: localStorage.getItem('token'),
  isOAuthUser: localStorage.getItem('isOAuthUser') === 'true',
});

export const useAuthStore = create<AuthState>((set, get) => ({
  ...readStoredAuth(),
  sessionExpiredOn: null,
  setAuth: (user, token) => {
    localStorage.setItem('user', JSON.stringify(user));
    localStorage.setItem('token', token);
    set({ user, token, sessionExpiredOn: null });
  },
  setIsOAuthUser: (isOAuth) => {
    localStorage.setItem('isOAuthUser', isOAuth ? 'true' : 'false');
    set({ isOAuthUser: isOAuth });
  },
  logout: () => {
    localStorage.removeItem('user');
    localStorage.removeItem('token');
    localStorage.removeItem('isOAuthUser');
    set({ user: null, token: null, isOAuthUser: false });
  },
  expireSession: () => {
    get().logout();
    set({ sessionExpiredOn: window.location.pathname + window.location.search });
  },
}));

// Browsers fire this only for changes made in other tabs, so signing in or out applies to all of them.
window.addEventListener('storage', () => useAuthStore.setState(readStoredAuth()));
