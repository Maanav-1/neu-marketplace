import { Heart } from 'lucide-react';
import api from '@/api/client';
import { useLoad } from '@/hooks/useLoad';
import ListingCard from '@/components/ListingCard';
import LoadError from '@/components/LoadError';
import Spinner from '@/components/Spinner';
import type { SavedItem } from '@/types';

const loadSaved = async () => (await api.get<SavedItem[]>('/saved')).data;

export default function SavedListings() {
    const { data: savedItems = [], error, loading, reload } = useLoad(
        loadSaved,
        "We couldn't load your saved items. Please try again.",
    );

    return (
        <div className="max-w-5xl mx-auto py-8">
            <div className="mb-8">
                <h1 className="text-2xl font-semibold text-black">Saved Items</h1>
                {!loading && !error && <p className="text-gray-500 text-sm mt-0.5">{savedItems.length} items</p>}
            </div>

            {loading ? (
                <Spinner />
            ) : error ? (
                <LoadError message={error} onRetry={reload} />
            ) : savedItems.length > 0 ? (
                <div className="grid grid-cols-2 md:grid-cols-3 lg:grid-cols-4 gap-6">
                    {savedItems.map((save, i) => <ListingCard key={save.id} item={save.listing} priority={i < 8} />)}
                </div>
            ) : (
                <div className="text-center py-16 border border-dashed border-gray-200 rounded-lg">
                    <Heart className="h-10 w-10 text-gray-300 mx-auto mb-3" />
                    <p className="text-gray-600 font-medium">No saved items</p>
                    <p className="text-gray-400 text-sm mt-1">Browse listings and save items you're interested in</p>
                </div>
            )}
        </div>
    );
}
