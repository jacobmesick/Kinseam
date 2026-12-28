#!/bin/bash
# The step pictures of docs/NODES.md (docs/manual/nodes/step-*.png): the brush of "Your first node brush" made in the
# running program with the real mouse, just as the page tells it. Settings and brushes of its own; each step is checked.
# Sharper pictures: a 3200x2000 display and STEPS_OPTIONS=-Dsun.java2d.uiScale=2.
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python with Pillow> DISPLAY=:99 tools/manual/node_steps.sh
set -eu
cp dist/Kinseam.jar "$KINSEAM_DIR/"
JBIN=$(dirname "$JAVA")
T=$(mktemp -d); mkdir "$T/robot" "$T/brushes" "$T/home"
"$JBIN/javac" -d "$T/robot" tools/tests/org/alchemy/core/RobotDrag.java tools/manual/nodes/RobotLoop.java
rm -f "$KINSEAM_DIR/mcp/port.txt"
export KINSEAM_DIR ROBOT="$JBIN/java ${STEPS_OPTIONS:-} -cp $T/robot RobotLoop"
(cd "$KINSEAM_DIR" && HOME="$T/home" exec "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Djava.util.prefs.userRoot="$T/home" -Dalchemy.audioDemo=true -Dkinseam.noPictures=true -Dkinseam.brushesDir="$T/brushes" \
   -Dkinseam.nodeSteps=true ${STEPS_OPTIONS:-} -jar Kinseam.jar > node-steps.log 2>&1) &
trap 'pkill -f -- "-Dkinseam.nodeSteps=true" || true' EXIT
for i in $(seq 60); do
  "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && break
  sleep 1
done
"$PY" tools/manual/node_steps.py
