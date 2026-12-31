import { ArrowLeft } from 'lucide-react';
import { Link, useParams } from 'react-router-dom';
import { MatchDetailsContent } from './MatchDetailsContent';

export function MatchDetailsPage() {
  const { id } = useParams<{ id: string }>();

  return (
    <div className="mx-auto max-w-4xl space-y-5">
      <div className="flex items-center justify-between gap-4">
        <div>
          <Link
            to="/"
            className="inline-flex items-center gap-1.5 text-sm font-medium text-indigo-600 hover:text-indigo-800"
          >
            <ArrowLeft className="h-4 w-4" aria-hidden="true" />
            Voltar ao Radar de Vagas
          </Link>
          <h1 className="mt-2 text-2xl font-bold tracking-tight text-slate-900">
            Detalhe do Match
          </h1>
        </div>
      </div>

      {id ? (
        <MatchDetailsContent jobId={id} />
      ) : (
        <p className="text-sm text-slate-600">Identificador da vaga inválido.</p>
      )}
    </div>
  );
}
