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
def img(width=None):
    r = kmcp.call('screenshot', format='png', max_width=width or W)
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
recipe('Shade Thin', 'layer = ribbon\nL1.width = 10\nL1.shading = metal\nL1.depth = 50\n')
recipe('Shade Oil', 'layer = ribbon\nL1.width = 60\nL1.shading = oil\nL1.depth = 60\n')
recipe('Shade Oil Up', 'layer = ribbon\nL1.width = 60\nL1.shading = oil\nL1.depth = 60\n')
recipe('Shade Mid', 'layer = ribbon\nL1.width = 40\nL1.shading = metal\nL1.depth = 30\n')
recipe('Shade Wide', 'layer = ribbon\nL1.width = 100\nL1.shading = metal\nL1.depth = 30\n')
LINE = [[0.1, 0.5], [0.9, 0.5]]

# the three examples: they draw, they're wired to the music (or flow), and they export as vector paths
for name, wired in (('Chrome Ribbon', 'Bass'), ('Glass Ink', None), ('Pulse Lines', 'Kick'), ('Oil Ribbon', 'Bass')):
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
    kmcp.text('clear_canvas'); time.sleep(0.3)
    use('Shade Oil'); stroke(LINE); time.sleep(1.5)
    need(spread(column(img(), 0.5, 0.4, 0.6)) < 12, 'and an Oil slick ribbon draws Flat (%d)' % spread(column(img(), 0.5, 0.4, 0.6)))
    need(perf().get('shading') == 'none', 'and nothing is shaded: %s' % perf().get('shading'))
    for n in ('Shade Metal', 'Shade Flat', 'Shade Glass', 'Shade Travel', 'Shade Small', 'Shade Thin', 'Shade Mid', 'Shade Wide', 'Shade Oil', 'Shade Oil Up'):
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

# the bevel is the same on every stroke: a thin and a wide ribbon, lit from above, are as bright a few
# pixels inside their top edge; across the thin one no sudden step (a crease where the nearest edge flips)
def inside_edge(im, fy0, fy1, depth_px):
    w, h = im.size
    vals = []
    for fx in (0.4, 0.45, 0.5, 0.55, 0.6):
        x = int(fx * w)
        col = [sum(im.getpixel((x, y))) / 3 for y in range(int(fy0 * h), int(fy1 * h))]
        top = next((i for i, v in enumerate(col) if v > 45), None)
        if top is not None and top + depth_px < len(col):
            vals.append(col[top + depth_px])
    return sum(vals) / len(vals) if vals else 0
