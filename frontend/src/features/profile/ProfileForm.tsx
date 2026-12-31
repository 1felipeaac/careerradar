import { useEffect, useRef, useState, type SyntheticEvent } from 'react';
import { CheckCircle2, Plus, Save, X } from 'lucide-react';
import {
  upsertProfileRequestSchema,
  type CandidateProfile,
  type ContractType,
  type EnglishRequirement,
  type JobMarket,
  type SeniorityLevel,
  type UpsertProfilePayload,
  type WorkModel,
} from '../../lib/schemas';
import {
  CONTRACT_LABELS,
  ENGLISH_LABELS,
  MARKET_LABELS,
  SENIORITY_LABELS,
  WORK_MODEL_LABELS,
} from '../../lib/formatters';
import { useAuth } from '../../auth/AuthContext';
import { useUpsertProfileMutation } from './useProfile';

const MARKET_OPTIONS: readonly JobMarket[] = ['NATIONAL_BR', 'INTERNATIONAL'];
const CONTRACT_OPTIONS: readonly ContractType[] = [
  'CLT',
  'PJ',
  'CONTRACTOR_B2B',
  'EOR',
  'VISA_SPONSORSHIP',
];
const WORK_MODEL_OPTIONS: readonly WorkModel[] = ['REMOTE', 'HYBRID', 'ONSITE'];
const ENGLISH_OPTIONS: readonly EnglishRequirement[] = [
  'NONE_PT_BR',
  'TECHNICAL_READING',
  'B1',
  'B2',
  'C1_FLUENT',
];
const SENIORITY_OPTIONS: readonly SeniorityLevel[] = [
  'JUNIOR',
  'MID',
  'SENIOR',
  'STAFF',
  'LEAD',
  'PRINCIPAL',
];

type FieldErrors = Partial<Record<keyof UpsertProfilePayload, string>>;

interface FormDraft {
  fullName: string;
  email: string;
  headline: string;
  seniorityLevel: SeniorityLevel;
  yearsOfExperience: string;
  location: string;
  skills: string[];
  targetMarkets: JobMarket[];
  acceptedContracts: ContractType[];
  acceptedWorkModels: WorkModel[];
  currentEnglishLevel: EnglishRequirement;
  minSalaryBrl: string;
  minSalaryUsd: string;
  matchAlertThreshold: string;
}

function buildInitialDraft(
  profile: CandidateProfile | null,
  fallbackName: string,
  fallbackEmail: string,
): FormDraft {
  if (!profile) {
    return {
      fullName: fallbackName,
      email: fallbackEmail,
      headline: '',
      seniorityLevel: 'SENIOR',
      yearsOfExperience: '5',
      location: 'Brasil',
      skills: ['Java', 'Spring Boot', 'TypeScript', 'React'],
      targetMarkets: ['NATIONAL_BR', 'INTERNATIONAL'],
      acceptedContracts: ['CLT', 'PJ', 'CONTRACTOR_B2B'],
      acceptedWorkModels: ['REMOTE'],
      currentEnglishLevel: 'B2',
      minSalaryBrl: '14000',
      minSalaryUsd: '4500',
      matchAlertThreshold: '75',
    };
  }

  return {
    fullName: profile.fullName,
    email: profile.email,
    headline: profile.headline ?? '',
    seniorityLevel: profile.seniorityLevel === 'UNSPECIFIED' ? 'SENIOR' : profile.seniorityLevel,
    yearsOfExperience: String(profile.yearsOfExperience),
    location: profile.location ?? '',
    skills: profile.skills,
    targetMarkets: profile.targetMarkets,
    acceptedContracts: profile.acceptedContracts,
    acceptedWorkModels: profile.acceptedWorkModels,
    currentEnglishLevel:
      profile.currentEnglishLevel === 'UNSPECIFIED' ? 'B2' : profile.currentEnglishLevel,
    minSalaryBrl: profile.minSalaryBrl !== null ? String(profile.minSalaryBrl) : '',
    minSalaryUsd: profile.minSalaryUsd !== null ? String(profile.minSalaryUsd) : '',
    matchAlertThreshold: String(profile.matchAlertThreshold),
  };
}

