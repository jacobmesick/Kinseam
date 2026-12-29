#!/bin/bash
# tools/build-core-module.sh <out-dir> : packs modules/core, the module that tells the plug-in
# loader what a brush (Create) and an affect (Affect) are. Kinseam won't start without it.
# The brushes and affects are in modules-2.0 (build-module.sh). Run ./build.sh first.
set -e
cd "$(dirname "$0")/.."
OUT=$(mkdir -p "$1" && cd "$1" && pwd)
TMP=$(mktemp -d); trap 'rm -rf "$TMP"' EXIT
cp modules/core/plugin.xml "$TMP/"
mkdir -p "$TMP/org/alchemy" && cp build/classes/org/alchemy/core/AlcCore.class "$TMP/org/alchemy/"
ID=$(grep -o 'plugin id="[^"]*" version="[^"]*"' "$TMP/plugin.xml" | sed 's/plugin id="\([^"]*\)" version="\([^"]*\)"/\1-\2/')
(cd "$TMP" && rm -f "$OUT/$ID.zip" && zip -qr "$OUT/$ID.zip" .)
echo "$OUT/$ID.zip"
