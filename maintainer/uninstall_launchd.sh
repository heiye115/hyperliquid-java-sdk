#!/bin/bash
set -euo pipefail
LABEL="com.heiye115.hyperliquid-maintainer"
PLIST="$HOME/Library/LaunchAgents/${LABEL}.plist"
launchctl bootout "gui/$(id -u)/$LABEL" 2>/dev/null || true
rm -f "$PLIST"
echo "uninstalled: $LABEL (state kept in ~/.local/state/hyperliquid-maintainer)"
