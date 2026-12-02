-- Analytics Consumer Phase 3 schema: analytics jobs.
-- V1 (analytics_service_meta) is preserved.

CREATE TABLE analytics_jobs (
    id                  BIGSERIAL    PRIMARY KEY,
    job_id              VARCHAR(36)  NOT NULL UNIQUE,
    type                VARCHAR(30)  NOT NULL,        -- e.g. 'GENERATE_REPORT'
    target_data_job_id  VARCHAR(36)  NOT NULL,        -- data-service job UUID
    status              VARCHAR(20)  NOT NULL,        -- QUEUED/PROCESSING/COMPLETED/FAILED
    result              JSONB,                        -- ReportResponse from data-service on success
    error_message       TEXT,
    owner_username      VARCHAR(64)  NOT NULL,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    started_at          TIMESTAMPTZ,
    completed_at        TIMESTAMPTZ
);
CREATE INDEX idx_analytics_jobs_owner ON analytics_jobs (owner_username);
