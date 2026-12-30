#!/bin/bash
# Puppets through MCP: strokes land under the pen on a turned part and travel with it, undo, what the audience
# sees, one layer alone, clearing one layer, the order of the layers, flips and symmetry, and the puppet and its strokes back from a canvas, a living SVG and a puppet file.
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
OUT="$OUT" KINSEAM_DIR="$KINSEAM_DIR" timeout 170 "$PY" - <<'PYEOF' || fail=1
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
    rest()
def rest(most=8):
    # the parts hang on springs: wait until they have stopped swinging, not a fixed time
    end = time.time() + most; time.sleep(.5); old = None
    while time.time() < end:
        now = [v for p in P()['parts'] for v in p['matrix']]
        if old is not None and max(abs(a - b) for a, b in zip(now, old)) < .3: return
        old = now; time.sleep(.2)
def parts(): return {p['name']: p for p in P()['parts']}
def near(a, b, d=9): return a is not None and max(abs(p - q) for p, q in zip(a, b)) < d
def draw(*pts): T('draw_stroke', points=[list(p) for p in pts], duration_ms=200); time.sleep(.3)
W = 'Left upper wing'
def moth(still=True):
    P(action='sample', name='Moth')
    if still: P(action='flutter', node=W, on=False)   # it would move between two pictures

need(all('- %s: ' % t in T('puppet', action='help') for t in ('start', 'nodes', 'painting', 'layers')) and 'flutter' in T('puppet', action='help', topic='layers')
     and '- flow: ' in T('brush_lab', action='help'), 'help: the topics, and one of them')
T('clear_canvas'); P(action='clear'); moth(); P(action='hide_layers', on=True)
T('select_brush', name='Line'); T('set_pen', line_width=6, style='stroke'); T('set_colors', color='#000000', background='#FFFFFF')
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
    rest(); now = pic(); end = time.time() + 12
    # (strokes drawn again may still be on their way, on a busy computer)
    while 'again' in what and time.time() < end and ink(ImageChops.difference(now, was)) >= ink(was) * .25: time.sleep(.5); now = pic()
    need({k: v['shapes_on_it'] for k, v in parts().items()} == on and P(action='nodes') == nodes, what + ': the puppet, and its strokes on their parts')
    off = ink(ImageChops.difference(now, was)); same = off < ink(was) * .25
    if not same:   # what it looked like, to find out why
        for n, m in (('was', was), ('now', now)): m.save(os.path.join(os.environ['KINSEAM_DIR'], 'puppet-%s.png' % n))
    need(same, what + ': the same picture' + ('' if same else ' (%d of %d differ, now %d)' % (off, ink(was), ink(now))))
for what, how in (('canvas file', dict(action='open', path=f('a.kcanvas'))), ('living SVG', dict(action='open_living', path=f('a.svg'), way='finished')), ('living SVG, drawn again', dict(action='open_living', path=f('a.svg'), way='redraw'))):
    P(action='clear'); T('clear_canvas'); T('canvas_file', **how); time.sleep(3 if 'again' in what else .3); back(what)
P(action='clear'); T('clear_canvas'); P(action='open', path=f('p.svg')); need(P(action='nodes') == nodes, 'puppet file')
import urllib.parse
open(f('two.svg'), 'w').write('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 400 300"><rect id="Trunk" x="100" y="100" width="200" height="150"/><circle id="Knob" cx="200" cy="90" r="30"/></svg>')
P(action='clear'); P(action='import', path=f('two.svg')); need(set(parts()) == {'Trunk', 'Knob'} and parts()['Knob']['parent'] == 'Trunk', 'a file of my own: a part for each piece')
P(action='draw_part', points=[[.1, .1], [.2, .1], [.2, .2], [.1, .2], [.1, .1]], name='Mine'); need('Mine' in parts(), 'a part drawn')
P(action='pivot', node='Mine', x=.1, y=.1); need(near(parts()['Mine']['pivot'], (.1 * w, .1 * h), 2), 'its pivot chosen')

