#!/usr/bin/env bash
# Checks which app image scripts/package-unix.sh expects and hands to the installer step, for macOS and Linux, on any Unix.
#   ./scripts/test-package-paths.sh
# jpackage names the image Sinyal.app on macOS and Sinyal on Linux. The real script runs in a throwaway copy where uname, java,
# jlink, jpackage and Maven are stand-ins. This proves the paths only, never that a package works on macOS.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
work="$(mktemp -d "${TMPDIR:-/tmp}/sinyal paths.XXXXXX")"
trap 'rm -r -- "$work"' EXIT
p="$work/project"; bin="$p/.tools/jdk-17-patched/bin"; repo="$work/repo"
mkdir -p "$bin" "$p/scripts" "$p/src/main" "$p/target" "$p/packaging/legal" "$p/maintained/.mvn/wrapper" "$repo/com/google/code/gson/gson/1"
cp "$root/scripts/package-unix.sh" "$root/scripts/lane.sh" "$p/scripts/"
cp "$root/maintained/.mvn/wrapper/maven-wrapper.properties" "$p/maintained/.mvn/wrapper/"
touch "$p/pom.xml" "$p/LICENSE" "$repo/com/google/code/gson/gson/1/gson-1.jar"
for m in base graphics controls fxml; do
  mkdir -p "$repo/org/openjfx/javafx-$m/1"
  for os in linux mac mac-aarch64; do touch "$repo/org/openjfx/javafx-$m/1/javafx-$m-1-$os.jar"; done
done
tool() { { echo '#!/usr/bin/env bash'; cat; } > "$1"; chmod +x "$1"; }
tool "$bin/java" <<<'echo "    java.version = 17.0.99" >&2'
tool "$p/maintained/mvnw" <<<'echo "Apache Maven 3.10.3 (stand-in)"; echo "Java version: 17.0.99, vendor: stand-in"'
tool "$bin/uname" <<'E'
case "$1" in -s) echo "$FAKE_OS" ;; -m) echo "$FAKE_CPU" ;; esac
E
tool "$bin/unzip" <<'E'
[ "$1" != -p ] || printf '%s\n' lane=maintained live=true javafx=1 gson=1 version=0.1.0-SNAPSHOT
E
tool "$bin/jlink" <<'E'
while [ $# -gt 0 ]; do [ "$1" != --output ] || mkdir -p "$2/lib" "$2/legal"; shift; done
E
tool "$bin/jpackage" <<'E'
while [ $# -gt 0 ]; do case "$1" in --type) type="$2" ;; --dest) dest="$2" ;; --app-image) image="$2" ;; esac; shift; done
if [ "$type" = app-image ]; then [ -z "$FAKE_IMAGE" ] || mkdir -p "$dest/$FAKE_IMAGE"; exit 0; fi
printf '%s\n' "$type ${image##*/target/package/}" >> "$CALLS"
[ -d "$image" ]
E
touch "$p/target/sinyal-0.1.0-SNAPSHOT.jar"

fail=0
check() { # label, system, CPU, image jpackage makes, expected exit code, expected installer call
  local code=0 got
  export FAKE_OS="$2" FAKE_CPU="$3" FAKE_IMAGE="$4" CALLS="$work/calls"; : > "$CALLS"
  SINYAL_REPO="$repo" "$p/scripts/package-unix.sh" --skip-build --installer > "$work/out" 2>&1 || code=$?
  got="$(cat "$CALLS")"
  if [ "$code" = "$5" ] && [ "$got" = "$6" ]; then echo "ok: $1"; return; fi
  echo "FAIL: $1: exit $code (expected $5), installer got '$got' (expected '$6')"; sed 's/^/    /' "$work/out"; fail=1
}
check "macOS Apple Silicon"      Darwin arm64  Sinyal.app 0 "dmg app/Sinyal.app"
check "macOS Intel"              Darwin x86_64 Sinyal.app 0 "dmg app/Sinyal.app"
check "Linux"                    Linux  x86_64 Sinyal     0 "deb app/Sinyal"
check "macOS, wrong image name"  Darwin arm64  Sinyal     2 ""
check "Linux, no image produced" Linux  x86_64 ""         2 ""
[ "$fail" = 0 ] && echo "PACKAGE PATHS PASS: macOS and Linux image names, and no installer without an image"
exit "$fail"
