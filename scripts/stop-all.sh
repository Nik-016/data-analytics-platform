#!/usr/bin/env bash
# stop-all.sh — stop all services cleanly (PIDs + port fallback)
# Usage: bash scripts/stop-all.sh [--with-docker]
set -uo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."

G="\033[0;32m"; Y="\033[1;33m"; N="\033[0m"
PID_FILE=".run-pids"

echo "Stopping services ..."
if [ -f "$PID_FILE" ]; then
  while IFS='=' read -r name pid; do
    [ -z "$pid" ] && continue
    if kill -0 "$pid" 2>/dev/null; then
      kill "$pid" 2>/dev/null && printf "${G}✓${N} stopped %s (pid %s)\n" "$name" "$pid"
    fi
  done < "$PID_FILE"
  rm -f "$PID_FILE"
fi
sleep 2

# fallback: kill whatever still listens on the service ports
for port in 8761 8080 8081 8082 8083 5173; do
  pid=$(netstat -ano 2>/dev/null | grep ":$port " | grep LISTENING | awk '{print $NF}' | head -1)
  if [ -n "$pid" ] && [ "$pid" != "0" ]; then
    taskkill //F //PID "$pid" >/dev/null 2>&1 && printf "${G}✓${N} force-killed :%s (pid %s)\n" "$port" "$pid"
  fi
done

if [ "${1:-}" = "--with-docker" ]; then
  docker compose --env-file .env down && printf "${G}✓${N} docker stack stopped\n"
fi
echo "Done."
