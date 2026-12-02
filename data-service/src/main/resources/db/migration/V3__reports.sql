-- Data Service Phase 3 schema: generated XLSX reports.
-- V1 (data_service_meta) and V2 (processing tables) are preserved.

CREATE TABLE generated_reports (
    id                    BIGSERIAL    PRIMARY KEY,
    job_id                BIGINT       NOT NULL REFERENCES data_processing_jobs (id) ON DELETE CASCADE,
    filename              VARCHAR(255) NOT NULL,
    location              VARCHAR(16)  NOT NULL,   -- 'SFTP' or 'LOCAL'
    path                  VARCHAR(512) NOT NULL,   -- remote path or local fallback path
    valid_record_count    INTEGER      NOT NULL,
    invalid_record_count  INTEGER      NOT NULL,
    file_size             BIGINT       NOT NULL,
    owner_username        VARCHAR(64)  NOT NULL,
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_reports_job ON generated_reports (job_id);
