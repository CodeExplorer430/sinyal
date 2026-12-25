#!/usr/bin/env bash
# Asks whether the JDK and the JavaFX that a package would carry are the newest patches of their lines: Java 17 at Adoptium,
# JavaFX 21 at Maven Central. A step before a release (packaging/README.md), not part of verify.sh, which must work offline.
#   ./scripts/check-runtime.sh
# Exit code: 0 both current, 1 one is older, 3 one could not be asked. Only public version lists are read.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=lane.sh
. "$here/lane.sh"
lane_setup
ask() { curl -fsS --max-time 30 "$1" || true; }
newest() { sort -t. -k1,1n -k2,2n -k3,3n -k4,4n | tail -1; }   # sort -V is missing on some systems
old=0; silent=0
compare() { # name, version here, newest version or nothing, who was asked
  if [ -z "$3" ]; then echo "$1 $2: could not ask $4"; silent=1
  elif [ "$2" = "$3" ]; then echo "$1 $2: current"
  elif [ "$(printf '%s\n' "$2" "$3" | newest)" = "$3" ]; then echo "$1 $2: older than $3"; old=1
  else echo "$1 $2: current ($4 lists $3)"; fi
}
jdk_newest="$(ask 'https://api.adoptium.net/v3/info/release_versions?version=%5B17,18)&release_type=ga&vendor=eclipse&image_type=jdk&page_size=20' \
  | sed -n 's/.*"openjdk_version" *: *"\(17\.[0-9.]*\).*/\1/p' | newest)"
jfx_newest="$(ask https://repo.maven.apache.org/maven2/org/openjfx/javafx-base/maven-metadata.xml \
  | sed -n 's|.*<version>\(21\.[0-9.]*\)</version>.*|\1|p' | newest)"
compare JDK "$JAVA_IS" "$jdk_newest" Adoptium
compare JavaFX "$(sed -n 's|.*<javafx.version>\(.*\)</javafx.version>.*|\1|p' "$root/pom.xml")" "$jfx_newest" "Maven Central"
[ "$old" = 0 ] || exit 1
[ "$silent" = 0 ] || exit 3
