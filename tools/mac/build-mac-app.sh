#!/bin/bash
# Builds a Kinseam Mac download on any computer (no Mac needed):
#   tools/mac/build-mac-app.sh <kinseam-folder> <arm64|x64> <version>
# <kinseam-folder> holds modules/, shapes/ and textures/ (the same folder the Windows installer is made from).
# Uses dist/Kinseam.jar (./build.sh first) and lib/ from this repo (Syphon bridge and framework).
# Java: the Temurin 25 JRE for macOS, downloaded once into $JRE_CACHE (default build/mac-jre) and checked.
# Makes dist/Kinseam-<version>-mac-apple-silicon.zip or dist/Kinseam-<version>-mac-intel.zip.
set -euo pipefail
cd "$(dirname "$0")/../.."
SRC=$1; ARCH=$2; VERSION=$3
case "$ARCH" in
  arm64) JARCH=aarch64; NAME=apple-silicon ;;
  x64)   JARCH=x64;     NAME=intel ;;
  *) echo "arch must be arm64 or x64"; exit 1 ;;
esac
JRE_TAG="jdk-25.0.5.1%2B2"
JRE_FILE="OpenJDK25U-jre_${JARCH}_mac_hotspot_25.0.5.1_2.tar.gz"
JRE_CACHE=${JRE_CACHE:-build/mac-jre}
for f in dist/Kinseam.jar lib/libsyphonbridge.dylib lib/Syphon.framework/Versions/A/Syphon "$SRC/modules"; do
  [ -e "$f" ] || { echo "missing $f"; exit 1; }
done

# 1. Java runtime (checked against Adoptium's published sha256)
mkdir -p "$JRE_CACHE"
if [ ! -f "$JRE_CACHE/$JRE_FILE" ]; then
  URL="https://github.com/adoptium/temurin25-binaries/releases/download/$JRE_TAG/$JRE_FILE"
  curl -fsSL -o "$JRE_CACHE/$JRE_FILE.part" "$URL"
  curl -fsSL -o "$JRE_CACHE/$JRE_FILE.sha256.txt" "$URL.sha256.txt"
  SHA="sha256sum"; command -v sha256sum >/dev/null || SHA="shasum -a 256"   # macOS has shasum
  (cd "$JRE_CACHE" && mv "$JRE_FILE.part" "$JRE_FILE" && $SHA -c "$JRE_FILE.sha256.txt") \
    || { rm -f "$JRE_CACHE/$JRE_FILE"; echo "Java download did not match its checksum"; exit 1; }
fi

# 2. The bundle
OUT=build/mac-$ARCH
rm -rf "$OUT" && mkdir -p "$OUT"
APP="$OUT/Kinseam.app"; C="$APP/Contents"; R="$C/Resources/Kinseam"
mkdir -p "$C/MacOS" "$C/Resources" "$R/lib"
sed "s/@VERSION@/$VERSION/g" tools/mac/Info.plist.in > "$C/Info.plist"
printf 'APPL????' > "$C/PkgInfo"
cp tools/mac/launcher.sh "$C/MacOS/Kinseam" && chmod 755 "$C/MacOS/Kinseam"
python3 tools/mac/make-icns.py src/org/alchemy/data "$C/Resources/kinseam.icns" >/dev/null
mkdir -p "$OUT/jre" && tar xzf "$JRE_CACHE/$JRE_FILE" -C "$OUT/jre"
mv "$OUT/jre"/*/ "$C/runtime" && rmdir "$OUT/jre"
cp dist/Kinseam.jar "$R/Kinseam.jar"
echo "$VERSION" > "$R/VERSION"
cp lib/libsyphonbridge.dylib lib/Syphon-License.txt "$R/lib/"
cp -RP lib/Syphon.framework "$R/lib/"
for d in modules shapes textures; do
  mkdir -p "$R/$d"
  [ -d "$SRC/$d" ] && cp -R "$SRC/$d/." "$R/$d/"
done
cp tools/mac/README-mac.txt "$OUT/README-mac.txt"

# 3. The zip (-y keeps the framework's symlinks; permissions are kept)
ZIP="dist/Kinseam-$VERSION-mac-$NAME.zip"
rm -f "$ZIP"
(cd "$OUT" && zip -qry -X "../../$ZIP" Kinseam.app README-mac.txt)
ls -la "$ZIP"
