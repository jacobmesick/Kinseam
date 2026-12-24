#!/bin/bash
# The small download Help > Check for updates installs: Kinseam.jar, modules/ and lib/ from a
# Kinseam folder (what Kinseam itself is made of: no Java runtime, no brushes or settings), and
# the zip's SHA-256 in sha256sum's format. Attach both to the GitHub release next to the installer.
#   tools/release/make-update-zip.sh <Kinseam folder> <version, e.g. 2026.12.21.32> <out dir>
set -euo pipefail
src=$1; ver=$2; out=$3
[ -f "$src/Kinseam.jar" ] || { echo "no Kinseam.jar in $src" >&2; exit 1; }
# the jar must carry this version, or the update check can't tell it from a dev build
JARV=$(unzip -p "$src/Kinseam.jar" org/alchemy/data/version.txt 2>/dev/null | tr -d '\r\n')
[ "$JARV" = "$ver" ] || { echo "Kinseam.jar says '$JARV', not $ver: build it with KINSEAM_VERSION=$ver ./build.sh" >&2; exit 1; }
mkdir -p "$out"
out=$(cd "$out" && pwd)
name="Kinseam-update-$ver.zip"
rm -f "$out/$name" "$out/$name.sha256"
parts=(Kinseam.jar)
[ -d "$src/modules" ] && parts+=(modules)
[ -d "$src/lib" ] && parts+=(lib)
(cd "$src" && zip -qrX "$out/$name" "${parts[@]}")
(cd "$out" && sha256sum "$name" > "$name.sha256")
ls -la "$out/$name" "$out/$name.sha256"
