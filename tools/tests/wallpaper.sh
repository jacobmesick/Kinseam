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
# what a wallpaper hears in the training song is kept in the jar: has the song or ears.js changed since?
if command -v node > /dev/null; then
  "$JAVA" -cp dist/Kinseam.jar org.alchemy.core.AlcWallpaperSong "$W/song.raw" > /dev/null 2>&1
  node tools/wallpaper/heard.js "$W/song.raw" 2> /dev/null | cmp -s - src/org/alchemy/data/wallpaper/heard.json && echo "ok   heard.json fits the song and ears.js" ||
    { echo "FAIL heard.json is old: java -cp dist/Kinseam.jar org.alchemy.core.AlcWallpaperSong song.raw && node tools/wallpaper/heard.js song.raw > src/org/alchemy/data/wallpaper/heard.json"; exit 1; }
fi
cd "$KINSEAM_DIR" && timeout 480 "$JAVA" --enable-native-access=ALL-UNNAMED --add-opens java.base/java.lang=ALL-UNNAMED -Djava.library.path=lib \
    -Dalchemy.audioDemo=true -Dkinseam.steamDir="$W/steam" -cp "$W/cls:Kinseam.jar" org.alchemy.core.WallpaperCheck "$R/tools/tests/wallpaper.svg" > "$W/out.txt" 2>&1
s=$?
grep -aE "^(ok|FAIL|     |WALLPAPER|Exception|	at)" "$W/out.txt"
rm -rf "${W:?}"
exit $s
