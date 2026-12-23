-- Analytics Consumer: track the export (input) transfer location.
-- V1 (analytics_service_meta), V2 (analytics_jobs), V3 (output columns) preserved.
-- export_location records where data-service stored the exported dataset CSV:
-- "LOCAL" (SFTP disabled / local fallback) or "SFTP" (real SFTP transfer). This
-- lets the frontend state honestly whether an SFTP transfer occurred.
ALTER TABLE analytics_jobs ADD COLUMN IF NOT EXISTS export_location VARCHAR(64);
