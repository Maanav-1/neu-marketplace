import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it } from 'vitest';
import CreateListing from '@/pages/CreateListing';
import { useAuthStore } from '@/store/authStore';
import { photoFile, testListing, testUser } from '@/test/fixtures';
import { mockApi } from '@/test/mockApi';
import { renderPage } from '@/test/renderPage';

const openPage = () => renderPage(<CreateListing />, { path: '/create' });
const photoNames = (body: FormData) => body.getAll('files').map((file) => (file as File).name);

beforeEach(() => useAuthStore.setState({ user: testUser, token: 'token' }));

describe('CreateListing', () => {
  it('only uploads the photos again when the first upload fails', async () => {
    let uploadsWork = false;
    const server = mockApi({
      'POST /listings': { status: 201, data: testListing },
      'POST /listings/7/images': () => (uploadsWork ? { status: 201, data: [] } : { status: 500 }),
    });
    openPage();
    await userEvent.type(screen.getByPlaceholderText('What are you selling?'), 'Desk lamp');
    await userEvent.upload(screen.getByLabelText('Add photos'), photoFile('lamp.jpg'));
    await userEvent.click(screen.getByRole('button', { name: 'Publish Listing' }));

    expect(await screen.findByText(/your listing is posted, but the photos didn't upload/i)).toBeVisible();
    expect(screen.queryByRole('button', { name: 'Publish Listing' })).not.toBeInTheDocument();

    uploadsWork = true;
    await userEvent.click(screen.getByRole('button', { name: 'Try photos again' }));

    expect(await screen.findByText('Opened /listings/desk-lamp')).toBeVisible();
    expect(server.calls('POST /listings')).toHaveLength(1);
    expect(server.calls('POST /listings/7/images').map(({ data }) => photoNames(data))).toEqual([['lamp.jpg'], ['lamp.jpg']]);
  });

  it('can continue to the listing without the photos', async () => {
    mockApi({ 'POST /listings': { status: 201, data: testListing }, 'POST /listings/7/images': { status: 413 } });
    openPage();
    await userEvent.type(screen.getByPlaceholderText('What are you selling?'), 'Desk lamp');
    await userEvent.upload(screen.getByLabelText('Add photos'), photoFile('lamp.jpg'));
    await userEvent.click(screen.getByRole('button', { name: 'Publish Listing' }));

    await userEvent.click(await screen.findByRole('button', { name: 'Continue to listing' }));

    expect(screen.getByText('Opened /listings/desk-lamp')).toBeVisible();
  });

  it('posts once when the button is double-clicked', async () => {
    const server = mockApi({ 'POST /listings': { status: 201, data: testListing } });
    openPage();
    await userEvent.type(screen.getByPlaceholderText('What are you selling?'), 'Desk lamp');
    await userEvent.dblClick(screen.getByRole('button', { name: 'Publish Listing' }));

    expect(await screen.findByText('Opened /listings/desk-lamp')).toBeVisible();
    expect(server.calls('POST /listings')).toHaveLength(1);
  });

  it('keeps the form and shows the reason when the listing is rejected', async () => {
    const message = 'Please verify your email before posting a listing.';
    mockApi({ 'POST /listings': { status: 403, data: { message } } });
    openPage();
    await userEvent.type(screen.getByPlaceholderText('What are you selling?'), 'Desk lamp');
    await userEvent.click(screen.getByRole('button', { name: 'Publish Listing' }));

    expect(await screen.findByText(message)).toBeVisible();
    expect(screen.getByPlaceholderText('What are you selling?')).toHaveValue('Desk lamp');
  });

  it('asks unverified users to verify before showing the form', () => {
    useAuthStore.setState({ user: { ...testUser, emailVerified: false } });
    openPage();

    expect(screen.getByRole('link', { name: 'Verify email' })).toHaveAttribute('href', '/signup?step=verify');
    expect(screen.queryByRole('button', { name: 'Publish Listing' })).not.toBeInTheDocument();
  });

  it('explains a photo that cannot be added, and releases previews that are removed', async () => {
    openPage();
    const input = screen.getByLabelText('Add photos');
    await userEvent.upload(input, [photoFile('ok.jpg'), photoFile('huge.jpg', 'image/jpeg', 6 * 1024 * 1024)]);

    expect(screen.getByRole('alert')).toHaveTextContent('huge.jpg is larger than 5 MB.');
    expect(screen.getByAltText('ok.jpg')).toHaveAttribute('src', 'blob:preview');

    await userEvent.click(screen.getByRole('button', { name: 'Remove ok.jpg' }));

    expect(screen.queryByAltText('ok.jpg')).not.toBeInTheDocument();
    expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:preview');
  });
});
