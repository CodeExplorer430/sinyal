#!/usr/bin/env bash
# Checks what scripts/check-runtime.sh says and returns, with stand-ins for curl and java, so without a network.
#   ./scripts/test-check-runtime.sh
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
work="$(mktemp -d "${TMPDIR:-/tmp}/sinyal runtime.XXXXXX")"
trap 'rm -r -- "$work"' EXIT
bin="$work/.tools/jdk-17-patched/bin"
mkdir -p "$bin" "$work/scripts" "$work/.mvn/wrapper"
cp "$root/scripts/lane.sh" "$root/scripts/check-runtime.sh" "$work/scripts/"
cp "$root/.mvn/wrapper/maven-wrapper.properties" "$work/.mvn/wrapper/"
echo '<javafx.version>21.0.9</javafx.version>' > "$work/pom.xml"
cat > "$bin/java" <<'E2'
#!/usr/bin/env bash
echo "    java.version = 17.0.21.1" >&2
E2
cat > "$bin/curl" <<'E2'
#!/usr/bin/env bash
case "$*" in *adoptium*) list="$JDKS" ;; *) list="$JFXS" ;; esac
[ -n "$list" ] || exit 6
for v in $list; do case "$*" in *adoptium*) echo "  \"openjdk_version\": \"$v\"," ;; *) echo "  <version>$v</version>" ;; esac; done
E2
chmod +x "$bin/java" "$bin/curl"
fail=0
check() { # label, versions at Adoptium, versions at Maven Central, expected exit code, expected answers
  local code=0 got
  got="$(JDKS="$2" JFXS="$3" "$work/scripts/check-runtime.sh" 2>&1)" || code=$?
  if [ "$code" = "$4" ] && [ "$got" = "$5" ]; then echo "ok: $1"; return; fi
  echo "FAIL: $1: exit $code (expected $4), got:"; echo "$got"; fail=1
}
check "both current" "17.0.21+9 17.0.21.1+2" "20.0.2 21.0.8 21.0.9 22-ea+1 25.0.1" 0 $'JDK 17.0.21.1: current\nJavaFX 21.0.9: current'
check "numbers, not text, are compared" "17.0.21.2+1 17.0.9+9" "21.0.10 21.0.9" 1 $'JDK 17.0.21.1: older than 17.0.21.2\nJavaFX 21.0.9: older than 21.0.10'
check "newer here than the list" "17.0.21+9" "21.0.9" 0 $'JDK 17.0.21.1: current (Adoptium lists 17.0.21)\nJavaFX 21.0.9: current'
check "nobody answers" "" "" 3 $'JDK 17.0.21.1: could not ask Adoptium\nJavaFX 21.0.9: could not ask Maven Central'
check "an answer without a version" "html" "21.0.9" 3 $'JDK 17.0.21.1: could not ask Adoptium\nJavaFX 21.0.9: current'
check "older counts more than silent" "" "21.0.10" 1 $'JDK 17.0.21.1: could not ask Adoptium\nJavaFX 21.0.9: older than 21.0.10'
[ "$fail" = 0 ] && echo "RUNTIME CHECK PASS: current, older and no answer are told apart"
exit "$fail"
