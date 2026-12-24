#!/bin/bash
# Brush Lab path shapers: Route 90 draws in straight across and up-and-down runs, Scope moves the
# stroke with the live waveform while a plain stroke stays still, Glitch moves slices on the kicks,
# and one undo takes a shaped stroke. Read from the SVG export.
# Run from the repo root after ./build.sh (and the brushLab module built into KINSEAM_DIR):
#   KINSEAM_DIR=<a working Kinseam folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/path_lab.sh
set -u
pkill -f -- "-Dkinseam.pathLabRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
  -Dkinseam.pathLabRun=true -Dkinseam.noPictures=true -Dalchemy.audioDemo=true \
  -jar Kinseam.jar > path-lab-run.log 2>&1 &)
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
    out = os.path.join(D, 'path-lab.svg')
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

def brush(name, path, extra="L1.width = 4\n"):
    t = "name = %s\n%slayer = ribbon\nL1.colour = mine\nL1.opacity = 255\n%s" % (name, path, extra)
    kmcp.text('brush_lab', action='save', name=name, text=t)

def runs(ls):
    """the polygons' edges: (length, angle 0..180)"""
    out = []
    for d, w in ls:
        for sub in re.split(r'(?=M)', d):
            q = pts(sub)
            for (x0, y0), (x1, y1) in zip(q, q[1:]):
                L = math.hypot(x1 - x0, y1 - y0)
                if L > 3:   # the corners' bevels and the ends' caps are shorter
                    out.append((L, math.degrees(math.atan2(y1 - y0, x1 - x0)) % 180))
    return out

brush('Path Test Route', "path.route = 90\npath.grid = 16\n")
brush('Path Test Scope', "path.scope = 40\n")
brush('Path Test Plain', "path.smooth = 20\n")
brush('Path Test Glitch', "path.glitch = 40\npath.slice = 30\n")
kmcp.text('set_colors', color='#FF0000', second_color='#0000FF')
kmcp.text('set_pen', canvas_fluid='off'); kmcp.text('clear_canvas'); time.sleep(0.5)

def wave(y):
    return [[0.3 + i * 0.02, y + 0.08 * math.sin(i / 3.0)] for i in range(21)]

kmcp.text('brush_lab', action='use', name='Path Test Route')
kmcp.text('draw_stroke', points=wave(0.45), duration_ms=300)
time.sleep(0.6)
e = runs(lines())
total = sum(L for L, a in e)
square = sum(L for L, a in e if min(a, abs(a - 90), 180 - a) < 2)
need(total > 200 and square > 0.9 * total, 'Route 90: straight across and up-and-down runs (%.0f%% of %.0f px)' % (100 * square / max(1, total), total))
kmcp.text('undo'); time.sleep(0.8)
need(not lines(), 'one undo takes the routed stroke')

kmcp.text('brush_lab', action='use', name='Path Test Plain')
kmcp.text('draw_stroke', points=wave(0.3), duration_ms=200)
kmcp.text('brush_lab', action='use', name='Path Test Scope')
kmcp.text('draw_stroke', points=wave(0.65), duration_ms=200)
time.sleep(0.5)
def split(ls):
    top = tuple(d for d, w in ls if pts(d) and pts(d)[0][1] < 0.5 * 640)
    low = tuple(d for d, w in ls if pts(d) and pts(d)[0][1] >= 0.5 * 640)
    return top, low
H = int(re.match(r'(\d+)x(\d+)', kmcp.obj('kinseam_status')['canvas']).group(2))
plain, scoped = set(), set()
for i in range(8):
    ls = lines()
    plain.add(tuple(d for d, w in ls if pts(d) and pts(d)[0][1] < 0.47 * H))
    scoped.add(tuple(d for d, w in ls if pts(d) and pts(d)[0][1] >= 0.47 * H))
    time.sleep(0.05 + 0.09 * (i % 4))
need(len(scoped) >= 4 and len(plain) == 1, 'Scope: the stroke moves with the waveform (%d different frames of 8), a plain one stays still (%d)' % (len(scoped), len(plain)))
kmcp.text('clear_canvas'); time.sleep(0.5)

kmcp.text('brush_lab', action='use', name='Path Test Glitch')
kmcp.text('draw_stroke', points=wave(0.45), duration_ms=200)
time.sleep(0.4)
seen = set()
for i in range(8):
    seen.add(tuple(d for d, w in lines()))
    time.sleep(0.05 + 0.09 * (i % 4))
need(len(seen) >= 2, 'Glitch: the slices jump on the kicks (%d different frames of 8)' % len(seen))
for n in ('Path Test Route', 'Path Test Scope', 'Path Test Plain', 'Path Test Glitch'):
    kmcp.text('brush_lab', action='delete', name=n)
print('PATH LAB TESTS OK' if fails == 0 else '%d FAILED' % fails)
sys.exit(1 if fails else 0)
PYEOF
rc=$?
pkill -f -- "-Dkinseam.pathLabRun=true"
exit $rc
