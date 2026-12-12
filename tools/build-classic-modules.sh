#!/bin/bash
# tools/build-classic-modules.sh <out-dir> : builds the classic Alchemy brushes and affects
# (sources in src/org/alchemy/create and affect, plugin.xml + data in modules/<name>) into
# JPF zips, as build.xml did. Skips a name that modules-2.0 replaces. Run ./build.sh first.
set -e
cd "$(dirname "$0")/.."
OUT=$(mkdir -p "$1" && cd "$1" && pwd)
TMP=$(mktemp -d)
CP="build/classes:lib/beads.jar:lib/jpen/jpen-2.jar"
if ! javac --release 8 -nowarn -encoding ISO-8859-1 -cp "$CP" -d "$TMP/classes" \
    $(find src/org/alchemy/create src/org/alchemy/affect -name '*.java') > "$TMP/javac.log" 2>&1; then
  grep -v "Picked up" "$TMP/javac.log"; echo "FAILED: classic modules"; exit 1
fi
shopt -s nocaseglob
for d in modules/*/; do
  n=$(basename "$d")
  [ -f "$d/plugin.xml" ] || continue
  [ -d "modules-2.0/$n" ] && continue
  P="$TMP/m/$n"; mkdir -p "$P"
  cp "$d/plugin.xml" "$P/"; [ -d "$d/data" ] && cp -r "$d/data" "$P/"
  if [ "$n" = core ]; then
    mkdir -p "$P/org/alchemy" && cp build/classes/org/alchemy/core/AlcCore.class "$P/org/alchemy/"
  else
    # create or affect, from the plugin id (org.alchemy.create.x / org.alchemy.affect.x)
    t=$(grep -o 'plugin id="org\.alchemy\.[a-z]*' "$P/plugin.xml" | sed 's/.*\.//')
    files=("$TMP/classes/org/alchemy/$t/$n"*.class)
    [ -e "${files[0]}" ] || { echo "no classes for $n"; exit 1; }
    mkdir -p "$P/org/alchemy/$t" && cp "${files[@]}" "$P/org/alchemy/$t/"
  fi
  ID=$(grep -o 'plugin id="[^"]*" version="[^"]*"' "$P/plugin.xml" | sed 's/plugin id="\([^"]*\)" version="\([^"]*\)"/\1-\2/')
  (cd "$P" && rm -f "$OUT/$ID.zip" && zip -qr "$OUT/$ID.zip" .)
  echo "$OUT/$ID.zip"
done
rm -rf "$TMP"
