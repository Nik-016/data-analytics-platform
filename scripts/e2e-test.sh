#!/usr/bin/env bash
#
# Phase 5 end-to-end test against a running DAIA stack (`docker compose up`).
# Exercises: login -> CSV upload -> GENERATE_REPORT -> PUSH_TO_POWERBI ->
# integration status. Requires curl + jq.
#
# Usage:
#   docker compose up -d --build
#   ./scripts/e2e-test.sh
#
# Override defaults with env vars: DAIA_BASE, DAIA_USER, DAIA_PASS, DAIA_CSV
set -euo pipefail

BASE="${DAIA_BASE:-http://localhost:8080}"
USER="${DAIA_USER:-admin}"
PASS="${DAIA_PASS:-change-me}"
CSV="${DAIA_CSV:-samples/sample.csv}"

die() { echo "FAIL: $*" >&2; exit 1; }
log()  { printf '\n=== %s ===\n' "$*"; }
have() { command -v "$1" >/dev/null || die "missing dependency: $1"; }
have curl
have jq

log "0. Health check"
curl -fsS "$BASE/actuator/health" >/dev/null || die "gateway not reachable at $BASE (is 'docker compose up' running?)"
echo "gateway reachable: $BASE"

log "1. Login ($USER)"
LOGIN=$(curl -fsS -X POST "$BASE/api/auth/login" \
  -H 'Content-Type: application/json' \
  -d "{\"username\":\"$USER\",\"password\":\"$PASS\"}") || die "login request failed"
TOKEN=$(echo "$LOGIN" | jq -r .accessToken)
[ -n "$TOKEN" ] && [ "$TOKEN" != "null" ] || die "login failed (no accessToken; check DAIA_USER/DAIA_PASS)"
AUTH="Authorization: Bearer $TOKEN"
echo "token: ${TOKEN:0:24}..."

log "2. Upload CSV ($CSV)"
[ -f "$CSV" ] || die "CSV not found: $CSV (set DAIA_CSV)"
UP=$(curl -fsS -X POST "$BASE/api/data/uploads" -H "$AUTH" -F "file=@$CSV") || die "upload failed"
DJ=$(echo "$UP" | jq -r .jobId)
echo "dataJobId=$DJ  valid=$(echo "$UP" | jq -r .validRecords)  invalid=$(echo "$UP" | jq -r .invalidRecords)"

# Poll an analytics job to a terminal status. $1=jobId
poll() {
  local id="$1" i st
  for i in $(seq 1 40); do
    st=$(curl -fsS "$BASE/api/analytics/jobs/$id" -H "$AUTH" | jq -r .status)
    echo "  ...status=$st"
    case "$st" in
      COMPLETED) return 0 ;;
      FAILED)    die "job $id FAILED" ;;
    esac
    sleep 1
  done
  die "job $id did not reach COMPLETED in time"
}

log "3. Create GENERATE_REPORT analytics job"
AJ1=$(curl -fsS -X POST "$BASE/api/analytics/jobs" -H "$AUTH" -H 'Content-Type: application/json' \
  -d "{\"targetDataJobId\":\"$DJ\",\"type\":\"GENERATE_REPORT\"}") || die "create GENERATE_REPORT failed"
ID1=$(echo "$AJ1" | jq -r .jobId)
echo "analyticsJobId=$ID1"

log "4. Poll GENERATE_REPORT -> COMPLETED"
poll "$ID1"
R1=$(curl -fsS "$BASE/api/analytics/jobs/$ID1" -H "$AUTH")
echo "$R1" | jq -r '.result | "report: file=\(.filename) location=\(.location) rows=\(.rowCount) cols=\(.columnCount)"'
echo "$R1" | jq -e '.result.filename' >/dev/null || die "GENERATE_REPORT result has no filename"

log "5. Create + poll PUSH_TO_POWERBI"
AJ2=$(curl -fsS -X POST "$BASE/api/analytics/jobs" -H "$AUTH" -H 'Content-Type: application/json' \
  -d "{\"targetDataJobId\":\"$DJ\",\"type\":\"PUSH_TO_POWERBI\"}") || die "create PUSH_TO_POWERBI failed"
ID2=$(echo "$AJ2" | jq -r .jobId)
poll "$ID2"
R2=$(curl -fsS "$BASE/api/analytics/jobs/$ID2" -H "$AUTH")
echo "$R2" | jq -r '.result | "integration: platform=\(.platform) mock=\(.mock) url=\(.resourceUrl)"'
echo "$R2" | jq -e '.result.platform=="powerbi"' >/dev/null || die "PUSH_TO_POWERBI result.platform != powerbi"

log "6. Integration service status"
for p in knime powerbi tableau ace; do
  s=$(curl -fsS "$BASE/api/$p/status" -H "$AUTH" | jq -r '"\(.service): \(.status) (user=\(.user))"')
  echo "  $p -> $s"
done

echo
echo "=============================="
echo "E2E: ALL CHECKS PASSED"
echo "=============================="
