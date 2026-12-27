#!/bin/bash
# Lifting the pen with the see-through output on, in the whole app: it adds the stroke to the picture instead of drawing
# everything again, and the stroke is never missing from what goes out. On the processor, then on the graphics card.
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> DISPLAY=:99 tools/tests/penlift.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
OUT=$(mktemp -d)
"$(dirname "$JAVA")/javac" -nowarn -sourcepath tools/tests -cp dist/Kinseam.jar -d "$OUT" tools/tests/org/alchemy/core/PenLiftLive.java || { echo "FAIL the test compiles"; exit 1; }
code=0
for gpu in false true; do
  (cd "$KINSEAM_DIR" && timeout 90 "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.gpu=$gpu \
     -Dkinseam.spoutDryRun=true -Dkinseam.noPictures=true -cp "$OUT:Kinseam.jar" org.alchemy.core.PenLiftLive > penlift-run.log 2>&1)
  grep "^ok  \|^FAIL" "$KINSEAM_DIR/penlift-run.log"
  grep -q "PEN LIFT LIVE OK" "$KINSEAM_DIR/penlift-run.log" || { code=1; grep -a "Exception" "$KINSEAM_DIR/penlift-run.log" | head -3; }
  grep -q "$([ $gpu = true ] && echo 'graphics card:' || echo 'processor:')" "$KINSEAM_DIR/penlift-run.log" || { echo "FAIL it ran on the one it should"; code=1; }
done
rm -r "$OUT"
[ $code = 0 ] && echo "PENLIFT OK"
exit $code
