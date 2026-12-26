/** The categories and conditions a listing can have. Values match the enums in the backend. */
export const CATEGORIES = [
  { value: 'TEXTBOOKS', label: 'Textbooks' },
  { value: 'ELECTRONICS', label: 'Electronics' },
  { value: 'FURNITURE', label: 'Furniture' },
  { value: 'CLOTHING', label: 'Clothing' },
  { value: 'BIKES', label: 'Bikes & Scooters' },
  { value: 'KITCHEN', label: 'Kitchen' },
  { value: 'FREE_STUFF', label: 'Free Stuff' },
  { value: 'OTHER', label: 'Other' },
] as const;

export const CONDITIONS = [
  { value: 'NEW', label: 'New' },
  { value: 'LIKE_NEW', label: 'Like New' },
  { value: 'GOOD', label: 'Good' },
  { value: 'FAIR', label: 'Fair' },
  { value: 'POOR', label: 'Poor' },
] as const;

export type Category = (typeof CATEGORIES)[number]['value'];
export type Condition = (typeof CONDITIONS)[number]['value'];
