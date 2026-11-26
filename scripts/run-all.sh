#!/usr/bin/env bash
# ============================================================
# run-all.sh — build & start every service in the right order
# ============================================================
# Loads .env, builds all Maven modules, then launches (with a
# -Xmx384m memory cap so 5 JVMs fit on an 8 GB machine):
#   eureka → auth → data → analytics → gateway → frontend
# Console output goes to logs/<name>.log; PIDs to .run-pids.
#
# Usage:
#   bash scripts/run-all.sh              # build + start
#   bash scripts/run-all.sh --no-build   # start only
# ============================================================
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."

G="\033[0;32m"; R="\033[0;31m"; Y="\033[1;33m"; C="\033[0;36m"; N="\033[0m"
ok(){   printf "${G}✓${N} %s\n" "$*"; }
err(){  printf "${R}✗ %s${N}\n" "$*" >&2; }
warn(){ printf "${Y}!${N} %s\n" "$*"; }
step(){ printf "\n${C}── %s ──${N}\n" "$*"; }

if [ ! -f .env ]; then err ".env missing — run scripts/bootstrap.sh first"; exit 1; fi
set -a; source .env; set +a
ok ".env loaded"

JVM_OPTS="-Xmx384m -Xms128m -Duser.timezone=Asia/Kolkata"
mkdir -p logs
PID_FILE=".run-pids"; : > "$PID_FILE"

jar_path() { ls "$1"/target/*.jar 2>/dev/null | grep -v '\-plain\.jar' | head -1; }

wait_health() {
  local port="$1" name="$2"
  printf "  waiting for %s on :%s ..." "$name" "$port"
  for i in $(seq 1 60); do
    if curl --noproxy '*' -fsS "http://localhost:$port/actuator/health" >/dev/null 2>&1; then
      printf " ${G}UP${N}\n"; return 0
    fi
    sleep 2
  done
  printf " ${R}TIMEOUT${N}\n"; return 1
}

launch() {
  local mod="$1" port="$2" jar
  jar=$(jar_path "$mod")
  if [ -z "$jar" ]; then err "no jar for $mod (build it: remove --no-build)"; exit 1; fi
  step "Starting $mod (port $port)"
  nohup java $JVM_OPTS -jar "$jar" > "logs/$mod.log" 2>&1 &
  local pid=$!
  echo "$mod=$pid" >> "$PID_FILE"
  ok "launched pid $pid → logs/$mod.log"
  wait_health "$port" "$mod" || warn "check logs/$mod.log"
}

if [ "${1:-}" != "--no-build" ]; then
  step "Building all modules (mvn clean package -DskipTests)"
  MAVEN_OPTS="-Xmx1024m" mvn -q clean package -DskipTests
  ok "build done"
fi

launch eureka-server 8761
launch auth-service 8081
launch data-service 8082
launch analytics-consumer-service 8083
launch api-gateway 8080

step "Starting frontend (Vite on :5173)"
if [ -d frontend ]; then
  ( cd frontend && nohup npm run dev > ../logs/frontend.log 2>&1 & echo "frontend=$!" >> ../"$PID_FILE" )
  ok "frontend starting → http://localhost:5173 (logs/frontend.log)"
else
  err "frontend/ missing — run scripts/bootstrap.sh"
fi

echo ""
echo "============================================================"
echo "  ${G}Platform running${N}"
echo "============================================================"
echo "  Eureka:   http://localhost:8761"
echo "  Gateway:  http://localhost:8080   (all API calls)"
echo "  Frontend: http://localhost:5173"
echo "  Postgres: localhost:${POSTGRES_PORT:-5433}  (auth_db, data_db)"
echo "  SFTP:     localhost:${SFTP_PORT:-2222}"
echo ""
echo "  Stop: bash scripts/stop-all.sh"
echo "============================================================"
