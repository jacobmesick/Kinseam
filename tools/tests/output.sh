#!/bin/sh
# Output naming/switching check. Run from the repo root after ./build.sh. Needs an X display (DISPLAY=:99 on the test box).
set -e
OUT=${TMPDIR:-/tmp}/kinseam-outputcheck
rm -rf "$OUT" && mkdir -p "$OUT"
javac -nowarn -cp dist/Kinseam.jar -d "$OUT" tools/tests/org/alchemy/core/OutputCheck.java 2>&1 | grep -v 'Picked up' || true
java -cp "$OUT:dist/Kinseam.jar" org.alchemy.core.OutputCheck 2>&1 | grep -v 'Picked up'
javac -nowarn -cp dist/Kinseam.jar -d "$OUT" tools/tests/org/alchemy/spout/SyphonPathCheck.java 2>&1 | grep -v 'Picked up' || true
java -cp "$OUT:dist/Kinseam.jar" org.alchemy.spout.SyphonPathCheck 2>&1 | grep -v 'Picked up' > "$OUT/path.txt" || true
cat "$OUT/path.txt"; grep -q "SyphonPathCheck OK" "$OUT/path.txt"
javac -nowarn -cp dist/Kinseam.jar -d "$OUT" tools/tests/org/alchemy/core/TwoColourCheck.java 2>&1 | grep -v 'Picked up' || true
java -cp "$OUT:dist/Kinseam.jar" org.alchemy.core.TwoColourCheck 2>&1 | grep -v 'Picked up' > "$OUT/two.txt" || true
cat "$OUT/two.txt"; grep -q "TwoColourCheck OK" "$OUT/two.txt"
