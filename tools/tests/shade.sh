#!/bin/bash
# Stroke shading through MCP and the Brush Lab module: a Metal ribbon gets a lit bevel on the
# graphics card and keeps it at rest, after undo / redo and at half render scale (the highlight
# stays inside the stroke); Glass shows what is under it, tinted, and Bend moves it; a Travel
# pulse runs along its stroke; the Stroke light settings change the picture; 300 Metal strokes
# cost the card less than three times one. With the processor (no GPU=1) the same recipe draws
# Flat, and nothing is shaded.
# Run from the repo root after ./build.sh and ./build-module.sh modules-2.0/brushLab <run>/modules:
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python with Pillow> DISPLAY=:99 [GPU=1] tools/tests/shade.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.shadeRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
EXTRA=""
[ "${GPU:-0}" = 1 ] && EXTRA="-Dkinseam.gpu=true"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dalchemy.audioDemo=true -Dkinseam.shadeRun=true $EXTRA -jar Kinseam.jar > shade-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
KINSEAM_DIR="$KINSEAM_DIR" GPU="${GPU:-0}" timeout 600 "$PY" - <<'PYEOF'
import sys, os, json, time, base64, io
sys.path.insert(0, 'tools/tests'); import kmcp
from PIL import Image, ImageChops, ImageStat
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
W = 640
def img():
    r = kmcp.call('screenshot', format='png', max_width=W)
    return Image.open(io.BytesIO(base64.b64decode([c for c in r['content'] if c['type'] == 'image'][0]['data']))).convert('RGB')
def perf():
    return json.loads(kmcp.text('performance'))
def column(im, fx, y0, y1):
    # brightness down a column, between two heights (fractions)
    w, h = im.size
    x = int(fx * w)
    return [sum(im.getpixel((x, y))) / 3 for y in range(int(y0 * h), int(y1 * h))]
