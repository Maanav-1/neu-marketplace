import { act, fireEvent, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import Chat from '@/pages/Chat';
import { mockApi } from '@/test/mockApi';
import { renderPage } from '@/test/renderPage';

const conversation = {
  id: 5,
  listing: { id: 7, slug: 'desk-lamp', title: 'Desk lamp', price: 12, status: 'ACTIVE' },
  otherParticipant: { id: 2, name: 'Alex' },
  unreadCount: 0,
  isBuyer: true,
  isSeller: false,
};
const message = { id: 1, conversationId: 5, sender: conversation.otherParticipant, content: 'Still available', isRead: true, isOwnMessage: false, createdAt: '2026-01-01T00:00:00' };

const openChat = () => renderPage(<Chat />, { path: '/chat/:conversationId', url: '/chat/5' });

afterEach(() => vi.useRealTimers());

describe('Chat', () => {
  it('keeps the typed message when sending fails', async () => {
    mockApi({
      'GET /conversations/5/messages': { status: 200, data: [] },
      'GET /conversations/5': { status: 200, data: conversation },
      'POST /conversations/5/messages': { status: 500 },
    });
    openChat();
    await screen.findByText('Alex');

    await userEvent.type(screen.getByPlaceholderText('Type a message...'), 'Hello{Enter}');

    expect(await screen.findByText('Message not sent')).toBeVisible();
    expect(screen.getByPlaceholderText('Type a message...')).toHaveValue('Hello');
  });

  it('shows a failed load with a retry instead of an empty chat', async () => {
    let online = false;
    mockApi({
      'GET /conversations/5/messages': () => (online ? { status: 200, data: [message] } : { status: 500 }),
      'GET /conversations/5': { status: 200, data: conversation },
    });
    openChat();

    expect(await screen.findByText(/couldn't load this conversation/i)).toBeVisible();
    expect(screen.queryByText(/no messages yet/i)).not.toBeInTheDocument();

    online = true;
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }));

    expect(await screen.findByText('Still available')).toBeVisible();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('keeps the messages on screen when a later poll fails', async () => {
    vi.useFakeTimers();
    let online = true;
    mockApi({
      'GET /conversations/5/messages': () => (online ? { status: 200, data: [message] } : { status: 500 }),
      'GET /conversations/5': { status: 200, data: conversation },
    });
    openChat();
    await act(() => vi.advanceTimersByTimeAsync(100));

    online = false;
    await act(() => vi.advanceTimersByTimeAsync(3000));

    expect(screen.getByText('Still available')).toBeVisible();
    expect(screen.getByText(/can't be loaded right now/i)).toBeVisible();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('loads the details once, then asks only for newer messages', async () => {
    vi.useFakeTimers();
    const later = { ...message, id: 2, content: 'Are you there?' };
    const replies = [[message], [later], []];
    const server = mockApi({
      'GET /conversations/5/messages': () => ({ status: 200, data: replies.shift() ?? [] }),
      'GET /conversations/5': { status: 200, data: conversation },
    });
    openChat();
    await act(() => vi.advanceTimersByTimeAsync(9100));

    expect(server.calls('GET /conversations/5/messages').map(({ params }) => params.afterId)).toEqual([undefined, 1, 2, 2]);
    expect(server.calls('GET /conversations/5')).toHaveLength(1);
    expect(screen.getByText('Still available')).toBeVisible();
    expect(screen.getByText('Are you there?')).toBeVisible();
  });

  it('continues from the newest message by time, even when its id is smaller', async () => {
    vi.useFakeTimers();
    const first = { ...message, id: 30001 };
    const newer = { ...message, id: 12, content: 'Is it gone?', createdAt: '2026-01-01T00:00:05' };
    const replies = [[first], [newer], [first]];
    const server = mockApi({
      'GET /conversations/5/messages': () => ({ status: 200, data: replies.shift() ?? [] }),
      'GET /conversations/5': { status: 200, data: conversation },
    });
    openChat();
    await act(() => vi.advanceTimersByTimeAsync(9100));

    expect(server.calls('GET /conversations/5/messages').map(({ params }) => params.afterId)).toEqual([undefined, 30001, 12, 12]);
    expect(screen.getAllByText(/Still available|Is it gone/).map((el) => el.textContent)).toEqual(['Still available', 'Is it gone?']);
  });

  it('shows a message once when the backend ignores afterId, including one just sent', async () => {
    vi.useFakeTimers();
    const sent = { ...message, id: 2, content: 'I will take it', isOwnMessage: true };
    const saved = [message];
    const server = mockApi({
      'GET /conversations/5/messages': () => ({ status: 200, data: [...saved] }),
      'GET /conversations/5': { status: 200, data: conversation },
      'POST /conversations/5/messages': () => {
        saved.push(sent);
        return { status: 201, data: sent };
      },
    });
    openChat();
    await act(() => vi.advanceTimersByTimeAsync(100));

    fireEvent.change(screen.getByLabelText('Message'), { target: { value: 'I will take it' } });
    fireEvent.click(screen.getByRole('button', { name: 'Send message' }));
    await act(() => vi.advanceTimersByTimeAsync(100));
    expect(screen.getByText('I will take it')).toBeVisible();
    expect(server.calls('GET /conversations/5/messages')).toHaveLength(1);

    await act(() => vi.advanceTimersByTimeAsync(6000));
    expect(screen.getAllByText('I will take it')).toHaveLength(1);
    expect(screen.getAllByText('Still available')).toHaveLength(1);
  });

  it('pauses while the tab is hidden and catches up when it is visible again', async () => {
    vi.useFakeTimers();
    const server = mockApi({
      'GET /conversations/5/messages': { status: 200, data: [message] },
      'GET /conversations/5': { status: 200, data: conversation },
    });
    const polls = () => server.calls('GET /conversations/5/messages').length;
    const hidden = vi.spyOn(document, 'hidden', 'get').mockReturnValue(false);
    openChat();
    await act(() => vi.advanceTimersByTimeAsync(100));

    hidden.mockReturnValue(true);
    await act(() => vi.advanceTimersByTimeAsync(30_000));
    expect(polls()).toBe(1);

    hidden.mockReturnValue(false);
    await act(async () => void document.dispatchEvent(new Event('visibilitychange')));
    expect(polls()).toBe(2);
    hidden.mockRestore();
  });

  it('waits for a slow poll instead of starting another', async () => {
    vi.useFakeTimers();
    const server = mockApi({
      'GET /conversations/5/messages': () => new Promise((resolve) => setTimeout(() => resolve({ status: 200, data: [] }), 10_000)),
      'GET /conversations/5': { status: 200, data: conversation },
    });
    openChat();
    await act(() => vi.advanceTimersByTimeAsync(9500));

    expect(server.calls('GET /conversations/5/messages')).toHaveLength(1);
  });
});
