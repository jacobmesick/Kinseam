#!/bin/bash
# Brush Lab Age colour (Life): each new stroke of an Age brush moves its older strokes a step towards
# their end colour (the Secondary they were drawn with) and fades them; an ordinary brush's strokes keep
# their colour; with Clock: beat, a stroke ages on the demo beat with nobody drawing. Read from the SVG.
# Run from the repo root after ./build.sh (and the brushLab module built into KINSEAM_DIR):
#   KINSEAM_DIR=<a working Kinseam folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/age_lab.sh
set -u
pkill -f -- "-Dkinseam.ageLabRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
  -Dkinseam.ageLabRun=true -Dkinseam.noPictures=true -Dalchemy.audioDemo=true \
  -jar Kinseam.jar > age-lab-run.log 2>&1 &)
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

AGE = """name = Age Test
life.trail = 4
life.agefade = 50
layer = shape
L1.colour = mine
L1.opacity = 255
"""
PLAIN = """name = Age Test Plain
layer = shape
L1.colour = mine
L1.opacity = 255
"""
CLOCK = """name = Age Test Clock
life.trail = 6
life.ageclock = beat
layer = shape
L1.colour = mine
L1.opacity = 255
"""
for t in (AGE, PLAIN, CLOCK):
    kmcp.text('brush_lab', action='save', name=t.split('\n')[0][7:], text=t)
kmcp.text('set_colors', color='#FF0000', second_color='#0000FF')
kmcp.text('set_pen', canvas_fluid='off'); kmcp.text('clear_canvas'); time.sleep(0.5)

def blob(x, y):
    return [[x + 0.04 * math.cos(i / 8.0 * math.pi), y + 0.04 * math.sin(i / 8.0 * math.pi)] for i in range(17)]

NAMES = {'red': (255, 0, 0), 'blue': (0, 0, 255), 'black': (0, 0, 0), 'white': (255, 255, 255), 'purple': (128, 0, 128), 'fuchsia': (255, 0, 255)}
def strokes():
    out = os.path.join(D, 'age-lab.svg')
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

kmcp.text('brush_lab', action='use', name='Age Test Plain')
for k in range(3):
    kmcp.text('draw_stroke', points=blob(0.15 + 0.15 * k, 0.25), duration_ms=120)
kmcp.text('brush_lab', action='use', name='Age Test')
for k in range(5):
    kmcp.text('draw_stroke', points=blob(0.1 + 0.15 * k, 0.6), duration_ms=120)
time.sleep(1)
got = strokes()
print('strokes:', [(round(x), r, b, round(o, 2)) for x, r, b, o in got])
reds = [g for g in got if g[1] == 255 and g[2] == 0 and g[3] > 0.99]
need(len(reds) >= 4, 'the ordinary brush\'s three strokes and the newest Age stroke keep their red: %d all red' % len(reds))
blues = [g for g in got if g[2] > 200]
need(len(blues) >= 2, 'the Age brush\'s two oldest have gone all the way to blue (Trail 4): %d' % len(blues))
mid = [g for g in got if 30 < g[2] < 230 and 30 < g[1] < 230]
need(len(mid) >= 2, 'the ones between are on their way, purple: %d' % len(mid))
faded = [g for g in blues if abs(g[3] - 0.5) < 0.05]
need(len(faded) >= 2, 'and the oldest are faded by half (Age fade 50): %s' % [round(g[3], 2) for g in blues])

kmcp.text('clear_canvas'); time.sleep(0.5)
kmcp.text('brush_lab', action='use', name='Age Test Clock')
kmcp.text('draw_stroke', points=blob(0.5, 0.5), duration_ms=120)
time.sleep(0.3)
first = strokes()
time.sleep(4)
later = strokes()
need(first and later and later[0][2] > first[0][2] + 100, 'Clock: beat - with nobody drawing, the stroke ages on the beat (blue %d, then %d)' % (first[0][2] if first else -1, later[0][2] if later else -1))
for n in ('Age Test', 'Age Test Plain', 'Age Test Clock'):
    kmcp.text('brush_lab', action='delete', name=n)
print('AGE LAB TESTS OK' if fails == 0 else '%d FAILED' % fails)
sys.exit(1 if fails else 0)
PYEOF
rc=$?
pkill -f -- "-Dkinseam.ageLabRun=true"
exit $rc
