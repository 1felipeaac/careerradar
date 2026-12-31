import { apiRequest, buildQueryString } from '../../lib/api-client';
import {
  applicationListSchema,
  applicationSchema,
  type ApplicationItem,
  type ApplicationStatus,
} from '../../lib/schemas';

export interface CreateApplicationPayload {
  jobPostingId: string;
  status?: ApplicationStatus;
  notes?: string | null;
}

export interface UpdateApplicationPayload {
  status?: ApplicationStatus;
  notes?: string | null;
}

export function fetchApplications(
  status?: ApplicationStatus,
  signal?: AbortSignal,
): Promise<ApplicationItem[]> {
  const qs = buildQueryString({ status });
  return apiRequest(`/api/v1/applications${qs}`, applicationListSchema, { signal });
}

export function createApplication(payload: CreateApplicationPayload): Promise<ApplicationItem> {
  return apiRequest('/api/v1/applications', applicationSchema, {
    method: 'POST',
    body: {
      jobPostingId: payload.jobPostingId,
      status: payload.status ?? 'SAVED',
      notes: payload.notes ?? null,
    },
  });
}

export function updateApplication(
  applicationId: string,
  payload: UpdateApplicationPayload,
): Promise<ApplicationItem> {
  return apiRequest(`/api/v1/applications/${applicationId}`, applicationSchema, {
    method: 'PATCH',
    body: payload,
  });
}
