import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it } from 'vitest';
import ListingDetail from '@/pages/ListingDetail';
import ReportManagement from '@/pages/admin/ReportManagement';
import { useAuthStore } from '@/store/authStore';
import { testListing, testUser } from '@/test/fixtures';
import { mockApi } from '@/test/mockApi';
import { renderPage } from '@/test/renderPage';
import type { Report } from '@/types/report';

const bodies = (calls: { data?: string }[]) => calls.map(({ data }) => JSON.parse(data ?? 'null'));

describe('reporting a listing', () => {
  const someoneElse = { ...testUser, id: 2 };
  const openListing = async () => {
    renderPage(<ListingDetail />, { path: '/listings/:slug', url: '/listings/desk-lamp' });
    await screen.findByRole('heading', { name: 'Desk lamp' });
  };
  const listing = { 'GET /listings/desk-lamp': { status: 200, data: testListing } };

  it('sends the fields the backend expects', async () => {
    useAuthStore.setState({ user: someoneElse, token: 'token' });
    const server = mockApi({ ...listing, 'POST /reports': { status: 201 } });
    await openListing();

    await userEvent.click(screen.getByRole('button', { name: 'Report' }));
    await userEvent.selectOptions(screen.getByLabelText('Reason'), 'Suspected scam');
    await userEvent.type(screen.getByLabelText(/details/i), 'Asks for gift cards');
    await userEvent.click(screen.getByRole('button', { name: 'Send report' }));

    expect(await screen.findByText('Report sent')).toBeVisible();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(bodies(server.calls('POST /reports'))).toEqual([
      { reportType: 'LISTING', targetId: 7, reason: 'SCAM', description: 'Asks for gift cards' },
    ]);
  });

  it('shows why a report was refused and keeps the form', async () => {
    useAuthStore.setState({ user: someoneElse, token: 'token' });
    mockApi({ ...listing, 'POST /reports': { status: 400, data: { message: 'You have already reported this content' } } });
    await openListing();

    await userEvent.click(screen.getByRole('button', { name: 'Report' }));
    await userEvent.click(screen.getByRole('button', { name: 'Send report' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('You have already reported this content');
  });

  it.each([
    ['the owner', testUser],
    ['a visitor', null],
  ])('is not offered to %s', async (_name, user) => {
    useAuthStore.setState({ user, token: user && 'token' });
    mockApi(listing);
    await openListing();

    expect(screen.queryByRole('button', { name: 'Report' })).not.toBeInTheDocument();
  });
});

describe('managing reports', () => {
  const report: Report = {
    id: 40,
    reporter: { id: 3, name: 'Riley', email: 'riley@example.com' },
    reportType: 'LISTING',
    targetId: 7,
    reason: 'SCAM',
    reasonDisplayName: 'Suspected scam',
    description: 'Asks for gift cards',
    status: 'PENDING',
    reviewedBy: null,
    adminNotes: null,
    reviewedAt: null,
    createdAt: '2026-01-01T00:00:00',
  };
  const reportedUser = { id: 9, name: 'Jo', email: 'jo@example.com', role: 'USER', blocked: false };
  const REVIEW = 'PATCH /admin/reports/40/review';

  /** A server with one report. It leaves the pending list once it is reviewed, like the real one. */
  function serverWith(overrides: Partial<Report>, routes: Parameters<typeof mockApi>[0] = {}) {
    let current = { ...report, ...overrides };
    return mockApi({
      'GET /admin/reports': ({ params }) => {
        const content = params.status && params.status !== current.status ? [] : [current];
        return { status: 200, data: { content, totalPages: 1, last: true } };
      },
      // The listing is on the second page
      'GET /admin/listings': ({ params }) => ({
        status: 200,
        data: { content: [{ ...testListing, id: params.page === 1 ? 7 : 100 }], last: params.page === 1 },
      }),
      'GET /listings/desk-lamp': { status: 200, data: { ...testListing, seller: { id: 5, name: 'Sam' } } },
      'GET /admin/users/9': { status: 200, data: reportedUser },
      [REVIEW]: ({ data }) => {
        current = { ...current, status: JSON.parse(data).status };
        return { status: 200, data: current };
      },
      ...routes,
    });
  }

  const openReports = async (text: string | RegExp) => {
    renderPage(<ReportManagement />);
    await screen.findByText(text);
  };
  const buttons = () => within(screen.getByRole('list', { name: 'Reports' })).queryAllByRole('button').map((button) => button.textContent?.trim());

  beforeEach(() => useAuthStore.setState({ user: { ...testUser, role: 'ADMIN' }, token: 'token' }));

  it('shows the report and links to the listing', async () => {
    serverWith({});
    await openReports('Listing: Desk lamp');

    expect(screen.getByText('Suspected scam')).toBeVisible();
    expect(screen.getByText('Asks for gift cards')).toBeVisible();
    expect(screen.getByText(/Riley \(riley@example.com\)/)).toBeVisible();
    expect(screen.getByRole('link', { name: 'View listing' })).toHaveAttribute('href', '/listings/desk-lamp');
  });

  it('dismisses a report', async () => {
    const server = serverWith({});
    await openReports('Listing: Desk lamp');

    await userEvent.click(screen.getByRole('button', { name: 'Dismiss' }));

    expect(await screen.findByText('No pending reports')).toBeVisible();
    expect(bodies(server.calls(REVIEW))).toEqual([{ status: 'DISMISSED' }]);
  });

  it('deletes the listing after confirming, then closes the report', async () => {
    const server = serverWith({}, { 'DELETE /admin/listings/7': { status: 200 } });
    await openReports('Listing: Desk lamp');

    await userEvent.click(screen.getByRole('button', { name: 'Delete listing' }));
    expect(server.calls('DELETE /admin/listings/7')).toHaveLength(0);
    await userEvent.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Delete listing' }));

    expect(await screen.findByText('No pending reports')).toBeVisible();
    expect(server.calls('DELETE /admin/listings/7')).toHaveLength(1);
    expect(bodies(server.calls(REVIEW))).toEqual([{ status: 'ACTION_TAKEN' }]);
  });

  it('blocks the seller of the listing', async () => {
    const server = serverWith({}, { 'POST /admin/users/5/block': { status: 200 } });
    await openReports('Listing: Desk lamp');

    await userEvent.click(screen.getByRole('button', { name: 'Block seller' }));
    await userEvent.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Block seller' }));

    expect(await screen.findByText('No pending reports')).toBeVisible();
    expect(bodies(server.calls('POST /admin/users/5/block'))).toEqual([{ reason: 'Reported: Suspected scam' }]);
  });

  it('leaves the report open when the action fails', async () => {
    const server = serverWith({}, { 'DELETE /admin/listings/7': { status: 500 } });
    await openReports('Listing: Desk lamp');

    await userEvent.click(screen.getByRole('button', { name: 'Delete listing' }));
    await userEvent.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Delete listing' }));

    expect(await screen.findByText("Couldn't update the report")).toBeVisible();
    await waitFor(() => expect(screen.getByRole('button', { name: 'Dismiss' })).toBeEnabled());
    expect(server.calls(REVIEW)).toHaveLength(0);
  });

  it.each<[string, Partial<Report>, string, string[]]>([
    ['a listing', {}, 'Listing: Desk lamp', ['Delete listing', 'Block seller', 'Dismiss', 'Mark reviewed']],
    ['a user', { reportType: 'USER', targetId: 9 }, 'User: Jo (jo@example.com)', ['Block user', 'Dismiss', 'Mark reviewed']],
    ['a message', { reportType: 'MESSAGE', targetId: 12 }, 'Message #12', ['Dismiss', 'Mark reviewed']],
    ['a purged listing', { targetId: 8 }, 'Listing #8 (no longer exists)', ['Dismiss', 'Mark reviewed']],
  ])('only offers what applies to %s', async (_name, overrides, target, expected) => {
    serverWith(overrides);
    await openReports(target);

    expect(buttons()).toEqual(expected);
  });

  it('offers no actions on a reviewed report', async () => {
    serverWith({ status: 'DISMISSED', reviewedBy: { id: 1, name: 'Sam' }, reviewedAt: '2026-01-02T00:00:00' });
    await openReports('No pending reports');

    await userEvent.click(screen.getByRole('button', { name: 'All' }));

    expect(await screen.findByText(/Reviewed by Sam/)).toBeVisible();
    expect(buttons()).toEqual([]);
  });
});
