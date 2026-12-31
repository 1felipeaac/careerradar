import { useCallback, useEffect, useState, type KeyboardEvent } from 'react';
import {
  ChevronLeft,
  ChevronRight,
  RotateCcw,
  Search,
  SlidersHorizontal,
} from 'lucide-react';
import { useActiveMarket, type ActiveMarketFilter } from '../../context/MarketContext';
import type { ContractType, EnglishRequirement, WorkModel } from '../../lib/schemas';
import { useJobsQuery } from './useJobs';
import type { JobSearchParams, JobSortOption } from './jobsApi';
import { useCreateApplicationMutation } from '../pipeline/useApplications';
import { JobCard } from './JobCard';
import { MatchDetailsDrawer } from '../match-details/MatchDetailsDrawer';
import { EmptyState, ErrorState, LoadingCardsSkeleton } from '../../components/ui/StateFeedback';

const MARKET_TABS: readonly { id: ActiveMarketFilter; label: string; badge: string }[] = [
  { id: 'ALL', label: 'Todas', badge: 'BR + Global' },
  { id: 'NATIONAL_BR', label: 'Brasil', badge: '🇧🇷' },
  { id: 'INTERNATIONAL', label: 'Internacional', badge: '🌎' },
];

export function JobsRadarPage() {
  const { activeMarket, setActiveMarket } = useActiveMarket();

  const [searchText, setSearchText] = useState('');
  const [skillFilter, setSkillFilter] = useState('');
  const [minScore, setMinScore] = useState<string>('');
  const [contractType, setContractType] = useState<ContractType | ''>('');
  const [workModel, setWorkModel] = useState<WorkModel | ''>('');
  const [englishLevel, setEnglishLevel] = useState<EnglishRequirement | ''>('');
  const [sort, setSort] = useState<JobSortOption>('totalScore,desc');
  const [page, setPage] = useState(0);

  const [selectedJobId, setSelectedJobId] = useState<string | null>(null);
  const [savingJobId, setSavingJobId] = useState<string | null>(null);
  const [toastMessage, setToastMessage] = useState<string | null>(null);

  useEffect(() => {
    document.title = 'Radar de Vagas | CareerRadar';
  }, []);

  const queryParams: JobSearchParams = {
    market: activeMarket === 'ALL' ? undefined : activeMarket,
    workModel: workModel || undefined,
    contractType: contractType || undefined,
    englishLevel: englishLevel || undefined,
    minScore: minScore ? Number(minScore) : undefined,
    skill: skillFilter.trim() || undefined,
    search: searchText.trim() || undefined,
    sort,
    page,
    size: 12,
  };

  const { data, isPending, isError, error, refetch, isFetching } = useJobsQuery(queryParams);
  const createAppMutation = useCreateApplicationMutation();

  const hasActiveFilters = Boolean(
    activeMarket !== 'ALL' ||
      searchText.trim() ||
      skillFilter.trim() ||
      minScore ||
      contractType ||
      workModel ||
      englishLevel,
  );

  const handleResetFilters = useCallback(() => {
    setActiveMarket('ALL');
    setSearchText('');
    setSkillFilter('');
    setMinScore('');
    setContractType('');
    setWorkModel('');
    setEnglishLevel('');
    setSort('totalScore,desc');
    setPage(0);
  }, [setActiveMarket]);

  const handleSelectMarket = (market: ActiveMarketFilter) => {
    setActiveMarket(market);
    setPage(0);
  };

  const handleTabKeyDown = (event: KeyboardEvent<HTMLButtonElement>, index: number) => {
    if (event.key !== 'ArrowRight' && event.key !== 'ArrowLeft') return;
    event.preventDefault();
    const delta = event.key === 'ArrowRight' ? 1 : -1;
    const nextIndex = (index + delta + MARKET_TABS.length) % MARKET_TABS.length;
    const nextTab = MARKET_TABS[nextIndex];
    if (nextTab) {
      handleSelectMarket(nextTab.id);
    }
  };

  const handleSaveToKanban = (jobId: string) => {
    setSavingJobId(jobId);
    setToastMessage(null);
    createAppMutation.mutate(
      { jobPostingId: jobId, status: 'SAVED' },
      {
        onSuccess: () => {
          setToastMessage('Vaga salva na coluna Saved do Pipeline Kanban.');
        },
        onSettled: () => {
          setSavingJobId(null);
        },
      },
    );
  };

  const jobs = data?.content ?? [];
  const totalElements = data?.totalElements ?? 0;
  const totalPages = data?.totalPages ?? 0;

  return (
    <div className="space-y-6">
      <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-end">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">Radar de Vagas</h1>
          <p className="mt-1 text-sm text-slate-600">
            Oportunidades avaliadas por IA para Brasil (CLT/PJ) e Internacional (Contractor/EOR).
          </p>
        </div>

        <div
          role="tablist"
          aria-label="Filtrar vagas por mercado"
          className="inline-flex rounded-xl border border-slate-200 bg-white p-1 shadow-xs"
        >
          {MARKET_TABS.map((tab, index) => {
            const selected = activeMarket === tab.id;
            return (
              <button
                key={tab.id}
                type="button"
                role="tab"
                aria-selected={selected}
                tabIndex={selected ? 0 : -1}
                onClick={() => handleSelectMarket(tab.id)}
                onKeyDown={(e) => handleTabKeyDown(e, index)}
                className={`inline-flex items-center gap-1.5 rounded-lg px-3.5 py-2 text-sm font-semibold transition ${
                  selected
                    ? 'bg-indigo-600 text-white shadow-xs'
                    : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900'
                }`}
              >
                <span>{tab.label}</span>
                <span
                  className={`text-xs ${selected ? 'text-indigo-100' : 'text-slate-400'}`}
                  aria-hidden="true"
                >
                  {tab.badge}
                </span>
              </button>
            );
          })}
        </div>
      </div>

      <search aria-label="Filtros do Radar de Vagas">
        <form
          onSubmit={(e) => {
            e.preventDefault();
            setPage(0);
          }}
          className="rounded-2xl border border-slate-200 bg-white p-4 shadow-xs"
        >
          <div className="flex items-center justify-between gap-2 pb-3">
            <span className="inline-flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wide text-slate-500">
              <SlidersHorizontal className="h-3.5 w-3.5" aria-hidden="true" />
              Filtros Inteligentes
            </span>
            {hasActiveFilters ? (
              <button
                type="button"
                onClick={handleResetFilters}
                className="inline-flex items-center gap-1 text-xs font-semibold text-indigo-600 hover:text-indigo-800"
              >
                <RotateCcw className="h-3.5 w-3.5" aria-hidden="true" />
                Limpar filtros
              </button>
            ) : null}
          </div>

          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
            <div className="sm:col-span-2">
              <label htmlFor="jobs-search" className="block text-xs font-medium text-slate-700">
                Buscar por cargo, empresa ou descrição
              </label>
              <div className="relative mt-1">
                <Search
                  className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400"
                  aria-hidden="true"
                />
                <input
                  id="jobs-search"
                  name="search"
                  type="search"
                  value={searchText}
                  onChange={(e) => {
                    setSearchText(e.target.value);
                    setPage(0);
                  }}
                  placeholder="Ex.: Java Senior, Nubank, Staff Backend..."
                  autoCorrect="off"
                  spellCheck={false}
                  className="w-full rounded-xl border border-slate-300 bg-white py-2 pl-9 pr-3 text-sm text-slate-900 placeholder:text-slate-400 focus:border-indigo-500"
                />
              </div>
            </div>

            <div>
              <label htmlFor="jobs-skill" className="block text-xs font-medium text-slate-700">
                Skill específica
              </label>
              <input
                id="jobs-skill"
                name="skill"
                type="text"
                value={skillFilter}
                onChange={(e) => {
                  setSkillFilter(e.target.value);
                  setPage(0);
                }}
                placeholder="Ex.: Spring Boot, React, AWS"
                autoCorrect="off"
                spellCheck={false}
                className="mt-1 w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 placeholder:text-slate-400 focus:border-indigo-500"
              />
            </div>

            <div>
              <label htmlFor="jobs-min-score" className="block text-xs font-medium text-slate-700">
                Score mínimo
              </label>
              <select
                id="jobs-min-score"
                name="minScore"
                value={minScore}
                onChange={(e) => {
                  setMinScore(e.target.value);
                  setPage(0);
                }}
                className="mt-1 w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-500"
              >
                <option value="">Qualquer score</option>
                <option value="50">50+ pontos</option>
                <option value="65">65+ pontos</option>
                <option value="75">75+ pontos (Alto Match)</option>
                <option value="85">85+ pontos (Top Match)</option>
              </select>
            </div>

            <div>
              <label htmlFor="jobs-contract" className="block text-xs font-medium text-slate-700">
                Regime de contratação
              </label>
              <select
                id="jobs-contract"
                name="contractType"
                value={contractType}
                onChange={(e) => {
                  setContractType(e.target.value as ContractType | '');
                  setPage(0);
                }}
                className="mt-1 w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-500"
              >
                <option value="">Todos os regimes</option>
                <option value="CLT">CLT</option>
                <option value="PJ">PJ</option>
                <option value="CONTRACTOR_B2B">Contractor B2B</option>
                <option value="EOR">EOR</option>
                <option value="VISA_SPONSORSHIP">Visa Sponsorship</option>
              </select>
            </div>

            <div>
              <label htmlFor="jobs-work-model" className="block text-xs font-medium text-slate-700">
                Modelo de trabalho
              </label>
              <select
                id="jobs-work-model"
                name="workModel"
                value={workModel}
                onChange={(e) => {
                  setWorkModel(e.target.value as WorkModel | '');
                  setPage(0);
                }}
                className="mt-1 w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-500"
              >
                <option value="">Todos os modelos</option>
                <option value="REMOTE">Remoto</option>
                <option value="HYBRID">Híbrido</option>
                <option value="ONSITE">Presencial</option>
              </select>
            </div>

            <div>
              <label htmlFor="jobs-english" className="block text-xs font-medium text-slate-700">
                Inglês exigido
              </label>
              <select
                id="jobs-english"
                name="englishLevel"
                value={englishLevel}
                onChange={(e) => {
                  setEnglishLevel(e.target.value as EnglishRequirement | '');
                  setPage(0);
                }}
                className="mt-1 w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-500"
              >
                <option value="">Qualquer nível</option>
                <option value="NONE_PT_BR">PT-BR (Sem inglês)</option>
                <option value="TECHNICAL_READING">Leitura Técnica</option>
                <option value="B1">Inglês B1</option>
                <option value="B2">Inglês B2</option>
                <option value="C1_FLUENT">Inglês C1 / Fluente</option>
              </select>
            </div>

            <div>
              <label htmlFor="jobs-sort" className="block text-xs font-medium text-slate-700">
                Ordenar por
              </label>
              <select
                id="jobs-sort"
                name="sort"
                value={sort}
                onChange={(e) => {
                  setSort(e.target.value as JobSortOption);
                  setPage(0);
                }}
                className="mt-1 w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-500"
              >
                <option value="totalScore,desc">Maior Match</option>
                <option value="totalScore,asc">Menor Match</option>
                <option value="publishedAt,desc">Mais Recentes</option>
                <option value="publishedAt,asc">Mais Antigas</option>
              </select>
            </div>
          </div>
        </form>
      </search>

      {toastMessage ? (
        <div
          role="status"
          aria-live="polite"
          className="rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm font-medium text-emerald-900"
        >
          {toastMessage}
        </div>
      ) : null}

      {createAppMutation.isError ? (
        <div
          role="alert"
          className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm font-medium text-rose-900"
        >
          {createAppMutation.error instanceof Error
            ? createAppMutation.error.message
            : 'Não foi possível salvar a vaga no Kanban.'}
        </div>
      ) : null}

      <div className="flex items-center justify-between text-xs text-slate-500">
        <p aria-live="polite">
          {isPending
            ? 'Buscando vagas…'
            : `${totalElements} ${totalElements === 1 ? 'vaga encontrada' : 'vagas encontradas'}`}
          {isFetching && !isPending ? ' · Atualizando…' : ''}
        </p>
      </div>

      {isPending ? (
        <LoadingCardsSkeleton count={4} />
      ) : isError ? (
        <ErrorState
          title="Erro ao carregar o Radar de Vagas"
          message={
            error instanceof Error
              ? error.message
              : 'Não foi possível consultar as vagas na API.'
          }
          onRetry={() => void refetch()}
        />
      ) : jobs.length === 0 ? (
        <EmptyState
          title="Nenhuma vaga encontrada com estes filtros"
          description="Tente flexibilizar o score mínimo, regime ou mercado selecionado para visualizar mais oportunidades."
          action={
            hasActiveFilters ? (
              <button
                type="button"
                onClick={handleResetFilters}
                className="inline-flex items-center gap-1.5 rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700"
              >
                <RotateCcw className="h-4 w-4" aria-hidden="true" />
                Limpar todos os filtros
              </button>
            ) : undefined
          }
        />
      ) : (
        <>
          <div className="grid gap-4 md:grid-cols-2">
            {jobs.map((job) => (
              <JobCard
                key={job.id}
                job={job}
                onInspectMatch={setSelectedJobId}
                onSaveToKanban={handleSaveToKanban}
                isSaving={savingJobId === job.id}
              />
            ))}
          </div>

          {totalPages > 1 ? (
            <nav
              aria-label="Paginação de vagas"
              className="flex items-center justify-between rounded-2xl border border-slate-200 bg-white px-4 py-3"
            >
              <button
                type="button"
                disabled={data.first}
                onClick={() => setPage((p) => Math.max(0, p - 1))}
                className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-3 py-1.5 text-sm font-medium text-slate-700 hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-40"
              >
                <ChevronLeft className="h-4 w-4" aria-hidden="true" />
                Anterior
              </button>
              <span className="text-xs font-medium text-slate-600">
                Página {page + 1} de {totalPages}
              </span>
              <button
                type="button"
                disabled={data.last}
                onClick={() => setPage((p) => p + 1)}
                className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-3 py-1.5 text-sm font-medium text-slate-700 hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-40"
              >
                Próxima
                <ChevronRight className="h-4 w-4" aria-hidden="true" />
              </button>
            </nav>
          ) : null}
        </>
      )}

      <MatchDetailsDrawer jobId={selectedJobId} onClose={() => setSelectedJobId(null)} />
    </div>
  );
}
