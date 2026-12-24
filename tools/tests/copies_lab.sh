#!/bin/bash
# Brush Lab strands and copies: Mirror draws the stroke again across the canvas middle (one undo
# takes both), Spin copies turn, Crawl shows only part of the stroke and inches it along on the
# kicks (and glides, and bounces to the end and back), and Fray strands sway with the music. Read from the SVG export.
# Run from the repo root after ./build.sh (and the brushLab module built into KINSEAM_DIR):
#   KINSEAM_DIR=<a working Kinseam folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/copies_lab.sh
set -u
pkill -f -- "-Dkinseam.copiesLabRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
  -Dkinseam.copiesLabRun=true -Dkinseam.noPictures=true -Dalchemy.audioDemo=true \
  -jar Kinseam.jar > copies-lab-run.log 2>&1 &)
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
    out = os.path.join(D, 'copies-lab.svg')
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

def brush(name, path, layer="layer = ribbon\nL1.width = 6\n"):
    t = "name = %s\n%s%sL1.colour = mine\nL1.opacity = 255\n" % (name, path, layer)
    kmcp.text('brush_lab', action='save', name=name, text=t)

def boxes(ls):
    out = []
    for d, w in ls:
        for sub in re.split(r'(?=M)', d):
            q = pts(sub)
            if q:
                xs = [p[0] for p in q]; ys = [p[1] for p in q]
                out.append((min(xs), min(ys), max(xs), max(ys)))
    return out

brush('Copies Test Mirror', "path.copykind = mirror\npath.copies = 1\n")
brush('Copies Test Spin', "path.copykind = spin\npath.copies = 3\npath.turn = 180\n")
brush('Copies Test Crawl', "path.crawl = 30\npath.inch = 20\n")
brush('Copies Test Glide', "path.crawl = 30\npath.crawlmode = glide\npath.inch = 15\n")
brush('Copies Test Bounce', "path.crawl = 30\npath.crawlmode = bounce\npath.inch = 40\n")
brush('Copies Test Fray', "", "layer = lines\nL1.count = 5\nL1.gap = 4\nL1.width = 1\nL1.fray = 30\n")
kmcp.text('set_colors', color='#FF0000', second_color='#0000FF')
kmcp.text('set_pen', canvas_fluid='off'); kmcp.text('clear_canvas'); time.sleep(0.5)
W, H = [int(v) for v in re.match(r'(\d+)x(\d+)', kmcp.obj('kinseam_status')['canvas']).groups()]

def wave(x0, y):
    return [[x0 + i * 0.01, y + 0.06 * math.sin(i / 3.0)] for i in range(21)]

kmcp.text('brush_lab', action='use', name='Copies Test Mirror')
kmcp.text('draw_stroke', points=wave(0.1, 0.4), duration_ms=200)
time.sleep(0.6)
b = boxes(lines())
left = [q for q in b if q[2] < W / 2]
right = [q for q in b if q[0] > W / 2]
ok = len(left) >= 1 and len(right) >= 1 and abs((left[0][0] + left[0][2]) / 2 - (W - (right[0][0] + right[0][2]) / 2)) < 3
need(ok, 'Mirror: the stroke and its mirror across the canvas middle (%d left, %d right)' % (len(left), len(right)))
kmcp.text('undo'); time.sleep(0.8)
need(not lines(), 'one undo takes the stroke and its copy')

kmcp.text('brush_lab', action='use', name='Copies Test Spin')
kmcp.text('draw_stroke', points=[[0.45 + i * 0.006, 0.5] for i in range(16)], duration_ms=200)
time.sleep(0.4)
seen = set()
for i in range(6):
    seen.add(tuple(d for d, w in lines()))
    time.sleep(0.05 + 0.09 * (i % 4))
need(len(seen) >= 4 and len(boxes(lines())) >= 4, 'Spin: four copies that turn (%d different frames of 6)' % len(seen))
kmcp.text('clear_canvas'); time.sleep(0.5)

kmcp.text('brush_lab', action='use', name='Copies Test Crawl')
kmcp.text('draw_stroke', points=[[0.2 + i * 0.03, 0.5] for i in range(21)], duration_ms=200)
time.sleep(0.5)
spans = []
for i in range(14):
    b = boxes(lines())
    if b:
        spans.append((min(q[0] for q in b), max(q[2] for q in b)))
    time.sleep(0.05 + 0.09 * (i % 4))
full = 0.6 * W
short = spans and max(s[1] - s[0] for s in spans) < 0.7 * full
moved = len(set(round(s[0]) for s in spans)) >= 3
need(short and moved, 'Crawl: only part of the stroke shows and it inches along (%s)' % [(round(a), round(b)) for a, b in spans[:6]])
kmcp.text('clear_canvas'); time.sleep(0.5)

def spans_of(name, frames=16):
    kmcp.text('brush_lab', action='use', name=name)
    kmcp.text('draw_stroke', points=[[0.2 + i * 0.03, 0.5] for i in range(21)], duration_ms=200)
    time.sleep(0.4)
    out = []
    for i in range(frames):
        b = boxes(lines())
        if b:
            out.append((min(q[0] for q in b), max(q[2] for q in b)))
        time.sleep(0.12)
    kmcp.text('clear_canvas'); time.sleep(0.5)
    return out

g = spans_of('Copies Test Glide')
steps = [b[0] - a[0] for a, b in zip(g, g[1:])]
forward = sum(1 for d in steps if d > 0.5)
need(len(g) >= 10 and forward >= 0.6 * len(steps), 'Crawl as glide: it travels on frame after frame (%d of %d frames forward)' % (forward, len(steps)))
bo = spans_of('Copies Test Bounce', 30)
lefts = [a for a, b in bo]
went_back = any(b < a - 0.5 for a, b in zip(lefts, lefts[1:]))
inside = all(a >= 0.2 * W - 3 and b <= 0.8 * W + 3 for a, b in bo)
need(went_back and inside, 'Crawl as bounce: it goes back as well as on, never off the stroke (%s)' % [round(a) for a in lefts[::3]])

kmcp.text('brush_lab', action='use', name='Copies Test Fray')
kmcp.text('draw_stroke', points=wave(0.3, 0.5), duration_ms=200)
time.sleep(0.4)
seen = set()
for i in range(6):
    seen.add(tuple(d for d, w in lines()))
    time.sleep(0.05 + 0.09 * (i % 4))
need(len(seen) >= 3, 'Fray: the strands sway with the music (%d different frames of 6)' % len(seen))
for n in ('Copies Test Mirror', 'Copies Test Spin', 'Copies Test Crawl', 'Copies Test Glide', 'Copies Test Bounce', 'Copies Test Fray'):
    kmcp.text('brush_lab', action='delete', name=n)
print('COPIES LAB TESTS OK' if fails == 0 else '%d FAILED' % fails)
sys.exit(1 if fails else 0)
PYEOF
rc=$?
pkill -f -- "-Dkinseam.copiesLabRun=true"
exit $rc
