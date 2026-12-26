import { StrictMode } from 'react';
import { render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it } from 'vitest';
import App from '@/App';
import { useAuthStore } from '@/store/authStore';
import { testUser } from '@/test/fixtures';
import { mockApi } from '@/test/mockApi';

const EXCHANGE = 'POST /auth/oauth/exchange';
const pageAfterLogin = {
  'GET /saved': { status: 200, data: [] },
  'GET /conversations/total-unread': { status: 200, data: { totalUnread: 0 } },
};

/** Opens the page Google sign-ins return to, in StrictMode like the real app. */
function openCallback(query: string) {
  window.history.pushState(null, '', `/oauth/callback${query}`);
  render(<App />, { wrapper: StrictMode });
}

beforeEach(() => {
  localStorage.clear();
  sessionStorage.setItem('returnPath', '/saved');
  useAuthStore.setState({ user: null, token: null, isOAuthUser: false, sessionExpiredOn: null });
});

describe('returning from Google', () => {
  it('exchanges a one-time code exactly once, then goes back to the remembered page', async () => {
    const server = mockApi({
      ...pageAfterLogin,
      [EXCHANGE]: { status: 200, data: { token: 'new-token', tokenType: 'Bearer', expiresIn: 3600, user: testUser } },
    });
    openCallback('?code=one-time-code');

    expect(window.location.search).toBe('');
    expect(await screen.findByText('No saved items', {}, { timeout: 3000 })).toBeVisible();
    expect(server.calls(EXCHANGE).map(({ data }) => JSON.parse(data))).toEqual([{ code: 'one-time-code' }]);
    expect(localStorage.getItem('token')).toBe('new-token');
  });

  it('still accepts the token sent by the current backend', async () => {
    const server = mockApi({ ...pageAfterLogin, 'GET /users/me': { status: 200, data: testUser } });
    openCallback('?token=good-token');

    expect(window.location.search).toBe('');
    expect(await screen.findByText('No saved items', {}, { timeout: 3000 })).toBeVisible();
    expect(server.calls('GET /users/me')[0].headers.Authorization).toBe('Bearer good-token');
    expect(localStorage.getItem('token')).toBe('good-token');
  });

  it.each([
    ['a used code', '?code=used', { [EXCHANGE]: { status: 400, data: { message: 'Invalid code' } } }],
    ['a bad token', '?token=bad', { 'GET /users/me': { status: 401 } }],
    ['a missing code', '', {}],
  ])('shows an error for %s without signing in', async (_name, query, routes) => {
    mockApi(routes);
    openCallback(query);

    expect(await screen.findByRole('alert')).toHaveTextContent("We couldn't complete your sign-in");
    expect(localStorage.getItem('token')).toBeNull();
  });

  it.each([
    ['blocked', /account has been blocked/],
    ['email_not_verified', /Google hasn't verified this email address/],
    ['failed', /couldn't complete your sign-in/],
  ])('explains ?error=%s', async (code, message) => {
    mockApi({});
    openCallback(`?error=${code}`);

    expect(await screen.findByRole('alert')).toHaveTextContent(message);
  });
});
