#!/bin/bash
# Brush Lab Flow, part 1, through the whole app: a Turbulence brush drawn with draw_stroke drifts
# after the pen lifts, then stops for good after Flow time + Ease out; Follow 0 keeps a layer still;
# with Walls on the canvas edge nothing leaves the canvas; the output stays vector.
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/flow.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
PATH="$(dirname "$JAVA"):$PATH" ./build-module.sh modules-2.0/brushLab "$KINSEAM_DIR/modules" >/dev/null || { echo "FAIL the Brush Lab module builds"; exit 1; }
pkill -f -- "-Dkinseam.flowRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true -Dkinseam.flowRun=true \
   -Dkinseam.noPictures=true -jar Kinseam.jar > flow-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
sleep 3
KINSEAM_DIR="$KINSEAM_DIR" timeout 240 "$PY" - <<'PYEOF'
import sys, os, re, time, math
sys.path.insert(0, 'tools/tests'); import kmcp
kmcp.TIMEOUT = 60
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
D = os.environ['KINSEAM_DIR']
def svg(tag):
    path = os.path.join(D, 'flow-%s.svg' % tag)
    kmcp.text('canvas_file', action='export_vector', path=path)
    s = open(path).read()
    return s, re.findall(r'<path[^>]* d="([^"]+)"', s)
def nums(ds):
    return [float(v) for d in ds for v in re.findall(r'-?\d+(?:\.\d+)?', d)]
st = kmcp.obj('kinseam_status')
W, H = [int(v) for v in re.match(r'(\d+)x(\d+)', st['canvas']).groups()]
recipe = ('name = Flow Test\nflow.source = turbulence\nflow.walls = edge\nflow.strength = 150\nflow.size = 80\nflow.detail = 2\n'
          'flow.time = 1.5\nflow.easeout = 1\nlayer = ribbon\nL1.width = 6\n')
kmcp.text('brush_lab', action='save', name='Flow Test', text=recipe)
kmcp.text('brush_lab', action='use', name='Flow Test')
kmcp.text('clear_canvas')
pts = [[0.02 + 0.96 * i / 40, 0.03] for i in range(41)]   # along the top edge: the flow pushes it at the wall
kmcp.text('draw_stroke', points=pts, duration_ms=300)
time.sleep(0.3)
a_svg, a = svg('a')
time.sleep(0.6)
b_svg, b = svg('b')
need(len(a) > 0 and a != b, 'a flowing stroke drifts after the pen lifts')
time.sleep(3.2)
c_svg, c = svg('c')
time.sleep(1.0)
d_svg, d = svg('d')
need(len(c) > 0 and c == d, 'and is perfectly still after Flow time + Ease out')
xs = nums(c)[0::2]; ys = nums(c)[1::2]
HALF = 3 + 1   # the wall holds the stroke's middle line: a 6 px ribbon reaches half its width past it
need(min(xs) >= -HALF and min(ys) >= -HALF and max(xs) <= W + HALF and max(ys) <= H + HALF,
     'with Walls on the canvas edge it stays on the canvas (x %.0f..%.0f, y %.0f..%.0f of %dx%d)' % (min(xs), max(xs), min(ys), max(ys), W, H))
need('<image' not in c_svg, 'the output is all vector')
# Follow 0: the layer stays where it was drawn
kmcp.text('brush_lab', action='save', name='Flow Test', text=recipe + 'L1.follow = 0\n')
kmcp.text('brush_lab', action='use', name='Flow Test')
kmcp.text('clear_canvas')
kmcp.text('draw_stroke', points=[[0.2 + 0.6 * i / 30, 0.5] for i in range(31)], duration_ms=300)
time.sleep(0.2)
e_svg, e = svg('e')
time.sleep(0.8)
f_svg, f = svg('f')
need(len(e) > 0 and e == f, 'Follow 0 keeps a layer where it was drawn')
# no flow: an ordinary brush doesn't move
kmcp.text('brush_lab', action='save', name='Flow Test', text='name = Flow Test\nlayer = ribbon\nL1.width = 6\n')
kmcp.text('brush_lab', action='use', name='Flow Test')
kmcp.text('clear_canvas')
kmcp.text('draw_stroke', points=[[0.2 + 0.6 * i / 30, 0.5] for i in range(31)], duration_ms=300)
time.sleep(0.2)
g = svg('g')[1]
time.sleep(0.8)
need(g == svg('h')[1], 'a brush without Flow stays put, as before')
# ---- Canvas fluid (part 2): one fluid for the whole canvas, stirred by the pen
def perf():
    return kmcp.obj('performance')
