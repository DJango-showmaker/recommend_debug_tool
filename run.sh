#!/bin/bash
set -euo pipefail

log() {
  echo "[$(date '+%Y-%m-%d %H:%M:%S')] $*" >&2
}

fatal() {
  log "[FATAL] $*"
  exit 1
}

SCRIPT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
APP_ROOT="${APP_ROOT:-$SCRIPT_ROOT}"
VENV_DIR="${VENV_DIR:-/opt/venv}"
HERMES_HOME="${HERMES_HOME:-/home/export/hermes-home}"
LOG_DIR="${LOG_DIR:-/export/Logs}"
DASHBOARD_LOG="${DASHBOARD_LOG:-$LOG_DIR/dashboard.log}"
HOST="${HOST:-0.0.0.0}"
PORT="${PORT:-8080}"
INSECURE="${INSECURE:-1}"
CONFIG_TEMPLATE_DIR="${CONFIG_TEMPLATE_DIR:-}"
HEALTHCHECK_RETRIES="${HEALTHCHECK_RETRIES:-30}"
HEALTHCHECK_INTERVAL="${HEALTHCHECK_INTERVAL:-2}"
PYTHON_BIN="${PYTHON_BIN:-$VENV_DIR/bin/python}"
MODEL_CONTEXT_LENGTH="${MODEL_CONTEXT_LENGTH:-256000}"
RUN_FOREGROUND="${RUN_FOREGROUND:-}"

PROJECT_DIR="$APP_ROOT"
if [ -d "$APP_ROOT/hermes-agent" ] && [ -f "$APP_ROOT/hermes-agent/hermes_cli/main.py" ]; then
  PROJECT_DIR="$APP_ROOT/hermes-agent"
elif [ -f "$APP_ROOT/hermes_cli/main.py" ]; then
  PROJECT_DIR="$APP_ROOT"
else
  fatal "Cannot locate Hermes project directory under APP_ROOT=$APP_ROOT"
fi

if [ -z "$CONFIG_TEMPLATE_DIR" ]; then
  CONFIG_TEMPLATE_DIR="$PROJECT_DIR/deploy/hermes-home"
fi

mkdir -p "$HERMES_HOME" "$LOG_DIR"
mkdir -p "$(dirname "$DASHBOARD_LOG")"

