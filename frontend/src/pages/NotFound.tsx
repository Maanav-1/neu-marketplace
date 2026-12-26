import { Link } from 'react-router-dom';
import { Button } from '@/components/ui/button';

interface NotFoundProps {
  title?: string;
  message?: string;
}

export default function NotFound({
  title = 'Page not found',
  message = "We couldn't find anything at this address.",
}: NotFoundProps) {
  return (
    <div className="flex flex-col items-center justify-center min-h-[60vh] text-center">
      <h1 className="text-2xl font-semibold text-black mb-1">{title}</h1>
      <p className="text-sm text-gray-500 mb-6">{message}</p>
      <Button asChild className="bg-black hover:bg-gray-800 text-white">
        <Link to="/">Browse listings</Link>
      </Button>
    </div>
  );
}
