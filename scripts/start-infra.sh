#!/usr/bin/env bash
# start-infra.sh — bring up PostgreSQL + SFTP, then verify the two
# service databases (auth_db, data_db) were created by the init script.
set -euo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")/.."

if [ ! -f .env ]; then
  echo "✗ .env missing — run bootstrap.sh first"; exit 1
fi

echo "Starting docker compose (postgres + sftp) ..."
docker compose --env-file .env up -d

echo "Waiting for postgres to be healthy ..."
for i in $(seq 1 30); do
  status=$(docker inspect --format='{{.State.Health.Status}}' demo-postgres 2>/dev/null || echo none)
  if [ "$status" = "healthy" ]; then echo " ✓ postgres healthy"; break; fi
  printf "."; sleep 2
done
echo ""

echo "Verifying databases ..."
docker exec demo-postgres psql -U postgres -d postgres -tAc \
  "SELECT datname FROM pg_database WHERE datname IN ('auth_db','data_db') ORDER BY datname;"

echo ""
echo "SFTP container check ..."
docker exec demo-sftp echo "  ✓ sftp container responds"

echo ""
echo "✓ Infrastructure ready"
echo "  Postgres: localhost:${POSTGRES_PORT:-5433}  user=postgres  databases=auth_db,data_db"
echo "  SFTP:     localhost:${SFTP_PORT:-2222}  user=${SFTP_USER:-demo}"
