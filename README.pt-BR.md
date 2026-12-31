# CareerRadar

> **Plataforma Multi-Mercado de Inteligência de Vagas, Matching Híbrido com IA & Pipeline de Carreira**  
> Descoberta automatizada de vagas e análise inteligente de aderência para engenheiros de software atuando nos mercados **Brasil (`NATIONAL_BR`)** e **Internacional Remoto (`INTERNATIONAL`)**.

**Idiomas:** [English](README.md) | **Português (BR)**

---

## Proposta de Valor

Engenheiros que buscam oportunidades simultaneamente no **mercado brasileiro** (`CLT`/`PJ`, PT-BR) e no **mercado internacional remoto** (`Contractor B2B`/`EOR`/`Visa Sponsorship`, USD/EUR, inglês B2/C1) perdem horas filtrando portais ruidosos, identificando bloqueios geográficos (*US-only*, *EU-only*, *security clearance*) e ajustando currículos para cada vaga.

O **CareerRadar** automatiza toda a jornada de ponta a ponta:

- **Ingestão Multi-Mercado:** Coleta contínua de vagas brasileiras (`GitHub Issues BR`, `Adzuna BR`, `Greenhouse BR`) e globais (`Remotive`, `Greenhouse Global`, `Adzuna US`) com lock distribuído (`ShedLock`), deduplicação em duas camadas (`Redis` + `PostgreSQL UNIQUE(fingerprint)`) e snapshots JSON brutos no MinIO/S3.
- **Motor de Matching Híbrido em 2 Estágios:** Elimina vagas incompatíveis de forma determinística em Java puro (**Estágio 1**) antes de acionar a **Google Gemini API (`gemini-helium`)** com Structured Output (**Estágio 2**), protegida por Resilience4j (`@Retry`, `@CircuitBreaker`, `@RateLimiter`).
- **Inteligência Acionável:** Calcula score ponderado por mercado (`0..100`), lista `matchedSkills` vs `missingSkills`, aponta `redFlags` e gera sugestões de ajuste no CV no idioma da vaga (**PT-BR** para Brasil, **Inglês** para Internacional).
- **Alertas em Tempo Real & Kanban:** Dispara notificações de alto match via **E-mail (padrão)**, **WhatsApp (Meta Cloud API)** ou **Telegram**, selecionável via `ALERT_PROVIDER` (com fallback para log em dev), protege dados via Keycloak OIDC PKCE com ownership rigoroso por `sub` do JWT (zero IDOR) e oferece dashboard React 19 completo com Kanban e métricas multi-moeda.

---

## Arquitetura do Sistema

```mermaid
flowchart LR
    subgraph Sources["Fontes Multi-Mercado"]
        GH["GitHub Issues BR"]
        AZ["Adzuna BR / US"]
        RM["Remotive Global"]
        GR["Greenhouse Boards"]
    end

    subgraph Ingestion["Pipeline de Ingestão (ShedLock)"]
        ING["IngestJobsUseCase"]
        RED["Redis Deduplication (TTL 30d)"]
        S3["MinIO / AWS S3 (Snapshots & CVs PDF)"]
        PG["PostgreSQL 16 (Flyway + NUMERIC 12,2)"]
    end

    subgraph Messaging["Barramento RabbitMQ"]
        Q1["jobs.ingested.q"]
        DLQ1["jobs.ingested.dlq"]
        Q2["jobs.matched.q"]
        DLQ2["jobs.matched.dlq"]
    end

    subgraph Matching["Worker de Matching Híbrido"]
        S1["Estágio 1: DeterministicJobFilterService"]
        S2["Estágio 2: GeminiJobAnalyzerAdapter (gemini-helium)"]
        POL["MatchScoringPolicy (Pesos BR vs INTL)"]
    end

    subgraph Delivery["Alertas, API & Dashboard"]
        TG["Worker de Alertas (Email / WhatsApp / Telegram / Log)"]
        API["API REST Spring Boot (Keycloak JWT + RFC 7807)"]
        KC["Keycloak 26 OIDC (PKCE)"]
        UI["SPA React 19 + Tailwind v4 (Nginx)"]
    end

    subgraph Observability["Observabilidade de Produção"]
        LOG["Logs JSON Estruturados (correlationId MDC)"]
        PROM["Micrometer /actuator/prometheus"]
    end

    Sources --> ING
    ING --> RED
    ING --> S3
    ING --> PG
    ING --> Q1
    Q1 --> S1
    Q1 -. "Falha / Esgotado" .-> DLQ1
    S1 -- "Aprovado" --> S2
    S2 --> POL
    POL --> PG
    POL -- "Score >= Threshold" --> Q2
    Q2 --> TG
    Q2 -. "Falha" .-> DLQ2
    UI <--> KC
    UI <--> API
    API <--> PG
    API <--> S3
    API --> LOG
    API --> PROM
```

