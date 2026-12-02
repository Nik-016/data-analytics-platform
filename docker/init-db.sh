#!/bin/bash
# PostgreSQL first-boot init: creates one logical database per microservice
# inside a SINGLE postgres container. This keeps memory low (one container)
# while preserving clean service-level data ownership:
#   auth-service   -> auth_db
#   data-service   -> data_db
#   analytics-...  -> analytics_db
# (KNIME/PowerBI/Tableau/ACE do not own a database in Phase 1.)
#
# Sourced by the official postgres entrypoint from /docker-entrypoint-initdb.d.
set -e
set -u

databases="${POSTGRES_MULTIPLE_DATABASES:-auth_db data_db analytics_db}"

for db in $databases; do
  echo "  -> creating database: $db"
  psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --no-psqlrc <<-EOSQL
    SELECT 'CREATE DATABASE "' || '$db' || '"' WHERE NOT EXISTS (
      SELECT FROM pg_database WHERE datname = '$db'
    )\gexec
    GRANT ALL PRIVILEGES ON DATABASE "$db" TO "$POSTGRES_USER";
EOSQL
done
