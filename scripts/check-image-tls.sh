#!/usr/bin/env bash
# Proves that the packaged runtime can do the TLS real servers use: Sinyal's own transport, on the image's own runtime,
# against a loopback HTTPS server with an elliptic-curve certificate made for this run. Nothing leaves the computer.
#   ./scripts/check-image-tls.sh        after scripts/package-unix.sh, or in Git Bash after scripts\package-windows.ps1 (NOT VERIFIED there)
# Expected: a trusted certificate works; an untrusted one and one for another host are refused before anything is sent.
# It also builds a runtime without jdk.crypto.ec and expects that one to fail, so the check cannot pass by accident.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=lane.sh
. "$here/lane.sh"
lane_setup
lane_check_jar
package="$root/target/package"
runtime="$(dirname "$(dirname "$(find "$package/app" -name libjvm.so -o -name libjvm.dylib -o -name jvm.dll | head -1)")")"
runtime="${runtime%/lib}"; runtime="${runtime%/bin}"   # Windows keeps the JVM in bin
[ -x "$package/runtime/bin/java" ] && [ -d "$runtime" ] || { echo "No package. Run scripts/package-unix.sh first." >&2; exit 2; }
work="$(mktemp -d "${TMPDIR:-/tmp}/sinyal-tls.XXXXXX")"
pids=()
trap 'kill ${pids[@]+"${pids[@]}"} 2>/dev/null || true; rm -r -- "$work"' EXIT
pass=synthetic-only
make_cert() { # name, host in the certificate
  keytool -genkeypair -alias k -keyalg EC -groupname secp256r1 -dname "CN=$2" -ext "san=dns:$2" -validity 2 \
    -storetype PKCS12 -keystore "$work/$1.p12" -storepass "$pass" 2>/dev/null
  keytool -exportcert -alias k -keystore "$work/$1.p12" -storepass "$pass" -file "$work/$1.cer" 2>/dev/null
  keytool -importcert -noprompt -alias "$1" -file "$work/$1.cer" -keystore "$work/trust.p12" -storetype PKCS12 -storepass "$pass" 2>/dev/null
}
make_cert good localhost
make_cert other other.invalid
javac -d "$work/classes" --module-path "$package/mods" --add-modules sinyal,jdk.httpserver \
  --add-exports sinyal/io.github.codeexplorer430.sinyal.net=ALL-UNNAMED "$here/ImageTlsProbe.java"
serve() { # name -> starts a server and sets port
  rm -f -- "$work/$1.port"
  "$JAVA_HOME/bin/java" -cp "$work/classes" 'ImageTlsProbe$Server' "$work/$1.p12" "$pass" "$work/$1.port" & pids+=($!)
  for _ in $(seq 1 100); do [ -s "$work/$1.port" ] && break; sleep 0.1; done
  port="$(cat "$work/$1.port")"
}
native() { if command -v cygpath >/dev/null; then cygpath -w "$1"; else echo "$1"; fi; }   # a path as Java prints it
fail=0
# The packaged runtime has no bin/java (jpackage removes it), so its launcher library is driven by the same jlink output.
expect() { # label, runtime, trust store or -, port, expected result
  local opts=(--add-modules sinyal --add-exports sinyal/io.github.codeexplorer430.sinyal.net=ALL-UNNAMED) out
  [ "$3" = - ] || opts+=("-Djavax.net.ssl.trustStore=$3" "-Djavax.net.ssl.trustStorePassword=$pass")
  out="$("$2/bin/java" "${opts[@]}" -cp "$work/classes" 'ImageTlsProbe$Client' "$4" 2>&1 | tr -d '\r')" || true
  if grep -qx "result: $5" <<<"$out"; then echo "PASS: $1 -> $5"; else echo "FAIL: $1, expected $5, got:"; echo "$out"; fail=1; fi
  grep -qxF "runtime: $(native "$2")" <<<"$out" || { echo "FAIL: $1 did not run on $2"; fail=1; }
}
cmp "$package/runtime/lib/modules" "$runtime/lib/modules" || { echo "FAIL: the app image carries other modules than the runtime tested here"; fail=1; }
serve good; good="$port"
serve other; other="$port"
expect "trusted EC certificate" "$package/runtime" "$work/trust.p12" "$good" 200
expect "untrusted certificate" "$package/runtime" - "$good" ConnectFailure
expect "certificate for another host" "$package/runtime" "$work/trust.p12" "$other" ConnectFailure
jlink --module-path "$JAVA_HOME/jmods:$package/mods" --add-modules sinyal --output "$work/without-ec" --no-header-files --no-man-pages
out="$("$work/without-ec/bin/java" --add-modules sinyal --add-exports sinyal/io.github.codeexplorer430.sinyal.net=ALL-UNNAMED \
  "-Djavax.net.ssl.trustStore=$work/trust.p12" "-Djavax.net.ssl.trustStorePassword=$pass" -cp "$work/classes" 'ImageTlsProbe$Client' "$good" 2>&1 | tr -d '\r')" || true
if grep -qx "result: 200" <<<"$out"; then echo "FAIL: the runtime without jdk.crypto.ec also connected, so this check proves nothing"; fail=1
else echo "PASS: without jdk.crypto.ec the same server cannot be reached ($(grep '^result' <<<"$out"))"; fi
[ "$fail" = 0 ] && echo "IMAGE TLS PASS: $(grep JAVA_VERSION= "$package/runtime/release")"
exit "$fail"
