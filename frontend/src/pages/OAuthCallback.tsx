import { useEffect, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { Loader2, CheckCircle2, XCircle } from 'lucide-react';
import api from '@/api/client';
import { useAuthStore } from '@/store/authStore';
import { getSignInErrorMessage } from '@/lib/errors';
import { takeGoogleReturnPath } from '@/lib/returnPath';

export default function OAuthCallback() {
    const [searchParams] = useSearchParams();
    const navigate = useNavigate();
    const { setAuth, setIsOAuthUser } = useAuthStore();
    const [status, setStatus] = useState<'loading' | 'success' | 'error'>('loading');
    const [errorMessage, setErrorMessage] = useState('');

    useEffect(() => {
        let cancelled = false;
        let redirectTimer: ReturnType<typeof setTimeout>;

        const handleCallback = async () => {
            const token = searchParams.get('token');
            const error = searchParams.get('error');

            if (error) {
                setStatus('error');
                setErrorMessage(getSignInErrorMessage(error));
                return;
            }

            if (!token) {
                setStatus('error');
                setErrorMessage('No authentication token received.');
                return;
            }

            try {
                // The token is only stored once it has worked, so a bad one can't replace a good session
                const { data: user } = await api.get('/users/me', {
                    headers: { Authorization: `Bearer ${token}` },
                });
                if (cancelled) return;

                // Set auth state with user and token
                setAuth(user, token);
                setIsOAuthUser(true);

                setStatus('success');

                // Go back to where the user was after a brief success message
                redirectTimer = setTimeout(() => {
                    navigate(takeGoogleReturnPath(), { replace: true });
                }, 1500);
            } catch {
                if (cancelled) return;
                setStatus('error');
                setErrorMessage("We couldn't complete your sign-in. Please try again.");
            }
        };

        handleCallback();
        return () => {
            cancelled = true;
            clearTimeout(redirectTimer);
        };
    }, [searchParams, navigate, setAuth, setIsOAuthUser]);

    return (
        <div className="flex flex-col items-center justify-center min-h-[70vh] gap-6">
            {status === 'loading' && (
                <>
                    <Loader2 className="h-12 w-12 text-indigo-600 animate-spin" />
                    <p className="text-slate-600 font-medium">Completing sign in...</p>
                </>
            )}

            {status === 'success' && (
                <>
                    <div className="h-16 w-16 rounded-full bg-emerald-100 flex items-center justify-center">
                        <CheckCircle2 className="h-8 w-8 text-emerald-600" />
                    </div>
                    <div className="text-center">
                        <p className="text-lg font-semibold text-slate-900">Welcome back!</p>
                        <p className="text-sm text-slate-500">Redirecting you to the marketplace...</p>
                    </div>
                </>
            )}

            {status === 'error' && (
                <>
                    <div className="h-16 w-16 rounded-full bg-rose-100 flex items-center justify-center">
                        <XCircle className="h-8 w-8 text-rose-600" />
                    </div>
                    <div className="text-center">
                        <p className="text-lg font-semibold text-slate-900">Authentication Failed</p>
                        <p className="text-sm text-slate-500">{errorMessage}</p>
                    </div>
                    <button
                        onClick={() => navigate('/login')}
                        className="text-sm text-indigo-600 hover:text-indigo-700 font-semibold"
                    >
                        Return to Login
                    </button>
                </>
            )}
        </div>
    );
}
