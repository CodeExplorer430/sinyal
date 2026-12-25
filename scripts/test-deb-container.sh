#!/usr/bin/env bash
# Installs, starts, upgrades, breaks, removes and purges the .deb inside a throwaway ubuntu:24.04 container.
# Nothing is installed on this machine. The container is deleted at the end; the ubuntu image stays in Docker's cache.
#   ./scripts/test-deb-container.sh [FILE.deb]      (default: the one in target/package/installer)
# Needs Docker and dpkg-deb. The container has a network only while apt fetches the dependencies; before Sinyal starts
# for the first time it is disconnected.
set -euo pipefail
[ "$(uname -s)" = Linux ] || { echo "A .deb is tested on Linux only. Other systems: packaging/test-plan.md." >&2; exit 2; }
root="$(cd "$(dirname "$0")/.." && pwd)"
[ $# -gt 0 ] || set -- "$root"/target/package/installer/*.deb
[ $# = 1 ] || { echo "More than one .deb in target/package/installer: name the one to test." >&2; exit 2; }
deb="$1"
[ -f "$deb" ] || { echo "No .deb. Run scripts/package-unix.sh --installer first." >&2; exit 2; }
docker info >/dev/null 2>&1 || { echo "Docker is not available: BLOCKED" >&2; exit 3; }
work="$(mktemp -d "${TMPDIR:-/tmp}/sinyal-deb.XXXXXX")"
box="sinyal-deb-test-$$"
trap 'docker rm -f "$box" >/dev/null 2>&1 || true; rm -r -- "$work"' EXIT
cp "$deb" "$work/first.deb"
cp "$root/scripts/x11-window.py" "$work/"
# Test-only packages: the same payload with a version above any real one, a marker file and, for two of them, a script that fails.
variant() { # name version script-to-break
  dpkg-deb -R "$deb" "$work/v"
  sed -i "s/^Version: .*/Version: $2/" "$work/v/DEBIAN/control"
  echo "$2" > "$work/v/opt/sinyal/share/test-version"
  [ -z "${3:-}" ] || sed -i '2i exit 1' "$work/v/DEBIAN/$3"
  dpkg-deb --root-owner-group -b "$work/v" "$work/$1.deb" >/dev/null
  rm -r -- "$work/v"
}
variant upgrade 99.2.0-1
variant breaks-before 99.3.0-1 preinst
variant breaks-after 99.4.0-1 postinst
variant repaired 99.5.0-1
cat > "$work/steps.sh" <<'STEPS'
set -u
fail=0
ok() { echo "ok: $*"; }
bad() { echo "FAIL: $*"; fail=1; }
is() { if [ "$2" = "$3" ]; then ok "$1: $3"; else bad "$1: '$3', expected '$2'"; fi; }
state() { dpkg-query -W -f '${Status} ${Version}' sinyal 2>/dev/null || echo "not known"; }
menu() { [ -e /usr/share/applications/sinyal-Sinyal.desktop ] && echo present || echo absent; }
marker() { cat /opt/sinyal/share/test-version 2>/dev/null || echo none; }
settings=/home/tester/.local/share/sinyal/settings.json
theme() { sed -n 's/.*"theme": *"\([A-Z]*\)".*/\1/p' "$settings" 2>/dev/null; }
start() { # label, theme expected after one click on the rail's theme button
  su tester -c 'cd; DISPLAY=:7 /opt/sinyal/bin/Sinyal 2>stderr.txt' & local pid=$!
  DISPLAY=:7 python3 -I /t/x11-window.py wait Sinyal 60 || { bad "$1: no window"; cat /home/tester/stderr.txt; return; }
  sleep 4; DISPLAY=:7 python3 -I /t/x11-window.py click Sinyal 100 -75
  sleep 2; DISPLAY=:7 python3 -I /t/x11-window.py close Sinyal
  local code=0; wait "$pid" || code=$?
  is "$1: exit code after closing the window" 0 "$code"
  is "$1: saved theme" "$2" "$(theme)"
  [ ! -s /home/tester/stderr.txt ] || { bad "$1: stderr"; head -5 /home/tester/stderr.txt; }
}
quiet() { "$@" >/tmp/out 2>&1 || { local c=$?; tail -4 /tmp/out; return "$c"; }; }
useradd -m tester
Xvfb :7 -screen 0 1280x800x24 -nolisten tcp >/dev/null 2>&1 &
sleep 2
command -v java >/dev/null && bad "the container has a Java of its own" || ok "no Java in the container"
is "installed" "install ok installed $FIRST" "$(state)"
is "menu entry" present "$(menu)"
is "maintainer" "Miguel Harvey N. Velasco <miguel.velasco.dev@gmail.com>" "$(dpkg-query -W -f '${Maintainer}' sinyal)"
for f in /opt/sinyal/share/doc/copyright /opt/sinyal/lib/runtime/legal/sinyal/LICENSE; do
  grep -q "Permission is hereby granted, free of charge" "$f" && ok "MIT text in $f" || bad "no MIT text in $f"
done
is "files not owned by root or writable by others" "" "$(find /opt/sinyal \( ! -user root -o -perm /022 \) ! -type l | head -3)"
is "network interfaces" lo "$(ls /sys/class/net | tr '\n' ' ' | sed 's/ $//')"
start "first start" DARK
sum="$(sha256sum < "$settings")"

quiet dpkg -i /t/upgrade.deb || bad "upgrade failed"
is "upgrade" "install ok installed 99.2.0-1" "$(state)"; is "upgrade: new files" 99.2.0-1 "$(marker)"
is "upgrade: menu entry" present "$(menu)"
is "upgrade: settings unchanged" "$sum" "$(sha256sum < "$settings")"
start "after upgrade" CLASSIC
sum="$(sha256sum < "$settings")"

quiet dpkg -i /t/breaks-before.deb && bad "a package that must fail was installed" || ok "upgrade that fails before unpacking: refused"
is "failed upgrade: version kept" "install ok installed 99.2.0-1" "$(state)"; is "failed upgrade: files kept" 99.2.0-1 "$(marker)"
echo "note: menu entry after the failed upgrade: $(menu)"
is "failed upgrade: settings unchanged" "$sum" "$(sha256sum < "$settings")"
start "after failed upgrade" LIGHT
sum="$(sha256sum < "$settings")"

quiet dpkg -i /t/breaks-after.deb && bad "a package that must fail was configured" || ok "upgrade that fails after unpacking: reported"
is "half-configured" "install ok half-configured 99.4.0-1" "$(state)"
quiet dpkg -i /t/repaired.deb || bad "repair failed"
is "repaired" "install ok installed 99.5.0-1" "$(state)"; is "repaired: menu entry" present "$(menu)"

quiet dpkg -r sinyal || bad "removal failed"
[ ! -e /opt/sinyal ] && ok "removed: /opt/sinyal is gone" || bad "removed: files left: $(find /opt/sinyal | head -3)"
is "removed: menu entry" absent "$(menu)"
quiet dpkg -P sinyal || bad "purge failed"
is "purged" "not known" "$(state)"
is "purged: settings kept" "$sum" "$(sha256sum < "$settings")"
quiet dpkg -i /t/first.deb || bad "reinstall failed"
start "reinstalled, old settings used" DARK
[ "$fail" = 0 ] && echo "DEB LIFECYCLE PASS (container, virtual display; not a real desktop)"
exit "$fail"
STEPS
docker run -d --name "$box" -v "$work:/t:ro" ubuntu:24.04 sleep 1800 >/dev/null
# gnome-menus: every Ubuntu desktop has it. Without the menu folder it provides, jpackage's install script stops with
# "No writable system menu directory found", so the package cannot be installed on a system without a desktop.
docker exec -e DEBIAN_FRONTEND=noninteractive "$box" sh -c \
  'apt-get update -qq && apt-get install -qq -y xvfb python3 libx11-6 gnome-menus && apt-get install -qq -y /t/first.deb' >"$work/apt.log" 2>&1 \
  || { echo "FAIL: installation"; tail -15 "$work/apt.log"; exit 1; }
docker network disconnect bridge "$box"
docker exec -e FIRST="$(dpkg-deb -f "$deb" Version)" "$box" bash /t/steps.sh
