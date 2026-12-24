#!/bin/bash
# Build the Kinseam Windows installer with NSIS (apt install nsis).
#   tools/installer/build-installer.sh <kinseam-folder> <windows-jdk-folder> [version]
# <kinseam-folder>: a working Kinseam install (gives lib, modules, shapes, textures)
# <windows-jdk-folder>: a Windows x64 Java 25 JDK/JRE (copied in as runtime\)
# Kinseam.jar comes from dist/ (run ./build.sh first). Output: dist/Kinseam-Setup-<version>.exe
set -e
HERE=$(cd "$(dirname "$0")" && pwd); ROOT=$(cd "$HERE/../.." && pwd)
SRC=$1; JDK=$2; VERSION=${3:-$(date +%Y.%-m.%-d)}
# the jar must carry this version, or the update check can't tell it from a dev build
JARV=$(unzip -p "$ROOT/dist/Kinseam.jar" org/alchemy/data/version.txt 2>/dev/null | tr -d '\r\n')
[ "$JARV" = "$VERSION" ] || { echo "Kinseam.jar says '$JARV', not $VERSION: build it with KINSEAM_VERSION=$VERSION ./build.sh" >&2; exit 1; }
P=$(mktemp -d)/payload; mkdir -p "$P"
cp "$ROOT/dist/Kinseam.jar" "$ROOT/kinseam.ico" "$P/"; mv "$P/kinseam.ico" "$P/Kinseam.ico"
for d in lib modules shapes textures; do cp -r "$SRC/$d" "$P/"; done
# ffmpeg.exe for the replay buffer and Render Video (tools/ffmpeg/build-ffmpeg-windows.sh): FFMPEG_EXE=<path>
if [ -n "${FFMPEG_EXE:-}" ]; then
  cp "$FFMPEG_EXE" "$P/lib/ffmpeg.exe"
  sed 's/$/\r/' "$(dirname "$FFMPEG_EXE")/ffmpeg-LICENSE.txt" > "$P/lib/ffmpeg-LICENSE.txt"
  sed 's/$/\r/' "$ROOT/tools/ffmpeg/ffmpeg-README.txt" > "$P/lib/ffmpeg-README.txt"
fi
rsync -a --exclude include --exclude jmods --exclude lib/src.zip "$JDK/" "$P/runtime/"
cp "$HERE/Start Kinseam.bat" "$P/"
# Help > Kinseam Manual opens lib/Kinseam-Manual.pdf (in lib so the update zip carries it too)
cp "$ROOT/docs/Kinseam-Manual.pdf" "$P/lib/"
sed 's/$/\r/' "$ROOT/INSTALL.md" > "$P/INSTALL.txt"
sed 's/$/\r/' "$ROOT/LICENSE.md" > "$P/LICENSE.txt"
sed 's/$/\r/' "$ROOT/MCP.md" > "$P/MCP.txt"
IFS=. read a b c d <<< "$VERSION"
makensis -V2 -DVERSION="$VERSION" -DVIVERSION="$a.${b:-0}.${c:-0}.${d:-0}" -DPAYLOAD="$P" -DHELPERS="$HERE" \
  -DOUTFILE="$ROOT/dist/Kinseam-Setup-$VERSION.exe" "$HERE/kinseam.nsi"
ls -la "$ROOT/dist/Kinseam-Setup-$VERSION.exe"
