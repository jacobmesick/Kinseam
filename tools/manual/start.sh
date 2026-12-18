#!/bin/bash
# Start Kinseam from dist/Kinseam.jar in $KINSEAM_DIR with MCP and the demo music, and wait for it.
# Used by the manual's picture scripts (shots.py, brush_gallery.py). JAVA / PY as for the tests.
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dalchemy.audioDemo=true -Dkinseam.manualRun=true -jar Kinseam.jar > manual-run.log 2>&1 &)
for i in $(seq 60); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && exit 0
  sleep 2
done
echo "Kinseam did not start"; tail -20 "$KINSEAM_DIR/manual-run.log"; exit 1
