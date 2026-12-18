#!/bin/bash
# NDI check. Run from the repo root after ./build.sh, on the test box:
#   KINSEAM_DIR=<folder with Kinseam.jar, lib, modules>  JAVA=<java 22+>  NDI_LIB=<libndi.so>  NDI_PY=<python with cyndilib>
#   DISPLAY=:99 tools/tests/ndi.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"; rm -f "$KINSEAM_DIR/ndi-test.log"
start() {   # $1 = ndi library path
  pkill -f -- "-Dkinseam.ndiTest=true" ; sleep 1
  rm -f "$KINSEAM_DIR/mcp/port.txt"
  (cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
     -Dkinseam.ndiTest=true -Dkinseam.ndiLib="$1" -jar Kinseam.jar >> ndi-test.log 2>&1 &)
  for i in $(seq 60); do
    KINSEAM_DIR="$KINSEAM_DIR" "$NDI_PY" -I -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && return 0
    sleep 2
  done
  echo "Kinseam did not start"; tail -20 "$KINSEAM_DIR/ndi-test.log"; return 1
}
ok=0
A=${TMPDIR:-/tmp}/kinseam-ndialpha; rm -rf "$A"; mkdir -p "$A"
"${JAVA%/java}/javac" -nowarn -cp dist/Kinseam.jar -d "$A" tools/tests/org/alchemy/ndi/NdiAlphaCheck.java 2>&1 | grep -v 'Picked up'
"$JAVA" -cp "$A:dist/Kinseam.jar" org.alchemy.ndi.NdiAlphaCheck 2>&1 | grep -v 'Picked up' | grep -q "NdiAlphaCheck OK" && echo "NdiAlphaCheck OK" || { echo "NdiAlphaCheck FAILED"; ok=1; }
start "$NDI_LIB" && KINSEAM_DIR="$KINSEAM_DIR" "$NDI_PY" -I tools/tests/ndi_check.py send || ok=1
start /nonexistent/libndi.so && KINSEAM_DIR="$KINSEAM_DIR" "$NDI_PY" -I tools/tests/ndi_check.py missing || ok=1
pkill -f -- "-Dkinseam.ndiTest=true"
grep -i "exception" "$KINSEAM_DIR/ndi-test.log" | head -5
[ $ok = 0 ] && echo "NDI TESTS OK" || echo "NDI TESTS FAILED"
exit $ok
