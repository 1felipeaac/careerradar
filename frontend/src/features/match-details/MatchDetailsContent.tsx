import {
  AlertTriangle,
  BookmarkCheck,
  BookmarkPlus,
  Building2,
  CheckCircle2,
  ExternalLink,
  Languages,
  MapPin,
  Sparkles,
  Wallet,
  XCircle,
} from 'lucide-react';
import { Link } from 'react-router-dom';
import { useJobDetailQuery } from '../jobs/useJobs';
import { useCreateApplicationMutation } from '../pipeline/useApplications';
import {
  APPLICATION_STATUS_META,
  CONTRACT_LABELS,
  ENGLISH_LABELS,
  formatSalaryRange,
  formatShortDate,
  MARKET_LABELS,
  SENIORITY_LABELS,
  WORK_MODEL_LABELS,
} from '../../lib/formatters';
import { Badge } from '../../components/ui/Badge';
import { ScoreBadge } from '../../components/ui/ScoreBadge';
import { ErrorState, LoadingCardsSkeleton } from '../../components/ui/StateFeedback';

interface ScoreRowProps {
  label: string;
  weightLabel: string;
  score: number;
}

function ScoreProgressRow({ label, weightLabel, score }: ScoreRowProps) {
  const barColor =
    score >= 80 ? 'bg-emerald-500' : score >= 60 ? 'bg-amber-500' : 'bg-rose-500';

  return (
    <div>
      <div className="flex items-center justify-between text-xs">
        <span className="font-medium text-slate-700">
          {label} <span className="text-slate-400">({weightLabel})</span>
        </span>
        <span className="font-semibold text-slate-900">{score}/100</span>
      </div>
      <div className="mt-1.5 h-2 w-full overflow-hidden rounded-full bg-slate-100">
        <div
          className={`h-full rounded-full transition-all ${barColor}`}
          style={{ width: `${Math.min(100, Math.max(0, score))}%` }}
        />
      </div>
    </div>
  );
}

interface MatchDetailsContentProps {
  jobId: string;
}

