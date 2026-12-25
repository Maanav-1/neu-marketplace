import { AlertCircle } from 'lucide-react';
import { Button } from '@/components/ui/button';

interface LoadErrorProps {
  message: string;
  onRetry: () => void;
}

/** Shown in place of content that failed to load, so a failure never looks like an empty list. */
export default function LoadError({ message, onRetry }: LoadErrorProps) {
  return (
    <div role="alert" className="flex flex-col items-center text-center py-16 px-4 border border-dashed border-gray-200 rounded-lg">
      <AlertCircle className="h-10 w-10 text-gray-300 mb-3" />
      <p className="text-gray-600 font-medium">{message}</p>
      <Button variant="outline" onClick={onRetry} className="mt-4 h-9 text-sm border-gray-200 hover:bg-gray-50">
        Try again
      </Button>
    </div>
  );
}
