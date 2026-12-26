import { Loader2 } from 'lucide-react';

/** Shown while a page or its data loads. */
export default function Spinner() {
  return (
    <div role="status" className="flex justify-center py-20">
      <Loader2 className="animate-spin text-gray-400 h-6 w-6" />
      <span className="sr-only">Loading</span>
    </div>
  );
}
