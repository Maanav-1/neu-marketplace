import React, { useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { ArrowLeft, Loader2 } from 'lucide-react';
import api from '@/api/client';
import { getErrorMessage } from '@/lib/errors';
import { useToast } from '@/hooks/use-toast';
import FormAlert from '@/components/FormAlert';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';

const inputClass = 'bg-white border-gray-200 h-10 focus:border-gray-400 focus:ring-0';
const labelClass = 'text-sm font-medium text-gray-700';

export default function ResetPassword() {
  const navigate = useNavigate();
  const { toast } = useToast();
  // The "forgot password" page passes on the email the code was sent to.
  const { state } = useLocation();

  const [email, setEmail] = useState<string>(state?.email ?? '');
  const [code, setCode] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  const handleReset = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');
    if (password !== confirmPassword) {
      return setError("The passwords don't match.");
    }

    setLoading(true);
    try {
      await api.post('/auth/reset-password', { email, code, newPassword: password });
      toast({ title: "Password reset", description: "Your password has been updated. You can now sign in." });
      navigate('/login');
    } catch (err) {
      setError(getErrorMessage(err, "We couldn't reset your password. Please try again."));
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="flex justify-center items-center min-h-[70vh] px-4">
      <div className="w-full max-w-[360px]">
        <div className="text-center mb-8">
          <h1 className="text-2xl font-semibold text-black mb-1">New password</h1>
          <p className="text-gray-500 text-sm">Enter the 6-digit code from your email</p>
        </div>

        <form onSubmit={handleReset} className="space-y-4">
          <FormAlert>{error}</FormAlert>
          <div className="space-y-1.5">
            <label htmlFor="email" className={labelClass}>Email</label>
            <Input
              id="email"
              type="email"
              placeholder="you@email.com"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              className={inputClass}
              required
            />
          </div>
          <div className="space-y-1.5">
            <label htmlFor="code" className={labelClass}>Reset code</label>
            <Input
              id="code"
              inputMode="numeric"
              autoComplete="one-time-code"
              placeholder="000000"
              value={code}
              onChange={(e) => setCode(e.target.value.replace(/\D/g, '').slice(0, 6))}
              className={inputClass}
              required
            />
          </div>
          <div className="space-y-1.5">
            <label htmlFor="password" className={labelClass}>New password</label>
            <Input
              id="password"
              type="password"
              autoComplete="new-password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              className={inputClass}
              required
            />
          </div>
          <div className="space-y-1.5">
            <label htmlFor="confirm-password" className={labelClass}>Confirm password</label>
            <Input
              id="confirm-password"
              type="password"
              autoComplete="new-password"
              value={confirmPassword}
              onChange={(e) => setConfirmPassword(e.target.value)}
              className={inputClass}
              required
            />
          </div>
          <Button
            type="submit"
            className="w-full bg-black hover:bg-gray-800 text-white font-medium h-10"
            disabled={loading}
          >
            {loading ? <Loader2 className="animate-spin h-4 w-4" /> : "Update Password"}
          </Button>
          <Link
            to="/login"
            className="flex items-center justify-center gap-1.5 text-sm text-gray-500 hover:text-black transition-colors"
          >
            <ArrowLeft size={14} /> Back to login
          </Link>
        </form>
      </div>
    </div>
  );
}
