import type { ReactNode } from 'react';

/** A message shown inside a form. Renders nothing when there is no message. */
export default function FormAlert({ children }: { children: ReactNode }) {
  if (!children) return null;
  return (
    <p role="alert" className="text-sm text-red-600 bg-red-50 border border-red-100 rounded-lg px-3 py-2">
      {children}
    </p>
  );
}