---

## Decisões Arquiteturais (ADRs Resumidos)

1. **Arquitetura Hexagonal / Clean DDD + ArchUnit:** O pacote `com.careerradar.domain` é Java 21 puro (zero Spring, JPA, Jackson ou SDKs externos), validado automaticamente em CI pelo [`ArchitectureRulesTest.java`](backend/src/test/java/com/careerradar/architecture/ArchitectureRulesTest.java).
2. **RabbitMQ + DLQ + ACK Manual:** Desacopla coleta, análise de IA e alertas com retry exponencial para erros transientes e roteamento imediato para Dead-Letter Queues (`jobs.ingested.dlq` e `jobs.matched.dlq`) em falhas irrecuperáveis.
3. **Matching Híbrido em 2 Estágios:** O pré-filtro determinístico descarta vagas incompatíveis (*US-only*, stack irrelevante, modelo presencial fora da região) sem gastar tokens de IA; o Estágio 2 usa `gemini-helium` com pesos específicos por mercado (`NATIONAL_BR`: 50/30/20; `INTERNATIONAL`: 45/25/20/10).
4. **Precisão Financeira com `BigDecimal` + `Currency`:** Todos os valores salariais utilizam `BigDecimal` + moeda explícita (`BRL`, `USD`, `EUR`) e colunas `NUMERIC(12,2)`, eliminando erros de ponto flutuante.

---

## Como Rodar com Docker Compose

### Stack Completa em um Único Comando (`--profile full`)

```bash
# 1. Copie o arquivo de variáveis de ambiente (nunca commite .env)
cp .env.example .env

# 2. Suba toda a stack (PostgreSQL, RabbitMQ, Redis, MinIO, Keycloak, Backend e Frontend)
docker compose -f docker/docker-compose.yml --profile full up --build -d
```

### Acessos Locais

| Serviço | URL | Credenciais Dev |
| :--- | :--- | :--- |
| **Dashboard Web (Nginx)** | http://localhost:3000 | `dev-user` / `devpassword` ou `admin-user` / `adminpassword` |
| **Swagger UI / OpenAPI** | http://localhost:8080/swagger-ui.html | Bearer JWT (Keycloak) |
| **Health & Prometheus** | http://localhost:8080/actuator/health & `/actuator/prometheus` | Público |
| **Keycloak 26** | http://localhost:8180 | `admin` / `admin_dev_password` |
| **RabbitMQ UI** | http://localhost:15672 | `careerradar` / `careerradar_dev_password` |
| **MinIO Console** | http://localhost:9001 | `careerradar_minio` / `careerradar_minio_password` |

---

## Comandos de Validação

```bash
# Backend: Unit + ArchUnit + WebMvc + Testcontainers
cd backend && mvn verify

# Frontend: ESLint + Vitest + TypeScript strict build
cd frontend && pnpm lint && pnpm test && pnpm build

# Docker builds de produção
docker build -t careerradar-backend:local ./backend
docker build -t careerradar-frontend:local ./frontend
```

Para a referência completa de endpoints, métricas Prometheus e decisões técnicas, consulte a documentação principal em inglês em [`README.md`](README.md).
