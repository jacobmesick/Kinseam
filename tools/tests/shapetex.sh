#!/bin/bash
# Brush Lab shape layers, grain and a recipe's own Fill through MCP: Solid Shape fills the loop;
# outline and sketch styles; Charcoal Shape shows grain and exports it to SVG as a pattern; a
# recipe's fill = loop / tap works with the toolbar Fill Off; a Live wire on a textured layer runs.
# Run from the repo root after ./build.sh and ./build-module.sh modules-2.0/brushLab <run>/modules:
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python with Pillow> DISPLAY=:99 tools/tests/shapetex.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
mkdir -p "$KINSEAM_DIR/textures/grain" && cp textures/grain/*.png "$KINSEAM_DIR/textures/grain/"
pkill -f -- "-Dkinseam.shapeTexRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dalchemy.audioDemo=true -Dkinseam.shapeTexRun=true -jar Kinseam.jar > shapetex-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
KINSEAM_DIR="$KINSEAM_DIR" timeout 300 "$PY" - <<'PYEOF'
import sys, os, re, json, time, base64, io
sys.path.insert(0, 'tools/tests'); import kmcp
from PIL import Image, ImageStat
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
SIZE = [640, 360]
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
def inside(b, m):
    W, H = SIZE
    return b and b[0] >= 0.3 * W - m and b[2] <= 0.7 * W + m and b[1] >= 0.3 * H - m and b[3] <= 0.7 * H + m
def spread(im):
    W, H = im.size
    return ImageStat.Stat(im.crop((int(0.4 * W), int(0.4 * H), int(0.6 * W), int(0.6 * H))).convert('L')).stddev[0]
def strokes(): return json.loads(kmcp.text('performance'))['strokes']
def draw(pts, ms=500):
    kmcp.text('draw_stroke', points=pts, duration_ms=ms); time.sleep(0.8)
def setc(k, v): kmcp.text('set_control', key='Brush Lab/' + k, value=v)
def fresh(): kmcp.text('clear_canvas'); time.sleep(0.3)
def recipe(name, text):
    kmcp.text('brush_lab', action='save', name=name, text='name = %s\n%s' % (name, text))
    setc('Recipe', name)
square = [[0.3, 0.3], [0.7, 0.3], [0.7, 0.7], [0.3, 0.7], [0.3, 0.3]]

kmcp.text('select_brush', name='Brush Lab')
kmcp.text('set_colors', color='#F07AAE', second_color='#40C0FF', background='#000000')
setc('Size', 100); setc('Fill', 'Off')
ctl = kmcp.text('list_controls', brush='Brush Lab')
for n in ['Solid Shape', 'Charcoal Shape']:
    need(n in ctl, n + ' is in the Recipe list')

setc('Recipe', 'Solid Shape'); fresh()
draw(square)
im = img(); b = box(inks(im))
need(at(im, 0.5, 0.5) and at(im, 0.35, 0.35) and inside(b, 4), 'Solid Shape fills the loop, nothing beyond (%s)' % (b,))
need(spread(im) < 4, 'Solid Shape is flat colour (spread %.1f)' % spread(im))

recipe('Test Outline', 'layer = shape\nL1.style = outline\nL1.width = 4\n'); fresh()
draw(square)
im = img()
need(not at(im, 0.5, 0.5) and at(im, 0.3, 0.5) and at(im, 0.5, 0.7), 'style outline: the edge, not the inside')

recipe('Test Sketch', 'layer = shape\nL1.style = sketch\nL1.width = 4\n'); fresh()
draw(square)
need(at(img(), 0.5, 0.5), 'style sketch fills when the pen lifts')

setc('Recipe', 'Solid Shape'); fresh()
n0 = strokes()
draw([[0.5, 0.5]], 100)
draw([[0.2, 0.2], [0.8, 0.2]], 300)
need(strokes() >= n0, 'a tap and a straight line with Solid Shape draw without trouble')

setc('Recipe', 'Charcoal Shape'); fresh()
draw(square)
im = img()
need(at(im, 0.35, 0.65) or at(im, 0.65, 0.35) or at(im, 0.5, 0.5), 'Charcoal Shape draws')
need(spread(im) > 12, 'Charcoal Shape shows grain (spread %.1f)' % spread(im))
p = os.path.join(os.environ['KINSEAM_DIR'], 'shapetex-test.svg')
res = kmcp.text('canvas_file', action='export_vector', format='svg', path=p)
svg = open(p).read() if os.path.exists(p) else ''
if not svg: print('     export said: ' + res[:300])
nimg = len(re.findall(r'<image', svg))
need('<pattern' in svg and 1 <= nimg <= 8, 'the SVG fills the shape with grain patterns (%d pictures)' % nimg)
pp = os.path.join(os.environ['KINSEAM_DIR'], 'shapetex-test.pdf')
res = kmcp.text('canvas_file', action='export_vector', format='pdf', path=pp)
need(os.path.exists(pp) and os.path.getsize(pp) > 1000, 'Charcoal Shape exports to PDF (%s)' % res[:120])

recipe('Test Loop Recipe', 'fill = loop\nlayer = ribbon\nL1.width = 4\n'); fresh()
draw(square)
im = img()
need(at(im, 0.5, 0.5) and spread(im) < 4, "a recipe's fill = loop fills flat with the toolbar Fill Off (spread %.1f)" % spread(im))
def fillctl():
    for c in json.loads(kmcp.text('list_controls', brush='Brush Lab')):
        if c['key'] == 'Brush Lab/Fill': return c
fc = fillctl()
need(fc['value'] == 'Loop' and fc.get('enabled') is False, "the toolbar's Fill shows the recipe's own Fill, locked (%s)" % fc)
recipe('Test Tap Recipe', 'fill = tap\nlayer = ribbon\n'); fresh()
fc = fillctl()
need(fc['value'] == 'Tap' and fc.get('enabled') is False, "it follows the recipe: Tap (%s)" % fc)

n1 = strokes()
draw([[0.1, 0.1]], 100)
need(strokes() == n1 and not at(img(), 0.1, 0.1), "a recipe's fill = tap in open space adds nothing")

recipe('Test Grain Pulse', 'layer = ribbon\nL1.width = 40\nL1.texture = paper.png\nwire = L1.opacity <- Bass, straight, 0.2 .. 1, live, decay 100\n'); fresh()
draw([[0.1, 0.5], [0.9, 0.5]])
time.sleep(3)
need(at(img(), 0.5, 0.5), 'a textured layer with a Live wire keeps drawing')

setc('Recipe', 'Solid Shape'); time.sleep(0.3)
fc = fillctl()
need(fc['value'] == 'Off' and fc.get('enabled', True) is True, "a recipe without its own Fill gives the toolbar's back (%s)" % fc)

# Move X / Move Y: a layer drawn away from the stroke, and swaying with a Live wire
recipe('Test Move', 'layer = ribbon\nL1.width = 10\nL1.movey = 64\n'); fresh()
draw([[0.2, 0.5], [0.8, 0.5]])
im = img()
need(not at(im, 0.5, 0.5) and any(at(im, 0.5, y / 100) for y in range(52, 71)), 'Move Y draws the layer below the stroke')
recipe('Test Sway', 'layer = ribbon\nL1.width = 10\nL1.movex = 60\nwire = L1.movex <- Wave 1 beat, straight, -1 .. 1, live\n'); fresh()
draw([[0.3, 0.5], [0.7, 0.5]])
xs = set()
for k in range(8):
    b = box(inks(img())); xs.add(b[0] if b else None); time.sleep(0.13)
need(len(xs) >= 3, 'a Live wire on Move X sways the layer (%d positions)' % len(xs))

# review minors: the outline's colour matches the fill's, follows along, and a missing grain keeps the smooth gradient
def px(im, fx, fy):
    w, h = im.size
    return im.getpixel((int(fx * w), int(fy * h)))
recipe('Test Edge Random', 'layer = shape\nL1.style = both\nL1.width = 8\nL1.colour = random\n'); fresh()
kmcp.text('set_colors', color='#FF2020', second_color='#2020FF', background='#000000')
draw(square)
im = img(); e, c = px(im, 0.5, 0.3), px(im, 0.5, 0.5)
need(max(abs(e[i] - c[i]) for i in range(3)) <= 24, 'a random-colour shape: the outline is the fill colour (%s vs %s)' % (e, c))
recipe('Test Edge Along', 'layer = shape\nL1.style = outline\nL1.width = 8\nL1.colour = along\n'); fresh()
draw(square)
im = img(); a0, a1 = px(im, 0.3, 0.32), px(im, 0.7, 0.68)
need(a0[0] - a0[2] > 60 and a1[2] - a1[0] > 60, 'an outline with colour along runs from first to second colour (%s .. %s)' % (a0, a1))
recipe('Test Lost Grain', 'layer = ribbon\nL1.width = 30\nL1.colour = along\nL1.texture = no-such-grain.png\n'); fresh()
draw([[0.1, 0.5], [0.9, 0.5]])
im = img(); W, H = im.size
cols = set(im.getpixel((x, H // 2)) for x in range(int(0.15 * W), int(0.85 * W)))
need(len(cols) > 30, 'a missing grain draws the smooth gradient, not Steps bands (%d colours)' % len(cols))
kmcp.text('set_colors', color='#F07AAE', second_color='#40C0FF', background='#000000')

# Grain X / Grain Y: the texture slides inside the layer, the layer stays put
def band(im):
    W, H = im.size
    return im.crop((int(0.3 * W), int(0.42 * H), int(0.7 * W), int(0.58 * H)))
def differ(a, b):
    pa, pb = list(a.getdata()), list(b.getdata())
    return sum(1 for i in range(len(pa)) if max(abs(pa[i][k] - pb[i][k]) for k in range(3)) > 30) / float(len(pa))
recipe('Test Grain Still', 'layer = ribbon\nL1.width = 60\nL1.texture = canvas.png\n'); fresh()
draw([[0.2, 0.5], [0.8, 0.5]])
im0 = img(); b0 = box(inks(im0))
recipe('Test Grain Slide', 'layer = ribbon\nL1.width = 60\nL1.texture = canvas.png\nL1.grainx = 37\nL1.grainy = 11\n'); fresh()
draw([[0.2, 0.5], [0.8, 0.5]])
im1 = img(); b1 = box(inks(im1))
need(b0 and b1 and max(abs(b0[k] - b1[k]) for k in range(4)) <= 4, 'Grain X/Y leave the layer where it is (%s vs %s)' % (b0, b1))
d = differ(band(im0), band(im1))
need(d > 0.05, 'Grain X/Y slide the texture inside it (%.0f%% of pixels changed)' % (d * 100))
recipe('Test Grain Drift', 'layer = ribbon\nL1.width = 60\nL1.texture = canvas.png\nL1.grainx = 120\nwire = L1.grainx <- Wave 1 beat, straight, 0 .. 1, live\n'); fresh()
draw([[0.2, 0.5], [0.8, 0.5]])
shots = []
for k in range(6):
    shots.append(img()); time.sleep(0.11)
bs = set(box(inks(s)) for s in shots)
moved = max(differ(band(shots[0]), band(s)) for s in shots[1:])
need(moved > 0.05, 'a Live wire on Grain X makes the grain drift (%.0f%%)' % (moved * 100))
need(max(abs(a[k] - b[k]) for a in bs for b in bs for k in range(4)) <= 4, 'the drifting layer itself stays put (%s)' % bs)

# Kick random: a new random amount on each kick, held between kicks
recipe('Test Kick Random', 'layer = ribbon\nL1.width = 40\nL1.colour = tint\nL1.tint = 100\nwire = L1.tint <- Kick random, straight, 0 .. 1, live\n'); fresh()
draw([[0.2, 0.5], [0.8, 0.5]])
cols = []
for k in range(40):
    cols.append(px(img(), 0.5, 0.5)); time.sleep(0.08)
held = sum(1 for k in range(1, len(cols)) if cols[k] == cols[k - 1])
need(len(set(cols)) >= 3, 'Kick random rolls new colours on the kicks (%d colours)' % len(set(cols)))
need(held >= 15, 'and holds each one until the next kick (%d of %d samples unchanged)' % (held, len(cols) - 1))
recipe('Test Kick Ink', 'layer = dots\nL1.size = 24\nL1.spacing = 30\nL1.colour = tint\nL1.tint = 100\nwire = L1.tint <- Kick random, straight, 0 .. 1\n'); fresh()
draw([[0.1, 0.5], [0.9, 0.5]], 2000)
time.sleep(0.5)
a = img(); W, H = a.size
row = set(a.getpixel((x, H // 2)) for x in range(int(0.12 * W), int(0.88 * W), 2) if ink(a.getpixel((x, H // 2))))
time.sleep(1.5)
b = img()
need(len(row) >= 3, 'Ink: every mark keeps its own roll (%d colours)' % len(row))
need(differ(band(a), band(b)) < 0.02, 'Ink: the colours stay once drawn')

# affects see what Brush Lab makes as the pen lifts: Mirror reflects a fill and a sketch
def half(im, x0, x1):
    W, H = im.size
    return sum(1 for y in range(0, H, 2) for x in range(int(x0 * W), int(x1 * W), 2) if ink(im.getpixel((x, y))))
left = [[0.1, 0.3], [0.3, 0.3], [0.3, 0.6], [0.1, 0.6], [0.1, 0.3]]
kmcp.text('set_affect', name='Mirror', on=True)
for nm, txt, fl in [('Test Mirror Loop', 'fill = loop\nlayer = ribbon\nL1.width = 4\n', 'Off'),
                    ('Test Mirror Sketch', 'layer = shape\nL1.style = sketch\nL1.width = 4\n', 'Off'),
                    ('Test Mirror Toolbar', 'layer = ribbon\nL1.width = 4\n', 'Loop')]:
    recipe(nm, txt); setc('Fill', fl); fresh()
    draw(left)
    im = img(); l, r = half(im, 0, 0.5), half(im, 0.5, 1)
    need(l > 500 and r > 0.8 * l, '%s: Mirror reflects the fill made as the pen lifts (left %d, right %d)' % (nm, l, r))
    setc('Fill', 'Off')
kmcp.text('set_affect', name='Mirror', on=False)

for n in ['Test Mirror Loop', 'Test Mirror Sketch', 'Test Mirror Toolbar', 'Test Grain Still', 'Test Grain Slide', 'Test Grain Drift', 'Test Kick Random', 'Test Kick Ink', 'Test Edge Random', 'Test Edge Along', 'Test Lost Grain', 'Test Move', 'Test Sway', 'Test Outline', 'Test Sketch', 'Test Loop Recipe', 'Test Tap Recipe', 'Test Grain Pulse']:
    kmcp.text('brush_lab', action='delete', name=n)
log = open(os.path.join(os.environ['KINSEAM_DIR'], 'shapetex-run.log')).read()
need('Exception' not in log, 'no exceptions in the log')
print('SHAPE TEXTURE TESTS OK' if fails == 0 else 'SHAPE TEXTURE TESTS FAILED (%d)' % fails)
sys.exit(1 if fails else 0)
PYEOF
code=$?
pkill -f -- "-Dkinseam.shapeTexRun=true"
for i in $(seq 30); do pgrep -f -- "-Dkinseam.shapeTexRun=true" >/dev/null || break; sleep 1; done
exit $code
