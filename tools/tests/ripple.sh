#!/bin/bash
# Brush Lab Ripple through the whole app: the music knocks floating ink away and it swings back; with
# the pushing stroke gone it is exactly where it was; so for ink at rest, driftwood, walls and node
# brushes; the pen ripples only when Ripple pen is up; flat again, nothing moves.
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/ripple.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
PATH="$(dirname "$JAVA"):$PATH" ./build-module.sh modules-2.0/brushLab "$KINSEAM_DIR/modules" >/dev/null || { echo "FAIL the Brush Lab module builds"; exit 1; }
pkill -f -- "-Dkinseam.rippleRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true -Dkinseam.rippleRun=true \
   -Dkinseam.noPictures=true -Dalchemy.audioDemo=true -jar Kinseam.jar > ripple-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
sleep 3
KINSEAM_DIR="$KINSEAM_DIR" timeout 300 "$PY" - <<'PYEOF'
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
    path = os.path.join(D, 'ripple-%s.svg' % tag)
    kmcp.text('canvas_file', action='export_vector', path=path)
    return re.findall(r'<path[^>]* d="([^"]+)"', open(path).read())
def centre(d):
    v = [float(x) for x in re.findall(r'-?\d+(?:\.\d+)?', d)]
    xs, ys = v[0::2], v[1::2]
    return sum(xs) / len(xs), sum(ys) / len(ys)
st = kmcp.obj('kinseam_status')
W, H = [int(v) for v in re.match(r'(\d+)x(\d+)', st['canvas']).groups()]
CX, CY = W / 2.0, H / 2.0
def perf():
    return kmcp.obj('performance')
kmcp.obj('set_pen', canvas_fluid='medium')
INK = ('name = Ripple Ink\nflow.source = %s\nflow.walls = %s\nflow.strength = 0\nflow.stir = 0\nflow.time = %d\nflow.easeout = 0\nflow.size = 300\n'
       'layer = ribbon\nL1.width = 3\n')
SPEAK = 'name = Ripple Try\nlife.ripbass = 60\nlife.ripkick = 60\nlife.ripstir = 0\nlife.ripback = 95\nlife.riprings = 30\nlayer = shape\nL1.style = fill\n'
made = {'Ripple Ink', 'Ripple Try'}   # to tidy away at the end
def use(name, text, nodes=False):
    kmcp.text('brush_lab', action='save', name=name, text=text)
    if nodes:
        name = re.match(r'Saved (.+?) \(', kmcp.text('brush_lab', action='convert', name=name)).group(1)
        made.add(name)
    kmcp.text('brush_lab', action='use', name=name)
def ring(n=10, r=0.12):
    for k in range(n):
        a = 2 * math.pi * k / n
        x, y = 0.5 + r * H / W * math.cos(a), 0.5 + r * math.sin(a)
        kmcp.text('draw_stroke', points=[[x - 0.012, y], [x, y + 0.012], [x + 0.012, y]], duration_ms=60)
def disc(r=0.05):
    kmcp.text('draw_stroke', points=[[0.5 + r * H / W * math.cos(2 * math.pi * k / 24), 0.5 + r * math.sin(2 * math.pi * k / 24)] for k in range(25)], duration_ms=200)
def off(a, b, n=10):
    return max(math.hypot(p[0] - q[0], p[1] - q[1]) for p, q in ((centre(x), centre(y)) for x, y in zip(a[:n], b[:n])))
def watch(home, secs, n=10):
    most, end = 0, time.time() + secs
    while time.time() < end:
        most = max(most, off(home, paths('w'), n))
    return most
def trial(what, source='fluid', walls='edge', flow=60, nodes=False, least=8, near=0.6):
    kmcp.text('clear_canvas'); time.sleep(0.3)
    use('Ripple Ink', INK % (source, walls, flow), nodes)
    ring(); time.sleep(1.6)
    home = paths('home')
    use('Ripple Try', SPEAK, nodes)
    disc()
    most = watch(home, 3)
    kmcp.text('undo'); time.sleep(3)   # (Return 95, Rings 30: flat within that)
    back = off(home, paths('back'))
    need(len(home) == 10 and most > least and back < near, '%s: knocked %.1f px, and %.2f px from home when it stops' % (what, most, back))
trial('floating ink')
trial('ink that has come to rest', flow=1)
trial('with walls', walls='both')
trial('driftwood', source='driftwood', near=2)   # (a floating piece wanders up to a pixel by itself)
trial('node brushes', nodes=True)
# the pen
def pen(amount, nodes=False):
    kmcp.text('clear_canvas'); time.sleep(0.3)
    use('Ripple Ink', INK % ('fluid', 'edge', 60))
    ring(); time.sleep(0.8)
    home = paths('home')
    use('Ripple Try', 'name = Ripple Try\nlife.rippen = %d\nlayer = ribbon\n' % amount, nodes)
    kmcp.text('draw_stroke', points=[[0.35, 0.5], [0.65, 0.5]], duration_ms=400)
    return home, watch(home, 1)
home, m0 = pen(0)
need(m0 < 0.3, 'Ripple pen 0: the pen moves nothing (%.2f px)' % m0)
home, m1 = pen(60)
time.sleep(12)
rest = off(home, paths('rest'))
need(m1 > 5 and rest < 0.3, 'Ripple pen 60: drawing past knocks the ink %.1f px, and it comes home (%.2f px)' % (m1, rest))
# a pen that has drawn along the canvas edge must not wear the water out
kmcp.text('clear_canvas'); time.sleep(0.3)
use('Ripple Ink', INK % ('fluid', 'edge', 60)); ring(); time.sleep(0.6)
home = paths('home')
use('Ripple Try', 'name = Ripple Try\nlife.rippen = 100\nlayer = ribbon\n')
for edge in ([[0.02, 0.002], [0.98, 0.002]], [[0.001, 0.05], [0.001, 0.95]], [[0.02, 0.998], [0.98, 0.998]]):
    kmcp.text('draw_stroke', points=edge, duration_ms=200)
time.sleep(10)
use('Ripple Try', SPEAK); disc()
m3 = watch(home, 3)
need(m3 > 8, 'after drawing along the edges the music still knocks the ink (%.1f px)' % m3)
home, m2 = pen(60, True)
need(m2 > 5, 'a node brush with Ripple pen too (%.1f px)' % m2)
for name in ('Ripple Speaker', 'Water Pen', 'Tide Lines'):
    kmcp.text('clear_canvas'); time.sleep(0.3)
    kmcp.text('brush_lab', action='use', name=name)
    disc(0.06); time.sleep(0.4)
    need(len(paths('ex')) > 0, '%s draws' % name)
kmcp.text('clear_canvas')
for n in sorted(made):
    try:
        kmcp.text('brush_lab', action='delete', name=n)
    except Exception:
        pass
print('RIPPLE TESTS OK' if fails == 0 else 'RIPPLE TESTS FAILED %d' % fails)
sys.exit(1 if fails else 0)
PYEOF
rc=$?
pkill -f -- "-Dkinseam.rippleRun=true"
grep -q "Exception" "$KINSEAM_DIR/ripple-run.log" && { echo "FAIL exceptions in the log"; grep -m3 -A4 Exception "$KINSEAM_DIR/ripple-run.log"; exit 1; }
exit $rc
