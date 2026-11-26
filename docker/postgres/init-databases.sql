-- Runs ONCE on first Postgres init (when the data volume is empty).
-- Creates a separate database for each service so they don't share tables.
CREATE DATABASE auth_db;
CREATE DATABASE data_db;
GRANT ALL PRIVILEGES ON DATABASE auth_db TO postgres;
GRANT ALL PRIVILEGES ON DATABASE data_db TO postgres;
