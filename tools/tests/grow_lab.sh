#!/bin/bash
# Brush Lab Grow: a grow layer's branches grow out of the stroke over time (Speed), appear at once
# with Speed 0, undo with the stroke as one step, and Threads with Seek reach another stroke and stop
# there. Read from the SVG export.
# Run from the repo root after ./build.sh (and the brushLab module built into KINSEAM_DIR):
#   KINSEAM_DIR=<a working Kinseam folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/grow_lab.sh
set -u
pkill -f -- "-Dkinseam.growLabRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
  -Dkinseam.growLabRun=true -Dkinseam.noPictures=true -Dalchemy.audioDemo=true \
  -jar Kinseam.jar > grow-lab-run.log 2>&1 &)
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
    out = os.path.join(D, 'grow-lab.svg')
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

def brush(name, extra):
    t = "name = %s\nlayer = grow\nL1.colour = mine\nL1.opacity = 255\nL1.width = 4\n%s" % (name, extra)
    kmcp.text('brush_lab', action='save', name=name, text=t)

brush('Grow Test', "L1.form = roots\nL1.toward = down\nL1.seeds = 2\nL1.branches = 1\nL1.length = 200\nL1.speed = 50\nL1.still = 100\nL1.spurts = 0\n")
brush('Grow Test Now', "L1.form = roots\nL1.toward = down\nL1.seeds = 2\nL1.branches = 1\nL1.length = 200\nL1.speed = 0\n")
brush('Grow Test Seek', "L1.form = threads\nL1.toward = down\nL1.seeds = 3\nL1.branches = 0\nL1.length = 300\nL1.wander = 5\nL1.seek = 150\nL1.speed = 0\n")
brush('Grow Test Cracks', "L1.form = cracks\nL1.seeds = 4\nL1.branches = 1\nL1.speed = 0\n")
brush('Grow Test Glow', "L1.form = roots\nL1.seeds = 3\nL1.speed = 0\nL1.glow = 100\n")
kmcp.text('brush_lab', action='save', name='Grow Test Loop', text="name = Grow Test Loop\nfill = loop\nlayer = grow\nL1.colour = mine\nL1.form = bolts\nL1.toward = any\nL1.speed = 0\nL1.seeds = 3\n")
kmcp.text('brush_lab', action='save', name='Grow Test Plain', text="name = Grow Test Plain\nlayer = ribbon\nL1.colour = second\nL1.width = 6\n")
kmcp.text('set_colors', color='#FF0000', second_color='#0000FF')
kmcp.text('set_pen', canvas_fluid='off'); kmcp.text('clear_canvas'); time.sleep(0.5)
W, H = [int(v) for v in re.match(r'(\d+)x(\d+)', kmcp.obj('kinseam_status')['canvas']).groups()]

def ys(ds):
    out = []
    for d in ds:
        nums = [float(v) for v in re.findall(r'-?\d+(?:\.\d+)?(?:[eE]-?\d+)?', d)]
        out += nums[1::2]
    return out

def line(y):
    return [[0.3 + i * 0.02, y] for i in range(21)]

kmcp.text('brush_lab', action='use', name='Grow Test')
kmcp.text('draw_stroke', points=line(0.3), duration_ms=200)
time.sleep(0.4)
a = ys(shapes()['red'])
time.sleep(2.5)
b = ys(shapes()['red'])
y0 = 0.3 * H
need(a and b and max(b) > max(a) + 60, 'the roots grow down over time (%.0f px below the stroke, then %.0f)'
     % ((max(a) - y0) if a else -1, (max(b) - y0) if b else -1))
kmcp.text('undo'); time.sleep(0.8)
need(not shapes()['red'], 'one undo takes the stroke and all its branches')

kmcp.text('brush_lab', action='use', name='Grow Test Now')
kmcp.text('draw_stroke', points=line(0.3), duration_ms=200)
time.sleep(0.3)
a = ys(shapes()['red'])
time.sleep(1.5)
b = ys(shapes()['red'])
need(a and max(a) - y0 > 100 and abs(max(a) - max(b)) < 1, 'Speed 0: full grown at once (%.0f px down) and then still' % ((max(a) - y0) if a else -1))
kmcp.text('clear_canvas'); time.sleep(0.5)

# Threads seek a stroke 120 px below and stop there (without it they would run 300 px)
kmcp.text('brush_lab', action='use', name='Grow Test Plain')
target = 0.3 + 120.0 / H
kmcp.text('draw_stroke', points=[[0.2 + i * 0.03, target] for i in range(21)], duration_ms=200)
time.sleep(0.3)
kmcp.text('brush_lab', action='use', name='Grow Test Seek')
kmcp.text('draw_stroke', points=line(0.3), duration_ms=200)
time.sleep(0.6)
r = ys(shapes()['red'])
need(r and max(r) - y0 > 90 and max(r) < target * H + 20, 'Threads with Seek reach the stroke 120 px below and join it (down to %.0f px)'
     % ((max(r) - y0) if r else -1))
kmcp.text('clear_canvas'); time.sleep(0.5)
kmcp.text('brush_lab', action='use', name='Grow Test Cracks')
kmcp.text('draw_stroke', points=line(0.5), duration_ms=200)
time.sleep(0.5)
c = shapes()['red']
need(c and max(ys(c)) - min(ys(c)) > 10, 'Cracks: a jagged seam with side cracks in the SVG')
kmcp.text('clear_canvas'); time.sleep(0.5)
# the glow is made with the stroke (empty until a kick), so one undo still takes all of it after the kicks
kmcp.text('brush_lab', action='use', name='Grow Test Glow')
kmcp.text('draw_stroke', points=line(0.5), duration_ms=200)
time.sleep(1.5)
kmcp.text('undo'); time.sleep(0.8)
need(not shapes()['red'], 'after some kicks with Glow, one undo still takes the stroke, its branches and its glow')
# a loop with Fill on: the branches grow from the loop
kmcp.text('brush_lab', action='use', name='Grow Test Loop')
kmcp.text('draw_stroke', points=[[0.5 + 0.1 * math.cos(2 * math.pi * j / 32), 0.5 + 0.15 * math.sin(2 * math.pi * j / 32)] for j in range(33)], duration_ms=300)
time.sleep(0.6)
need(len(shapes()['red']) >= 1, 'a grow layer with a loop Fill grows from the loop')
for n in ('Grow Test', 'Grow Test Now', 'Grow Test Seek', 'Grow Test Cracks', 'Grow Test Plain', 'Grow Test Glow', 'Grow Test Loop'):
    kmcp.text('brush_lab', action='delete', name=n)
print('GROW LAB TESTS OK' if fails == 0 else '%d FAILED' % fails)
sys.exit(1 if fails else 0)
PYEOF
rc=$?
pkill -f -- "-Dkinseam.growLabRun=true"
exit $rc
