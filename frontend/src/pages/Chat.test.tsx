import { act, screen } from '@testing-library/react';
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
});