r = kmcp.obj('set_pen', canvas_fluid='coarse')
need(r.get('canvas_fluid') == 'coarse', 'set_pen canvas_fluid = coarse: %s' % r.get('canvas_fluid'))
kmcp.text('clear_canvas')
time.sleep(0.5)
need(perf().get('canvas_fluid') == 'asleep', 'with nothing in it the canvas fluid sleeps: %s' % perf().get('canvas_fluid'))
still = ('name = Fluid Still\nflow.source = fluid\nflow.strength = 0\nflow.stir = 0\nflow.time = 6\nflow.easeout = 1\nflow.size = 300\n'
         'layer = ribbon\nL1.width = 4\n')
stirrer = ('name = Fluid Stir\nflow.source = fluid\nflow.strength = 0\nflow.stir = 200\nflow.time = 1\nflow.easeout = 0.5\nflow.size = 300\n'
           'layer = ribbon\nL1.width = 4\n')
kmcp.text('brush_lab', action='save', name='Fluid Still', text=still)
kmcp.text('brush_lab', action='save', name='Fluid Stir', text=stirrer)
kmcp.text('brush_lab', action='use', name='Fluid Still')
kmcp.text('draw_stroke', points=[[0.2 + 0.6 * i / 30, 0.5] for i in range(31)], duration_ms=300)
time.sleep(0.3)
pa = svg('fa')[1]
cf = perf().get('canvas_fluid', '')
need(cf.startswith('48x'), 'a Canvas fluid stroke wakes the fluid, Coarse: %s' % cf)
time.sleep(0.6)
pb = svg('fb')[1]
need(len(pa) > 0 and pa[0] == pb[0], 'drawn without stirring, in calm water, it stays put')
kmcp.obj('set_pen', canvas_fluid='fine')
kmcp.text('brush_lab', action='use', name='Fluid Stir')
kmcp.text('draw_stroke', points=[[0.5, 0.15 + 0.7 * i / 30] for i in range(31)], duration_ms=250)
time.sleep(0.15)
cf = perf().get('canvas_fluid', '')
need(cf.startswith('160x'), 'Settings > Canvas Fluid: Fine, 160 cells across: %s' % cf)
time.sleep(0.8)
pc = svg('fc')[1]
need(pa[0] != pc[0], 'a stirring stroke drawn across it sets it moving: strokes swirl in the wake of new ones')
time.sleep(7.5)
fd_svg, fd = svg('fd')
time.sleep(0.8)
fe = svg('fe')[1]
need(fd == fe, 'after Flow time + Ease out everything is still')
need(perf().get('canvas_fluid') == 'asleep', 'and the canvas fluid sleeps again (costs nothing): %s' % perf().get('canvas_fluid'))
xs = nums(fd)[0::2]; ys = nums(fd)[1::2]
need(min(xs) >= -4 and min(ys) >= -4 and max(xs) <= W + 4 and max(ys) <= H + 4, 'and it stayed on the canvas')
need('<image' not in fd_svg, 'all vector')
kmcp.obj('set_pen', canvas_fluid='medium')
kmcp.text('brush_lab', action='delete', name='Fluid Still')
kmcp.text('brush_lab', action='delete', name='Fluid Stir')
# ---- Walls from shapes (part 3): a drawn box is a container, a filled bar a solid wall
kmcp.text('clear_canvas')
time.sleep(0.4)
need(perf().get('walls') == 'unused', 'no brush uses Shapes walls: no wall map: %s' % perf().get('walls'))
kmcp.text('brush_lab', action='save', name='Wall Pen', text='name = Wall Pen\nlayer = ribbon\nL1.width = 4\n')
kmcp.text('brush_lab', action='use', name='Wall Pen')
box = [[0.3, 0.3], [0.7, 0.3], [0.7, 0.8], [0.3, 0.8], [0.3, 0.3], [0.32, 0.3]]
kmcp.text('draw_stroke', points=box, duration_ms=400)
storm = ('name = Storm Test\nflow.source = fluid\nflow.walls = both\nflow.bounce = 60\nflow.strength = 300\nflow.stir = 200\n'
         'flow.time = 2\nflow.easeout = 1\nlayer = dots\nL1.width = 3\n')
