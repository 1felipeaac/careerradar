import { useEffect } from 'react';
import { useCandidateProfileQuery, useMetricsSummaryQuery } from './useProfile';
import { AnalyticsSection } from './AnalyticsSection';
import { ProfileForm } from './ProfileForm';
import { ResumeUploadCard } from './ResumeUploadCard';
import { ErrorState, LoadingCardsSkeleton } from '../../components/ui/StateFeedback';

export function ProfileAnalyticsPage() {
  const profileQuery = useCandidateProfileQuery();
  const metricsQuery = useMetricsSummaryQuery();

  useEffect(() => {
    document.title = 'Perfil & Analytics | CareerRadar';
  }, []);

  return (
    <div className="space-y-8">
      <div>
        <h1 className="text-2xl font-bold tracking-tight text-slate-900">Perfil &amp; Analytics</h1>
        <p className="mt-1 text-sm text-slate-600">
          Ajuste seus critérios Brasil e Internacionais, gerencie seu CV PDF e acompanhe métricas de
          mercado.
        </p>
      </div>

      {metricsQuery.isPending ? (
        <LoadingCardsSkeleton count={2} />
      ) : metricsQuery.isError ? (
        <ErrorState
          title="Erro ao carregar Analytics"
          message={
            metricsQuery.error instanceof Error
              ? metricsQuery.error.message
              : 'Não foi possível buscar as métricas.'
          }
          onRetry={() => void metricsQuery.refetch()}
        />
      ) : (
        <AnalyticsSection metrics={metricsQuery.data} />
      )}

      {profileQuery.isPending ? (
        <LoadingCardsSkeleton count={2} />
      ) : profileQuery.isError ? (
        <ErrorState
          title="Erro ao carregar perfil do candidato"
          message={
            profileQuery.error instanceof Error
              ? profileQuery.error.message
              : 'Não foi possível carregar o perfil.'
          }
          onRetry={() => void profileQuery.refetch()}
        />
      ) : (
        <div className="space-y-6">
          <ResumeUploadCard profile={profileQuery.data} />
          <ProfileForm profile={profileQuery.data} />
        </div>
      )}
    </div>
  );
}
