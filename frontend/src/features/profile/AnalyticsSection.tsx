import {
  Bar,
  BarChart,
  CartesianGrid,
  Legend,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { BarChart3, Briefcase, Globe, Kanban } from 'lucide-react';
import type { MetricsSummary } from '../../lib/schemas';
import { APPLICATION_STATUS_META, APPLICATION_STATUS_ORDER } from '../../lib/formatters';

interface AnalyticsSectionProps {
  metrics: MetricsSummary;
}

export function AnalyticsSection({ metrics }: AnalyticsSectionProps) {
  const marketChartData = [
    { name: 'Brasil (BR)', value: metrics.marketTotals.nationalBr, fill: '#10b981' },
    { name: 'Internacional', value: metrics.marketTotals.international, fill: '#4f46e5' },
  ];

  const funnelChartData = APPLICATION_STATUS_ORDER.map((status) => ({
    stage: APPLICATION_STATUS_META[status].label,
    total: metrics.kanbanFunnel[status] ?? 0,
  }));

  const totalApplications = funnelChartData.reduce((acc, item) => acc + item.total, 0);

  return (
    <section aria-labelledby="analytics-heading" className="space-y-5">
      <div>
        <h2 id="analytics-heading" className="text-lg font-bold text-slate-900">
          Analytics Multi-Mercado
        </h2>
        <p className="text-sm text-slate-600">
          Visão consolidada das vagas avaliadas, lacunas técnicas e evolução no Kanban.
        </p>
      </div>

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <div className="rounded-2xl border border-slate-200 bg-white p-4 shadow-xs">
          <div className="flex items-center justify-between text-xs font-medium text-slate-500">
            <span>Total de Vagas</span>
            <Briefcase className="h-4 w-4 text-slate-400" aria-hidden="true" />
          </div>
          <p className="mt-2 text-2xl font-bold text-slate-900">{metrics.marketTotals.total}</p>
        </div>

        <div className="rounded-2xl border border-emerald-200 bg-emerald-50/40 p-4 shadow-xs">
          <div className="flex items-center justify-between text-xs font-medium text-emerald-800">
            <span>Mercado Brasil 🇧🇷</span>
            <Globe className="h-4 w-4 text-emerald-600" aria-hidden="true" />
          </div>
          <p className="mt-2 text-2xl font-bold text-emerald-950">
            {metrics.marketTotals.nationalBr}
          </p>
        </div>

        <div className="rounded-2xl border border-indigo-200 bg-indigo-50/40 p-4 shadow-xs">
          <div className="flex items-center justify-between text-xs font-medium text-indigo-800">
            <span>Internacional 🌎</span>
            <Globe className="h-4 w-4 text-indigo-600" aria-hidden="true" />
          </div>
          <p className="mt-2 text-2xl font-bold text-indigo-950">
            {metrics.marketTotals.international}
          </p>
        </div>

        <div className="rounded-2xl border border-slate-200 bg-white p-4 shadow-xs">
          <div className="flex items-center justify-between text-xs font-medium text-slate-500">
            <span>No Pipeline Kanban</span>
            <Kanban className="h-4 w-4 text-indigo-500" aria-hidden="true" />
          </div>
          <p className="mt-2 text-2xl font-bold text-slate-900">{totalApplications}</p>
        </div>
      </div>

      <div className="grid gap-5 lg:grid-cols-2">
        <figure className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs">
          <figcaption className="flex items-center justify-between gap-2">
            <div>
              <h3 className="text-sm font-semibold text-slate-900">Vagas BR vs Internacional</h3>
              <p className="text-xs text-slate-500">
                Brasil: {metrics.marketTotals.nationalBr} · Internacional:{' '}
                {metrics.marketTotals.international}
              </p>
            </div>
            <BarChart3 className="h-4 w-4 text-slate-400" aria-hidden="true" />
          </figcaption>

          <div className="mt-4 h-64 w-full" data-testid="chart-market-comparison">
            <ResponsiveContainer width="100%" height="100%" initialDimension={{ width: 400, height: 256 }}>
              <PieChart>
                <Pie
                  data={marketChartData}
                  dataKey="value"
                  nameKey="name"
                  cx="50%"
                  cy="50%"
                  innerRadius={52}
                  outerRadius={82}
                  paddingAngle={4}
                />
                <Tooltip />
                <Legend />
              </PieChart>
            </ResponsiveContainer>
          </div>
        </figure>

        <figure className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs">
          <figcaption>
            <h3 className="text-sm font-semibold text-slate-900">Funil de Candidaturas</h3>
            <p className="text-xs text-slate-500">
              Distribuição das vagas acompanhadas por etapa do Kanban
            </p>
          </figcaption>

          <div className="mt-4 h-64 w-full" data-testid="chart-kanban-funnel">
            <ResponsiveContainer width="100%" height="100%" initialDimension={{ width: 400, height: 256 }}>
              <BarChart data={funnelChartData} margin={{ top: 8, right: 12, left: -12, bottom: 0 }}>
                <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                <XAxis dataKey="stage" tick={{ fontSize: 12 }} />
                <YAxis allowDecimals={false} tick={{ fontSize: 12 }} />
                <Tooltip />
                <Bar dataKey="total" name="Vagas" fill="#4f46e5" radius={[6, 6, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </div>
        </figure>

        <figure className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs">
          <figcaption>
            <h3 className="text-sm font-semibold text-slate-900">Top Skills Faltantes</h3>
            <p className="text-xs text-slate-500">
              Lacunas técnicas mais recorrentes nas vagas analisadas
            </p>
          </figcaption>

          {metrics.topMissingSkills.length === 0 ? (
            <p className="mt-6 text-sm text-slate-500">
              Ainda não há skills faltantes registradas nas avaliações.
            </p>
          ) : (
            <div className="mt-4 h-64 w-full" data-testid="chart-missing-skills">
              <ResponsiveContainer width="100%" height="100%" initialDimension={{ width: 400, height: 256 }}>
                <BarChart
                  data={metrics.topMissingSkills}
                  layout="vertical"
                  margin={{ top: 8, right: 16, left: 24, bottom: 0 }}
                >
                  <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                  <XAxis type="number" allowDecimals={false} tick={{ fontSize: 12 }} />
                  <YAxis type="category" dataKey="skill" width={110} tick={{ fontSize: 12 }} />
                  <Tooltip />
                  <Bar dataKey="count" name="Ocorrências" fill="#f59e0b" radius={[0, 6, 6, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          )}
        </figure>

        <figure className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs">
          <figcaption>
            <h3 className="text-sm font-semibold text-slate-900">Distribuição de Scores</h3>
            <p className="text-xs text-slate-500">Volume de vagas por faixa de aderência</p>
          </figcaption>

          {metrics.scoreDistribution.length === 0 ? (
            <p className="mt-6 text-sm text-slate-500">Sem dados de distribuição de score.</p>
          ) : (
            <div className="mt-4 h-64 w-full" data-testid="chart-score-distribution">
              <ResponsiveContainer width="100%" height="100%" initialDimension={{ width: 400, height: 256 }}>
                <BarChart
                  data={metrics.scoreDistribution}
                  margin={{ top: 8, right: 12, left: -12, bottom: 0 }}
                >
                  <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                  <XAxis dataKey="range" tick={{ fontSize: 12 }} />
                  <YAxis allowDecimals={false} tick={{ fontSize: 12 }} />
                  <Tooltip />
                  <Bar dataKey="count" name="Vagas" fill="#0ea5e9" radius={[6, 6, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          )}
        </figure>
      </div>
    </section>
  );
}
