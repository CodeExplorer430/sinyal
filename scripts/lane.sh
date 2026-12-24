#!/usr/bin/env bash
# Sourced by the other scripts. Selects one lane and fails closed if the wrong Maven, JDK or profile would be used.
#   lane_setup historical|patched|maintained
# Sets: root, jdk, repo, MVN (command array), PROFILE (array), and exports JAVA_HOME/PATH.
#   historical  JDK 17.0.10, wrapper 3.2.0 + Maven 3.9.6, historical pins   (approved baseline, unchanged)
#   patched     latest JDK 17.0.x, wrapper 3.2.0 + Maven 3.9.6, historical pins
#   maintained  latest JDK 17.0.x, maintained/ wrapper 3.3.4 + Maven 3.10.3, -Pmaintained   (lane C, post-cutoff on purpose)
# shellcheck shell=bash
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
HIST_MAVEN='apache-maven-3.9.6-bin.zip'
MAINT_MAVEN='apache-maven-3.10.3-bin.zip'

lane_die() { echo "lane: $*" >&2; exit 2; }

lane_setup() {
  lane="${1:?lane name}"
  PROFILE=()
  case "$lane" in
    historical) jdk="$root/.tools/jdk-17.0.10+7"; repo="$root/.mvn/repository" ;;
    patched)    jdk="$root/.tools/jdk-17-patched"; repo="$root/.mvn/repository" ;;
    maintained) jdk="$root/.tools/jdk-17-patched"; repo="$root/.mvn/repository-c"; PROFILE=(-Pmaintained) ;;
    *) lane_die "unknown lane: $lane" ;;
  esac
  repo="${SINYAL_REPO:-$repo}"   # evidence runs may point at a fresh, empty repository
  if [ ! -x "$jdk/bin/java" ]; then   # other platforms and CI bring their own JDK; its version is checked the same way
    [ -n "${JAVA_HOME:-}" ] || lane_die "missing $jdk - run scripts/fetch-jdks.sh (Linux x64), or set JAVA_HOME to a JDK 17"
    jdk="$JAVA_HOME"
    if command -v cygpath >/dev/null; then jdk="$(cygpath -u "$jdk")"; fi
  fi
  JAVA_IS="$("$jdk/bin/java" -XshowSettings:properties -version 2>&1 | sed -n 's/^ *java\.version = //p' | tr -d '\r')"
  if [ "$lane" = historical ]; then
    [ "$JAVA_IS" = 17.0.10 ] || lane_die "lane historical needs JDK 17.0.10 exactly, found '$JAVA_IS' in $jdk"
  else
    [[ "$JAVA_IS" =~ ^17\.0\.([0-9]+) ]] && [ "${BASH_REMATCH[1]}" -ge 21 ] \
      || lane_die "lane $lane needs a patched JDK 17 (17.0.21 or later), found '$JAVA_IS' in $jdk"
  fi
  export JAVA_HOME="$jdk" PATH="$jdk/bin:$PATH"
  if [ "$lane" = maintained ]; then
    local props="$root/maintained/.mvn/wrapper/maven-wrapper.properties"
    grep -q "^distributionUrl=.*/$MAINT_MAVEN\$" "$props" || lane_die "maintained wrapper is not pinned to $MAINT_MAVEN"
    grep -Eq '^distributionSha256Sum=[0-9a-f]{64}$' "$props" || lane_die "maintained wrapper has no SHA-256 pin"
    export MAVEN_USER_HOME="$root/.tools/maven-user-home-c"   # the 3.10 distribution stays inside the project, separate from 3.9.6
    mkdir -p "$MAVEN_USER_HOME"
    MVN=("$root/maintained/mvnw")
  else
    local props="$root/.mvn/wrapper/maven-wrapper.properties"
    grep -q "^distributionUrl=.*/$HIST_MAVEN\$" "$props" || lane_die "the historical wrapper is not Maven 3.9.6; refusing to run lane $lane"
    MVN=("$root/mvnw")
  fi
}

# Asks the wrapper which Maven and JDK it really runs, records the answer, and refuses anything but the lane's own.
lane_check_maven() {
  local want="${HIST_MAVEN}" out="$root/.tools/logs/mvn-version-$lane.txt"
  [ "$lane" = maintained ] && want="$MAINT_MAVEN"
  want="${want#apache-maven-}"; want="${want%-bin.zip}"
  mkdir -p "$root/.tools/logs"
  ( cd "$root" && "${MVN[@]}" -B -ntp -v ) > "$out" 2>&1 || lane_die "the Maven wrapper did not start, see $out"
  grep -q "^Apache Maven $want " "$out" || lane_die "lane $lane needs Maven $want, see $out"
  grep -q "^Java version: $JAVA_IS," "$out" || lane_die "Maven does not run on Java $JAVA_IS, see $out"
}

# The project jar, after checking that it was built for this lane and may do what this lane may do (ADR 0014).
# With "fresh" it must also be newer than every source file. Sets: jar, jar_javafx, jar_gson, jar_version.
lane_check_jar() {
  local props expect=historical live=false
  [ "$lane" = maintained ] && { expect=maintained; live=true; }
  jar="$(ls "$root"/target/sinyal-*-SNAPSHOT.jar 2>/dev/null | head -1)" || true
  [ -n "$jar" ] || lane_die "no jar in target/ - build first"
  props="$(unzip -p "$jar" io/github/codeexplorer430/sinyal/build.properties | tr -d '\r')" || lane_die "$jar has no build.properties"
  grep -qx "lane=$expect" <<<"$props" || lane_die "$jar was not built for lane $lane; build again without --skip-build"
  grep -qx "live=$live" <<<"$props" || lane_die "$jar has the wrong live capability for lane $lane"
  if [ "${1:-}" = fresh ] && [ -n "$(find "$root/src/main" "$root/pom.xml" -newer "$jar" -type f | head -1)" ]; then
    lane_die "$jar is older than the sources; build again without --skip-build"
  fi
  jar_javafx="$(sed -n 's/^javafx=//p' <<<"$props")"
  jar_gson="$(sed -n 's/^gson=//p' <<<"$props")"
  jar_version="$(sed -n 's/^version=//p' <<<"$props")"
}
