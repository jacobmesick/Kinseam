#!/bin/bash
# Brush Lab Emit: an emit layer throws particles off the stroke on the kicks that fly and change
# (one undo step takes the stroke and every particle), settled particles stay and pile up, and
# Emit on drawing sets marks along the pen's path. Read from the SVG export.
# Run from the repo root after ./build.sh (and the brushLab module built into KINSEAM_DIR):
#   KINSEAM_DIR=<a working Kinseam folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/emit_lab.sh
set -u
pkill -f -- "-Dkinseam.emitLabRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
  -Dkinseam.emitLabRun=true -Dkinseam.noPictures=true -Dalchemy.audioDemo=true \
  -jar Kinseam.jar > emit-lab-run.log 2>&1 &)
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

def lines():
    """the red filled paths in the SVG: [(d, width)]"""
    out = os.path.join(D, 'emit-lab.svg')
    if os.path.exists(out): os.remove(out)
    kmcp.text('canvas_file', action='export_vector', path=out)
    for i in range(40):
        if os.path.exists(out) and os.path.getsize(out) > 0: break
        time.sleep(0.25)
    time.sleep(0.3)
    s = open(out).read()
    os.remove(out)
    got = []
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
        if not c: continue
        rgb = (int(c.group(2)), int(c.group(3)), int(c.group(4))) if c.group(2) else {'red': (255, 0, 0)}.get(c.group(1))
        if rgb != (255, 0, 0): continue
        if re.search(r'fill:none', st): continue
        w = re.search(r'stroke-width:([\d.]+)', st)
        got.append((dm.group(1), float(w.group(1)) if w else 1.0))
    return got

def pts(d):
    nums = [float(v) for v in re.findall(r'-?\d+(?:\.\d+)?(?:[eE]-?\d+)?', d)]
    return list(zip(nums[0::2], nums[1::2]))

def brush(name, extra, top=""):
    t = "name = %s\n%slayer = emit\nL1.colour = mine\nL1.opacity = 255\n%s" % (name, top, extra)
    kmcp.text('brush_lab', action='save', name=name, text=t)

def marks(ls):
    return sum(d.count('M') for d, w in ls)

brush('Emit Test', "L1.emiton = kick\nL1.particle = dots\nL1.amount = 20\nL1.speed = 200\nL1.lifetime = 600\nL1.size = 5\nL1.fade = 0\n")
brush('Emit Test Settle', "L1.emiton = steady\nL1.particle = dots\nL1.rate = 80\nL1.speed = 40\nL1.lifetime = 200\nL1.size = 3\nL1.fade = 0\nL1.settle = 100\n")
brush('Emit Test Pen', "L1.emiton = drawing\nL1.particle = dots\nL1.rate = 30\nL1.speed = 0\nL1.lifetime = 100\nL1.size = 6\nL1.fade = 0\nL1.settle = 100\n")
kmcp.text('set_colors', color='#FF0000', second_color='#0000FF')
kmcp.text('set_pen', canvas_fluid='off'); kmcp.text('clear_canvas'); time.sleep(0.5)
W, H = [int(v) for v in re.match(r'(\d+)x(\d+)', kmcp.obj('kinseam_status')['canvas']).groups()]

def line(y):
    return [[0.3 + i * 0.02, y] for i in range(21)]

kmcp.text('brush_lab', action='use', name='Emit Test')
kmcp.text('draw_stroke', points=line(0.45), duration_ms=200)
time.sleep(0.3)
counts, frames = [], set()
for i in range(10):
    ls = lines()
    counts.append(marks(ls))
    frames.add(tuple(d for d, w in ls))
    time.sleep(0.05 + 0.09 * (i % 4))
need(max(counts) >= 10 and len(frames) >= 4, 'kicks throw particles that fly (up to %d marks, %d different frames of 10)' % (max(counts), len(frames)))
far = [abs(y - 0.45 * H) for d, w in lines() for x, y in pts(d)]
kmcp.text('undo'); time.sleep(0.8)
need(not lines(), 'one undo takes the stroke and every particle')
kmcp.text('clear_canvas'); time.sleep(0.5)

kmcp.text('brush_lab', action='use', name='Emit Test Settle')
kmcp.text('draw_stroke', points=line(0.45), duration_ms=200)
time.sleep(0.8)
a = marks(lines())
time.sleep(1.5)
b = marks(lines())
need(a >= 20 and b > a + 30, 'settled particles stay and pile up (%d marks, then %d)' % (a, b))
kmcp.text('clear_canvas'); time.sleep(0.5)

kmcp.text('brush_lab', action='use', name='Emit Test Pen')
kmcp.text('draw_stroke', points=line(0.45), duration_ms=1500)
time.sleep(0.6)
ls = lines()
q = [p for d, w in ls for p in pts(d)]
xs = [x for x, y in q]
need(marks(ls) >= 25 and all(abs(y - 0.45 * H) < 8 for x, y in q) and xs and max(xs) - min(xs) > 0.3 * W,
     'Emit on drawing: marks set along the pen (%d of them, %.0f px along)' % (marks(ls), (max(xs) - min(xs)) if xs else -1))
for n in ('Emit Test', 'Emit Test Settle', 'Emit Test Pen'):
    kmcp.text('brush_lab', action='delete', name=n)
print('EMIT LAB TESTS OK' if fails == 0 else '%d FAILED' % fails)
sys.exit(1 if fails else 0)
PYEOF
rc=$?
pkill -f -- "-Dkinseam.emitLabRun=true"
exit $rc
