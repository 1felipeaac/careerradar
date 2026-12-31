# ==============================================================================
# CareerRadar Frontend - Multi-Stage Production Dockerfile
# Stage 1: Build React 19 + Vite bundle with Node 22 + pnpm
# Stage 2: Serve static SPA via Nginx Alpine with security headers & fallback
# ==============================================================================

FROM node:22-alpine AS builder
WORKDIR /app

ENV PNPM_HOME="/pnpm"
ENV PATH="$PNPM_HOME:$PATH"

RUN corepack enable && corepack prepare pnpm@10.33.0 --activate

COPY package.json pnpm-lock.yaml ./
RUN pnpm install --frozen-lockfile

# Build-time Vite configuration (can be overridden via --build-arg)
ARG VITE_API_BASE_URL=http://localhost:8080
ARG VITE_OIDC_AUTHORITY=http://localhost:8180/realms/career-radar
ARG VITE_OIDC_CLIENT_ID=career-radar-web
ARG VITE_OIDC_REDIRECT_URI=http://localhost:3000/auth/callback
ARG VITE_OIDC_POST_LOGOUT_REDIRECT_URI=http://localhost:3000
ARG VITE_OIDC_SCOPE="openid profile email"

ENV VITE_API_BASE_URL=$VITE_API_BASE_URL \
    VITE_OIDC_AUTHORITY=$VITE_OIDC_AUTHORITY \
    VITE_OIDC_CLIENT_ID=$VITE_OIDC_CLIENT_ID \
    VITE_OIDC_REDIRECT_URI=$VITE_OIDC_REDIRECT_URI \
    VITE_OIDC_POST_LOGOUT_REDIRECT_URI=$VITE_OIDC_POST_LOGOUT_REDIRECT_URI \
    VITE_OIDC_SCOPE=$VITE_OIDC_SCOPE

COPY . .
RUN pnpm build

FROM nginx:1.27-alpine AS runtime

RUN rm -f /etc/nginx/conf.d/default.conf

COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=builder /app/dist /usr/share/nginx/html

EXPOSE 80

HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
    CMD wget -q -O /dev/null http://127.0.0.1:80/healthz || exit 1

CMD ["nginx", "-g", "daemon off;"]
