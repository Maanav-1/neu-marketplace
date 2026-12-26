import { render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import App from '@/App';
import ErrorBoundary from '@/components/ErrorBoundary';
import { mockApi } from '@/test/mockApi';

function openApp(path: string) {
  mockApi({});
  window.history.pushState(null, '', path);
  render(<App />);
}

describe('App', () => {
  it('opens a lazy-loaded page directly', async () => {
    openApp('/forgot-password');
    expect(await screen.findByRole('heading', { name: 'Reset password' }, { timeout: 5000 })).toBeVisible();
  });

  it('shows a not-found page for an unknown address', () => {
    openApp('/no-such-page');
    expect(screen.getByRole('heading', { name: 'Page not found' })).toBeVisible();
  });
});

it('offers a reload when the code of a page is gone after a new deploy', () => {
  vi.spyOn(console, 'error').mockImplementation(() => {});
  const MissingPage = () => {
    throw new TypeError('Failed to fetch dynamically imported module');
  };
  render(<ErrorBoundary><MissingPage /></ErrorBoundary>);

  expect(screen.getByRole('alert')).toHaveTextContent("This page couldn't be opened");
  expect(screen.getByRole('button', { name: 'Reload page' })).toBeVisible();
  vi.restoreAllMocks();
});
