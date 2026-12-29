#!/bin/bash
# The side panels inside the main window: the brush list / Audio dock in the left edge and the Brushes
# panel in the right edge. They cover the canvas edge (the canvas keeps its size), clicks on them draw
# nothing, the grip resizes and slides them shut, Tab and L still work, and they go back to windows.
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/sidebay.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
JBIN=$(dirname "$JAVA")
D=$(mktemp -d); "$JBIN/javac" -d "$D" tools/tests/org/alchemy/core/RobotDrag.java || { echo "FAIL compile RobotDrag"; exit 1; }
pkill -f -- "-Dkinseam.bayRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
# start the bays at their default width and open (a width saved by an earlier run would move them)
rm -rf "$HOME/.java/.userPrefs/org/alchemy/bay"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dkinseam.bayRun=true -jar Kinseam.jar > bay-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
sleep 2
KINSEAM_DIR="$KINSEAM_DIR" ROBOT="$JBIN/java -cp $D org.alchemy.core.RobotDrag" timeout 300 "$PY" - <<'PYEOF'
import sys, os, json, time, subprocess
sys.path.insert(0, 'tools/tests'); import kmcp
from PIL import ImageGrab, ImageChops
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
def robot(*a):
    subprocess.run(os.environ['ROBOT'].split() + [str(x) for x in a], stderr=subprocess.DEVNULL, check=True)
    time.sleep(0.7)
def panel(name, **kw):
    return json.loads(kmcp.text('show_panel', panel=name, **kw))
def place(name):
    # reading the place opens the panel; only call it when it should be open
    return panel(name)['place']
def strokes():
    return json.loads(kmcp.text('performance'))['strokes']
def gold(box):
    im = ImageGrab.grab(xdisplay=os.environ.get('DISPLAY', ':99')).crop(box).convert('RGB')
    return sum(1 for (r, g, b) in im.getdata() if r > 150 and g > 100 and b < 110 and r - b > 80)

# start from windows of their own (and leave the brush as it was at the end)
brush0 = json.loads(kmcp.text('kinseam_status'))['brush']
panel('brush_list', inside=False)
panel('brushes', inside=False)
c0 = place('brushes')['canvas']

