import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import {
  Briefcase,
  Globe,
  Kanban,
  LogOut,
  Radar,
  UserCircle2,
} from 'lucide-react';
import { useAuth } from '../auth/AuthContext';
import { useActiveMarket, type ActiveMarketFilter } from '../context/MarketContext';

const MARKET_INDICATOR: Record<
  ActiveMarketFilter,
  { label: string; short: string; pillClass: string }
> = {
  ALL: {
    label: 'Mercado: Todos (BR + Global)',
    short: 'Todos',
    pillClass: 'bg-slate-100 text-slate-800 border-slate-200',
  },
  NATIONAL_BR: {
    label: 'Mercado ativo: Brasil 🇧🇷',
    short: 'Brasil 🇧🇷',
    pillClass: 'bg-emerald-50 text-emerald-800 border-emerald-200',
  },
  INTERNATIONAL: {
    label: 'Mercado ativo: Internacional 🌎',
    short: 'Internacional 🌎',
    pillClass: 'bg-indigo-50 text-indigo-800 border-indigo-200',
  },
};

const MARKET_CYCLE: readonly ActiveMarketFilter[] = ['ALL', 'NATIONAL_BR', 'INTERNATIONAL'];

function getUserInitials(name: string): string {
  const parts = name.trim().split(/\s+/).filter(Boolean);
  if (parts.length === 0) return 'CR';
  const first = parts[0]?.[0] ?? '';
  const last = parts.length > 1 ? (parts[parts.length - 1]?.[0] ?? '') : '';
  return (first + last).toUpperCase() || 'CR';
}

export function Layout() {
  const { user, logout } = useAuth();
  const { activeMarket, setActiveMarket } = useActiveMarket();
  const navigate = useNavigate();

  const marketMeta = MARKET_INDICATOR[activeMarket];

  const handleCycleMarket = () => {
    const currentIndex = MARKET_CYCLE.indexOf(activeMarket);
    const nextMarket = MARKET_CYCLE[(currentIndex + 1) % MARKET_CYCLE.length] ?? 'ALL';
    setActiveMarket(nextMarket);
    void navigate('/');
  };

  const navLinkClass = ({ isActive }: { isActive: boolean }) =>
    `inline-flex items-center gap-2 rounded-lg px-3 py-2 text-sm font-medium transition ${
      isActive
        ? 'bg-indigo-50 text-indigo-700'
        : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900'
    }`;

  return (
    <div className="flex min-h-screen flex-col bg-slate-50">
      <a
        href="#main-content"
        className="visually-hidden-focusable fixed left-3 top-3 z-50 rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white shadow-lg"
      >
        Pular para o conteúdo principal
      </a>

      <header className="sticky top-0 z-30 border-b border-slate-200 bg-white/95 backdrop-blur">
        <div className="mx-auto flex max-w-7xl flex-wrap items-center justify-between gap-3 px-4 py-3 sm:px-6 lg:px-8">
          <div className="flex items-center gap-6">
            <NavLink
              to="/"
              className="flex items-center gap-2.5 text-slate-900"
              aria-label="CareerRadar — Ir para o Radar de Vagas"
            >
              <span className="flex h-9 w-9 items-center justify-center rounded-xl bg-indigo-600 text-white shadow-sm">
                <Radar className="h-5 w-5" aria-hidden="true" />
              </span>
              <span className="text-base font-bold tracking-tight">CareerRadar</span>
            </NavLink>

            <nav aria-label="Navegação principal" className="flex items-center gap-1">
              <NavLink to="/" end className={navLinkClass}>
                <Briefcase className="h-4 w-4" aria-hidden="true" />
                <span>Radar de Vagas</span>
              </NavLink>
              <NavLink to="/pipeline" className={navLinkClass}>
                <Kanban className="h-4 w-4" aria-hidden="true" />
                <span>Pipeline Kanban</span>
              </NavLink>
              <NavLink to="/profile" className={navLinkClass}>
                <UserCircle2 className="h-4 w-4" aria-hidden="true" />
                <span>Perfil &amp; Analytics</span>
              </NavLink>
            </nav>
          </div>

          <div className="flex items-center gap-3">
            <button
              type="button"
              onClick={handleCycleMarket}
              title="Clique para alternar o mercado ativo"
              aria-label={`${marketMeta.label}. Clique para alternar mercado`}
              className={`inline-flex items-center gap-1.5 rounded-full border px-3 py-1.5 text-xs font-semibold transition hover:brightness-95 ${marketMeta.pillClass}`}
            >
              <Globe className="h-3.5 w-3.5" aria-hidden="true" />
              <span className="hidden sm:inline">{marketMeta.label}</span>
              <span className="sm:hidden">{marketMeta.short}</span>
            </button>

            {user ? (
              <div className="flex items-center gap-2.5 border-l border-slate-200 pl-3">
                <div className="flex h-8 w-8 items-center justify-center rounded-full bg-indigo-100 text-xs font-bold text-indigo-800">
                  {getUserInitials(user.name)}
                </div>
                <div className="hidden text-left md:block">
                  <p className="text-xs font-semibold leading-tight text-slate-900">{user.name}</p>
                  {user.email ? (
                    <p className="text-[11px] leading-tight text-slate-500">{user.email}</p>
                  ) : null}
                </div>
                <button
                  type="button"
                  onClick={() => void logout()}
                  className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 px-2.5 py-1.5 text-xs font-medium text-slate-700 transition hover:bg-rose-50 hover:border-rose-200 hover:text-rose-700"
                  aria-label="Sair da conta (Logout OIDC)"
                >
                  <LogOut className="h-3.5 w-3.5" aria-hidden="true" />
                  <span>Sair</span>
                </button>
              </div>
            ) : null}
          </div>
        </div>
      </header>

      <main id="main-content" className="mx-auto w-full max-w-7xl flex-1 px-4 py-6 sm:px-6 lg:px-8">
        <Outlet />
      </main>
    </div>
  );
}
