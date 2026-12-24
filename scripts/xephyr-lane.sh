#!/usr/bin/env bash
# Virtual-display lane: runs verify.sh inside a private nested X server (Xephyr), never touching the real desktop.
# Usage: ./scripts/xephyr-lane.sh historical|patched|maintained [--isolated] [--offline]
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
# shellcheck source=nested-display.sh
. "$root/scripts/nested-display.sh"
nested_display
trap 'kill "$xpid" 2>/dev/null || true' EXIT
echo "virtual display $NDISPLAY (Xephyr), pid $xpid"
env -u WAYLAND_DISPLAY DISPLAY="$NDISPLAY" "$root/scripts/verify.sh" "$@"
