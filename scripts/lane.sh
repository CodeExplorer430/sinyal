#!/usr/bin/env bash
# Sourced by the other scripts. Fails closed if the wrong Maven or JDK would be used, or the jar is not the expected one.
#   lane_setup [maintained]
# Sets: root, jdk, repo, MVN (command array), PROFILE (array), and exports JAVA_HOME/PATH.
# One lane is left: a patched JDK 17.0.x, the pinned wrapper (Maven 3.10.3) and -Pmaintained. The January 2024 lanes
# stay with the tag classic-b2 (ADR 0019).
# shellcheck shell=bash
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MAVEN_ZIP='apache-maven-3.10.3-bin.zip'

lane_die() { echo "lane: $*" >&2; exit 2; }

lane_setup() {
  lane="${1:-maintained}"
  [ "$lane" = maintained ] || lane_die "unknown lane: $lane (historical and patched are in the tag classic-b2)"
  PROFILE=(-Pmaintained)
  jdk="$root/.tools/jdk-17-patched"
  repo="${SINYAL_REPO:-$root/.mvn/repository-c}"   # evidence runs may point at a fresh, empty repository
  if [ ! -x "$jdk/bin/java" ]; then   # other platforms and CI bring their own JDK; its version is checked the same way
    [ -n "${JAVA_HOME:-}" ] || lane_die "missing $jdk - run scripts/fetch-jdks.sh (Linux x64), or set JAVA_HOME to a JDK 17.0.21 or later"
    jdk="$JAVA_HOME"
    if command -v cygpath >/dev/null; then jdk="$(cygpath -u "$jdk")"; fi
  fi
  JAVA_IS="$("$jdk/bin/java" -XshowSettings:properties -version 2>&1 | sed -n 's/^ *java\.version = //p' | tr -d '\r')"
  [[ "$JAVA_IS" =~ ^17\.0\.([0-9]+) ]] && [ "${BASH_REMATCH[1]}" -ge 21 ] \
    || lane_die "Sinyal needs a patched JDK 17 (17.0.21 or later), found '$JAVA_IS' in $jdk"
  export JAVA_HOME="$jdk" PATH="$jdk/bin:$PATH"
  local props="$root/.mvn/wrapper/maven-wrapper.properties"
  grep -q "^distributionUrl=.*/$MAVEN_ZIP\$" "$props" || lane_die "the wrapper is not pinned to $MAVEN_ZIP"
  grep -Eq '^distributionSha256Sum=[0-9a-f]{64}$' "$props" || lane_die "the wrapper has no SHA-256 pin"
  export MAVEN_USER_HOME="$root/.tools/maven-user-home-c"   # this Maven stays inside the project
  mkdir -p "$MAVEN_USER_HOME"
  MVN=("$root/mvnw")
}

# Asks the wrapper which Maven and JDK it really runs, records the answer, and refuses anything but the pinned ones.
lane_check_maven() {
  local want="${MAVEN_ZIP#apache-maven-}" out="$root/.tools/logs/mvn-version-$lane.txt"
  want="${want%-bin.zip}"
  mkdir -p "$root/.tools/logs"
  ( cd "$root" && "${MVN[@]}" -B -ntp -v ) > "$out" 2>&1 || lane_die "the Maven wrapper did not start, see $out"
  grep -q "^Apache Maven $want " "$out" || lane_die "Sinyal needs Maven $want, see $out"
  grep -q "^Java version: $JAVA_IS," "$out" || lane_die "Maven does not run on Java $JAVA_IS, see $out"
}

# Sets py to the first Python 3.8 or later that really runs. Windows ships a python3 that only points to the Microsoft Store.
lane_python() {
  local try
  for try in python3 python 'py -3'; do
    read -r -a py <<<"$try"
    if "${py[@]}" -I -c 'import sys; sys.exit(sys.version_info < (3, 8))' >/dev/null 2>&1; then return; fi
  done
  lane_die "no Python 3.8 or later that runs (tried python3, python and py -3); install one from https://www.python.org/"
}

# The jar of the version in pom.xml, whatever else lies in target/, after checking that it was built with the maintained profile and says so (ADR 0014).
# With "fresh" it must also be newer than every source file. Sets: jar, jar_javafx, jar_gson, jar_slf4j, jar_logback, jar_version.
lane_check_jar() {
  local props version
  version="$(sed -n '/<artifactId>sinyal</{n;s|.*<version>\(.*\)</version>.*|\1|p;}' "$root/pom.xml")"
  [ -n "$version" ] || lane_die "no version of Sinyal found in pom.xml"
  jar="$root/target/sinyal-$version.jar"
  [ -f "$jar" ] || lane_die "no target/sinyal-$version.jar - build first"
  props="$(unzip -p "$jar" io/github/codeexplorer430/sinyal/build.properties | tr -d '\r')" || lane_die "$jar has no build.properties"
  grep -qx "lane=$lane" <<<"$props" || lane_die "$jar was not built with the $lane profile; build again without --skip-build"
  grep -qx "live=true" <<<"$props" || lane_die "$jar has the wrong live capability"
  if [ "${1:-}" = fresh ] && [ -n "$(find "$root/src/main" "$root/pom.xml" -newer "$jar" -type f | head -1)" ]; then
    lane_die "$jar is older than the sources; build again without --skip-build"
  fi
  jar_javafx="$(sed -n 's/^javafx=//p' <<<"$props")"
  jar_gson="$(sed -n 's/^gson=//p' <<<"$props")"
  jar_slf4j="$(sed -n 's/^slf4j=//p' <<<"$props")"
  jar_logback="$(sed -n 's/^logback=//p' <<<"$props")"
  jar_version="$(sed -n 's/^version=//p' <<<"$props")"
}
