#!/bin/bash
# Brush Lab Cells: a cells layer cuts the stroke's band into cells (one undo step with the stroke),
# a Burst brush's cells fly out on the kicks and spring back, a loop with Fill fills with cells, and
# the mesh style draws the cells' edges. Read from the SVG export.
# Run from the repo root after ./build.sh (and the brushLab module built into KINSEAM_DIR):
#   KINSEAM_DIR=<a working Kinseam folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/cells_lab.sh
set -u
pkill -f -- "-Dkinseam.cellsLabRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
  -Dkinseam.cellsLabRun=true -Dkinseam.noPictures=true -Dalchemy.audioDemo=true \
  -jar Kinseam.jar > cells-lab-run.log 2>&1 &)
up=0
for i in $(seq 60); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
[ $up = 1 ] || { echo "FAIL Kinseam did not start"; exit 1; }

KINSEAM_DIR="$KINSEAM_DIR" "$PY" - <<'PYEOF'
import sys, os, re, time, json, math
sys.path.insert(0, 'tools/tests'); import kmcp
kmcp.TIMEOUT = 120
D = os.environ['KINSEAM_DIR']
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1

NAMES = {'red': (255, 0, 0), 'blue': (0, 0, 255)}
def shapes():
    out = os.path.join(D, 'cells-lab.svg')
    if os.path.exists(out): os.remove(out)
    kmcp.text('canvas_file', action='export_vector', path=out)
    for i in range(40):
        if os.path.exists(out) and os.path.getsize(out) > 0: break
        time.sleep(0.25)
    time.sleep(0.3)
    s = open(out).read()
    os.remove(out)
    got = {'red': [], 'blue': []}
    stack = ['']
    for m in re.finditer(r'<g( style="([^"]*)")?|</g|<path\b([^>]*)', s):
        if m.group(0).startswith('</g'):
            if len(stack) > 1: stack.pop()
            continue
        if m.group(0).startswith('<g'):
            stack.append((m.group(2) or '') + ';' + stack[-1])
            continue
        attrs = m.group(3)
        dm = re.search(r'\bd="([^"]*)"', attrs)
        if not dm: continue
        sm = re.search(r'style="([^"]*)"', attrs)
        st = (sm.group(1) if sm else '') + ';' + stack[-1]
        c = re.search(r'fill:(rgb\((\d+),(\d+),(\d+)\)|[a-z]+)', st)
        if not c or c.group(1) == 'none': continue
        if c.group(2):
            rgb = (int(c.group(2)), int(c.group(3)), int(c.group(4)))
        else:
            rgb = NAMES.get(c.group(1))
        if not rgb or max(rgb) < 60: continue
        got['red' if rgb[0] > rgb[2] else 'blue'].append(dm.group(1))
    return got

def brush(name, extra, top=""):
    t = "name = %s\n%slayer = cells\nL1.colour = mine\nL1.opacity = 255\n%s" % (name, top, extra)
    kmcp.text('brush_lab', action='save', name=name, text=t)

brush('Cells Test', "L1.pattern = hexagons\nL1.size = 24\nL1.band = 80\nL1.vary = 0\n")
brush('Cells Test Burst', "L1.pattern = voronoi\nL1.size = 30\nL1.band = 90\nL1.burst = 100\nL1.back = 40\nL1.vary = 0\n")
brush('Cells Test Loop', "L1.pattern = squares\nL1.size = 20\nL1.vary = 0\n", "fill = loop\n")
brush('Cells Test Mesh', "L1.pattern = triangles\nL1.cellstyle = mesh\nL1.size = 30\nL1.width = 2\nL1.vary = 0\n")
kmcp.text('set_colors', color='#FF0000', second_color='#0000FF')
kmcp.text('set_pen', canvas_fluid='off'); kmcp.text('clear_canvas'); time.sleep(0.5)
W, H = [int(v) for v in re.match(r'(\d+)x(\d+)', kmcp.obj('kinseam_status')['canvas']).groups()]

def pts(ds):
    out = []
    for d in ds:
        nums = [float(v) for v in re.findall(r'-?\d+(?:\.\d+)?(?:[eE]-?\d+)?', d)]
        out += list(zip(nums[0::2], nums[1::2]))
    return out

def line(y):
    return [[0.3 + i * 0.02, y] for i in range(21)]

kmcp.text('brush_lab', action='use', name='Cells Test')
kmcp.text('draw_stroke', points=line(0.4), duration_ms=200)
time.sleep(0.5)
red = shapes()['red']
p = pts(red)
cells = sum(d.count('M') for d in red)
ys = [q[1] for q in p]
need(cells >= 30 and ys and max(ys) - min(ys) > 60 and max(ys) - min(ys) < 110, 'hexagons cut the 80 px band into %d cells (%.0f px high)'
     % (cells, (max(ys) - min(ys)) if ys else -1))
kmcp.text('undo'); time.sleep(0.8)
need(not shapes()['red'], 'one undo takes the stroke and all its cells')

kmcp.text('brush_lab', action='use', name='Cells Test Burst')
kmcp.text('draw_stroke', points=line(0.4), duration_ms=200)
time.sleep(0.4)
widths = []
# staggered: an export takes about a beat, so even steps would see the same moment of every burst
for i in range(10):
    q = pts(shapes()['red'])
    xs = [v[0] for v in q]
    if xs: widths.append(max(xs) - min(xs))
    time.sleep(0.05 + 0.09 * (i % 4))
need(len(widths) == 10 and max(widths) - min(widths) > 30, 'Burst: the cells fly out on the kicks and spring back (widths %.0f .. %.0f px)'
     % (min(widths) if widths else -1, max(widths) if widths else -1))
kmcp.text('clear_canvas'); time.sleep(0.5)

kmcp.text('brush_lab', action='use', name='Cells Test Loop')
cx, cy, rr = 0.5, 0.5, 0.15
kmcp.text('draw_stroke', points=[[cx + rr * H / W * math.cos(2 * math.pi * j / 32), cy + rr * math.sin(2 * math.pi * j / 32)] for j in range(33)], duration_ms=300)
time.sleep(0.6)
red = shapes()['red']
q = pts(red)
R = rr * H
inside = all(math.hypot(x - cx * W, y - cy * H) < R + 22 for x, y in q)
need(sum(d.count('M') for d in red) >= 20 and inside, 'a loop with Fill fills with %d cells, all inside it' % sum(d.count('M') for d in red))
kmcp.text('clear_canvas'); time.sleep(0.5)

kmcp.text('brush_lab', action='use', name='Cells Test Mesh')
kmcp.text('draw_stroke', points=line(0.4), duration_ms=200)
time.sleep(0.5)
out = os.path.join(D, 'cells-mesh.svg')
kmcp.text('canvas_file', action='export_vector', path=out)
for i in range(40):
    if os.path.exists(out) and os.path.getsize(out) > 0: break
    time.sleep(0.25)
time.sleep(0.3)
svg = open(out).read(); os.remove(out)
need(re.search(r'stroke:\s*(red|rgb\(255,\s*0,\s*0\))', svg) is not None, 'mesh: the cells are drawn as their edges (a red line in the SVG)')
for n in ('Cells Test', 'Cells Test Burst', 'Cells Test Loop', 'Cells Test Mesh'):
    kmcp.text('brush_lab', action='delete', name=n)
print('CELLS LAB TESTS OK' if fails == 0 else '%d FAILED' % fails)
sys.exit(1 if fails else 0)
PYEOF
rc=$?
pkill -f -- "-Dkinseam.cellsLabRun=true"
exit $rc
