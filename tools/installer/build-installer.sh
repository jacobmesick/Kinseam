#!/bin/bash
# Build the Kinseam Windows installer with NSIS (apt install nsis).
#   tools/installer/build-installer.sh <kinseam-folder> <windows-jdk-folder> [version]
# <kinseam-folder>: a working Kinseam install (gives lib, modules, shapes, textures)
# <windows-jdk-folder>: a Windows x64 Java 25 JDK/JRE (copied in as runtime\)
# Kinseam.jar comes from dist/ (run ./build.sh first). Output: dist/Kinseam-Setup-<version>.exe
set -e
HERE=$(cd "$(dirname "$0")" && pwd); ROOT=$(cd "$HERE/../.." && pwd)
SRC=$1; JDK=$2; VERSION=${3:-$(date +%Y.%-m.%-d)}
P=$(mktemp -d)/payload; mkdir -p "$P"
cp "$ROOT/dist/Kinseam.jar" "$ROOT/kinseam.ico" "$P/"; mv "$P/kinseam.ico" "$P/Kinseam.ico"
for d in lib modules shapes textures; do cp -r "$SRC/$d" "$P/"; done
rsync -a --exclude include --exclude jmods --exclude lib/src.zip "$JDK/" "$P/runtime/"
cp "$HERE/Start Kinseam.bat" "$P/"
sed 's/$/\r/' "$ROOT/INSTALL.md" > "$P/INSTALL.txt"
sed 's/$/\r/' "$ROOT/LICENSE.md" > "$P/LICENSE.txt"
sed 's/$/\r/' "$ROOT/MCP.md" > "$P/MCP.txt"
IFS=. read a b c d <<< "$VERSION"
makensis -V2 -DVERSION="$VERSION" -DVIVERSION="$a.${b:-0}.${c:-0}.${d:-0}" -DPAYLOAD="$P" -DHELPERS="$HERE" \
  -DOUTFILE="$ROOT/dist/Kinseam-Setup-$VERSION.exe" "$HERE/kinseam.nsi"
ls -la "$ROOT/dist/Kinseam-Setup-$VERSION.exe"