export function MatchDetailsContent({ jobId }: MatchDetailsContentProps) {
  const { data: job, isPending, isError, error, refetch } = useJobDetailQuery(jobId);
  const createAppMutation = useCreateApplicationMutation();

  if (isPending) {
    return <LoadingCardsSkeleton count={2} />;
  }

  if (isError) {
    return (
      <ErrorState
        title="Erro ao carregar detalhes do match"
        message={error instanceof Error ? error.message : 'Vaga não encontrada.'}
        onRetry={() => void refetch()}
      />
    );
  }

  const marketMeta = MARKET_LABELS[job.market];
  const evaluation = job.matchEvaluation;
  const isIntl = job.market === 'INTERNATIONAL';
  const suggestionLang = isIntl ? 'en' : 'pt-BR';
  const trackedMeta = job.applicationStatus ? APPLICATION_STATUS_META[job.applicationStatus] : null;

  return (
    <div className="space-y-6">
      <section className="rounded-2xl border border-slate-200 bg-slate-50/70 p-4">
        <div className="flex items-start justify-between gap-4">
          <div className="min-w-0 flex-1">
            <div className="flex flex-wrap items-center gap-1.5">
              <Badge variant={isIntl ? 'intl' : 'br'}>
                <span aria-hidden="true">{marketMeta.flag}</span>
                <span>{marketMeta.label}</span>
              </Badge>
              <Badge variant="neutral">{CONTRACT_LABELS[job.contractType]}</Badge>
              <Badge variant="sky">{WORK_MODEL_LABELS[job.workModel]}</Badge>
              <Badge variant="indigo">
                <Languages className="h-3 w-3" aria-hidden="true" />
                <span>{ENGLISH_LABELS[job.englishRequirement]}</span>
              </Badge>
            </div>

            <h2 className="mt-2.5 text-lg font-bold text-slate-900">{job.title}</h2>
            <div className="mt-1 flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-slate-600">
              <span className="inline-flex items-center gap-1 font-medium text-slate-800">
                <Building2 className="h-3.5 w-3.5 text-slate-400" aria-hidden="true" />
                {job.company}
              </span>
              {job.location ? (
                <span className="inline-flex items-center gap-1">
                  <MapPin className="h-3.5 w-3.5 text-slate-400" aria-hidden="true" />
                  {job.location}
                </span>
              ) : null}
              <span>{SENIORITY_LABELS[job.seniorityLevel]}</span>
            </div>

            <div className="mt-3 flex items-center gap-2 text-sm font-semibold text-slate-800">
              <Wallet className="h-4 w-4 text-emerald-600" aria-hidden="true" />
              <span>{formatSalaryRange(job.salaryRange)}</span>
            </div>
          </div>

          <ScoreBadge score={evaluation?.totalScore ?? null} size="lg" />
        </div>

        <div className="mt-4 flex flex-wrap items-center gap-2.5 border-t border-slate-200/80 pt-3.5">
          {trackedMeta ? (
            <Link
              to="/pipeline"
              className={`inline-flex items-center gap-1.5 rounded-lg border px-3.5 py-2 text-xs font-semibold ${trackedMeta.badgeClass}`}
            >
              <BookmarkCheck className="h-4 w-4" aria-hidden="true" />
              No Kanban: {trackedMeta.label}
            </Link>
          ) : (
            <button
              type="button"
              disabled={createAppMutation.isPending}
              onClick={() => createAppMutation.mutate({ jobPostingId: job.id })}
              className="inline-flex items-center gap-1.5 rounded-lg bg-indigo-600 px-3.5 py-2 text-xs font-semibold text-white hover:bg-indigo-700 disabled:opacity-60"
            >
              <BookmarkPlus className="h-4 w-4" aria-hidden="true" />
              {createAppMutation.isPending ? 'Salvando…' : 'Salvar no Kanban'}
            </button>
          )}
          <a
            href={job.sourceUrl}
            target="_blank"
            rel="noopener noreferrer"
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-100"
          >
            <span>Abrir vaga original</span>
            <ExternalLink className="h-3.5 w-3.5" aria-hidden="true" />
          </a>
        </div>
      </section>

      {evaluation ? (
        <>
          <section aria-labelledby="breakdown-heading" className="space-y-3">
            <div className="flex items-center justify-between">
              <h2 id="breakdown-heading" className="text-sm font-semibold text-slate-900">
                Breakdown da Pontuação
              </h2>
              {evaluation.aiModelUsed ? (
                <span className="inline-flex items-center gap-1 rounded-full bg-indigo-50 px-2.5 py-0.5 text-[11px] font-medium text-indigo-700">
                  <Sparkles className="h-3 w-3" aria-hidden="true" />
                  {evaluation.aiModelUsed}
                </span>
              ) : null}
            </div>

            <div className="space-y-3 rounded-2xl border border-slate-200 bg-white p-4">
              <ScoreProgressRow
                label="Aderência de Stack"
                weightLabel={isIntl ? '45%' : '50%'}
                score={evaluation.stackScore}
              />
              <ScoreProgressRow
                label="Senioridade & Domínio"
                weightLabel={isIntl ? '25%' : '30%'}
                score={evaluation.seniorityDomainScore}
              />
              <ScoreProgressRow
                label={isIntl ? 'Elegibilidade & Salário' : 'Regime, Modelo & Salário'}
                weightLabel="20%"
                score={evaluation.eligibilitySalaryScore}
              />
              {evaluation.englishViabilityScore !== null ? (
                <ScoreProgressRow
                  label="Viabilidade de Inglês"
                  weightLabel="10%"
                  score={evaluation.englishViabilityScore}
                />
              ) : null}
            </div>

            {evaluation.summary ? (
              <p className="rounded-xl bg-slate-50 p-3.5 text-sm leading-relaxed text-slate-700">
                {evaluation.summary}
              </p>
            ) : null}
          </section>

          <section aria-labelledby="skills-comparison-heading" className="grid gap-4 sm:grid-cols-2">
            <div className="rounded-2xl border border-emerald-200 bg-emerald-50/40 p-4">
              <h2
                id="skills-comparison-heading"
                className="flex items-center gap-2 text-sm font-semibold text-emerald-900"
              >
                <CheckCircle2 className="h-4 w-4 text-emerald-600" aria-hidden="true" />
                Skills Compatíveis ({evaluation.matchedSkills.length})
              </h2>
              {evaluation.matchedSkills.length > 0 ? (
                <ul className="mt-3 flex flex-wrap gap-1.5">
                  {evaluation.matchedSkills.map((skill) => (
                    <li
                      key={skill}
                      className="rounded-full border border-emerald-200 bg-white px-2.5 py-0.5 text-xs font-medium text-emerald-800"
                    >
                      {skill}
                    </li>
                  ))}
                </ul>
              ) : (
                <p className="mt-2 text-xs text-slate-500">Nenhuma skill compatível identificada.</p>
              )}
            </div>

            <div className="rounded-2xl border border-amber-200 bg-amber-50/40 p-4">
              <h3 className="flex items-center gap-2 text-sm font-semibold text-amber-900">
                <XCircle className="h-4 w-4 text-amber-600" aria-hidden="true" />
                Skills Faltantes ({evaluation.missingSkills.length})
              </h3>
              {evaluation.missingSkills.length > 0 ? (
                <ul className="mt-3 flex flex-wrap gap-1.5">
                  {evaluation.missingSkills.map((skill) => (
                    <li
                      key={skill}
                      className="rounded-full border border-amber-200 bg-white px-2.5 py-0.5 text-xs font-medium text-amber-900"
                    >
                      {skill}
                    </li>
                  ))}
                </ul>
              ) : (
                <p className="mt-2 text-xs text-emerald-700">
                  Nenhuma lacuna crítica de skills detectada!
                </p>
              )}
            </div>
          </section>

          {evaluation.redFlags.length > 0 ? (
            <section
              aria-labelledby="red-flags-heading"
              className="rounded-2xl border border-rose-200 bg-rose-50/60 p-4"
            >
              <h2
                id="red-flags-heading"
                className="flex items-center gap-2 text-sm font-semibold text-rose-900"
              >
                <AlertTriangle className="h-4 w-4 text-rose-600" aria-hidden="true" />
                Pontos de Atenção / Red Flags
              </h2>
              <ul className="mt-2.5 list-disc space-y-1.5 pl-5 text-sm text-rose-900">
                {evaluation.redFlags.map((flag) => (
                  <li key={flag}>{flag}</li>
                ))}
              </ul>
            </section>
          ) : null}

          <section
            aria-labelledby="tailoring-heading"
            className="rounded-2xl border border-indigo-200 bg-indigo-50/40 p-4"
          >
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h2
                id="tailoring-heading"
                className="flex items-center gap-2 text-sm font-semibold text-indigo-950"
              >
                <Sparkles className="h-4 w-4 text-indigo-600" aria-hidden="true" />
                Sugestões de Ajuste no CV
              </h2>
              <Badge variant={isIntl ? 'intl' : 'br'}>
                Idioma da vaga: {isIntl ? 'English (EN)' : 'Português (PT-BR)'}
              </Badge>
            </div>
            {evaluation.tailoringSuggestions.length > 0 ? (
              <ol
                lang={suggestionLang}
                className="mt-3 list-decimal space-y-2 pl-5 text-sm leading-relaxed text-slate-800"
              >
                {evaluation.tailoringSuggestions.map((suggestion) => (
                  <li key={suggestion}>{suggestion}</li>
                ))}
              </ol>
            ) : (
              <p className="mt-2 text-xs text-slate-600">
                Sem sugestões adicionais registradas para esta avaliação.
              </p>
            )}
          </section>
        </>
      ) : (
        <div className="rounded-2xl border border-dashed border-slate-300 bg-slate-50 p-5 text-sm text-slate-600">
          Esta vaga ainda não possui avaliação de match calculada pelo motor de IA.
        </div>
      )}

      {job.description ? (
        <section aria-labelledby="job-desc-heading" className="space-y-2">
          <h2 id="job-desc-heading" className="text-sm font-semibold text-slate-900">
            Descrição da Vaga
          </h2>
          <p className="whitespace-pre-line rounded-2xl border border-slate-200 bg-white p-4 text-sm leading-relaxed text-slate-700">
            {job.description}
          </p>
          <p className="text-xs text-slate-400">
            Publicada em {formatShortDate(job.publishedAt ?? job.ingestedAt)} · Fonte: {job.source}
          </p>
        </section>
      ) : null}
    </div>
  );
}