kmcp.text('brush_lab', action='save', name='Storm Test', text=storm)
kmcp.text('brush_lab', action='use', name='Storm Test')
kmcp.text('draw_stroke', points=[[0.4 + 0.2 * (i % 2), 0.45 + 0.2 * i / 10] for i in range(11)], duration_ms=400)
time.sleep(0.5)
wl = perf().get('walls', '')
b1 = re.search(r'built (\d+)', wl)
time.sleep(0.6)
b2 = re.search(r'built (\d+)', perf().get('walls', ''))
need(b1 is not None and b2 is not None and b1.group(1) == b2.group(1), 'the wall map is built, and not rebuilt while the walls stay the same: %s' % wl)
time.sleep(3)
sv, ps = svg('walls-box')
need(len(ps) >= 2, 'the storm drew its dots: %d paths' % len(ps))
xs = nums(ps[1:])[0::2]; ys = nums(ps[1:])[1::2]
bx0, bx1, by0, by1 = 0.3 * W, 0.7 * W, 0.3 * H, 0.8 * H
need(min(xs) > bx0 and max(xs) < bx1 and min(ys) > by0 and max(ys) < by1,
     'a fluid storm drawn in a box stays in the box (x %.0f..%.0f in %.0f..%.0f, y %.0f..%.0f in %.0f..%.0f)' % (min(xs), max(xs), bx0, bx1, min(ys), max(ys), by0, by1))
# a filled bar stops a rising brush
kmcp.text('clear_canvas')
kmcp.text('brush_lab', action='save', name='Bar Pen', text='name = Bar Pen\nlayer = shape\nL1.style = fill\n')
kmcp.text('brush_lab', action='use', name='Bar Pen')
kmcp.text('draw_stroke', points=[[0.05, 0.3], [0.95, 0.3], [0.95, 0.36], [0.05, 0.36], [0.05, 0.3]], duration_ms=300)
rise = ('name = Rise Test\nflow.source = rise\nflow.walls = shapes\nflow.strength = 250\nflow.size = 400\nflow.time = 2\nflow.easeout = 0.5\n'
        'layer = ribbon\nL1.width = 2\n')
kmcp.text('brush_lab', action='save', name='Rise Test', text=rise)
kmcp.text('brush_lab', action='use', name='Rise Test')
# Rise wavers like smoke, so a stroke can slide along the bar's underside and round its end: that's right.
# Under the bar's span it stops at the bar; nowhere does it end inside the bar. A stroke that went round
# an end (some of it past the bar's end) may be above the bar too, so only the others count
# (when the only stroke did, there is nothing to judge: another one is drawn, up to three)
def past_end(d):
    q = nums([d])
    return any(x <= 0.05 * W + 12 or x >= 0.95 * W - 12 for x in q[0::2])
for tries in range(3):
    kmcp.text('draw_stroke', points=[[0.3 + 0.4 * i / 20, 0.6] for i in range(21)], duration_ms=300)
    time.sleep(3.5)
    ps = svg('walls-bar')[1]
    v = nums(ps[1:])
    pts = list(zip(v[0::2], v[1::2]))
    held = nums([d for d in ps[1:] if not past_end(d)])
    under = [y for x, y in zip(held[0::2], held[1::2]) if 0.05 * W + 12 < x < 0.95 * W - 12]
    if under: break
inside = [(round(x), round(y)) for x, y in pts if 0.05 * W + 12 < x < 0.95 * W - 12 and 0.3 * H + 6 < y < 0.36 * H - 6]
need(under and min(under) > 0.36 * H - 6 and min(under) < 0.36 * H + 30 and not inside,
     'a rising stroke under a filled bar rises to it and stops there (top y %.0f under the bar, bar bottom %.0f, inside it: %s)' % (min(under) if under else -1, 0.36 * H, inside[:4]))
# ---- Brush Cost for Flow (part 4)
kmcp.text('clear_canvas')
time.sleep(1.5)
need(perf().get('canvas_fluid') == 'asleep', 'nothing flows: the canvas fluid is asleep')
costy = ('name = Cost Flow\nflow.source = fluid\nflow.walls = both\nflow.time = 60\nflow.stir = 150\nlayer = ribbon\nL1.width = 3\n')
kmcp.text('brush_lab', action='save', name='Cost Flow', text=costy)
bc = kmcp.obj('brush_cost', action='brush', brush='Cost Flow')
b0 = bc['brushes'][0]
whats = [c['what'] for c in b0.get('causes', [])]
print('     ' + b0.get('summary', ''))
for c in b0.get('causes', []):
    print('       - %s (%s) -- %s' % (c['what'], c.get('ms_per_frame', c.get('share_pct', 'moving')), c['fix']))
