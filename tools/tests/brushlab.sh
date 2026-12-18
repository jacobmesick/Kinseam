#!/bin/bash
# The Brush Lab brush through MCP, on the demo music: every built-in recipe draws; a Live wire
# (bass -> width) keeps the stroke moving after the pen lifts, and Reaction 0 stills it; undo
# and redo; a broken recipe file doesn't stop the others; a dozen strokes keep the frame rate.
# Run from the repo root after ./build.sh and ./build-module.sh modules-2.0/brushLab <run>/modules:
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python with Pillow> DISPLAY=:99 tools/tests/brushlab.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.labRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
mkdir -p "$KINSEAM_DIR/Brushes"
rm -f "$KINSEAM_DIR/Brushes/"*.brush
printf '\000\001junk\377 = = <-\nlayer = 7\n' > "$KINSEAM_DIR/Brushes/Broken.brush"
cat > "$KINSEAM_DIR/Brushes/Pulse Test.brush" <<'EOF'
name = Pulse Test
layer = ribbon
L1.width = 10
wire = L1.width <- Bass, straight, 0.2 .. 3, live
EOF
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dalchemy.audioDemo=true -Dkinseam.labRun=true -jar Kinseam.jar > lab-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
KINSEAM_DIR="$KINSEAM_DIR" timeout 300 "$PY" - <<'PYEOF'
import sys, json, time, base64, io
sys.path.insert(0, 'tools/tests'); import kmcp
from PIL import Image, ImageChops
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
def img():
    r = kmcp.call('screenshot', format='png', max_width=640)
    return Image.open(io.BytesIO(base64.b64decode([c for c in r['content'] if c['type'] == 'image'][0]['data']))).convert('RGB')
def count(im, test, box=None):
    w, h = im.size
    x0, y0, x1, y1 = box or (0, 0, 1, 1)
    n = 0
    for y in range(int(y0 * h), int(y1 * h), 2):
        for x in range(int(x0 * w), int(x1 * w), 2):
            if test(im.getpixel((x, y))): n += 1
    return n
ink = lambda p: max(p) > 40
def strokes(): return json.loads(kmcp.text('performance'))['strokes']

need('Brush Lab' in kmcp.text('list_brushes'), 'Brush Lab is in the brush list')
sel = kmcp.text('select_brush', name='Brush Lab')
if 'Brush: Brush Lab' not in sel:
    print('FAIL selecting Brush Lab: ' + sel); sys.exit(1)
kmcp.text('set_colors', color='#F07AAE', second_color='#40C0FF', background='#000000')
ctl = kmcp.text('list_controls', brush='Brush Lab')
need('Brush Lab/Recipe' in ctl and 'Brush Lab/Size' in ctl and 'Brush Lab/Reaction' in ctl, 'Recipe, Size and Reaction controls')
need('Pulse Test' in ctl and 'Neon Lines' in ctl, 'recipes from the Brushes folder and built-ins are listed (broken file skipped or harmless)')
for i, name in enumerate(['Ribbon', 'Neon Lines', 'Dot Trail', 'Confetti', 'Ink Brush', 'Garland']):
    kmcp.text('clear_canvas'); time.sleep(0.3)
    kmcp.text('set_control', key='Brush Lab/Recipe', value=name)
    n0 = strokes()
    kmcp.text('draw_stroke', points=[[0.1, 0.5], [0.3, 0.4], [0.6, 0.6], [0.9, 0.5]], duration_ms=400); time.sleep(0.6)
    c = count(img(), ink)
    need(strokes() > n0 and c > 150, name + ' draws (%d ink px)' % c)
    if name == 'Garland':
        pk = count(img(), lambda p: p[0] > 180 and p[2] > 110 and p[1] < 170)
        need(pk > 10, 'Garland stamps take turns with both colours (%d pink px)' % pk)

# Swath: bars coloured between your two colours by the loudness drawn in
kmcp.text('clear_canvas'); time.sleep(0.3)
kmcp.text('set_control', key='Brush Lab/Recipe', value='Swath')
kmcp.text('draw_stroke', points=[[0.1, 0.5], [0.3, 0.35], [0.5, 0.6], [0.7, 0.4], [0.9, 0.5]], duration_ms=1500); time.sleep(0.8)
im = img()
P, B = (240, 122, 174), (64, 192, 255)
lit = off = second = 0
for p in im.getdata():
    if max(p[:3]) < 30:
        continue
    lit += 1
    # p = a*pink + b*blue (over black): solve on red and green, check blue
    det = P[0] * B[1] - B[0] * P[1]
    a = (p[0] * B[1] - B[0] * p[1]) / det
    b = (P[0] * p[1] - p[0] * P[1]) / det
    if abs(a * P[2] + b * B[2] - p[2]) > 40 or a < -0.15 or b < -0.15:
        off += 1
    if b > 0.3 and b > a * 0.5:
        second += 1
