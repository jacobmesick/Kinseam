#!/bin/bash
# Brush Lab Flag through the whole app: a Flag stroke stays held where it was started, the rest
# swings downwind in its own wind, it keeps its length, the canvas fluid pushes it, it settles after
# Flow time and stays on the canvas; the Banner and Streamer examples draw.
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/drift.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
PATH="$(dirname "$JAVA"):$PATH" ./build-module.sh modules-2.0/brushLab "$KINSEAM_DIR/modules" >/dev/null || { echo "FAIL the Brush Lab module builds"; exit 1; }
pkill -f -- "-Dkinseam.flagRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true -Dkinseam.flagRun=true \
   -Dkinseam.noPictures=true -jar Kinseam.jar > flag-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
sleep 3
KINSEAM_DIR="$KINSEAM_DIR" timeout 400 "$PY" - <<'PYEOF'
import sys, os, re, time, math
sys.path.insert(0, 'tools/tests'); import kmcp
kmcp.TIMEOUT = 60
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
D = os.environ['KINSEAM_DIR']
def pts(tag):
    path = os.path.join(D, 'flag-%s.svg' % tag)
    kmcp.text('canvas_file', action='export_vector', path=path)
    out = []
    for d in re.findall(r'<path[^>]* d="([^"]+)"', open(path).read()):
        v = [float(x) for x in re.findall(r'-?\d+(?:\.\d+)?', d)]
        out.append(list(zip(v[0::2], v[1::2])))
    return out
def perim(p):
    return sum(math.hypot(p[i][0] - p[i - 1][0], p[i][1] - p[i - 1][1]) for i in range(1, len(p)))
st = kmcp.obj('kinseam_status')
W, H = [int(v) for v in re.match(r'(\d+)x(\d+)', st['canvas']).groups()]
kmcp.obj('set_pen', canvas_fluid='medium')
FLAG = ('name = Flag Try\nflow.source = flag\nflow.walls = edge\nflow.pin = %s\nflow.wind = %d\nflow.angle = 90\nflow.flutter = %d\n'
        'flow.droop = 0\nflow.stir = 0\nflow.time = %s\nflow.easeout = %s\nlayer = ribbon\nL1.width = 4\nL1.taper = 0\n')
def use(name, text):
    kmcp.text('brush_lab', action='save', name=name, text=text)
    kmcp.text('brush_lab', action='use', name=name)
x0, x1, y = 0.30, 0.50, 0.40
L = (x1 - x0) * W
line = [[x0 + (x1 - x0) * i / 20, y] for i in range(21)]
# 1. pinned at the start, wind blowing down (90 from the line)
kmcp.text('clear_canvas'); time.sleep(0.4)
use('Flag Try', FLAG % ('start', 300, 0, '60', '2'))
kmcp.text('draw_stroke', points=line, duration_ms=300)
time.sleep(0.15)
a = pts('a')
time.sleep(3)
b = pts('b')
need(len(a) == 1 and len(b) == 1, 'one ribbon on the canvas (%d, %d)' % (len(a), len(b)))
if len(b) == 1:
    pb = b[0]
    px, py = x0 * W, y * H
    near = min(math.hypot(qx - px, qy - py) for qx, qy in pb)
    need(near < 8, 'the start stays where it was drawn (nearest ink %.1f px)' % near)
    low = max(qy for _, qy in pb)
    need(low > py + 0.6 * L, 'the rest swings downwind (lowest %.0f, pin at %.0f, length %.0f)' % (low, py, L))
    far = max(math.hypot(qx - px, qy - py) for qx, qy in pb)
    need(abs(far - L) < 0.08 * L + 6, 'it keeps its length (reach %.0f of %.0f px)' % (far, L))
    need(abs(perim(pb) - perim(a[0])) < 0.12 * perim(a[0]), 'its outline is as long as drawn (%.0f -> %.0f)' % (perim(a[0]), perim(pb)))
    need(all(0 <= qx <= W and 0 <= qy <= H for qx, qy in pb), 'it stays on the canvas')
