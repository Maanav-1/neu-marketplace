import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, expect, it } from 'vitest';
import Profile from '@/pages/Profile';
import { useAuthStore } from '@/store/authStore';
import { testUser } from '@/test/fixtures';
import { mockApi } from '@/test/mockApi';
import { renderPage } from '@/test/renderPage';

const profile = { ...testUser, phone: '617-555-0100' };

beforeEach(() => useAuthStore.getState().setAuth(testUser, 'token'));

const save = () => userEvent.click(screen.getByRole('button', { name: 'Save Changes' }));

it('shows the stored phone number and does not send it unless it was edited', async () => {
  const server = mockApi({ 'GET /users/me': { status: 200, data: profile }, 'PUT /users/me': { status: 200, data: profile } });
  renderPage(<Profile />);
  await waitFor(() => expect(screen.getByLabelText('Phone')).toHaveValue('617-555-0100'));

  await save();

  await screen.findByText('Saved');
  expect(JSON.parse(server.calls('PUT /users/me')[0].data)).toEqual({ name: 'Sam' });
  expect(screen.getByLabelText('Phone')).toHaveValue('617-555-0100');
});

it('lets the phone number be cleared on purpose', async () => {
  const server = mockApi({
    'GET /users/me': { status: 200, data: profile },
    'PUT /users/me': { status: 200, data: { ...profile, phone: '' } },
  });
  renderPage(<Profile />);
  await waitFor(() => expect(screen.getByLabelText('Phone')).toHaveValue('617-555-0100'));

  await userEvent.clear(screen.getByLabelText('Phone'));
  await save();

  await screen.findByText('Saved');
  expect(JSON.parse(server.calls('PUT /users/me')[0].data)).toEqual({ name: 'Sam', phone: '' });
});

it('does not erase the number when the profile could not be loaded', async () => {
  const server = mockApi({ 'GET /users/me': { status: 500 }, 'PUT /users/me': { status: 200, data: profile } });
  renderPage(<Profile />);
  await waitFor(() => expect(screen.getByLabelText('Phone')).toBeEnabled());

  await save();

  await screen.findByText('Saved');
  expect(JSON.parse(server.calls('PUT /users/me')[0].data)).toEqual({ name: 'Sam' });
});
