-- ==============================================================================
-- CareerRadar - V1 Initial Schema
-- PostgreSQL 16 | Monetary fields use NUMERIC(12,2) | Includes ShedLock table
-- ==============================================================================

-- ------------------------------------------------------------------------------
-- 1. Candidate Profiles (owned by Keycloak JWT 'sub')
-- ------------------------------------------------------------------------------
CREATE TABLE candidate_profiles (
    id                    UUID          PRIMARY KEY,
    keycloak_sub          VARCHAR(128)  NOT NULL,
    full_name             VARCHAR(200)  NOT NULL,
    email                 VARCHAR(255)  NOT NULL,
    headline              VARCHAR(255),
    seniority_level       VARCHAR(32)   NOT NULL DEFAULT 'MID',
    years_of_experience   INTEGER       NOT NULL DEFAULT 0,
    location              VARCHAR(150),
    skills                JSONB         NOT NULL DEFAULT '[]'::jsonb,
    target_markets        JSONB         NOT NULL DEFAULT '["NATIONAL_BR","INTERNATIONAL"]'::jsonb,
    accepted_contracts    JSONB         NOT NULL DEFAULT '["CLT","PJ","CONTRACTOR_B2B","EOR"]'::jsonb,
    accepted_work_models  JSONB         NOT NULL DEFAULT '["REMOTE","HYBRID"]'::jsonb,
    current_english_level VARCHAR(32)   NOT NULL DEFAULT 'B2',
    min_salary_brl        NUMERIC(12,2),
    min_salary_usd        NUMERIC(12,2),
    match_alert_threshold INTEGER       NOT NULL DEFAULT 75,
    resume_s3_key         VARCHAR(512),
    resume_text           TEXT,
    created_at            TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    updated_at            TIMESTAMPTZ   NOT NULL DEFAULT NOW(),

    CONSTRAINT uq_candidate_profiles_keycloak_sub UNIQUE (keycloak_sub),
    CONSTRAINT chk_candidate_profiles_years CHECK (years_of_experience >= 0 AND years_of_experience <= 70),
    CONSTRAINT chk_candidate_profiles_min_salary_brl CHECK (min_salary_brl IS NULL OR min_salary_brl >= 0),
    CONSTRAINT chk_candidate_profiles_min_salary_usd CHECK (min_salary_usd IS NULL OR min_salary_usd >= 0),
    CONSTRAINT chk_candidate_profiles_threshold CHECK (match_alert_threshold BETWEEN 0 AND 100),
    CONSTRAINT chk_candidate_profiles_english CHECK (
        current_english_level IN ('NONE_PT_BR', 'TECHNICAL_READING', 'B1', 'B2', 'C1_FLUENT', 'UNSPECIFIED')
    ),
    CONSTRAINT chk_candidate_profiles_seniority CHECK (
        seniority_level IN ('JUNIOR', 'MID', 'SENIOR', 'STAFF', 'LEAD', 'PRINCIPAL', 'UNSPECIFIED')
    )
);

-- ------------------------------------------------------------------------------
-- 2. Job Postings (deduplicated via SHA-256 fingerprint)
-- ------------------------------------------------------------------------------
CREATE TABLE job_postings (
    id                  UUID          PRIMARY KEY,
    fingerprint         CHAR(64)      NOT NULL,
    source              VARCHAR(64)   NOT NULL,
    external_id         VARCHAR(255),
    title               VARCHAR(300)  NOT NULL,
    company             VARCHAR(200)  NOT NULL,
    location            VARCHAR(200),
    description         TEXT          NOT NULL,
    source_url          VARCHAR(1024) NOT NULL,
    market              VARCHAR(32)   NOT NULL,
    work_model          VARCHAR(32)   NOT NULL,
    contract_type       VARCHAR(32)   NOT NULL,
    english_requirement VARCHAR(32)   NOT NULL,
    seniority_level     VARCHAR(32)   NOT NULL DEFAULT 'UNSPECIFIED',
    salary_min          NUMERIC(12,2),
    salary_max          NUMERIC(12,2),
    salary_currency     VARCHAR(3),
    tags                JSONB         NOT NULL DEFAULT '[]'::jsonb,
    raw_snapshot_key    VARCHAR(512),
    status              VARCHAR(32)   NOT NULL DEFAULT 'INGESTED',
    published_at        TIMESTAMPTZ,
    ingested_at         TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ   NOT NULL DEFAULT NOW(),

    CONSTRAINT chk_job_postings_market CHECK (market IN ('NATIONAL_BR', 'INTERNATIONAL')),
    CONSTRAINT chk_job_postings_work_model CHECK (work_model IN ('REMOTE', 'HYBRID', 'ONSITE')),
    CONSTRAINT chk_job_postings_contract_type CHECK (
        contract_type IN ('CLT', 'PJ', 'CONTRACTOR_B2B', 'EOR', 'VISA_SPONSORSHIP', 'UNKNOWN')
    ),
    CONSTRAINT chk_job_postings_english CHECK (
        english_requirement IN ('NONE_PT_BR', 'TECHNICAL_READING', 'B1', 'B2', 'C1_FLUENT', 'UNSPECIFIED')
    ),
    CONSTRAINT chk_job_postings_seniority CHECK (
        seniority_level IN ('JUNIOR', 'MID', 'SENIOR', 'STAFF', 'LEAD', 'PRINCIPAL', 'UNSPECIFIED')
    ),
    CONSTRAINT chk_job_postings_status CHECK (
        status IN ('INGESTED', 'REJECTED_PREFILTER', 'EVALUATED', 'ARCHIVED')
    ),
    CONSTRAINT chk_job_postings_salary_min CHECK (salary_min IS NULL OR salary_min >= 0),
    CONSTRAINT chk_job_postings_salary_max CHECK (salary_max IS NULL OR salary_max >= 0),
    CONSTRAINT chk_job_postings_salary_bounds CHECK (
        salary_min IS NULL OR salary_max IS NULL OR salary_min <= salary_max
    ),
    CONSTRAINT chk_job_postings_salary_currency CHECK (
        (salary_min IS NULL AND salary_max IS NULL AND salary_currency IS NULL)
        OR (
            (salary_min IS NOT NULL OR salary_max IS NOT NULL)
            AND salary_currency IN ('BRL', 'USD', 'EUR')
        )
    )
);

