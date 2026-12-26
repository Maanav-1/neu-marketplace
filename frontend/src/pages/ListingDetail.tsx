import { useCallback, useState } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import {
  MessageSquare,
  Heart,
  Clock,
  User as UserIcon,
  Loader2,
  Edit,
  Trash2,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Shield
} from 'lucide-react';
import { isAxiosError } from 'axios';
import api from '@/api/client';
import { fetchListing } from '@/api/listings';
import { useAuthStore } from '@/store/authStore';
import { useLoad } from '@/hooks/useLoad';
import { useToast } from '@/hooks/use-toast';
import { getErrorMessage } from '@/lib/errors';
import { formatPrice } from '@/lib/utils';
import ConfirmDialog from '@/components/ConfirmDialog';
import LoadError from '@/components/LoadError';
import ReportModal from '@/components/ReportModal';
import Spinner from '@/components/Spinner';
import { Button } from '@/components/ui/button';
import NotFound from '@/pages/NotFound';

export default function ListingDetail() {
  const { slug = '' } = useParams<{ slug: string }>();
  const navigate = useNavigate();
  const { user } = useAuthStore();
  const { toast } = useToast();

  const loadListing = useCallback(async () => {
    try {
      return await fetchListing(slug);
    } catch (err) {
      if (isAxiosError(err) && err.response?.status === 404) return null;
      throw err;
    }
  }, [slug]);
  const {
    data: listing,
    error,
    loading,
    reload,
    setData: setListing,
  } = useLoad(loadListing, "We couldn't load this listing. Please try again.");

  const [currentImage, setCurrentImage] = useState(0);
  const [isSaving, setIsSaving] = useState(false);
  const [isMessaging, setIsMessaging] = useState(false);
  const [isDeleting, setIsDeleting] = useState(false);
  const [isMarkingSold, setIsMarkingSold] = useState(false);

  if (loading) return <Spinner />;
  if (error) {
    return (
      <div className="max-w-5xl mx-auto">
        <LoadError message={error} onRetry={reload} />
      </div>
    );
  }
  if (!listing) return <NotFound title="Listing not found" message="It may have been sold or removed." />;

  const handleToggleSave = async () => {
    if (!user) return navigate('/login');
    setIsSaving(true);
    try {
      if (listing.isSaved) {
        await api.delete(`/saved/${listing.id}`);
        setListing({ ...listing, isSaved: false });
      } else {
        await api.post(`/saved/${listing.id}`);
        setListing({ ...listing, isSaved: true });
      }
    } catch (err) {
      toast({ variant: "destructive", title: listing.isSaved ? "Couldn't remove from saved" : "Couldn't save", description: getErrorMessage(err) });
    } finally {
      setIsSaving(false);
    }
  };

  const handleStartChat = async () => {
    if (!user) return navigate('/login');
    if (!user.emailVerified) {
      return toast({ title: "Verification Required", description: "Please verify your email to chat." });
    }
    setIsMessaging(true);
    try {
      const { data } = await api.post(`/conversations?listingId=${listing.id}`);
      navigate(`/chat/${data.id}`);
    } catch (err) {
      toast({ variant: "destructive", title: "Couldn't start chat", description: getErrorMessage(err) });
    } finally {
      setIsMessaging(false);
    }
  };

  const handleDelete = async () => {
    setIsDeleting(true);
    try {
      await api.delete(`/listings/${listing.id}`);
      toast({ title: "Deleted", description: "Listing removed." });
      navigate('/my-listings');
    } catch (err) {
      toast({ variant: "destructive", title: "Couldn't delete listing", description: getErrorMessage(err) });
    } finally {
      setIsDeleting(false);
    }
  };

  const handleAdminDelete = async () => {
    setIsDeleting(true);
    try {
      await api.delete(`/admin/listings/${listing.id}`);
      toast({ title: "Deleted", description: "Listing removed by admin." });
      navigate('/');
    } catch (err) {
      toast({ variant: "destructive", title: "Couldn't delete listing", description: getErrorMessage(err) });
    } finally {
      setIsDeleting(false);
    }
  };

  const handleMarkAsSold = async () => {
    setIsMarkingSold(true);
    try {
      await api.patch(`/listings/${listing.id}/sold`);
      setListing({ ...listing, status: 'SOLD' });
      toast({ title: "Success", description: "Item marked as sold!" });
    } catch (err) {
      toast({ variant: "destructive", title: "Couldn't mark as sold", description: getErrorMessage(err) });
    } finally {
      setIsMarkingSold(false);
    }
  };

  const photo = listing.images[currentImage];
  const isOwner = user?.id === listing.seller.id;

  return (
    <div className="max-w-5xl mx-auto">
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-12">
        {/* Gallery */}
        <div className="space-y-3">
          <div className="relative aspect-square rounded-lg overflow-hidden bg-gray-100 border border-gray-200">
            {photo ? (
              <img
                src={photo.imageUrl}
                fetchPriority="high"
                className={`object-cover w-full h-full ${listing.status === 'SOLD' ? 'grayscale opacity-60' : ''}`}
                alt={listing.title}
              />
            ) : (
              <div className="flex items-center justify-center h-full text-gray-500 text-sm">No Image</div>
            )}

            {/* SOLD overlay */}
            {listing.status === 'SOLD' && (
              <div className="absolute inset-0 bg-black/40 flex items-center justify-center">
                <span className="text-white font-semibold text-lg tracking-wide">SOLD</span>
              </div>
            )}

            {/* Image Navigation */}
            {listing.images.length > 1 && (
              <>
                <button
                  aria-label="Previous photo"
                  className="absolute left-2 top-1/2 -translate-y-1/2 h-8 w-8 rounded-full bg-white/90 hover:bg-white flex items-center justify-center shadow-sm transition-colors"
                  onClick={() => setCurrentImage(prev => (prev === 0 ? listing.images.length - 1 : prev - 1))}
                >
                  <ChevronLeft size={16} />
                </button>
                <button
                  aria-label="Next photo"
                  className="absolute right-2 top-1/2 -translate-y-1/2 h-8 w-8 rounded-full bg-white/90 hover:bg-white flex items-center justify-center shadow-sm transition-colors"
                  onClick={() => setCurrentImage(prev => (prev === listing.images.length - 1 ? 0 : prev + 1))}
                >
                  <ChevronRight size={16} />
                </button>
              </>
            )}
          </div>

          {/* Thumbnails */}
          {listing.images.length > 1 && (
            <div className="flex gap-2 overflow-x-auto">
              {listing.images.map((img, i) => (
                <button
                  key={img.id}
                  onClick={() => setCurrentImage(i)}
                  aria-label={`Show photo ${i + 1}`}
                  aria-current={currentImage === i}
                  className={`h-14 w-14 rounded overflow-hidden border-2 shrink-0 transition-all ${currentImage === i
                    ? 'border-black'
                    : 'border-gray-200 opacity-60 hover:opacity-100'
                    }`}
                >
                  <img src={img.imageUrl} loading="lazy" className="object-cover w-full h-full" alt="" />
                </button>
              ))}
            </div>
          )}
        </div>

        {/* Info */}
        <div className="space-y-6">
          {/* Badges */}
          <div className="flex items-center gap-2 flex-wrap">
            <span className="text-xs text-gray-500 bg-gray-100 px-2 py-1 rounded">
              {listing.categoryDisplayName}
            </span>
            <span className="text-xs text-gray-500 bg-gray-100 px-2 py-1 rounded">
              {listing.conditionDisplayName}
            </span>
          </div>

          {/* Title & Price */}
          <div>
            <h1 className="text-2xl font-semibold text-black">{listing.title}</h1>
            <p className="text-2xl font-semibold text-black mt-2">{formatPrice(listing.price)}</p>
          </div>

          {/* Seller Card */}
          <div className="p-4 bg-gray-50 border border-gray-200 rounded-lg">
            <div className="flex items-center gap-3">
              <div className="h-10 w-10 rounded-full bg-gray-200 flex items-center justify-center overflow-hidden">
                {listing.seller.profilePicUrl ? (
                  <img src={listing.seller.profilePicUrl} className="object-cover h-full w-full" alt="" />
                ) : (
                  <UserIcon size={18} className="text-gray-500" />
                )}
              </div>
              <div>
                <p className="text-sm font-medium text-black">{listing.seller.name}</p>
                <p className="text-xs text-gray-500">Seller</p>
              </div>
            </div>
          </div>

          {/* Owner Controls */}
          {isOwner && (
            <div className="p-4 bg-gray-50 border border-gray-200 rounded-lg space-y-3">
              <p className="text-xs font-medium text-gray-500 uppercase tracking-wide">Manage</p>
              <div className="flex gap-2">
                <Button
                  variant="outline"
                  className="flex-1 h-9 text-sm border-gray-200 hover:bg-gray-100"
                  onClick={() => navigate(`/listings/${listing.slug}/edit`)}
                >
                  <Edit size={14} className="mr-1.5" /> Edit
                </Button>
                <ConfirmDialog
                  trigger={
                    <Button variant="outline" className="flex-1 h-9 text-sm text-red-600 border-gray-200 hover:bg-red-50" disabled={isDeleting}>
                      <Trash2 size={14} className="mr-1.5" /> {isDeleting ? "Deleting..." : "Delete"}
                    </Button>
                  }
                  title="Delete this listing?"
                  description="This action cannot be undone."
                  confirmLabel="Delete"
                  onConfirm={handleDelete}
                  destructive
                />
              </div>
              {listing.status !== 'SOLD' && (
                <Button
                  className="w-full h-9 text-sm bg-black hover:bg-gray-800 text-white"
                  onClick={handleMarkAsSold}
                  disabled={isMarkingSold}
                >
                  {isMarkingSold ? <Loader2 className="animate-spin mr-1.5" size={14} /> : <CheckCircle2 size={14} className="mr-1.5" />}
                  Mark as Sold
                </Button>
              )}
            </div>
          )}

          {/* Admin Controls */}
          {user?.role === 'ADMIN' && !isOwner && (
            <div className="p-4 bg-gray-50 border border-gray-200 rounded-lg space-y-3">
              <p className="text-xs font-medium text-gray-500 uppercase tracking-wide flex items-center gap-1">
                <Shield size={12} /> Admin Actions
              </p>
              <ConfirmDialog
                trigger={
                  <Button variant="outline" className="w-full h-9 text-sm text-red-600 border-gray-200 hover:bg-red-50" disabled={isDeleting}>
                    <Trash2 size={14} className="mr-1.5" /> {isDeleting ? "Deleting..." : "Delete Listing"}
                  </Button>
                }
                title="Admin Delete?"
                description="Are you sure you want to delete this listing? This action cannot be undone."
                confirmLabel="Delete"
                onConfirm={handleAdminDelete}
                destructive
              />
            </div>
          )}

          {/* Description */}
          <div className="space-y-2">
            <h3 className="text-xs font-medium text-gray-500 uppercase tracking-wide">Description</h3>
            <p className="text-gray-700 text-sm leading-relaxed whitespace-pre-wrap">
              {listing.description || "No description provided."}
            </p>
          </div>

          {/* Action Buttons - Only for non-owners */}
          {!isOwner && (
            <div className="flex gap-2 pt-2">
              <Button
                className="flex-1 h-10 bg-black hover:bg-gray-800 text-white font-medium"
                onClick={handleStartChat}
                disabled={isMessaging}
              >
                {isMessaging ? <Loader2 className="animate-spin" /> : (
                  <><MessageSquare size={16} className="mr-1.5" /> Contact Seller</>
                )}
              </Button>
              <Button
                variant="outline"
                aria-label={listing.isSaved ? 'Remove from saved' : 'Save listing'}
                aria-pressed={listing.isSaved}
                className={`h-10 w-10 border-gray-200 ${listing.isSaved
                  ? 'text-red-500 bg-red-50 hover:bg-red-100'
                  : 'text-gray-400 hover:text-red-500 hover:bg-red-50'
                  }`}
                onClick={handleToggleSave}
                disabled={isSaving}
              >
                {isSaving ? <Loader2 className="animate-spin" size={18} /> : <Heart size={18} fill={listing.isSaved ? 'currentColor' : 'none'} />}
              </Button>
            </div>
          )}

          {/* Meta Info */}
          <div className="pt-4 border-t border-gray-200 flex items-center gap-1.5 text-xs text-gray-500">
            <Clock size={12} />
            <span>Posted {new Date(listing.createdAt).toLocaleDateString()}</span>
            {user && !isOwner && (
              <span className="ml-auto">
                <ReportModal listingId={listing.id} />
              </span>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
