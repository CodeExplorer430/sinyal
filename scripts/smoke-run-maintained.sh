#!/usr/bin/env bash
# Starts the real app through scripts/run-maintained.sh inside a private nested X server (Xephyr), from a path that
# contains a space, against a throwaway data folder. Fails if it exits early, writes to stderr or never reaches startup.
#   ./scripts/smoke-run-maintained.sh [seconds] [screenshot.png]
# Needs a repository that already holds the launcher plugins (SMOKE_REPO_NAME=<dir under .mvn>, default repository-c after a
# first scripts/run-maintained.sh). Uses Maven offline; nothing is downloaded.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
secs="${1:-40}"; shot="${2:-}"
# shellcheck source=nested-display.sh
. "$root/scripts/nested-display.sh"
work="$(mktemp -d "${TMPDIR:-/tmp}/sinyal run.XXXXXX")"
ln -s "$root" "$work/project link"
nested_display 1280x800
cleanup() { kill "${pid:-0}" "$xpid" 2>/dev/null || true; [ -n "${work:-}" ] && [ -d "$work" ] && rm -r -- "$work" 2>/dev/null || true; }
trap cleanup EXIT
# The repository path goes through the same link, so the module path itself contains a space.
export SINYAL_REPO="$work/project link/.mvn/${SMOKE_REPO_NAME:-repository-c}"
env -u WAYLAND_DISPLAY DISPLAY="$NDISPLAY" XDG_DATA_HOME="$work/unused" "$work/project link/scripts/run-maintained.sh" --offline \
    --data-dir "$work/my data" \
    2>"$work/stderr.txt" >"$work/stdout.txt" &
pid=$!
sleep "$secs"
fail=0
if kill -0 "$pid" 2>/dev/null; then
  [ -z "$shot" ] || import -display "$NDISPLAY" -window root "$shot"
else
  echo "FAIL: exited early, its last output:"; tail -5 "$work/stdout.txt"; fail=1
fi
[ ! -s "$work/stderr.txt" ] || { echo "FAIL: stderr not empty:"; head -5 "$work/stderr.txt"; fail=1; }
[ -f "$work/my data/sinyal.lock" ] || { echo "FAIL: --data-dir was not used (or the app did not reach startup)"; fail=1; }
[ -f "$work/my data/error.log" ] && [ ! -s "$work/my data/error.log" ] || { echo "FAIL: the error log is missing or not empty"; fail=1; }
[ ! -e "$work/unused" ] || { echo "FAIL: the default data folder was touched"; fail=1; }
[ "$fail" = 0 ] && echo "SMOKE PASS: launcher ran $secs s from a path with a space and used --data-dir, in a nested display"
exit "$fail"
