import React, { useState } from 'react';
import { useNavigate, useSearchParams, Link } from 'react-router-dom';
import {
  User,
  Mail,
  Lock,
  Loader2,
  ShieldCheck,
  ArrowLeft,
  ArrowRight,
} from 'lucide-react';
import api from '@/api/client';
import { useAuthStore } from '@/store/authStore';
import { getErrorMessage } from '@/lib/errors';
import FormAlert from '@/components/FormAlert';
import GoogleButton from '@/components/GoogleButton';
import { useToast } from '@/hooks/use-toast';
import { useResendCode } from '@/hooks/useResendCode';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';

type SignupStep = 'details' | 'verify';

export default function Signup() {
  const { user, setAuth } = useAuthStore();
  const [searchParams] = useSearchParams();
  // "Verify" links open this page at the code step for someone who is signed in but not verified
  const unverifiedEmail = searchParams.get('step') === 'verify' && user && !user.emailVerified ? user.email : '';

  const [step, setStep] = useState<SignupStep>(unverifiedEmail ? 'verify' : 'details');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [formData, setFormData] = useState({ name: '', email: unverifiedEmail, password: '' });
  const [verificationCode, setVerificationCode] = useState('');

  const { toast } = useToast();
  const { resendCode, resending } = useResendCode();
  const navigate = useNavigate();

  const handleSignup = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');
    setLoading(true);
    try {
      await api.post('/auth/signup', formData);
      setStep('verify');
      toast({
        title: "Check your email",
        description: "We sent you a 6-digit verification code."
      });
    } catch (err) {
      setError(getErrorMessage(err, "We couldn't create your account. Please try again."));
    } finally {
      setLoading(false);
    }
  };

  const handleVerify = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');
    setLoading(true);
    try {
      const { data } = await api.post('/auth/verify', {
        email: formData.email,
        code: verificationCode,
        // Confirms the password chosen on this page, in case someone else signed up with this email.
        // It is only known right after signing up, and undefined fields are left out of the request.
        password: formData.password || undefined
      });

      setAuth(data.user, data.token);
      toast({
        title: "Welcome!",
        description: "Your account has been verified."
      });
      navigate('/');
    } catch (err) {
      setError(getErrorMessage(err, "We couldn't verify that code. Please try again."));
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="flex flex-col justify-center items-center min-h-[85vh] px-4 py-12">
      <div className="w-full max-w-[360px]">
        {step === 'details' ? (
          <div key="details" className="animate-in fade-in duration-200">
            {/* Header */}
            <div className="text-center mb-8">
              <h1 className="text-2xl font-semibold tracking-tight text-black mb-1">
                Create an account
              </h1>
              <p className="text-gray-500 text-sm">
                Join the NEU marketplace
              </p>
            </div>

            {/* Form */}
            <div className="space-y-4">
              <FormAlert>{error}</FormAlert>
              <form onSubmit={handleSignup} className="space-y-4">
                {/* Name Field */}
                <div className="space-y-1.5">
                  <label htmlFor="name" className="text-sm font-medium text-gray-700">Name</label>
                  <div className="relative">
                    <User className="absolute left-3 top-1/2 -translate-y-1/2 h-4 w-4 text-gray-400" />
                    <Input
                      id="name"
                      autoComplete="name"
                      placeholder="Your name"
                      value={formData.name}
                      onChange={(e) => setFormData({ ...formData, name: e.target.value })}
                      className="bg-white border-gray-200 pl-10 h-10 focus:border-gray-400 focus:ring-0"
                      required
                    />
                  </div>
                </div>

                {/* Email Field */}
                <div className="space-y-1.5">
                  <label htmlFor="email" className="text-sm font-medium text-gray-700">Email</label>
                  <div className="relative">
                    <Mail className="absolute left-3 top-1/2 -translate-y-1/2 h-4 w-4 text-gray-400" />
                    <Input
                      id="email"
                      autoComplete="email"
                      type="email"
                      placeholder="you@email.com"
                      value={formData.email}
                      onChange={(e) => setFormData({ ...formData, email: e.target.value })}
                      className="bg-white border-gray-200 pl-10 h-10 focus:border-gray-400 focus:ring-0"
                      required
                    />
                  </div>
                </div>

                {/* Password Field */}
                <div className="space-y-1.5">
                  <label htmlFor="password" className="text-sm font-medium text-gray-700">Password</label>
                  <div className="relative">
                    <Lock className="absolute left-3 top-1/2 -translate-y-1/2 h-4 w-4 text-gray-400" />
                    <Input
                      id="password"
                      autoComplete="new-password"
                      type="password"
                      placeholder="••••••••"
                      value={formData.password}
                      onChange={(e) => setFormData({ ...formData, password: e.target.value })}
                      className="bg-white border-gray-200 pl-10 h-10 focus:border-gray-400 focus:ring-0"
                      required
                    />
                  </div>
                </div>

                {/* Submit Button */}
                <Button
                  type="submit"
                  className="w-full bg-black hover:bg-gray-800 text-white font-medium h-10 mt-2"
                  disabled={loading}
                >
                  {loading ? (
                    <Loader2 className="animate-spin h-4 w-4" />
                  ) : (
                    <span className="flex items-center gap-1.5">
                      Continue <ArrowRight size={14} />
                    </span>
                  )}
                </Button>
              </form>

              {/* Separator */}
              <div className="relative my-6">
                <div className="absolute inset-0 flex items-center">
                  <span className="w-full border-t border-gray-200" />
                </div>
                <div className="relative flex justify-center text-xs">
                  <span className="bg-white px-3 text-gray-400">or</span>
                </div>
              </div>

              {/* Google Sign-Up */}
              <GoogleButton />

              {/* Footer */}
              <p className="text-center text-sm text-gray-500 mt-6">
                Already have an account?{' '}
                <Link to="/login" className="text-black font-medium hover:underline">
                  Sign in
                </Link>
              </p>
            </div>
          </div>
        ) : (
          <div key="verify" className="animate-in fade-in duration-200">
            {/* Verification Step */}
            <div className="text-center mb-8">
              <div className="flex justify-center mb-4">
                <div className="h-12 w-12 rounded-full bg-gray-100 flex items-center justify-center">
                  <ShieldCheck className="text-gray-600 h-6 w-6" />
                </div>
              </div>
              <h1 className="text-2xl font-semibold tracking-tight text-black mb-1">
                Check your email
              </h1>
              <p className="text-gray-500 text-sm">
                Enter the 6-digit code we sent to
              </p>
              <p className="text-black text-sm font-medium">{formData.email}</p>
            </div>

            <form onSubmit={handleVerify} className="space-y-4">
              <FormAlert>{error}</FormAlert>
              <Input
                value={verificationCode}
                onChange={(e) => setVerificationCode(e.target.value.replace(/\D/g, '').slice(0, 6))}
                className="bg-white border-gray-200 text-center text-2xl tracking-[0.4em] font-mono h-14 focus:border-gray-400 focus:ring-0"
                aria-label="Verification code"
                inputMode="numeric"
                autoComplete="one-time-code"
                placeholder="000000"
                required
              />
              <Button
                type="submit"
                className="w-full bg-black hover:bg-gray-800 text-white font-medium h-10"
                disabled={loading || verificationCode.length < 6}
              >
                {loading ? <Loader2 className="animate-spin h-4 w-4" /> : "Verify"}
              </Button>
              <Button
                type="button"
                variant="outline"
                className="w-full border-gray-200 hover:bg-gray-50 font-medium h-10"
                onClick={() => resendCode(formData.email)}
                disabled={resending}
              >
                {resending ? <Loader2 className="animate-spin h-4 w-4" /> : "Resend code"}
              </Button>
              <button
                type="button"
                onClick={() => {
                  setError('');
                  setStep('details');
                }}
                className="flex items-center justify-center gap-1.5 text-sm text-gray-500 hover:text-black mx-auto transition-colors"
              >
                <ArrowLeft size={14} /> Use a different email
              </button>
            </form>
          </div>
        )}
      </div>
    </div>
  );
}
