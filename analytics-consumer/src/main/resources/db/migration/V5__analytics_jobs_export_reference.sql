-- Analytics Consumer: keep a durable reference to the exported (input) file.
-- V1-V4 preserved. export_path is where data-service stored the CSV generated
-- from PostgreSQL (an SFTP remote path when export_location = 'SFTP', otherwise
-- a local fallback path); export_filename is its unique file name.
ALTER TABLE analytics_jobs ADD COLUMN IF NOT EXISTS export_path VARCHAR(1024);
ALTER TABLE analytics_jobs ADD COLUMN IF NOT EXISTS export_filename VARCHAR(255);
