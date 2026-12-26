#!/bin/bash
# Install the launchd agent that runs the maintainer every 30 minutes.
set -euo pipefail
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
STATE_DIR="${MAINTAINER_STATE_DIR:-$HOME/.local/state/hyperliquid-maintainer}"
LABEL="com.heiye115.hyperliquid-maintainer"
PLIST="$HOME/Library/LaunchAgents/${LABEL}.plist"
INTERVAL="${MAINTAINER_INTERVAL:-1800}"   # seconds; 1800 = 30 min

mkdir -p "$HOME/Library/LaunchAgents" "$STATE_DIR/logs"

if launchctl print "gui/$(id -u)/$LABEL" &>/dev/null; then
  echo "already installed; reinstalling (stop → overwrite → start)"
  launchctl bootout "gui/$(id -u)/$LABEL" 2>/dev/null || true
fi

cat > "$PLIST" << XML
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
  <key>Label</key><string>$LABEL</string>
  <key>ProgramArguments</key>
  <array>
    <string>/bin/bash</string>
    <string>$SCRIPT_DIR/run_once.sh</string>
  </array>
  <key>StartInterval</key><integer>$INTERVAL</integer>
  <key>RunAtLoad</key><false/>
  <key>StandardOutPath</key><string>$STATE_DIR/logs/launchd.out.log</string>
  <key>StandardErrorPath</key><string>$STATE_DIR/logs/launchd.err.log</string>
  <key>EnvironmentVariables</key>
  <dict>
    <key>PATH</key><string>/opt/homebrew/bin:/usr/local/bin:/usr/bin:/bin:/usr/sbin:/sbin</string>
    <key>MAINTAINER_STATE_DIR</key><string>$STATE_DIR</string>
  </dict>
</dict>
</plist>
XML

launchctl bootstrap "gui/$(id -u)" "$PLIST"
launchctl enable "gui/$(id -u)/$LABEL"
launchctl kickstart "gui/$(id -u)/$LABEL"
echo "installed: $PLIST"
echo "state:     $STATE_DIR"
echo "next runs: every $INTERVAL seconds (change with MAINTAINER_INTERVAL=<sec> $0)"
