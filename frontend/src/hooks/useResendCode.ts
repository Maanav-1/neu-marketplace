import { useState } from 'react';
import api from '@/api/client';
import { useToast } from '@/hooks/use-toast';
import { getErrorMessage } from '@/lib/errors';

/** Emails a new verification code and tells the user how it went. */
export function useResendCode() {
  const { toast } = useToast();
  const [resending, setResending] = useState(false);

  const resendCode = async (email: string) => {
    setResending(true);
    try {
      await api.post('/auth/resend-code', null, { params: { email } });
      toast({
        title: 'Check your email',
        description: 'If your address still needs verifying, a new 6-digit code is on its way.',
      });
    } catch (err) {
      toast({ variant: 'destructive', title: "Couldn't resend the code", description: getErrorMessage(err) });
    } finally {
      setResending(false);
    }
  };

  return { resendCode, resending };
}
