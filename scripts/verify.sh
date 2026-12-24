#!/usr/bin/env bash
# One verification entry point: ./scripts/verify.sh [historical|patched|maintained] [--isolated] [--offline]
#   historical  JDK 17.0.10 (the January 2024 reference runtime; no real data)
#   patched     latest 17.0.x security build, historical dependency pins
#   maintained  patched JDK + maintained pins + its own Maven 3.10.3 wrapper (post-cutoff; ADR 0007, ADR 0011). Repository .mvn/repository-c.
#   --isolated  Maven repository under .mvn/ only (the wrapper still caches Maven itself in ~/.m2/wrapper)
#   --offline   no network (needs a warm cache)
# Fails when the log contains any warning, when any expected test report is missing, incomplete, failed or skipped (without
# a display the JavaFX tests skip, so that run is a diagnostic and not a pass), when the jar has the wrong capability, or
# when package-unix.sh would hand the installer step a wrong app image.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=lane.sh
. "$here/lane.sh"
lane="${1:-historical}"; shift || true
lane_setup "$lane"
args=(-B -ntp ${PROFILE[@]+"${PROFILE[@]}"})
for a in "$@"; do
  case "$a" in
    --isolated) args+=("-Dmaven.repo.local=$repo") ;;
    --offline) args+=(-o) ;;
    *) echo "unknown option: $a" >&2; exit 2 ;;
  esac
done
mkdir -p "$root/.tools/logs"
log="$root/.tools/logs/verify-$lane.log"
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
py="$(command -v python3 || command -v python)"
"$py" -I "$here/check-reports.py" --self-test
"$py" -I "$here/check-reports.py" "$lane"
case "$(uname -s)" in Linux|Darwin) "$here/test-package-paths.sh" ;; esac   # Windows has its own packaging script
echo "VERIFY CLEAN ($lane): $(grep -E 'Tests run:.*Skipped' "$log" | tail -1)"
