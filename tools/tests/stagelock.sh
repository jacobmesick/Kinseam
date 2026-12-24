#!/bin/bash
# Stage Lock: File > Stage Lock refuses New, Exit, Restart, installing an update, Unload Session
# and Open Set (greyed out with the reason; refused with a note), while drawing and Clear keep
# working; turning it off puts everything back. kinseam_status reports it.
# Run from the repo root after ./build.sh:
#   KINSEAM_DIR=<a working Kinseam folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/stagelock.sh
set -u
pkill -f -- "-Dkinseam.stagelockRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
  -Dkinseam.stagelockRun=true -Dkinseam.noPictures=true -jar Kinseam.jar > stagelock-run.log 2>&1 &)
up=0
for i in $(seq 60); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
[ $up = 1 ] || { echo "FAIL Kinseam did not start"; exit 1; }

KINSEAM_DIR="$KINSEAM_DIR" "$PY" - <<'PYEOF'
import sys, os, time, json
sys.path.insert(0, 'tools/tests'); import kmcp
kmcp.TIMEOUT = 60
D = os.environ['KINSEAM_DIR']
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1

def status():
    return json.loads(kmcp.text('kinseam_status'))
def strokes():
    return json.loads(kmcp.text('performance'))['strokes']
def log():
    return open(os.path.join(D, 'stagelock-run.log'), errors='replace').read()
def menu_says(path):
    try:
        return kmcp.text('run_menu', path=path)
    except Exception as e:
        return 'ERROR ' + str(e)
def draw(y):
    kmcp.text('draw_stroke', points=[[0.2, y], [0.5, y + 0.05], [0.8, y]], duration_ms=150)

need(status().get('stage_lock') is False, 'Kinseam starts unlocked')
kmcp.text('set_pen', canvas_fluid='off'); kmcp.text('clear_canvas'); time.sleep(0.4)
draw(0.3); draw(0.6); time.sleep(0.5)

kmcp.text('sets', action='save', name='stagelock-test', overwrite=True)
menu_says('File/Stage Lock'); time.sleep(0.6)
need(status().get('stage_lock') is True, 'File > Stage Lock locks')
need('File/Stage Lock  [on]' in kmcp.text('list_menu'), 'the menu item is ticked')
need('Kinseam: Stage Lock on' in log(), 'the log says so')

for path in ('File/New', 'File/Exit', 'Help/Restart Kinseam', 'Help/Install update and restart...', 'Session/Open Set...'):
    said = menu_says(path)
    need('disabled' in said and 'Stage Lock is on' in said, path + ' is greyed out and says why: ' + said[-70:])
time.sleep(1.0)
need(strokes() == 2, 'the drawing is still there: %d strokes' % strokes())

try:
    got = kmcp.text('sets', action='open', name='stagelock-test')
except Exception as e:
    got = str(e)
need('Stage Lock' in got, 'opening a set through MCP is refused: ' + got[:90])
for f in ('stagelock-test.kset',):
    p = os.path.join(D, 'Sets', f)
    if os.path.exists(p): os.remove(p)

draw(0.8); time.sleep(0.5)
need(strokes() == 3, 'drawing still works while locked: %d strokes' % strokes())
kmcp.text('clear_canvas'); time.sleep(0.5)
need(strokes() == 0, 'Clear still works while locked (it is used on the beat)')
kmcp.text('undo'); time.sleep(0.6)

menu_says('File/Stage Lock'); time.sleep(0.6)
need(status().get('stage_lock') is False, 'File > Stage Lock again unlocks')
said = menu_says('File/New'); time.sleep(1.0)
need(said.startswith('Ran') and strokes() == 0, 'unlocked, New works again: ' + said[:40])

print('FAILED %d' % fails if fails else 'STAGE LOCK OK')
sys.exit(1 if fails else 0)
PYEOF
rc=$?
pkill -f -- "-Dkinseam.stagelockRun=true"
exit $rc
