#!/bin/bash
# A living SVG (File > Export, or a mark's from the show's folder) as a wallpaper folder: what File > Add to Wallpaper
# Engine does, from a terminal.
#   KINSEAM_DIR=<a Kinseam folder> [JAVA=java] [SIGNATURE=its PNG] tools/wallpaper/make.sh drawing.svg out-folder "Title" [zoom] [glow, 0 to 1]
set -euo pipefail
: "${KINSEAM_DIR:?set KINSEAM_DIR to a Kinseam folder}"
[ $# -ge 3 ] || { sed -n '2,4p' "$0"; exit 2; }
JAVA=${JAVA:-java}
SVG=$(realpath "$1"); mkdir -p "$2"; OUT=$(realpath "$2")
TMP=$(mktemp -d); trap 'rm -rf "$TMP"' EXIT
printf '%s' "$3" > "$TMP/title.txt"
[ -z "${SIGNATURE:-}" ] || SIGNATURE=$(realpath "$SIGNATURE")
cd "$KINSEAM_DIR"
run() {
  "$JAVA" --enable-native-access=ALL-UNNAMED --add-opens java.base/java.lang=ALL-UNNAMED -Xmx3g -Djava.library.path=lib -Dkinseam.helper=true \
    -Djava.util.prefs.PreferencesFactory=org.alchemy.core.AlcHelperPrefs -Dkinseam.gpu=false -cp Kinseam.jar "org.alchemy.core.$@" > "$TMP/log" 2>&1 || { tail -20 "$TMP/log"; exit 1; }
}
for n in 0 1; do
  [ $n = 0 ] && echo "Listening: silence" || echo "Listening: the song"
  run AlcWallpaperBake "$SVG" "$TMP/raw.$n" 32 10 $n
done
run AlcWallpaperPack "$TMP/raw" "$OUT" "$TMP/title.txt" "${4:-1}" "${5:-0}" ${SIGNATURE:+"$SIGNATURE"}
tail -2 "$TMP/log" | head -1
echo "Done: $OUT (open index.html to try it)"
