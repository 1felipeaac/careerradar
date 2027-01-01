import { useRef, useState, type ChangeEvent } from 'react';
import { CheckCircle2, FileText, Upload } from 'lucide-react';
import type { CandidateProfile, ResumeUploadResponse } from '../../lib/schemas';
import { formatFileSize, formatShortDate } from '../../lib/formatters';
import { useUploadResumeMutation } from './useProfile';

const MAX_PDF_BYTES = 5 * 1024 * 1024;

interface ResumeUploadCardProps {
  profile: CandidateProfile | null;
}

export function ResumeUploadCard({ profile }: ResumeUploadCardProps) {
  const inputRef = useRef<HTMLInputElement>(null);
  const uploadMutation = useUploadResumeMutation();

  const [clientError, setClientError] = useState<string | null>(null);
  const [lastUpload, setLastUpload] = useState<ResumeUploadResponse | null>(null);

  const handleFileChange = (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];
    setClientError(null);

    if (!file) return;

    const isPdfMime = file.type === 'application/pdf';
    const isPdfExtension = file.name.toLowerCase().endsWith('.pdf');
    if (!isPdfMime && !isPdfExtension) {
      setClientError('Envie apenas arquivos em formato PDF (.pdf).');
      event.target.value = '';
      return;
    }

    if (file.size > MAX_PDF_BYTES) {
      setClientError('O arquivo excede o limite máximo permitido de 5 MB.');
      event.target.value = '';
      return;
    }

    uploadMutation.mutate(file, {
      onSuccess: (response) => {
        setLastUpload(response);
      },
      onSettled: () => {
        if (inputRef.current) {
          inputRef.current.value = '';
        }
      },
    });
  };

  const hasResume = Boolean(lastUpload ?? profile?.hasResume);
  const errorMessage =
    clientError ??
    (uploadMutation.isError
      ? uploadMutation.error instanceof Error
        ? uploadMutation.error.message
        : 'Falha ao enviar o currículo PDF.'
      : null);

  return (
    <section
      aria-labelledby="resume-upload-heading"
      className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs"
    >
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div className="flex items-start gap-3">
          <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-indigo-50 text-indigo-600">
            <FileText className="h-5 w-5" aria-hidden="true" />
          </div>
          <div>
            <h2 id="resume-upload-heading" className="text-base font-semibold text-slate-900">
              Currículo em PDF (S3 / MinIO)
            </h2>
            <p className="mt-0.5 text-sm text-slate-600">
              Envie seu CV atualizado (formato PDF, máximo 5 MB) para enriquecer as sugestões de
              ajuste da IA.
            </p>
          </div>
        </div>

        <div className="relative">
          <input
            ref={inputRef}
            id="resume-pdf-input"
            name="resume"
            type="file"
            accept="application/pdf,.pdf"
            disabled={!profile || uploadMutation.isPending}
            onChange={handleFileChange}
            className="peer visually-hidden"
          />
          <label
            htmlFor="resume-pdf-input"
            className={`inline-flex cursor-pointer items-center gap-2 rounded-xl bg-indigo-600 px-4 py-2.5 text-sm font-semibold text-white shadow-xs transition hover:bg-indigo-700 peer-focus-visible:outline-2 peer-focus-visible:outline-offset-2 peer-focus-visible:outline-indigo-600 ${
              !profile || uploadMutation.isPending ? 'pointer-events-none opacity-60' : ''
            }`}
          >
            <Upload className="h-4 w-4" aria-hidden="true" />
            <span>{uploadMutation.isPending ? 'Enviando PDF…' : 'Enviar CV (PDF)'}</span>
          </label>
        </div>
      </div>

      {!profile ? (
        <p className="mt-3 text-xs text-amber-800">
          Salve seu perfil abaixo antes de enviar o arquivo PDF do currículo.
        </p>
      ) : null}

      {errorMessage ? (
        <div
          role="alert"
          className="mt-3 rounded-xl border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-sm text-rose-800"
        >
          {errorMessage}
        </div>
      ) : null}

      {hasResume ? (
        <div
          role="status"
          aria-live="polite"
          className="mt-4 flex flex-wrap items-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50/70 px-3.5 py-2.5 text-xs text-emerald-900"
        >
          <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-600" aria-hidden="true" />
          {lastUpload ? (
            <span>
              <strong>{lastUpload.fileName}</strong> ({formatFileSize(lastUpload.sizeBytes)})
              enviado em {formatShortDate(lastUpload.uploadedAt)}.
            </span>
          ) : (
            <span>
              Currículo ativo armazenado: <code className="font-mono">{profile?.resumeS3Key}</code>
            </span>
          )}
        </div>
      ) : null}
    </section>
  );
}
