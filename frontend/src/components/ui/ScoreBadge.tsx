interface ScoreBadgeProps {
  score: number | null;
  size?: 'sm' | 'md' | 'lg';
}

function getScoreTier(score: number): {
  label: string;
  ringClass: string;
  textClass: string;
  bgClass: string;
} {
  if (score >= 80) {
    return {
      label: 'Alto',
      ringClass: 'ring-emerald-500/30 border-emerald-300',
      textClass: 'text-emerald-800',
      bgClass: 'bg-emerald-50',
    };
  }
  if (score >= 60) {
    return {
      label: 'Bom',
      ringClass: 'ring-amber-500/30 border-amber-300',
      textClass: 'text-amber-800',
      bgClass: 'bg-amber-50',
    };
  }
  return {
    label: 'Baixo',
    ringClass: 'ring-rose-500/30 border-rose-300',
    textClass: 'text-rose-800',
    bgClass: 'bg-rose-50',
  };
}

export function ScoreBadge({ score, size = 'md' }: ScoreBadgeProps) {
  if (score === null) {
    return (
      <div
        className="inline-flex flex-col items-center justify-center rounded-xl border border-slate-200 bg-slate-100 px-3 py-1.5 text-slate-600"
        aria-label="Pontuação de match pendente"
      >
        <span className="text-xs font-semibold">N/A</span>
        <span className="text-[10px] font-medium uppercase tracking-wide">Pendente</span>
      </div>
    );
  }

  const tier = getScoreTier(score);

  if (size === 'sm') {
    return (
      <span
        className={`inline-flex items-center gap-1 rounded-full border px-2.5 py-0.5 text-xs font-semibold ${tier.bgClass} ${tier.ringClass} ${tier.textClass}`}
        aria-label={`Match ${score} de 100 (${tier.label})`}
      >
        <span>{score}%</span>
        <span className="font-normal opacity-80">· {tier.label}</span>
      </span>
    );
  }

  if (size === 'lg') {
    return (
      <div
        className={`flex h-20 w-20 shrink-0 flex-col items-center justify-center rounded-2xl border ring-4 ${tier.bgClass} ${tier.ringClass} ${tier.textClass}`}
        aria-label={`Match ${score} de 100 (${tier.label})`}
      >
        <span className="text-2xl font-bold leading-none">{score}</span>
        <span className="mt-1 text-[11px] font-semibold uppercase tracking-wide">
          {tier.label}
        </span>
      </div>
    );
  }

  return (
    <div
      className={`flex h-14 w-14 shrink-0 flex-col items-center justify-center rounded-xl border ring-2 ${tier.bgClass} ${tier.ringClass} ${tier.textClass}`}
      aria-label={`Match ${score} de 100 (${tier.label})`}
    >
      <span className="text-lg font-bold leading-none">{score}</span>
      <span className="mt-0.5 text-[10px] font-semibold uppercase tracking-wide">{tier.label}</span>
    </div>
  );
}
