#!/usr/bin/env bash
# One-command end-to-end verification and evidence build for the OBS Credit Interest engine.
#
# Starts the packaged Spring Boot engine with the fresh in-memory "evidence" profile and the
# Vite console, then runs every golden suite, restarting the engine between stateful suites:
#
#   1. UI golden screenshots/verdicts      frontend/e2e/ui_golden.mjs        -> 38 PNGs
#   2. REST golden assertions              tools/api_golden.py              -> 34 checks
#   3. 26-case workbook API runner         tools/run_workbook_26.py        -> 26 cases
#   4. 26-case workbook UI capture         frontend/e2e/workbook_26_ui.mjs -> 26 PNGs
#   5. Workbook builders                   tools/build_report.py, tools/build_workbook_26_report.py
#
# Prerequisites: built engine jar, frontend/node_modules, Chromium for Playwright, Python with
# openpyxl + Pillow.
#
# Usage:
#   tools/run_e2e.sh                       # ports 8091 + 5180
#   API_PORT=8094 CONSOLE_PORT=5182 tools/run_e2e.sh
#   API_URL=http://localhost:8094 CONSOLE_URL=http://localhost:5182 tools/run_e2e.sh  # external servers
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
API_PORT="${API_PORT:-8091}"
CONSOLE_PORT="${CONSOLE_PORT:-5180}"
if [[ -n "${API_URL:-}" || -n "${CONSOLE_URL:-}" ]]; then
  # Externally managed servers: use the supplied URLs and do not spawn anything.
  API_URL="${API_URL:-http://localhost:8091}"
  CONSOLE_URL="${CONSOLE_URL:-http://localhost:5180}"
  LOCAL_SERVERS=0
else
  API_URL="http://localhost:${API_PORT}"
  CONSOLE_URL="http://localhost:${CONSOLE_PORT}"
  LOCAL_SERVERS=1
fi
JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk}"
JAVA_BIN="java"
[[ -x "${JAVA_HOME}/bin/java" ]] && JAVA_BIN="${JAVA_HOME}/bin/java"
JAR="${ROOT}/backend/target/interest-engine-1.0.0.jar"
LOG_DIR="$(mktemp -d "${TMPDIR:-/tmp}/obs-e2e.XXXXXX")"
ENGINE_PID=""
CONSOLE_PID=""

cleanup() {
  [[ -n "${ENGINE_PID}" ]] && kill "${ENGINE_PID}" 2>/dev/null || true
  [[ -n "${CONSOLE_PID}" ]] && kill "${CONSOLE_PID}" 2>/dev/null || true
  wait 2>/dev/null || true
}
trap cleanup EXIT

log() { printf '\n== %s\n' "$*"; }

port_busy() {
  lsof -nP -iTCP:"$1" -sTCP:LISTEN >/dev/null 2>&1
}

wait_http() {
  local url="$1"
  for _ in $(seq 1 40); do
    curl -sf --max-time 2 "$url" >/dev/null 2>&1 && return 0
    sleep 1
  done
  echo "Timed out waiting for ${url}" >&2
  return 1
}

start_engine() {
  if [[ -n "${ENGINE_PID}" ]]; then
    kill "${ENGINE_PID}" 2>/dev/null || true
    wait "${ENGINE_PID}" 2>/dev/null || true
    ENGINE_PID=""
  fi
  "${JAVA_BIN}" -jar "${JAR}" --server.port="${API_PORT}" --spring.profiles.active=evidence \
    >"${LOG_DIR}/engine.log" 2>&1 &
  ENGINE_PID=$!
  wait_http "${API_URL}/api/v1/health"
}

# --- preflight ---------------------------------------------------------------
if [[ ! -f "${JAR}" ]]; then
  log "Building backend jar"
  (cd "${ROOT}/backend" && JAVA_HOME="${JAVA_HOME}" mvn -q -DskipTests package)
fi
if [[ ! -d "${ROOT}/frontend/node_modules" ]]; then
  log "Installing frontend dependencies"
  (cd "${ROOT}/frontend" && npm install)
fi

if [[ "${LOCAL_SERVERS}" == "1" ]]; then
  if port_busy "${API_PORT}"; then
    echo "Port ${API_PORT} is already in use. Set API_PORT to a free port." >&2
    exit 1
  fi
  if port_busy "${CONSOLE_PORT}"; then
    echo "Port ${CONSOLE_PORT} is already in use. Set CONSOLE_PORT to a free port." >&2
    exit 1
  fi

  log "Starting console on ${CONSOLE_URL}"
  (cd "${ROOT}/frontend" && VITE_API_BASE="${API_URL}" npx vite --port "${CONSOLE_PORT}" --strictPort \
    >"${LOG_DIR}/console.log" 2>&1) &
  CONSOLE_PID=$!
  wait_http "${CONSOLE_URL}"
fi

log "1/5 UI golden screenshots and verdicts"
[[ "${LOCAL_SERVERS}" == "1" ]] && start_engine
(cd "${ROOT}/frontend" && CONSOLE_URL="${CONSOLE_URL}" API_URL="${API_URL}" node e2e/ui_golden.mjs)

log "2/5 REST golden assertions (fresh engine)"
[[ "${LOCAL_SERVERS}" == "1" ]] && start_engine
(cd "${ROOT}" && API_URL="${API_URL}" python3 tools/api_golden.py)

log "3/5 26-case workbook API runner (fresh engine)"
[[ "${LOCAL_SERVERS}" == "1" ]] && start_engine
(cd "${ROOT}" && API_URL="${API_URL}" python3 tools/run_workbook_26.py)

log "4/5 26-case workbook UI screenshots (fresh engine)"
[[ "${LOCAL_SERVERS}" == "1" ]] && start_engine
(cd "${ROOT}" && CONSOLE_URL="${CONSOLE_URL}" API_URL="${API_URL}" node frontend/e2e/workbook_26_ui.mjs)

log "5/5 Building Excel evidence workbooks"
(cd "${ROOT}" && python3 tools/build_report.py && python3 tools/build_workbook_26_report.py)

log "Done. Logs in ${LOG_DIR}"
