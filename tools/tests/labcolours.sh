#!/bin/bash
# Brush Lab colours: Colour alternate 1 / 2 draw solid in the layer's own colours, and Gradient start
# holds the first colour up to the start, then blends to the last by the end of the stroke.
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/labcolours.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
JBIN=$(dirname "$JAVA")
D=$(mktemp -d); "$JBIN/javac" -d "$D" tools/tests/org/alchemy/core/RobotDrag.java || { echo "FAIL compile RobotDrag"; exit 1; }
pkill -f -- "-Dkinseam.coloursRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dkinseam.coloursRun=true -jar Kinseam.jar > colours-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
sleep 2
KINSEAM_DIR="$KINSEAM_DIR" timeout 200 "$PY" - <<'PYEOF'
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
import math
LINE = [[0.2, 0.5], [0.5, 0.5], [0.8, 0.5]]
LOOP = [[0.5 + 0.15 * math.cos(a * math.pi / 24), 0.5 + 0.25 * math.sin(a * math.pi / 24)] for a in range(49)]
def draw(layer_lines, layer='ribbon\nL1.width = 40', points=LINE):
    kmcp.text('brush_lab', action='save', text='name = Colour Test\nlayer = ' + layer + '\n' + layer_lines)
    time.sleep(0.8)
    kmcp.text('select_brush', name='Colour Test')
    kmcp.text('clear_canvas')
    time.sleep(0.4)
    kmcp.text('draw_stroke', points=points, duration_ms=600)
    time.sleep(1.0)
    im = ImageGrab.grab(xdisplay=os.environ.get('DISPLAY', ':99')).convert('RGB')
    k = json.loads(kmcp.text('kinseam_status'))
    sz = [int(v) for v in k['canvas'].split()[0].split('x')]
    o = k.get('canvas_on_screen') or {'x': 0, 'y': 0}
    return lambda fx: im.getpixel((o['x'] + int(sz[0] * fx), o['y'] + int(sz[1] * 0.5)))
px = draw('L1.colour = alt1\nL1.alts = #00ff00,#ff00ff\n')
c = px(0.5)
need(c[1] > 200 and c[0] < 60 and c[2] < 60, 'Colour alternate 1 draws in the layer\'s first colour (green): %s' % (c,))
px = draw('L1.colour = alt2\nL1.alts = #00ff00,#ff00ff\n')
c = px(0.5)
need(c[0] > 200 and c[2] > 200 and c[1] < 60, 'Colour alternate 2 draws in its second (magenta): %s' % (c,))
grad = 'L1.colour = along\nL1.gradient = two:#ff0000,#0000ff\n'
px = draw(grad)
a0 = px(0.45)
need(a0[2] > 60 and a0[0] > 60, 'with Gradient start 0, 40%% along is already blending: %s' % (a0,))
px = draw(grad + 'L1.gradstart = 60\n')
a = px(0.45)
need(a[0] > 200 and a[2] < 30, 'with Gradient start 60, 40%% along is still the first colour: %s' % (a,))
z = px(0.78)
need(z[2] > 180 and z[0] < 80, 'and near the end it has blended to the last: %s' % (z,))
# Follow shape: rings that follow the loop, the first colour at its edge, the last in its middle
px = draw('L1.colour = inward\nL1.gradient = two:#ff0000,#0000ff\n', layer='shape', points=LOOP)
e, m, c = px(0.36), px(0.43), px(0.5)
need(e[0] > 200 and e[2] < 60, 'Follow shape: red at the edge of the loop: %s' % (e,))
need(c[2] > 200 and c[0] < 60, 'blue in its middle: %s' % (c,))
need(60 < m[0] < 220 and 60 < m[2] < 220, 'and between the two half way in: %s' % (m,))
px = draw('L1.colour = inward\nL1.gradient = two:#ff0000,#0000ff\nL1.gradstart = 70\n', layer='shape', points=LOOP)
m2 = px(0.43)
need(m2[0] > 200 and m2[2] < 40, 'with Gradient start 70, half way in is still the first colour: %s' % (m2,))
kmcp.text('clear_canvas')
kmcp.text('brush_lab', action='delete', name='Colour Test')
kmcp.text('set_colors', color=st['color'], second_color=st['second_color'])
kmcp.text('select_brush', name=st['brush'])
log = open(os.path.join(os.environ['KINSEAM_DIR'], 'colours-run.log')).read()
need('Exception' not in log, 'no exceptions')
print('LAB COLOURS OK' if fails == 0 else 'LAB COLOURS FAILED %d' % fails)
sys.exit(1 if fails else 0)
PYEOF
r=$?
pkill -f -- "-Dkinseam.coloursRun=true"
exit $r
