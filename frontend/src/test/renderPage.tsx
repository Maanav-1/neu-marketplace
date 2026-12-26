import type { ReactElement } from 'react';
import { render } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { Toaster } from '@/components/ui/toaster';
import OtherPage from '@/test/OtherPage';

/** Renders one page at `url`. Any other page the app would open shows up as "Opened <path>". */
export function renderPage(page: ReactElement, { path = '/', url }: { path?: string; url?: string } = {}) {
  return render(
    <MemoryRouter initialEntries={[url ?? path]}>
      <Routes>
        <Route path={path} element={page} />
        <Route path="*" element={<OtherPage />} />
      </Routes>
      <Toaster />
    </MemoryRouter>,
  );
}
