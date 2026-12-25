import api from '@/api/client';

export async function uploadPhotos(listingId: number, photos: File[]) {
  const formData = new FormData();
  photos.forEach((photo) => formData.append('files', photo));
  await api.post(`/listings/${listingId}/images`, formData);
}
