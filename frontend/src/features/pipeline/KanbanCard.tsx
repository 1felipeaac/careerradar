import type { DragEvent } from 'react';
import { Building2, ExternalLink, GripVertical, StickyNote } from 'lucide-react';
import { Link } from 'react-router-dom';
import type { ApplicationItem, ApplicationStatus } from '../../lib/schemas';
import {
  APPLICATION_STATUS_META,
  APPLICATION_STATUS_ORDER,
  CONTRACT_LABELS,
  MARKET_LABELS,
  WORK_MODEL_LABELS,
} from '../../lib/formatters';
import { Badge } from '../../components/ui/Badge';
import { ScoreBadge } from '../../components/ui/ScoreBadge';

interface KanbanCardProps {
  application: ApplicationItem;
  onMoveStatus: (applicationId: string, nextStatus: ApplicationStatus) => void;
  onOpenNotes: (application: ApplicationItem) => void;
  onDragStart: (event: DragEvent<HTMLElement>, applicationId: string) => void;
}

export function KanbanCard({
  application,
  onMoveStatus,
  onOpenNotes,
  onDragStart,
}: KanbanCardProps) {
  const marketMeta = application.market ? MARKET_LABELS[application.market] : null;
  const title = application.jobTitle ?? 'Vaga sem título';

  return (
    <article
      draggable
      onDragStart={(e) => onDragStart(e, application.id)}
      className="rounded-xl border border-slate-200 bg-white p-3.5 shadow-xs transition hover:border-indigo-200 hover:shadow-sm"
    >
      <div className="flex items-start justify-between gap-2">
        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center gap-1">
            {marketMeta ? (
              <Badge variant={application.market === 'NATIONAL_BR' ? 'br' : 'intl'}>
                <span aria-hidden="true">{marketMeta.flag}</span>
                <span>{marketMeta.shortLabel}</span>
              </Badge>
            ) : null}
            {application.contractType ? (
              <Badge variant="neutral">{CONTRACT_LABELS[application.contractType]}</Badge>
            ) : null}
            {application.workModel ? (
              <Badge variant="sky">{WORK_MODEL_LABELS[application.workModel]}</Badge>
            ) : null}
          </div>

          <h3 className="mt-2 text-sm font-semibold text-slate-900">
            <Link to={`/jobs/${application.jobPostingId}`} className="hover:text-indigo-700">
              {title}
            </Link>
          </h3>

          {application.company ? (
            <p className="mt-0.5 flex items-center gap-1 text-xs text-slate-600">
              <Building2 className="h-3.5 w-3.5 text-slate-400" aria-hidden="true" />
              <span className="truncate">{application.company}</span>
            </p>
          ) : null}
        </div>

        <div className="flex flex-col items-end gap-1.5">
          <GripVertical className="h-4 w-4 cursor-grab text-slate-300" aria-hidden="true" />
          <ScoreBadge score={application.totalScore} size="sm" />
        </div>
      </div>

      {application.notes ? (
        <p className="mt-2.5 line-clamp-2 rounded-lg bg-amber-50/70 px-2.5 py-1.5 text-xs text-amber-950">
          {application.notes}
        </p>
      ) : null}

      <div className="mt-3 flex flex-wrap items-center justify-between gap-2 border-t border-slate-100 pt-2.5">
        <label className="sr-only" htmlFor={`status-${application.id}`}>
          Etapa para {title}
        </label>
        <select
          id={`status-${application.id}`}
          aria-label={`Mover ${title} para etapa`}
          value={application.status}
          onChange={(e) => onMoveStatus(application.id, e.target.value as ApplicationStatus)}
          className="rounded-lg border border-slate-200 bg-slate-50 px-2 py-1 text-xs font-medium text-slate-700 focus:border-indigo-500"
        >
          {APPLICATION_STATUS_ORDER.map((statusOption) => (
            <option key={statusOption} value={statusOption}>
              {APPLICATION_STATUS_META[statusOption].label}
            </option>
          ))}
        </select>

        <div className="flex items-center gap-1">
          <button
            type="button"
            onClick={() => onOpenNotes(application)}
            className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-2 py-1 text-xs font-medium text-slate-700 hover:bg-slate-100"
            aria-label={`Editar notas de ${title}`}
          >
            <StickyNote className="h-3.5 w-3.5" aria-hidden="true" />
            <span>Notas</span>
          </button>

          {application.sourceUrl ? (
            <a
              href={application.sourceUrl}
              target="_blank"
              rel="noopener noreferrer"
              className="inline-flex h-7 w-7 items-center justify-center rounded-lg text-slate-400 hover:bg-slate-100 hover:text-slate-700"
              aria-label={`Abrir link externo de ${title}`}
            >
              <ExternalLink className="h-3.5 w-3.5" aria-hidden="true" />
            </a>
          ) : null}
        </div>
      </div>
    </article>
  );
}
