#!/bin/bash
# Brush Lab Pulse through the whole app: a stroke with Pulse breathes the canvas fluid out (the ink
# floating round it is pushed away) or in (pulled in); Pulse 0 does nothing; a speaker that is a
# wall (Walls: Shapes) still pushes; wired Live to the Kick it pulses while its own drawing never
# changes; clearing the canvas stops it.
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/pulse.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
PATH="$(dirname "$JAVA"):$PATH" ./build-module.sh modules-2.0/brushLab "$KINSEAM_DIR/modules" >/dev/null || { echo "FAIL the Brush Lab module builds"; exit 1; }
pkill -f -- "-Dkinseam.pulseRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true -Dkinseam.pulseRun=true \
   -Dkinseam.noPictures=true -Dalchemy.audioDemo=true -jar Kinseam.jar > pulse-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
sleep 3
KINSEAM_DIR="$KINSEAM_DIR" timeout 300 "$PY" - <<'PYEOF'
import sys, os, re, time, math
sys.path.insert(0, 'tools/tests'); import kmcp
kmcp.TIMEOUT = 60
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
D = os.environ['KINSEAM_DIR']
def paths(tag):
    path = os.path.join(D, 'pulse-%s.svg' % tag)
    kmcp.text('canvas_file', action='export_vector', path=path)
    return re.findall(r'<path[^>]* d="([^"]+)"', open(path).read())
def centre(d):
    v = [float(x) for x in re.findall(r'-?\d+(?:\.\d+)?', d)]
    xs, ys = v[0::2], v[1::2]
    return sum(xs) / len(xs), sum(ys) / len(ys)
st = kmcp.obj('kinseam_status')
W, H = [int(v) for v in re.match(r'(\d+)x(\d+)', st['canvas']).groups()]
CX, CY = W / 2.0, H / 2.0
def perf():
    return kmcp.obj('performance')
kmcp.obj('set_pen', canvas_fluid='medium')
INK = ('name = Pulse Ink\nflow.source = fluid\nflow.walls = %s\nflow.strength = 0\nflow.stir = 0\nflow.time = 60\nflow.size = 300\n'
       'layer = ribbon\nL1.width = 3\n')
def speaker(pulse, extra=''):
    return 'name = Pulse Try\nlayer = shape\nL1.style = fill\nL1.pulse = %d\n%s' % (pulse, extra)
def ring(n=12, r=0.17):
    # short ink strokes on a ring round the middle (r of the canvas height)
    for k in range(n):
        a = 2 * math.pi * k / n
        x, y = 0.5 + r * H / W * math.cos(a), 0.5 + r * math.sin(a)
        kmcp.text('draw_stroke', points=[[x - 0.004, y], [x, y + 0.004], [x + 0.004, y]], duration_ms=60)
def disc(r=0.05):
    kmcp.text('draw_stroke', points=[[0.5 + r * H / W * math.cos(2 * math.pi * k / 24), 0.5 + r * math.sin(2 * math.pi * k / 24)] for k in range(25)],
              duration_ms=200)
def spread(ps):
    return sum(math.hypot(x - CX, y - CY) for x, y in (centre(d) for d in ps)) / len(ps)
def trial(pulse, walls='edge', extra='', wait=1.5, with_speaker=True):
    kmcp.text('clear_canvas'); time.sleep(0.4)
    kmcp.text('brush_lab', action='save', name='Pulse Ink', text=INK % walls)
    kmcp.text('brush_lab', action='use', name='Pulse Ink')
    ring()
    if with_speaker:
        kmcp.text('brush_lab', action='save', name='Pulse Try', text=speaker(pulse, extra))
        kmcp.text('brush_lab', action='use', name='Pulse Try')
        disc()
    time.sleep(0.2)
    a = paths('a')
    ink_a = a[:-1] if with_speaker else a
    time.sleep(wait)
    b = paths('b')
    ink_b = b[:-1] if with_speaker else b
    return spread(ink_a), spread(ink_b), a, b
a0, b0, _, _ = trial(0, with_speaker=False)
base = abs(b0 - a0)
a1, b1, _, _ = trial(0)
need(abs(b1 - a1) < base + 3, 'Pulse 0 does nothing (ink moved %.1f px, %.1f with no speaker)' % (abs(b1 - a1), base))
a2, b2, _, _ = trial(100)
need(b2 - a2 > 15, 'Pulse 100 pushes the ink away (mean distance %.0f -> %.0f px)' % (a2, b2))
a3, b3, _, _ = trial(-100)
need(a3 - b3 > 10, 'Pulse -100 pulls the ink in (mean distance %.0f -> %.0f px)' % (a3, b3))
a4, b4, _, _ = trial(100, walls='both')
need(b4 - a4 > 15, 'a speaker that is a wall (Walls: Shapes) still pushes (%.0f -> %.0f px)' % (a4, b4))
need(perf().get('canvas_fluid', 'asleep') != 'asleep', 'the fluid is awake while it pulses')
kmcp.text('clear_canvas'); time.sleep(0.8)
need(perf().get('canvas_fluid') == 'asleep', 'clearing the canvas stops the pulse: %s' % perf().get('canvas_fluid'))
# wired Live to the Kick (the demo audio): it pulses, and the speaker itself never changes
a5, b5, pa, pb = trial(100, extra='wire = L1.pulse <- Kick, straight, 0 .. 1, live, decay 250\n', wait=4)
need(abs(b5 - a5) > base + 3, 'wired Live to the Kick it moves the ink (%.0f -> %.0f px)' % (a5, b5))
need(pa[-1] == pb[-1], 'and the speaker\'s own drawing is unchanged')
# the examples: each draws, is wired as it says, and exports as vector paths
for name, wired in (('Kick Speaker', 'Kick'), ('Black Hole', 'Bass'), ('Drift Ink', None)):
    kmcp.text('clear_canvas'); time.sleep(0.3)
    kmcp.text('brush_lab', action='use', name=name)
    disc(0.06)
    time.sleep(0.4)
    ps = paths('ex')
    need(len(ps) > 0, '%s draws (%d paths)' % (name, len(ps)))
    txt = kmcp.text('brush_lab', action='get', name=name)
    need((wired is None and 'wire' not in txt) or ('<- %s' % wired in txt), '%s is wired: %s' % (name, wired))
kmcp.text('clear_canvas')
for n in ('Pulse Ink', 'Pulse Try'):
    kmcp.text('brush_lab', action='delete', name=n)
print('PULSE TESTS OK' if fails == 0 else 'PULSE TESTS FAILED %d' % fails)
sys.exit(1 if fails else 0)
PYEOF
rc=$?
pkill -f -- "-Dkinseam.pulseRun=true"
grep -q "Exception" "$KINSEAM_DIR/pulse-run.log" && { echo "FAIL exceptions in the log"; grep -m3 -A4 Exception "$KINSEAM_DIR/pulse-run.log"; exit 1; }
exit $rc
