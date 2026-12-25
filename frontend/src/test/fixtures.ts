import type { Listing, User } from '@/types';

export const testUser: User = {
  id: 1,
  email: 'sam@example.com',
  name: 'Sam',
  emailVerified: true,
  role: 'USER',
};

export const testListing: Listing = {
  id: 7,
  slug: 'desk-lamp',
  title: 'Desk lamp',
  description: 'Works well',
  price: 12.5,
  category: 'FURNITURE',
  categoryDisplayName: 'Furniture',
  condition: 'GOOD',
  conditionDisplayName: 'Good',
  status: 'ACTIVE',
  images: [],
  seller: { id: 1, name: 'Sam', memberSince: '2026-01-01T00:00:00' },
  createdAt: '2026-01-01T00:00:00',
  expiresAt: '2036-01-01T00:00:00',
  isSaved: false,
};

/** A file of the given size, without allocating the memory for it. */
export function photoFile(name: string, type = 'image/jpeg', size = 1000) {
  const file = new File(['photo'], name, { type });
  Object.defineProperty(file, 'size', { value: size });
  return file;
}
