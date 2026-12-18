#!/bin/bash
# tools/mac/make-dmg.sh <arm64|x64> <version> : the Mac installer, on a Mac (hdiutil).
# Run after build-mac-app.sh. Makes dist/Kinseam-<version>-mac-apple-silicon.dmg or -mac-intel.dmg:
# a window with Kinseam.app, a shortcut to Applications to drag it onto, and the README.
set -euo pipefail
cd "$(dirname "$0")/../.."
ARCH=$1; VERSION=$2
case "$ARCH" in arm64) NAME=apple-silicon ;; x64) NAME=intel ;; *) echo "arch must be arm64 or x64"; exit 1 ;; esac
SRC=build/mac-$ARCH
STAGE=build/dmg-$ARCH
rm -rf "$STAGE" && mkdir -p "$STAGE"
cp -RP "$SRC/Kinseam.app" "$STAGE/"
cp "$SRC/README-mac.txt" "$STAGE/Read me first.txt"
ln -s /Applications "$STAGE/Applications"
DMG="dist/Kinseam-$VERSION-mac-$NAME.dmg"
rm -f "$DMG"
hdiutil create -volname "Kinseam $VERSION" -srcfolder "$STAGE" -fs HFS+ -format UDZO -imagekey zlib-level=9 -ov "$DMG"
hdiutil verify "$DMG"
ls -la "$DMG"
