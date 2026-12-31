import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  createApplication,
  fetchApplications,
  updateApplication,
  type CreateApplicationPayload,
  type UpdateApplicationPayload,
} from './applicationsApi';
import type { ApplicationItem, ApplicationStatus, JobDetail, PagedJobSummary } from '../../lib/schemas';
import { jobsKeys } from '../jobs/useJobs';

export const applicationsKeys = {
  all: ['applications'] as const,
  list: (status?: ApplicationStatus) => [...applicationsKeys.all, 'list', status ?? 'ALL'] as const,
};

export function useApplicationsQuery(status?: ApplicationStatus) {
  return useQuery({
    queryKey: applicationsKeys.list(status),
    queryFn: ({ signal }) => fetchApplications(status, signal),
  });
}

export function useCreateApplicationMutation() {
  const queryClient = useQueryClient();

  return useMutation({
    mutationFn: (payload: CreateApplicationPayload) => createApplication(payload),
    onSuccess: (created) => {
      // Immediately reflect saved status across cached job lists and job detail views
      queryClient.setQueriesData<PagedJobSummary>({ queryKey: jobsKeys.lists() }, (oldData) => {
        if (!oldData) return oldData;
        return {
          ...oldData,
          content: oldData.content.map((job) =>
            job.id === created.jobPostingId
              ? { ...job, applicationId: created.id, applicationStatus: created.status }
              : job,
          ),
        };
      });

      queryClient.setQueryData<JobDetail>(jobsKeys.detail(created.jobPostingId), (oldDetail) => {
        if (!oldDetail) return oldDetail;
        return {
          ...oldDetail,
          applicationId: created.id,
          applicationStatus: created.status,
        };
      });

      void queryClient.invalidateQueries({ queryKey: applicationsKeys.all });
      void queryClient.invalidateQueries({ queryKey: ['metrics'] });
    },
  });
}

interface UpdateApplicationVariables {
  applicationId: string;
  payload: UpdateApplicationPayload;
}

interface OptimisticContext {
  previousApplications: ApplicationItem[] | undefined;
}

export function useUpdateApplicationMutation() {
  const queryClient = useQueryClient();

  return useMutation<ApplicationItem, Error, UpdateApplicationVariables, OptimisticContext>({
    mutationFn: ({ applicationId, payload }) => updateApplication(applicationId, payload),
    onMutate: async ({ applicationId, payload }) => {
      await queryClient.cancelQueries({ queryKey: applicationsKeys.all });

      const listKey = applicationsKeys.list();
      const previousApplications = queryClient.getQueryData<ApplicationItem[]>(listKey);

      if (previousApplications) {
        const nowIso = new Date().toISOString();
        const optimisticList = previousApplications.map((item) => {
          if (item.id !== applicationId) return item;
          const nextStatus = payload.status ?? item.status;
          const nextNotes = payload.notes !== undefined ? payload.notes : item.notes;
          return {
            ...item,
            status: nextStatus,
            notes: nextNotes,
            appliedAt:
              nextStatus === 'APPLIED' && !item.appliedAt ? nowIso : item.appliedAt,
            updatedAt: nowIso,
          };
        });
        queryClient.setQueryData<ApplicationItem[]>(listKey, optimisticList);
      }

      return { previousApplications };
    },
    onError: (_error, _variables, context) => {
      if (context?.previousApplications) {
        queryClient.setQueryData<ApplicationItem[]>(
          applicationsKeys.list(),
          context.previousApplications,
        );
      }
    },
    onSettled: () => {
      void queryClient.invalidateQueries({ queryKey: applicationsKeys.all });
      void queryClient.invalidateQueries({ queryKey: jobsKeys.all });
      void queryClient.invalidateQueries({ queryKey: ['metrics'] });
    },
  });
}
