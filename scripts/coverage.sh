#!/usr/bin/env bash
# Optional: measures which lines and branches the tests reach, with JaCoCo, in a private nested X server. Linux only.
#   ./scripts/coverage.sh [more Maven arguments, for example -Dtest=PhoneNumberTest]
# Report: target/coverage/index.html, and coverage.csv beside it. A number to look at, not a limit: nothing fails because of it, and
# it is not part of verify.sh. The agent changes classes in memory only, so no jar is built or changed. The runs at 125 to 200 %
# are left out: they repeat one test. Run ./scripts/verify.sh --isolated once before, because Maven works offline here.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=nested-display.sh
. "$here/nested-display.sh"   # stops at once on other systems
# shellcheck source=lane.sh
. "$here/lane.sh"
lane_setup
V=0.8.16   # version, date, checksums and license: docs/baseline.md
tools="$root/.tools/jacoco-$V"; mkdir -p "$tools"
fetch() { # file name, artifact, SHA-256
  [ -f "$tools/$1" ] || curl -fsS -o "$tools/$1" "https://repo.maven.apache.org/maven2/org/jacoco/$2/$V/$1"
  echo "$3  $tools/$1" | sha256sum -c --quiet - || lane_die "$tools/$1 is not the recorded file; delete it and try again"
}
agent="org.jacoco.agent-$V-runtime.jar"; cli="org.jacoco.cli-$V-nodeps.jar"
fetch "$agent" org.jacoco.agent 37ae2f374ad77e85c59c6e5b46565226c3ac3cb460ac19de0bcb844ac2f43e33
fetch "$cli" org.jacoco.cli 1f2a806225623fbd9f53d1ee0e42a6975323de0adebe01c12fc464ed147d756a
code=0
"$here/nested-test.sh" clean test -Dsinyal.scaled.phase=none \
  "-DargLine=\"-javaagent:$tools/$agent=destfile=$root/target/coverage/tests.exec,includes=io.github.codeexplorer430.sinyal.*\"" "$@" || code=$?
[ -f "$root/target/coverage/tests.exec" ] || lane_die "no test ran, so there is nothing to report"
"$JAVA_HOME/bin/java" -jar "$tools/$cli" report "$root/target/coverage/tests.exec" --classfiles "$root/target/classes" \
  --sourcefiles "$root/src/main/java" --html "$root/target/coverage" --csv "$root/target/coverage/coverage.csv" --quiet
awk -F, 'NR > 1 { bm += $6; bc += $7; lm += $8; lc += $9 }
  END { printf "COVERAGE: lines %.1f %% (%d of %d), branches %.1f %% (%d of %d)\n", 100*lc/(lm+lc), lc, lm+lc, 100*bc/(bm+bc), bc, bm+bc }' \
  "$root/target/coverage/coverage.csv"
echo "report: $root/target/coverage/index.html"
[ "$code" = 0 ] || echo "Tests FAILED, so the numbers are not those of a complete run." >&2
exit "$code"
