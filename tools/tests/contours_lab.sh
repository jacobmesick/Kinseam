#!/bin/bash
# Brush Lab Contours: a contours layer traces lines over the stroke's band (whole lines, one undo
# step with the stroke), Push steps them out on the kicks while a still brush stays still, a loop
# with Fill fills with rings inside it, and Index draws heavier lines. Read from the SVG export.
# Run from the repo root after ./build.sh (and the brushLab module built into KINSEAM_DIR):
#   KINSEAM_DIR=<a working Kinseam folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/contours_lab.sh
set -u
pkill -f -- "-Dkinseam.contoursLabRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
  -Dkinseam.contoursLabRun=true -Dkinseam.noPictures=true -Dalchemy.audioDemo=true \
  -jar Kinseam.jar > contours-lab-run.log 2>&1 &)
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
    """the red stroked paths in the SVG: [(d, width)]"""
    out = os.path.join(D, 'contours-lab.svg')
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
        c = re.search(r'stroke:(rgb\((\d+),(\d+),(\d+)\)|[a-z]+)', st)
        if not c: continue
        rgb = (int(c.group(2)), int(c.group(3)), int(c.group(4))) if c.group(2) else {'red': (255, 0, 0)}.get(c.group(1))
        if rgb != (255, 0, 0): continue
        if not re.search(r'fill:none', st): continue
        w = re.search(r'stroke-width:([\d.]+)', st)
        got.append((dm.group(1), float(w.group(1)) if w else 1.0))
    return got

def pts(d):
    nums = [float(v) for v in re.findall(r'-?\d+(?:\.\d+)?(?:[eE]-?\d+)?', d)]
    return list(zip(nums[0::2], nums[1::2]))

def brush(name, extra, top=""):
    t = "name = %s\n%slayer = contours\nL1.colour = mine\nL1.opacity = 255\n%s" % (name, top, extra)
    kmcp.text('brush_lab', action='save', name=name, text=t)

brush('Contours Test', "L1.field = follow\nL1.band = 100\nL1.spacing = 10\nL1.width = 1.5\n")
brush('Contours Test Push', "L1.field = follow\nL1.band = 100\nL1.spacing = 10\nL1.width = 1.5\nL1.push = 50\n")
brush('Contours Test Loop', "L1.field = rings\nL1.spacing = 8\nL1.width = 1\n", "fill = loop\n")
brush('Contours Test Index', "L1.field = ridge\nL1.band = 160\nL1.spacing = 4\nL1.width = 1\nL1.index = 5\n")
kmcp.text('set_colors', color='#FF0000', second_color='#0000FF')
kmcp.text('set_pen', canvas_fluid='off'); kmcp.text('clear_canvas'); time.sleep(0.5)
W, H = [int(v) for v in re.match(r'(\d+)x(\d+)', kmcp.obj('kinseam_status')['canvas']).groups()]

def wave(y):
    return [[0.3 + i * 0.02, y + 0.05 * math.sin(i / 3.0)] for i in range(21)]

kmcp.text('brush_lab', action='use', name='Contours Test')
kmcp.text('draw_stroke', points=wave(0.45), duration_ms=200)
time.sleep(0.6)
ls = lines()
moves = sum(d.count('M') for d, w in ls)
ys = [q[1] for d, w in ls for q in pts(d)]
need(ls and 3 <= moves <= 8 and max(ys) - min(ys) > 90,
     'follow: whole lines round the stroke (%d lines, %.0f px high)' % (moves, (max(ys) - min(ys)) if ys else -1))
still = [d for d, w in lines()]
time.sleep(1.2)
need([d for d, w in lines()] == still, 'with no motion settings the lines stay still through the music')
kmcp.text('undo'); time.sleep(0.8)
need(not lines(), 'one undo takes the stroke and all its lines')

kmcp.text('brush_lab', action='use', name='Contours Test Push')
kmcp.text('draw_stroke', points=wave(0.45), duration_ms=200)
time.sleep(0.4)
seen = set()
for i in range(8):
    seen.add(tuple(d for d, w in lines()))
    time.sleep(0.05 + 0.09 * (i % 4))
need(len(seen) >= 3, 'Push: the kicks step the lines out (%d different frames of 8)' % len(seen))
kmcp.text('clear_canvas'); time.sleep(0.5)

kmcp.text('brush_lab', action='use', name='Contours Test Loop')
cx, cy, rr = 0.5, 0.5, 0.15
kmcp.text('draw_stroke', points=[[cx + rr * H / W * math.cos(2 * math.pi * j / 32), cy + rr * math.sin(2 * math.pi * j / 32)] for j in range(33)], duration_ms=300)
time.sleep(0.6)
q = [p for d, w in lines() for p in pts(d)]
R = rr * H
need(len(q) > 50 and all(math.hypot(x - cx * W, y - cy * H) < R + 6 for x, y in q), 'a loop with Fill fills with rings, all inside it (%d points)' % len(q))
kmcp.text('clear_canvas'); time.sleep(0.5)

kmcp.text('brush_lab', action='use', name='Contours Test Index')
kmcp.text('draw_stroke', points=wave(0.45), duration_ms=200)
time.sleep(0.6)
widths = sorted(set(w for d, w in lines()))
need(len(widths) >= 2 and widths[-1] >= widths[0] * 2, 'Index: heavier lines among the others (widths %s)' % widths)
for n in ('Contours Test', 'Contours Test Push', 'Contours Test Loop', 'Contours Test Index'):
    kmcp.text('brush_lab', action='delete', name=n)
print('CONTOURS LAB TESTS OK' if fails == 0 else '%d FAILED' % fails)
sys.exit(1 if fails else 0)
PYEOF
rc=$?
pkill -f -- "-Dkinseam.contoursLabRun=true"
exit $rc
