import { StrictMode } from 'react';
import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import App from '@/App';
import api from '@/api/client';
import { useAuthStore } from '@/store/authStore';
import { testUser } from '@/test/fixtures';
import { mockApi } from '@/test/mockApi';

const unauthorized = { status: 401, data: { message: 'Unauthorized' } };

function openApp(path: string) {
  window.history.pushState(null, '', path);
  return render(<App />, { wrapper: StrictMode });
}

async function signIn() {
  await userEvent.type(screen.getByPlaceholderText('you@email.com'), testUser.email);
  await userEvent.type(screen.getByPlaceholderText('••••••••'), 'password');
  await userEvent.click(screen.getByRole('button', { name: 'Continue' }));
}

beforeEach(() => {
  localStorage.clear();
  sessionStorage.clear();
  useAuthStore.setState({ user: null, token: null, isOAuthUser: false, sessionExpiredOn: null });
});

afterEach(() => vi.useRealTimers());

describe('when the session expires', () => {
  it('goes to login once, then back to the same page after signing in', async () => {
    useAuthStore.getState().setAuth(testUser, 'old-token');
    const expireSession = vi.spyOn(useAuthStore.getState(), 'expireSession');
    mockApi({
      // The page and the navbar both fail with the old token.
      'GET /saved': ({ headers }) => (headers.Authorization === 'Bearer new-token' ? { status: 200, data: [] } : unauthorized),
      'GET /conversations/total-unread': ({ headers }) =>
        headers.Authorization === 'Bearer new-token' ? { status: 200, data: { totalUnread: 0 } } : unauthorized,
      'POST /auth/login': { status: 200, data: { user: testUser, token: 'new-token' } },
    });

    openApp('/saved?sort=new');

    expect(await screen.findByRole('heading', { name: 'Welcome back' })).toBeVisible();
    expect(screen.getByRole('status')).toHaveTextContent('Your session has expired');
    expect(localStorage.getItem('token')).toBeNull();
    expect(expireSession).toHaveBeenCalledTimes(1);

    await signIn();

    expect(await screen.findByText('No saved items')).toBeVisible();
    expect(window.location.pathname + window.location.search).toBe('/saved?sort=new');
  });

  it('ignores a late 401 from an earlier session', async () => {
    useAuthStore.getState().setAuth(testUser, 'old-token');
    let reply!: (response: typeof unauthorized) => void;
    const response = new Promise<typeof unauthorized>((resolve) => (reply = resolve));
    const server = mockApi({ 'GET /slow': () => response });

    const lateRequest = api.get('/slow').catch(() => {});
    await waitFor(() => expect(server.calls('GET /slow')).toHaveLength(1));
    useAuthStore.getState().setAuth(testUser, 'new-token');
    reply(unauthorized);
    await lateRequest;

    expect(useAuthStore.getState().token).toBe('new-token');
  });

  it('stops polling', async () => {
    vi.useFakeTimers();
    useAuthStore.getState().setAuth(testUser, 'token');
    const server = mockApi({
      'GET /conversations/total-unread': { status: 200, data: { totalUnread: 0 } },
      'GET /conversations/5/messages': { status: 200, data: [] },
    });
    openApp('/chat/5');
    await act(() => vi.advanceTimersByTimeAsync(3000));
    const polls = () => server.calls('GET /conversations/5/messages').length + server.calls('GET /conversations/total-unread').length;
    expect(polls()).toBeGreaterThan(1);

    act(() => useAuthStore.getState().logout());
    const pollsAtLogout = polls();
    await act(() => vi.advanceTimersByTimeAsync(60_000));

    expect(polls()).toBe(pollsAtLogout);
  });
});

describe('a 401 that is not an expired session', () => {
  it('shows a wrong password in the login form', async () => {
    mockApi({ 'POST /auth/login': { status: 401, data: { message: 'Invalid email or password' } } });
    openApp('/login');

    await signIn();

    expect(await screen.findByRole('alert')).toHaveTextContent('Invalid email or password');
    expect(screen.queryByText(/session has expired/i)).not.toBeInTheDocument();
  });

  it('shows a failed Google sign-in on the callback page', async () => {
    mockApi({ 'GET /users/me': unauthorized });
    openApp('/oauth/callback?token=bad-token');

    expect(await screen.findByText('Authentication Failed')).toBeVisible();
    expect(window.location.pathname).toBe('/oauth/callback');
    expect(localStorage.getItem('token')).toBeNull();
  });
});

it('returns to the remembered page after signing in with Google', async () => {
  sessionStorage.setItem('returnPath', '/saved');
  mockApi({
    'GET /users/me': { status: 200, data: testUser },
    'GET /saved': { status: 200, data: [] },
    'GET /conversations/total-unread': { status: 200, data: { totalUnread: 0 } },
  });
  openApp('/oauth/callback?token=good-token');

  expect(await screen.findByText('No saved items', {}, { timeout: 3000 })).toBeVisible();
});
