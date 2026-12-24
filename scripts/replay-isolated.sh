#!/usr/bin/env bash
# Historical replay in isolation (ADR 0014): copies the sources and lane A's Maven repository to a throwaway folder and
# runs the whole historical verification there without any network, home folder or real desktop.
#   ./scripts/replay-isolated.sh [--log FILE]
# Needs bwrap, Xephyr, scripts/fetch-jdks.sh and one earlier connected "verify.sh historical --isolated" (it fills the cache).
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=lane.sh
. "$here/lane.sh"
# shellcheck source=nested-display.sh
. "$here/nested-display.sh"
log="$root/.tools/logs/replay-isolated.log"
[ "${1:-}" != --log ] || log="$2"
command -v bwrap >/dev/null || { echo "bwrap not found: BLOCKED" >&2; exit 3; }
lane_setup historical
lane_check_maven
[ -d "$repo" ] || lane_die "no $repo - run ./scripts/verify.sh historical --isolated once while connected"
work="$(mktemp -d "${TMPDIR:-/tmp}/sinyal-replay.XXXXXX")"
nested_display
trap 'kill "$xpid" 2>/dev/null || true; rm -r -- "$work"' EXIT
copy="$work/sinyal"; mkdir -p "$copy/.mvn" "$copy/.tools" "$work/home/.m2"
( cd "$root" && git ls-files --cached --others --exclude-standard -z | xargs -0 cp --parents -t "$copy" )
cp -R "$repo" "$copy/.mvn/repository"
cp -R "$jdk" "$copy/.tools/"
mkdir -p "$work/home/.m2/wrapper/dists"
cp -R "$HOME/.m2/wrapper/dists/apache-maven-3.9.6" "$work/home/.m2/wrapper/dists/"
mkdir -p "$(dirname "$log")"
set +e
bwrap --ro-bind / / --dev-bind /dev /dev --proc /proc --tmpfs /home --tmpfs /root --tmpfs /tmp --ro-bind /tmp/.X11-unix /tmp/.X11-unix --bind "$work" "$work" \
  --unshare-net --unshare-pid --die-with-parent --chdir "$copy" --clearenv \
  --setenv HOME "$work/home" --setenv PATH /usr/bin:/bin --setenv DISPLAY "$NDISPLAY" --setenv LANG C.UTF-8 \
  bash -c '
    echo "interfaces: $(tail -n +3 /proc/net/dev | cut -d: -f1 | tr -d " " | tr "\n" " ")"
    if timeout 5 bash -c "exec 3<>/dev/tcp/1.1.1.1/443" 2>/dev/null; then echo "NOT ISOLATED: an outside connection worked"; exit 9; fi
    echo "outside connections: impossible"
    ./scripts/verify.sh historical --isolated --offline
  ' > "$log" 2>&1
status=$?
set -e
grep -E '^(interfaces|outside|NOT ISOLATED|REPORT CHECK|VERIFY)' "$log" || true
[ "$status" = 0 ] || { echo "REPLAY FAILED (exit $status), log: $log" >&2; exit "$status"; }
echo "REPLAY PASS: historical lane verified without network; log $log"
