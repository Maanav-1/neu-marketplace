import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it } from 'vitest';
import EditListing from '@/pages/EditListing';
import { useAuthStore } from '@/store/authStore';
import { photoFile, testListing, testUser } from '@/test/fixtures';
import { mockApi } from '@/test/mockApi';
import { renderPage } from '@/test/renderPage';

const listing = {
  ...testListing,
  images: [
    { id: 31, imageUrl: 'https://photos.example/front.jpg', displayOrder: 1 },
    { id: 32, imageUrl: 'https://photos.example/back.jpg', displayOrder: 2 },
  ],
};
const loadListing = { 'GET /listings/desk-lamp': { status: 200, data: listing } };

async function openPage() {
  renderPage(<EditListing />, { path: '/listings/:slug/edit', url: '/listings/desk-lamp/edit' });
  await screen.findByAltText('Saved photo 1');
}

beforeEach(() => useAuthStore.setState({ user: testUser, token: 'token' }));

describe('EditListing photos', () => {
  it('deletes a saved photo only after confirming', async () => {
    const server = mockApi({ ...loadListing, 'DELETE /images/31': { status: 200 } });
    await openPage();

    await userEvent.click(screen.getByRole('button', { name: 'Delete saved photo 1' }));
    await userEvent.click(screen.getByRole('button', { name: 'Cancel' }));
    expect(server.calls('DELETE /images/31')).toHaveLength(0);

    await userEvent.click(screen.getByRole('button', { name: 'Delete saved photo 1' }));
    await userEvent.click(screen.getByRole('button', { name: 'Delete photo' }));

    await waitFor(() => expect(screen.queryByAltText('Saved photo 2')).not.toBeInTheDocument());
    expect(screen.getByAltText('Saved photo 1')).toHaveAttribute('src', 'https://photos.example/back.jpg');
    expect(server.calls('DELETE /images/31')).toHaveLength(1);
  });

  it('keeps the photo and the other edits when deleting it fails', async () => {
    mockApi({ ...loadListing, 'DELETE /images/31': { status: 500 } });
    await openPage();
    await userEvent.type(screen.getByDisplayValue('Desk lamp'), ' (blue)');

    await userEvent.click(screen.getByRole('button', { name: 'Delete saved photo 1' }));
    await userEvent.click(screen.getByRole('button', { name: 'Delete photo' }));

    expect(await screen.findByText("Couldn't delete photo")).toBeVisible();
    expect(screen.getByAltText('Saved photo 2')).toBeInTheDocument();
    expect(screen.getByDisplayValue('Desk lamp (blue)')).toBeInTheDocument();
  });

  it('uploads new photos on save, and keeps them to retry if the upload fails', async () => {
    let uploadsWork = false;
    const server = mockApi({
      ...loadListing,
      'PUT /listings/7': { status: 200, data: listing },
      'POST /listings/7/images': () => (uploadsWork ? { status: 201, data: [] } : { status: 500 }),
    });
    await openPage();
    await userEvent.upload(screen.getByLabelText('Add photos'), photoFile('side.jpg'));
    expect(server.calls('POST /listings/7/images')).toHaveLength(0);

    await userEvent.click(screen.getByRole('button', { name: 'Save Changes' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(/details were saved, but the new photos didn't upload/i);
    expect(screen.getByAltText('side.jpg')).toBeVisible();

    uploadsWork = true;
    await userEvent.click(screen.getByRole('button', { name: 'Save Changes' }));

    expect(await screen.findByText('Opened /listings/desk-lamp')).toBeVisible();
  });

  it('allows five photos in total', async () => {
    mockApi(loadListing);
    await openPage();

    await userEvent.upload(screen.getByLabelText('Add photos'), ['a.jpg', 'b.jpg', 'c.jpg', 'd.jpg'].map((name) => photoFile(name)));

    expect(screen.getByRole('alert')).toHaveTextContent('up to 5 photos');
    expect(screen.queryByAltText('d.jpg')).not.toBeInTheDocument();
    expect(screen.queryByLabelText('Add photos')).not.toBeInTheDocument();
  });
});