# one layer cleared, the order of the layers, flips and symmetry
from PIL import ImageOps
S = lambda what='shapes_on_it': {k: v[what] for k, v in parts().items() if v[what]}
R = 'Right upper wing'
def off(a, b): return ink(ImageChops.difference(a, b))
P(action='clear'); T('clear_canvas'); moth(); P(action='movement', value=0); pose(0)
T('select_brush', name='Line'); T('set_pen', line_width=10, style='stroke')
P(action='symmetry', on=True); draw((.30, .35), (.38, .45), (.40, .35)); two = pic()
need(S() == {W: 1} and S('reversed_on_it') == {R: 1}, 'Symmetry: the stroke is on one wing, its reverse on the other')
need(off(two, ImageOps.mirror(two)) < ink(two) * .25, 'a mirror image')
P(action='movement', value=100); pose(.9); m = parts(); go = pic(); P(action='movement', value=0); time.sleep(1.5); two = pic()
need(abs(m[W]['turn'] - m[R]['turn']) > 5 and off(go, two) > ink(two), 'each moves with its own wing')
left, right = (0, 0, w // 2, h), (w // 2, 0, w, h)
P(action='clear_part', node=W); time.sleep(.3); one = pic()
need(one.crop(left).getbbox() is None and off(one.crop(right), two.crop(right)) < 60, 'one wing cleared: what is on the other stays')
T('undo'); time.sleep(.3); need(off(pic(), two) < ink(two) * .25 and S('reversed_on_it') == {R: 1}, 'undo brings it back')
P(action='clear_part', node=R); time.sleep(.3); one = pic(); need(one.crop(right).getbbox() is None and one.crop(left).getbbox() is not None, 'and the other way round'); T('undo')
T('clear_canvas'); draw((.30, .35), (.38, .45), (.40, .35)); draw((.5, .45), (.55, .5)); need(S().get('Body') == 1 and S('reversed_on_it').get('Body') == 1, 'a part in the middle gets both sides')
T('undo'); T('undo'); time.sleep(.3); need(pic().getbbox() is None, 'one undo takes a stroke and its reverse'); T('redo'); P(action='symmetry', on=False)
draw((.33, .3), (.37, .3)); draw((.02, .1), (.04, .1)); P(action='copy_across', node=W); time.sleep(.3)
need(parts()[R]['reversed_on_it'] == 2, 'Copy across: what was painted before'); P(action='clear_part', node='background'); need(P()['parts'] and S()[W] == 2, 'the background cleared alone')
draw((.02, .1), (.04, .1)); P(action='clear_part', node=W); draw((.33, .3), (.37, .3)); P(action='symmetry', on=True); draw((.30, .40), (.36, .40)); P(action='symmetry', on=False)
P(action='order', node='Body', to='back'); P(action='order', node='background', to='2'); P(action='flip', node='Left feeler', axis='across'); P(action='flip', node='Body', axis='up'); time.sleep(.4)
q = P(); was = pic(); tot = lambda q: ({p['name']: p['shapes_on_it'] + p['reversed_on_it'] for p in q['parts']}, q['layers_back_to_front'], [p['flip'] for p in q['parts']])
need(q['layers_back_to_front'][0] == 'Body' and q['layers_back_to_front'][2] == 'Background', 'the layers in another order')
T('canvas_file', action='save', path=f('b.kcanvas')); T('canvas_file', action='export_vector', path=f('b.svg'))
for what, how in (('canvas file', dict(action='open', path=f('b.kcanvas'))), ('living SVG', dict(action='open_living', path=f('b.svg'), way='finished')), ('living SVG, drawn again', dict(action='open_living', path=f('b.svg'), way='redraw'))):
    P(action='clear'); T('clear_canvas'); T('canvas_file', **how); time.sleep(.6)
    for i in range(30 if 'again' in what else 0):
        if tot(P()) == tot(q): break
        time.sleep(.5)
    time.sleep(.5)
    need(tot(P()) == tot(q) and off(pic(), was) < ink(was) * .5, what + ': order, flips and both sides as they were')
P(action='clear'); T('clear_canvas'); moth(); P(action='movement', value=0); P(action='audience', node='Body', on=True); time.sleep(.6)
def at(x, y):
    for c in kmcp.call('screenshot', view='output', format='png')['content']:
        if c.get('type') == 'image': return Image.open(io.BytesIO(base64.b64decode(c['data']))).convert('RGB').getpixel((int(x * w), int(y * h)))
T('set_pen', line_width=40, style='stroke'); T('set_colors', color='#0000ff'); draw((.40, .43), (.55, .43)); blue = (0, 0, 255)
need(at(.42, .43) == blue and at(.5, .43) != blue, 'a wing behind the body: its stroke too')
P(action='order', node=W, to='front'); time.sleep(.3); need(at(.5, .43) == blue, 'in front of it: its stroke covers the body')
T('undo'); time.sleep(.3); need(at(.5, .43) != blue, 'undo'); T('set_colors', color='#000000')
P(action='audience', node='Body', on=False); time.sleep(.3); a = pic().getbbox(); px = parts()[W]['pivot'][0]; P(action='flip', node=W); time.sleep(.3); b = pic().getbbox()
need(abs(b[0] - (2 * px - a[2])) < 5 and abs(b[1] - a[1]) < 4, 'flipped across its pivot'); P(action='make_other_side', node=W); n = parts()
need(n[W]['other_side'] in n and n[n[W]['other_side']]['reversed_on_it'] == 1, 'another side made, with its strokes')
P(action='paint_on', node=W); T('set_control', key='Toolbar/Clear', value=True); time.sleep(.3); need(S().get(W) is None, 'Clear while painting on one layer clears that one'); P(action='paint_on')
P(action='clear'); T('clear_canvas'); moth(False); P(action='hide_layers', on=True); pose(0)
def beats(v):
    P(action='play', name='Intensity', value=v); time.sleep(.5); l, t = [], time.time()
    while time.time() - t < 3: l.append(parts()[W]['turn'])
    m = sum(l) / len(l); return sum((a - m) * (b - m) < 0 for a, b in zip(l, l[1:])), len(l)
slow, quick = beats(0), beats(.6)
need(slow[0] > 0 and quick[0] > 1.8 * slow[0], 'the wings beat faster with the intensity (they passed the middle %d, then %d times)' % (slow[0], quick[0]))
P(action='flutter', node=W, on=False); time.sleep(.4); a = parts()[W]['turn']; time.sleep(.3); need(parts()[W]['turn'] == a, 'Flutter off: they lie still')
P(action='clear')
P(action='symmetry', on=False)
P(action='clear'); T('clear_canvas')
sys.exit(1 if fails else 0)
PYEOF
grep -a "^java.*Exception\|^Exception" "$KINSEAM_DIR/puppet-run.log" && { echo "FAIL errors in the log"; fail=1; }
pkill -f -- "-Dkinseam.puppetRun=true"; sleep 1
done
[ $fail = 0 ] && echo "PUPPET TESTS OK"
exit $fail
