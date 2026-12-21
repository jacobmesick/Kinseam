#!/bin/bash
# The left panel (Brushes / Audio tabs) comes back after a restart whichever tab was last used,
# in its own window or inside the main window.
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/dockrestart.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
fails=0
start() {
  pkill -f -- "-Dkinseam.dockRun=true"; sleep 1
  rm -f "$KINSEAM_DIR/mcp/port.txt"
  (cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
     -Dkinseam.dockRun=true -jar Kinseam.jar > dock-run.log 2>&1 &)
  for i in $(seq 45); do
    KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { sleep 2; return 0; }
    sleep 2
  done
  echo "FAIL Kinseam starts with MCP"; exit 1
}
mcp() {
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys, json; sys.path.insert(0,'tools/tests'); import kmcp; print(kmcp.text('show_panel', **json.loads(sys.argv[1])))" "$1"
}
for inside in false true; do
  start
  mcp "{\"panel\":\"audio\",\"inside\":$inside}" >/dev/null
  start
  out=$(mcp '{"panel":"audio"}' 2>&1)
  if echo "$out" | grep -q '"open": true' && ! grep -q "Exception" "$KINSEAM_DIR/dock-run.log"; then
    echo "ok   restarted on the Audio tab (inside=$inside): the panel opens"
  else
    echo "FAIL restarted on the Audio tab (inside=$inside): $(echo "$out" | head -3) $(grep -m1 Exception "$KINSEAM_DIR/dock-run.log")"
    fails=$((fails+1))
  fi
  mcp '{"panel":"brush_list"}' >/dev/null
done
mcp '{"panel":"audio","inside":false}' >/dev/null
pkill -f -- "-Dkinseam.dockRun=true"
[ $fails = 0 ] && echo "DOCK RESTART OK" || echo "DOCK RESTART FAILED $fails"
exit $fails