L = panel('brush_list', inside=True)['place']
need(L['inside'] and L['open'] and 'bay' in L, 'the brush list moves inside the window, open: %s' % L)
lb = L['bay']
time.sleep(0.8)
need(lb[3] > 300 and lb[2] >= 230, 'the left bay is full height and at least 230 wide: %s' % lb)
need(L['canvas'] == c0, 'the canvas keeps its size: %s / %s' % (L['canvas'], c0))
need(gold((lb[0] + lb[2] - 6, lb[1] + lb[3] // 2 - 20, lb[0] + lb[2], lb[1] + lb[3] // 2 + 20)) > 10, 'the grip has its gold handle')

R = panel('brushes', inside=True)['place']
rb = R['bay']
need(R['inside'] and R['open'], 'the Brushes panel moves inside the window: %s' % R)
need(rb[0] > lb[0] + lb[2] + 300 and abs(rb[1] - lb[1]) < 2, 'it sits on the right edge: %s' % rb)
need(R['canvas'] == c0, 'the canvas still keeps its size')
win_right = rb[0] + rb[2]

# the brush list search types inside the main window without firing shortcuts
r = panel('brush_list')
sb = r['search']
robot('type', sb[0] + 20, sb[1] + sb[3] // 2, 'glitt')
r = panel('brush_list')
need(r['place']['open'] and r['query'] == 'glitt', 'typing in the search stays in the search (no L shortcut): %s' % r['query'])
robot('key', sb[0] + 20, sb[1] + sb[3] // 2, 27)

# a drag that starts on a bay never reaches the canvas; the same drag started on the canvas does
# (on this test display the canvas shows the pen's guide line while drawing: count the pixels that changed)
def look(x0, x1, y0, y1):
    im = ImageGrab.grab(xdisplay=os.environ.get('DISPLAY', ':99')).crop((x0, y0, x1, y1)).convert('L')
    return im
def changed(a, b): return sum(ImageChops.difference(a, b).point(lambda v: 255 if v > 40 else 0).histogram()[255:])
kmcp.text('select_brush', name='Kintsugi')
kmcp.text('clear_canvas')
time.sleep(0.8)
mx = (lb[0] + lb[2] + rb[0]) // 2
yb = rb[1] + rb[3] - 140
box = (lb[0] + lb[2] + 10, rb[0] - 10, yb - 120, yb + 20)
ink0 = look(*box)
robot(rb[0] + 40, yb, mx, yb - 100)
time.sleep(0.5)
ink1 = look(*box)
n = changed(ink0, ink1); need(n < 20, 'a drag that starts on the Brushes panel leaves nothing on the canvas: %d pixels' % n)
robot(mx + 60, yb, mx - 60, yb - 100)
time.sleep(0.5)
ink2 = look(*box)
n = changed(ink1, ink2); need(n >= 20, 'the same drag started on the canvas does: %d pixels' % n)
kmcp.text('clear_canvas')
time.sleep(0.5)

# drag the grip to widen the right bay
w0 = R['bay_width']
gy = rb[1] + rb[3] // 2
robot(rb[0] + 2, gy, rb[0] - 98, gy)
R = place('brushes')
need(abs(R['bay_width'] - (w0 + 100)) <= 6, 'dragging the grip widens it: %d -> %d' % (w0, R['bay_width']))
need(abs(R['bay'][0] + R['bay'][2] - win_right) <= 1, 'still against the right edge')
need(R['canvas'] == c0, 'the canvas keeps its size while resizing')
robot(R['bay'][0] + 2, gy, R['bay'][0] + 102, gy)
R = place('brushes')
need(abs(R['bay_width'] - w0) <= 6, 'and back narrower: %d' % R['bay_width'])

# click the grip: slide shut; click the strip: slide open
rb = R['bay']
robot('click', rb[0] + 2, gy)
time.sleep(0.4)
R = place('brushes')
need(R['shut'] and R['bay'][2] == 12, 'a click on the grip slides it shut: %s' % R['bay'])
robot('click', R['bay'][0] + 6, gy)
time.sleep(0.4)
R = place('brushes')
need(not R['shut'] and R['bay'][2] == R['bay_width'], 'a click on the strip slides it open: %s' % R['bay'])

# Tab hides both and brings them back
cx = mx
gy = lb[1] + lb[3] // 2
robot('key', cx, 200, 9)
need(gold((lb[0] + lb[2] - 6, gy - 20, lb[0] + lb[2], gy + 20)) < 3, 'Tab hides the left bay')
robot('key', cx, 200, 9)
need(gold((lb[0] + lb[2] - 6, gy - 20, lb[0] + lb[2], gy + 20)) > 10, 'Tab brings it back')

# L closes and opens the list inside
robot('key', cx, 200, 76)
need(gold((lb[0] + lb[2] - 6, gy - 20, lb[0] + lb[2], gy + 20)) < 3, 'L closes the list')
robot('key', cx, 200, 76)
L = place('brush_list')
need(L['inside'] and L['open'], 'L opens it inside again')

# back to windows of their own, still open
L = panel('brush_list', inside=False)['place']
need(not L['inside'] and L['open'] and 'bay' not in L, 'the brush list goes back to its own window, open: %s' % L)
R = panel('brushes', inside=False)['place']
need(not R['inside'] and R['open'], 'the Brushes panel goes back to its own window')
kmcp.text('clear_canvas')
kmcp.text('select_brush', name=brush0)

log = open(os.path.join(os.environ['KINSEAM_DIR'], 'bay-run.log')).read()
need('Exception' not in log, 'no exceptions' + ('' if 'Exception' not in log else ': ' + log[log.index('Exception') - 200:log.index('Exception') + 300]))
print('SIDE BAYS OK' if fails == 0 else 'SIDE BAYS FAILED %d' % fails)
sys.exit(1 if fails else 0)
PYEOF
r=$?
pkill -f -- "-Dkinseam.bayRun=true"
exit $r
