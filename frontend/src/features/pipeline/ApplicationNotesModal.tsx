import { useEffect, useState, type SyntheticEvent } from 'react';
import type { ApplicationItem, ApplicationStatus } from '../../lib/schemas';
import { APPLICATION_STATUS_META, APPLICATION_STATUS_ORDER } from '../../lib/formatters';
import { ModalDialog } from '../../components/ui/ModalDialog';

interface ApplicationNotesModalProps {
  application: ApplicationItem | null;
  onClose: () => void;
  onSave: (applicationId: string, status: ApplicationStatus, notes: string) => void;
  isSaving: boolean;
}

const MAX_NOTES_LENGTH = 4000;

export function ApplicationNotesModal({
  application,
  onClose,
  onSave,
  isSaving,
}: ApplicationNotesModalProps) {
  const [notes, setNotes] = useState('');
  const [status, setStatus] = useState<ApplicationStatus>('SAVED');

  useEffect(() => {
    if (application) {
      setNotes(application.notes ?? '');
      setStatus(application.status);
    }
  }, [application]);

  const handleSubmit = (event: SyntheticEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (!application) return;
    onSave(application.id, status, notes.trim());
    onClose();
  };

  return (
    <ModalDialog
      open={application !== null}
      onClose={onClose}
      title="Notas da Candidatura"
      subtitle={
        application
          ? `${application.jobTitle ?? 'Vaga'} · ${application.company ?? 'Empresa'}`
          : undefined
      }
      variant="modal"
    >
      {application ? (
        <form onSubmit={handleSubmit} className="space-y-4">
          <div>
            <label htmlFor="modal-app-status" className="block text-sm font-medium text-slate-700">
              Etapa no Pipeline
            </label>
            <select
              id="modal-app-status"
              name="status"
              value={status}
              onChange={(e) => setStatus(e.target.value as ApplicationStatus)}
              className="mt-1.5 w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-indigo-500"
            >
              {APPLICATION_STATUS_ORDER.map((columnStatus) => (
                <option key={columnStatus} value={columnStatus}>
                  {APPLICATION_STATUS_META[columnStatus].label}
                </option>
              ))}
            </select>
          </div>

          <div>
            <div className="flex items-center justify-between">
              <label htmlFor="modal-app-notes" className="block text-sm font-medium text-slate-700">
                Notas, contatos e feedbacks de entrevista
              </label>
              <span className="text-xs text-slate-400">
                {notes.length}/{MAX_NOTES_LENGTH}
              </span>
            </div>
            <textarea
              id="modal-app-notes"
              name="notes"
              rows={6}
              maxLength={MAX_NOTES_LENGTH}
              value={notes}
              onChange={(e) => setNotes(e.target.value)}
              placeholder="Ex.: Entrevista técnica com Staff Engineer quinta-feira às 15h. Revisar System Design e Kafka..."
              className="mt-1.5 w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm text-slate-900 placeholder:text-slate-400 focus:border-indigo-500"
            />
          </div>

          <div className="flex items-center justify-end gap-2.5 border-t border-slate-100 pt-4">
            <button
              type="button"
              onClick={onClose}
              className="rounded-lg border border-slate-200 px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              Cancelar
            </button>
            <button
              type="submit"
              disabled={isSaving}
              className="rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-60"
            >
              {isSaving ? 'Salvando…' : 'Salvar notas'}
            </button>
          </div>
        </form>
      ) : null}
    </ModalDialog>
  );
}
