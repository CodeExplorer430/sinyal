#!/usr/bin/env bash
# Runs one Maven goal line on lane C inside a private nested X server (Xephyr), so display tests never open windows on the
# real desktop. Example: ./scripts/nested-test.sh test -Dtest=InteractionFlowTest
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=lane.sh
. "$here/lane.sh"
# shellcheck source=nested-display.sh
. "$here/nested-display.sh"
lane_setup maintained
nested_display
trap 'kill "$xpid" 2>/dev/null || true' EXIT
cd "$root"
env -u WAYLAND_DISPLAY DISPLAY="$NDISPLAY" "${MVN[@]}" -B -ntp -o "${PROFILE[@]}" -Dmaven.repo.local="$repo" "$@"
