#!/bin/bash
# Show maintainer status: schedule, last runs, latest report.
set -euo pipefail
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
STATE_DIR="${MAINTAINER_STATE_DIR:-$HOME/.local/state/hyperliquid-maintainer}"
LABEL="com.heiye115.hyperliquid-maintainer"
echo "== schedule =="
launchctl print "gui/$(id -u)/$LABEL" 2>/dev/null | grep -E "state|program|run interval" || echo "not installed"
echo; echo "== recent runs (script status) =="
(cd "$SCRIPT_DIR" && /usr/bin/python3 ai_maintainer.py status)
echo; echo "== latest report =="
cat "$STATE_DIR/reports/latest.md" 2>/dev/null || echo "(no report yet)"
