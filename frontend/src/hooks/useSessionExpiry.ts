import { useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuthStore } from '@/store/authStore';

/** Sends the user to the login page, once, when their session ends. */
export function useSessionExpiry() {
  const navigate = useNavigate();

  useEffect(
    () =>
      useAuthStore.subscribe((state, previous) => {
        if (state.sessionExpiredOn && !previous.sessionExpiredOn) navigate('/login', { replace: true });
      }),
    [navigate],
  );
}
