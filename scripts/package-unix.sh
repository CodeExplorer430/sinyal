#!/usr/bin/env bash
# Builds a self-contained Sinyal app image (and a .deb on Linux, a .dmg on macOS) with jlink + jpackage.
#   ./scripts/package-unix.sh [--installer] [--skip-build]
# Needs a JDK 17.0.21 or later (the one in .tools is used when present; otherwise JAVA_HOME). The image carries its own runtime.
# Versions come from the jar itself; --skip-build refuses a jar of another build or one older than the sources.
# Linux: VERIFIED on Ubuntu 24.04 x86_64 only; on ARM only the choice of the JavaFX files is tested, with stand-ins.
# macOS: written, NOT VERIFIED (needs a Mac). Output: target/package/.
# Not done on purpose: code signing, notarization, auto-update. An unsigned macOS app triggers Gatekeeper warnings.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
case "$(uname -s)" in
  Linux) os=linux; native='*.so'; icon="$root/packaging/icons/sinyal-256.png"; type=deb ;;
  Darwin) os=mac; native='*.dylib'; icon="$root/packaging/icons/sinyal.icns"; type=dmg ;;
  *) echo 'This script does not work on Windows. In PowerShell: powershell -ExecutionPolicy Bypass -File scripts\package-windows.ps1' >&2; exit 2 ;;
esac
case "$(uname -m)" in arm64|aarch64) os="$os-aarch64" ;; esac   # as in the names of the JavaFX files
installer=0; build=1
while [ $# -gt 0 ]; do
  case "$1" in
    --installer) installer=1 ;;
    --skip-build) build=0 ;;
    *) echo "unknown option: $1" >&2; exit 2 ;;
  esac
  shift
done
here="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=lane.sh
. "$here/lane.sh"
lane_setup
[ -x "$jdk/bin/jlink" ] || lane_die "no jlink in $jdk"
lane_check_maven
if [ "$build" = 1 ]; then
  ( cd "$root" && "${MVN[@]}" -B -ntp "${PROFILE[@]}" -Dmaven.repo.local="$repo" clean package -DskipTests )
fi
lane_check_jar fresh
jfx="$jar_javafx"; gson="$jar_gson"
version="${jar_version%-SNAPSHOT}"   # jpackage takes numbers only; the snapshot mark goes into the .deb release field
# jpackage on macOS refuses a version that starts with 0, so 0.1.0 becomes 1.1.0 in the bundle only. Private tests only (ADR 0016).
if [ "$type" = dmg ] && [[ "$version" == 0.* ]]; then version="1.${version#0.}"; echo "macOS bundle version: $version (Sinyal ${jar_version})"; fi
maintainer="Miguel Harvey N. Velasco"   # Debian shows vendor and address together as the maintainer
out="$root/target/package"; mods="$out/mods"; mkdir -p "$out"
# The temp directories below belong to this script and are created fresh each run.
rm -rf -- "$mods" "$out/runtime" "$out/app" 2>/dev/null || true
mkdir -p "$mods"
cp "$jar" "$mods/"
for m in base graphics controls fxml; do
  jar="$repo/org/openjfx/javafx-$m/$jfx/javafx-$m-$jfx-$os.jar"
  [ -f "$jar" ] || { echo "Missing $jar. Build once with the project's Maven repository." >&2; exit 2; }
  cp "$jar" "$mods/"
done
cp "$repo/com/google/code/gson/gson/$gson/gson-$gson.jar" "$mods/"
cp "$repo/org/slf4j/slf4j-api/$jar_slf4j/slf4j-api-$jar_slf4j.jar" "$mods/"
for m in classic core; do cp "$repo/ch/qos/logback/logback-$m/$jar_logback/logback-$m-$jar_logback.jar" "$mods/"; done
# jdk.crypto.ec is a service provider that jlink does not find by itself. Without it the image cannot use elliptic-curve
# TLS, which most servers need (scripts/check-image-tls.sh proves both).
jlink --module-path "$JAVA_HOME/jmods:$mods" --add-modules sinyal,jdk.crypto.ec --output "$out/runtime" \
      --strip-debug --no-header-files --no-man-pages --compress=2
# jlink copies only the JDK's own license texts, and most of the jars carry none.
cp -R "$root/packaging/legal/." "$out/runtime/legal/"
mkdir -p "$out/runtime/legal/sinyal"; cp "$root/LICENSE" "$out/runtime/legal/sinyal/"
# JavaFX loads its native libraries from the runtime's lib directory; jlink copies them only from jmods, not from Maven jars.
for jar in "$mods"/javafx-*.jar; do unzip -o -q -j "$jar" "$native" -d "$out/runtime/lib" 2>/dev/null || true; done
jpackage --type app-image --name Sinyal --app-version "$version" --dest "$out/app" \
         --module sinyal/io.github.codeexplorer430.sinyal.app.SinyalApp --module-path "$mods" \
         --runtime-image "$out/runtime" --icon "$icon" --vendor "$maintainer" \
         --description "Cross-platform JavaFX SMS client with an offline simulator"
image="$out/app/Sinyal"
if [ "$type" = dmg ]; then image="$image.app"; fi
[ -d "$image" ] || lane_die "jpackage did not produce the expected app image: $image"
echo "app image: $image"
if [ "$installer" = 1 ]; then
  extra=(--vendor "$maintainer" --description "Cross-platform JavaFX SMS client with an offline simulator")
  [ "$type" = deb ] && extra+=(--linux-package-name sinyal --linux-shortcut --linux-menu-group Utility \
                              --linux-app-release "$([ "$version" = "$jar_version" ] && echo 1 || echo 0snapshot)" \
                              --linux-deb-maintainer miguel.velasco.dev@gmail.com \
                              --copyright "Copyright (c) 2026 $maintainer" --license-file "$root/LICENSE" \
                              --about-url https://github.com/CodeExplorer430)
  jpackage --type "$type" --name Sinyal --app-version "$version" --dest "$out/installer" --app-image "$image" "${extra[@]}"
  echo "installer: $out/installer"
fi
