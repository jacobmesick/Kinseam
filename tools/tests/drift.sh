#!/bin/bash
# Brush Lab Driftwood through the whole app: a Driftwood stroke floats in the canvas fluid as one
# solid piece - the current carries and turns it, its shape never changes; pieces never overlap;
# it stays on the canvas; ink flows round it; clearing the canvas stops it; it exports as vector.
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/drift.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
PATH="$(dirname "$JAVA"):$PATH" ./build-module.sh modules-2.0/brushLab "$KINSEAM_DIR/modules" >/dev/null || { echo "FAIL the Brush Lab module builds"; exit 1; }
pkill -f -- "-Dkinseam.driftRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true -Dkinseam.driftRun=true \
   -Dkinseam.noPictures=true -jar Kinseam.jar > drift-run.log 2>&1 &)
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
def paths(tag):
    path = os.path.join(D, 'drift-%s.svg' % tag)
    kmcp.text('canvas_file', action='export_vector', path=path)
    return re.findall(r'<path[^>]* d="([^"]+)"', open(path).read())
def pts(d):
    v = [float(x) for x in re.findall(r'-?\d+(?:\.\d+)?', d)]
    return list(zip(v[0::2], v[1::2]))
def centre(p):
    return sum(x for x, _ in p) / len(p), sum(y for _, y in p) / len(p)
def inside(x, y, poly):
    c = False
    j = len(poly) - 1
    for i in range(len(poly)):
        xi, yi = poly[i]; xj, yj = poly[j]
        if (yi > y) != (yj > y) and x < (xj - xi) * (y - yi) / (yj - yi + 1e-12) + xi:
            c = not c
        j = i
    return c
st = kmcp.obj('kinseam_status')
W, H = [int(v) for v in re.match(r'(\d+)x(\d+)', st['canvas']).groups()]
def perf():
    return kmcp.obj('performance')
kmcp.obj('set_pen', canvas_fluid='medium')
PIECE = ('name = Drift Try\nflow.source = driftwood\nflow.walls = both\nflow.weight = %d\nflow.spin = 100\nflow.stir = 0\nflow.time = 60\n'
         'layer = %s\n')
STIR = ('name = Drift Stir\nflow.source = fluid\nflow.walls = both\nflow.strength = 300\nflow.size = 250\nflow.stir = 200\nflow.time = 60\n'
        'layer = ribbon\nL1.width = 2\n')
def use(name, text):
    kmcp.text('brush_lab', action='save', name=name, text=text)
    kmcp.text('brush_lab', action='use', name=name)
def stir_round(r=0.3, k=40):
    use('Drift Stir', STIR)
    kmcp.text('draw_stroke', points=[[0.5 + r * H / W * math.cos(2 * math.pi * i / k), 0.5 + r * math.sin(2 * math.pi * i / k)] for i in range(k + 1)],
              duration_ms=900)
