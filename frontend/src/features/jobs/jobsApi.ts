import { apiRequest, buildQueryString } from '../../lib/api-client';
import {
  jobDetailSchema,
  pagedJobSummarySchema,
  type ContractType,
  type EnglishRequirement,
  type JobDetail,
  type JobMarket,
  type PagedJobSummary,
  type WorkModel,
} from '../../lib/schemas';

export type JobSortOption =
  | 'totalScore,desc'
  | 'totalScore,asc'
  | 'publishedAt,desc'
  | 'publishedAt,asc';

export interface JobSearchParams {
  market?: JobMarket;
  workModel?: WorkModel;
  contractType?: ContractType;
  englishLevel?: EnglishRequirement;
  minScore?: number;
  skill?: string;
  search?: string;
  sort?: JobSortOption;
  page?: number;
  size?: number;
}

export function fetchJobs(
  params: JobSearchParams,
  signal?: AbortSignal,
): Promise<PagedJobSummary> {
  const qs = buildQueryString({
    market: params.market,
    workModel: params.workModel,
    contractType: params.contractType,
    englishLevel: params.englishLevel,
    minScore: params.minScore,
    skill: params.skill?.trim(),
    search: params.search?.trim(),
    sort: params.sort ?? 'totalScore,desc',
    page: params.page ?? 0,
    size: params.size ?? 12,
  });

  return apiRequest(`/api/v1/jobs${qs}`, pagedJobSummarySchema, { signal });
}

export function fetchJobDetail(jobId: string, signal?: AbortSignal): Promise<JobDetail> {
  return apiRequest(`/api/v1/jobs/${jobId}`, jobDetailSchema, { signal });
}
