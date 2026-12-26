import React, { useState } from 'react';
import { isAxiosError } from 'axios';
import { Link, useNavigate } from 'react-router-dom';
import { Loader2 } from 'lucide-react';
import api from '@/api/client';
import { uploadPhotos } from '@/api/listings';
import { useAuthStore } from '@/store/authStore';
import { useToast } from '@/hooks/use-toast';
import { getErrorMessage } from '@/lib/errors';
import FormAlert from '@/components/FormAlert';
import ListingFormFields from '@/components/ListingFormFields';
import PhotoPicker from '@/components/PhotoPicker';
import { Button } from '@/components/ui/button';
import type { Listing, ListingRequest } from '@/types';

export default function CreateListing() {
  const navigate = useNavigate();
  const { user } = useAuthStore();
  const { toast } = useToast();
  /** Stays true after a success, so nothing can be sent twice while the next page opens. */
  const [saving, setSaving] = useState(false);
  const [photos, setPhotos] = useState<File[]>([]);
  /** Set once the listing exists but its photos failed to upload. */
  const [postedListing, setPostedListing] = useState<Listing | null>(null);
  const [photoError, setPhotoError] = useState('');
  const [formData, setFormData] = useState<ListingRequest>({
    title: '',
    description: '',
    price: 0,
    category: 'ELECTRONICS',
    condition: 'NEW',
  });

  /** Uploads the photos of a listing that has been posted, then opens it. */
  const uploadPhotosAndOpen = async (listing: Listing) => {
    try {
      if (photos.length > 0) await uploadPhotos(listing.id, photos);
      navigate(`/listings/${listing.slug}`);
    } catch (err) {
      // From here on the page only offers to upload the photos, so the listing can't be posted twice
      setPostedListing(listing);
      setPhotoError(getErrorMessage(err, 'Something went wrong while uploading. Please try again.'));
      setSaving(false);
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (saving) return;
    setSaving(true);

    try {
      const { data: listing } = await api.post<Listing>('/listings', formData);
      await uploadPhotosAndOpen(listing);
    } catch (err) {
      const noReply = isAxiosError(err) && !err.response;
      toast({
        variant: 'destructive',
        title: "Couldn't publish your listing",
        description: noReply
          ? 'We lost contact with the server. Check My Listings before trying again, in case it was posted.'
          : getErrorMessage(err),
      });
      setSaving(false);
    }
  };

  const handleRetryPhotos = async () => {
    if (!postedListing || saving) return;
    setSaving(true);
    setPhotoError('');
    await uploadPhotosAndOpen(postedListing);
  };

  if (!user?.emailVerified) {
    return (
      <div className="max-w-2xl mx-auto py-8">
        <h1 className="text-2xl font-semibold text-black mb-2">Verify your email first</h1>
        <p className="text-sm text-gray-500 mb-6">You need a verified email address before you can post a listing.</p>
        <Button asChild className="bg-black hover:bg-gray-800 text-white font-medium h-10">
          <Link to="/signup?step=verify">Verify email</Link>
        </Button>
      </div>
    );
  }

  if (postedListing) {
    return (
      <div className="max-w-2xl mx-auto py-8 space-y-6">
        <div>
          <h1 className="text-2xl font-semibold text-black mb-2">Your listing is posted, but the photos didn't upload</h1>
          <p className="text-sm text-gray-500">
            "{postedListing.title}" is live. You can try the photos again, or add them later from the edit page.
          </p>
        </div>
        <FormAlert>{photoError}</FormAlert>
        <PhotoPicker photos={photos} onChange={setPhotos} disabled={saving} />
        <div className="flex gap-2">
          <Button
            onClick={handleRetryPhotos}
            disabled={saving || photos.length === 0}
            className="flex-1 h-10 bg-black hover:bg-gray-800 text-white font-medium"
          >
            {saving ? <Loader2 className="animate-spin" /> : 'Try photos again'}
          </Button>
          <Button
            variant="outline"
            onClick={() => navigate(`/listings/${postedListing.slug}`)}
            disabled={saving}
            className="flex-1 h-10 border-gray-200 hover:bg-gray-50"
          >
            Continue to listing
          </Button>
        </div>
      </div>
    );
  }

  return (
    <div className="max-w-2xl mx-auto py-8">
      <h1 className="text-2xl font-semibold text-black mb-8">Create listing</h1>

      <form onSubmit={handleSubmit} className="space-y-8">
        <PhotoPicker photos={photos} onChange={setPhotos} disabled={saving} />

        <ListingFormFields value={formData} onChange={setFormData} />

        <Button
          type="submit"
          disabled={saving}
          className="w-full h-10 bg-black hover:bg-gray-800 text-white font-medium"
        >
          {saving ? <Loader2 className="animate-spin" /> : "Publish Listing"}
        </Button>
      </form>
    </div>
  );
}
