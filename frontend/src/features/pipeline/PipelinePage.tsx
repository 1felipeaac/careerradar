import { useEffect, useMemo, useState, type DragEvent } from 'react';
import { Link } from 'react-router-dom';
import { ArrowRight } from 'lucide-react';
import type { ApplicationItem, ApplicationStatus, JobMarket } from '../../lib/schemas';
import { APPLICATION_STATUS_META, APPLICATION_STATUS_ORDER } from '../../lib/formatters';
import { useApplicationsQuery, useUpdateApplicationMutation } from './useApplications';
import { KanbanCard } from './KanbanCard';
import { ApplicationNotesModal } from './ApplicationNotesModal';
import { EmptyState, ErrorState, LoadingCardsSkeleton } from '../../components/ui/StateFeedback';

export function PipelinePage() {
  const { data: applications, isPending, isError, error, refetch } = useApplicationsQuery();
  const updateMutation = useUpdateApplicationMutation();

  const [marketFilter, setMarketFilter] = useState<'ALL' | JobMarket>('ALL');
  const [editingApp, setEditingApp] = useState<ApplicationItem | null>(null);
  const [dragOverColumn, setDragOverColumn] = useState<ApplicationStatus | null>(null);
  const [feedback, setFeedback] = useState<string | null>(null);

  useEffect(() => {
    document.title = 'Pipeline Kanban | CareerRadar';
  }, []);

  const filteredApplications = useMemo(() => {
    const list = applications ?? [];
    if (marketFilter === 'ALL') return list;
    return list.filter((item) => item.market === marketFilter);
  }, [applications, marketFilter]);

  const groupedByStatus = useMemo(() => {
    const map: Record<ApplicationStatus, ApplicationItem[]> = {
      SAVED: [],
      APPLIED: [],
      INTERVIEW: [],
      OFFER: [],
      REJECTED: [],
    };
    for (const item of filteredApplications) {
      map[item.status].push(item);
    }
    return map;
  }, [filteredApplications]);

  const handleMoveStatus = (applicationId: string, nextStatus: ApplicationStatus) => {
    setFeedback(null);
    updateMutation.mutate(
      { applicationId, payload: { status: nextStatus } },
      {
        onSuccess: () => {
          setFeedback(`Candidatura movida para ${APPLICATION_STATUS_META[nextStatus].label}.`);
        },
      },
    );
  };

  const handleSaveNotes = (applicationId: string, status: ApplicationStatus, notes: string) => {
    setFeedback(null);
    updateMutation.mutate(
      { applicationId, payload: { status, notes } },
      {
        onSuccess: () => {
          setFeedback('Notas da candidatura atualizadas.');
        },
      },
    );
  };

  const handleDragStart = (event: DragEvent<HTMLElement>, applicationId: string) => {
    event.dataTransfer.setData('text/plain', applicationId);
    event.dataTransfer.effectAllowed = 'move';
  };

  const handleDragOver = (event: DragEvent<HTMLElement>, columnStatus: ApplicationStatus) => {
    event.preventDefault();
    event.dataTransfer.dropEffect = 'move';
    if (dragOverColumn !== columnStatus) {
      setDragOverColumn(columnStatus);
    }
  };

  const handleDrop = (event: DragEvent<HTMLElement>, targetStatus: ApplicationStatus) => {
    event.preventDefault();
    setDragOverColumn(null);
    const applicationId = event.dataTransfer.getData('text/plain');
    if (!applicationId) return;
    const current = applications?.find((item) => item.id === applicationId);
    if (current && current.status !== targetStatus) {
      handleMoveStatus(applicationId, targetStatus);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-end">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">Pipeline Kanban</h1>
          <p className="mt-1 text-sm text-slate-600">
            Arraste cards ou altere a etapa para mover suas candidaturas com atualização otimista.
          </p>
        </div>

        <div className="flex items-center gap-2">
          <label htmlFor="pipeline-market-filter" className="text-xs font-medium text-slate-600">
            Mercado:
          </label>
          <select
            id="pipeline-market-filter"
            value={marketFilter}
            onChange={(e) => setMarketFilter(e.target.value as 'ALL' | JobMarket)}
            className="rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900"
          >
            <option value="ALL">Todos</option>
            <option value="NATIONAL_BR">Brasil 🇧🇷</option>
            <option value="INTERNATIONAL">Internacional 🌎</option>
          </select>
        </div>
      </div>

      {feedback ? (
        <div
          role="status"
          aria-live="polite"
          className="rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm font-medium text-emerald-900"
        >
          {feedback}
        </div>
      ) : null}

      {updateMutation.isError ? (
        <div
          role="alert"
          className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm font-medium text-rose-900"
        >
          Erro ao atualizar candidatura (alteração revertida):{' '}
          {updateMutation.error instanceof Error
            ? updateMutation.error.message
            : 'tente novamente.'}
        </div>
      ) : null}

      {isPending ? (
        <LoadingCardsSkeleton count={4} />
      ) : isError ? (
        <ErrorState
          title="Erro ao carregar o Pipeline Kanban"
          message={
            error instanceof Error
              ? error.message
              : 'Não foi possível carregar suas candidaturas.'
          }
          onRetry={() => void refetch()}
        />
      ) : applications.length === 0 ? (
        <EmptyState
          title="Seu pipeline Kanban ainda está vazio"
          description="Salve vagas promissoras no Radar de Vagas para acompanhar entrevistas, propostas e anotações aqui."
          action={
            <Link
              to="/"
              className="inline-flex items-center gap-1.5 rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700"
            >
              Explorar Radar de Vagas
              <ArrowRight className="h-4 w-4" aria-hidden="true" />
            </Link>
          }
        />
      ) : (
        <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-5">
          {APPLICATION_STATUS_ORDER.map((columnStatus) => {
            const meta = APPLICATION_STATUS_META[columnStatus];
            const items = groupedByStatus[columnStatus];
            const isOver = dragOverColumn === columnStatus;

            return (
              <section
                key={columnStatus}
                aria-labelledby={`col-heading-${columnStatus}`}
                data-testid={`kanban-column-${columnStatus}`}
                onDragOver={(e) => handleDragOver(e, columnStatus)}
                onDragLeave={() => setDragOverColumn(null)}
                onDrop={(e) => handleDrop(e, columnStatus)}
                className={`flex min-h-[24rem] flex-col rounded-2xl border border-t-4 bg-slate-100/70 p-3 transition ${
                  meta.columnAccent
                } ${isOver ? 'border-indigo-400 bg-indigo-50/70' : 'border-slate-200'}`}
              >
                <header className="mb-3 flex items-center justify-between px-1">
                  <div>
                    <h2
                      id={`col-heading-${columnStatus}`}
                      className="text-sm font-bold text-slate-900"
                    >
                      {meta.label}
                    </h2>
                    <p className="text-[11px] text-slate-500">{meta.description}</p>
                  </div>
                  <span className="inline-flex h-6 min-w-6 items-center justify-center rounded-full bg-white px-2 text-xs font-bold text-slate-700 shadow-2xs">
                    {items.length}
                  </span>
                </header>

                <div className="flex flex-1 flex-col gap-2.5">
                  {items.length === 0 ? (
                    <p className="rounded-xl border border-dashed border-slate-300/80 px-3 py-6 text-center text-xs text-slate-400">
                      Nenhuma vaga em {meta.label}
                    </p>
                  ) : (
                    items.map((item) => (
                      <KanbanCard
                        key={item.id}
                        application={item}
                        onMoveStatus={handleMoveStatus}
                        onOpenNotes={setEditingApp}
                        onDragStart={handleDragStart}
                      />
                    ))
                  )}
                </div>
              </section>
            );
          })}
        </div>
      )}

      <ApplicationNotesModal
        application={editingApp}
        onClose={() => setEditingApp(null)}
        onSave={handleSaveNotes}
        isSaving={updateMutation.isPending}
      />
    </div>
  );
}
