import { http, HttpResponse } from 'msw';
import {
  MOCK_APPLICATIONS,
  MOCK_JOB_DETAILS,
  MOCK_JOBS,
  MOCK_METRICS,
  MOCK_PROFILE,
} from './fixtures';
import type {
  ApplicationItem,
  ApplicationStatus,
  CandidateProfile,
  UpsertProfilePayload,
} from '../../lib/schemas';

const API_BASE = 'http://localhost:8080';

let applicationsStore: ApplicationItem[] = structuredClone(MOCK_APPLICATIONS);
let profileStore: CandidateProfile = structuredClone(MOCK_PROFILE);

export function resetMockStore(): void {
  applicationsStore = structuredClone(MOCK_APPLICATIONS);
  profileStore = structuredClone(MOCK_PROFILE);
}

export const handlers = [
  http.get(`${API_BASE}/api/v1/jobs`, ({ request }) => {
    const url = new URL(request.url);
    const market = url.searchParams.get('market');
    const workModel = url.searchParams.get('workModel');
    const contractType = url.searchParams.get('contractType');
    const englishLevel = url.searchParams.get('englishLevel');
    const minScoreParam = url.searchParams.get('minScore');
    const skill = url.searchParams.get('skill')?.toLowerCase();
    const search = url.searchParams.get('search')?.toLowerCase();

    const filtered = MOCK_JOBS.filter((job) => {
      if (market && job.market !== market) return false;
      if (workModel && job.workModel !== workModel) return false;
      if (contractType && job.contractType !== contractType) return false;
      if (englishLevel && job.englishRequirement !== englishLevel) return false;
      if (minScoreParam && (job.totalScore ?? 0) < Number(minScoreParam)) return false;
      if (skill) {
        const haystack = [...job.tags, ...job.matchedSkills, job.title].join(' ').toLowerCase();
        if (!haystack.includes(skill)) return false;
      }
      if (search) {
        const haystack = `${job.title} ${job.company} ${job.location ?? ''}`.toLowerCase();
        if (!haystack.includes(search)) return false;
      }
      return true;
    });

    return HttpResponse.json({
      content: filtered,
      page: 0,
      size: 12,
      totalElements: filtered.length,
      totalPages: filtered.length > 0 ? 1 : 0,
      first: true,
      last: true,
    });
  }),

  http.get(`${API_BASE}/api/v1/jobs/:id`, ({ params }) => {
    const id = String(params.id);
    const detail = MOCK_JOB_DETAILS[id];
    if (!detail) {
      return HttpResponse.json(
        {
          title: 'Not Found',
          status: 404,
          detail: 'Job posting not found',
          errorCode: 'ENTITY_NOT_FOUND',
        },
        { status: 404 },
      );
    }
    return HttpResponse.json(detail);
  }),

  http.get(`${API_BASE}/api/v1/applications`, () => {
    return HttpResponse.json(applicationsStore);
  }),

  http.post(`${API_BASE}/api/v1/applications`, async ({ request }) => {
    const body = (await request.json()) as {
      jobPostingId: string;
      status?: ApplicationStatus;
      notes?: string | null;
    };
    const job = MOCK_JOBS.find((j) => j.id === body.jobPostingId);
    const now = new Date().toISOString();
    const created: ApplicationItem = {
      id: 'cccccccc-cccc-4ccc-8ccc-cccccccccccc',
      jobPostingId: body.jobPostingId,
      jobTitle: job?.title ?? 'Nova Vaga',
      company: job?.company ?? 'Empresa',
      market: job?.market ?? 'NATIONAL_BR',
      workModel: job?.workModel ?? 'REMOTE',
      contractType: job?.contractType ?? 'CLT',
      sourceUrl: job?.sourceUrl ?? null,
      totalScore: job?.totalScore ?? 80,
      status: body.status ?? 'SAVED',
      notes: body.notes ?? null,
      appliedAt: null,
      createdAt: now,
      updatedAt: now,
    };
    applicationsStore = [...applicationsStore, created];
    return HttpResponse.json(created, { status: 201 });
  }),

  http.patch(`${API_BASE}/api/v1/applications/:id`, async ({ params, request }) => {
    const id = String(params.id);
    const body = (await request.json()) as {
      status?: ApplicationStatus;
      notes?: string | null;
    };
    const existing = applicationsStore.find((app) => app.id === id);
    if (!existing) {
      return HttpResponse.json(
        { title: 'Not Found', status: 404, detail: 'Application not found' },
        { status: 404 },
      );
    }
    const updated: ApplicationItem = {
      ...existing,
      status: body.status ?? existing.status,
      notes: body.notes !== undefined ? body.notes : existing.notes,
      updatedAt: new Date().toISOString(),
    };
    applicationsStore = applicationsStore.map((app) => (app.id === id ? updated : app));
    return HttpResponse.json(updated);
  }),

  http.get(`${API_BASE}/api/v1/profile`, () => {
    return HttpResponse.json(profileStore);
  }),

  http.put(`${API_BASE}/api/v1/profile`, async ({ request }) => {
    const body = (await request.json()) as UpsertProfilePayload;
    profileStore = {
      ...profileStore,
      ...body,
      updatedAt: new Date().toISOString(),
    };
    return HttpResponse.json(profileStore);
  }),

  http.post(`${API_BASE}/api/v1/profile/resume`, () => {
    return HttpResponse.json({
      resumeS3Key: 'resumes/dev-user/cv-2026.pdf',
      fileName: 'cv-2026.pdf',
      sizeBytes: 124800,
      contentType: 'application/pdf',
      uploadedAt: '2026-12-31T12:00:00Z',
    });
  }),

  http.get(`${API_BASE}/api/v1/metrics/summary`, () => {
    return HttpResponse.json(MOCK_METRICS);
  }),
];
