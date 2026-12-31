import { z } from 'zod';

const envSchema = z.object({
  VITE_API_BASE_URL: z.string().url().default('http://localhost:8080'),
  VITE_OIDC_AUTHORITY: z.string().url().default('http://localhost:8180/realms/career-radar'),
  VITE_OIDC_CLIENT_ID: z.string().min(1).default('career-radar-web'),
  VITE_OIDC_REDIRECT_URI: z.string().url().default('http://localhost:5173/auth/callback'),
  VITE_OIDC_POST_LOGOUT_REDIRECT_URI: z.string().url().default('http://localhost:5173'),
  VITE_OIDC_SCOPE: z.string().min(1).default('openid profile email'),
});

const rawEnv = {
  VITE_API_BASE_URL: import.meta.env.VITE_API_BASE_URL || undefined,
  VITE_OIDC_AUTHORITY: import.meta.env.VITE_OIDC_AUTHORITY || undefined,
  VITE_OIDC_CLIENT_ID: import.meta.env.VITE_OIDC_CLIENT_ID || undefined,
  VITE_OIDC_REDIRECT_URI: import.meta.env.VITE_OIDC_REDIRECT_URI || undefined,
  VITE_OIDC_POST_LOGOUT_REDIRECT_URI: import.meta.env.VITE_OIDC_POST_LOGOUT_REDIRECT_URI || undefined,
  VITE_OIDC_SCOPE: import.meta.env.VITE_OIDC_SCOPE || undefined,
};

export const env = envSchema.parse(rawEnv);
