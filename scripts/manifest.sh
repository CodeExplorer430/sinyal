#!/usr/bin/env bash
# Source manifest: SHA-256 of every non-ignored file (tracked or untracked); works on an unborn branch.
#   ./scripts/manifest.sh [listing-file]   prints two overall hashes; optionally writes the per-file listing
# docs/checkpoint.md records the hash of everything else, so the "excluding docs/checkpoint.md" line is
# the candidate identity used in approvals.
set -euo pipefail
cd "$(dirname "$0")/.."
list() { git ls-files --cached --others --exclude-standard -z | LC_ALL=C sort -z; }
if [ -n "${1:-}" ]; then list | xargs -0 sha256sum > "$1"; fi
echo "$(list | xargs -0 sha256sum | sha256sum | cut -d' ' -f1)  OVERALL (all files)"
echo "$(list | grep -zv '^docs/checkpoint.md$' | xargs -0 sha256sum | sha256sum | cut -d' ' -f1)  OVERALL (excluding docs/checkpoint.md)"
