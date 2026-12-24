#!/bin/bash
# The History list (Edit > History...): every undo step by name, a click jumps straight back to one,
# and forward again; the crash-restore offer is tested in its own check.
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/history.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.historyRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
  -Dkinseam.historyRun=true -Dkinseam.noPictures=true -jar Kinseam.jar > history-run.log 2>&1 &)
up=0
for i in $(seq 60); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" </dev/null >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
[ $up = 1 ] || { echo "FAIL Kinseam did not start"; exit 1; }
sleep 2

KINSEAM_DIR="$KINSEAM_DIR" timeout 300 "$PY" - <<'PYEOF'
import sys, json, time, math
sys.path.insert(0, 'tools/tests'); import kmcp
kmcp.TIMEOUT = 60
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1

def hist(**a):
    return json.loads(kmcp.text('history', **a))
def strokes():
    return json.loads(kmcp.text('kinseam_status'))['strokes']
def blob(k):
    return [[0.15 + 0.15 * k + 0.04 * math.cos(i / 6.0 * math.pi), 0.5 + 0.05 * math.sin(i / 6.0 * math.pi)] for i in range(13)]

menu = kmcp.text('list_menu')
need('Edit/History...' in menu, 'Edit has History...')

kmcp.text('set_pen', canvas_fluid='off')
kmcp.text('select_brush', name='Shapes')
kmcp.text('clear_canvas'); time.sleep(0.5)
before = hist()['done']
for k in range(3):
    kmcp.text('draw_stroke', points=blob(k), duration_ms=120)
    time.sleep(0.4)
h = hist()
mine = h['steps'][before:]
need(h['done'] == before + 3 and [s['name'] for s in mine] == ['Stroke'] * 3, 'three strokes are three named steps: %s' % mine)
n3 = strokes()
need(n3 >= 3, 'three strokes on the canvas: %d' % n3)

h = hist(action='jump', to=before + 1)
time.sleep(0.5)
need(h['done'] == before + 1, 'a click on the first stroke goes back to it in one go (done %d)' % h['done'])
need([s['undone'] for s in h['steps'][before:]] == [False, True, True], 'the two later strokes show as undone')
n1 = strokes()
need(n1 < n3 and n1 >= 1, 'and are off the canvas: %d -> %d' % (n3, n1))

h = hist(action='jump', to=before + 3)
time.sleep(0.5)
need(h['done'] == before + 3 and strokes() == n3, 'a click on the last step brings them all back: %d' % strokes())

h = hist(action='jump', to=0)
time.sleep(0.5)
need(h['done'] == 0, 'jump to the start undoes everything')
hist(action='jump', to=len(h['steps']))

r = kmcp.call('history', action='jump', to=9999)
need(r.get('isError') and 'to must be' in r['content'][0]['text'], 'a step that is not there is refused: ' + r['content'][0]['text'][:50])

kmcp.text('run_menu', path='Edit/History...')
time.sleep(1)
print('HISTORY OK' if fails == 0 else 'FAILED %d' % fails)
sys.exit(1 if fails else 0)
PYEOF
rc=$?
DISPLAY=${DISPLAY:-:99} import -window root "${SHOT:-/tmp/history.png}" 2>/dev/null

# ---- a crash with Keep Canvas Between Restarts off: the next start offers the safety copy
KINSEAM_DIR="$KINSEAM_DIR" "$PY" - <<'PYEOF' || rc=1
import sys, os, time, math
sys.path.insert(0, 'tools/tests'); import kmcp
D = os.environ['KINSEAM_DIR']
keep = [l for l in kmcp.text('list_menu', filter='Keep Canvas').splitlines() if 'Keep Canvas' in l]
open(os.path.join(D, 'history-keep-was.txt'), 'w').write('on' if keep and '[on]' in keep[0] else 'off')
if keep and '[on]' in keep[0]:
    kmcp.text('run_menu', path='Session/Keep Canvas Between Restarts')
kmcp.text('clear_canvas'); time.sleep(0.3)
kmcp.text('draw_stroke', points=[[0.3 + 0.1 * math.cos(i / 4.0), 0.5 + 0.1 * math.sin(i / 4.0)] for i in range(26)], duration_ms=150)
time.sleep(0.5)
# the safety copy the autosave would make a minute later
kmcp.text('canvas_file', action='save', path=os.path.join(D, 'canvas-crash.kcanvas'))
time.sleep(1)
print('ok   kept a safety copy' if os.path.isfile(os.path.join(D, 'canvas-crash.kcanvas')) else 'FAIL no safety copy')
PYEOF
pkill -9 -f -- "-Dkinseam.historyRun=true"; sleep 2   # a crash: no clean exit, the marker stays
if [ -f "$KINSEAM_DIR/kinseam-running.mark" ]; then echo "ok   the running marker outlives a crash"; else echo "FAIL no running marker after a crash"; rc=1; fi
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
  -Dkinseam.historyRun=true -Dkinseam.noPictures=true -jar Kinseam.jar > history-run2.log 2>&1 &)
for i in $(seq 60); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" </dev/null >/dev/null 2>&1 && break
  sleep 2
done
sleep 5
if grep -q "Kinseam offer: Kinseam closed unexpectedly. Restore the canvas from" "$KINSEAM_DIR/history-run2.log"; then
  echo "ok   after the crash it offers the canvas back: $(grep -o 'Restore the canvas from [^?]*' "$KINSEAM_DIR/history-run2.log")"
else echo "FAIL no restore offer after a crash"; rc=1; fi
DISPLAY=${DISPLAY:-:99} import -window root "${SHOT2:-/tmp/history-offer.png}" 2>/dev/null
# put Keep back as it was, and close properly: no marker, no copy
KINSEAM_DIR="$KINSEAM_DIR" "$PY" - <<'PYEOF'
import sys, os
sys.path.insert(0, 'tools/tests'); import kmcp
D = os.environ['KINSEAM_DIR']
if open(os.path.join(D, 'history-keep-was.txt')).read() == 'on':
    kmcp.text('run_menu', path='Session/Keep Canvas Between Restarts')
os.remove(os.path.join(D, 'history-keep-was.txt'))
kmcp.text('clear_canvas')   # nothing to ask about on the way out
try:
    kmcp.text('run_menu', path='File/Exit')
except Exception:
    pass
PYEOF
sleep 4
pkill -f -- "-Dkinseam.historyRun=true"
if [ ! -f "$KINSEAM_DIR/kinseam-running.mark" ] && [ ! -f "$KINSEAM_DIR/canvas-crash.kcanvas" ]; then
  echo "ok   a clean exit leaves no marker and no safety copy"
else echo "FAIL a clean exit left the marker or the copy"; rc=1; rm -f "$KINSEAM_DIR/kinseam-running.mark" "$KINSEAM_DIR/canvas-crash.kcanvas"; fi
[ $rc = 0 ] && echo "HISTORY AND RESTORE OK"
exit $rc
