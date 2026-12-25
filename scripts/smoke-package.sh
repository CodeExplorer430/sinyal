#!/usr/bin/env bash
# Smoke test of a packaged app image, in its own nested X server, on a system that cannot offer any other Java:
# PATH is empty, no JAVA_HOME, and the system's and the project's JDK folders are masked with bwrap.
#   ./scripts/smoke-package.sh [--deb FILE] [--shots DIR]
#   --deb FILE   unpacks a .deb with dpkg-deb -x (no installation) and tests the image inside it
# It copies the image to a path with spaces, starts it, proves which libjvm is loaded, changes the theme with a real click,
# closes the window the way a title bar does, and starts it again to see that the change was saved and loaded.
# The error log must be there and have nothing to say.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
# shellcheck source=nested-display.sh
. "$root/scripts/nested-display.sh"
# shellcheck source=lane.sh
. "$root/scripts/lane.sh"
lane_python
deb=""; shots=""
while [ $# -gt 0 ]; do
  case "$1" in
    --deb) deb="$2"; shift ;;
    --shots) shots="$2"; mkdir -p "$shots"; shift ;;
    *) echo "unknown option: $1" >&2; exit 2 ;;
  esac
  shift
done
command -v bwrap >/dev/null || { echo "bwrap not found: BLOCKED" >&2; exit 3; }
work="$(mktemp -d "${TMPDIR:-/tmp}/sinyal smoke.XXXXXX")"
image="$root/target/package/app/Sinyal"
if [ -n "$deb" ]; then dpkg-deb -x "$deb" "$work/deb"; image="$work/deb/opt/sinyal"; fi
[ -x "$image/bin/Sinyal" ] || { echo "No app image in $image. Run scripts/package-unix.sh first." >&2; exit 2; }
cp -R "$image" "$work/Sinyal app"
mkdir "$work/data" "$work/home" "$work/empty"
nested_display 1280x800
pid=""
trap 'kill ${pid:+"$pid"} "$xpid" 2>/dev/null || true; rm -r -- "$work"' EXIT
mask=()
for d in /usr/lib/jvm "$root/.tools" "$HOME/.sdkman" "$HOME/.jdks" /opt/java; do [ ! -d "$d" ] || mask+=(--tmpfs "$d"); done
fail=0
bad() { echo "FAIL: $*"; fail=1; }
inside() { # runs a command where no other Java exists
  bwrap --ro-bind / / --dev-bind /dev /dev --bind "$work" "$work" "${mask[@]}" --die-with-parent \
    --clearenv --setenv HOME "$work/home" --setenv PATH "$work/empty" --setenv DISPLAY "$NDISPLAY" --setenv XDG_DATA_HOME "$work/data" "$@"
}
if inside /usr/bin/java -version >/dev/null 2>&1; then bad "the system's java still runs inside the sandbox"; else echo "ok: no other Java can run there"; fi
settings="$work/data/sinyal/settings.json"
theme() { sed -n 's/.*"theme": *"\([A-Z]*\)".*/\1/p' "$settings" 2>/dev/null; }
run() { # label, expected theme after one click on the rail's theme button
  inside "$work/Sinyal app/bin/Sinyal" 2>"$work/stderr-$1.txt" & pid=$!
  DISPLAY="$NDISPLAY" "${py[@]}" -I "$root/scripts/x11-window.py" wait Sinyal 45 || { bad "$1: no window"; cat "$work/stderr-$1.txt"; return; }
  sleep 3
  local app jvm
  app="$(pgrep -f "^$work/Sinyal app/bin/Sinyal" | tail -1)"
  jvm="$(sed -n 's/^[^/]*\(\/.*libjvm\.so\)$/\1/p' "/proc/$app/maps" | sort -u)"
  [ "$jvm" = "$work/Sinyal app/lib/runtime/lib/server/libjvm.so" ] && echo "ok: $1: the only libjvm loaded is the image's" || bad "$1: libjvm is '$jvm'"
  DISPLAY="$NDISPLAY" "${py[@]}" -I "$root/scripts/x11-window.py" click Sinyal 100 -75
  sleep 2
  [ -z "$shots" ] || import -display "$NDISPLAY" -window root "$shots/$1.png"
  DISPLAY="$NDISPLAY" "${py[@]}" -I "$root/scripts/x11-window.py" close Sinyal
  for _ in $(seq 1 100); do kill -0 "$pid" 2>/dev/null || break; sleep 0.1; done
  if kill -0 "$pid" 2>/dev/null; then bad "$1: still running 10 s after the window was closed"; kill "$pid"; fi
  local code=0; wait "$pid" || code=$?; pid=""
  [ "$code" = 0 ] && echo "ok: $1: closed by its window, exit 0" || bad "$1: exit code $code"
  [ ! -s "$work/stderr-$1.txt" ] || { bad "$1: stderr is not empty"; head -5 "$work/stderr-$1.txt"; }
  [ "$(theme)" = "$2" ] && echo "ok: $1: saved theme is $2" || bad "$1: saved theme is '$(theme)', expected $2"
}
errorlog="$work/data/sinyal/error.log"
run first DARK      # the first start uses LIGHT; one click goes on to DARK
run restart CLASSIC # one step after DARK: only possible when the saved value was read at start
if [ -f "$errorlog" ] && [ ! -s "$errorlog" ] && [ "$(stat -c %a "$errorlog")" = 600 ]; then echo "ok: the error log is open, private and empty"
else bad "error log missing, not private or not empty"; head -5 "$errorlog"; fi
[ "$fail" = 0 ] && echo "SMOKE PASS: ${deb:+payload of $(basename "$deb"), }started twice from a path with spaces, no other Java available"
exit "$fail"
