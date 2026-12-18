#!/bin/bash
# The Curve, Circle, Ellipse and Arc shape modes with a real mouse (java.awt.Robot on the X
# display): each draws its shape with the brush, where it should be; Esc throws a curve away.
# Run from the repo root after ./build.sh:
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python with Pillow> DISPLAY=:99 tools/tests/shapes.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
PEN=$(mktemp -d)
"$(dirname "$JAVA")/javac" -d "$PEN" tools/tests/robot/Pen.java || exit 1
pkill -f -- "-Dkinseam.shapesRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dkinseam.shapesRun=true -jar Kinseam.jar > shapes-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
PEN="$PEN" KINSEAM_DIR="$KINSEAM_DIR" timeout 200 "$PY" - <<'PYEOF'
import sys, os, json, time, base64, io, subprocess
sys.path.insert(0, 'tools/tests'); import kmcp
from PIL import Image
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
JAVA = os.environ.get('JAVA', 'java')
def perf(): return json.loads(kmcp.text('performance'))
def stat(): return json.loads(kmcp.text('kinseam_status'))
p = stat()
ox, oy = p['canvas_on_screen']['x'], p['canvas_on_screen']['y']
cw, ch = [int(v) for v in p['canvas'].split(' ')[0].split('x')]
def pen(*cmds):
    out = []
    for c in cmds:
        w = c.split()
        if w[0] in ('move', 'drag', 'click', 'dbl', 'right'):
            c = '%s %d %d' % (w[0], ox + int(w[1]), oy + int(w[2]))
        out.append(c)
    subprocess.run([JAVA, '-cp', os.environ['PEN'], 'Pen'] + out, check=True, capture_output=True)
    time.sleep(0.6)
def ink_box():
    r = kmcp.call('screenshot', view='canvas', format='png', max_width=cw)
    im = Image.open(io.BytesIO(base64.b64decode([c for c in r['content'] if c['type'] == 'image'][0]['data']))).convert('RGB')
    bg = (0, 0, 0)
    xs, ys = [], []
    for y in range(0, im.size[1], 2):
        for x in range(0, im.size[0], 2):
            q = im.getpixel((x, y))
            if max(abs(q[i] - bg[i]) for i in range(3)) > 60:
                xs.append(x); ys.append(y)
    return (min(xs), min(ys), max(xs), max(ys)) if xs else None
def close(box, want, tol=14):
    return box is not None and all(abs(box[i] - want[i]) <= tol for i in range(4))
def mode(m):
    kmcp.text('set_pen', shape_mode=m, style='stroke', line_width=3)
    kmcp.text('clear_canvas'); time.sleep(0.3)

kmcp.text('select_brush', name='Texture Fill')
kmcp.text('set_colors', color='#FFFFFF', background='#000000')
cx, cy = cw // 2, ch // 2
# Circle: press at the centre, drag out the radius
mode('circle')
n = perf()['strokes']
pen('move %d %d' % (cx, cy), 'down', 'drag %d %d' % (cx + 100, cy), 'up')
b = ink_box()
need(perf()['strokes'] > n and close(b, (cx - 100, cy - 100, cx + 100, cy + 100)), 'Circle: a circle round the press (%s)' % (b,))
# Ellipse: drag a box
mode('ellipse')
pen('move %d %d' % (cx - 200, cy - 80), 'down', 'drag %d %d' % (cx + 200, cy + 80), 'up')
b = ink_box()
need(close(b, (cx - 200, cy - 80, cx + 200, cy + 80)), 'Ellipse: fills the dragged box (%s)' % (b,))
# Arc: drag end to end, then move to bend it and click
mode('arc')
pen('move %d %d' % (cx - 200, cy + 60), 'down', 'drag %d %d' % (cx + 200, cy + 60), 'up', 'move %d %d' % (cx, cy - 90), 'click %d %d' % (cx, cy - 90))
b = ink_box()
need(close(b, (cx - 200, cy - 90, cx + 200, cy + 60)), 'Arc: from end to end through the bend (%s)' % (b,))
# Curve: a click, a press-and-drag (bends the curve), a click, Enter
mode('curve')
pen('click %d %d' % (cx - 200, cy), 'move %d %d' % (cx, cy), 'down', 'drag %d %d' % (cx + 80, cy - 80), 'up',
    'click %d %d' % (cx + 200, cy), 'key ENTER')
b = ink_box()
# dragging the middle point's handle up and right makes an S, like a pen tool: in from below, out above
need(b is not None and b[1] < cy - 25 and b[3] > cy + 25 and abs(b[0] - (cx - 200)) < 14 and abs(b[2] - (cx + 200)) < 14,
     'Curve: from the first point to the last, bent into an S by the drag (%s)' % (b,))
# Esc throws a curve away
kmcp.text('clear_canvas'); time.sleep(0.3)
n = perf()['strokes']
pen('click %d %d' % (cx - 100, cy), 'click %d %d' % (cx + 100, cy + 50), 'key ESCAPE')
need(perf()['strokes'] == n and ink_box() is None, 'Curve: Esc throws it away')
# G cycles through all seven modes
seen = set()
for i in range(7):
    seen.add(stat()['shape_mode'])
    pen('key G')
need(len(seen) == 7, 'G cycles through the seven modes (%s)' % sorted(seen))
kmcp.text('set_pen', shape_mode='freehand')
kmcp.text('clear_canvas')
print('SHAPES TESTS ' + ('OK' if fails == 0 else 'FAILED'))
sys.exit(1 if fails else 0)
PYEOF
code=$?
grep -q "Exception" "$KINSEAM_DIR/shapes-run.log" && { echo "FAIL exceptions in the log:"; grep -m3 -A3 "Exception" "$KINSEAM_DIR/shapes-run.log"; code=1; }
pkill -f -- "-Dkinseam.shapesRun=true"
rm -rf "$PEN"
exit $code
