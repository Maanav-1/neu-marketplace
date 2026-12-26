import { describe, expect, it } from 'vitest';
import { safeReturnPath } from '@/lib/returnPath';

describe('safeReturnPath', () => {
  it('keeps a page inside the app, with its query', () => {
    expect(safeReturnPath('/chat/5?from=inbox')).toBe('/chat/5?from=inbox');
  });

  it.each(['https://evil.example', '//evil.example', '/\\evil.example', '/\t/evil.example', 'javascript:alert(1)', undefined])(
    'sends %j to the home page',
    (path) => expect(safeReturnPath(path)).toBe('/'),
  );

  it.each(['/login', '/oauth/callback?token=abc'])('does not return to the sign-in page %s', (path) => {
    expect(safeReturnPath(path)).toBe('/');
  });
});
