-- Preserve V1-V5 and extend analytics output metadata safely.
ALTER TABLE analytics_jobs
    ADD COLUMN IF NOT EXISTS resource_url VARCHAR(1024),
    ADD COLUMN IF NOT EXISTS mock_result BOOLEAN;

-- Widen the existing output location column without losing data.
ALTER TABLE analytics_jobs
    ALTER COLUMN output_location TYPE VARCHAR(64);
