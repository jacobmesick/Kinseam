#!/bin/bash
# Kinseam Self-Test report: written on demand, on the Mac's first start of a new version, and by
# -Dkinseam.selfTestExit=true (write the report, exit 0 if the required parts passed, else 2).
# Run from the repo root after ./build.sh:
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> NDI_LIB=<libndi.so> DISPLAY=:99 tools/tests/selftest.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.selfTestRun=true"; sleep 1
ok=1
need() { if [ "$1" = 0 ]; then echo "ok   $2"; else echo "FAIL $2"; ok=0; fi; }
run() {  # run [extra -D args...]: one self-test run, report left in $KINSEAM_DIR/kinseam-selftest.txt
  rm -f "$KINSEAM_DIR/kinseam-selftest.txt"
  (cd "$KINSEAM_DIR" && timeout 120 "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib \
     -Dkinseam.selfTestRun=true -Dkinseam.selfTestExit=true "$@" -jar Kinseam.jar > selftest-run.log 2>&1)
}
R="$KINSEAM_DIR/kinseam-selftest.txt"
first=""

run -Dkinseam.ndiLib=/nonexistent/libndi.so
code=$?
need $code "exits 0 when the required parts pass (exit $code)"
[ -f "$R" ]; need $? "kinseam-selftest.txt is written"
if [ -f "$R" ]; then
  keys=$(grep -oE '^[A-Za-z ]+:' "$R" | tr '\n' '|')
  want="Kinseam:|Date:|Machine:|Chip:|OS:|Java:|Graphics card:|Spout:|NDI:|Music input:|MIDI:|Recent errors:|"
  [ "${keys:0:${#want}}" = "$want" ]; need $? "keys in order (got $keys)"
  grep -qx "Spout: n/a" "$R"; need $? "Spout is n/a on Linux"
  grep -qx "NDI: NOT INSTALLED" "$R"; need $? "NDI: NOT INSTALLED without NDI ($(grep '^NDI:' "$R"))"
  grep -qE "^Graphics card: (OK|FALLBACK) " "$R"; need $? "graphics card line: $(grep '^Graphics card:' "$R")"
  first=$(head -1 "$R")
fi

run -Dkinseam.ndiLib="$NDI_LIB"
grep -qx "NDI: OK" "$R"; need $? "NDI: OK with the NDI library ($(grep '^NDI:' "$R" 2>/dev/null))"

# The read_log tool gives the same report from a running Kinseam
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dkinseam.selfTestRun=true -jar Kinseam.jar > selftest-mcp.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
need $((1-up)) "Kinseam starts with MCP"
if [ $up = 1 ]; then
  got=$(KINSEAM_DIR="$KINSEAM_DIR" timeout 90 "$PY" -c "
import sys; sys.path.insert(0,'tools/tests'); import kmcp
r = kmcp.call('read_log', which='selftest')
print([c['text'] for c in r['content'] if c['type']=='text'][0].split('\n')[0])")
  [ -n "$first" ] && [ "$got" = "$first" ]; need $? "read_log selftest starts with the report's first line ($got)"
fi
pkill -f -- "-Dkinseam.selfTestRun=true"
[ $ok = 1 ] && echo "SELFTEST OK" || echo "SELFTEST FAILED"
[ $ok = 1 ]
