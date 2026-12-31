import type { ReactElement } from 'react';
import { render, type RenderOptions } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router-dom';
import { MockAuthProvider, type AuthContextValue } from '../auth/AuthContext';
import { MarketProvider, type ActiveMarketFilter } from '../context/MarketContext';
import { vi } from 'vitest';

interface CustomRenderOptions extends Omit<RenderOptions, 'wrapper'> {
  route?: string;
  initialMarket?: ActiveMarketFilter;
  authOverrides?: Partial<AuthContextValue>;
}

export function createMockAuthValue(overrides: Partial<AuthContextValue> = {}): AuthContextValue {
  return {
    user: {
      sub: 'dev-user-sub-123',
      name: 'Dev Candidate',
      email: 'dev@careerradar.local',
      username: 'dev-user',
    },
    isAuthenticated: true,
    isLoading: false,
    error: null,
    login: vi.fn().mockResolvedValue(undefined),
    logout: vi.fn().mockResolvedValue(undefined),
    getAccessToken: vi.fn().mockResolvedValue('mock-jwt-token'),
    ...overrides,
  };
}

export function renderWithProviders(
  ui: ReactElement,
  { route = '/', initialMarket = 'ALL', authOverrides, ...renderOptions }: CustomRenderOptions = {},
) {
  const queryClient = new QueryClient({
    defaultOptions: {
      queries: {
        retry: false,
        gcTime: 0,
      },
      mutations: {
        retry: false,
      },
    },
  });

  const authValue = createMockAuthValue(authOverrides);

  function Wrapper({ children }: { children: React.ReactNode }) {
    return (
      <QueryClientProvider client={queryClient}>
        <MockAuthProvider value={authValue}>
          <MarketProvider initialMarket={initialMarket}>
            <MemoryRouter initialEntries={[route]}>{children}</MemoryRouter>
          </MarketProvider>
        </MockAuthProvider>
      </QueryClientProvider>
    );
  }

  return {
    authValue,
    queryClient,
    ...render(ui, { wrapper: Wrapper, ...renderOptions }),
  };
}
