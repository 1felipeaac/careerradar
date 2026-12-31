import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react';
import type { User } from 'oidc-client-ts';
import { getUserManager } from './oidc';
import { registerAccessTokenProvider } from '../lib/api-client';

export interface AuthUserSummary {
  sub: string;
  name: string;
  email: string;
  username: string;
}

export interface AuthContextValue {
  user: AuthUserSummary | null;
  isAuthenticated: boolean;
  isLoading: boolean;
  error: string | null;
  login: () => Promise<void>;
  logout: () => Promise<void>;
  getAccessToken: () => Promise<string | null>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

function extractUserSummary(oidcUser: User | null): AuthUserSummary | null {
  if (!oidcUser || oidcUser.expired) {
    return null;
  }
  const profile = oidcUser.profile;
  const fullName =
    profile.name ??
    ([profile.given_name, profile.family_name].filter(Boolean).join(' ') ||
      profile.preferred_username ||
      'Candidato');

  return {
    sub: profile.sub,
    name: fullName,
    email: profile.email ?? '',
    username: profile.preferred_username ?? profile.sub,
  };
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [oidcUser, setOidcUser] = useState<User | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const userManager = useMemo(() => getUserManager(), []);

  useEffect(() => {
    let active = true;

    async function hydrateUser() {
      try {
        const currentUser = await userManager.getUser();
        if (active) {
          setOidcUser(currentUser && !currentUser.expired ? currentUser : null);
        }
      } catch (err) {
        if (active) {
          setError(err instanceof Error ? err.message : 'Erro ao verificar sessão OIDC.');
        }
      } finally {
        if (active) {
          setIsLoading(false);
        }
      }
    }

    void hydrateUser();

    const handleUserLoaded = (loadedUser: User) => {
      setOidcUser(loadedUser);
      setError(null);
    };
    const handleUserUnloaded = () => {
      setOidcUser(null);
    };
    const handleSilentRenewError = (err: Error) => {
      setError(`Sessão expirada: ${err.message}`);
    };

    userManager.events.addUserLoaded(handleUserLoaded);
    userManager.events.addUserUnloaded(handleUserUnloaded);
    userManager.events.addSilentRenewError(handleSilentRenewError);

    return () => {
      active = false;
      userManager.events.removeUserLoaded(handleUserLoaded);
      userManager.events.removeUserUnloaded(handleUserUnloaded);
      userManager.events.removeSilentRenewError(handleSilentRenewError);
    };
  }, [userManager]);

  const getAccessToken = useCallback(async (): Promise<string | null> => {
    const currentUser = await userManager.getUser();
    if (!currentUser || currentUser.expired) {
      return null;
    }
    return currentUser.access_token;
  }, [userManager]);

  useEffect(() => {
    registerAccessTokenProvider(getAccessToken);
  }, [getAccessToken]);

  const login = useCallback(async () => {
    setError(null);
    try {
      const returnTo = `${window.location.pathname}${window.location.search}`;
      await userManager.signinRedirect({
        state: { returnTo: returnTo === '/auth/callback' ? '/' : returnTo },
      });
    } catch (err) {
      setError(
        err instanceof Error
          ? err.message
          : 'Não foi possível conectar ao servidor Keycloak OIDC.',
      );
    }
  }, [userManager]);

  const logout = useCallback(async () => {
    setError(null);
    try {
      await userManager.signoutRedirect();
    } catch {
      await userManager.removeUser();
      setOidcUser(null);
    }
  }, [userManager]);

  const user = useMemo(() => extractUserSummary(oidcUser), [oidcUser]);

  const value = useMemo<AuthContextValue>(
    () => ({
      user,
      isAuthenticated: user !== null,
      isLoading,
      error,
      login,
      logout,
      getAccessToken,
    }),
    [user, isLoading, error, login, logout, getAccessToken],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function MockAuthProvider({
  value,
  children,
}: {
  value: AuthContextValue;
  children: ReactNode;
}) {
  useEffect(() => {
    registerAccessTokenProvider(value.getAccessToken);
  }, [value.getAccessToken]);

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

// eslint-disable-next-line react-refresh/only-export-components
export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth deve ser utilizado dentro de um AuthProvider');
  }
  return context;
}
