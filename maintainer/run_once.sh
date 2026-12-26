#!/bin/bash
# Single maintainer cycle with lock + env loading. Called by launchd or manually.
set -u
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
STATE_DIR="${MAINTAINER_STATE_DIR:-$HOME/.local/state/hyperliquid-maintainer}"
mkdir -p "$STATE_DIR"

# load env.local if present (GITHUB_TOKEN, HYPERLIQUID_TEST_PRIVATE_KEY, ...)
if [ -f "$STATE_DIR/env.local" ]; then
  # shellcheck disable=SC1091
  set -a; . "$STATE_DIR/env.local"; set +a
fi

# owner token var → generic name expected by the maintainer script
if [ -z "${GITHUB_TOKEN:-}" ] && [ -n "${GITHUB_HEIYE115_API_TOKEN:-}" ]; then
  export GITHUB_TOKEN="$GITHUB_HEIYE115_API_TOKEN"
fi

# mkdir-based lock (portable, stale-lock safe via 35-min age check)
LOCK="$STATE_DIR/lock"
if mkdir "$LOCK" 2>/dev/null; then
  echo $$ > "$LOCK/pid"
  trap 'rm -rf "$LOCK"' EXIT
else
  PID="$(cat "$LOCK/pid" 2>/dev/null || echo unknown)"
  if [ -d "$LOCK" ] && [ -n "$(find "$LOCK" -maxdepth 0 -mmin +35 2>/dev/null)" ]; then
    echo "stale lock (held by pid $PID) removed" >&2
    rm -rf "$LOCK"; mkdir "$LOCK"; echo $$ > "$LOCK/pid"
    trap 'rm -rf "$LOCK"' EXIT
  else
    echo "another cycle is running (pid $PID); skipping" >&2
    exit 0
  fi
fi

cd "$SCRIPT_DIR"
# no exec: Python must run as a child so the EXIT trap can release the lock
/usr/bin/python3 ai_maintainer.py run
status=$?
if [ "$status" -gt 1 ]; then
  exit "$status"
fi

# Deterministic triage first, then optionally perform bounded deep work
# (question answers and safe BUG fixes via task branches/PRs).
if [ "${MAINTAINER_DEEP_AI_ENABLED:-true}" = true ]; then
  /usr/bin/python3 deep_ai.py process || status=$?
fi
exit "$status"
