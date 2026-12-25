import { describe, expect, it } from 'vitest';
import api from '@/api/client';
import { getErrorMessage } from '@/lib/errors';
import { mockApi } from '@/test/mockApi';

/** Makes a failing request and returns the message a user would see. */
async function messageFor(status: number, data?: unknown) {
  mockApi({ 'GET /thing': { status, data } });
  const error = await api.get('/thing').catch((err: unknown) => err);
  return getErrorMessage(error, 'Fallback.');
}

describe('getErrorMessage', () => {
  it("shows the server's message", async () => {
    expect(await messageFor(403, { message: 'Your account has been blocked.' })).toBe('Your account has been blocked.');
  });

  it('prefers field messages for validation errors', async () => {
    const data = { message: 'Validation failed', errors: { title: 'Title is required', price: 'Price is required' } };
    expect(await messageFor(400, data)).toBe('Title is required. Price is required');
  });

  it('never shows the message of a server crash', async () => {
    expect(await messageFor(500, { message: 'NullPointerException at Foo.java:12' })).toBe('Fallback.');
  });

  it('uses the fallback when the body is not the expected JSON', async () => {
    expect(await messageFor(404, '<html>Not Found</html>')).toBe('Fallback.');
  });

  it('explains 413 and 429 when the server gives no message', async () => {
    expect(await messageFor(413)).toMatch(/too large/i);
    expect(await messageFor(429)).toMatch(/too many attempts/i);
  });

  it('explains when the server cannot be reached', async () => {
    mockApi({});
    const error = await api.get('/thing').catch((err: unknown) => err);
    expect(getErrorMessage(error)).toMatch(/couldn't reach the server/i);
  });

  it('uses the fallback for errors that did not come from the API', () => {
    expect(getErrorMessage(new TypeError('x is undefined'), 'Fallback.')).toBe('Fallback.');
  });
});
