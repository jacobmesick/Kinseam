#!/bin/bash
# Effects only on my screen, in the whole app on the graphics card: the picture that goes out never has them, while
# drawing, at pen lift and after Clear, with the output see-through and solid.
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> DISPLAY=:99 tools/tests/cleanfeed.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
OUT=$(mktemp -d)
"$(dirname "$JAVA")/javac" -nowarn -sourcepath tools/tests -cp dist/Kinseam.jar -d "$OUT" tools/tests/org/alchemy/core/CleanFeedLive.java || { echo "FAIL the test compiles"; exit 1; }
(cd "$KINSEAM_DIR" && timeout 100 "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.gpu=true \
   -Dkinseam.spoutDryRun=true -Dkinseam.noPictures=true -cp "$OUT:Kinseam.jar" org.alchemy.core.CleanFeedLive > cleanfeed-run.log 2>&1)
grep "^ok  \|^FAIL" "$KINSEAM_DIR/cleanfeed-run.log"
code=1
grep -q "CLEAN FEED LIVE OK" "$KINSEAM_DIR/cleanfeed-run.log" && code=0 || grep -a "Exception" -A4 "$KINSEAM_DIR/cleanfeed-run.log" | head -12
rm -r "$OUT"
[ $code = 0 ] && echo "CLEANFEED OK"
exit $code
