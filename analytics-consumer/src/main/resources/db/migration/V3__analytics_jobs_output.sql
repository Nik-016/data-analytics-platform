-- Analytics Consumer: output tracking for analytics jobs.
-- V1 (analytics_service_meta) and V2 (analytics_jobs) are preserved.
-- These nullable columns record whether a completed analytics job produced a
-- downloadable output file (and where it lives on the consumer) or a resource
-- URL (e.g. a real Power BI / Tableau dashboard link). They are only populated
-- when the job reaches COMPLETED with a real result; the `result` JSON column
-- still carries the full ReportResponse / IntegrationResult detail.

ALTER TABLE analytics_jobs ADD COLUMN IF NOT EXISTS output_filename  VARCHAR(255);
ALTER TABLE analytics_jobs ADD COLUMN IF NOT EXISTS output_location  VARCHAR(64);
ALTER TABLE analytics_jobs ADD COLUMN IF NOT EXISTS resource_url     VARCHAR(1024);
ALTER TABLE analytics_jobs ADD COLUMN IF NOT EXISTS mock_result      BOOLEAN;
