#!/usr/bin/env bash
# Lists every artifact in the isolated Maven repo (plugins, plugin transitives, dependencies)
# with SHA-256, and optionally checks each file against Maven Central's published SHA-1.
#   ./scripts/dep-inventory.sh historical|maintained write     rewrite docs/dependency-inventory-<profile>.tsv
#   ./scripts/dep-inventory.sh historical|maintained check     fail if the repo differs from the committed list (drift)
#   ./scripts/dep-inventory.sh historical|maintained central   compare each file with Central's .sha1
# Each profile has its own isolated repository. Run ./scripts/verify.sh <lane> --isolated first
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
profile="${1:-}"; shift || true
case "$profile" in
  historical) repo="$root/.mvn/repository" ;;
  maintained) repo="${SINYAL_REPO:-$root/.mvn/repository-c}" ;;
  *) echo "usage: $0 historical|maintained write|check|central" >&2; exit 2 ;;
esac
list="${INVENTORY_LIST:-$root/docs/dependency-inventory-$profile.tsv}"   # INVENTORY_LIST: write/check a per-stage file
[ -d "$repo" ] || { echo "No isolated repo. Run scripts/verify.sh $profile --isolated first." >&2; exit 2; }
generate() {
  ( cd "$repo" && find . -type f \( -name '*.jar' -o -name '*.pom' -o -name '*.zip' \) ! -path './io/github/codeexplorer430/*' \
      | LC_ALL=C sort | while read -r f; do printf '%s\t%s\n' "${f#./}" "$(sha256sum "$f" | cut -d' ' -f1)"; done )
}
case "${1:-}" in
  write) generate > "$list"; echo "wrote $(wc -l < "$list") entries to $list" ;;
  check) diff <(generate) "$list" && echo "no drift ($(wc -l < "$list") entries)" ;;
  central)
    bad=0
    while IFS=$'\t' read -r path _; do
      want="$(curl -fsS "https://repo.maven.apache.org/maven2/$path.sha1" | cut -c1-40 || true)"
      got="$(sha1sum "$repo/$path" | cut -c1-40)"
      [ -n "$want" ] && [ "$want" = "$got" ] || { echo "MISMATCH or missing .sha1: $path"; bad=1; }
    done < "$list"
    [ "$bad" -eq 0 ] && echo "all entries match Maven Central SHA-1" ;;
  *) echo "usage: $0 historical|maintained write|check|central" >&2; exit 2 ;;
esac
