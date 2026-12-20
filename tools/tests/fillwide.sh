#!/bin/bash
# The wide fill recipes through MCP: Straw, Shoal, Crepe, Wet Ink and Broad Fill each draw; Straw's
# marks take many colours from your two; Shoal spreads wider as the stroke goes on; Wet Ink stays
# still once drawn; a recipe naming a missing palette draws in your two colours.
# Run from the repo root after ./build.sh and ./build-module.sh modules-2.0/brushLab <run>/modules:
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python with Pillow> DISPLAY=:99 tools/tests/fillwide.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.fillRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dalchemy.audioDemo=true -Dkinseam.fillRun=true -jar Kinseam.jar > fill-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
KINSEAM_DIR="$KINSEAM_DIR" timeout 300 "$PY" - <<'PYEOF'
import sys, os, re, json, time, base64, io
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
ink = lambda p: max(p) > 40
def inks(im, x0, x1):
    w, h = im.size
    return [(x, y) for y in range(0, h, 2) for x in range(int(x0 * w), int(x1 * w), 2) if ink(im.getpixel((x, y)))]
def strokes(): return json.loads(kmcp.text('performance'))['strokes']
def svg_colours():
    p = os.path.join(os.environ['KINSEAM_DIR'], 'fill-test.svg')
    kmcp.text('canvas_file', action='export_vector', format='svg', path=p)
    return set(tuple(int(v) for v in m) for m in re.findall(r'fill:rgb\((\d+),(\d+),(\d+)\)', open(p).read()))
P, B = (240, 122, 174), (64, 192, 255)
def between(c):
    # on the line from P to B (within rounding)
    t = [(c[i] - P[i]) / float(B[i] - P[i]) for i in range(3)]
    return max(t) - min(t) < 0.03 and -0.02 <= t[0] <= 1.02
line = [[0.1, 0.5], [0.3, 0.45], [0.5, 0.55], [0.7, 0.45], [0.9, 0.5]]

kmcp.text('select_brush', name='Brush Lab')
kmcp.text('set_colors', color='#F07AAE', second_color='#40C0FF', background='#000000')
kmcp.text('set_control', key='Brush Lab/Size', value=100)
ctl = kmcp.text('list_controls', brush='Brush Lab')
for name in ['Straw', 'Shoal', 'Crepe', 'Wet Ink', 'Broad Fill']:
    need(name in ctl, name + ' is in the Recipe list')
    kmcp.text('clear_canvas'); time.sleep(0.3)
    kmcp.text('set_control', key='Brush Lab/Recipe', value=name)
    n0 = strokes()
    kmcp.text('draw_stroke', points=line, duration_ms=500); time.sleep(0.7)
    im = img()
    c = len(inks(im, 0, 1))
    need(strokes() > n0 and c > 400, name + ' draws a wide stroke (%d ink px)' % c)
    if name == 'Straw':
        cs = svg_colours() - {(0, 0, 0)}
        mid = [x for x in cs if x not in (P, B)]
        need(len(mid) >= 3 and all(between(x) for x in cs), 'Straw marks take many colours between yours: %s' % sorted(cs))
    if name == 'Shoal':
        kmcp.text('clear_canvas'); time.sleep(0.3)
        kmcp.text('draw_stroke', points=[[0.08, 0.5], [0.92, 0.5]], duration_ms=500); time.sleep(0.7)
        im = img()
        def spread(pts):
            ys = [y for _, y in pts]
            return (max(ys) - min(ys)) if ys else 0
        a, b = spread(inks(im, 0.08, 0.25)), spread(inks(im, 0.75, 0.92))
        need(b > a * 1.8, 'Shoal spreads wider as the stroke goes on (%d px at the start, %d at the end)' % (a, b))
    if name == 'Wet Ink':
        time.sleep(0.3)
        d = ImageChops.difference(im, img()).getbbox()
        need(d is None, 'Wet Ink stays still once drawn')

recipe = 'name = Missing Palette\nlayer = stamps\nL1.shape = circle\nL1.colour = along\nL1.gradient = NoSuchPalette\nL1.size = 20\nL1.spacing = 6\n'
need('Missing Palette' in kmcp.text('brush_lab', action='save', name='Missing Palette', text=recipe), 'save a recipe naming a missing palette')
kmcp.text('brush_lab', action='use', name='Missing Palette')
kmcp.text('clear_canvas'); time.sleep(0.3)
kmcp.text('draw_stroke', points=line, duration_ms=400); time.sleep(0.6)
cs = svg_colours() - {(0, 0, 0)}
need(len(cs) >= 3 and all(between(x) for x in cs), 'a missing palette falls back to your two colours: %s' % sorted(cs))
kmcp.text('brush_lab', action='delete', name='Missing Palette')
print('FILL WIDE TESTS OK' if fails == 0 else 'FILL WIDE TESTS FAILED (%d)' % fails)
sys.exit(1 if fails else 0)
PYEOF
code=$?
pkill -f -- "-Dkinseam.fillRun=true"
for i in $(seq 30); do pgrep -f -- "-Dkinseam.fillRun=true" >/dev/null || break; sleep 1; done
exit $code
