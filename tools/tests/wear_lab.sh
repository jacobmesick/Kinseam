#!/bin/bash
# Brush Lab Wear (Life): a Wear brush's stroke crumbles over its life in bars and then leaves the canvas;
# a plain brush's stroke beside it stays whole. Read from the SVG export (two bars at the demo's
# 128 BPM = 3.75 s).
# Run from the repo root after ./build.sh (and the brushLab module built into KINSEAM_DIR):
#   KINSEAM_DIR=<a working Kinseam folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/wear_lab.sh
set -u
pkill -f -- "-Dkinseam.wearLabRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
  -Dkinseam.wearLabRun=true -Dkinseam.noPictures=true -Dalchemy.audioDemo=true \
  -jar Kinseam.jar > wear-lab-run.log 2>&1 &)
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

WEAR = """name = Wear Test
life.wear = 2
life.chip = 0
life.crumble = 80
layer = shape
L1.colour = mine
L1.opacity = 255
"""
PLAIN = """name = Wear Test Plain
layer = shape
L1.colour = second
L1.opacity = 255
"""
for t in (WEAR, PLAIN):
    kmcp.text('brush_lab', action='save', name=t.split('\n')[0][7:], text=t)
kmcp.text('set_colors', color='#FF0000', second_color='#0000FF')
kmcp.text('set_pen', canvas_fluid='off'); kmcp.text('clear_canvas'); time.sleep(0.5)

def blob(x, y, r):
    return [[x + r * math.cos(i / 16.0 * math.pi), y + r * math.sin(i / 16.0 * math.pi)] for i in range(33)]

NAMES = {'red': (255, 0, 0), 'blue': (0, 0, 255)}
def shapes():
    out = os.path.join(D, 'wear-lab.svg')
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

def pieces(ds):
    return sum(d.count('M') for d in ds)

kmcp.text('brush_lab', action='use', name='Wear Test Plain')
kmcp.text('draw_stroke', points=blob(0.3, 0.5, 0.12), duration_ms=200)
kmcp.text('brush_lab', action='use', name='Wear Test')
kmcp.text('draw_stroke', points=blob(0.7, 0.5, 0.12), duration_ms=200)
time.sleep(0.2)
a = shapes()
need(len(a['red']) == 1 and len(a['blue']) == 1, 'both strokes are on the canvas')
time.sleep(1.8)
b = shapes()
need(b['red'] and (pieces(b['red']) > pieces(a['red']) or len(b['red'][0]) > len(a['red'][0]) * 1.3),
     'half way through its life the Wear stroke has bites out of it (%d pieces, %d -> %d characters)'
     % (pieces(b['red']), len(a['red'][0]) if a['red'] else 0, len(b['red'][0]) if b['red'] else 0))
need(b['blue'] == a['blue'], 'the plain stroke is untouched')
time.sleep(3.0)
c = shapes()
need(not c['red'], 'after its life the Wear stroke has left the canvas')
need(c['blue'] == a['blue'], 'and the plain one is still there, whole')
kmcp.text('undo'); time.sleep(0.8)
need(not shapes()['blue'], 'undo takes the plain stroke (the worn-out one is gone for good, Undo still in step)')
for n in ('Wear Test', 'Wear Test Plain'):
    kmcp.text('brush_lab', action='delete', name=n)
print('WEAR LAB TESTS OK' if fails == 0 else '%d FAILED' % fails)
sys.exit(1 if fails else 0)
PYEOF
rc=$?
pkill -f -- "-Dkinseam.wearLabRun=true"
exit $rc
