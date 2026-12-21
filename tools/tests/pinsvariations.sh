#!/bin/bash
# Pins and variations: the toolbar's Variation list draws a brush's variation, a pin changes the
# next strokes only, and a switch back resets moved pins. Part 2: Hold keeps the brush through a
# Scene (its colour still applies) and a Scene recalled mid-stroke changes the brush at pen-up.
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/pinsvariations.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
JBIN=$(dirname "$JAVA")
D=$(mktemp -d); "$JBIN/javac" -d "$D" tools/tests/org/alchemy/core/RobotDrag.java || { echo "FAIL compile RobotDrag"; exit 1; }
pkill -f -- "-Dkinseam.pinsRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dkinseam.pinsRun=true -jar Kinseam.jar > pins-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
sleep 2
KINSEAM_DIR="$KINSEAM_DIR" timeout 300 "$PY" - <<'PYEOF'
import sys, os, json, time
sys.path.insert(0, 'tools/tests'); import kmcp
from PIL import ImageGrab
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
st = json.loads(kmcp.text('kinseam_status'))
kmcp.text('set_colors', color='#FFFFFF', second_color='#808080', alpha=255, blend='normal')
def controls():
    out = {}
    for c in json.loads(kmcp.text('list_controls', brush='Brush Lab')):
        out[c['key']] = c
    return out
def key(word):
    for k in controls():
        if k.split('/', 1)[1].split(':')[-1] == word:
            return k
    return None
def thick(y):
    im = ImageGrab.grab(xdisplay=os.environ.get('DISPLAY', ':99')).convert('RGB')
    k = json.loads(kmcp.text('kinseam_status'))
    w, h = [int(v) for v in k['canvas'].split()[0].split('x')]
    o = k.get('canvas_on_screen') or {'x': 0, 'y': 0}
    x = o['x'] + int(w * 0.5)
    n = 0
    for yy in range(int(h * (y - 0.12)), int(h * (y + 0.12))):
        p = im.getpixel((x, o['y'] + yy))
        n += 1 if p[0] > 128 else 0
    return n
def stroke(y):
    kmcp.text('draw_stroke', points=[[0.3, y], [0.5, y], [0.7, y]], duration_ms=300)
    time.sleep(0.8)
kmcp.text('brush_lab', action='save', text='name = PV Test\nlayer = ribbon\nL1.width = 40\npins = L1.width\nvariation = Thin\n[Thin] L1.width = 6\n')
time.sleep(0.8)
kmcp.text('select_brush', name='PV Test')
kmcp.text('clear_canvas')
time.sleep(0.4)
vk, pk = key('Variation'), key('Pin 1')
need(vk is not None and pk is not None, 'the toolbar has Variation and Pin 1: %s %s' % (vk, pk))
if vk and pk:
    c = controls()
    need('Base' in str(c[vk]) and 'Thin' in str(c[vk]), 'Variation lists Base and Thin')
    need(c[pk].get('value') == 50, 'Pin 1 shows the width 40 along 0.5..80: %s' % c[pk].get('value'))
    stroke(0.3)
    kmcp.text('set_control', key=vk, value='Thin')
    time.sleep(0.4)
    stroke(0.6)
    a, b = thick(0.3), thick(0.6)
    need(30 <= a <= 50, 'the base draws about 40 px: %d' % a)
    need(3 <= b <= 10, 'Thin draws about 6 px: %d' % b)
    kmcp.text('set_control', key=pk, value=100)
    time.sleep(0.3)
    stroke(0.85)
    need(thick(0.85) > 60, 'a moved pin changes the next stroke: %d' % thick(0.85))
    need(3 <= thick(0.6) <= 10, 'and not the stroke already drawn: %d' % thick(0.6))
    kmcp.text('set_control', key=vk, value='Base')
    kmcp.text('set_control', key=vk, value='Thin')
    time.sleep(0.4)
    need(controls()[pk].get('value') == 7, 'switching back resets the moved pin to Thin (6 px -> 7): %s' % controls()[pk].get('value'))
    kmcp.text('brush_lab', action='save', text='name = PV Test\nlayer = ribbon\nL1.width = 40\npins = L1.width\nvariation = Thin\n[Thin] L1.width = 6\n'
              + 'variation = Big\n[Big] toolbar.size = 150\n')
    time.sleep(0.8)
    sk = key('Size')
    kmcp.text('set_control', key=vk, value='Base')
    kmcp.text('set_control', key=sk, value=100)
    kmcp.text('set_control', key=vk, value='Big')
    time.sleep(0.3)
    big = controls()[sk].get('value')
    kmcp.text('set_control', key=vk, value='Base')
    time.sleep(0.3)
    need(big == 150 and controls()[sk].get('value') == 100, 'a variation\'s Size goes back when Base is chosen: %s then %s' % (big, controls()[sk].get('value')))
    kmcp.text('select_brush', name='PV Test', variation='Base')
    time.sleep(0.3)
    need(controls()[vk].get('value') == 'Base', 'select_brush picks a variation: %s' % controls()[vk].get('value'))
    kmcp.text('select_brush', name='PV Test', variation='Thin')
    time.sleep(0.3)
    need(controls()[vk].get('value') == 'Thin', 'select_brush picks a variation: %s' % controls()[vk].get('value'))
    kmcp.text('brush_lab', action='save', text='name = PV Test\nlayer = ribbon\nL1.width = 40\n')
    time.sleep(0.8)
    need(json.loads(kmcp.text('kinseam_status'))['brush'] is not None, 'saving without the variation in use carries on')
