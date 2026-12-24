#!/bin/bash
# Brush Lab Keep (Life): a brush with Keep 3 keeps its last 3 strokes - one more dissolves its oldest -
# and never touches strokes of other brushes, drawn before or after. Counted in the SVG export.
# Run from the repo root after ./build.sh (and the brushLab module built into KINSEAM_DIR):
#   KINSEAM_DIR=<a working Kinseam folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/keep.sh
set -u
pkill -f -- "-Dkinseam.keepRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
  -Dkinseam.keepRun=true -Dkinseam.noPictures=true -jar Kinseam.jar > keep-run.log 2>&1 &)
up=0
for i in $(seq 60); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
[ $up = 1 ] || { echo "FAIL Kinseam did not start"; exit 1; }

KINSEAM_DIR="$KINSEAM_DIR" "$PY" - <<'PYEOF'
import sys, os, time
sys.path.insert(0, 'tools/tests'); import kmcp
kmcp.TIMEOUT = 120
D = os.environ['KINSEAM_DIR']
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1

PLAIN = """name = Keep Test Plain
layer = shape
L1.colour = mine
L1.opacity = 255
"""
KEEP = """name = Keep Test Three
life.keep = 3
life.dissolve = 300
layer = shape
L1.colour = mine
L1.opacity = 255
"""
for t in (PLAIN, KEEP):
    kmcp.text('brush_lab', action='save', name=t.split('\n')[0][7:], text=t)
got = kmcp.text('brush_lab', action='get', name='Keep Test Three') or ''
need('life.keep = 3' in got, 'the brush keeps its Keep setting: %s' % ('life.keep = 3' in got))

def paths():
    out = os.path.join(D, 'keep-test.svg')
    if os.path.exists(out): os.remove(out)
    kmcp.text('canvas_file', action='export_vector', path=out)
    for i in range(40):
        if os.path.exists(out) and os.path.getsize(out) > 0: break
        time.sleep(0.25)
    time.sleep(0.3)
    s = open(out).read()
    os.remove(out)
    return s.count('<path')

def blob(k, y):
    import math
    return [[0.1 + 0.08 * k + 0.03 * math.cos(i / 6.0 * math.pi), y + 0.05 * math.sin(i / 6.0 * math.pi)] for i in range(13)]

kmcp.text('set_pen', canvas_fluid='off'); kmcp.text('clear_canvas'); time.sleep(0.5)
base = paths()
kmcp.text('brush_lab', action='use', name='Keep Test Plain')
for k in range(4):
    kmcp.text('draw_stroke', points=blob(k, 0.2), duration_ms=150)
time.sleep(0.5)
plain = paths() - base
need(plain >= 4, 'four strokes of an ordinary brush: %d shapes' % plain)

kmcp.text('brush_lab', action='use', name='Keep Test Three')
kmcp.text('draw_stroke', points=blob(0, 0.6), duration_ms=150)
time.sleep(0.5)
one = paths() - base - plain
need(one >= 1, 'one Keep stroke: %d shapes' % one)
for k in range(1, 5):
    kmcp.text('draw_stroke', points=blob(k, 0.6), duration_ms=150)
    time.sleep(0.3)
time.sleep(1.5)
now = paths() - base
need(now == plain + 3 * one, 'five strokes of the Keep 3 brush: three stay, the ordinary strokes all stay (%d shapes, want %d)' % (now, plain + 3 * one))

kmcp.text('brush_lab', action='use', name='Keep Test Plain')
for k in range(4, 8):
    kmcp.text('draw_stroke', points=blob(k, 0.2), duration_ms=150)
time.sleep(1.5)
after = paths() - base
need(after == 2 * plain + 3 * one, 'four more ordinary strokes: nothing dissolves (%d shapes, want %d)' % (after, 2 * plain + 3 * one))

kmcp.text('brush_lab', action='use', name='Keep Test Three')
kmcp.text('draw_stroke', points=blob(5, 0.8), duration_ms=150)
time.sleep(1.5)
last = paths() - base
need(last == after, 'one more Keep stroke: its oldest goes, the count stays (%d shapes)' % last)

for n in ('Keep Test Plain', 'Keep Test Three'):
    kmcp.text('brush_lab', action='delete', name=n)
print('KEEP TESTS OK' if fails == 0 else '%d FAILED' % fails)
sys.exit(1 if fails else 0)
PYEOF
rc=$?
pkill -f -- "-Dkinseam.keepRun=true"
exit $rc
