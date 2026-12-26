import { Link } from 'react-router-dom';
import { ShieldAlert, ArrowRight, Loader2, MailCheck } from 'lucide-react';
import { useAuthStore } from '@/store/authStore';
import { useResendCode } from '@/hooks/useResendCode';
import { Button } from '@/components/ui/button';

export default function VerificationBanner() {
  const { user } = useAuthStore();
  const { resendCode, resending } = useResendCode();

  if (!user || user.emailVerified) return null;

  return (
    <div className="bg-gray-50 border-b border-gray-200">
      <div className="container mx-auto px-4 py-3 flex flex-col md:flex-row items-center justify-between gap-4">
        <div className="flex items-center gap-3">
          <div className="h-8 w-8 rounded-full bg-gray-200 flex items-center justify-center flex-shrink-0">
            <ShieldAlert className="text-gray-700 h-4 w-4" />
          </div>
          <div>
            <p className="text-xs md:text-sm font-semibold text-black">Your Husky account is not fully verified yet.</p>
            <p className="text-xs text-gray-600 font-medium mt-0.5">Verify your email to unlock Chat and Listing features</p>
          </div>
        </div>

        <div className="flex items-center gap-2">
          <Button
            variant="ghost"
            size="sm"
            onClick={() => resendCode(user.email)}
            disabled={resending}
            className="text-xs font-semibold text-gray-600 hover:text-black hover:bg-gray-200"
          >
            {resending ? <Loader2 className="animate-spin" /> : <MailCheck />}
            Resend Code
          </Button>
          <Button asChild size="sm" className="bg-black hover:bg-gray-800 text-white text-xs font-semibold px-4">
            <Link to="/signup?step=verify" reloadDocument>
              Verify Now <ArrowRight />
            </Link>
          </Button>
        </div>
      </div>
    </div>
  );
}
