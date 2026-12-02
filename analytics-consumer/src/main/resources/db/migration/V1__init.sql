-- Analytics Consumer schema (Phase 1 connectivity proof).
-- Phase 3 will add the analytics_jobs table (QUEUED/PROCESSING/COMPLETED/FAILED)
-- as V2+; this small metadata table only proves Flyway + DB connectivity now.

CREATE TABLE analytics_service_meta (
    key   VARCHAR(64)  PRIMARY KEY,
    value VARCHAR(255) NOT NULL
);

INSERT INTO analytics_service_meta (key, value) VALUES ('schema_phase', 'phase-1');