-- ------------------------------------------------------------------------------
-- 3. Match Evaluations (2-stage hybrid matching results)
-- ------------------------------------------------------------------------------
CREATE TABLE match_evaluations (
    id                       UUID         PRIMARY KEY,
    job_posting_id           UUID         NOT NULL,
    candidate_profile_id     UUID         NOT NULL,
    total_score              INTEGER      NOT NULL,
    stack_score              INTEGER      NOT NULL,
    seniority_domain_score   INTEGER      NOT NULL,
    eligibility_salary_score INTEGER      NOT NULL,
    english_viability_score  INTEGER,
    matched_skills           JSONB        NOT NULL DEFAULT '[]'::jsonb,
    missing_skills           JSONB        NOT NULL DEFAULT '[]'::jsonb,
    red_flags                JSONB        NOT NULL DEFAULT '[]'::jsonb,
    tailoring_suggestions    JSONB        NOT NULL DEFAULT '[]'::jsonb,
    summary                  TEXT,
    ai_model_used            VARCHAR(100) NOT NULL,
    alert_sent               BOOLEAN      NOT NULL DEFAULT FALSE,
    evaluated_at             TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_match_evaluations_job FOREIGN KEY (job_posting_id)
        REFERENCES job_postings (id) ON DELETE CASCADE,
    CONSTRAINT fk_match_evaluations_candidate FOREIGN KEY (candidate_profile_id)
        REFERENCES candidate_profiles (id) ON DELETE CASCADE,
    CONSTRAINT uq_match_evaluations_job_candidate UNIQUE (job_posting_id, candidate_profile_id),
    CONSTRAINT chk_match_evaluations_total_score CHECK (total_score BETWEEN 0 AND 100),
    CONSTRAINT chk_match_evaluations_stack_score CHECK (stack_score BETWEEN 0 AND 100),
    CONSTRAINT chk_match_evaluations_seniority_score CHECK (seniority_domain_score BETWEEN 0 AND 100),
    CONSTRAINT chk_match_evaluations_eligibility_score CHECK (eligibility_salary_score BETWEEN 0 AND 100),
    CONSTRAINT chk_match_evaluations_english_score CHECK (
        english_viability_score IS NULL OR english_viability_score BETWEEN 0 AND 100
    )
);

-- ------------------------------------------------------------------------------
-- 4. Application Trackers (Kanban pipeline per candidate)
-- ------------------------------------------------------------------------------
CREATE TABLE application_trackers (
    id                   UUID         PRIMARY KEY,
    candidate_profile_id UUID         NOT NULL,
    owner_keycloak_sub   VARCHAR(128) NOT NULL,
    job_posting_id       UUID         NOT NULL,
    status               VARCHAR(32)  NOT NULL DEFAULT 'SAVED',
    notes                TEXT,
    applied_at           TIMESTAMPTZ,
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at           TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_application_trackers_candidate FOREIGN KEY (candidate_profile_id)
        REFERENCES candidate_profiles (id) ON DELETE CASCADE,
    CONSTRAINT fk_application_trackers_job FOREIGN KEY (job_posting_id)
        REFERENCES job_postings (id) ON DELETE CASCADE,
    CONSTRAINT uq_application_trackers_candidate_job UNIQUE (candidate_profile_id, job_posting_id),
    CONSTRAINT chk_application_trackers_status CHECK (
        status IN ('SAVED', 'APPLIED', 'INTERVIEW', 'OFFER', 'REJECTED')
    )
);

-- ------------------------------------------------------------------------------
-- 5. ShedLock (distributed lock table for scheduled ingestion jobs)
-- ------------------------------------------------------------------------------
CREATE TABLE shedlock (
    name       VARCHAR(64)  NOT NULL,
    lock_until TIMESTAMP    NOT NULL,
    locked_at  TIMESTAMP    NOT NULL,
    locked_by  VARCHAR(255) NOT NULL,

    PRIMARY KEY (name)
);

-- ------------------------------------------------------------------------------
-- 6. Indexes (fingerprint, market, status, total_score and key query paths)
-- ------------------------------------------------------------------------------
CREATE UNIQUE INDEX idx_job_postings_fingerprint
    ON job_postings (fingerprint);

ALTER TABLE job_postings
    ADD CONSTRAINT uq_job_postings_fingerprint UNIQUE USING INDEX idx_job_postings_fingerprint;

CREATE INDEX idx_job_postings_market
    ON job_postings (market);

CREATE INDEX idx_job_postings_status
    ON job_postings (status);

CREATE INDEX idx_job_postings_market_status
    ON job_postings (market, status);

CREATE INDEX idx_job_postings_published_at
    ON job_postings (published_at DESC);

CREATE INDEX idx_match_evaluations_total_score
    ON match_evaluations (total_score DESC);

CREATE INDEX idx_match_evaluations_candidate_score
    ON match_evaluations (candidate_profile_id, total_score DESC);

CREATE INDEX idx_application_trackers_status
    ON application_trackers (status);

CREATE INDEX idx_application_trackers_owner_status
    ON application_trackers (owner_keycloak_sub, status);