need(any(w.startswith('Flow time: Never') for w in whats), 'brush_cost names Flow time: Never, with its fix')
need(any(w.startswith('Canvas fluid') for w in whats) and any(w.startswith('Walls: Shapes') for w in whats), 'and the canvas fluid and the wall map')
need(any('ms_per_frame' in c for c in b0.get('causes', [])), 'Flow causes are timed in ms a frame')
need(b0.get('settles_after_s') == 'never', 'a Flow time Never brush never settles: %s' % b0.get('settles_after_s'))
time.sleep(0.5)
need(perf().get('canvas_fluid') == 'asleep', "Brush Cost's private test copy leaves the real canvas fluid asleep: %s" % perf().get('canvas_fluid'))
need(perf().get('walls') == 'unused', "and the real wall map unused: %s" % perf().get('walls'))
short = ('name = Cost Short\nflow.source = rise\nflow.time = 1\nflow.easeout = 2\nlayer = ribbon\nL1.width = 3\n')
kmcp.text('brush_lab', action='save', name='Cost Short', text=short)
b1 = kmcp.obj('brush_cost', action='brush', brush='Cost Short')['brushes'][0]
need(b1.get('settles_after_s') == 3.0, 'a flow that stops settles after Flow time + Ease out: %s' % b1.get('settles_after_s'))
need(not any(c['what'].startswith('Flow time: Never') for c in b1.get('causes', [])), 'and has no Flow time: Never cause')
live = kmcp.obj('brush_cost', action='live')
need('canvas_fluid' in live and 'walls' in live, 'brush_cost live reports the canvas fluid and the wall map: %s / %s' % (live.get('canvas_fluid'), live.get('walls')))
for n in ('Cost Flow', 'Cost Short'):
    kmcp.text('brush_lab', action='delete', name=n)
# ---- the five example brushes (part 4): made only from Lab options
EXAMPLES = {'Ink in Water': 7, 'Smoke Ribbon': 9, 'Whirl Dots': 5, 'Wisp': None, 'Bottled Storm': None}
wave = [[0.25 + 0.5 * i / 30, 0.5 + 0.12 * math.sin(i / 4.0)] for i in range(31)]
for name, settle in EXAMPLES.items():
    kmcp.text('clear_canvas')
    time.sleep(0.3)
    got = kmcp.text('brush_lab', action='use', name=name)
    need('no recipe' not in got.lower() and 'no brush' not in got.lower(), 'the example brush %s is built in: %s' % (name, got[:60]))
    kmcp.text('draw_stroke', points=wave, duration_ms=500)
    time.sleep(0.6)
    a_svg = svg('ex-a')[0]
    time.sleep(0.7)
    b_svg, b_ps = svg('ex-b')
    need(a_svg != b_svg, '%s flows after the pen lifts' % name)
    need(len(b_ps) >= 1 and '<image' not in b_svg, '%s draws, all vector (%d paths)' % (name, len(b_ps)))
    if settle is not None:
        time.sleep(settle - 1.3 + 1.2)
        c1 = svg('ex-c')[0]
        time.sleep(0.6)
        c2 = svg('ex-d')[0]
        need(c1 == c2, '%s is still after Flow time + Ease out (%d s)' % (name, settle))
costs = {}
for name in EXAMPLES:
    b = kmcp.obj('brush_cost', action='brush', brush=name)['brushes'][0]
    costs[name] = b
    print('     %s: %s' % (name, b.get('summary')))
for name, settle in EXAMPLES.items():
    nev = any(c['what'].startswith('Flow time: Never') for c in costs[name].get('causes', []))
    need(nev == (settle is None), 'brush_cost %s Flow time: Never for %s' % ('names' if settle is None else 'does not name', name))
# Bottled Storm in a drawn box: it stays in the box
kmcp.text('clear_canvas')
kmcp.text('brush_lab', action='save', name='Wall Pen', text='name = Wall Pen\nlayer = ribbon\nL1.width = 4\n')
kmcp.text('brush_lab', action='use', name='Wall Pen')
kmcp.text('draw_stroke', points=[[0.3, 0.3], [0.7, 0.3], [0.7, 0.8], [0.3, 0.8], [0.3, 0.3], [0.32, 0.3]], duration_ms=400)
kmcp.text('brush_lab', action='use', name='Bottled Storm')
kmcp.text('draw_stroke', points=[[0.38 + 0.24 * (i % 2), 0.4 + 0.3 * i / 12] for i in range(13)], duration_ms=500)
time.sleep(6)
ps = svg('ex-storm')[1]
v = nums(ps[1:])
xs = v[0::2]; ys = v[1::2]
need(xs and min(xs) > 0.3 * W and max(xs) < 0.7 * W and min(ys) > 0.3 * H and max(ys) < 0.8 * H,
     'Bottled Storm drawn in a box stays in the box after 6 s (x %.0f..%.0f, y %.0f..%.0f)' % (min(xs), max(xs), min(ys), max(ys)))
