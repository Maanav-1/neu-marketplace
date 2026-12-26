import '@testing-library/jest-dom/vitest';
import { cleanup, configure } from '@testing-library/react';
import { afterEach, vi } from 'vitest';

// How long to wait for something to appear. The default of 1 second is too short on a busy machine.
configure({ asyncUtilTimeout: 8000 });

// jsdom does not implement these browser APIs.
URL.createObjectURL = vi.fn(() => 'blob:preview');
URL.revokeObjectURL = vi.fn();
Element.prototype.scrollTo = vi.fn();
window.scrollTo = vi.fn();

afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});
