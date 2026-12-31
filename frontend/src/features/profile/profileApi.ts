import { ApiError, apiRequest } from '../../lib/api-client';
import {
  candidateProfileSchema,
  metricsSummarySchema,
  resumeUploadResponseSchema,
  type CandidateProfile,
  type MetricsSummary,
  type ResumeUploadResponse,
  type UpsertProfilePayload,
} from '../../lib/schemas';

export async function fetchCandidateProfile(
  signal?: AbortSignal,
): Promise<CandidateProfile | null> {
  try {
    return await apiRequest('/api/v1/profile', candidateProfileSchema, { signal });
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) {
      return null;
    }
    throw error;
  }
}

export function upsertCandidateProfile(payload: UpsertProfilePayload): Promise<CandidateProfile> {
  return apiRequest('/api/v1/profile', candidateProfileSchema, {
    method: 'PUT',
    body: payload,
  });
}

export function uploadCandidateResume(file: File): Promise<ResumeUploadResponse> {
  const formData = new FormData();
  formData.append('file', file);
  return apiRequest('/api/v1/profile/resume', resumeUploadResponseSchema, {
    method: 'POST',
    formData,
  });
}

export function fetchMetricsSummary(signal?: AbortSignal): Promise<MetricsSummary> {
  return apiRequest('/api/v1/metrics/summary', metricsSummarySchema, { signal });
}
