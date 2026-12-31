import { AlertCircle, Globe, Lock, Radar, ShieldCheck } from 'lucide-react';
import { useAuth } from '../auth/AuthContext';

export function LoginGate() {
  const { login, error } = useAuth();

  return (
    <main className="flex min-h-screen items-center justify-center bg-gradient-to-br from-slate-950 via-indigo-950 to-slate-900 px-4 py-12 text-white">
      <div className="w-full max-w-lg rounded-3xl border border-white/10 bg-white/5 p-8 shadow-2xl backdrop-blur-md">
        <div className="flex items-center gap-3">
          <div className="flex h-12 w-12 items-center justify-center rounded-2xl bg-indigo-500 text-white shadow-lg shadow-indigo-500/30">
            <Radar className="h-7 w-7" aria-hidden="true" />
          </div>
          <div>
            <h1 className="text-2xl font-bold tracking-tight">CareerRadar</h1>
            <p className="text-sm text-indigo-200">
              Plataforma Multi-Mercado de Matching de Vagas (BR &amp; Global)
            </p>
          </div>
        </div>

        <p className="mt-6 text-sm leading-relaxed text-slate-300">
          Acompanhe vagas CLT/PJ no Brasil e oportunidades internacionais Contractor/EOR com score
          ponderado por IA, sugestões de currículo no idioma da vaga e pipeline Kanban pessoal.
        </p>

        <ul className="mt-6 space-y-2.5 text-sm text-slate-200">
          <li className="flex items-center gap-2.5">
            <Globe className="h-4 w-4 text-emerald-400" aria-hidden="true" />
            <span>Filtros separados para Brasil (BRL) e Internacional (USD / EUR)</span>
          </li>
          <li className="flex items-center gap-2.5">
            <ShieldCheck className="h-4 w-4 text-indigo-400" aria-hidden="true" />
            <span>Autenticação segura OIDC + PKCE via Keycloak</span>
          </li>
        </ul>

        {error ? (
          <div
            role="alert"
            className="mt-6 flex items-start gap-2.5 rounded-xl border border-rose-400/40 bg-rose-950/60 p-3.5 text-sm text-rose-100"
          >
            <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-rose-300" aria-hidden="true" />
            <span>{error}</span>
          </div>
        ) : null}

        <button
          type="button"
          onClick={() => void login()}
          className="mt-7 inline-flex w-full items-center justify-center gap-2 rounded-xl bg-indigo-500 px-5 py-3 text-sm font-semibold text-white shadow-lg shadow-indigo-500/25 transition hover:bg-indigo-400"
        >
          <Lock className="h-4 w-4" aria-hidden="true" />
          Entrar com Keycloak (OIDC PKCE)
        </button>

        <p className="mt-4 text-center text-xs text-slate-400">
          Ambiente local: use <code className="rounded bg-white/10 px-1.5 py-0.5">dev-user</code> /{' '}
          <code className="rounded bg-white/10 px-1.5 py-0.5">devpassword</code> no Keycloak em{' '}
          <code className="rounded bg-white/10 px-1.5 py-0.5">localhost:8180</code>.
        </p>
      </div>
    </main>
  );
}
