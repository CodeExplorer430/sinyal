#!/usr/bin/env bash
# Downloads the two project-local JDK 17 lanes into .tools/ and verifies SHA-256.
# Nothing is installed globally. Checksums come from the Adoptium API (checked 2026-12-23).
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
if [ "$(uname -s)-$(uname -m)" != Linux-x86_64 ]; then
  echo "This script only knows the Linux x64 builds, not $(uname -s) $(uname -m). Nothing was downloaded." >&2
  echo "Install Temurin 17 (17.0.21 or later) for this system from https://adoptium.net/ and set JAVA_HOME to it." >&2
  exit 2
fi
mkdir -p "$root/.tools"

fetch() { # name url sha256
  local dir="$root/.tools/$1"
  if [ -x "$dir/bin/java" ]; then echo "$1: already present"; return; fi
  local tmp; tmp="$(mktemp -d)"
  curl -fsSL -o "$tmp/jdk.tgz" "$2"
  echo "$3  $tmp/jdk.tgz" | sha256sum -c -
  mkdir -p "$dir"
  tar -xzf "$tmp/jdk.tgz" -C "$dir" --strip-components=1
  rm -r "$tmp"
  "$dir/bin/java" -version
}

fetch jdk-17.0.10+7 \
  "https://github.com/adoptium/temurin17-binaries/releases/download/jdk-17.0.10%2B7/OpenJDK17U-jdk_x64_linux_hotspot_17.0.10_7.tar.gz" \
  a8fd07e1e97352e97e330beb20f1c6b351ba064ca7878e974c7d68b8a5c1b378
fetch jdk-17-patched \
  "https://github.com/adoptium/temurin17-binaries/releases/download/jdk-17.0.21.1%2B2/OpenJDK17U-jdk_x64_linux_hotspot_17.0.21.1_2.tar.gz" \
  0b0ac5eab6db6abaec68c9913bcddb31321e5da411c45073d520d9c125e6f7b4
