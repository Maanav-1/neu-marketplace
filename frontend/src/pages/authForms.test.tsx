import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it } from 'vitest';
import ForgotPassword from '@/pages/ForgotPassword';
import Login from '@/pages/Login';
import ResetPassword from '@/pages/ResetPassword';
import Signup from '@/pages/Signup';
import VerificationBanner from '@/components/VerificationBanner';
import { useAuthStore } from '@/store/authStore';
import { testUser } from '@/test/fixtures';
import { mockApi } from '@/test/mockApi';
import { renderPage } from '@/test/renderPage';

const unverifiedUser = { ...testUser, emailVerified: false };

beforeEach(() => useAuthStore.setState({ user: null, token: null }));

describe('Login', () => {
  it.each([
    [401, 'Invalid email or password'],
    [403, 'Your account has been blocked.'],
    [429, 'Too many attempts. Try again in 10 minutes.'],
  ])('shows the reason for a %i in the form', async (status, message) => {
    mockApi({ 'POST /auth/login': { status, data: { message } } });
    renderPage(<Login />, { path: '/login' });

    await userEvent.type(screen.getByPlaceholderText('you@email.com'), 'sam@example.com');
    await userEvent.type(screen.getByPlaceholderText('••••••••'), 'password{Enter}');

    expect(await screen.findByRole('alert')).toHaveTextContent(message);
  });
});

describe('Signup', () => {
  it('shows which fields the server rejected', async () => {
    mockApi({
      'POST /auth/signup': {
        status: 400,
        data: { message: 'Validation failed', errors: { password: 'Password must be at least 8 characters' } },
      },
    });
    renderPage(<Signup />, { path: '/signup' });

    await userEvent.type(screen.getByPlaceholderText('Your name'), 'Sam');
    await userEvent.type(screen.getByPlaceholderText('you@email.com'), 'sam@example.com');
    await userEvent.type(screen.getByPlaceholderText('••••••••'), 'short{Enter}');

    expect(await screen.findByRole('alert')).toHaveTextContent('Password must be at least 8 characters');
  });

  it('lets a signed-in user verify their email, and explains a rejected code', async () => {
    useAuthStore.setState({ user: unverifiedUser, token: 'token' });
    const server = mockApi({ 'POST /auth/verify': { status: 400, data: { message: 'Verification code expired' } } });
    renderPage(<Signup />, { path: '/signup', url: '/signup?step=verify' });

    await userEvent.type(screen.getByPlaceholderText('000000'), '123456{Enter}');

    expect(await screen.findByRole('alert')).toHaveTextContent('Verification code expired');
    // The password is not known here, so it must be left out
    expect(JSON.parse(server.calls('POST /auth/verify')[0].data)).toEqual({ email: unverifiedUser.email, code: '123456' });
  });

  it('can resend the code, and verifies a new account with the password that was just chosen', async () => {
    const server = mockApi({
      'POST /auth/signup': { status: 201 },
      'POST /auth/resend-code': { status: 200 },
      'POST /auth/verify': { status: 200, data: { user: testUser, token: 'token' } },
    });
    renderPage(<Signup />, { path: '/signup' });
    await userEvent.type(screen.getByPlaceholderText('Your name'), 'Sam');
    await userEvent.type(screen.getByPlaceholderText('you@email.com'), 'sam@example.com');
    await userEvent.type(screen.getByPlaceholderText('••••••••'), 'my-password{Enter}');

    await userEvent.click(await screen.findByRole('button', { name: 'Resend code' }));
    expect(await screen.findByText(/a new 6-digit code is on its way/)).toBeVisible();
    expect(server.calls('POST /auth/resend-code')[0].params).toEqual({ email: 'sam@example.com' });

    await userEvent.type(screen.getByPlaceholderText('000000'), '123456{Enter}');
    expect(await screen.findByText('Opened /')).toBeVisible();
    expect(JSON.parse(server.calls('POST /auth/verify')[0].data)).toEqual({
      email: 'sam@example.com',
      code: '123456',
      password: 'my-password',
    });
  });

  it('can resend the code from the banner', async () => {
    useAuthStore.setState({ user: unverifiedUser, token: 'token' });
    const server = mockApi({ 'POST /auth/resend-code': { status: 200 } });
    renderPage(<VerificationBanner />);

    await userEvent.click(screen.getByRole('button', { name: 'Resend Code' }));

    expect(await screen.findByText(/a new 6-digit code is on its way/)).toBeVisible();
    expect(server.calls('POST /auth/resend-code')[0].params).toEqual({ email: unverifiedUser.email });
  });
});

describe('Password reset', () => {
  it('does not reveal whether the account exists', async () => {
    mockApi({ 'POST /auth/forgot-password': { status: 200 } });
    renderPage(<ForgotPassword />, { path: '/forgot-password' });

    await userEvent.type(screen.getByRole('textbox'), 'sam@example.com{Enter}');

    expect(await screen.findByText(/if an account exists for this email/i)).toBeVisible();
    expect(screen.getByRole('link', { name: 'Enter reset code' })).toHaveAttribute('href', '/reset-password');
  });

  it('sends the emailed code, and shows why it was rejected', async () => {
    const server = mockApi({ 'POST /auth/reset-password': { status: 400, data: { message: 'Invalid reset code' } } });
    renderPage(<ResetPassword />, { path: '/reset-password' });

    await userEvent.type(screen.getByLabelText('Email'), 'sam@example.com');
    await userEvent.type(screen.getByLabelText('Reset code'), '123456');
    await userEvent.type(screen.getByLabelText('New password'), 'new-password');
    await userEvent.type(screen.getByLabelText('Confirm password'), 'new-password{Enter}');

    expect(await screen.findByRole('alert')).toHaveTextContent('Invalid reset code');
    expect(JSON.parse(server.calls('POST /auth/reset-password')[0].data)).toEqual({
      email: 'sam@example.com',
      code: '123456',
      newPassword: 'new-password',
    });
  });
});
