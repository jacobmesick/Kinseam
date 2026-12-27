#!/bin/bash
# Brush Lab strokes are laid out again only when something they show changed: strokes wired Live to
# the music sit still (no layouts) while the music is quiet, and look exactly as they did; a stroke
# wired Live to Noise keeps moving; with music playing (the demo beat) the quiet strokes move again.
# The performance report counts the layouts.
# Run from the repo root after ./build.sh (and the brushLab module built into KINSEAM_DIR):
#   KINSEAM_DIR=<a working Kinseam folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/lab_speed.sh
set -u
start() {   # $1: extra Java flags
  pkill -f -- "-Dkinseam.labSpeedRun=true"; sleep 1
  rm -f "$KINSEAM_DIR/mcp/port.txt"
  (cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
    -Dkinseam.labSpeedRun=true -Dkinseam.noPictures=true $1 -jar Kinseam.jar > lab-speed-run.log 2>&1 &)
  up=0
  for i in $(seq 60); do
    KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
    sleep 2
  done
  [ $up = 1 ] || { echo "FAIL Kinseam did not start"; exit 1; }
}

start ""
KINSEAM_DIR="$KINSEAM_DIR" "$PY" - <<'PYEOF'
import sys, os, math, time
sys.path.insert(0, 'tools/tests'); import kmcp
kmcp.TIMEOUT = 120
D = os.environ['KINSEAM_DIR']
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1

QUIET = """name = Speed Quiet Bars
path.smooth = 60
path.wave = 12
path.wavelength = 220
layer = stamps
L1.colour = tint
L1.shape = bar
L1.spacing = 3
L1.size = 60
L1.tint = 100
L1.opacity = 255
wire = L1.size <- Level, invert, 0.95 .. 1.05, live, decay 400
wire = L1.tint <- Bass, straight, 0.9 .. 1.1, live, decay 400
"""
NOISY = """name = Speed Noisy Dots
layer = dots
L1.colour = mine
L1.spacing = 6
L1.size = 12
L1.opacity = 255
wire = L1.size <- Noise, straight, 0.5 .. 1.5, live
"""
for t in (QUIET, NOISY):
    kmcp.text('brush_lab', action='save', name=t.split('\n')[0][7:], text=t)
# (the Preview's moving picture of the brush is laid out too: not counted here)
PREVIEW = __import__('json').loads(kmcp.text('layout', action='list'))['panels']['brushpanel']['open']
if PREVIEW: kmcp.text('show_panel', panel='brushes', show=False)
kmcp.text('set_pen', canvas_fluid='off'); kmcp.text('clear_canvas'); time.sleep(0.5)
kmcp.text('brush_lab', action='use', name='Speed Quiet Bars')
for k in range(30):
    y = 0.05 + 0.9 * k / 29
    kmcp.text('draw_stroke', points=[[0.05 + 0.9 * i / 40, y + 0.02 * math.sin(i / 3 + k)] for i in range(41)], duration_ms=150)

def perf(key):
    return kmcp.obj('performance').get(key)

time.sleep(5)   # the music is quiet: the wires' envelopes settle
first = perf('lab_layouts_per_second')
need(first is not None, 'the performance report counts Brush Lab layouts: %s a second' % first)
need(first is not None and first < 5, '30 strokes wired Live to quiet music are not laid out again: %s a second' % first)
kept = perf('lab_kept_per_second')
need(kept is not None and kept > 30 * 10, 'they are kept because nothing they show changed: %s a second' % kept)

def svg(name):
    out = os.path.join(D, name)
    if os.path.exists(out): os.remove(out)
    kmcp.text('canvas_file', action='export_vector', path=out)
    for i in range(40):
        if os.path.exists(out) and os.path.getsize(out) > 0: break
        time.sleep(0.25)
    return open(out).read()
a = svg('lab-speed-a.svg'); time.sleep(2); b = svg('lab-speed-b.svg')
need(len(a) > 1000 and a == b, 'and they look exactly as they did (the same SVG two seconds apart, %d bytes)' % len(a))

kmcp.text('brush_lab', action='use', name='Speed Noisy Dots')
kmcp.text('draw_stroke', points=[[0.1 + 0.8 * i / 30, 0.5] for i in range(31)], duration_ms=200)
time.sleep(3)
moving = perf('lab_layouts_per_second')
need(moving is not None and moving >= 15, 'a stroke wired Live to Noise keeps moving: %s layouts a second' % moving)
need(moving is not None and moving < 120, 'and only it: %s a second (not the 30 quiet ones too), at %s pictures a second' % (moving, perf('fps')))
c = svg('lab-speed-c.svg'); time.sleep(1); d = svg('lab-speed-d.svg')
need(c != d, 'the Noise stroke changes between two exports')

rep = open(os.path.join(D, 'kinseam-perf.txt')).read()
need('Brush Lab:' in rep and 'recomputed' in rep, 'the frame report says how many Brush Lab strokes were recomputed')
kmcp.text('brush_lab', action='delete', name='Speed Noisy Dots')
if PREVIEW: kmcp.text('show_panel', panel='brushes')
for f in ('a', 'b', 'c', 'd'):
    os.remove(os.path.join(D, 'lab-speed-%s.svg' % f))
sys.exit(1 if fails else 0)
PYEOF
rc=$?
[ $rc = 0 ] || { pkill -f -- "-Dkinseam.labSpeedRun=true"; echo "FAILED"; exit 1; }

# with music playing (Kinseam's demo beat) the same strokes move again
start "-Dalchemy.audioDemo=true"
KINSEAM_DIR="$KINSEAM_DIR" "$PY" - <<'PYEOF'
import sys, math, time
sys.path.insert(0, 'tools/tests'); import kmcp
kmcp.TIMEOUT = 120
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
kmcp.text('set_pen', canvas_fluid='off'); kmcp.text('clear_canvas'); time.sleep(0.5)
kmcp.text('brush_lab', action='use', name='Speed Quiet Bars')
for k in range(10):
    kmcp.text('draw_stroke', points=[[0.05 + 0.9 * i / 40, 0.1 + 0.08 * k] for i in range(41)], duration_ms=150)
time.sleep(4)
n = kmcp.obj('performance').get('lab_layouts_per_second')
need(n is not None and n > 100, 'with music playing, 10 strokes wired Live to Level and Bass move again: %s layouts a second' % n)
kmcp.text('brush_lab', action='delete', name='Speed Quiet Bars')
print('LAB SPEED TESTS OK' if fails == 0 else '%d FAILED' % fails)
sys.exit(1 if fails else 0)
PYEOF
rc=$?
pkill -f -- "-Dkinseam.labSpeedRun=true"
exit $rc
