import React, { lazy, Suspense } from 'react';
import { BrowserRouter as Router, Routes, Route, Navigate, useLocation } from 'react-router-dom';
import { useAuthStore } from '@/store/authStore';
import { useSessionExpiry } from '@/hooks/useSessionExpiry';
import ErrorBoundary from '@/components/ErrorBoundary';
import Footer from '@/components/Footer';
import Navbar from '@/components/Navbar';
import Spinner from '@/components/Spinner';
import VerificationBanner from '@/components/VerificationBanner';
import { Toaster } from '@/components/ui/toaster';
import Home from '@/pages/Home';
import NotFound from '@/pages/NotFound';
// Not lazy: a Google sign-in code expires quickly, so it shouldn't wait for another download
import OAuthCallback from '@/pages/OAuthCallback';

// Every other page is downloaded when it is first opened
const Login = lazy(() => import('@/pages/Login'));
const Signup = lazy(() => import('@/pages/Signup'));
const ForgotPassword = lazy(() => import('@/pages/ForgotPassword'));
const ResetPassword = lazy(() => import('@/pages/ResetPassword'));
const ListingDetail = lazy(() => import('@/pages/ListingDetail'));
const CreateListing = lazy(() => import('@/pages/CreateListing'));
const EditListing = lazy(() => import('@/pages/EditListing'));
const MyListings = lazy(() => import('@/pages/MyListings'));
const SavedListings = lazy(() => import('@/pages/SavedListings'));
const Inbox = lazy(() => import('@/pages/Inbox'));
const Chat = lazy(() => import('@/pages/Chat'));
const Profile = lazy(() => import('@/pages/Profile'));
const AdminDashboard = lazy(() => import('@/pages/admin/AdminDashboard'));
const UserManagement = lazy(() => import('@/pages/admin/UserManagement'));
const ReportManagement = lazy(() => import('@/pages/admin/ReportManagement'));

function ProtectedRoute({
  children,
  adminOnly = false
}: {
  children: React.ReactNode;
  adminOnly?: boolean;
}) {
  const { user } = useAuthStore();
  if (!user) return <Navigate to="/login" replace />;
  if (adminOnly && user.role !== 'ADMIN') return <Navigate to="/" replace />;
  return <>{children}</>;
}

function AppContent() {
  const { pathname } = useLocation();
  const isHomePage = pathname === '/';
  useSessionExpiry();

  return (
    <div className={`min-h-screen flex flex-col bg-white text-gray-900 ${isHomePage ? 'overflow-hidden' : ''}`}>
      <Navbar />
      <VerificationBanner />
      {isHomePage ? (
        // Home page has its own layout with fixed sidebar
        <Home />
      ) : (
        // Other pages get standard layout with footer
        <>
          {/* As tall as the screen, so the footer doesn't jump when the content arrives */}
          <main className="flex-1 min-h-screen px-4 lg:px-8 py-6">
            {/* Keyed by path, so every page starts fresh: a chat never keeps another chat's
                messages, and an error on one page doesn't follow the user to the next */}
            <ErrorBoundary key={pathname}>
              <Suspense fallback={<Spinner />}>
                <Routes>
                  <Route path="/listings/:slug" element={<ListingDetail />} />
                  <Route path="/login" element={<Login />} />
                  <Route path="/signup" element={<Signup />} />
                  <Route path="/forgot-password" element={<ForgotPassword />} />
                  <Route path="/reset-password" element={<ResetPassword />} />
                  <Route path="/oauth/callback" element={<OAuthCallback />} />
                  <Route path="/profile" element={<ProtectedRoute><Profile /></ProtectedRoute>} />
                  <Route path="/my-listings" element={<ProtectedRoute><MyListings /></ProtectedRoute>} />
                  <Route path="/saved" element={<ProtectedRoute><SavedListings /></ProtectedRoute>} />
                  <Route path="/inbox" element={<ProtectedRoute><Inbox /></ProtectedRoute>} />
                  <Route path="/chat/:conversationId" element={<ProtectedRoute><Chat /></ProtectedRoute>} />
                  <Route path="/create" element={<ProtectedRoute><CreateListing /></ProtectedRoute>} />
                  <Route path="/listings/:slug/edit" element={<ProtectedRoute><EditListing /></ProtectedRoute>} />
                  <Route path="/admin" element={<ProtectedRoute adminOnly><AdminDashboard /></ProtectedRoute>} />
                  <Route path="/admin/users" element={<ProtectedRoute adminOnly><UserManagement /></ProtectedRoute>} />
                  <Route path="/admin/reports" element={<ProtectedRoute adminOnly><ReportManagement /></ProtectedRoute>} />
                  <Route path="*" element={<NotFound />} />
                </Routes>
              </Suspense>
            </ErrorBoundary>
          </main>
          <Footer />
        </>
      )}
      <Toaster />
    </div>
  );
}

export default function App() {
  return (
    <Router>
      <AppContent />
    </Router>
  );
}
