#!/usr/bin/env bash
# Starts a packaged or installed Sinyal, waits until it runs, checks that the error log is there and empty, and ends it.
#   ./scripts/start-image.sh PROGRAM DATA_FOLDER
# DATA_FOLDER is where this system keeps Sinyal's data (README.md). It is the real one, so use a throwaway machine or account.
# For Windows (Git Bash) and macOS, where smoke-package.sh cannot run. It proves a start, not what the window looks like.
set -euo pipefail
[ $# = 2 ] && [ -x "$1" ] || { echo "usage: $0 PROGRAM DATA_FOLDER; no such program: ${1:-}" >&2; exit 2; }
log="$2/error.log"
"$1" & pid=$!
for _ in $(seq 1 120); do [ ! -f "$log" ] && kill -0 "$pid" 2>/dev/null || break; sleep 0.5; done
sleep 10   # an error while the window is built comes late
fail=0
kill -0 "$pid" 2>/dev/null || { echo "FAIL: Sinyal ended by itself"; fail=1; }
if [ ! -f "$log" ]; then echo "FAIL: no error log in $2, so Sinyal did not get through its start"; fail=1
elif [ -s "$log" ]; then echo "FAIL: the error log is not empty:"; head -5 "$log"; fail=1; fi
case "$(uname -s)" in MINGW*|MSYS*) taskkill //F //IM Sinyal.exe >/dev/null 2>&1 || true ;; *) kill "$pid" 2>/dev/null || true ;; esac
wait "$pid" 2>/dev/null || true
[ "$fail" = 0 ] && echo "START PASS: $1 ran and logged no error"
exit "$fail"
