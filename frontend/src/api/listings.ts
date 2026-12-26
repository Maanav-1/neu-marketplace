import api from '@/api/client';
import type { Listing } from '@/types';

export async function fetchListing(slug: string) {
  const { data } = await api.get<Listing>(`/listings/${slug}`);
  return data;
}

export async function uploadPhotos(listingId: number, photos: File[]) {
  const formData = new FormData();
  photos.forEach((photo) => formData.append('files', photo));
  await api.post(`/listings/${listingId}/images`, formData);
}
