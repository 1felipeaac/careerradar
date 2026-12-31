import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { fetchJobDetail, fetchJobs, type JobSearchParams } from './jobsApi';

export const jobsKeys = {
  all: ['jobs'] as const,
  lists: () => [...jobsKeys.all, 'list'] as const,
  list: (params: JobSearchParams) => [...jobsKeys.lists(), params] as const,
  details: () => [...jobsKeys.all, 'detail'] as const,
  detail: (jobId: string) => [...jobsKeys.details(), jobId] as const,
};

export function useJobsQuery(params: JobSearchParams) {
  return useQuery({
    queryKey: jobsKeys.list(params),
    queryFn: ({ signal }) => fetchJobs(params, signal),
    placeholderData: keepPreviousData,
  });
}

export function useJobDetailQuery(jobId: string | null) {
  return useQuery({
    queryKey: jobsKeys.detail(jobId ?? ''),
    queryFn: ({ signal }) => fetchJobDetail(jobId ?? '', signal),
    enabled: Boolean(jobId),
  });
}
