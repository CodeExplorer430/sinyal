#!/usr/bin/env bash
# Runs Sinyal with a plain `java --module-path ... --module sinyal/<main class>` command.
#   ./scripts/run-maintained.sh [--data-dir DIR] [--skip-build] [--offline] [--print]
# Builds the jar, asks Maven (dependency:build-classpath) for the exact runtime module path, checks the entry
# point exists in the jar, then starts the JVM with an argument array. --print shows the command and exits.
# Needs a display. Data goes to the normal per-user folder; --data-dir uses another one (created when missing).
set -euo pipefail
case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) printf '%s\n' 'This script does not work on Windows, not in Git Bash either. In PowerShell: powershell -ExecutionPolicy Bypass -File scripts\run-maintained.ps1' >&2; exit 2 ;; esac
here="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=lane.sh
. "$here/lane.sh"
lane_setup
build=1; offline=(); print=0; jvm=()
while [ $# -gt 0 ]; do
  case "$1" in
    --skip-build) build=0 ;;
    --offline) offline=(-o) ;;
    --print) print=1 ;;
    --data-dir)
      [ -n "${2:-}" ] || { echo "--data-dir needs a folder" >&2; exit 2; }
      case "$2" in -*|*[[:cntrl:]]*) echo "--data-dir: not a folder name: $2" >&2; exit 2 ;; esac
      [ ! -e "$2" ] || [ -d "$2" ] || { echo "--data-dir: $2 exists and is not a folder" >&2; exit 2; }
      case "$2" in /*) dir="$2" ;; *) dir="$PWD/$2" ;; esac
      jvm+=("-Dsinyal.data.dir=$dir"); shift ;;
    --|-D*) echo "Sinyal takes no arguments, and Java options such as -D have no effect after the module name." >&2
      echo "For another data folder use: --data-dir DIR" >&2; exit 2 ;;
    *) echo "unknown option: $1" >&2; exit 2 ;;
  esac
  shift
done
cd "$root"
out="$root/target/run"; mkdir -p "$out"
mod="$(sed -n 's|.*<main.module>\(.*\)</main.module>.*|\1|p' pom.xml | head -1)"
cls="$(sed -n 's|.*<main.class>\(.*\)</main.class>.*|\1|p' pom.xml | head -1)"
[ -n "$mod" ] && [ -n "$cls" ] || { echo "main.module/main.class not found in pom.xml" >&2; exit 2; }
lane_check_maven
if [ "$build" = 1 ]; then
  "${MVN[@]}" -B -ntp -q ${offline[@]+"${offline[@]}"} "${PROFILE[@]}" -Dmaven.repo.local="$repo" -Dmaven.test.skip=true package \
    dependency:build-classpath -Dmdep.outputFile="$out/modulepath.txt" -DincludeScope=runtime
fi
[ -s "$out/modulepath.txt" ] || { echo "No module path yet: run without --skip-build first." >&2; exit 2; }
lane_check_jar fresh
# Capture first: grep -q closing the pipe early would fail the pipeline under pipefail.
entries="$(unzip -Z1 "$jar")"
grep -qxF "$(printf '%s' "$cls" | tr . /).class" <<<"$entries" || { echo "Entry point $cls is not in $jar" >&2; exit 2; }
api="$("$JAVA_HOME/bin/javap" -cp "$jar" "$cls")"
grep -qF 'public static void main(java.lang.String[])' <<<"$api" || { echo "$cls has no public static void main(String[])" >&2; exit 2; }
# Maven lists each OpenJFX module twice: the plain jar (no natives) and the platform jar. The first one on a module
# path wins, so keep only the platform jar.
modpath="$jar"
IFS=: read -r -a entries < "$out/modulepath.txt" || true   # the file has no trailing newline
for entry in "${entries[@]}"; do
  plain=0
  for c in linux linux-aarch64 win mac mac-aarch64; do
    if [[ "$entry" =~ /javafx-[a-z]+-[0-9.]+\.jar$ ]] && [ -e "${entry%.jar}-$c.jar" ]; then plain=1; fi
  done
  [ "$plain" = 1 ] || modpath="$modpath:$entry"
done
cmd=("$JAVA_HOME/bin/java" ${jvm[@]+"${jvm[@]}"} --module-path "$modpath" --module "$mod/$cls")
if [ "$print" = 1 ]; then printf '%q ' "${cmd[@]}"; echo; exit 0; fi
exec "${cmd[@]}"
