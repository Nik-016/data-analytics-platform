-- Data Service schema (Phase 1 connectivity proof).
-- This small metadata table proves Flyway runs migrations and the service can
-- reach data_db. Phase 2 will add the real processed-record tables as V2+.

CREATE TABLE data_service_meta (
    key   VARCHAR(64)  PRIMARY KEY,
    value VARCHAR(255) NOT NULL
);

INSERT INTO data_service_meta (key, value) VALUES ('schema_phase', 'phase-1');
