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
import PhotoPicker from '@/components/PhotoPicker';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import type { Listing } from '@/types';
import type { Category, Condition, ListingRequest } from '@/types/listing';

const CATEGORIES: { value: Category; label: string }[] = [
  { value: 'FURNITURE', label: 'Furniture' },
  { value: 'ELECTRONICS', label: 'Electronics' },
  { value: 'TEXTBOOKS', label: 'Textbooks' },
  { value: 'CLOTHING', label: 'Clothing' },
  { value: 'BIKES', label: 'Bikes & Scooters' },
  { value: 'KITCHEN', label: 'Kitchen' },
  { value: 'FREE_STUFF', label: 'Free Stuff' },
  { value: 'OTHER', label: 'Other' },
];

const CONDITIONS: { value: Condition; label: string }[] = [
  { value: 'NEW', label: 'New' },
  { value: 'LIKE_NEW', label: 'Like New' },
  { value: 'GOOD', label: 'Good' },
  { value: 'FAIR', label: 'Fair' },
  { value: 'POOR', label: 'Poor' },
];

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
        <Link to="/signup?step=verify">
          <Button className="bg-black hover:bg-gray-800 text-white font-medium h-10">Verify email</Button>
        </Link>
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

        {/* Title & Price */}
        <div className="grid grid-cols-4 gap-4">
          <div className="col-span-3 space-y-1.5">
            <label className="text-sm font-medium text-gray-700">Title</label>
            <Input
              placeholder="What are you selling?"
              className="bg-white border-gray-200 h-10 focus:border-gray-400 focus:ring-0"
              value={formData.title}
              onChange={(e) => setFormData({ ...formData, title: e.target.value })}
              required
            />
          </div>
          <div className="space-y-1.5">
            <label className="text-sm font-medium text-gray-700">Price</label>
            <div className="relative">
              <span className="absolute left-3 top-1/2 -translate-y-1/2 text-gray-400 text-sm">$</span>
              <Input
                type="number"
                min="0"
                step="0.01"
                placeholder="0"
                className="bg-white border-gray-200 h-10 pl-7 focus:border-gray-400 focus:ring-0"
                value={formData.price}
                onChange={(e) => {
                  const parsed = parseFloat(e.target.value);
                  setFormData({ ...formData, price: isNaN(parsed) ? 0 : parsed });
                }}
                required
              />
            </div>
          </div>
        </div>

        {/* Category & Condition */}
        <div className="grid grid-cols-2 gap-4">
          <div className="space-y-1.5">
            <label className="text-sm font-medium text-gray-700">Category</label>
            <Select
              value={formData.category}
              onValueChange={(value) => setFormData({ ...formData, category: value as Category })}
            >
              <SelectTrigger>
                <SelectValue placeholder="Select category" />
              </SelectTrigger>
              <SelectContent>
                {CATEGORIES.map(cat => (
                  <SelectItem key={cat.value} value={cat.value}>{cat.label}</SelectItem>
                ))}
              </SelectContent>
            </Select>
          </div>
          <div className="space-y-1.5">
            <label className="text-sm font-medium text-gray-700">Condition</label>
            <Select
              value={formData.condition}
              onValueChange={(value) => setFormData({ ...formData, condition: value as Condition })}
            >
              <SelectTrigger>
                <SelectValue placeholder="Select condition" />
              </SelectTrigger>
              <SelectContent>
                {CONDITIONS.map(cond => (
                  <SelectItem key={cond.value} value={cond.value}>{cond.label}</SelectItem>
                ))}
              </SelectContent>
            </Select>
          </div>
        </div>

        {/* Description */}
        <div className="space-y-1.5">
          <label className="text-sm font-medium text-gray-700">Description</label>
          <textarea
            className="w-full min-h-[120px] p-3 rounded-lg bg-white border border-gray-200 text-sm focus:border-gray-400 focus:ring-0 focus:outline-none resize-none"
            placeholder="Describe your item..."
            value={formData.description}
            onChange={(e) => setFormData({ ...formData, description: e.target.value })}
          />
        </div>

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