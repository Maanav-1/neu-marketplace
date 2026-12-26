import { Component, type ReactNode } from 'react';
import { Button } from '@/components/ui/button';

/**
 * Shown when a page crashes or its code can't be downloaded. The usual reason for the latter is a
 * new version of the site: the files this tab was opened with are gone, and reloading fixes it.
 */
export default class ErrorBoundary extends Component<{ children: ReactNode }, { failed: boolean }> {
  state = { failed: false };

  static getDerivedStateFromError() {
    return { failed: true };
  }

  render() {
    if (!this.state.failed) return this.props.children;
    return (
      <div role="alert" className="flex flex-col items-center justify-center min-h-[60vh] text-center">
        <h1 className="text-2xl font-semibold text-black mb-1">This page couldn't be opened</h1>
        <p className="text-sm text-gray-500 mb-6">The site may have been updated while you were here. Reloading usually fixes it.</p>
        <Button onClick={() => window.location.reload()} className="bg-black hover:bg-gray-800 text-white">
          Reload page
        </Button>
      </div>
    );
  }
}
