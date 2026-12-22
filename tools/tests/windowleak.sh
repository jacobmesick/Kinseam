#!/bin/bash
# Window handles: Windows lets a program hold 10,000, and Kinseam used to leak a hidden dialog for every
# slider it made (Brush Lab, the weight check, brush pictures, every brush's toolbar), until it ran out.
# Here the whole app switches brushes and weighs them over and over: the windows it holds stay steady.
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/windowleak.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.leakRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true -Dkinseam.leakRun=true \
   -jar Kinseam.jar > leak-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
sleep 5
KINSEAM_DIR="$KINSEAM_DIR" timeout 600 "$PY" - <<'PYEOF'
import sys, time
sys.path.insert(0, 'tools/tests'); import kmcp
kmcp.TIMEOUT = 120
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
def held():
    return kmcp.obj('performance')['windows_held']
import re
names = [re.sub(r'\s\s.*$', '', b) for b in kmcp.obj('list_brushes').get('brushes', [])]
names = [n for n in names if n and n not in ('Mic Input',)][:12]
need(len(names) >= 6, 'brushes to switch between: %d' % len(names))
for n in names:          # (first time round: each brush's own toolbar is made once, that's allowed)
    kmcp.text('select_brush', name=n)
time.sleep(1)
start = held()
for rnd in range(3):
    for n in names:
        kmcp.text('select_brush', name=n)
    for n in names[:4]:
        kmcp.text('brush_cost', action='brush', brush=n)
time.sleep(2)
end = held()
print('     windows held: %d before, %d after 3 rounds of %d brushes and 12 weighings' % (start, end, len(names)))
need(end - start <= 2, 'switching brushes and weighing them leaves no windows behind (%+d)' % (end - start))
print('WINDOWLEAK OK' if fails == 0 else 'WINDOWLEAK FAILED %d' % fails)
sys.exit(1 if fails else 0)
PYEOF
rc=$?
pkill -f -- "-Dkinseam.leakRun=true"
exit $rc
