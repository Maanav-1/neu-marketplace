import type { Category, Condition } from '@/lib/listingOptions';

export type ListingStatus = 'ACTIVE' | 'SOLD' | 'EXPIRED' | 'DELETED';

export interface User {
  id: number;
  email: string;
  name: string;
  profilePicUrl?: string;
  emailVerified: boolean;
  role: 'USER' | 'ADMIN';
  /** Only in the profile (/users/me), not in the login response. */
  phone?: string | null;
}

export interface SavedItem {
  id: number;
  listing: Listing;
  savedAt: string;
}

export interface ListingImage {
  id: number;
  imageUrl: string;
  displayOrder: number;
}

export interface Seller {
  id: number;
  name: string;
  profilePicUrl?: string;
  memberSince: string;
}

export interface Listing {
  id: number;
  slug: string;
  title: string;
  description: string;
  price: number;
  category: Category;
  categoryDisplayName: string;
  condition: Condition;
  conditionDisplayName: string;
  status: ListingStatus;
  thumbnailUrl?: string;
  images: ListingImage[];
  seller: Seller;
  createdAt: string;
  expiresAt: string;
  isSaved: boolean;
}

/** What the seller fills in when creating or editing a listing. */
export type ListingRequest = Pick<Listing, 'title' | 'description' | 'price' | 'category' | 'condition'>;

export interface PagedResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  last: boolean;
}