# ---- Moving walls and Gap
def bar_bounds(path_d):
    v = nums([path_d])
    return min(v[0::2]), max(v[0::2]), min(v[1::2]), max(v[1::2])
def built():
    m = re.search(r'built (\d+)', perf().get('walls', ''))
    return int(m.group(1)) if m else -1
# Motion moves a filled bar: the wall map follows it
kmcp.text('clear_canvas')
time.sleep(0.4)
kmcp.text('brush_lab', action='use', name='Bar Pen')
kmcp.text('draw_stroke', points=[[0.05, 0.2], [0.95, 0.2], [0.95, 0.26], [0.05, 0.26], [0.05, 0.2]], duration_ms=300)
time.sleep(0.3)
before = bar_bounds(svg('mw-bar0')[1][0])
kmcp.text('motion', on=True, style='Together', spin=0, zoom=0, drift_x=0, drift_y=60, music=0, kick=0, breathe=0)
time.sleep(2.0)
kmcp.text('motion', on=False)
time.sleep(0.3)
after = bar_bounds(svg('mw-bar1')[1][0])
need(after[3] > before[3] + 10, 'Motion moved the bar down (bottom %.0f -> %.0f)' % (before[3], after[3]))
kmcp.text('brush_lab', action='use', name='Rise Test')
y0 = min(0.95, after[3] / H + 0.25)
kmcp.text('draw_stroke', points=[[0.3 + 0.4 * i / 20, y0] for i in range(21)], duration_ms=300)
time.sleep(3.0)
ps = svg('mw-bar2')[1]
v = nums(ps[1:])
under = [y for x, y in zip(v[0::2], v[1::2]) if 0.05 * W + 12 < x < 0.95 * W - 12]
need(under and after[3] - 6 < min(under) < after[3] + 30,
     'a rising stroke stops under the bar where Motion moved it (top y %.0f, bar bottom now %.0f, was %.0f)' % (min(under) if under else -1, after[3], before[3]))
# Gap: the same stroke with Gap 30 stops further from the bar
kmcp.text('brush_lab', action='save', name='Rise Gap', text=rise.replace('name = Rise Test', 'name = Rise Gap') + 'flow.gap = 30\n')
kmcp.text('brush_lab', action='use', name='Rise Gap')
kmcp.text('draw_stroke', points=[[0.3 + 0.4 * i / 20, y0] for i in range(21)], duration_ms=300)
time.sleep(3.0)
ps2 = svg('mw-gap')[1]
v = nums(ps2[2:])
under2 = [y for x, y in zip(v[0::2], v[1::2]) if 0.05 * W + 12 < x < 0.95 * W - 12]
# drawn walls are as fine as a fluid grid cell (about 11 px at Medium on this canvas), so Gap 30 is 30 give or take a cell
need(under2 and min(under2) > min(under) + 12,
     'Gap 30 keeps the ink further from the bar, to within a grid cell (top y %.0f, Gap 0: %.0f)' % (min(under2) if under2 else -1, min(under)))
