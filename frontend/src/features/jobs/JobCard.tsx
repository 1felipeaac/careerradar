import {
  BookmarkCheck,
  BookmarkPlus,
  Building2,
  Calendar,
  ExternalLink,
  Eye,
  Languages,
  MapPin,
  Wallet,
} from 'lucide-react';
import { Link } from 'react-router-dom';
import type { JobSummary } from '../../lib/schemas';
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

interface JobCardProps {
  job: JobSummary;
  onInspectMatch: (jobId: string) => void;
  onSaveToKanban: (jobId: string) => void;
  isSaving: boolean;
}

export function JobCard({ job, onInspectMatch, onSaveToKanban, isSaving }: JobCardProps) {
  const marketMeta = MARKET_LABELS[job.market];
  const isTracked = job.applicationStatus !== null;
  const trackedMeta = job.applicationStatus ? APPLICATION_STATUS_META[job.applicationStatus] : null;

  return (
    <article className="flex flex-col justify-between rounded-2xl border border-slate-200 bg-white p-5 shadow-xs transition hover:border-indigo-200 hover:shadow-md">
      <div>
        <div className="flex items-start justify-between gap-4">
          <div className="min-w-0 flex-1">
            <div className="flex flex-wrap items-center gap-1.5">
              <Badge variant={job.market === 'NATIONAL_BR' ? 'br' : 'intl'}>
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

            <h2 className="mt-3 text-base font-semibold text-slate-900">
              <button
                type="button"
                onClick={() => onInspectMatch(job.id)}
                className="text-left transition hover:text-indigo-700"
              >
                {job.title}
              </button>
            </h2>

            <div className="mt-1.5 flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-slate-600">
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
              <span className="inline-flex items-center gap-1">
                <Calendar className="h-3.5 w-3.5 text-slate-400" aria-hidden="true" />
                {formatShortDate(job.publishedAt ?? job.ingestedAt)}
              </span>
            </div>
          </div>

          <ScoreBadge score={job.totalScore} />
        </div>

        <div className="mt-4 flex flex-wrap items-center justify-between gap-2 rounded-xl bg-slate-50 px-3.5 py-2.5 text-sm">
          <div className="flex items-center gap-2 font-medium text-slate-800">
            <Wallet className="h-4 w-4 text-emerald-600" aria-hidden="true" />
            <span>{formatSalaryRange(job.salaryRange)}</span>
          </div>
          <span className="text-xs font-medium text-slate-500">
            {SENIORITY_LABELS[job.seniorityLevel]} · {job.source}
          </span>
        </div>

        {job.matchedSkills.length > 0 || job.missingSkills.length > 0 ? (
          <div className="mt-3.5 flex flex-wrap gap-1.5" aria-label="Resumo de skills">
            {job.matchedSkills.slice(0, 4).map((skill) => (
              <span
                key={`m-${skill}`}
                className="rounded-md bg-emerald-50 px-2 py-0.5 text-xs font-medium text-emerald-800"
              >
                ✓ {skill}
              </span>
            ))}
            {job.missingSkills.slice(0, 2).map((skill) => (
              <span
                key={`g-${skill}`}
                className="rounded-md bg-amber-50 px-2 py-0.5 text-xs font-medium text-amber-800"
              >
                ! {skill}
              </span>
            ))}
          </div>
        ) : null}
      </div>

      <footer className="mt-5 flex flex-wrap items-center justify-between gap-2 border-t border-slate-100 pt-3.5">
        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={() => onInspectMatch(job.id)}
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-2 text-xs font-semibold text-slate-700 transition hover:border-indigo-300 hover:bg-indigo-50 hover:text-indigo-700"
          >
            <Eye className="h-3.5 w-3.5" aria-hidden="true" />
            Ver Match
          </button>
          <a
            href={job.sourceUrl}
            target="_blank"
            rel="noopener noreferrer"
            className="inline-flex items-center gap-1 rounded-lg px-2.5 py-2 text-xs font-medium text-slate-500 transition hover:bg-slate-100 hover:text-slate-800"
            aria-label={`Abrir vaga original ${job.title} em nova aba`}
          >
            <span>Original</span>
            <ExternalLink className="h-3.5 w-3.5" aria-hidden="true" />
          </a>
        </div>

        {isTracked && trackedMeta ? (
          <Link
            to="/pipeline"
            className={`inline-flex items-center gap-1.5 rounded-lg border px-3 py-2 text-xs font-semibold transition hover:brightness-95 ${trackedMeta.badgeClass}`}
          >
            <BookmarkCheck className="h-3.5 w-3.5" aria-hidden="true" />
            <span>No Kanban: {trackedMeta.label}</span>
          </Link>
        ) : (
          <button
            type="button"
            disabled={isSaving}
            onClick={() => onSaveToKanban(job.id)}
            className="inline-flex items-center gap-1.5 rounded-lg bg-indigo-600 px-3.5 py-2 text-xs font-semibold text-white shadow-xs transition hover:bg-indigo-700 disabled:cursor-not-allowed disabled:opacity-60"
          >
            <BookmarkPlus className="h-3.5 w-3.5" aria-hidden="true" />
            <span>{isSaving ? 'Salvando…' : 'Salvar no Kanban'}</span>
          </button>
        )}
      </footer>
    </article>
  );
}