# 2. pinned at both ends: both stay, the middle bows down
kmcp.text('clear_canvas'); time.sleep(0.4)
use('Flag Try', FLAG % ('both', 300, 0, '60', '2'))
kmcp.text('draw_stroke', points=line, duration_ms=300)
time.sleep(3)
c = pts('c')
if len(c) == 1:
    pc = c[0]
    ends = [min(math.hypot(qx - ex * W, qy - y * H) for qx, qy in pc) for ex in (x0, x1)]
    need(max(ends) < 8, 'Both ends: both stay (%.1f, %.1f px)' % tuple(ends))
    need(max(qy for _, qy in pc) > y * H + 0.1 * L, 'and the middle bows downwind')
else:
    need(False, 'Both ends: one ribbon (%d)' % len(c))
# 3. flutter keeps it moving; then Flow time over: it settles and stops
kmcp.text('clear_canvas'); time.sleep(0.4)
use('Flag Try', FLAG % ('start', 200, 100, '60', '2'))
kmcp.text('draw_stroke', points=line, duration_ms=300)
time.sleep(2)
d1 = pts('d1'); time.sleep(0.3); d2 = pts('d2')
if len(d1) == 1 and len(d2) == 1 and len(d1[0]) == len(d2[0]):
    mv = max(math.hypot(p[0] - q[0], p[1] - q[1]) for p, q in zip(d1[0], d2[0]))
    need(mv > 4, 'Flutter keeps it waving (%.0f px in 0.3 s)' % mv)
else:
    need(len(d1) == 1 and len(d2) == 1, 'Flutter keeps it waving (outline changed size: moving)')
kmcp.text('clear_canvas'); time.sleep(0.4)
use('Flag Try', FLAG % ('start', 200, 60, '0.5', '0.5'))
kmcp.text('draw_stroke', points=line, duration_ms=300)
time.sleep(6)
e1 = pts('e1'); time.sleep(1); e2 = pts('e2')
need(e1 == e2 and len(e1) == 1, 'after Flow time and Ease out it stops (the same outline 1 s apart)')
need(kmcp.obj('performance').get('canvas_fluid', {}) is not None, 'performance still answers')
# 4. the canvas fluid alone (no wind) moves it: a stir next to it
kmcp.text('clear_canvas'); time.sleep(0.4)
use('Flag Try', FLAG % ('start', 0, 0, '60', '2'))
kmcp.text('draw_stroke', points=line, duration_ms=300)
time.sleep(0.2)
f1 = pts('f1')
kmcp.text('brush_lab', action='save', name='Flag Stir', text='name = Flag Stir\nflow.source = fluid\nflow.strength = 300\nflow.stir = 200\nflow.time = 60\nlayer = ribbon\nL1.width = 2\n')
kmcp.text('brush_lab', action='use', name='Flag Stir')
kmcp.text('draw_stroke', points=[[0.55, 0.36 + 0.01 * i] for i in range(0)] + [[0.55 - 0.012 * i, 0.43] for i in range(25)], duration_ms=300)
time.sleep(2)
f2 = pts('f2')
flag2 = f2[0] if f2 else []
moved = len(f1) == 1 and len(flag2) == len(f1[0]) and max(math.hypot(p[0] - q[0], p[1] - q[1]) for p, q in zip(f1[0], flag2)) > 3
need(moved or (len(f1) == 1 and len(flag2) != len(f1[0])), 'no wind: a stir in the canvas fluid moves it')
# 5. the examples
for n in ('Banner', 'Streamer'):
    kmcp.text('clear_canvas'); time.sleep(0.3)
    r = kmcp.text('brush_lab', action='use', name=n)
    kmcp.text('draw_stroke', points=line, duration_ms=300)
    time.sleep(1.5)
    g = pts('g')
    need(len(g) >= 1 and 'flag' in kmcp.text('brush_lab', action='get', name=n), '%s draws and is a flag' % n)
kmcp.text('clear_canvas')
for n in ('Flag Try', 'Flag Stir'):
    kmcp.text('brush_lab', action='delete', name=n)
print('FLAG TESTS OK' if fails == 0 else 'FLAG TESTS FAILED %d' % fails)
sys.exit(1 if fails else 0)
PYEOF
rc=$?
pkill -f -- "-Dkinseam.flagRun=true"
grep -q "Exception" "$KINSEAM_DIR/flag-run.log" && { echo "FAIL exceptions in the log"; grep -m3 -A4 Exception "$KINSEAM_DIR/flag-run.log"; exit 1; }
exit $rc
