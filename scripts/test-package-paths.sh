#!/usr/bin/env bash
# Checks which app image scripts/package-unix.sh expects and hands to the installer step, for macOS and Linux, on any Unix,
# and that it packages the jar of the version in pom.xml, with and without -SNAPSHOT.
#   ./scripts/test-package-paths.sh
# jpackage names the image Sinyal.app on macOS and Sinyal on Linux. The real script runs in a throwaway copy where uname, java,
# jlink, jpackage and Maven are stand-ins. This proves the paths only, never that a package works on macOS.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
work="$(mktemp -d "${TMPDIR:-/tmp}/sinyal paths.XXXXXX")"
trap 'rm -r -- "$work"' EXIT
p="$work/project"; bin="$p/.tools/jdk-17-patched/bin"; repo="$work/repo"
mkdir -p "$bin" "$p/scripts" "$p/src/main" "$p/target" "$p/packaging/legal" "$p/.mvn/wrapper" "$repo/com/google/code/gson/gson/1" \
  "$repo/org/slf4j/slf4j-api/1" "$repo/ch/qos/logback/logback-classic/1" "$repo/ch/qos/logback/logback-core/1"
cp "$root/scripts/package-unix.sh" "$root/scripts/lane.sh" "$p/scripts/"
cp "$root/.mvn/wrapper/maven-wrapper.properties" "$p/.mvn/wrapper/"
touch "$p/LICENSE" "$repo/com/google/code/gson/gson/1/gson-1.jar" "$repo/org/slf4j/slf4j-api/1/slf4j-api-1.jar" \
  "$repo/ch/qos/logback/logback-classic/1/logback-classic-1.jar" "$repo/ch/qos/logback/logback-core/1/logback-core-1.jar"
for m in base graphics controls fxml; do
  mkdir -p "$repo/org/openjfx/javafx-$m/1"
  for os in linux mac mac-aarch64; do touch "$repo/org/openjfx/javafx-$m/1/javafx-$m-1-$os.jar"; done
done
tool() { { echo '#!/usr/bin/env bash'; cat; } > "$1"; chmod +x "$1"; }
tool "$bin/java" <<<'echo "    java.version = 17.0.99" >&2'
tool "$p/mvnw" <<<'echo "Apache Maven 3.10.3 (stand-in)"; echo "Java version: 17.0.99, vendor: stand-in"'
tool "$bin/uname" <<'E'
case "$1" in -s) echo "$FAKE_OS" ;; -m) echo "$FAKE_CPU" ;; esac
E
tool "$bin/unzip" <<'E'
version="${2##*/sinyal-}"
[ "$1" != -p ] || printf '%s\n' lane=maintained live=true javafx=1 gson=1 slf4j=1 logback=1 "version=${version%.jar}"
E
tool "$bin/jlink" <<'E'
while [ $# -gt 0 ]; do [ "$1" != --output ] || mkdir -p "$2/lib" "$2/legal"; shift; done
E
tool "$bin/jpackage" <<'E'
while [ $# -gt 0 ]; do case "$1" in --type) type="$2" ;; --dest) dest="$2" ;; --app-image) image="$2" ;;
  --app-version) version="$2" ;; --linux-app-release) version="$version-$2" ;; esac; shift; done
if [ "$type" = app-image ]; then [ -z "$FAKE_IMAGE" ] || mkdir -p "$dest/$FAKE_IMAGE"; exit 0; fi
printf '%s\n' "$type $version ${image##*/target/package/}" >> "$CALLS"
[ -d "$image" ]
E
project() { # version in pom.xml, versions of the jars in target/
  printf '%s\n' '<artifactId>sinyal</artifactId>' "<version>$1</version>" '<artifactId>other</artifactId>' '<version>9.9.9</version>' > "$p/pom.xml"
  shift
  rm -f -- "$p"/target/*.jar
  for v in "$@"; do touch "$p/target/sinyal-$v.jar"; done
}

fail=0
check() { # label, system, CPU, image jpackage makes, expected exit code, expected installer call
  local code=0 got
  export FAKE_OS="$2" FAKE_CPU="$3" FAKE_IMAGE="$4" CALLS="$work/calls"; : > "$CALLS"
  SINYAL_REPO="$repo" "$p/scripts/package-unix.sh" --skip-build --installer > "$work/out" 2>&1 || code=$?
  got="$(cat "$CALLS")"
  if [ "$code" = "$5" ] && [ "$got" = "$6" ]; then echo "ok: $1"; return; fi
  echo "FAIL: $1: exit $code (expected $5), installer got '$got' (expected '$6')"; sed 's/^/    /' "$work/out"; fail=1
}
project 0.1.0-SNAPSHOT 0.1.0-SNAPSHOT
check "macOS Apple Silicon"      Darwin arm64  Sinyal.app 0 "dmg 1.1.0 app/Sinyal.app"
check "macOS Intel"              Darwin x86_64 Sinyal.app 0 "dmg 1.1.0 app/Sinyal.app"
check "Linux"                    Linux  x86_64 Sinyal     0 "deb 0.1.0-0snapshot app/Sinyal"
check "macOS, wrong image name"  Darwin arm64  Sinyal     2 ""
check "Linux, no image produced" Linux  x86_64 ""         2 ""
project 1.0.0 0.9.0 1.0.0-SNAPSHOT 1.0.0 1.0.1
check "release beside other jars, Linux" Linux  x86_64 Sinyal     0 "deb 1.0.0-1 app/Sinyal"
check "release beside other jars, macOS" Darwin arm64  Sinyal.app 0 "dmg 1.0.0 app/Sinyal.app"
project 1.0.0 1.0.0-SNAPSHOT
check "only a jar of another version"    Linux  x86_64 Sinyal     2 ""
[ "$fail" = 0 ] && echo "PACKAGE PATHS PASS: macOS and Linux image names, no installer without an image, the jar of the version in pom.xml"
exit "$fail"
