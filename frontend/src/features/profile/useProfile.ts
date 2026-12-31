import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  fetchCandidateProfile,
  fetchMetricsSummary,
  uploadCandidateResume,
  upsertCandidateProfile,
} from './profileApi';
import type { UpsertProfilePayload } from '../../lib/schemas';

export const profileKeys = {
  profile: ['profile'] as const,
  metrics: ['metrics', 'summary'] as const,
};

export function useCandidateProfileQuery() {
  return useQuery({
    queryKey: profileKeys.profile,
    queryFn: ({ signal }) => fetchCandidateProfile(signal),
  });
}

export function useUpsertProfileMutation() {
  const queryClient = useQueryClient();

  return useMutation({
    mutationFn: (payload: UpsertProfilePayload) => upsertCandidateProfile(payload),
    onSuccess: (saved) => {
      queryClient.setQueryData(profileKeys.profile, saved);
      void queryClient.invalidateQueries({ queryKey: ['jobs'] });
      void queryClient.invalidateQueries({ queryKey: profileKeys.metrics });
    },
  });
}

export function useUploadResumeMutation() {
  const queryClient = useQueryClient();

  return useMutation({
    mutationFn: (file: File) => uploadCandidateResume(file),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: profileKeys.profile });
    },
  });
}

export function useMetricsSummaryQuery() {
  return useQuery({
    queryKey: profileKeys.metrics,
    queryFn: ({ signal }) => fetchMetricsSummary(signal),
  });
}
