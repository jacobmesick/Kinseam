#!/bin/bash
# The Mac launcher (tools/mac/launcher.sh, Contents/MacOS/Kinseam) on Linux, with a stub for java.
# Checks: the user data folder is filled from a read-only bundle, java runs from it with the bundle's
# Syphon library, and a new version replaces shipped files but keeps the user's own.
# Run from the repo root:  WORK=<empty scratch folder> tools/tests/mac_launcher.sh
set -u
ok=1
need() { if [ "$1" = 0 ]; then echo "ok   $2"; else echo "FAIL $2"; ok=0; fi; }
chmod -R u+w "$WORK" 2>/dev/null; rm -rf "$WORK"; mkdir -p "$WORK"
APP="$WORK/Kinseam.app"; RES="$APP/Contents/Resources/Kinseam"; DATA="$WORK/home/Kinseam"
mkdir -p "$APP/Contents/MacOS" "$RES/lib" "$RES/modules" "$RES/shapes" "$RES/textures"
cp tools/mac/launcher.sh "$APP/Contents/MacOS/Kinseam" && chmod +x "$APP/Contents/MacOS/Kinseam"
echo jar1 > "$RES/Kinseam.jar"; echo v1 > "$RES/VERSION"; echo dylib > "$RES/lib/libsyphonbridge.dylib"
echo modA1 > "$RES/modules/a.zip"; echo shape1 > "$RES/shapes/s.svg"; echo tex1 > "$RES/textures/t.png"
cat > "$WORK/java" <<'EOF'
#!/bin/sh
pwd > "$STUB_OUT"
for a in "$@"; do echo "$a" >> "$STUB_OUT"; done
EOF
chmod +x "$WORK/java"
# every path, size and modification time, plus file checksums (chmod changes none of these)
snap() { (cd "$APP" && find . -printf '%p %s %T@\n' | sort; find . -type f -exec md5sum {} + | sort); }
launch() { snap > "$WORK/before.txt"; chmod -R a-w "$APP"; HOME="$WORK/home" KINSEAM_JAVA="$WORK/java" STUB_OUT="$WORK/stub.txt" "$APP/Contents/MacOS/Kinseam" -Dx=1 song.kinseam; local c=$?; chmod -R u+w "$APP"; snap > "$WORK/after.txt"; return $c; }

launch; need $? "launcher runs from a read-only bundle"
for f in Kinseam.jar VERSION modules/a.zip shapes/s.svg textures/t.png; do
  [ -f "$DATA/$f" ]; need $? "data folder has $f"
done
[ "$(head -1 "$WORK/stub.txt" 2>/dev/null)" = "$DATA" ]; need $? "java runs in the data folder"
grep -qx -- "-Dkinseam.syphonLib=$RES/lib/libsyphonbridge.dylib" "$WORK/stub.txt"; need $? "Syphon library comes from the bundle"
grep -qx -- "-Djava.library.path=$RES/lib" "$WORK/stub.txt"; need $? "library path is the bundle's lib"
grep -qx -- "-Dkinseam.app=$APP" "$WORK/stub.txt"; need $? "tells Kinseam where the app is (to open it again after an update)"
grep -qx -- "Kinseam.jar" "$WORK/stub.txt"; need $? "runs the data folder's Kinseam.jar"
grep -qx -- "-Dx=1" "$WORK/stub.txt"; need $? "passes its own arguments on"
d=$(grep -nx -- "-Dx=1" "$WORK/stub.txt" | cut -d: -f1); j=$(grep -nx -- "-jar" "$WORK/stub.txt" | cut -d: -f1)
[ -n "$d" ] && [ -n "$j" ] && [ "$d" -lt "$j" ]; need $? "Java options (-D) go before -jar, so Java reads them"
grep -qx -- "song.kinseam" "$WORK/stub.txt" && [ "$(tail -1 "$WORK/stub.txt")" = "song.kinseam" ]; need $? "other arguments go to Kinseam, after the jar"
cmp -s "$WORK/before.txt" "$WORK/after.txt"; need $? "nothing written inside the bundle"

# the user's own things, then a new version
echo mine > "$DATA/modules/mine.zip"; echo myshape > "$DATA/shapes/mine.svg"; echo edited > "$DATA/shapes/s.svg"
echo v2 > "$RES/VERSION"; echo jar2 > "$RES/Kinseam.jar"; echo modA2 > "$RES/modules/a.zip"
launch; need $? "launcher runs the new version"
[ "$(cat "$DATA/VERSION")" = v2 ]; need $? "VERSION updated"
[ "$(cat "$DATA/Kinseam.jar")" = jar2 ]; need $? "jar replaced"
[ "$(cat "$DATA/modules/a.zip")" = modA2 ]; need $? "shipped module replaced"
[ "$(cat "$DATA/modules/mine.zip" 2>/dev/null)" = mine ]; need $? "user module kept"
[ "$(cat "$DATA/shapes/mine.svg" 2>/dev/null)" = myshape ]; need $? "user shape kept"
[ "$(cat "$DATA/shapes/s.svg")" = edited ]; need $? "user's edit of a shipped shape kept"

# same version again: nothing is copied over the user's jar
echo patched > "$DATA/Kinseam.jar"
launch
[ "$(cat "$DATA/Kinseam.jar")" = patched ]; need $? "same version leaves the data folder alone"

chmod -R u+w "$WORK"
[ $ok = 1 ] && echo "MAC LAUNCHER OK" || echo "MAC LAUNCHER FAILED"
[ $ok = 1 ]
