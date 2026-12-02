-- Data Service Phase 2 schema: processing configurations, jobs and records.
-- V1 (data_service_meta) is preserved. These tables are owned by data-service.

-- Saved, reusable processing configurations (JSON definition stored as JSONB).
CREATE TABLE processing_configurations (
    id            BIGSERIAL     PRIMARY KEY,
    name          VARCHAR(100)  NOT NULL,
    description   VARCHAR(500),
    definition    JSONB         NOT NULL,
    owner_username VARCHAR(64)  NOT NULL,
    created_at    TIMESTAMPTZ   NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_configs_owner ON processing_configurations (owner_username);

-- One CSV processing job. config_snapshot is an immutable copy of the config used.
CREATE TABLE data_processing_jobs (
    id                BIGSERIAL    PRIMARY KEY,
    job_id            VARCHAR(36)  NOT NULL UNIQUE,
    original_filename VARCHAR(255),
    config_id         BIGINT       REFERENCES processing_configurations (id) ON DELETE SET NULL,
    config_snapshot   JSONB,
    status            VARCHAR(20)  NOT NULL,
    total_records     INTEGER      NOT NULL DEFAULT 0,
    valid_records     INTEGER      NOT NULL DEFAULT 0,
    invalid_records   INTEGER      NOT NULL DEFAULT 0,
    owner_username    VARCHAR(64)  NOT NULL,
    error_message     TEXT,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    completed_at      TIMESTAMPTZ
);
CREATE INDEX idx_jobs_owner ON data_processing_jobs (owner_username);

-- Successfully transformed rows (column shape follows the config -> JSONB).
CREATE TABLE processed_records (
    id          BIGSERIAL   PRIMARY KEY,
    job_id      BIGINT      NOT NULL REFERENCES data_processing_jobs (id) ON DELETE CASCADE,
    row_number  INTEGER     NOT NULL,
    record_data JSONB       NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_processed_job ON processed_records (job_id);

-- Rows that failed validation: raw values + list of error messages (JSONB).
CREATE TABLE invalid_records (
    id         BIGSERIAL   PRIMARY KEY,
    job_id     BIGINT      NOT NULL REFERENCES data_processing_jobs (id) ON DELETE CASCADE,
    row_number INTEGER     NOT NULL,
    raw_data   JSONB,
    errors     JSONB       NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_invalid_job ON invalid_records (job_id);