def across(im, fy0, fy1):
    w, h = im.size
    col = [sum(im.getpixel((w // 2, y))) / 3 for y in range(int(fy0 * h), int(fy1 * h))]
    idx = [i for i, v in enumerate(col) if v > 45]
    return col[idx[0] + 1: idx[-1]] if len(idx) > 4 else []
def peak(im, fy0, fy1):
    w, h = im.size
    return max(sum(im.getpixel((int(fx * w), y))) / 3 for fx in (0.4, 0.5, 0.6) for y in range(int(fy0 * h), int(fy1 * h)))
kmcp.text('effects', settings={'Light': 270}); time.sleep(0.3)
for scale in (1, 0.5):
    kmcp.text('performance', render_scale=scale)
    kmcp.text('clear_canvas'); time.sleep(0.3)
    use('Shade Mid'); stroke([[0.1, 0.25], [0.9, 0.25]]); time.sleep(0.8)
    use('Shade Wide'); stroke([[0.1, 0.55], [0.9, 0.55]]); time.sleep(0.8)
    use('Shade Thin'); stroke([[0.1, 0.85], [0.9, 0.85]]); time.sleep(2)
    big = img(4000)
    mid = inside_edge(big, 0.18, 0.32, 3)
    wide = inside_edge(big, 0.42, 0.68, 3)
    need(mid > 45 and wide > 45 and abs(mid - wide) <= 0.12 * max(mid, wide),
         'at render scale %s a 40 and a 100 px ribbon have the same rim (3 px in: %.0f vs %.0f)' % (scale, mid, wide))
    pt, pw = peak(big, 0.80, 0.90), peak(big, 0.42, 0.68)
    need(pt >= 0.88 * pw, 'and a thin ribbon is as brightly lit as a wide one (peak %.0f vs %.0f)' % (pt, pw))
    if scale == 1:
        # (with a broad highlight: a tight one is rightly a sharp line on a thin tube)
        kmcp.text('effects', settings={'Shine': 0}); time.sleep(1.5)
        a = across(img(4000), 0.80, 0.90)
        kmcp.text('effects', settings={'Shine': 60})
        steps = [abs(a[i + 1] - a[i]) for i in range(len(a) - 1)]
        need(len(a) >= 4 and max(steps) < 70, 'no crease along the thin ribbon (biggest step across it %s)' % (max(steps) if steps else '-'))
kmcp.text('performance', render_scale=1)
# Depth is the rim's width in pixels (2 + 30 x Depth): on a 100 px ribbon the slope reaches about
# 29 px in at Depth 90, and about 5 at Depth 10 (the flat top is the same brightness past it)
def rim_reach(im, fy0, fy1):
    w, h = im.size
    col = [sum(im.getpixel((w // 2, y))) / 3 for y in range(int(fy0 * h), int(fy1 * h))]
    idx = [i for i, v in enumerate(col) if v > 45]
    if len(idx) < 10:
        return 0, 0
    top, bot = idx[0], idx[-1]
    mid = (top + bot) // 2
    centre = col[mid]
    # from the middle up to the first row that isn't the flat top: the rim ends there
    i = mid
    while i > top and abs(col[i - 1] - centre) <= 4:
        i -= 1
    return i - top, bot - top + 1
kmcp.text('effects', settings={'Shine': 0}); time.sleep(0.3)
reach = {}
for dep in (10, 90):
    recipe('Shade Rim', 'layer = ribbon\nL1.width = 100\nL1.shading = metal\nL1.depth = %d\n' % dep)
    kmcp.text('clear_canvas'); time.sleep(0.3)
    use('Shade Rim'); stroke([[0.1, 0.5], [0.9, 0.5]]); time.sleep(2)
    reach[dep] = rim_reach(img(4000), 0.3, 0.7)
# (the screenshot is the card's frame at canvas pixels; a rim 29 px wide reaches 29 px in)
need(reach[90][0] >= 3 * max(1, reach[10][0]) and 20 <= reach[90][0] <= 38,
     'Depth sets the rim width: %d px at Depth 10, %d at Depth 90 (expected about 29)' % (reach[10][0], reach[90][0]))
kmcp.text('brush_lab', action='delete', name='Shade Rim')
kmcp.text('effects', settings={'Light': 315, 'Shine': 60}); time.sleep(0.5)

# Oil slick: several hues across one blue ribbon, drifting with Film Swirl, shifted by Film; across a
# Metal ribbon both stay lit and the crossing is no darker than either
import colorsys
def band(im, fy, half=18):
    w, h = im.size
    y0 = int(fy * h)
    return im.crop((int(0.3 * w), y0 - half, int(0.7 * w), y0 + half))
def hues(im):
    seen = set()
    for r, g, b in im.getdata():
        hh, ss, vv = colorsys.rgb_to_hsv(r / 255.0, g / 255.0, b / 255.0)
        if ss > 0.25 and vv > 0.2:
            seen.add(int(hh * 6) % 6)
    return seen
def mean(im):
    return sum(ImageStat.Stat(im).mean) / 3
kmcp.text('effects', settings={'Film': 40, 'Film Swirl': 0}); time.sleep(0.3)
kmcp.text('clear_canvas'); time.sleep(0.3)
use('Shade Flat'); stroke(LINE); time.sleep(1.5)
flat_h = hues(band(img(4000), 0.5))
kmcp.text('clear_canvas'); time.sleep(0.3)
use('Shade Oil'); stroke(LINE); time.sleep(2)
o1 = band(img(4000), 0.5)
need(len(flat_h) <= 1 and len(hues(o1)) >= 3, 'an Oil slick ribbon shows the film\'s colours (%d hues; Flat %d)' % (len(hues(o1)), len(flat_h)))
kmcp.text('effects', settings={'Film': 100}); time.sleep(1.5)
o2 = band(img(4000), 0.5)
d = sum(ImageStat.Stat(ImageChops.difference(o1, o2)).mean)
need(d > 6, 'Film shifts its colours (change %.1f)' % d)
kmcp.text('effects', settings={'Film': 40, 'Film Swirl': 100}); time.sleep(1.5)
a1 = band(img(4000), 0.5); time.sleep(1)
a2 = band(img(4000), 0.5)
d = sum(ImageStat.Stat(ImageChops.difference(a1, a2)).mean)
need(d > 3, 'Film Swirl moves the bands (change %.1f in 1 s)' % d)
kmcp.text('effects', settings={'Film Swirl': 0}); time.sleep(0.3)
kmcp.text('clear_canvas'); time.sleep(0.3)
use('Shade Metal'); stroke(LINE); time.sleep(0.8)
use('Shade Oil Up'); stroke([[0.5, 0.15], [0.5, 0.85]]); time.sleep(2)
im = img(4000)
w, h = im.size
metal_only = mean(im.crop((int(0.25 * w), int(0.5 * h) - 10, int(0.35 * w), int(0.5 * h) + 10)))
oil_only = mean(im.crop((int(0.5 * w) - 10, int(0.25 * h), int(0.5 * w) + 10, int(0.35 * h))))
cross = mean(im.crop((int(0.5 * w) - 10, int(0.5 * h) - 10, int(0.5 * w) + 10, int(0.5 * h) + 10)))
need(metal_only > 40 and oil_only > 40 and cross >= 0.8 * min(metal_only, oil_only),
     'Oil slick across Metal: both lit, the crossing no darker (metal %.0f, oil %.0f, crossing %.0f)' % (metal_only, oil_only, cross))
kmcp.text('effects', settings={'Film': 40, 'Film Swirl': 50}); time.sleep(0.3)

# smooth edges: along the top edge of a slanted ribbon over the background, the first pixel each
# column meets is partly covered (antialiased), not a hard step, for Glass as for a Flat ribbon
def soft_edge(im, fx0, fx1, fy0, fy1):
    w, h = im.size
    cols = soft = 0
    for x in range(int(fx0 * w), int(fx1 * w)):
        col = [sum(im.getpixel((x, y))) / 3 for y in range(int(fy0 * h), int(fy1 * h))]
        bg = col[0]
        i = next((k for k in range(len(col) - 4) if col[k] > bg + 8), None)
        if i is None:
            continue
        cols += 1
        inner = max(col[i + 1: i + 4])
        if col[i] - bg < 0.75 * (inner - bg):
            soft += 1
    return soft / float(cols) if cols else 0
SLANT = [[0.1, 0.3], [0.45, 0.42]]
kmcp.text('set_colors', color='#FFFFFF')
for name in ('Shade Flat', 'Shade Glass'):
    kmcp.text('clear_canvas'); time.sleep(0.3)
    use(name); stroke(SLANT); time.sleep(2)
    f = soft_edge(img(4000), 0.15, 0.4, 0.2, 0.4)
    need(f >= 0.45, '%s: a smooth edge (%.0f%% of columns antialiased)' % (name, 100 * f))
kmcp.text('set_colors', color='#3070D0')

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
for n in ('Shade Metal', 'Shade Flat', 'Shade Glass', 'Shade Travel', 'Shade Small', 'Shade Thin', 'Shade Mid', 'Shade Wide', 'Shade Oil', 'Shade Oil Up'):
    kmcp.text('brush_lab', action='delete', name=n)
print('SHADE TESTS OK' if fails == 0 else 'SHADE TESTS FAILED %d' % fails)
sys.exit(1 if fails else 0)
PYEOF
rc=$?
pkill -f -- "-Dkinseam.shadeRun=true"
exit $rc
