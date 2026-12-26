import { expect, it } from 'vitest';
import { formatPrice } from '@/lib/utils';

it.each([
  [0, '$0'],
  [25, '$25'],
  [25.5, '$25.50'],
  [19.99, '$19.99'],
])('shows a price of %s as %s', (price, text) => {
  expect(formatPrice(price)).toBe(text);
});
