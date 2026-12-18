#!/bin/bash
# React late through MCP, on the built-in demo drum loop: with 1500 ms set, the kicks stop for
# about 1.5 s (the delay starts from silence) and then carry on; back at 0 they carry on at once.
# Run from the repo root after ./build.sh:
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/react_late.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.lateRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dalchemy.audioDemo=true -Dkinseam.lateRun=true -jar Kinseam.jar > late-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
KINSEAM_DIR="$KINSEAM_DIR" timeout 120 "$PY" - <<'PYEOF'
import sys, time
sys.path.insert(0, 'tools/tests'); import kmcp
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
def kicks(): return kmcp.obj('audio_status')['kicks']
def first_kick_after(limit):
    k0, t0 = kicks(), time.time()
    while time.time() - t0 < limit:
        if kicks() != k0: return time.time() - t0
        time.sleep(0.05)
    return None
kmcp.text('select_brush', name='Glitter')   # a brush that listens, so the demo loop runs
r = kmcp.obj('audio_setup', react_late_ms=0)
need(r['react_late_ms'] == 0, 'react_late_ms 0 reported')
time.sleep(2)
t = first_kick_after(2)
need(t is not None and t < 0.8, 'no delay: kicks keep coming (%s s)' % t)
r = kmcp.obj('audio_setup', react_late_ms=1500)
need(r['react_late_ms'] == 1500, 'react_late_ms 1500 reported')
t = first_kick_after(4)
need(t is not None and 1.2 <= t <= 2.2, '1500 ms: the next kick comes about 1.5 s later (%s s)' % t)
t2 = first_kick_after(2)
need(t2 is not None and t2 < 0.8, 'then the kicks keep coming (%s s)' % t2)
bad = kmcp.call('audio_setup', react_late_ms=5000)
need(bad.get('isError') or kmcp.obj('audio_setup')['react_late_ms'] <= 2000, 'never more than 2000 ms')
r = kmcp.obj('audio_setup', react_late_ms=0)
t = first_kick_after(2)
need(r['react_late_ms'] == 0 and t is not None and t < 0.8, 'back to 0: kicks at once (%s s)' % t)
sys.exit(1 if fails else 0)
PYEOF
rc=$?
pkill -f -- "-Dkinseam.lateRun=true"
exit $rc
