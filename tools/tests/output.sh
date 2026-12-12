#!/bin/sh
# Output naming/switching check. Run from the repo root after ./build.sh. Needs an X display (DISPLAY=:99 on the test box).
set -e
OUT=${TMPDIR:-/tmp}/kinseam-outputcheck
rm -rf "$OUT" && mkdir -p "$OUT"
javac -nowarn -cp dist/Kinseam.jar -d "$OUT" tools/tests/org/alchemy/core/OutputCheck.java 2>&1 | grep -v 'Picked up' || true
java -cp "$OUT:dist/Kinseam.jar" org.alchemy.core.OutputCheck 2>&1 | grep -v 'Picked up'