# one piece, an L (so a turn shows), in a stirred fluid
kmcp.text('clear_canvas'); time.sleep(0.4)
use('Drift Try', PIECE % (20, 'ribbon\nL1.width = 6'))
kmcp.text('draw_stroke', points=[[0.42, 0.40], [0.42, 0.55], [0.52, 0.55]], duration_ms=300)
stir_round()
time.sleep(0.2)
a = paths('a')
time.sleep(3)
b = paths('b')
pa, pb = pts(a[0]), pts(b[0])
need(len(pa) == len(pb) and len(pa) > 6, 'the piece keeps its outline (%d -> %d points)' % (len(pa), len(pb)))
if len(pa) == len(pb) and len(pa) > 6:
    ca, cb = centre(pa), centre(pb)
    ang = lambda p, c, i: math.atan2(p[i][1] - c[1], p[i][0] - c[0])
    turn = abs(math.remainder(ang(pb, cb, 0) - ang(pa, ca, 0), 2 * math.pi))
    moved = math.hypot(cb[0] - ca[0], cb[1] - ca[1])
    need(moved > 3 or turn > 0.03, 'the current carries or turns it (moved %.0f px, turned %.2f rad)' % (moved, turn))
    step = max(1, len(pa) // 25)
    worst = 0
    for i in range(0, len(pa), step):
        for j in range(i + step, len(pa), step):
            da = math.hypot(pa[i][0] - pa[j][0], pa[i][1] - pa[j][1])
            db = math.hypot(pb[i][0] - pb[j][0], pb[i][1] - pb[j][1])
            worst = max(worst, abs(da - db))
    need(worst < 1.5, 'and never bends: every distance across it kept (worst %.2f px)' % worst)
    allp = [p for d in b for p in pts(d)]
    need(all(-1 <= x <= W + 1 and -1 <= y <= H + 1 for x, y in pb), 'it stays on the canvas')
need(perf().get('canvas_fluid', 'asleep') != 'asleep', 'the fluid is awake while it floats')
# a piece sitting in calm water costs nothing: it isn't laid out again, and the wall map isn't rebuilt
kmcp.text('clear_canvas'); time.sleep(1.5)
use('Drift Try', PIECE % (40, 'ribbon\nL1.width = 6'))
kmcp.text('draw_stroke', points=[[0.3, 0.3], [0.4, 0.32]], duration_ms=200)
time.sleep(2.5)
w1 = re.search(r'built (\d+)', perf().get('walls', ''))
time.sleep(1.5)
w2 = re.search(r'built (\d+)', perf().get('walls', ''))
need(w1 is not None and w2 is not None and w1.group(1) == w2.group(1),
     'a piece still in calm water doesn\'t rebuild the wall map (built %s -> %s)' % (w1 and w1.group(1), w2 and w2.group(1)))
# two pieces stirred together never overlap; ink flows round a solid one
kmcp.text('clear_canvas'); time.sleep(0.4)
use('Drift Try', PIECE % (60, 'shape\nL1.style = fill'))   # heavy enough not to slide under the ink while it is drawn
def disc(x, y, r):
    kmcp.text('draw_stroke', points=[[x + r * H / W * math.cos(2 * math.pi * i / 20), y + r * math.sin(2 * math.pi * i / 20)] for i in range(21)], duration_ms=150)
disc(0.40, 0.5, 0.07)
disc(0.60, 0.5, 0.07)
use('Drift Stir', STIR)
# (ink drawn on top of a piece is free until it gets out, so the stirring ink is drawn beside them)
kmcp.text('draw_stroke', points=[[0.15 + 0.7 * i / 30, 0.36 + 0.02 * math.sin(i)] for i in range(31)], duration_ms=300)
kmcp.text('draw_stroke', points=[[0.85 - 0.7 * i / 30, 0.64] for i in range(31)], duration_ms=300)
worst_in = 0
ink_in = 0
for k in range(6):
    time.sleep(0.5)
    ps = paths('two%d' % k)
    d1, d2 = pts(ps[0]), pts(ps[1])
    worst_in = max(worst_in, sum(1 for x, y in d2 if inside(x, y, d1)) + sum(1 for x, y in d1 if inside(x, y, d2)))
    c1, c2 = centre(d1), centre(d2)
    r1 = sum(math.hypot(x - c1[0], y - c1[1]) for x, y in d1) / len(d1) - 4
    r2 = sum(math.hypot(x - c2[0], y - c2[1]) for x, y in d2) / len(d2) - 4
    for d in ps[2:]:
        for x, y in pts(d):
            if math.hypot(x - c1[0], y - c1[1]) < r1 or math.hypot(x - c2[0], y - c2[1]) < r2:
                ink_in += 1
need(worst_in == 0, 'two floating pieces never overlap (points inside the other: %d)' % worst_in)
need(ink_in == 0, 'the ink flows round them (ink points inside a piece: %d)' % ink_in)
kmcp.text('clear_canvas'); time.sleep(1.0)
need(perf().get('canvas_fluid') == 'asleep', 'clearing the canvas stops it: %s' % perf().get('canvas_fluid'))
# the examples: each draws, is Driftwood, and exports as vector paths
for name in ('Log', 'Pebble'):
    kmcp.text('clear_canvas'); time.sleep(0.3)
    kmcp.text('brush_lab', action='use', name=name)
    disc(0.5, 0.5, 0.06)
    time.sleep(0.5)
    ps = paths('ex')
    need(len(ps) > 0, '%s draws (%d paths)' % (name, len(ps)))
    need('flow.source = driftwood' in kmcp.text('brush_lab', action='get', name=name), '%s is Driftwood' % name)
kmcp.text('clear_canvas')
for n in ('Drift Try', 'Drift Stir'):
    kmcp.text('brush_lab', action='delete', name=n)
print('DRIFT TESTS OK' if fails == 0 else 'DRIFT TESTS FAILED %d' % fails)
sys.exit(1 if fails else 0)
PYEOF
rc=$?
pkill -f -- "-Dkinseam.driftRun=true"
grep -q "Exception" "$KINSEAM_DIR/drift-run.log" && { echo "FAIL exceptions in the log"; grep -m3 -A4 Exception "$KINSEAM_DIR/drift-run.log"; exit 1; }
exit $rc
