import { z } from 'zod';

export const jobMarketSchema = z.enum(['NATIONAL_BR', 'INTERNATIONAL']);
export type JobMarket = z.infer<typeof jobMarketSchema>;

export const workModelSchema = z.enum(['REMOTE', 'HYBRID', 'ONSITE']);
export type WorkModel = z.infer<typeof workModelSchema>;

export const contractTypeSchema = z.enum([
  'CLT',
  'PJ',
  'CONTRACTOR_B2B',
  'EOR',
  'VISA_SPONSORSHIP',
  'UNKNOWN',
]);
export type ContractType = z.infer<typeof contractTypeSchema>;

export const englishRequirementSchema = z.enum([
  'NONE_PT_BR',
  'UNSPECIFIED',
  'TECHNICAL_READING',
  'B1',
  'B2',
  'C1_FLUENT',
]);
export type EnglishRequirement = z.infer<typeof englishRequirementSchema>;

export const seniorityLevelSchema = z.enum([
  'JUNIOR',
  'MID',
  'SENIOR',
  'STAFF',
  'LEAD',
  'PRINCIPAL',
  'UNSPECIFIED',
]);
export type SeniorityLevel = z.infer<typeof seniorityLevelSchema>;

export const jobStatusSchema = z.enum([
  'INGESTED',
  'REJECTED_PREFILTER',
  'EVALUATED',
  'ARCHIVED',
]);
export type JobStatus = z.infer<typeof jobStatusSchema>;

export const applicationStatusSchema = z.enum([
  'SAVED',
  'APPLIED',
  'INTERVIEW',
  'OFFER',
  'REJECTED',
]);
export type ApplicationStatus = z.infer<typeof applicationStatusSchema>;

export const currencySchema = z.enum(['BRL', 'USD', 'EUR']);
export type Currency = z.infer<typeof currencySchema>;

const decimalValueSchema = z
  .union([z.number(), z.string()])
  .transform((value) => (typeof value === 'number' ? value : Number(value)))
  .refine((value) => Number.isFinite(value), { message: 'Valor numérico inválido' });

export const salaryRangeSchema = z.object({
  min: decimalValueSchema.nullable(),
  max: decimalValueSchema.nullable(),
  currency: currencySchema,
});
export type SalaryRange = z.infer<typeof salaryRangeSchema>;

export const jobSummarySchema = z.object({
  id: z.string().uuid(),
  source: z.string(),
  title: z.string(),
  company: z.string(),
  location: z.string().nullable(),
  sourceUrl: z.string(),
  market: jobMarketSchema,
  workModel: workModelSchema,
  contractType: contractTypeSchema,
  englishRequirement: englishRequirementSchema,
  seniorityLevel: seniorityLevelSchema,
  salaryRange: salaryRangeSchema.nullable(),
  tags: z.array(z.string()),
  status: jobStatusSchema,
  publishedAt: z.string().nullable(),
  ingestedAt: z.string(),
  totalScore: z.number().int().min(0).max(100).nullable(),
  matchedSkills: z.array(z.string()),
  missingSkills: z.array(z.string()),
  applicationId: z.string().uuid().nullable(),
  applicationStatus: applicationStatusSchema.nullable(),
});
export type JobSummary = z.infer<typeof jobSummarySchema>;

export const matchEvaluationSchema = z.object({
  id: z.string().uuid(),
  totalScore: z.number().int().min(0).max(100),
  stackScore: z.number().int().min(0).max(100),
  seniorityDomainScore: z.number().int().min(0).max(100),
  eligibilitySalaryScore: z.number().int().min(0).max(100),
  englishViabilityScore: z.number().int().min(0).max(100).nullable(),
  matchedSkills: z.array(z.string()),
  missingSkills: z.array(z.string()),
  redFlags: z.array(z.string()),
  tailoringSuggestions: z.array(z.string()),
  summary: z.string().nullable(),
  aiModelUsed: z.string().nullable(),
  alertSent: z.boolean(),
  evaluatedAt: z.string(),
});
export type MatchEvaluation = z.infer<typeof matchEvaluationSchema>;

export const jobDetailSchema = z.object({
  id: z.string().uuid(),
  source: z.string(),
  externalId: z.string().nullable(),
  title: z.string(),
  company: z.string(),
  location: z.string().nullable(),
  description: z.string().nullable(),
  sourceUrl: z.string(),
  market: jobMarketSchema,
  workModel: workModelSchema,
  contractType: contractTypeSchema,
  englishRequirement: englishRequirementSchema,
  seniorityLevel: seniorityLevelSchema,
  salaryRange: salaryRangeSchema.nullable(),
  tags: z.array(z.string()),
  status: jobStatusSchema,
  publishedAt: z.string().nullable(),
  ingestedAt: z.string(),
  updatedAt: z.string().nullable(),
  matchEvaluation: matchEvaluationSchema.nullable(),
  applicationId: z.string().uuid().nullable(),
  applicationStatus: applicationStatusSchema.nullable(),
});
export type JobDetail = z.infer<typeof jobDetailSchema>;

export function createPagedResponseSchema<T extends z.ZodTypeAny>(itemSchema: T) {
  return z.object({
    content: z.array(itemSchema),
    page: z.number().int().min(0),
    size: z.number().int().min(1),
    totalElements: z.number().int().min(0),
    totalPages: z.number().int().min(0),
    first: z.boolean(),
    last: z.boolean(),
  });
}

export const pagedJobSummarySchema = createPagedResponseSchema(jobSummarySchema);
export type PagedJobSummary = z.infer<typeof pagedJobSummarySchema>;

