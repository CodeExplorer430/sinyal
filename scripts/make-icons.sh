#!/usr/bin/env bash
# Regenerates app icons from the brand SVG: PNG sizes, Windows .ico, macOS .icns.
# Needs ImageMagick `convert` (SVG via its built-in renderer) and Python 3. Output is committed so builds do not need either.
set -euo pipefail
cd "$(dirname "$0")/.."
# shellcheck source=lane.sh
. scripts/lane.sh
lane_python
svg=src/main/resources/io/github/codeexplorer430/sinyal/icons/sinyal-icon.svg
out=packaging/icons
mkdir -p "$out"
for s in 16 32 48 64 128 256 512 1024; do
  convert -background none -density $((s * 3)) "$svg" -resize ${s}x${s} -strip "$out/sinyal-$s.png"
done
convert "$out/sinyal-16.png" "$out/sinyal-32.png" "$out/sinyal-48.png" "$out/sinyal-64.png" "$out/sinyal-128.png" "$out/sinyal-256.png" "$out/sinyal.ico"
cp "$out/sinyal-256.png" src/main/resources/io/github/codeexplorer430/sinyal/icons/sinyal-icon-256.png
"${py[@]}" -I - "$out" <<'PY'
import struct, sys, pathlib
d = pathlib.Path(sys.argv[1])
chunks = [(b'icp4', 16), (b'icp5', 32), (b'icp6', 64), (b'ic07', 128), (b'ic08', 256), (b'ic09', 512), (b'ic10', 1024)]
body = b''
for tag, size in chunks:
    data = (d / f'sinyal-{size}.png').read_bytes()
    body += tag + struct.pack('>I', len(data) + 8) + data
(d / 'sinyal.icns').write_bytes(b'icns' + struct.pack('>I', len(body) + 8) + body)
PY
ls -la "$out"
