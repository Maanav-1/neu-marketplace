import React, { useCallback, useState } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { Loader2, Save, Trash2, CheckCircle, ArrowLeft } from 'lucide-react';
import api from '@/api/client';
import { fetchListing, uploadPhotos } from '@/api/listings';
import { useAuthStore } from '@/store/authStore';
import { useLoad } from '@/hooks/useLoad';
import { useToast } from '@/hooks/use-toast';
import { getErrorMessage } from '@/lib/errors';
import ConfirmDialog from '@/components/ConfirmDialog';
import FormAlert from '@/components/FormAlert';
import ListingFormFields from '@/components/ListingFormFields';
import LoadError from '@/components/LoadError';
import PhotoPicker from '@/components/PhotoPicker';
import Spinner from '@/components/Spinner';
import { Button } from '@/components/ui/button';
import type { Listing, ListingImage, ListingRequest } from '@/types';

export default function EditListing() {
  const { slug = '' } = useParams<{ slug: string }>();
  const { user } = useAuthStore();
  const loadListing = useCallback(() => fetchListing(slug), [slug]);
  const { data: listing, error, loading, reload } = useLoad(loadListing, "We couldn't load this listing. Please try again.");

  if (loading) return <Spinner />;

  return (
    <div className="max-w-2xl mx-auto py-8">
      {!listing ? (
        <LoadError message={error} onRetry={reload} />
      ) : listing.seller.id !== user?.id ? (
        <p className="text-center py-16 text-gray-600 font-medium">You can only edit your own listings.</p>
      ) : (
        <EditListingForm listing={listing} />
      )}
    </div>
  );
}

function EditListingForm({ listing }: { listing: Listing }) {
  const navigate = useNavigate();
  const { toast } = useToast();

  const [saving, setSaving] = useState(false);
  const [saveError, setSaveError] = useState('');
  const [savedPhotos, setSavedPhotos] = useState(listing.images);
  const [newPhotos, setNewPhotos] = useState<File[]>([]);
  const [deletingPhoto, setDeletingPhoto] = useState(false);
  const [formData, setFormData] = useState<ListingRequest>({
    title: listing.title,
    description: listing.description ?? '',
    price: listing.price,
    category: listing.category,
    condition: listing.condition,
  });

  const handleUpdate = async (e: React.FormEvent) => {
    e.preventDefault();
    if (saving) return;
    setSaving(true);
    setSaveError('');

    let detailsSaved = false;
    try {
      await api.put(`/listings/${listing.id}`, formData);
      detailsSaved = true;
      if (newPhotos.length > 0) await uploadPhotos(listing.id, newPhotos);
      toast({ title: "Saved", description: "Changes applied." });
      navigate(`/listings/${listing.slug}`);
    } catch (err) {
      const reason = getErrorMessage(err);
      setSaveError(detailsSaved ? `Your details were saved, but the new photos didn't upload. ${reason}` : `Your changes weren't saved. ${reason}`);
      setSaving(false); // Not after a success, so photos can't be sent twice while the listing opens
    }
  };

  const handleDeletePhoto = async (photo: ListingImage) => {
    setDeletingPhoto(true);
    try {
      await api.delete(`/images/${photo.id}`);
      setSavedPhotos((current) => current.filter(({ id }) => id !== photo.id));
      toast({ title: "Photo deleted" });
    } catch (err) {
      toast({ variant: "destructive", title: "Couldn't delete photo", description: getErrorMessage(err) });
    } finally {
      setDeletingPhoto(false);
    }
  };

  const handleDelete = async () => {
    try {
      await api.delete(`/listings/${listing.id}`);
      toast({ title: "Deleted" });
      navigate('/my-listings');
    } catch (err) {
      toast({ variant: "destructive", title: "Couldn't delete listing", description: getErrorMessage(err) });
    }
  };

  const handleMarkAsSold = async () => {
    try {
      await api.patch(`/listings/${listing.id}/sold`);
      toast({ title: "Marked as sold" });
      navigate('/my-listings');
    } catch (err) {
      toast({ variant: "destructive", title: "Couldn't mark as sold", description: getErrorMessage(err) });
    }
  };

  return (
    <>
      <button onClick={() => navigate(-1)} className="flex items-center gap-1.5 text-sm text-gray-500 hover:text-black mb-6 transition-colors">
        <ArrowLeft size={14} /> Back
      </button>

      <h1 className="text-2xl font-semibold text-black mb-8">Edit Listing</h1>

      <form onSubmit={handleUpdate} className="space-y-6">
        <PhotoPicker
          photos={newPhotos}
          onChange={setNewPhotos}
          savedPhotos={savedPhotos}
          onDeleteSaved={handleDeletePhoto}
          hint="New photos are added when you save. Deleting a saved photo happens right away."
          disabled={saving || deletingPhoto}
        />

        <ListingFormFields value={formData} onChange={setFormData} />

        <FormAlert>{saveError}</FormAlert>
        <Button type="submit" disabled={saving || deletingPhoto} className="w-full bg-black hover:bg-gray-800 text-white font-medium h-10">
          {saving ? <Loader2 className="animate-spin h-4 w-4" /> : <><Save size={14} className="mr-1.5" /> Save Changes</>}
        </Button>
      </form>

      {/* Quick Actions */}
      <div className="mt-8 pt-6 border-t border-gray-200 space-y-3">
        <p className="text-xs font-medium text-gray-500 uppercase tracking-wide">Actions</p>
        <div className="flex gap-2">
          <Button
            variant="outline"
            className="flex-1 h-9 text-sm border-gray-200 hover:bg-gray-50"
            onClick={handleMarkAsSold}
          >
            <CheckCircle size={14} className="mr-1.5" /> Mark Sold
          </Button>
          <ConfirmDialog
            trigger={
              <Button variant="outline" className="flex-1 h-9 text-sm border-gray-200 text-red-600 hover:bg-red-50">
                <Trash2 size={14} className="mr-1.5" /> Delete
              </Button>
            }
            title="Delete listing?"
            description="This cannot be undone."
            confirmLabel="Delete"
            onConfirm={handleDelete}
            destructive
          />
        </div>
      </div>
    </>
  );
}
