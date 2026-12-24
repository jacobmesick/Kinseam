#!/bin/bash
# Brush Lab Hush (Life): over the demo beat with silent breaks, a brush with Hush grey 100 loses its
# colour in the quiet part and gets it back when the beat returns; a brush without Hush keeps its
# colour all along. Read from the SVG export's fill colours.
# Run from the repo root after ./build.sh (and the brushLab module built into KINSEAM_DIR):
#   KINSEAM_DIR=<a working Kinseam folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/hush_lab.sh
set -u
pkill -f -- "-Dkinseam.hushLabRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
  -Dkinseam.hushLabRun=true -Dkinseam.noPictures=true -Dalchemy.audioDemo=true -Dalchemy.audioDemoBreak=10,8 \
  -jar Kinseam.jar > hush-lab-run.log 2>&1 &)
up=0
for i in $(seq 60); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
[ $up = 1 ] || { echo "FAIL Kinseam did not start"; exit 1; }

KINSEAM_DIR="$KINSEAM_DIR" "$PY" - <<'PYEOF'
import sys, os, re, time, json, colorsys
sys.path.insert(0, 'tools/tests'); import kmcp
kmcp.TIMEOUT = 120
D = os.environ['KINSEAM_DIR']
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1

HUSH = """name = Hush Test Red
life.grey = 100
life.dim = 0
life.ease = 3
life.listen = quiet
layer = shape
L1.colour = mine
L1.opacity = 255
"""
PLAIN = """name = Hush Test Blue
layer = shape
L1.colour = second
L1.opacity = 255
"""
HOLD = """name = Hush Test Hold
life.hold = on
life.listen = quiet
life.ease = 3
layer = dots
L1.colour = second
L1.spacing = 8
L1.size = 14
L1.opacity = 255
wire = L1.size <- Noise, straight, 0.5 .. 1.5, live
"""
for t in (HUSH, PLAIN, HOLD):
    kmcp.text('brush_lab', action='save', name=t.split('\n')[0][7:], text=t)
kmcp.text('set_colors', color='#FF2020', second_color='#2040FF')
kmcp.text('set_pen', canvas_fluid='off'); kmcp.text('clear_canvas'); time.sleep(0.5)

def blob(x, y):
    import math
    return [[x + 0.06 * math.cos(i / 8.0 * math.pi), y + 0.06 * math.sin(i / 8.0 * math.pi)] for i in range(17)]
kmcp.text('brush_lab', action='use', name='Hush Test Red')
for k in range(3):
    kmcp.text('draw_stroke', points=blob(0.2 + 0.2 * k, 0.3), duration_ms=150)
kmcp.text('brush_lab', action='use', name='Hush Test Blue')
for k in range(3):
    kmcp.text('draw_stroke', points=blob(0.2 + 0.2 * k, 0.7), duration_ms=150)
kmcp.text('brush_lab', action='use', name='Hush Test Hold')
kmcp.text('draw_stroke', points=[[0.1 + 0.8 * i / 20, 0.9] for i in range(21)], duration_ms=200)

def shapes():
    out = os.path.join(D, 'hush-lab-d.svg')
    if os.path.exists(out): os.remove(out)
    kmcp.text('canvas_file', action='export_vector', path=out)
    for i in range(40):
        if os.path.exists(out) and os.path.getsize(out) > 0: break
        time.sleep(0.25)
    time.sleep(0.3)
    t = open(out).read()
    os.remove(out)
    return re.findall(r' d="([^"]*)"', t)

def fills():
    out = os.path.join(D, 'hush-lab.svg')
    if os.path.exists(out): os.remove(out)
    kmcp.text('canvas_file', action='export_vector', path=out)
    for i in range(40):
        if os.path.exists(out) and os.path.getsize(out) > 0: break
        time.sleep(0.25)
    time.sleep(0.3)
    s = open(out).read()
    os.remove(out)
    reds, blues = [], []
    for m in re.finditer(r'fill[:=]"?(#[0-9a-fA-F]{6}|rgb\((\d+),\s*(\d+),\s*(\d+)\))', s):
        if m.group(1).startswith('#'):
            h = m.group(1)
            r, g, b = int(h[1:3], 16), int(h[3:5], 16), int(h[5:7], 16)
        else:
            r, g, b = int(m.group(2)), int(m.group(3)), int(m.group(4))
        hh, sat, v = colorsys.rgb_to_hsv(r / 255.0, g / 255.0, b / 255.0)
        if max(r, g, b) - min(r, g, b) < 8 and r < 40:
            continue    # the background
        if b > r: blues.append(sat)
        else: reds.append(sat)
    return reds, blues

def level():
    return json.loads(kmcp.text('audio_status')).get('level') or 0

# the loop plays 10 s, then 8 s almost silent: find a quiet stretch, then a loud one
saw_quiet = saw_loud = False
for i in range(90):
    time.sleep(0.5)
    lv = level()
    reds, blues = fills()
    if not reds or not blues:
        continue
    if not saw_loud and saw_quiet and lv > 0.1 and i > 4:
        time.sleep(2.5)
        reds, blues = fills()
        need(min(reds) > 0.6, 'the beat comes back: the red brush gets its colour back (saturation %.2f)' % min(reds))
        a = shapes(); time.sleep(0.6); b = shapes()
        need(a != b, 'and the Hold brush moves again with its Noise wire')
        saw_loud = True
        break
    if not saw_quiet and lv < 0.03 and i > 4:
        time.sleep(3.5)
        reds, blues = fills()
        need(max(reds) < 0.25, 'the music goes quiet: the Hush brush greys (saturation %.2f)' % max(reds))
        need(min(blues) > 0.6, 'and the brush without Hush keeps its colour (saturation %.2f)' % min(blues))
        a = shapes(); time.sleep(0.6); b = shapes()
        need(len(a) > 3 and a == b, 'a brush with Hold stops moving while hushed (its Noise wire would move it every frame)')
        saw_quiet = True
need(saw_quiet and saw_loud, 'heard a quiet part and the beat again')
for n in ('Hush Test Red', 'Hush Test Blue', 'Hush Test Hold'):
    kmcp.text('brush_lab', action='delete', name=n)
print('HUSH LAB TESTS OK' if fails == 0 else '%d FAILED' % fails)
sys.exit(1 if fails else 0)
PYEOF
rc=$?
pkill -f -- "-Dkinseam.hushLabRun=true"
exit $rc
