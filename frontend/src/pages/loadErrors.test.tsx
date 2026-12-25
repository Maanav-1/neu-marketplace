import type { ReactElement } from 'react';
import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it } from 'vitest';
import Home from '@/pages/Home';
import Inbox from '@/pages/Inbox';
import MyListings from '@/pages/MyListings';
import SavedListings from '@/pages/SavedListings';
import ReportManagement from '@/pages/admin/ReportManagement';
import UserManagement from '@/pages/admin/UserManagement';
import { useAuthStore } from '@/store/authStore';
import { testListing, testUser } from '@/test/fixtures';
import { mockApi } from '@/test/mockApi';
import { renderPage } from '@/test/renderPage';

beforeEach(() => useAuthStore.setState({ user: testUser, token: 'token' }));

const emptyPage = { content: [], last: true };
const pages: [string, ReactElement, string, unknown, RegExp][] = [
  ['Home', <Home />, 'GET /listings', emptyPage, /no items found/i],
  ['Inbox', <Inbox />, 'GET /conversations', [], /no conversations/i],
  ['MyListings', <MyListings />, 'GET /users/1/listings', [], /no listings yet/i],
  ['SavedListings', <SavedListings />, 'GET /saved', [], /no saved items/i],
  ['UserManagement', <UserManagement />, 'GET /admin/users', emptyPage, /no users found/i],
  ['ReportManagement', <ReportManagement />, 'GET /admin/reports', emptyPage, /no pending reports/i],
];

describe('a page that fails to load', () => {
  it.each(pages)('%s says so instead of looking empty, and can be retried', async (_name, page, route, emptyData, emptyText) => {
    let online = false;
    mockApi({ [route]: () => (online ? { status: 200, data: emptyData } : { status: 500 }) });
    renderPage(page);

    expect(await screen.findByRole('alert')).toHaveTextContent(/couldn't load/i);
    expect(screen.queryByText(emptyText)).not.toBeInTheDocument();

    online = true;
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }));

    expect(await screen.findByText(emptyText)).toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });
});

it('asks for the same page again after "Load More" fails on the home page', async () => {
  let online = true;
  const server = mockApi({
    'GET /listings': ({ params }) =>
      online
        ? { status: 200, data: { content: [{ ...testListing, id: params.page, title: `Item ${params.page}` }], last: false } }
        : { status: 500 },
  });
  renderPage(<Home />);
  await screen.findByText('Item 0');

  online = false;
  await userEvent.click(screen.getByRole('button', { name: 'Load More' }));
  expect(await screen.findByText("Couldn't load more")).toBeVisible();
  expect(screen.getByText('Item 0')).toBeInTheDocument();

  online = true;
  await userEvent.click(screen.getByRole('button', { name: 'Load More' }));
  expect(await screen.findByText('Item 1')).toBeInTheDocument();
  expect(server.calls('GET /listings').map(({ params }) => params.page)).toEqual([0, 1, 1]);
});
