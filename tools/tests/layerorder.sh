#!/bin/bash
# Brush Lab layers are drawn in stack order: the last layer (the top row in the Lab's list) is drawn
# over the others. Two ribbons along the same stroke, one Primary and one Secondary: the colour on
# top is the later layer's, and swapping the layers swaps the colour.
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/layerorder.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
JBIN=$(dirname "$JAVA")
D=$(mktemp -d); "$JBIN/javac" -d "$D" tools/tests/org/alchemy/core/RobotDrag.java || { echo "FAIL compile RobotDrag"; exit 1; }
pkill -f -- "-Dkinseam.orderRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dkinseam.orderRun=true -jar Kinseam.jar > order-run.log 2>&1 &)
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
kmcp.text('set_colors', color='#FF0000', second_color='#0000FF', alpha=255, blend='normal')
def top_colour(first, second):
    kmcp.text('brush_lab', action='save', text='name = Order Test\nlayer = ribbon\nL1.colour = %s\nL1.width = 40\n'
              'layer = ribbon\nL2.colour = %s\nL2.width = 40\n' % (first, second))
    time.sleep(0.8)
    kmcp.text('select_brush', name='Order Test')
    kmcp.text('clear_canvas')
    time.sleep(0.4)
    kmcp.text('draw_stroke', points=[[0.3, 0.5], [0.5, 0.5], [0.7, 0.5]], duration_ms=400)
    time.sleep(1.0)
    im = ImageGrab.grab(xdisplay=os.environ.get('DISPLAY', ':99')).convert('RGB')
    # the canvas fills the main window at the screen's top-left; sample the stroke's middle
    k = json.loads(kmcp.text('kinseam_status'))
    sz = [int(v) for v in k['canvas'].split()[0].split('x')]
    o = k.get('canvas_on_screen') or {'x': 0, 'y': 0}
    r = g = b = 0
    for dx in range(-30, 31, 10):
        p = im.getpixel((o['x'] + int(sz[0] * 0.5) + dx, o['y'] + int(sz[1] * 0.5)))
        r += p[0]; b += p[2]
    return 'red' if r > b * 2 else 'blue' if b > r * 2 else 'mixed %d/%d' % (r, b)
c = top_colour('mine', 'second')
need(c == 'blue', 'Layer 2 (Secondary) is drawn over Layer 1 (Primary): %s' % c)
c = top_colour('second', 'mine')
need(c == 'red', 'swap the layers and Primary is on top: %s' % c)
kmcp.text('clear_canvas')
kmcp.text('brush_lab', action='delete', name='Order Test')
kmcp.text('set_colors', color=st['color'], second_color=st['second_color'])
kmcp.text('select_brush', name=st['brush'])
log = open(os.path.join(os.environ['KINSEAM_DIR'], 'order-run.log')).read()
need('Exception' not in log, 'no exceptions')
print('LAYER ORDER OK' if fails == 0 else 'LAYER ORDER FAILED %d' % fails)
sys.exit(1 if fails else 0)
PYEOF
r=$?
pkill -f -- "-Dkinseam.orderRun=true"
exit $r
