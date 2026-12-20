#!/bin/bash
# Brush Lab area fill through MCP: Fill Off draws as before; Loop fills a drawn loop (an open line
# closes); Tap fills an area enclosed by lines already on the canvas and does nothing in open space;
# Outline adds the edge; one Undo takes a fill away; Steps gives more colours.
# Run from the repo root after ./build.sh and ./build-module.sh modules-2.0/brushLab <run>/modules:
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python with Pillow> DISPLAY=:99 tools/tests/areafill.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.areaRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dalchemy.audioDemo=true -Dkinseam.areaRun=true -jar Kinseam.jar > area-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
KINSEAM_DIR="$KINSEAM_DIR" timeout 300 "$PY" - <<'PYEOF'
import sys, os, re, json, time, base64, io
sys.path.insert(0, 'tools/tests'); import kmcp
from PIL import Image
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
def img():
    r = kmcp.call('screenshot', format='png', max_width=640)
    im = Image.open(io.BytesIO(base64.b64decode([c for c in r['content'] if c['type'] == 'image'][0]['data']))).convert('RGB')
    SIZE[:] = im.size
    return im
ink = lambda p: max(p) > 40
def at(im, fx, fy):
    w, h = im.size
    return ink(im.getpixel((int(fx * w), int(fy * h))))
def inks(im):
    w, h = im.size
    return [(x, y) for y in range(0, h, 2) for x in range(0, w, 2) if ink(im.getpixel((x, y)))]
def box(pts):
    xs = [p[0] for p in pts]; ys = [p[1] for p in pts]
    return (min(xs), min(ys), max(xs), max(ys)) if pts else None
def strokes(): return json.loads(kmcp.text('performance'))['strokes']
def svg_colours():
    p = os.path.join(os.environ['KINSEAM_DIR'], 'area-test.svg')
    kmcp.text('canvas_file', action='export_vector', format='svg', path=p)
    return set(tuple(int(v) for v in m) for m in re.findall(r'fill:rgb\((\d+),(\d+),(\d+)\)', open(p).read()))
def draw(pts, ms=500):
    kmcp.text('draw_stroke', points=pts, duration_ms=ms); time.sleep(0.8)
def setc(k, v): kmcp.text('set_control', key='Brush Lab/' + k, value=v)
def fresh(): kmcp.text('clear_canvas'); time.sleep(0.3)
square = [[0.3, 0.3], [0.7, 0.3], [0.7, 0.7], [0.3, 0.7], [0.3, 0.3]]
SIZE = [640, 360]
def inside(b, m):
    W, H = SIZE
    return b and b[0] >= 0.3 * W - m and b[2] <= 0.7 * W + m and b[1] >= 0.3 * H - m and b[3] <= 0.7 * H + m

kmcp.text('select_brush', name='Brush Lab')
kmcp.text('set_colors', color='#F07AAE', second_color='#40C0FF', background='#000000')
setc('Size', 100)
ctl = kmcp.text('list_controls', brush='Brush Lab')
for c in ['Fill', 'Fill angle', 'Rows', 'Gap', 'Outline', 'Steps']:
    need('"Brush Lab/%s"' % c in ctl, c + ' is a Brush Lab control')
kmcp.text('brush_lab', action='save', name='Test Line', text='name = Test Line\nlayer = ribbon\nL1.width = 6\n')

# Fill Off: a normal stroke round the square, nothing inside
setc('Fill', 'Off'); setc('Recipe', 'Broad Fill'); fresh()
draw(square)
im = img()
need(not at(im, 0.5, 0.5) and at(im, 0.3, 0.5), 'Fill Off draws a stroke, not a fill')

# Loop: Broad Fill fills the inside, nothing beyond it (Outline off)
setc('Fill', 'Loop'); setc('Outline', False); fresh()
draw(square)
im = img(); b = box(inks(im))
need(at(im, 0.5, 0.5) and at(im, 0.35, 0.35) and at(im, 0.65, 0.65), 'Loop fills the loop')
need(inside(b, 4), 'Loop paints nothing beyond the loop: %s' % (b,))

# Loop with marks: Straw stays inside
setc('Recipe', 'Straw'); fresh()
draw(square)
im = img(); pts = inks(im); b = box(pts)
need(len(pts) > 1500 and inside(b, 4), 'Straw fills with marks only inside the loop (%d px, %s)' % (len(pts), b))

# Loop with lines: Neon Lines stays inside, reaching the edges
setc('Recipe', 'Neon Lines'); fresh()
draw(square)
im = img(); pts = inks(im); b = box(pts)
W, H = SIZE
need(len(pts) > 400 and inside(b, 4) and b[0] <= 0.3 * W + 4 and b[2] >= 0.7 * W - 4,
     'Neon Lines fills with lines edge to edge, only inside (%d px, %s)' % (len(pts), b))

# an open line closes
setc('Recipe', 'Broad Fill'); fresh()
draw([[0.3, 0.3], [0.3, 0.7], [0.7, 0.7], [0.7, 0.3]])
im = img()
need(at(im, 0.5, 0.5) and inside(box(inks(im)), 4), 'an open line closes straight and fills')

# Outline on: the edge too
setc('Outline', True); fresh()
draw(square)
im = img()
need(at(im, 0.5, 0.5) and at(im, 0.5, 0.3 - 0.04) and not inside(box(inks(im)), 4), 'Outline draws the edge as well')
setc('Outline', False)

# Tap: a square drawn with Fill Off, then a tap inside fills it
setc('Fill', 'Off'); setc('Recipe', 'Test Line'); fresh()
draw(square)
setc('Fill', 'Tap'); setc('Gap', 4); setc('Recipe', 'Broad Fill')
n0 = strokes()
draw([[0.5, 0.5]], 100)
im = img()
need(at(im, 0.5, 0.5) and at(im, 0.33, 0.35) and not at(im, 0.2, 0.5) and not at(im, 0.5, 0.15), 'Tap fills the enclosed area')
need(strokes() > n0, 'the tap adds a stroke')
kmcp.text('undo'); time.sleep(0.5)
im = img()
need(not at(im, 0.5, 0.5) and at(im, 0.3, 0.5), 'one Undo takes the fill away, the square stays')
n1 = strokes()
draw([[0.1, 0.1]], 100)
draw([[0.3, 0.5]], 100)
need(strokes() == n1 and not at(img(), 0.1, 0.1), 'Tap in open space or on a line adds nothing')

# Steps: more colour steps
setc('Fill', 'Loop'); setc('Recipe', 'Straw'); fresh()
setc('Steps', 24)
draw(square)
cs = svg_colours() - {(0, 0, 0)}
need(len(cs) > 8, 'Steps 24 gives more than 8 colours (%d)' % len(cs))
setc('Steps', 8); setc('Fill', 'Off'); setc('Gap', 4)
kmcp.text('brush_lab', action='delete', name='Test Line')
print('AREA FILL TESTS OK' if fails == 0 else 'AREA FILL TESTS FAILED (%d)' % fails)
sys.exit(1 if fails else 0)
PYEOF
code=$?
pkill -f -- "-Dkinseam.areaRun=true"
for i in $(seq 30); do pgrep -f -- "-Dkinseam.areaRun=true" >/dev/null || break; sleep 1; done
exit $code
