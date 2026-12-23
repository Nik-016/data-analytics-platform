-- Phase 4: richer analytics job lifecycle + external execution + output tracking.
-- Non-breaking: every new column is nullable; existing rows keep their values.
ALTER TABLE analytics_jobs ADD COLUMN IF NOT EXISTS platform VARCHAR(20);
ALTER TABLE analytics_jobs ADD COLUMN IF NOT EXISTS external_execution_id VARCHAR(128);
ALTER TABLE analytics_jobs ADD COLUMN IF NOT EXISTS output_location VARCHAR(16);
ALTER TABLE analytics_jobs ADD COLUMN IF NOT EXISTS output_path VARCHAR(512);
ALTER TABLE analytics_jobs ADD COLUMN IF NOT EXISTS output_filename VARCHAR(255);
ALTER TABLE analytics_jobs ADD COLUMN IF NOT EXISTS output_size BIGINT;

-- The Phase 4 lifecycle (AnalyticsJobStatus) has no PROCESSING state.
-- Any in-flight row left from the old model is abandoned to FAILED so it stays
-- readable under @Enumerated(STRING) validation (no orphaned enum value).
UPDATE analytics_jobs
   SET status = 'FAILED',
       error_message = COALESCE(error_message, 'Abandoned: migrated to the Phase 4 analytics lifecycle')
 WHERE status = 'PROCESSING';
