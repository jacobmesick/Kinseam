#!/bin/bash
# The quick wins from the UI review: the Help menu is Kinseam's (manual, GitHub, report a problem -
# no Alchemy links), "Switch" is "Open In", the Colour Puck is spelled one way, and File > New
# clears without a question - it is in the undo history, a note says so, and Undo brings it back.
# Run from the repo root after ./build.sh:
#   KINSEAM_DIR=<a working Kinseam folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/uiwords.sh
set -u
pkill -f -- "-Dkinseam.uiwordsRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
  -Dkinseam.uiwordsRun=true -Dkinseam.noPictures=true -jar Kinseam.jar > uiwords-run.log 2>&1 &)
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

menu = kmcp.text('list_menu')
for item in ('Help/Kinseam Manual', 'Help/Kinseam on GitHub', 'Help/Report a Problem...',
             'Open In/Open in Vector App', 'Open In/Choose Bitmap App...', 'Brushes/Colour Puck'):
    need(item in menu, 'the menu has ' + item)
for gone in ('Alchemy Help', 'Alchemy Website', 'Alchemy Forum', 'Switch/', 'Color Puck'):
    need(gone not in menu, 'no more ' + gone)

def strokes():
    return json.loads(kmcp.text('performance'))['strokes']

kmcp.text('set_pen', canvas_fluid='off'); kmcp.text('clear_canvas'); time.sleep(0.5)
for y in (0.3, 0.6):
    kmcp.text('draw_stroke', points=[[0.2, y], [0.5, y + 0.05], [0.8, y]], duration_ms=150)
time.sleep(0.5)
before = strokes()
need(before >= 2, 'two strokes on the canvas: %d' % before)

kmcp.text('run_menu', path='File/New')
time.sleep(1.0)
after = strokes()   # a question box would hold the Swing thread: this call would time out
need(after == 0, 'File > New cleared without asking: %d strokes left' % after)
log = open(os.path.join(D, 'uiwords-run.log'), errors='replace').read()
need('Kinseam note: New canvas. Undo' in log, 'a note says Undo brings the drawing back')

kmcp.text('undo'); time.sleep(0.8)
back = strokes()
need(back == before, 'Undo brings the drawing back: %d of %d strokes' % (back, before))

print('FAILED %d' % fails if fails else 'UI WORDS OK')
sys.exit(1 if fails else 0)
PYEOF
rc=$?
pkill -f -- "-Dkinseam.uiwordsRun=true"
exit $rc
