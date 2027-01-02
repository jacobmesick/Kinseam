#!/bin/bash
# File > Add to Wallpaper Engine, all the way: a drawing on the canvas becomes a folder in a pretend Steam, and
# stopping half way leaves nothing. WallpaperCheck does the looking.
# Run from the repo root after ./build.sh, like run-all.sh:
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> DISPLAY=:99 tools/tests/wallpaper.sh
set -u
export LC_ALL=C.UTF-8   # its title has an accent and a Chinese letter: folder names need it
cp dist/Kinseam.jar "$KINSEAM_DIR/"
R=$PWD; W=$(mktemp -d); mkdir "$W/cls" "$W/steam"
"$(dirname "$JAVA")/javac" -nowarn -cp dist/Kinseam.jar -d "$W/cls" tools/tests/org/alchemy/core/WallpaperCheck.java > "$W/javac.log" 2>&1 || { echo "FAIL compile WallpaperCheck"; tail -5 "$W/javac.log"; exit 1; }
cd "$KINSEAM_DIR" && timeout 280 "$JAVA" --enable-native-access=ALL-UNNAMED --add-opens java.base/java.lang=ALL-UNNAMED -Djava.library.path=lib \
    -Dalchemy.audioDemo=true -Dkinseam.steamDir="$W/steam" -cp "$W/cls:Kinseam.jar" org.alchemy.core.WallpaperCheck "$R/tools/tests/wallpaper.svg" > "$W/out.txt" 2>&1
s=$?
grep -aE "^(ok|FAIL|     |WALLPAPER|Exception|	at)" "$W/out.txt"
rm -rf "${W:?}"
exit $s
