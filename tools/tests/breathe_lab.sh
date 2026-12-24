#!/bin/bash
# Brush Lab Breathe (Life): over the demo beat with silent breaks, a brush with Swell and Kick grows
# and jumps with the music, round its own centre, while a brush without Breathe stays as drawn; in the
# quiet part it settles back to the size it was drawn and rests. Read from the SVG export.
# Run from the repo root after ./build.sh (and the brushLab module built into KINSEAM_DIR):
#   KINSEAM_DIR=<a working Kinseam folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/breathe_lab.sh
set -u
pkill -f -- "-Dkinseam.breatheLabRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
  -Dkinseam.breatheLabRun=true -Dkinseam.noPictures=true -Dalchemy.audioDemo=true -Dalchemy.audioDemoBreak=10,8 \
  -jar Kinseam.jar > breathe-lab-run.log 2>&1 &)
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

BREATHE = """name = Breathe Test Red
life.swell = 80
life.kick = 60
life.stagger = 0
layer = shape
L1.colour = mine
L1.opacity = 255
"""
PLAIN = """name = Breathe Test Blue
layer = shape
L1.colour = second
L1.opacity = 255
"""
for t in (BREATHE, PLAIN):
    kmcp.text('brush_lab', action='save', name=t.split('\n')[0][7:], text=t)
kmcp.text('set_colors', color='#FF2020', second_color='#2040FF')
kmcp.text('set_pen', canvas_fluid='off'); kmcp.text('clear_canvas'); time.sleep(0.5)

def blob(x, y):
    return [[x + 0.06 * math.cos(i / 8.0 * math.pi), y + 0.06 * math.sin(i / 8.0 * math.pi)] for i in range(17)]

def level():
    return json.loads(kmcp.text('audio_status')).get('level') or 0

# draw in a quiet part, so the drawn size is the size at rest
for i in range(60):
    if level() < 0.03: break
    time.sleep(0.5)
time.sleep(1)
kmcp.text('brush_lab', action='use', name='Breathe Test Red')
kmcp.text('draw_stroke', points=blob(0.3, 0.5), duration_ms=150)
kmcp.text('brush_lab', action='use', name='Breathe Test Blue')
kmcp.text('draw_stroke', points=blob(0.7, 0.5), duration_ms=150)
time.sleep(0.5)

def boxes():
    out = os.path.join(D, 'breathe-lab.svg')
    if os.path.exists(out): os.remove(out)
    kmcp.text('canvas_file', action='export_vector', path=out)
    for i in range(40):
        if os.path.exists(out) and os.path.getsize(out) > 0: break
        time.sleep(0.25)
    time.sleep(0.3)
    s = open(out).read()
    os.remove(out)
    got = {}
    for m in re.finditer(r'<path d="([^"]*)"[^>]*fill:rgb\((\d+),(\d+),(\d+)\)', s):
        r, b = int(m.group(2)), int(m.group(4))
        if max(r, b) < 100: continue    # the background
        nums = [float(v) for v in re.findall(r'-?\d+(?:\.\d+)?', m.group(1))]
        xs, ys = nums[0::2], nums[1::2]
        if not xs: continue
        key = 'red' if r > b else 'blue'
        got[key] = (min(xs), min(ys), max(xs), max(ys))
    return got

rest = boxes()
need('red' in rest and 'blue' in rest, 'both strokes are on the canvas: %s' % sorted(rest))
def width(b): return b[2] - b[0]
def centre(b): return ((b[0] + b[2]) / 2, (b[1] + b[3]) / 2)

# wait for the beat
for i in range(60):
    if level() > 0.1: break
    time.sleep(0.5)
time.sleep(1.5)
wr, wb, moved = [], [], False
for i in range(12):
    g = boxes()
    wr.append(width(g['red'])); wb.append(width(g['blue']))
    time.sleep(0.15)
need(max(wr) > width(rest['red']) * 1.1, 'with the beat the Breathe stroke grows (%.0f px wide at rest, up to %.0f)' % (width(rest['red']), max(wr)))
need(max(wr) - min(wr) > 2, 'and keeps changing with the music (%.0f .. %.0f px)' % (min(wr), max(wr)))
need(max(wb) - min(wb) < 0.5 and abs(wb[0] - width(rest['blue'])) < 0.5, 'the stroke without Breathe stays as drawn')
g = boxes()
cr, c0 = centre(g['red']), centre(rest['red'])
need(math.hypot(cr[0] - c0[0], cr[1] - c0[1]) < 2, 'it grows round its own centre (moved %.1f px)' % math.hypot(cr[0] - c0[0], cr[1] - c0[1]))

# the next quiet part: back to rest, and resting
for i in range(60):
    if level() < 0.03: break
    time.sleep(0.5)
time.sleep(2.5)
a = boxes(); time.sleep(0.6); b = boxes()
need(abs(width(a['red']) - width(rest['red'])) < 1, 'in the quiet it settles back to the size it was drawn (%.1f vs %.1f px)' % (width(a['red']), width(rest['red'])))
need(a == b, 'and rests: nothing changes')
for n in ('Breathe Test Red', 'Breathe Test Blue'):
    kmcp.text('brush_lab', action='delete', name=n)
print('BREATHE LAB TESTS OK' if fails == 0 else '%d FAILED' % fails)
sys.exit(1 if fails else 0)
PYEOF
rc=$?
pkill -f -- "-Dkinseam.breatheLabRun=true"
exit $rc