function parseOptionalNumber(raw: string): number | null {
  const trimmed = raw.trim();
  if (!trimmed) return null;
  return Number(trimmed);
}

interface ProfileFormProps {
  profile: CandidateProfile | null;
}

export function ProfileForm({ profile }: ProfileFormProps) {
  const { user } = useAuth();
  const upsertMutation = useUpsertProfileMutation();
  const formRef = useRef<HTMLFormElement>(null);

  const [draft, setDraft] = useState<FormDraft>(() =>
    buildInitialDraft(profile, user?.name ?? '', user?.email ?? ''),
  );
  const [skillInput, setSkillInput] = useState('');
  const [errors, setErrors] = useState<FieldErrors>({});
  const [savedNotice, setSavedNotice] = useState<string | null>(null);

  useEffect(() => {
    setDraft(buildInitialDraft(profile, user?.name ?? '', user?.email ?? ''));
  }, [profile, user?.name, user?.email]);

  const clearFieldError = (field: keyof UpsertProfilePayload) => {
    setErrors((prev) => {
      if (!prev[field]) return prev;
      return { ...prev, [field]: undefined };
    });
  };

  const toggleItem = <T extends string>(list: T[], value: T): T[] =>
    list.includes(value) ? list.filter((item) => item !== value) : [...list, value];

  const handleAddSkill = () => {
    const entries = skillInput
      .split(',')
      .map((s) => s.trim())
      .filter(Boolean);
    if (entries.length === 0) return;

    setDraft((prev) => {
      const existingLower = new Set(prev.skills.map((s) => s.toLowerCase()));
      const additions = entries.filter((entry) => !existingLower.has(entry.toLowerCase()));
      return { ...prev, skills: [...prev.skills, ...additions] };
    });
    setSkillInput('');
    clearFieldError('skills');
  };

  const handleRemoveSkill = (skillToRemove: string) => {
    setDraft((prev) => ({
      ...prev,
      skills: prev.skills.filter((s) => s !== skillToRemove),
    }));
  };

  const handleSubmit = (event: SyntheticEvent<HTMLFormElement>) => {
    event.preventDefault();
    setSavedNotice(null);

    const candidatePayload = {
      fullName: draft.fullName,
      email: draft.email,
      headline: draft.headline.trim() ? draft.headline.trim() : null,
      seniorityLevel: draft.seniorityLevel,
      yearsOfExperience: draft.yearsOfExperience.trim() === '' ? Number.NaN : Number(draft.yearsOfExperience),
      location: draft.location.trim() ? draft.location.trim() : null,
      skills: draft.skills,
      targetMarkets: draft.targetMarkets,
      acceptedContracts: draft.acceptedContracts,
      acceptedWorkModels: draft.acceptedWorkModels,
      currentEnglishLevel: draft.currentEnglishLevel,
      minSalaryBrl: parseOptionalNumber(draft.minSalaryBrl),
      minSalaryUsd: parseOptionalNumber(draft.minSalaryUsd),
      matchAlertThreshold:
        draft.matchAlertThreshold.trim() === '' ? Number.NaN : Number(draft.matchAlertThreshold),
    };

    const parsed = upsertProfileRequestSchema.safeParse(candidatePayload);
    if (!parsed.success) {
      const nextErrors: FieldErrors = {};
      for (const issue of parsed.error.issues) {
        const key = issue.path[0] as keyof UpsertProfilePayload | undefined;
        if (key && !nextErrors[key]) {
          nextErrors[key] = issue.message;
        }
      }
      setErrors(nextErrors);

      const firstErrorKey = Object.keys(nextErrors)[0];
      if (firstErrorKey && formRef.current) {
        const target = formRef.current.querySelector<HTMLElement>(`[name="${firstErrorKey}"]`);
        target?.focus();
      }
      return;
    }

    setErrors({});
    upsertMutation.mutate(parsed.data, {
      onSuccess: () => {
        setSavedNotice('Perfil e critérios de matching salvos com sucesso.');
      },
    });
  };

  return (
    <form
      ref={formRef}
      noValidate
      onSubmit={handleSubmit}
      aria-labelledby="profile-form-heading"
      className="space-y-6 rounded-2xl border border-slate-200 bg-white p-6 shadow-xs"
    >
      <div>
        <h2 id="profile-form-heading" className="text-lg font-bold text-slate-900">
          Critérios de Matching (Brasil &amp; Internacional)
        </h2>
        <p className="mt-0.5 text-sm text-slate-600">
          Configure sua stack, mercados-alvo, regimes aceitos, pisos salariais e proficiência de
          inglês.
        </p>
      </div>

      {savedNotice ? (
        <div
          role="status"
          aria-live="polite"
          className="flex items-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm font-medium text-emerald-900"
        >
          <CheckCircle2 className="h-4 w-4 text-emerald-600" aria-hidden="true" />
          <span>{savedNotice}</span>
        </div>
      ) : null}

      {upsertMutation.isError ? (
        <div
          role="alert"
          className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-900"
        >
          {upsertMutation.error instanceof Error
            ? upsertMutation.error.message
            : 'Erro ao salvar perfil.'}
        </div>
      ) : null}

      <fieldset className="space-y-4">
        <legend className="text-sm font-semibold text-slate-900">Identificação e Senioridade</legend>

        <div className="grid gap-4 sm:grid-cols-2">
          <div>
            <label htmlFor="profile-fullName" className="block text-sm font-medium text-slate-700">
              Nome completo <span aria-hidden="true" className="text-rose-600">*</span>
            </label>
            <input
              id="profile-fullName"
              name="fullName"
              type="text"
              required
              autoComplete="name"
              value={draft.fullName}
              aria-invalid={errors.fullName ? 'true' : undefined}
              aria-describedby={errors.fullName ? 'err-fullName' : undefined}
              onChange={(e) => {
                setDraft((p) => ({ ...p, fullName: e.target.value }));
                clearFieldError('fullName');
              }}
              className="mt-1 w-full rounded-xl border border-slate-300 px-3 py-2 text-sm text-slate-900"
            />
            {errors.fullName ? (
              <p id="err-fullName" className="mt-1 text-xs font-medium text-rose-700">
                {errors.fullName}
              </p>
            ) : null}
          </div>

          <div>
            <label htmlFor="profile-email" className="block text-sm font-medium text-slate-700">
              E-mail <span aria-hidden="true" className="text-rose-600">*</span>
            </label>
            <input
              id="profile-email"
              name="email"
              type="email"
              required
              autoComplete="email"
              value={draft.email}
              aria-invalid={errors.email ? 'true' : undefined}
              aria-describedby={errors.email ? 'err-email' : undefined}
              onChange={(e) => {
                setDraft((p) => ({ ...p, email: e.target.value }));
                clearFieldError('email');
              }}
              className="mt-1 w-full rounded-xl border border-slate-300 px-3 py-2 text-sm text-slate-900"
            />
            {errors.email ? (
              <p id="err-email" className="mt-1 text-xs font-medium text-rose-700">
                {errors.email}
              </p>
            ) : null}
          </div>

          <div className="sm:col-span-2">
            <label htmlFor="profile-headline" className="block text-sm font-medium text-slate-700">
              Headline profissional
            </label>
            <input
              id="profile-headline"
              name="headline"
              type="text"
              value={draft.headline}
              onChange={(e) => {
                setDraft((p) => ({ ...p, headline: e.target.value }));
                clearFieldError('headline');
              }}
              placeholder="Ex.: Senior Full-Stack Engineer | Java 21, Spring Boot, React & TypeScript"
              className="mt-1 w-full rounded-xl border border-slate-300 px-3 py-2 text-sm text-slate-900"
            />
          </div>

          <div>
            <label htmlFor="profile-seniority" className="block text-sm font-medium text-slate-700">
              Senioridade
            </label>
            <select
              id="profile-seniority"
              name="seniorityLevel"
              value={draft.seniorityLevel}
              onChange={(e) =>
                setDraft((p) => ({ ...p, seniorityLevel: e.target.value as SeniorityLevel }))
              }
              className="mt-1 w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900"
            >
              {SENIORITY_OPTIONS.map((level) => (
                <option key={level} value={level}>
                  {SENIORITY_LABELS[level]}
                </option>
              ))}
            </select>
          </div>

          <div>
            <label htmlFor="profile-years" className="block text-sm font-medium text-slate-700">
              Anos de experiência
            </label>
            <input
              id="profile-years"
              name="yearsOfExperience"
              type="text"
              inputMode="numeric"
              value={draft.yearsOfExperience}
              aria-invalid={errors.yearsOfExperience ? 'true' : undefined}
              aria-describedby={errors.yearsOfExperience ? 'err-years' : undefined}
              onChange={(e) => {
                setDraft((p) => ({ ...p, yearsOfExperience: e.target.value }));
                clearFieldError('yearsOfExperience');
              }}
              className="mt-1 w-full rounded-xl border border-slate-300 px-3 py-2 text-sm text-slate-900"
            />
            {errors.yearsOfExperience ? (
              <p id="err-years" className="mt-1 text-xs font-medium text-rose-700">
                {errors.yearsOfExperience}
              </p>
            ) : null}
          </div>

          <div>
            <label htmlFor="profile-location" className="block text-sm font-medium text-slate-700">
              Localização (Cidade / País)
            </label>
            <input
              id="profile-location"
              name="location"
              type="text"
              value={draft.location}
              onChange={(e) => setDraft((p) => ({ ...p, location: e.target.value }))}
              placeholder="Ex.: São Paulo, Brasil"
              className="mt-1 w-full rounded-xl border border-slate-300 px-3 py-2 text-sm text-slate-900"
            />
          </div>

          <div>
            <label htmlFor="profile-english" className="block text-sm font-medium text-slate-700">
              Nível de inglês atual
            </label>
            <select
              id="profile-english"
              name="currentEnglishLevel"
              value={draft.currentEnglishLevel}
              onChange={(e) =>
                setDraft((p) => ({
                  ...p,
                  currentEnglishLevel: e.target.value as EnglishRequirement,
                }))
              }
              className="mt-1 w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900"
            >
              {ENGLISH_OPTIONS.map((level) => (
                <option key={level} value={level}>
                  {ENGLISH_LABELS[level]}
                </option>
              ))}
            </select>
          </div>
        </div>
      </fieldset>

      <fieldset className="space-y-3 border-t border-slate-100 pt-5">
        <legend className="text-sm font-semibold text-slate-900">
          Stack Técnica / Skills <span aria-hidden="true" className="text-rose-600">*</span>
        </legend>

        <div className="flex gap-2">
          <label htmlFor="profile-skill-input" className="visually-hidden">
            Adicionar skill
          </label>
          <input
            id="profile-skill-input"
            name="skills"
            type="text"
            value={skillInput}
            onChange={(e) => setSkillInput(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter' && !e.nativeEvent.isComposing) {
                e.preventDefault();
                handleAddSkill();
              }
            }}
            placeholder="Digite uma skill (ou várias separadas por vírgula) e clique em Adicionar"
            className="flex-1 rounded-xl border border-slate-300 px-3 py-2 text-sm text-slate-900"
          />
          <button
            type="button"
            onClick={handleAddSkill}
            className="inline-flex items-center gap-1 rounded-xl border border-slate-300 bg-slate-50 px-3.5 py-2 text-sm font-semibold text-slate-700 hover:bg-slate-100"
          >
            <Plus className="h-4 w-4" aria-hidden="true" />
            Adicionar
          </button>
        </div>

        <div className="flex flex-wrap gap-2">
          {draft.skills.map((skill) => (
            <span
              key={skill}
              className="inline-flex items-center gap-1.5 rounded-full border border-indigo-200 bg-indigo-50 px-3 py-1 text-xs font-medium text-indigo-800"
            >
              <span>{skill}</span>
              <button
                type="button"
                onClick={() => handleRemoveSkill(skill)}
                aria-label={`Remover skill ${skill}`}
                className="rounded-full p-0.5 text-indigo-600 hover:bg-indigo-100 hover:text-indigo-900"
              >
                <X className="h-3 w-3" aria-hidden="true" />
              </button>
            </span>
          ))}
        </div>
        {errors.skills ? (
          <p className="text-xs font-medium text-rose-700">{errors.skills}</p>
        ) : null}
      </fieldset>

      <div className="grid gap-6 border-t border-slate-100 pt-5 md:grid-cols-3">
        <fieldset className="space-y-2.5">
          <legend className="text-sm font-semibold text-slate-900">
            Mercados-alvo <span aria-hidden="true" className="text-rose-600">*</span>
          </legend>
          <div className="space-y-2">
            {MARKET_OPTIONS.map((market) => {
              const checked = draft.targetMarkets.includes(market);
              const meta = MARKET_LABELS[market];
              return (
                <div key={market} className="flex items-center gap-2.5">
                  <input
                    id={`market-${market}`}
                    name="targetMarkets"
                    type="checkbox"
                    checked={checked}
                    onChange={() => {
                      setDraft((p) => ({
                        ...p,
                        targetMarkets: toggleItem(p.targetMarkets, market),
                      }));
                      clearFieldError('targetMarkets');
                    }}
                    className="h-4 w-4 rounded accent-indigo-600"
                  />
                  <label htmlFor={`market-${market}`} className="text-sm text-slate-700">
                    {meta.flag} {meta.label}
                  </label>
                </div>
              );
            })}
          </div>
          {errors.targetMarkets ? (
            <p className="text-xs font-medium text-rose-700">{errors.targetMarkets}</p>
          ) : null}
        </fieldset>

        <fieldset className="space-y-2.5">
          <legend className="text-sm font-semibold text-slate-900">
            Regimes aceitos <span aria-hidden="true" className="text-rose-600">*</span>
          </legend>
          <div className="space-y-2">
            {CONTRACT_OPTIONS.map((contract) => {
              const checked = draft.acceptedContracts.includes(contract);
              return (
                <div key={contract} className="flex items-center gap-2.5">
                  <input
                    id={`contract-${contract}`}
                    name="acceptedContracts"
                    type="checkbox"
                    checked={checked}
                    onChange={() => {
                      setDraft((p) => ({
                        ...p,
                        acceptedContracts: toggleItem(p.acceptedContracts, contract),
                      }));
                      clearFieldError('acceptedContracts');
                    }}
                    className="h-4 w-4 rounded accent-indigo-600"
                  />
                  <label htmlFor={`contract-${contract}`} className="text-sm text-slate-700">
                    {CONTRACT_LABELS[contract]}
                  </label>
                </div>
              );
            })}
          </div>
          {errors.acceptedContracts ? (
            <p className="text-xs font-medium text-rose-700">{errors.acceptedContracts}</p>
          ) : null}
        </fieldset>

        <fieldset className="space-y-2.5">
          <legend className="text-sm font-semibold text-slate-900">
            Modelos de trabalho <span aria-hidden="true" className="text-rose-600">*</span>
          </legend>
          <div className="space-y-2">
            {WORK_MODEL_OPTIONS.map((model) => {
              const checked = draft.acceptedWorkModels.includes(model);
              return (
                <div key={model} className="flex items-center gap-2.5">
                  <input
                    id={`workModel-${model}`}
                    name="acceptedWorkModels"
                    type="checkbox"
                    checked={checked}
                    onChange={() => {
                      setDraft((p) => ({
                        ...p,
                        acceptedWorkModels: toggleItem(p.acceptedWorkModels, model),
                      }));
                      clearFieldError('acceptedWorkModels');
                    }}
                    className="h-4 w-4 rounded accent-indigo-600"
                  />
                  <label htmlFor={`workModel-${model}`} className="text-sm text-slate-700">
                    {WORK_MODEL_LABELS[model]}
                  </label>
                </div>
              );
            })}
          </div>
          {errors.acceptedWorkModels ? (
            <p className="text-xs font-medium text-rose-700">{errors.acceptedWorkModels}</p>
          ) : null}
        </fieldset>
      </div>

      <fieldset className="grid gap-4 border-t border-slate-100 pt-5 sm:grid-cols-3">
        <legend className="text-sm font-semibold text-slate-900">
          Pisos Salariais &amp; Alertas
        </legend>

        <div>
          <label htmlFor="profile-minSalaryBrl" className="block text-sm font-medium text-slate-700">
            Salário mínimo Brasil (BRL/mês)
          </label>
          <input
            id="profile-minSalaryBrl"
            name="minSalaryBrl"
            type="text"
            inputMode="decimal"
            value={draft.minSalaryBrl}
            aria-invalid={errors.minSalaryBrl ? 'true' : undefined}
            aria-describedby={errors.minSalaryBrl ? 'err-minSalaryBrl' : undefined}
            onChange={(e) => {
              setDraft((p) => ({ ...p, minSalaryBrl: e.target.value }));
              clearFieldError('minSalaryBrl');
            }}
            placeholder="Ex.: 15000"
            className="mt-1 w-full rounded-xl border border-slate-300 px-3 py-2 text-sm text-slate-900"
          />
          {errors.minSalaryBrl ? (
            <p id="err-minSalaryBrl" className="mt-1 text-xs font-medium text-rose-700">
              {errors.minSalaryBrl}
            </p>
          ) : null}
        </div>

        <div>
          <label htmlFor="profile-minSalaryUsd" className="block text-sm font-medium text-slate-700">
            Salário mínimo Internacional (USD/mês)
          </label>
          <input
            id="profile-minSalaryUsd"
            name="minSalaryUsd"
            type="text"
            inputMode="decimal"
            value={draft.minSalaryUsd}
            aria-invalid={errors.minSalaryUsd ? 'true' : undefined}
            aria-describedby={errors.minSalaryUsd ? 'err-minSalaryUsd' : undefined}
            onChange={(e) => {
              setDraft((p) => ({ ...p, minSalaryUsd: e.target.value }));
              clearFieldError('minSalaryUsd');
            }}
            placeholder="Ex.: 5000"
            className="mt-1 w-full rounded-xl border border-slate-300 px-3 py-2 text-sm text-slate-900"
          />
          {errors.minSalaryUsd ? (
            <p id="err-minSalaryUsd" className="mt-1 text-xs font-medium text-rose-700">
              {errors.minSalaryUsd}
            </p>
          ) : null}
        </div>

        <div>
          <label
            htmlFor="profile-alertThreshold"
            className="block text-sm font-medium text-slate-700"
          >
            Limiar de alerta de Match (0–100)
          </label>
          <input
            id="profile-alertThreshold"
            name="matchAlertThreshold"
            type="text"
            inputMode="numeric"
            value={draft.matchAlertThreshold}
            aria-invalid={errors.matchAlertThreshold ? 'true' : undefined}
            aria-describedby={errors.matchAlertThreshold ? 'err-threshold' : undefined}
            onChange={(e) => {
              setDraft((p) => ({ ...p, matchAlertThreshold: e.target.value }));
              clearFieldError('matchAlertThreshold');
            }}
            className="mt-1 w-full rounded-xl border border-slate-300 px-3 py-2 text-sm text-slate-900"
          />
          {errors.matchAlertThreshold ? (
            <p id="err-threshold" className="mt-1 text-xs font-medium text-rose-700">
              {errors.matchAlertThreshold}
            </p>
          ) : null}
        </div>
      </fieldset>

      <div className="flex justify-end border-t border-slate-100 pt-4">
        <button
          type="submit"
          disabled={upsertMutation.isPending}
          className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-5 py-2.5 text-sm font-semibold text-white shadow-xs transition hover:bg-indigo-700 disabled:opacity-60"
        >
          <Save className="h-4 w-4" aria-hidden="true" />
          <span>{upsertMutation.isPending ? 'Salvando perfil…' : 'Salvar critérios'}</span>
        </button>
      </div>
    </form>
  );
}