export const applicationSchema = z.object({
  id: z.string().uuid(),
  jobPostingId: z.string().uuid(),
  jobTitle: z.string().nullable(),
  company: z.string().nullable(),
  market: jobMarketSchema.nullable(),
  workModel: workModelSchema.nullable(),
  contractType: contractTypeSchema.nullable(),
  sourceUrl: z.string().nullable(),
  totalScore: z.number().int().min(0).max(100).nullable(),
  status: applicationStatusSchema,
  notes: z.string().nullable(),
  appliedAt: z.string().nullable(),
  createdAt: z.string(),
  updatedAt: z.string(),
});
export type ApplicationItem = z.infer<typeof applicationSchema>;

export const applicationListSchema = z.array(applicationSchema);

export const candidateProfileSchema = z.object({
  id: z.string().uuid(),
  fullName: z.string(),
  email: z.string().email(),
  headline: z.string().nullable(),
  seniorityLevel: seniorityLevelSchema,
  yearsOfExperience: z.number().int().min(0).max(70),
  location: z.string().nullable(),
  skills: z.array(z.string()),
  targetMarkets: z.array(jobMarketSchema),
  acceptedContracts: z.array(contractTypeSchema),
  acceptedWorkModels: z.array(workModelSchema),
  currentEnglishLevel: englishRequirementSchema,
  minSalaryBrl: decimalValueSchema.nullable(),
  minSalaryUsd: decimalValueSchema.nullable(),
  matchAlertThreshold: z.number().int().min(0).max(100),
  resumeS3Key: z.string().nullable(),
  hasResume: z.boolean(),
  createdAt: z.string(),
  updatedAt: z.string(),
});
export type CandidateProfile = z.infer<typeof candidateProfileSchema>;

export const upsertProfileRequestSchema = z.object({
  fullName: z
    .string()
    .trim()
    .min(1, 'Nome completo é obrigatório')
    .max(200, 'Nome completo deve ter no máximo 200 caracteres'),
  email: z
    .string()
    .trim()
    .min(1, 'E-mail é obrigatório')
    .email('Informe um endereço de e-mail válido')
    .max(255, 'E-mail deve ter no máximo 255 caracteres'),
  headline: z
    .string()
    .trim()
    .max(255, 'Headline deve ter no máximo 255 caracteres')
    .nullable(),
  seniorityLevel: seniorityLevelSchema,
  yearsOfExperience: z
    .number({ invalid_type_error: 'Informe um número válido de anos de experiência' })
    .int('Anos de experiência deve ser um número inteiro')
    .min(0, 'Anos de experiência não pode ser negativo')
    .max(70, 'Anos de experiência deve ser no máximo 70'),
  location: z
    .string()
    .trim()
    .max(150, 'Localização deve ter no máximo 150 caracteres')
    .nullable(),
  skills: z
    .array(z.string().trim().min(1, 'Skill não pode ser vazia'))
    .min(1, 'Adicione pelo menos uma skill ao seu perfil'),
  targetMarkets: z
    .array(jobMarketSchema)
    .min(1, 'Selecione pelo menos um mercado-alvo (Brasil ou Internacional)'),
  acceptedContracts: z
    .array(contractTypeSchema)
    .min(1, 'Selecione pelo menos um regime de contratação aceito'),
  acceptedWorkModels: z
    .array(workModelSchema)
    .min(1, 'Selecione pelo menos um modelo de trabalho aceito'),
  currentEnglishLevel: englishRequirementSchema,
  minSalaryBrl: z
    .number({ invalid_type_error: 'Informe um valor salarial válido em BRL' })
    .min(0, 'Salário mínimo em BRL deve ser >= 0')
    .nullable(),
  minSalaryUsd: z
    .number({ invalid_type_error: 'Informe um valor salarial válido em USD' })
    .min(0, 'Salário mínimo em USD deve ser >= 0')
    .nullable(),
  matchAlertThreshold: z
    .number({ invalid_type_error: 'Informe um limiar de alerta entre 0 e 100' })
    .int('Limiar de alerta deve ser inteiro')
    .min(0, 'Limiar deve ser entre 0 e 100')
    .max(100, 'Limiar deve ser entre 0 e 100'),
});
export type UpsertProfilePayload = z.infer<typeof upsertProfileRequestSchema>;

export const resumeUploadResponseSchema = z.object({
  resumeS3Key: z.string(),
  fileName: z.string(),
  sizeBytes: z.number().int().min(0),
  contentType: z.string(),
  uploadedAt: z.string(),
});
export type ResumeUploadResponse = z.infer<typeof resumeUploadResponseSchema>;

export const metricsSummarySchema = z.object({
  marketTotals: z.object({
    nationalBr: z.number().int().min(0),
    international: z.number().int().min(0),
    total: z.number().int().min(0),
  }),
  scoreDistribution: z.array(
    z.object({
      range: z.string(),
      count: z.number().int().min(0),
    }),
  ),
  kanbanFunnel: z.record(z.string(), z.number().int().min(0)),
  topMissingSkills: z.array(
    z.object({
      skill: z.string(),
      count: z.number().int().min(0),
    }),
  ),
});
export type MetricsSummary = z.infer<typeof metricsSummarySchema>;

export const problemDetailSchema = z.object({
  type: z.string().optional(),
  title: z.string().optional(),
  status: z.number().optional(),
  detail: z.string().optional(),
  instance: z.string().optional(),
  errorCode: z.string().optional(),
  errors: z.array(z.string()).optional(),
  timestamp: z.string().optional(),
});
export type ProblemDetail = z.infer<typeof problemDetailSchema>;
