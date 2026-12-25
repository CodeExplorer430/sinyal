#!/usr/bin/env bash
# Sourced. nested_display [WxH] starts a private nested X server (Xephyr) and sets NDISPLAY and xpid, so nothing opens on
# the real desktop. The caller stops it: trap 'kill "$xpid" 2>/dev/null || true' EXIT
# Xvfb would be the usual tool; where it is missing, installing it is a global change, so Xephyr stands in.
# shellcheck shell=bash
[ "$(uname -s)" = Linux ] || { echo "Nested displays work on Linux only. Elsewhere: scripts/verify.sh for the tests, packaging/test-plan.md for a package." >&2; exit 2; }
nested_display() {
  command -v Xephyr >/dev/null || { echo "Xephyr not found: BLOCKED" >&2; exit 3; }
  local n=90 log
  while [ -e "/tmp/.X11-unix/X$n" ] || [ -e "/tmp/.X$n-lock" ]; do n=$((n + 1)); done
  mkdir -p "$root/.tools/logs"; log="$root/.tools/logs/xephyr-$n.log"
  Xephyr ":$n" -screen "${1:-1920x1080}" -nolisten tcp -noreset >"$log" 2>&1 &
  xpid=$!
  NDISPLAY=":$n"
  for _ in $(seq 1 50); do xdpyinfo -display "$NDISPLAY" >/dev/null 2>&1 && return; sleep 0.1; done
  echo "Xephyr did not start, see $log" >&2; exit 3
}
