#!/usr/bin/env bash
# Checks which Python lane_python in scripts/lane.sh picks, with stand-ins for python3, python and py and nothing else on PATH.
#   ./scripts/test-python-choice.sh
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
work="$(mktemp -d "${TMPDIR:-/tmp}/sinyal python.XXXXXX")"
trap 'rm -r -- "$work"' EXIT
fail=0
stand_in() { # name, kind: none, good, old (fails the version question only), or store (what Windows ships as python3: a message and an error code, whatever is asked)
  case "$2" in
    none) return ;;
    good) printf '#!%s\nexit 0\n' "$BASH" ;;
    old) printf '#!%s\ncase "$*" in *"(3, 8)"*) exit 1 ;; esac\n' "$BASH" ;;
    store) printf '#!%s\necho "Python was not found; run without arguments to install from the Microsoft Store"\nexit 49\n' "$BASH" ;;
  esac > "$bin/$1"
  chmod +x "$bin/$1"
}
check() { # label, kinds of python3, python and py, expected exit code, expected choice or part of the message
  local code=0 got bin
  bin="$(mktemp -d "$work/bin.XXXXXX")"
  stand_in python3 "$2"; stand_in python "$3"; stand_in py "$4"
  # shellcheck disable=SC2016  # expanded by the inner shell
  got="$(PATH="$bin" "$BASH" -c '. "$1" 2>/dev/null; lane_python; echo "${py[*]}"' _ "$here/lane.sh" 2>&1)" || code=$?
  # shellcheck disable=SC2053  # a pattern on purpose
  if [ "$code" = "$5" ] && [[ "$got" = $6 ]]; then echo "ok: $1"; return; fi
  echo "FAIL: $1: exit $code (expected $5), got '$got' (expected '$6')"; fail=1
}
check "python3 works"                       good  good  none 0 "python3"
check "Store shortcut before a real Python" store good  none 0 "python"
check "only the Windows launcher works"     store store good 0 "py -3"
check "an old python3 is passed over"       old   good  none 0 "python"
check "nothing but Store shortcuts"         store store none 2 "lane: no Python 3.8 or later*"
check "no Python at all"                    none  none  none 2 "lane: no Python 3.8 or later*"
[ "$fail" = 0 ] && echo "PYTHON CHOICE PASS: the first Python that really runs, or a clear stop"
exit "$fail"
