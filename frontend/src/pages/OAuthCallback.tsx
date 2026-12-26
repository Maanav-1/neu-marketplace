import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { Loader2, CheckCircle2, XCircle } from 'lucide-react';
import api from '@/api/client';
import { useAuthStore } from '@/store/authStore';
import { getSignInErrorMessage } from '@/lib/errors';
import { takeGoogleReturnPath } from '@/lib/returnPath';
import { Button } from '@/components/ui/button';
import type { User } from '@/types';

interface Session {
  user: User;
  token: string;
}

/** Turns what the backend put in the address after a Google sign-in into a session. */
async function completeSignIn(params: URLSearchParams): Promise<Session> {
  const code = params.get('code');
  if (code) {
    const { data } = await api.post<Session>('/auth/oauth/exchange', { code });
    return data;
  }

  // Older backends send the token itself. It is only stored once it has worked, so a bad one
  // can't replace a good session.
  const token = params.get('token');
  if (!token) throw new Error('The address has no code or token');
  const { data: user } = await api.get<User>('/users/me', { headers: { Authorization: `Bearer ${token}` } });
  return { user, token };
}

export default function OAuthCallback() {
  const [searchParams] = useSearchParams();
  // Kept from the first render, because the address is cleared right away
  const [params] = useState(searchParams);
  const signIn = useRef<Promise<Session>>(null);
  const navigate = useNavigate();
  const { setAuth, setIsOAuthUser } = useAuthStore();

  const errorCode = params.get('error');
  const [status, setStatus] = useState<'loading' | 'success' | 'error'>(errorCode ? 'error' : 'loading');

  useEffect(() => {
    navigate('/oauth/callback', { replace: true });
    if (errorCode) return;

    let cancelled = false;
    let redirectTimer: ReturnType<typeof setTimeout>;

    // A code works only once, so when StrictMode runs this effect twice both runs share one request
    signIn.current ??= completeSignIn(params);
    signIn.current.then(
      ({ user, token }) => {
        if (cancelled) return;
        setAuth(user, token);
        setIsOAuthUser(true);
        setStatus('success');
        // Go back to where the user was after a brief success message
        redirectTimer = setTimeout(() => navigate(takeGoogleReturnPath(), { replace: true }), 1500);
      },
      () => {
        if (!cancelled) setStatus('error');
      },
    );

    return () => {
      cancelled = true;
      clearTimeout(redirectTimer);
    };
  }, [params, errorCode, navigate, setAuth, setIsOAuthUser]);

  return (
    <div className="flex flex-col items-center justify-center min-h-[70vh] gap-6 text-center">
      {status === 'loading' && (
        <>
          <Loader2 className="h-10 w-10 text-gray-400 animate-spin" />
          <p className="text-gray-600 font-medium">Completing sign in...</p>
        </>
      )}

      {status === 'success' && (
        <>
          <div className="h-12 w-12 rounded-full bg-gray-100 flex items-center justify-center">
            <CheckCircle2 className="h-6 w-6 text-gray-600" />
          </div>
          <div>
            <h1 className="text-2xl font-semibold text-black mb-1">Welcome back!</h1>
            <p className="text-sm text-gray-500">Taking you back to the marketplace...</p>
          </div>
        </>
      )}

      {status === 'error' && (
        <>
          <div className="h-12 w-12 rounded-full bg-gray-100 flex items-center justify-center">
            <XCircle className="h-6 w-6 text-gray-600" />
          </div>
          <div role="alert">
            <h1 className="text-2xl font-semibold text-black mb-1">Sign-in failed</h1>
            <p className="text-sm text-gray-500">{getSignInErrorMessage(errorCode ?? 'failed')}</p>
          </div>
          <Button asChild className="bg-black hover:bg-gray-800 text-white font-medium h-10">
            <Link to="/login">Back to login</Link>
          </Button>
        </>
      )}
    </div>
  );
}
