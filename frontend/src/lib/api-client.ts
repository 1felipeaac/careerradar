import type { z } from 'zod';
import { env } from '../config/env';
import { problemDetailSchema, type ProblemDetail } from './schemas';

export class ApiError extends Error {
  readonly status: number;
  readonly errorCode: string | undefined;
  readonly errors: readonly string[];
  readonly problem: ProblemDetail | null;

  constructor(message: string, status: number, problem: ProblemDetail | null = null) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.errorCode = problem?.errorCode;
    this.errors = problem?.errors ?? [];
    this.problem = problem;
  }
}

type AccessTokenProvider = () => Promise<string | null>;

let accessTokenProvider: AccessTokenProvider = () => Promise.resolve(null);

export function registerAccessTokenProvider(provider: AccessTokenProvider): void {
  accessTokenProvider = provider;
}

interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';
  body?: unknown;
  formData?: FormData;
  signal?: AbortSignal;
}

export async function apiRequest<TOutput, TInput = TOutput>(
  path: string,
  schema: z.ZodType<TOutput, z.ZodTypeDef, TInput>,
  options: RequestOptions = {},
): Promise<TOutput> {
  const { method = 'GET', body, formData, signal } = options;
  const token = await accessTokenProvider();

  const headers = new Headers();
  headers.set('Accept', 'application/json, application/problem+json');
  if (token) {
    headers.set('Authorization', `Bearer ${token}`);
  }

  let requestBody: BodyInit | undefined;
  if (formData) {
    requestBody = formData;
  } else if (body !== undefined) {
    headers.set('Content-Type', 'application/json');
    requestBody = JSON.stringify(body);
  }

  const url = `${env.VITE_API_BASE_URL.replace(/\/$/, '')}${path}`;

  const response = await fetch(url, {
    method,
    headers,
    body: requestBody,
    signal,
  });

  if (!response.ok) {
    const errorPayload = await safeParseJson(response);
    const parsedProblem = problemDetailSchema.safeParse(errorPayload);
    const problem = parsedProblem.success ? parsedProblem.data : null;
    const message =
      problem?.detail ??
      problem?.title ??
      `Falha na requisição (${response.status} ${response.statusText})`;
    throw new ApiError(message, response.status, problem);
  }

  const json = await safeParseJson(response);
  const validation = schema.safeParse(json);
  if (!validation.success) {
    throw new ApiError(
      `Resposta inesperada da API: ${validation.error.issues.map((i) => `${i.path.join('.')}: ${i.message}`).join('; ')}`,
      502,
    );
  }

  return validation.data;
}

async function safeParseJson(response: Response): Promise<unknown> {
  const text = await response.text();
  if (!text) return null;
  try {
    return JSON.parse(text) as unknown;
  } catch {
    return null;
  }
}

export function buildQueryString(
  params: Record<string, string | number | boolean | null | undefined>,
): string {
  const searchParams = new URLSearchParams();
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined && value !== null && value !== '') {
      searchParams.set(key, String(value));
    }
  }
  const serialized = searchParams.toString();
  return serialized ? `?${serialized}` : '';
}
