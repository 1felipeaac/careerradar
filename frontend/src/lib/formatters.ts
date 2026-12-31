import type {
  ApplicationStatus,
  ContractType,
  Currency,
  EnglishRequirement,
  JobMarket,
  SalaryRange,
  SeniorityLevel,
  WorkModel,
} from './schemas';

const CURRENCY_LOCALE: Record<Currency, string> = {
  BRL: 'pt-BR',
  USD: 'en-US',
  EUR: 'de-DE',
};

export function formatCurrencyValue(value: number, currency: Currency): string {
  return new Intl.NumberFormat(CURRENCY_LOCALE[currency], {
    style: 'currency',
    currency,
    maximumFractionDigits: 0,
  }).format(value);
}

export function formatSalaryRange(salaryRange: SalaryRange | null): string {
  if (!salaryRange || (salaryRange.min === null && salaryRange.max === null)) {
    return 'Faixa salarial não informada';
  }

  const { min, max, currency } = salaryRange;

  if (min !== null && max !== null) {
    if (min === max) {
      return formatCurrencyValue(min, currency);
    }
    return `${formatCurrencyValue(min, currency)} – ${formatCurrencyValue(max, currency)}`;
  }

  if (min !== null) {
    return `A partir de ${formatCurrencyValue(min, currency)}`;
  }

  return `Até ${formatCurrencyValue(max ?? 0, currency)}`;
}

export const MARKET_LABELS: Record<JobMarket, { label: string; shortLabel: string; flag: string }> = {
  NATIONAL_BR: { label: 'Brasil', shortLabel: 'BR', flag: '🇧🇷' },
  INTERNATIONAL: { label: 'Internacional', shortLabel: 'INTL', flag: '🌎' },
};

export const CONTRACT_LABELS: Record<ContractType, string> = {
  CLT: 'CLT',
  PJ: 'PJ',
  CONTRACTOR_B2B: 'Contractor B2B',
  EOR: 'EOR',
  VISA_SPONSORSHIP: 'Visa Sponsorship',
  UNKNOWN: 'A combinar',
};

export const WORK_MODEL_LABELS: Record<WorkModel, string> = {
  REMOTE: 'Remoto',
  HYBRID: 'Híbrido',
  ONSITE: 'Presencial',
};

export const ENGLISH_LABELS: Record<EnglishRequirement, string> = {
  NONE_PT_BR: 'PT-BR (Sem inglês)',
  UNSPECIFIED: 'Não especificado',
  TECHNICAL_READING: 'Leitura Técnica',
  B1: 'Inglês B1',
  B2: 'Inglês B2',
  C1_FLUENT: 'Inglês C1 / Fluente',
};

export const SENIORITY_LABELS: Record<SeniorityLevel, string> = {
  JUNIOR: 'Júnior',
  MID: 'Pleno',
  SENIOR: 'Sênior',
  STAFF: 'Staff',
  LEAD: 'Tech Lead',
  PRINCIPAL: 'Principal',
  UNSPECIFIED: 'Não especificado',
};

export const APPLICATION_STATUS_ORDER: readonly ApplicationStatus[] = [
  'SAVED',
  'APPLIED',
  'INTERVIEW',
  'OFFER',
  'REJECTED',
] as const;

export const APPLICATION_STATUS_META: Record<
  ApplicationStatus,
  { label: string; description: string; badgeClass: string; columnAccent: string }
> = {
  SAVED: {
    label: 'Saved',
    description: 'Vagas salvas para revisar ou candidatar',
    badgeClass: 'bg-slate-100 text-slate-700 border-slate-200',
    columnAccent: 'border-t-slate-400',
  },
  APPLIED: {
    label: 'Applied',
    description: 'Candidatura enviada',
    badgeClass: 'bg-sky-50 text-sky-800 border-sky-200',
    columnAccent: 'border-t-sky-500',
  },
  INTERVIEW: {
    label: 'Interview',
    description: 'Em entrevistas técnicas ou culturais',
    badgeClass: 'bg-indigo-50 text-indigo-800 border-indigo-200',
    columnAccent: 'border-t-indigo-500',
  },
  OFFER: {
    label: 'Offer',
    description: 'Proposta recebida',
    badgeClass: 'bg-emerald-50 text-emerald-800 border-emerald-200',
    columnAccent: 'border-t-emerald-500',
  },
  REJECTED: {
    label: 'Rejected',
    description: 'Processo encerrado',
    badgeClass: 'bg-rose-50 text-rose-800 border-rose-200',
    columnAccent: 'border-t-rose-500',
  },
};

export function formatShortDate(isoDate: string | null): string {
  if (!isoDate) return 'Data não informada';
  const parsed = new Date(isoDate);
  if (Number.isNaN(parsed.getTime())) return 'Data inválida';
  return new Intl.DateTimeFormat('pt-BR', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
  }).format(parsed);
}

export function formatFileSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}
