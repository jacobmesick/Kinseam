#!/bin/bash
# Brush Lab Flow, part 1, through the whole app: a Turbulence brush drawn with draw_stroke drifts
# after the pen lifts, then stops for good after Flow time + Ease out; Follow 0 keeps a layer still;
# with Walls on the canvas edge nothing leaves the canvas; the output stays vector.
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/flow.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
PATH="$(dirname "$JAVA"):$PATH" ./build-module.sh modules-2.0/brushLab "$KINSEAM_DIR/modules" >/dev/null || { echo "FAIL the Brush Lab module builds"; exit 1; }
pkill -f -- "-Dkinseam.flowRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true -Dkinseam.flowRun=true \
   -Dkinseam.noPictures=true -jar Kinseam.jar > flow-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
sleep 3
KINSEAM_DIR="$KINSEAM_DIR" timeout 240 "$PY" - <<'PYEOF'
import sys, os, re, time
sys.path.insert(0, 'tools/tests'); import kmcp
kmcp.TIMEOUT = 60
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
D = os.environ['KINSEAM_DIR']
def svg(tag):
    path = os.path.join(D, 'flow-%s.svg' % tag)
    kmcp.text('canvas_file', action='export_vector', path=path)
    s = open(path).read()
    return s, re.findall(r'<path[^>]* d="([^"]+)"', s)
def nums(ds):
    return [float(v) for d in ds for v in re.findall(r'-?\d+(?:\.\d+)?', d)]
st = kmcp.obj('kinseam_status')
W, H = [int(v) for v in re.match(r'(\d+)x(\d+)', st['canvas']).groups()]
recipe = ('name = Flow Test\nflow.source = turbulence\nflow.walls = edge\nflow.strength = 150\nflow.size = 80\nflow.detail = 2\n'
          'flow.time = 1.5\nflow.easeout = 1\nlayer = ribbon\nL1.width = 6\n')
kmcp.text('brush_lab', action='save', name='Flow Test', text=recipe)
kmcp.text('brush_lab', action='use', name='Flow Test')
kmcp.text('clear_canvas')
pts = [[0.02 + 0.96 * i / 40, 0.03] for i in range(41)]   # along the top edge: the flow pushes it at the wall
kmcp.text('draw_stroke', points=pts, duration_ms=300)
time.sleep(0.3)
a_svg, a = svg('a')
time.sleep(0.6)
b_svg, b = svg('b')
need(len(a) > 0 and a != b, 'a flowing stroke drifts after the pen lifts')
time.sleep(3.2)
c_svg, c = svg('c')
time.sleep(1.0)
d_svg, d = svg('d')
need(len(c) > 0 and c == d, 'and is perfectly still after Flow time + Ease out')
xs = nums(c)[0::2]; ys = nums(c)[1::2]
HALF = 3 + 1   # the wall holds the stroke's middle line: a 6 px ribbon reaches half its width past it
need(min(xs) >= -HALF and min(ys) >= -HALF and max(xs) <= W + HALF and max(ys) <= H + HALF,
     'with Walls on the canvas edge it stays on the canvas (x %.0f..%.0f, y %.0f..%.0f of %dx%d)' % (min(xs), max(xs), min(ys), max(ys), W, H))
need('<image' not in c_svg, 'the output is all vector')
# Follow 0: the layer stays where it was drawn
kmcp.text('brush_lab', action='save', name='Flow Test', text=recipe + 'L1.follow = 0\n')
kmcp.text('brush_lab', action='use', name='Flow Test')
kmcp.text('clear_canvas')
kmcp.text('draw_stroke', points=[[0.2 + 0.6 * i / 30, 0.5] for i in range(31)], duration_ms=300)
time.sleep(0.2)
e_svg, e = svg('e')
time.sleep(0.8)
f_svg, f = svg('f')
need(len(e) > 0 and e == f, 'Follow 0 keeps a layer where it was drawn')
# no flow: an ordinary brush doesn't move
kmcp.text('brush_lab', action='save', name='Flow Test', text='name = Flow Test\nlayer = ribbon\nL1.width = 6\n')
kmcp.text('brush_lab', action='use', name='Flow Test')
kmcp.text('clear_canvas')
kmcp.text('draw_stroke', points=[[0.2 + 0.6 * i / 30, 0.5] for i in range(31)], duration_ms=300)
time.sleep(0.2)
g = svg('g')[1]
time.sleep(0.8)
need(g == svg('h')[1], 'a brush without Flow stays put, as before')
kmcp.text('brush_lab', action='delete', name='Flow Test')
print('FLOWTEST OK' if fails == 0 else 'FLOWTEST FAILED %d' % fails)
sys.exit(1 if fails else 0)
PYEOF
rc=$?
pkill -f -- "-Dkinseam.flowRun=true"
grep -q "Exception" "$KINSEAM_DIR/flow-run.log" && { echo "FAIL exceptions in the log"; grep -m3 -A4 Exception "$KINSEAM_DIR/flow-run.log"; exit 1; }
exit $rc
