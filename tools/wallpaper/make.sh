#!/bin/bash
# A living SVG (File > Export, or a mark's from the show's folder) as a wallpaper folder for Wallpaper Engine.
#   KINSEAM_DIR=<a Kinseam folder nobody is using> [JAVA=java] [PY=python3 with numpy and Pillow] [SIGNATURE=photo or drawing of it] tools/wallpaper/make.sh drawing.svg out-folder "Title" [zoom] [glow, 0 to 1]
# Opens five Kinseams one after another (about 3 minutes): not on the computer that is running a show.
set -euo pipefail
cd "$(dirname "$0")/../.."
: "${KINSEAM_DIR:?set KINSEAM_DIR to a Kinseam folder nobody is using}"
[ $# -ge 3 ] || { sed -n '2,4p' "$0"; exit 2; }
JAVA=${JAVA:-java}; PY=${PY:-python3}; SECS=9; FPS=8
SVG=$(realpath "$1"); mkdir -p "$2"; OUT=$(realpath "$2"); TITLE=$3; ZOOM=${4:-1}; GLOW=${5:-0}
JAR=$(realpath "$KINSEAM_DIR")/Kinseam.jar
TMP=$(mktemp -d); trap 'rm -rf "$TMP"' EXIT
JAVAC=$(dirname "$(readlink -f "$(command -v "$JAVA")")")/javac
"$JAVAC" -nowarn -cp "$JAR" -d "$TMP/classes" tools/wallpaper/org/alchemy/core/WallpaperBake.java 2> "$TMP/javac.log" || { cat "$TMP/javac.log"; exit 1; }
n=0
for sound in quiet bass mid high kick; do
  echo "Listening: $sound"
  # settings of its own (gone afterwards), so nothing of the artist's changes
  (cd "$KINSEAM_DIR" && "$JAVA" --add-opens java.base/java.lang=ALL-UNNAMED -Djava.util.prefs.userRoot="$TMP/prefs" -Djava.library.path=lib -Dkinseam.gpu=false \
     -cp "$TMP/classes:$JAR" org.alchemy.core.WallpaperBake "$SVG" "$TMP/raw.$n" $SECS $FPS $n > "$TMP/log.$n" 2>&1) || { tail -20 "$TMP/log.$n"; exit 1; }
  grep 'stands still' "$TMP/log.$n" || true
  n=$((n + 1))
done
"$PY" tools/wallpaper/pack.py "$TMP/raw" "$OUT" "$TITLE" "$ZOOM" "$GLOW"
cp tools/wallpaper/viewer/{index.html,viewer.js} "$OUT/"
cp docs/logo/kinseam-mark.svg "$OUT/kinseam.svg"
if [ -n "${SIGNATURE:-}" ]; then "$PY" tools/wallpaper/signature.py "$SIGNATURE" "$OUT/signature.png"; fi
"$PY" tools/wallpaper/bundle.py "$OUT"
"$PY" - "$TITLE" "$OUT" <<'PYEOF'
import json, sys
p = json.load(open('tools/wallpaper/viewer/project.json')); p['title'] = 'Kinseam - ' + sys.argv[1]
json.dump(p, open(sys.argv[2] + '/project.json', 'w'), indent=1)
PYEOF
echo "Done: $OUT (open index.html to try it; put a square preview.jpg in it before publishing)"