configure_log_dir_link() {
  local hermes_logs="$HERMES_HOME/logs"
  local target_logs="$LOG_DIR"
  local stamp
  stamp="$(date '+%Y%m%d%H%M%S')"

  mkdir -p "$target_logs"

  if [ -L "$hermes_logs" ]; then
    local current_target
    current_target="$(readlink "$hermes_logs" || true)"
    if [ "$current_target" = "$target_logs" ]; then
      log "Hermes internal logs already linked to $target_logs"
      return
    fi
    rm "$hermes_logs"
    ln -s "$target_logs" "$hermes_logs"
    log "Updated Hermes internal logs link: $hermes_logs -> $target_logs"
    return
  fi

  if [ -d "$hermes_logs" ]; then
    if [ "$(cd "$hermes_logs" && pwd -P)" = "$(cd "$target_logs" && pwd -P)" ]; then
      log "Hermes internal logs already resolve to $target_logs"
      return
    fi
    shopt -s nullglob dotglob
    local entries=("$hermes_logs"/*)
    shopt -u nullglob dotglob
    for entry in "${entries[@]}"; do
      local base
      base="$(basename "$entry")"
      if [ -e "$target_logs/$base" ]; then
        mv "$entry" "$target_logs/$base.migrated.$stamp"
      else
        mv "$entry" "$target_logs/"
      fi
    done
    rmdir "$hermes_logs"
    ln -s "$target_logs" "$hermes_logs"
    log "Migrated Hermes internal logs to $target_logs and linked $hermes_logs"
    return
  fi

  ln -s "$target_logs" "$hermes_logs"
  log "Linked Hermes internal logs: $hermes_logs -> $target_logs"
}

configure_log_dir_link

export HERMES_HOME
export HERMES_DASHBOARD_SESSION_TOKEN="${HERMES_DASHBOARD_SESSION_TOKEN:-test-token}"
export PATH="$VENV_DIR/bin:$PATH"
export PYTHONPATH="$PROJECT_DIR${PYTHONPATH:+:$PYTHONPATH}"

if [ ! -d "$APP_ROOT" ]; then
  fatal "APP_ROOT does not exist: $APP_ROOT"
fi

if [ ! -x "$PYTHON_BIN" ]; then
  fatal "Python runtime not found: $PYTHON_BIN. Build the image with the preinstalled Hermes environment first."
fi

cd "$PROJECT_DIR"

if ! "$PYTHON_BIN" -c "import hermes_cli.main" >/dev/null 2>&1; then
  fatal "Cannot import hermes_cli.main with $PYTHON_BIN. The image runtime is incomplete; rebuild the image dependencies."
fi

seed_file_if_missing() {
  local src="$1"
  local dst="$2"
  if [ -f "$src" ] && [ ! -f "$dst" ]; then
    cp "$src" "$dst"
    log "Seeded $(basename "$dst") from template: $src"
  fi
}

if [ -d "$CONFIG_TEMPLATE_DIR" ]; then
  seed_file_if_missing "$CONFIG_TEMPLATE_DIR/config.yaml" "$HERMES_HOME/config.yaml"
  seed_file_if_missing "$CONFIG_TEMPLATE_DIR/.env" "$HERMES_HOME/.env"
  seed_file_if_missing "$CONFIG_TEMPLATE_DIR/SOUL.md" "$HERMES_HOME/SOUL.md"
fi

if [ ! -f "$HERMES_HOME/config.yaml" ]; then
  fatal "Missing $HERMES_HOME/config.yaml. Sync your Hermes config into HERMES_HOME or provide CONFIG_TEMPLATE_DIR; run.sh no longer creates a fallback config."
fi

ensure_model_context_length() {
  local config_path="$HERMES_HOME/config.yaml"
  "$PYTHON_BIN" - "$config_path" "$MODEL_CONTEXT_LENGTH" <<'PY'
import sys
from pathlib import Path

import yaml

config_path = Path(sys.argv[1])
context_length = int(sys.argv[2])
data = yaml.safe_load(config_path.read_text(encoding="utf-8")) or {}
if not isinstance(data, dict):
    raise SystemExit(f"config root must be a mapping: {config_path}")

model_cfg = data.get("model")
changed = False

if isinstance(model_cfg, dict):
    current = model_cfg.get("context_length")
    if current in (None, "", 0):
        model_cfg["context_length"] = context_length
        changed = True
elif isinstance(model_cfg, str):
    data["model"] = {
        "default": model_cfg,
        "context_length": context_length,
    }
    changed = True
elif model_cfg is None:
    data["model"] = {"context_length": context_length}
    changed = True
else:
    raise SystemExit(f"unsupported model config type: {type(model_cfg).__name__}")

if changed:
    config_path.write_text(
        yaml.safe_dump(data, sort_keys=False, allow_unicode=True),
        encoding="utf-8",
    )
PY
  log "Ensured model.context_length in $config_path is set to $MODEL_CONTEXT_LENGTH when missing"
}

ensure_model_context_length

if [ -f "$HERMES_HOME/.env" ]; then
  chmod 600 "$HERMES_HOME/.env" || true
else
  log "No .env found at $HERMES_HOME/.env; continuing with process environment and config.yaml only"
fi

if [ ! -f "$HERMES_HOME/SOUL.md" ]; then
  log "No SOUL.md found at $HERMES_HOME/SOUL.md; Hermes will use its built-in/default identity behavior"
fi

CMD=("$PYTHON_BIN" -m hermes_cli.main dashboard --host "$HOST" --port "$PORT" --no-open --skip-build)
if [ "$INSECURE" = "1" ] || [ "$INSECURE" = "true" ]; then
  CMD+=(--insecure)
fi

log "SCRIPT_ROOT=$SCRIPT_ROOT"
log "APP_ROOT=$APP_ROOT"
log "PROJECT_DIR=$PROJECT_DIR"
log "VENV_DIR=$VENV_DIR"
log "PYTHON_BIN=$PYTHON_BIN"
log "HERMES_HOME=$HERMES_HOME"
log "LOG_DIR=$LOG_DIR"
log "DASHBOARD_LOG=$DASHBOARD_LOG"
log "MODEL_CONTEXT_LENGTH=$MODEL_CONTEXT_LENGTH"
log "CONFIG_TEMPLATE_DIR=$CONFIG_TEMPLATE_DIR"
log "Starting Hermes dashboard on http://$HOST:$PORT"

if [ -z "$RUN_FOREGROUND" ]; then
  if [ -n "${JDOS_ENV:-}" ] || [ -n "${KUBERNETES_SERVICE_HOST:-}" ] || [ -f "/.dockerenv" ]; then
    RUN_FOREGROUND="1"
  else
    RUN_FOREGROUND="0"
  fi
fi

if [ "$RUN_FOREGROUND" = "1" ] || [ "$RUN_FOREGROUND" = "true" ]; then
  log "Running Hermes dashboard in foreground mode"
  log "Dashboard log: $DASHBOARD_LOG"
  exec >> "$DASHBOARD_LOG" 2>&1
  exec "${CMD[@]}"
fi

PID_FILE="$LOG_DIR/dashboard.pid"

if [ -f "$PID_FILE" ]; then
  old_pid="$(cat "$PID_FILE" 2>/dev/null || true)"
  if [ -n "$old_pid" ] && kill -0 "$old_pid" >/dev/null 2>&1; then
    fatal "Hermes dashboard already running with pid $old_pid"
  fi
fi

nohup "${CMD[@]}" >> "$DASHBOARD_LOG" 2>&1 &
dashboard_pid="$!"
echo "$dashboard_pid" > "$PID_FILE"
log "Dashboard started with pid $dashboard_pid"

health_url="http://127.0.0.1:$PORT/api/status"
for ((i=1; i<=HEALTHCHECK_RETRIES; i++)); do
  if curl -fsS "$health_url" >/dev/null 2>&1; then
    log "Healthcheck passed: $health_url"
    log "Dashboard log: $DASHBOARD_LOG"
    exit 0
  fi
  if ! kill -0 "$dashboard_pid" >/dev/null 2>&1; then
    fatal "Dashboard process exited early. Check log: $DASHBOARD_LOG"
  fi
  sleep "$HEALTHCHECK_INTERVAL"
done

fatal "Healthcheck timed out after $HEALTHCHECK_RETRIES attempts. Check log: $DASHBOARD_LOG"
