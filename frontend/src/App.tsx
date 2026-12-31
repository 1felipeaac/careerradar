import { Loader2 } from 'lucide-react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { AuthProvider, useAuth } from './auth/AuthContext';
import { AuthCallbackPage } from './auth/AuthCallbackPage';
import { MarketProvider } from './context/MarketContext';
import { Layout } from './components/Layout';
import { LoginGate } from './components/LoginGate';
import { JobsRadarPage } from './features/jobs/JobsRadarPage';
import { MatchDetailsPage } from './features/match-details/MatchDetailsPage';
import { PipelinePage } from './features/pipeline/PipelinePage';
import { ProfileAnalyticsPage } from './features/profile/ProfileAnalyticsPage';

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 30_000,
      retry: 1,
      refetchOnWindowFocus: false,
    },
  },
});

function ProtectedRoutes() {
  const { isAuthenticated, isLoading } = useAuth();

  if (isLoading) {
    return (
      <main className="flex min-h-screen items-center justify-center bg-slate-50">
        <div className="flex items-center gap-2.5 text-sm font-medium text-slate-600">
          <Loader2 className="h-5 w-5 animate-spin text-indigo-600" aria-hidden="true" />
          <span>Verificando sessão…</span>
        </div>
      </main>
    );
  }

  if (!isAuthenticated) {
    return <LoginGate />;
  }

  return <Layout />;
}

export function AppRoutes() {
  return (
    <Routes>
      <Route path="/auth/callback" element={<AuthCallbackPage />} />
      <Route element={<ProtectedRoutes />}>
        <Route path="/" element={<JobsRadarPage />} />
        <Route path="/jobs/:id" element={<MatchDetailsPage />} />
        <Route path="/pipeline" element={<PipelinePage />} />
        <Route path="/profile" element={<ProfileAnalyticsPage />} />
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}

export function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <AuthProvider>
        <MarketProvider>
          <BrowserRouter>
            <AppRoutes />
          </BrowserRouter>
        </MarketProvider>
      </AuthProvider>
    </QueryClientProvider>
  );
}
