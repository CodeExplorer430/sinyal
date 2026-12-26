#!/usr/bin/env bash
# One verification entry point: ./scripts/verify.sh [maintained] [--isolated] [--offline] [--no-display]
#   maintained  the only lane and the default: patched JDK 17, the pinned Maven 3.10.3 wrapper, -Pmaintained (ADR 0011, ADR 0019)
#   --isolated  Maven repository under .mvn/repository-c only
#   --offline   no network (needs a warm cache)
#   --no-display  only the suites that need no display (JUnit tag "display" left out), for a server. A part of the checks:
#               the run with a display, without this option, is the one that counts
# Fails when the log contains any warning, when any expected test report is missing, incomplete, failed or skipped (without
# a display the JavaFX tests skip, so a full run there is not a pass), when the jar has the wrong capability, or
# when package-unix.sh would hand the installer step a wrong app image. Needs Python 3.8 or later.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=lane.sh
. "$here/lane.sh"
case "${1:-}" in ''|--*) lane=maintained ;; *) lane="$1"; shift ;; esac
lane_setup "$lane"
lane_python   # needed after the tests, so a missing one stops here and not then
args=(-B -ntp "${PROFILE[@]}")
reports=(); part=""
for a in "$@"; do
  case "$a" in
    --isolated) args+=("-Dmaven.repo.local=$repo") ;;
    --offline) args+=(-o) ;;
    --no-display) args+=(-DexcludedGroups=display -Dsinyal.scaled.phase=none); reports=(--no-display); part=-no-display
      unset DISPLAY WAYLAND_DISPLAY ;;   # so a suite without its tag skips, and that fails the run
    *) echo "unknown option: $a" >&2; exit 2 ;;
  esac
done
mkdir -p "$root/.tools/logs"
log="$root/.tools/logs/verify-$lane$part.log"
cd "$root"
lane_check_maven
set +e
"${MVN[@]}" "${args[@]}" clean verify 2>&1 | tee "$log"
status=${PIPESTATUS[0]}
set -e
[ "$status" -eq 0 ] || { echo "VERIFY FAILED (exit $status), log: $log" >&2; exit "$status"; }
if grep -n -i -E '\[WARNING\]|^WARNING:|warning:' "$log"; then
  echo "VERIFY NOT CLEAN: warnings found in $log" >&2; exit 1
fi
lane_check_jar
"${py[@]}" -I "$here/check-reports.py" --self-test
"${py[@]}" -I "$here/check-reports.py" ${reports[@]+"${reports[@]}"}
case "$(uname -s)" in Linux|Darwin) "$here/test-python-choice.sh"; "$here/test-package-paths.sh"; "$here/test-check-runtime.sh" ;; esac   # stand-ins need a Unix
result="$(grep -E 'Tests run:.*Skipped' "$log" | tail -1)"
if [ -n "$part" ]; then
  echo "VERIFY PART CLEAN ($lane, without the display suites; the run with a display is the one that counts): $result"
else
  echo "VERIFY CLEAN ($lane): $result"
fi
