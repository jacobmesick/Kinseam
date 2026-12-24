#!/bin/bash
# Brush Lab Ghosts (Life): a Ghosts brush's shape gets two coloured copies under it, pulled apart with the
# demo music; a plain brush's doesn't; undo takes the copies with their stroke, and they are never strokes
# of their own. Read from the SVG export.
# Run from the repo root after ./build.sh (and the brushLab module built into KINSEAM_DIR):
#   KINSEAM_DIR=<a working Kinseam folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/ghost_lab.sh
set -u
pkill -f -- "-Dkinseam.ghostLabRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
  -Dkinseam.ghostLabRun=true -Dkinseam.noPictures=true -Dalchemy.audioDemo=true \
  -jar Kinseam.jar > ghost-lab-run.log 2>&1 &)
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

GHOST = """name = Ghost Test
life.split = 40
life.snap = 0
life.turn = 0
life.fringe = 80
life.ghostpitch = off
layer = shape
L1.colour = mine
L1.opacity = 255
"""
PLAIN = """name = Ghost Test Plain
layer = shape
L1.colour = mine
L1.opacity = 255
"""
for t in (GHOST, PLAIN):
    kmcp.text('brush_lab', action='save', name=t.split('\n')[0][7:], text=t)
kmcp.text('set_colors', color='#FF0000', second_color='#0000FF')
kmcp.text('set_pen', canvas_fluid='off'); kmcp.text('clear_canvas'); time.sleep(0.5)

def blob(x, y):
    return [[x + 0.04 * math.cos(i / 8.0 * math.pi), y + 0.04 * math.sin(i / 8.0 * math.pi)] for i in range(17)]

NAMES = {'red': (255, 0, 0), 'blue': (0, 0, 255), 'black': (0, 0, 0), 'white': (255, 255, 255), 'aqua': (0, 255, 255)}
def strokes():
    out = os.path.join(D, 'ghost-lab.svg')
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
        st = (sm.group(1) if sm else '') + ';' + stack[-1]   # the path's own style first, then its groups'
        c = re.search(r'fill:(rgb\((\d+),(\d+),(\d+)\)|[a-z]+)', st)
        if not c or c.group(1) == 'none': continue
        if c.group(2):
            r, g, b = int(c.group(2)), int(c.group(3)), int(c.group(4))
        elif c.group(1) in NAMES:
            r, g, b = NAMES[c.group(1)]
        else:
            continue
        if max(r, g, b) < 60: continue      # the background
        op = re.search(r'fill-opacity:([0-9.]+)', st)
        x = float(re.findall(r'-?\d+(?:\.\d+)?', dm.group(1))[0])
        got.append((x, r, b, float(op.group(1)) if op else 1.0))
    return sorted(got)

kmcp.text('brush_lab', action='use', name='Ghost Test Plain')
kmcp.text('draw_stroke', points=blob(0.3, 0.5), duration_ms=120)
kmcp.text('brush_lab', action='use', name='Ghost Test')
kmcp.text('draw_stroke', points=blob(0.7, 0.5), duration_ms=120)
time.sleep(1.5)
st = kmcp.obj('kinseam_status')
W = int(re.match(r'(\d+)x', st['canvas']).group(1))
got = strokes()
print('shapes:', [(round(x), r, b, round(o, 2)) for x, r, b, o in got])
plain = [g for g in got if g[0] < 0.5 * W]
right = [g for g in got if g[0] >= 0.5 * W]
need(len(plain) == 1, 'the plain stroke is one shape: %d' % len(plain))
need(len(right) == 3, 'the Ghosts stroke is its shape and two copies: %d' % len(right))
main = [g for g in right if g[1] == 255 and g[2] == 0 and g[3] > 0.99]
red = [g for g in right if g[1] == 255 and g[2] == 40]
cyan = [g for g in right if g[1] == 0 and g[2] == 255]
need(len(main) == 1 and len(red) == 1 and len(cyan) == 1, 'red and cyan copies (Pitch off) and the shape itself')
if main and red and cyan:
    need(abs(red[0][3] - 0.8) < 0.03 and abs(cyan[0][3] - 0.8) < 0.03, 'copies at Fringe 80%%: %.2f %.2f' % (red[0][3], cyan[0][3]))
    dr, dc = red[0][0] - main[0][0], cyan[0][0] - main[0][0]
    need(dr >= 5.5 and abs(dr + dc) < 0.6, 'pulled apart either side, along Turn 0\'s direction: %+.1f / %+.1f px' % (dr, dc))
    ds = []
    for i in range(10):
        g = strokes(); rr = [x for x, r, b, o in g if r == 255 and b == 40]
        if rr: ds.append(rr[0] - main[0][0])
        time.sleep(0.2)
    need(ds and max(ds) - min(ds) > 1, 'and the distance moves with the music: %.1f .. %.1f px' % (min(ds), max(ds)))
kmcp.text('undo'); time.sleep(1)
got = strokes()
need(len(got) == 1 and got[0][0] < 0.5 * W, 'undo takes the stroke and its copies, leaving the plain one: %s' % [(round(x), r, b) for x, r, b, o in got])
kmcp.text('redo'); time.sleep(1)
g1 = strokes(); time.sleep(0.6); g2 = strokes()
need(len(g1) == 4, 'redo brings the stroke back with its two copies: %d shapes' % len(g1))
need(len(g1) == 4 and len(g2) == 4 and [x for x, r, b, o in g1] != [x for x, r, b, o in g2], 'and they move with the music again')
kmcp.text('undo'); time.sleep(1)
need(len(strokes()) == 1, 'undo again: the plain one is left')
kmcp.text('undo'); time.sleep(1)
need(len(strokes()) == 0, 'one more undo: the canvas is empty (the copies were never a stroke of their own)')
# the Chromatic Aberration affect runs the same maths: still two copies of every new shape, moving
need('on' in kmcp.text('set_affect', name='Chromatic Aberration', on=True), 'the Chromatic Aberration affect turns on')
kmcp.text('brush_lab', action='use', name='Ghost Test Plain')
kmcp.text('draw_stroke', points=blob(0.5, 0.5), duration_ms=120)
time.sleep(1.5)
a1 = strokes(); time.sleep(0.6); a2 = strokes()
need(len(a1) == 3, 'with the affect, a plain stroke gets its two copies: %d shapes' % len(a1))
need(len(a1) == 3 and len(a2) == 3 and [x for x, r, b, o in a1] != [x for x, r, b, o in a2], 'and they move with the music')
kmcp.text('set_affect', name='Chromatic Aberration', on=False)
kmcp.text('clear_canvas'); time.sleep(0.3)
for n in ('Ghost Test', 'Ghost Test Plain'):
    kmcp.text('brush_lab', action='delete', name=n)
print('GHOST LAB TESTS OK' if fails == 0 else '%d FAILED' % fails)
sys.exit(1 if fails else 0)
PYEOF
rc=$?
pkill -f -- "-Dkinseam.ghostLabRun=true"
exit $rc