def spread(vals, bg=30):
    # the brightness range inside the stroke, a fifth in from each edge (the smoothed edges don't count)
    idx = [i for i, v in enumerate(vals) if v > bg]
    if len(idx) < 6:
        return 0
    cut = max(1, (idx[-1] - idx[0]) // 5)
    inside = [v for v in vals[idx[0] + cut: idx[-1] - cut + 1]]
    return (max(inside) - min(inside)) if inside else 0
def recipe(name, text):
    kmcp.text('brush_lab', action='save', name=name, text='name = ' + name + '\n' + text)
def use(name):
    kmcp.text('set_control', key='Brush Lab/Recipe', value=name)
def stroke(pts, ms=400):
    kmcp.text('draw_stroke', points=pts, duration_ms=ms)

gpu = os.environ.get('GPU') == '1'
if gpu:
    time.sleep(2)
    g = perf().get('gpu', '')
    if 'not available' in g or 'processor' in g.split(' - ')[0].lower():
        print('GPU: skipped (no card): ' + g)
        print('SHADE TESTS OK')
        sys.exit(0)
    print('GPU: ' + g)

kmcp.text('effects', on=False, settings={'Light': 315, 'Light Moves': 0, 'Shine': 60, 'Bend': 40, 'Ripple': 0,
                                         'Travel Speed': 100, 'Travel Width': 15})
kmcp.text('select_brush', name='Brush Lab')
kmcp.text('set_colors', color='#3070D0', alpha=255, background='#101010', blend='normal')
recipe('Shade Metal', 'layer = ribbon\nL1.width = 40\nL1.shading = metal\nL1.depth = 60\n')
recipe('Shade Flat', 'layer = ribbon\nL1.width = 40\n')
recipe('Shade Glass', 'layer = ribbon\nL1.width = 60\nL1.shading = glass\nL1.depth = 70\n')
recipe('Shade Travel', 'layer = ribbon\nL1.width = 24\nL1.travel = 100\n')
recipe('Shade Small', 'layer = ribbon\nL1.width = 6\nL1.shading = metal\n')
LINE = [[0.1, 0.5], [0.9, 0.5]]

# the three examples: they draw, they're wired to the music (or flow), and they export as vector paths
for name, wired in (('Chrome Ribbon', 'Bass'), ('Glass Ink', None), ('Pulse Lines', 'Kick')):
    kmcp.text('clear_canvas'); time.sleep(0.3)
    use(name); stroke([[0.2, 0.3], [0.5, 0.6], [0.8, 0.4]], 500); time.sleep(1)
    n = perf()['strokes']
    need(n >= 1, '%s draws (%d strokes)' % (name, n))
    text = kmcp.text('brush_lab', action='get', name=name)
    need(wired is None and 'flow.source = fluid' in text or wired is not None and ('<- ' + wired) in text, '%s is wired: %s' % (name, wired or 'flows'))
    svgp = os.path.join(os.environ['KINSEAM_DIR'], 'shade-test.svg')
    kmcp.text('canvas_file', action='export_vector', format='svg', path=svgp)
    svg = open(svgp).read()
    need('<path' in svg and '<image' not in svg, '%s exports as vector paths' % name)

kmcp.text('clear_canvas'); time.sleep(0.3)
use('Shade Flat'); stroke(LINE); time.sleep(1.5)
flat = spread(column(img(), 0.5, 0.4, 0.6))
kmcp.text('clear_canvas'); time.sleep(0.3)
use('Shade Metal'); stroke(LINE); time.sleep(1.5)
metal = spread(column(img(), 0.5, 0.4, 0.6))
need(flat < 12, 'a Flat ribbon is one colour across (%d)' % flat)
if not gpu:
    need(metal < 12, 'with the processor a Metal ribbon draws Flat (%d)' % metal)
    need(perf().get('shading') == 'none', 'and nothing is shaded: %s' % perf().get('shading'))
    for n in ('Shade Metal', 'Shade Flat', 'Shade Glass', 'Shade Travel', 'Shade Small'):
        kmcp.text('brush_lab', action='delete', name=n)
    print('SHADE TESTS OK' if fails == 0 else 'SHADE TESTS FAILED %d' % fails)
    sys.exit(1 if fails else 0)

need(metal > 20, 'Metal: a lit bevel across the ribbon (%d vs flat %d)' % (metal, flat))
p = perf()
need('shading 1 strokes' in p.get('gpu', ''), 'the card says it shades 1 stroke: ' + p.get('gpu', ''))
sh = p.get('shading')
need(isinstance(sh, dict) and sh.get('strokes') == 1 and sh.get('metal_ms', 0) > 0, 'performance times the shading: %s' % sh)
time.sleep(3)
rest = spread(column(img(), 0.5, 0.4, 0.6))
need(rest > 20, 'still lit at rest, 3 s later (%d)' % rest)
kmcp.text('undo'); time.sleep(1)
need(spread(column(img(), 0.5, 0.4, 0.6)) == 0, 'undo takes it away')
kmcp.text('redo'); time.sleep(1.5)
need(spread(column(img(), 0.5, 0.4, 0.6)) > 20, 'redo brings it back lit')
# the Stroke light moves the highlight
a = img()
kmcp.text('effects', settings={'Light': 135}); time.sleep(1.5)
b = img()
d = ImageStat.Stat(ImageChops.difference(a, b)).mean
need(sum(d) > 1.0, 'turning the Light moves the highlight (mean change %.2f)' % sum(d))
kmcp.text('effects', settings={'Light': 315}); time.sleep(0.5)

# half render scale: the bevel stays inside the stroke
kmcp.text('performance', render_scale=0.5); time.sleep(2)
im = img()
h = im.size[1]
col = column(im, 0.5, 0.3, 0.7)
need(spread(col) > 20, 'at half resolution still lit (%d)' % spread(col))
# the ribbon is 40 px of a 1000 px-high window: rows well clear of it are the background
clear = [v for i, v in enumerate(col) if abs((0.3 + i / h) - 0.5) > 0.06]
need(max(clear) < 30, 'and nothing lit outside it (brightest %d)' % max(clear))
kmcp.text('performance', render_scale=1); time.sleep(1)

# Glass: not its own colour on black, shows red under it, and Bend moves what's under it
kmcp.text('clear_canvas'); time.sleep(0.3)
use('Shade Flat'); kmcp.text('set_colors', color='#E03020')
for x in (0.3, 0.4, 0.5):
    stroke([[x, 0.1], [x, 0.9]], 300)
use('Shade Glass'); kmcp.text('set_colors', color='#FFFFFF')
stroke([[0.15, 0.15], [0.6, 0.55]], 500)
time.sleep(1.5)
im = img(); w, h = im.size
over_black = im.getpixel((int(0.2 * w), int(0.2 * h)))
need(max(over_black) < 200, 'white Glass over black is see-through, not white %s' % (over_black,))
# where the glass crosses the stripe at x 0.4 (the glass line is at y = 0.15 + (0.4 - 0.15) * 0.4 / 0.45)
gy = 0.15 + (0.4 - 0.15) * 0.4 / 0.45
over_red = im.getpixel((int(0.4 * w), int(gy * h)))
need(over_red[0] > over_red[1] + 40, 'the red stripe shows through the glass %s' % (over_red,))
kmcp.text('effects', settings={'Bend': 0}); time.sleep(1.5)
a = img()
kmcp.text('effects', settings={'Bend': 100}); time.sleep(1.5)
b = img()
box = (int(0.1 * w), int(0.1 * h), int(0.65 * w), int(0.6 * h))
big = max(hi for lo, hi in ImageChops.difference(a.crop(box), b.crop(box)).getextrema())
need(big > 40, 'Bend moves what is under the glass (biggest change %d)' % big)
kmcp.text('effects', settings={'Bend': 40})
p = perf().get('shading')
need(isinstance(p, dict) and p.get('glass_ms', 0) > 0, 'glass timed: %s' % p)

# Travel: a pulse runs along a flat stroke
kmcp.text('clear_canvas'); time.sleep(0.3)
use('Shade Travel'); kmcp.text('set_colors', color='#30C060')
stroke([[0.1, 0.5], [0.9, 0.5]], 500)
time.sleep(1.5)
a = img(); time.sleep(0.3); b = img()
row_a = [sum(a.getpixel((x, a.size[1] // 2))) for x in range(0, a.size[0], 4)]
row_b = [sum(b.getpixel((x, b.size[1] // 2))) for x in range(0, b.size[0], 4)]
need(max(row_a) - min(v for v in row_a if v > 100) > 60, 'Travel: a bright pulse on the stroke')
need(row_a.index(max(row_a)) != row_b.index(max(row_b)), 'and it moves (%d -> %d)' % (row_a.index(max(row_a)), row_b.index(max(row_b))))
p = perf().get('shading')
need(isinstance(p, dict) and p.get('travel_ms', 0) > 0, 'travel timed: %s' % p)

# 300 Metal strokes cost the card less than three times one
kmcp.text('clear_canvas'); time.sleep(0.3)
use('Shade Small'); kmcp.text('set_colors', color='#C0C0C0')
stroke([[0.1, 0.1], [0.2, 0.12]], 60)
time.sleep(4)
one = perf().get('shading', {}).get('metal_ms', 0)
for i in range(299):
    x, y = 0.05 + (i % 20) * 0.045, 0.1 + (i // 20) * 0.055
    stroke([[x, y], [x + 0.03, y + 0.01]], 10)
time.sleep(5)
p = perf().get('shading', {})
need(p.get('strokes') == 300, '300 shaded strokes: %s' % p.get('strokes'))
many = p.get('metal_ms', 0)
need(one > 0 and many < one * 3, '300 cost %.2f ms, one %.2f ms (under 3x)' % (many, one))

kmcp.text('clear_canvas')
for n in ('Shade Metal', 'Shade Flat', 'Shade Glass', 'Shade Travel', 'Shade Small'):
    kmcp.text('brush_lab', action='delete', name=n)
print('SHADE TESTS OK' if fails == 0 else 'SHADE TESTS FAILED %d' % fails)
sys.exit(1 if fails else 0)
PYEOF
rc=$?
pkill -f -- "-Dkinseam.shadeRun=true"
exit $rc
