#!/bin/bash
# Puppets through MCP: strokes land under the pen on a turned part and travel with it, undo, what the audience
# sees, one layer alone, and the puppet and its strokes back from a canvas, a living SVG and a puppet file.
# Runs on the processor, then on the graphics card with the new engine.
# Run from the repo root after ./build.sh:
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/puppet.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
fail=0
for gpu in false true; do
echo "-- graphics card: $gpu"
pkill -f -- "-Dkinseam.puppetRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
OUT=$(mktemp -d)
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dkinseam.puppetRun=true -Dkinseam.puppetsDir="$OUT" -Dkinseam.gpu=$gpu -Dkinseam.newEngine=$gpu -jar Kinseam.jar > puppet-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 1
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
OUT="$OUT" KINSEAM_DIR="$KINSEAM_DIR" timeout 100 "$PY" - <<'PYEOF' || fail=1
import sys, json, time, os, base64, io
sys.path.insert(0, 'tools/tests'); import kmcp
from PIL import Image
OUT = os.environ['OUT']
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
T = kmcp.text
def P(**a):
    r = T('puppet', **a)
    return json.loads(r) if r.startswith('{') else r
def pic(view='canvas'):
    for c in kmcp.call('screenshot', view=view, format='png')['content']:
        if c.get('type') == 'image':
            return Image.open(io.BytesIO(base64.b64decode(c['data']))).convert('L').point(lambda v: 255 if v < 128 else 0)
def ink(m): return m.histogram()[255]
def pose(v):
    for s in ('Kick', 'Bass', 'Snare', 'Wave 1 bar', 'Wave 4 bars'): P(action='play', name=s, value=v)
    time.sleep(.6)
def parts(): return {p['name']: p for p in P()['parts']}
def near(a, b, d=9): return a is not None and max(abs(p - q) for p, q in zip(a, b)) < d
def draw(*pts): T('draw_stroke', points=[list(p) for p in pts], duration_ms=200); time.sleep(.3)
W = 'Left upper wing'

T('clear_canvas'); P(action='clear'); P(action='sample', name='Moth'); P(action='hide_layers', on=True)
T('select_brush', name='Shapes'); T('set_pen', line_width=6, style='stroke'); T('set_colors', color='#000000')
pose(.9)
w, h = pic().size
draw((.30, .35), (.38, .45))
at = (.30 * w, .35 * h, .38 * w, .45 * h)
need(parts()[W]['shapes_on_it'] == 1 and abs(parts()[W]['turn']) > 5, 'a stroke on a turned wing is on that wing')
need(near(pic().getbbox(), at), 'and lies under the pen')
def moved(x, y, m0, m1):
    a, b, c, d, e, f = m0; D = a * d - b * c; x -= e; y -= f; u, v = (d * x - c * y) / D, (a * y - b * x) / D
    a, b, c, d, e, f = m1; return a * u + c * v + e, b * u + d * v + f
m0 = parts()[W]['matrix']; pose(-.9); m1 = parts()[W]['matrix']
p, q = moved(at[0], at[1], m0, m1), moved(at[2], at[3], m0, m1)
to = (min(p[0], q[0]), min(p[1], q[1]), max(p[0], q[0]), max(p[1], q[1]))
need(near(pic().getbbox(), to) and not near(to, at, 15), 'the wing turns: the stroke goes with it')
need(near(pic('output').getbbox(), to), 'and so the audience sees it')
T('undo'); need(pic().getbbox() is None, 'undo'); T('redo'); time.sleep(.3); need(near(pic().getbbox(), to), 'redo: in its place')
n = ink(pic('output')); P(action='audience', node='Body', on=True); time.sleep(.3)
need(ink(pic('output')) > n * 2, 'the audience sees a part when asked to'); P(action='audience', node='Body', on=False)
P(action='set', node=W, setting='ink', value=300); time.sleep(.3); need(ink(pic()) > n * 1.8, 'Stroke size'); P(action='set', node=W, setting='ink', value=100)
P(action='set', node=W, setting='show', value=0); time.sleep(.3); need(pic().getbbox() is None, 'Strokes show at 0'); P(action='set', node=W, setting='show', value=100)

box = (0, 0, w, int(h * .65))
P(action='paint_on', node=W); time.sleep(.3); a = pic(); pose(.9); b = pic()
from PIL import ImageChops
need(ink(a.crop((0, 0, int(w * .7), int(h * .92)))) > n and ink(ImageChops.difference(a.crop(box), b.crop(box))) < 50, 'one layer alone lies still while the puppet moves')
P(action='paint_on')

T('brush_lab', action='use', name='Neon Lines'); draw((.5, .4), (.5, .6)); draw((.05, .1), (.2, .1)); time.sleep(.4)
was = pic(); on = {k: v['shapes_on_it'] for k, v in parts().items()}; nodes = P(action='nodes')
need(on['Body'] > 0 and on[W] == 1, 'the body has its own strokes')
f = lambda n: os.path.join(OUT, n)
T('canvas_file', action='save', path=f('a.kcanvas')); T('canvas_file', action='export_vector', path=f('a.svg')); P(action='save', path=f('p.svg'))
def back(what):
    time.sleep(.6); now = pic()
    need({k: v['shapes_on_it'] for k, v in parts().items()} == on and P(action='nodes') == nodes, what + ': the puppet, and its strokes on their parts')
    need(ink(ImageChops.difference(now, was)) < ink(was) * .25, what + ': the same picture')
for what, how in (('canvas file', dict(action='open', path=f('a.kcanvas'))), ('living SVG', dict(action='open_living', path=f('a.svg'), way='finished')), ('living SVG, drawn again', dict(action='open_living', path=f('a.svg'), way='redraw'))):
    P(action='clear'); T('clear_canvas'); T('canvas_file', **how); time.sleep(3 if 'again' in what else .3); back(what)
P(action='clear'); T('clear_canvas'); P(action='open', path=f('p.svg')); need(P(action='nodes') == nodes, 'puppet file')
import urllib.parse
open(f('two.svg'), 'w').write('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 400 300"><rect id="Trunk" x="100" y="100" width="200" height="150"/><circle id="Knob" cx="200" cy="90" r="30"/></svg>')
P(action='clear'); P(action='import', path=f('two.svg')); need(set(parts()) == {'Trunk', 'Knob'} and parts()['Knob']['parent'] == 'Trunk', 'a file of my own: a part for each piece')
P(action='draw_part', points=[[.1, .1], [.2, .1], [.2, .2], [.1, .2], [.1, .1]], name='Mine'); need('Mine' in parts(), 'a part drawn')
P(action='pivot', node='Mine', x=.1, y=.1); need(near(parts()['Mine']['pivot'], (.1 * w, .1 * h), 2), 'its pivot chosen')
P(action='clear'); T('clear_canvas')
sys.exit(1 if fails else 0)
PYEOF
grep -a "^java.*Exception\|^Exception" "$KINSEAM_DIR/puppet-run.log" && { echo "FAIL errors in the log"; fail=1; }
pkill -f -- "-Dkinseam.puppetRun=true"; sleep 1
done
[ $fail = 0 ] && echo "PUPPET TESTS OK"
exit $fail
