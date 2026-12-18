#!/bin/sh
# Kinseam.app/Contents/MacOS/Kinseam - starts Kinseam on the Mac.
# Kinseam keeps its songs, scenes, sets, logs and modules in ~/Kinseam (KINSEAM_HOME to change it),
# never inside the app: the app may be read-only or moved by macOS (opened from Downloads).
# On the first start of a new version the shipped jar, VERSION and modules are copied there;
# shapes and textures are copied only where the user has none of that name, so their own stay.
# KINSEAM_JAVA overrides the bundled Java (for tests).

HERE=$(cd "$(dirname "$0")/../.." && pwd)
RES="$HERE/Contents/Resources/Kinseam"
DATA="${KINSEAM_HOME:-$HOME/Kinseam}"
JAVA="${KINSEAM_JAVA:-$HERE/Contents/runtime/Contents/Home/bin/java}"

mkdir -p "$DATA" || exit 1

if [ "$(cat "$DATA/VERSION" 2>/dev/null)" != "$(cat "$RES/VERSION" 2>/dev/null)" ]; then
    cp -f "$RES/Kinseam.jar" "$DATA/Kinseam.jar"
    # every shipped module file, replaced; the user's own modules are left alone
    (cd "$RES" && find modules -type f) | while IFS= read -r f; do
        mkdir -p "$DATA/$(dirname "$f")" && cp -f "$RES/$f" "$DATA/$f"
    done
    # shapes and textures: only the ones the user does not have
    for d in shapes textures; do
        [ -d "$RES/$d" ] || continue
        (cd "$RES" && find "$d" -type f) | while IFS= read -r f; do
            [ -e "$DATA/$f" ] || { mkdir -p "$DATA/$(dirname "$f")" && cp "$RES/$f" "$DATA/$f"; }
        done
    done
    # VERSION last: an interrupted copy is tried again next time
    cp -f "$RES/VERSION" "$DATA/VERSION"
fi

cd "$DATA" || exit 1
# Java options given to the app (-D..., -X...) must come before -jar; anything else goes to Kinseam.
# (POSIX sh has no arrays, so the arguments are rebuilt in place: Java options, -jar Kinseam.jar, the rest.)
n=$#
for a in "$@"; do case "$a" in -D*|-X*) set -- "$@" "$a" ;; esac; done
set -- "$@" -jar Kinseam.jar
i=0
for a in "$@"; do
    i=$((i + 1)); [ $i -le $n ] || break
    case "$a" in -D*|-X*) ;; *) set -- "$@" "$a" ;; esac
done
shift $n
exec "$JAVA" --enable-native-access=ALL-UNNAMED -XX:+UseZGC -XX:SoftMaxHeapSize=768m \
    -Xdock:name=Kinseam -Xdock:icon="$HERE/Contents/Resources/kinseam.icns" \
    -Djava.library.path="$RES/lib" \
    -Dkinseam.syphonLib="$RES/lib/libsyphonbridge.dylib" \
    -Dkinseam.app="$HERE" \
    "$@" >>kinseam-log.txt 2>>kinseam-err.txt