need(lit > 2000, 'Swath draws a broad swath (%d px)' % lit)
need(off < lit * 0.03, 'Swath colours lie between your two colours (%d of %d off)' % (off, lit))
need(second > 100, 'loud parts reach the second colour (%d px)' % second)

# a Live wire keeps it moving; Reaction 0 stills it
kmcp.text('clear_canvas'); time.sleep(0.3)
kmcp.text('set_control', key='Brush Lab/Recipe', value='Pulse Test')
kmcp.text('set_control', key='Brush Lab/Reaction', value=100)
kmcp.text('draw_stroke', points=[[0.1, 0.5], [0.9, 0.5]], duration_ms=300); time.sleep(0.5)
def change():
    tot = 0
    for k in range(4):
        a = img(); time.sleep(0.35); b = img()
        tot += count(ImageChops.difference(a, b), lambda p: max(p) > 30)
    return tot
moving = change()
need(moving > 30, 'a Live bass wire keeps the stroke moving (%d px changed)' % moving)
kmcp.text('set_control', key='Brush Lab/Reaction', value=0); time.sleep(0.5)
still = change()
need(still < moving * 0.2, 'Reaction 0 stills it (%d px)' % still)
kmcp.text('set_control', key='Brush Lab/Reaction', value=100)

# undo / redo (a slider change is its own undo step, so draw first)
kmcp.text('draw_stroke', points=[[0.1, 0.3], [0.9, 0.3]], duration_ms=300); time.sleep(0.5)
n = strokes()
kmcp.text('undo'); time.sleep(0.4)
need(strokes() < n, 'undo removes the stroke')
kmcp.text('redo'); time.sleep(0.6)
need(strokes() == n and change() > 30, 'redo brings it back, still moving')

# a dozen strokes: the frame rate holds
kmcp.text('clear_canvas')
kmcp.text('set_control', key='Brush Lab/Recipe', value='Neon Lines')
for i in range(12):
    y = 0.1 + i * 0.07
    kmcp.text('draw_stroke', points=[[0.05, y], [0.35, y + 0.05], [0.65, y - 0.03], [0.95, y + 0.02]], duration_ms=200)
time.sleep(4)
fps = json.loads(kmcp.text('performance')).get('fps', 0)
need(fps >= 40, 'a dozen Neon Lines strokes keep the frame rate (%s fps)' % fps)

# the brush_lab MCP tool: save, list, get, use, draw, delete; bad input is a plain error
recipe = 'name = MCP Made\nlayer = dots\nL1.size = 9\nwire = L1.size <- Kick, straight, 1 .. 2, live\n'
r = kmcp.text('brush_lab', action='save', name='MCP Made', text=recipe)
need('MCP Made' in r, 'save: ' + r[:80])
need('MCP Made' in kmcp.text('brush_lab', action='list'), 'list has it')
g = kmcp.text('brush_lab', action='get', name='MCP Made')
need('L1.size = 9' in g and 'Kick' in g, 'get returns the recipe text')
kmcp.text('clear_canvas'); time.sleep(0.3)
u = kmcp.text('brush_lab', action='use', name='MCP Made')
need('MCP Made' in u and 'Brush Lab' in u, 'use: ' + u[:80])
n0 = strokes()
kmcp.text('draw_stroke', points=[[0.1, 0.5], [0.9, 0.5]], duration_ms=300); time.sleep(0.5)
need(strokes() > n0 and count(img(), ink) > 50, 'draws with the recipe after use')
need('opened' in kmcp.text('brush_lab', action='open').lower(), 'open shows the Lab window')
need('deleted' in kmcp.text('brush_lab', action='delete', name='MCP Made').lower(), 'delete')
need('MCP Made' not in kmcp.text('brush_lab', action='list'), 'gone from the list')
e = kmcp.call('brush_lab', action='get', name='No Such Recipe')
need(e.get('isError') and 'No Such Recipe' in json.dumps(e), 'an unknown name is a plain error')
e = kmcp.call('brush_lab', action='delete', name='Ribbon')
need(e.get('isError'), 'a built-in can\'t be deleted')
kmcp.text('clear_canvas')
print('BRUSH LAB TESTS ' + ('OK' if fails == 0 else 'FAILED'))
sys.exit(1 if fails else 0)
PYEOF
code=$?
grep -q "Exception" "$KINSEAM_DIR/lab-run.log" && { echo "FAIL exceptions in the log:"; grep -m3 -A3 "Exception" "$KINSEAM_DIR/lab-run.log"; code=1; }
pkill -f -- "-Dkinseam.labRun=true"
exit $code