# a pulsing box (a Live wire on its width) pushes the canvas fluid inside it; Push 0 doesn't
pulse = 'name = Pulse Box\nlayer = ribbon\nL1.width = 4\nwire = L1.width <- Wave 1 beat, straight, 1 .. 4, live\n'
kmcp.text('brush_lab', action='save', name='Pulse Box', text=pulse)
for push in (100, 0):
    kmcp.text('clear_canvas')
    time.sleep(0.4)
    kmcp.text('brush_lab', action='use', name='Pulse Box')
    kmcp.text('draw_stroke', points=[[0.3, 0.3], [0.7, 0.3], [0.7, 0.8], [0.3, 0.8], [0.3, 0.3], [0.32, 0.3]], duration_ms=400)
    calm = ('name = Calm Water\nflow.source = fluid\nflow.walls = shapes\nflow.strength = 0\nflow.stir = 0\nflow.time = 4\n'
            'flow.easeout = 1\nflow.push = %d\nlayer = ribbon\nL1.width = 2\n' % push)
    kmcp.text('brush_lab', action='save', name='Calm Water', text=calm)
    kmcp.text('brush_lab', action='use', name='Calm Water')
    kmcp.text('draw_stroke', points=[[0.33 + 0.34 * i / 30, 0.55] for i in range(31)], duration_ms=300)
    time.sleep(0.5)
    n1 = built()
    p1 = svg('mw-pulse1')[1]
    time.sleep(1.2)
    n2 = built()
    p2 = svg('mw-pulse2')[1]
    if push:
        need(n2 > n1 + 5, 'Push 100: the pulsing box rebuilds the wall map as it moves (%d -> %d builds)' % (n1, n2))
        need(p1[-1] != p2[-1], 'and its pulse pushes the calm water inside: the stroke there moves')
    else:
        need(n1 == n2, 'Push 0: the pulsing box is not a wall, no rebuilds (%d -> %d)' % (n1, n2))
        need(p1[-1] == p2[-1], 'and the calm water stays calm')
# Bottled Storm in a box Motion turns: it stays in the box
kmcp.text('clear_canvas')
time.sleep(0.4)
kmcp.text('brush_lab', action='use', name='Wall Pen')
kmcp.text('draw_stroke', points=[[0.35, 0.3], [0.65, 0.3], [0.65, 0.75], [0.35, 0.75], [0.35, 0.3], [0.37, 0.3]], duration_ms=400)
kmcp.text('brush_lab', action='use', name='Bottled Storm')
kmcp.text('draw_stroke', points=[[0.42 + 0.16 * (i % 2), 0.4 + 0.25 * i / 12] for i in range(13)], duration_ms=500)
kmcp.text('motion', on=True, style='Together', spin=30, zoom=0, drift_x=0, drift_y=0, music=0, kick=0, breathe=0)
time.sleep(4.0)
kmcp.text('motion', on=False)
time.sleep(0.3)
ps = svg('mw-turn')[1]
bx = bar_bounds(ps[0])
v = nums(ps[1:])
xs = v[0::2]; ys = v[1::2]
need(xs and min(xs) > bx[0] and max(xs) < bx[1] and min(ys) > bx[2] and max(ys) < bx[3],
     'Bottled Storm in a box that Motion turns stays in the box (x %.0f..%.0f in %.0f..%.0f, y %.0f..%.0f in %.0f..%.0f)'
     % (min(xs), max(xs), bx[0], bx[1], min(ys), max(ys), bx[2], bx[3]))
# Kick Bottle: built in, a Live wire to the kick on its width, vector
kmcp.text('clear_canvas')
got = kmcp.text('brush_lab', action='use', name='Kick Bottle')
need('no recipe' not in got.lower(), 'Kick Bottle is built in: %s' % got[:60])
kb = kmcp.text('brush_lab', action='get', name='Kick Bottle')
need('L1.width <- Kick' in kb and 'live' in kb, 'and its width is wired Live to Kick')
kmcp.text('draw_stroke', points=box, duration_ms=300)
time.sleep(0.3)
ks, kp = svg('mw-kick')
need(len(kp) >= 1 and '<image' not in ks, 'Kick Bottle draws, all vector')
bc = kmcp.obj('brush_cost', action='brush', brush='Bottled Storm')['brushes'][0]
need(any(c['what'].startswith('Moving walls') for c in bc.get('causes', [])), 'brush_cost names Moving walls for a Push brush with Shapes walls')
for n in ('Rise Gap', 'Pulse Box', 'Calm Water'):
    kmcp.text('brush_lab', action='delete', name=n)
kmcp.text('clear_canvas')
for n in ('Wall Pen', 'Storm Test', 'Bar Pen', 'Rise Test'):
    kmcp.text('brush_lab', action='delete', name=n)
kmcp.text('brush_lab', action='delete', name='Flow Test')
print('FLOWTEST OK' if fails == 0 else 'FLOWTEST FAILED %d' % fails)
sys.exit(1 if fails else 0)
PYEOF
rc=$?
pkill -f -- "-Dkinseam.flowRun=true"
grep -q "Exception" "$KINSEAM_DIR/flow-run.log" && { echo "FAIL exceptions in the log"; grep -m3 -A4 Exception "$KINSEAM_DIR/flow-run.log"; exit 1; }
exit $rc
