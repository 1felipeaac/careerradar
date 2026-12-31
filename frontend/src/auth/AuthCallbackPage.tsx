import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { AlertCircle, Loader2 } from 'lucide-react';
import { getUserManager } from './oidc';

interface OidcRedirectState {
  returnTo?: string;
}

export function AuthCallbackPage() {
  const navigate = useNavigate();
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    async function completeSignIn() {
      try {
        const user = await getUserManager().signinRedirectCallback();
        const state = user.state as OidcRedirectState | undefined;
        const target =
          state?.returnTo && state.returnTo.startsWith('/') && !state.returnTo.startsWith('//')
            ? state.returnTo
            : '/';
        if (active) {
          void navigate(target, { replace: true });
        }
      } catch (err) {
        if (active) {
          setErrorMessage(
            err instanceof Error ? err.message : 'Falha ao concluir autenticação PKCE com Keycloak.',
          );
        }
      }
    }

    void completeSignIn();

    return () => {
      active = false;
    };
  }, [navigate]);

  if (errorMessage) {
    return (
      <main className="flex min-h-screen items-center justify-center bg-slate-50 px-4">
        <div
          role="alert"
          className="w-full max-w-md rounded-2xl border border-rose-200 bg-white p-6 shadow-sm"
        >
          <div className="flex items-center gap-3 text-rose-700">
            <AlertCircle className="h-6 w-6 shrink-0" aria-hidden="true" />
            <h1 className="text-lg font-semibold">Erro na autenticação OIDC</h1>
          </div>
          <p className="mt-3 text-sm text-slate-600">{errorMessage}</p>
          <button
            type="button"
            onClick={() => void navigate('/', { replace: true })}
            className="mt-5 inline-flex w-full items-center justify-center rounded-lg bg-indigo-600 px-4 py-2.5 text-sm font-medium text-white hover:bg-indigo-700"
          >
            Voltar para o início
          </button>
        </div>
      </main>
    );
  }

  return (
    <main className="flex min-h-screen items-center justify-center bg-slate-50 px-4">
      <div className="flex flex-col items-center gap-3 text-center">
        <Loader2 className="h-8 w-8 animate-spin text-indigo-600" aria-hidden="true" />
        <h1 className="text-base font-semibold text-slate-900">Finalizando login seguro (PKCE)…</h1>
        <p className="text-sm text-slate-500">Validando sessão com o Keycloak.</p>
      </div>
    </main>
  );
}