kmcp.text('clear_canvas')
kmcp.text('brush_lab', action='delete', name='PV Test')

# part 2: Hold, and a switch that waits for pen-up (classic brushes)
import threading
def brush():
    return json.loads(kmcp.text('kinseam_status'))['brush']
def hold(**a):
    return json.loads(kmcp.text('hold', **a))
names = [b.split('  ')[0] for b in json.loads(kmcp.text('list_brushes')).get('brushes', [])]
A, B = 'Silk Ribbon', 'Glitter'
need(A in names and B in names, 'two classic brushes to switch between: %s' % names[:6])
kmcp.text('select_brush', name=B)
kmcp.text('set_colors', color='#FF0000')
kmcp.text('scenes', action='save', name='PV Scene')
kmcp.text('set_colors', color='#FFFFFF')
kmcp.text('select_brush', name=A)
need(hold(on=True)['held'], 'Hold goes on')
kmcp.text('scenes', action='go', name='PV Scene', bars=0)
time.sleep(0.5)
h = hold()
need(brush() == A and h['waiting'], 'held: the Scene leaves the brush and waits: %s %s' % (brush(), h))
need(json.loads(kmcp.text('kinseam_status'))['color'].upper().startswith('#FF0000'), 'held: the Scene colour still applies: %s'
     % json.loads(kmcp.text('kinseam_status'))['color'])
hold(on=False)
time.sleep(0.5)
need(brush() == B and not hold()['waiting'], 'let go: the Scene brush: %s' % brush())
kmcp.text('select_brush', name=A)
kmcp.text('clear_canvas')
pts = [[0.2 + 0.6 * i / 40.0, 0.5] for i in range(41)]
t = threading.Thread(target=lambda: kmcp.text('draw_stroke', points=pts, duration_ms=2000))
t.start()
time.sleep(0.8)
kmcp.text('scenes', action='go', name='PV Scene', bars=0)
time.sleep(0.3)
mid = brush()
need(mid == A and hold()['waiting'], 'mid-stroke: the brush waits for pen-up: %s' % mid)
t.join(10)
time.sleep(0.6)
need(brush() == B and not hold()['waiting'], 'after pen-up: the Scene brush: %s' % brush())
need(json.loads(kmcp.text('kinseam_status')).get('strokes', 1) >= 1, 'the stroke was drawn')
# a recall that started while held but switches after Hold is let go still sets the brush's own sliders
gl = [c for c in json.loads(kmcp.text('list_controls', brush=B)) if c['key'].startswith(B + '/') and 'min' in c and c.get('max', 0) - c.get('min', 0) >= 4]
if gl:
    gk, lo, hi = gl[0]['key'], gl[0]['min'], gl[0]['max']
    kmcp.text('select_brush', name=B)
    kmcp.text('set_control', key=gk, value=lo)
    kmcp.text('scenes', action='save', name='PV Glide')
    kmcp.text('set_control', key=gk, value=hi)
    kmcp.text('select_brush', name=A)
    hold(on=True)
    kmcp.text('scenes', action='go', name='PV Glide', bars=1, switch_at='end', on_bar=False)
    time.sleep(0.2)
    hold(on=False)
    time.sleep(5)
    v = [c for c in json.loads(kmcp.text('list_controls', brush=B)) if c['key'] == gk][0]['value']
    need(brush() == B and v == lo, 'a Scene started while held sets its brush values when it lands: %s %s (want %s)' % (brush(), v, lo))
    kmcp.text('scenes', action='delete', name='PV Glide')
else:
    need(False, 'a slider on %s to test with' % B)
kmcp.text('scenes', action='delete', name='PV Scene')
kmcp.text('clear_canvas')
kmcp.text('set_colors', color=st['color'], second_color=st['second_color'])
kmcp.text('select_brush', name=st['brush'])
log = open(os.path.join(os.environ['KINSEAM_DIR'], 'pins-run.log')).read()
need('Exception' not in log, 'no exceptions')
print('PINS AND VARIATIONS OK' if fails == 0 else 'PINS AND VARIATIONS FAILED %d' % fails)
sys.exit(1 if fails else 0)
PYEOF
r=$?
pkill -f -- "-Dkinseam.pinsRun=true"
exit $r
