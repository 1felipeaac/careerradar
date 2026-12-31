# CareerRadar

> **Multi-Market Job Intelligence, Hybrid AI Matching & Career Pipeline Platform**  
> Automated job discovery and resume-fit intelligence tailored for software engineers targeting both **Brazil (`NATIONAL_BR`)** and **Global Remote (`INTERNATIONAL`)** markets.

[![Java 21](https://img.shields.io/badge/Java-21-007396?logo=openjdk&logoColor=white)](backend/pom.xml)
[![Spring Boot 3.4](https://img.shields.io/badge/Spring%20Boot-3.4.3-6DB33F?logo=springboot&logoColor=white)](backend/pom.xml)
[![React 19](https://img.shields.io/badge/React-19-61DAFB?logo=react&logoColor=black)](frontend/package.json)
[![TypeScript Strict](https://img.shields.io/badge/TypeScript-5.8%20Strict-3178C6?logo=typescript&logoColor=white)](frontend/tsconfig.app.json)
[![Architecture](https://img.shields.io/badge/Architecture-Hexagonal%20%2F%20Clean%20DDD-blueviolet)](backend/src/test/java/com/careerradar/architecture/ArchitectureRulesTest.java)
[![CI](https://img.shields.io/badge/CI-GitHub%20Actions-2088FF?logo=githubactions&logoColor=white)](.github/workflows/ci.yml)

**Languages:** **English** | [Português (BR)](README.pt-BR.md)

---

## Value Proposition

Senior engineers applying across **local Brazilian roles** (`CLT`/`PJ`, PT-BR) and **global remote roles** (`Contractor B2B`/`EOR`/`Visa Sponsorship`, USD/EUR, English B2/C1) waste hours manually filtering noisy job boards, decoding regional restrictions (*US-only*, *EU-only*, *security clearance*), and tailoring resumes for each posting.

**CareerRadar** automates the entire workflow end to end:

- **Multi-Market Ingestion:** Continuously collects open engineering jobs from Brazilian (`GitHub Issues BR`, `Adzuna BR`, `Greenhouse BR`) and International (`Remotive`, `Greenhouse Global`, `Adzuna US`) sources with distributed locking (`ShedLock`), 2-layer deduplication (`Redis` + `PostgreSQL UNIQUE(fingerprint)`), and immutable raw JSON snapshots in S3/MinIO.
- **2-Stage Hybrid Matching Engine:** Eliminates irrelevant listings deterministically in pure Java (**Stage 1**) before invoking **Google Gemini (`gemini-helium`)** with JSON Schema Structured Output (**Stage 2**), protected by Resilience4j (`@Retry`, `@CircuitBreaker`, `@RateLimiter`).
- **Actionable Fit Intelligence:** Produces market-aware weighted scores (`0..100`), `matchedSkills` vs `missingSkills`, concrete `redFlags`, and resume tailoring suggestions written in **PT-BR** for `NATIONAL_BR` roles and **English** for `INTERNATIONAL` roles.
- **Real-Time Alerts & Kanban Pipeline:** Publishes high-match alerts via **Email (default)**, **WhatsApp (Meta Cloud API)**, or **Telegram**, selectable via `ALERT_PROVIDER` (with logging fallback in dev), secures candidate data via Keycloak OIDC PKCE with strict JWT `sub` ownership (zero IDOR), and tracks applications across a full Kanban dashboard with multi-currency analytics.

---

## System Architecture

```mermaid
flowchart LR
    subgraph Sources["Multi-Market Job Sources"]
        GH["GitHub Issues BR"]
        AZ["Adzuna BR / US"]
        RM["Remotive Global"]
        GR["Greenhouse Boards"]
    end

    subgraph Ingestion["Ingestion Pipeline (ShedLock)"]
        ING["IngestJobsUseCase"]
        RED["Redis Deduplication (30d TTL)"]
        S3["MinIO / AWS S3 (Raw Snapshots & PDF CVs)"]
        PG["PostgreSQL 16 (Flyway + NUMERIC 12,2)"]
    end

    subgraph Messaging["RabbitMQ Event Bus"]
        Q1["jobs.ingested.q"]
        DLQ1["jobs.ingested.dlq"]
        Q2["jobs.matched.q"]
        DLQ2["jobs.matched.dlq"]
    end

    subgraph Matching["2-Stage Hybrid Matching Worker"]
        S1["Stage 1: DeterministicJobFilterService (Pure Domain)"]
        S2["Stage 2: GeminiJobAnalyzerAdapter (gemini-helium + Resilience4j)"]
        POL["MatchScoringPolicy (BR vs INTL Weights)"]
    end

    subgraph Delivery["Alerts, API & Dashboard"]
        TG["Email / WhatsApp / Telegram / Log Alert Worker"]
        API["Spring Boot REST API (Keycloak JWT + RFC 7807)"]
        KC["Keycloak 26 OIDC (PKCE)"]
        UI["React 19 + Tailwind v4 SPA (Nginx)"]
    end

    subgraph Observability["Production Observability"]
        LOG["Structured JSON Logs (correlationId MDC)"]
        PROM["Micrometer /actuator/prometheus"]
    end

    Sources --> ING
    ING --> RED
    ING --> S3
    ING --> PG
    ING --> Q1
    Q1 --> S1
    Q1 -. "Exhausted / Irrecoverable" .-> DLQ1
    S1 -- "Pass" --> S2
    S2 --> POL
    POL --> PG
    POL -- "Score >= Threshold" --> Q2
    Q2 --> TG
    Q2 -. "Failed" .-> DLQ2
    UI <--> KC
    UI <--> API
    API <--> PG
    API <--> S3
    API --> LOG
    API --> PROM
```

---

## Tech Stack

| Layer | Technologies |
| :--- | :--- |
| **Backend Core** | Java 21 (`record`, `sealed` exceptions), Spring Boot 3.4.3, Hexagonal / Clean DDD, ArchUnit 1.3 |
| **AI & Resilience** | Google Gemini Interactions API (`gemini-helium`, JSON Schema Structured Output), Resilience4j (`CircuitBreaker`, `Retry`, `RateLimiter`) |
| **Persistence & Storage** | PostgreSQL 16, Flyway, Spring Data JPA, Redis 7 (Deduplication Cache), MinIO / AWS SDK v2 S3 |
| **Messaging & Scheduling** | RabbitMQ 3.13 (Topic Exchange, Manual ACK, Exponential Retry, Dead-Letter Queues), ShedLock JDBC |
| **Security & API Docs** | Keycloak 26 (OIDC Authorization Code + PKCE), Spring Security 6 OAuth2 Resource Server, RFC 7807 `ProblemDetail`, Springdoc OpenAPI 3 |
| **Frontend** | React 19, TypeScript 5.8 (`strict: true`, zero `any`), Vite 6, Tailwind CSS v4, TanStack Query v5, React Router v7, Zod, Recharts, `oidc-client-ts` |
| **Observability** | `logstash-logback-encoder` (JSON logs), HTTP Filter + RabbitMQ Interceptor (`correlationId` MDC), Micrometer + Prometheus (`/actuator/prometheus`) |
| **Quality & DevOps** | JUnit 5, Mockito, Testcontainers (PostgreSQL + RabbitMQ), Vitest, React Testing Library, MSW, Multi-stage Dockerfiles, Nginx Security Headers, GitHub Actions CI |

---

## Architectural Decision Records (ADRs)

### ADR-001: Strict Hexagonal Architecture / Clean DDD Enforced by ArchUnit
- **Context:** Frameworks, ORM annotations, and third-party SDKs tend to leak into business logic, making domain rules brittle and slow to test.
- **Decision:** Keep `com.careerradar.domain` 100% pure Java with zero imports from Spring, JPA/Hibernate, Jackson, SLF4J, or external SDKs. Isolate all outbound dependencies behind domain ports (`domain.port.out`) and enforce layer boundaries automatically in CI with [`ArchitectureRulesTest.java`](backend/src/test/java/com/careerradar/architecture/ArchitectureRulesTest.java).
- **Consequence:** Domain policies (`DeterministicJobFilterService`, `MatchScoringPolicy`, Value Objects) execute in milliseconds with zero container startup, and infrastructure adapters (Redis, S3, Gemini, Telegram) are cleanly swappable.

### ADR-002: Asynchronous RabbitMQ Topology with Manual ACK & Dead-Letter Queues (DLQ)
- **Context:** Job ingestion bursts and external LLM/Telegram API latencies must not block HTTP requests or lose jobs during transient upstream outages.
- **Decision:** Decouple ingestion, AI matching, and alert delivery via RabbitMQ (`careerradar.events` -> `jobs.ingested.q` -> `jobs.matched.q`) using **Manual ACK**, exponential-backoff retries for transient failures (`429`/`5xx`/timeouts), and immediate dead-lettering (`careerradar.dlx` -> `*.dlq`) for irrecoverable errors.
- **Consequence:** Resilient backpressure handling, zero silent message loss, and end-to-end `correlationId` traceability across HTTP, AMQP headers, and structured JSON logs.

### ADR-003: 2-Stage Hybrid Multi-Market Matching Engine
- **Context:** Calling an LLM for every scraped job is expensive and slow, especially when many postings are immediately disqualified by geography (*US-only*, *security clearance*) or irrelevant stacks.
- **Decision:** Execute a deterministic pure-Java prefilter (**Stage 1**) checking market eligibility, accepted work models, and canonical skill overlap before calling **Gemini `gemini-helium`** (**Stage 2**) with strict JSON Schema output. Apply distinct scoring weights per market:
  - **`NATIONAL_BR`:** `50%` Stack + `30%` Seniority/Domain + `20%` Contract/Model/Salary.
  - **`INTERNATIONAL`:** `45%` Stack + `25%` Seniority/Domain + `20%` Eligibility/Salary + `10%` English Viability.
- **Consequence:** Cuts unnecessary LLM token spend while producing consistent, language-localized insights (PT-BR for Brazil, English for Global).

### ADR-004: `BigDecimal` + Explicit `Currency` (`NUMERIC(12,2)`) for Compensation
- **Context:** Floating-point types (`double`/`float`) introduce binary rounding errors and fail to distinguish `BRL`, `USD`, and `EUR` salaries.
- **Decision:** Model compensation exclusively via the immutable `SalaryRange(BigDecimal min, BigDecimal max, Currency currency)` Value Object backed by PostgreSQL `NUMERIC(12,2)` columns and explicit currency codes.
- **Consequence:** Exact financial arithmetic and unambiguous multi-currency filtering and rendering across backend and frontend.

---

## Quick Start (`docker compose up`)

### Prerequisites
- Docker Desktop / Docker Engine 24+ with Docker Compose v2
- *(Optional for local non-Docker dev)* JDK 21, Maven 3.9+, Node.js 22+, pnpm 10+

### Option A: Full Stack with a Single Command (Recommended)

1. **Create your local environment file** (never commit `.env`):
   ```bash
   cp .env.example .env
   ```
   *(Optional)* Set `GEMINI_API_KEY` in `.env` to enable live Stage 2 AI evaluations, and configure `ALERT_PROVIDER` (`email` default, `whatsapp`, `telegram`, or `log`) with the corresponding credentials (you can also run `--profile mailpit` for a local SMTP inbox at `http://localhost:8025`).

2. **Build and launch the entire stack** (PostgreSQL, RabbitMQ, Redis, MinIO, Keycloak, Backend, and Frontend):
   ```bash
   docker compose -f docker/docker-compose.yml --profile full up --build -d
   ```

3. **Verify container health:**
   ```bash
   docker compose -f docker/docker-compose.yml --profile full ps
   ```

4. **Access the services:**

   | Service | URL | Dev Credentials |
   | :--- | :--- | :--- |
   | **Frontend Dashboard (Nginx)** | http://localhost:3000 | `dev-user` / `devpassword` (or `admin-user` / `adminpassword`) |
   | **Backend API & Swagger UI** | http://localhost:8080/swagger-ui.html | Bearer JWT from Keycloak |
   | **Health & Prometheus Metrics** | http://localhost:8080/actuator/health & `/actuator/prometheus` | Public |
   | **Keycloak 26 Admin Console** | http://localhost:8180 | `admin` / `admin_dev_password` |
   | **RabbitMQ Management UI** | http://localhost:15672 | `careerradar` / `careerradar_dev_password` |
   | **MinIO S3 Console** | http://localhost:9001 | `careerradar_minio` / `careerradar_minio_password` |

5. **Tear down:**
   ```bash
   docker compose -f docker/docker-compose.yml --profile full down
   ```

### Option B: Infrastructure in Docker + Local Hot-Reload Dev

```bash
# 1. Start infrastructure only (PostgreSQL, RabbitMQ, Redis, MinIO, Keycloak)
docker compose -f docker/docker-compose.yml up -d

# 2. Run Spring Boot backend locally (port 8080)
cd backend && mvn spring-boot:run

# 3. Run React 19 Vite dev server locally (port 5173)
cd frontend && pnpm install && pnpm dev
```

---

## REST API & Endpoints Guide

All `/api/v1/**` endpoints require a valid Keycloak Bearer JWT and enforce strict ownership via the JWT `sub` claim. Error responses follow **RFC 7807 (`application/problem+json`)**. Every HTTP request accepts/returns the `X-Correlation-Id` header.

| Method | Endpoint | Auth / Role | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/profile` | `ROLE_USER` | Retrieve authenticated candidate's multi-market profile |
| `PUT` | `/api/v1/profile` | `ROLE_USER` | Create or update candidate profile, skills, salary floors, and English level |
| `POST` | `/api/v1/profile/resume` | `ROLE_USER` | Upload candidate CV PDF to S3/MinIO (validates `%PDF-` magic bytes & <= 5 MB) |
| `GET` | `/api/v1/jobs` | `ROLE_USER` | Paginated job radar with filters (`market`, `workModel`, `contractType`, `englishLevel`, `minScore`, `skill`, `search`) and sorting (`totalScore`, `publishedAt`) |
| `GET` | `/api/v1/jobs/{id}` | `ROLE_USER` | Detailed job posting with complete Stage 2 `MatchEvaluation` breakdown |
| `POST` | `/api/v1/applications` | `ROLE_USER` | Save a job posting into the candidate's Kanban pipeline |
| `GET` | `/api/v1/applications` | `ROLE_USER` | List all Kanban applications owned by the authenticated candidate |
| `PATCH` | `/api/v1/applications/{id}` | `ROLE_USER` | Move Kanban status (`SAVED`, `APPLIED`, `INTERVIEW`, `OFFER`, `REJECTED`) & update notes (zero-IDOR verified) |
| `GET` | `/api/v1/metrics/summary` | `ROLE_USER` | Dashboard analytics: BR vs International totals, score distribution, Kanban funnel, top missing skills |
| `POST` | `/api/v1/admin/ingestion/trigger` | `ROLE_ADMIN` | Manually trigger multi-market job ingestion (optional `?source=remotive`) |
| `GET` | `/actuator/health` | Public | Spring Boot liveness/readiness health indicator |
| `GET` | `/actuator/prometheus` | Public | Prometheus metrics scrape endpoint |
| `GET` | `/swagger-ui.html` | Public | Interactive OpenAPI 3 documentation |

---

## Observability & Verification

### Custom Prometheus Metrics (`/actuator/prometheus`)
- `careerradar_jobs_ingested_total{source, market}` — Counter of unique jobs persisted per source and market.
- `careerradar_jobs_matched_total{market}` — Counter of high-match evaluations published per market.
- `careerradar_ai_eval_duration_seconds{market, outcome}` — Histogram timer measuring Stage 2 Gemini AI evaluation latency in seconds.

### Structured JSON Logging & Correlation Propagation
- Powered by `logstash-logback-encoder` emitting UTC JSON logs to stdout.
- `CorrelationIdHttpFilter` binds incoming/generated `X-Correlation-Id` to SLF4J MDC and echoes it back in HTTP response headers.
- `CorrelationIdRabbitMessagePostProcessor` and `CorrelationIdRabbitInterceptor` propagate `correlationId` across outbound and inbound RabbitMQ messages automatically.

### Running the Full Test Suites Locally

```bash
# Backend: Unit + ArchUnit + WebMvc + Testcontainers (PostgreSQL & RabbitMQ)
cd backend && mvn verify

# Frontend: ESLint + Vitest (RTL & MSW) + TypeScript strict build
cd frontend && pnpm lint && pnpm test && pnpm build

# Production Docker images
docker build -t careerradar-backend:local ./backend
docker build -t careerradar-frontend:local ./frontend
```

---

## Repository Structure

```text
career-plan/
├── .github/workflows/ci.yml   # GitHub Actions CI (Backend + Frontend + Docker builds)
├── backend/                   # Java 21 + Spring Boot 3.4 Hexagonal / Clean DDD API & Workers
│   ├── Dockerfile             # Multi-stage Maven -> eclipse-temurin:21-jre-alpine (non-root)
│   └── src/main/java/com/careerradar/
│       ├── domain/            # Pure Java entities, VOs, events, policies, ports (ArchUnit guarded)
│       ├── application/       # Use cases & @Transactional orchestration services
│       └── infrastructure/    # Web, Security, JPA, Redis, S3, RabbitMQ, Gemini, Observability
├── frontend/                  # React 19 + TypeScript strict + Tailwind v4 SPA
│   ├── Dockerfile             # Multi-stage Node 22/pnpm -> nginx:alpine
│   └── nginx.conf             # SPA fallback + CSP/X-Frame-Options/nosniff security headers
└── docker/
    ├── docker-compose.yml     # Infra default + --profile full one-command stack
    └── keycloak/realm-export.json
```
