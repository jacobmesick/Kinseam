#!/bin/bash
# Steady Hand, end to end: a shaky hand (the real mouse, moved by java.awt.Robot) draws a slow
# horizontal line with Steady Hand Off and then Strong. Strong's line strays much less from
# straight, and both end exactly where the mouse let go.
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/steady.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.steadyRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true -Dkinseam.steadyRun=true \
   -Dkinseam.noPictures=true -jar Kinseam.jar > steady-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
sleep 3
KINSEAM_DIR="$KINSEAM_DIR" JAVA="$JAVA" timeout 200 "$PY" - <<'PYEOF'
import sys, os, re, json, time, subprocess, math
sys.path.insert(0, 'tools/tests'); import kmcp
kmcp.TIMEOUT = 60
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
kmcp.text('select_brush', name='Shapes')
kmcp.text('set_pen', style='stroke', line_width=2, shape_mode='freehand')
st = kmcp.obj('kinseam_status')
o = st['canvas_on_screen']
X0, Y, LEN = o['x'] + 300, o['y'] + 420, 600
results = {}
for level in ('off', 'strong'):
    r = kmcp.obj('set_pen', steady_hand=level)
    need(r.get('steady_hand') == level, 'Steady Hand set to ' + level)
    kmcp.text('clear_canvas')
    time.sleep(0.5)
    subprocess.run([os.environ['JAVA'], 'tools/tests/robot/ShakyHand.java', str(X0), str(Y), str(LEN), '3', '2.5', '11'], check=True)
    time.sleep(1.5)
    path = os.path.join(os.environ['KINSEAM_DIR'], 'steady-%s.svg' % level)
    kmcp.text('canvas_file', action='export_vector', path=path)
    svg = open(path).read()
    ds = re.findall(r'<path[^>]* d="([^"]+)"', svg)
    nums = [float(v) for v in re.findall(r'-?\d+(?:\.\d+)?', ds[-1] if ds else '')]
    pts = list(zip(nums[0::2], nums[1::2]))
    if len(pts) < 10:
        need(False, level + ': a stroke was drawn (%d points)' % len(pts)); continue
    xs = [p[0] for p in pts]; ys = [p[1] for p in pts]
    # the steady middle of the line (leave the ends, where both start and finish exactly)
    lo, hi = min(xs) + LEN * 0.15, min(xs) + LEN * 0.85
    mid = [y for x, y in pts if lo <= x <= hi]
    base = sorted(ys)[len(ys) // 2]
    rms = math.sqrt(sum((y - base) ** 2 for y in mid) / max(1, len(mid)))
    span = pts[-1][0] - pts[0][0]
    results[level] = rms
    print('     %s: %d points, %.2f px from straight, from %.1f to %.1f' % (level, len(pts), rms, pts[0][0], pts[-1][0]))
    need(abs(span - LEN) <= 1.5, level + ': the line ends where the mouse let go (%.1f of %d px)' % (span, LEN))
    need(abs(pts[-1][1] - pts[0][1]) <= 1.5, level + ': and at the height it was let go (%.1f vs %.1f)' % (pts[-1][1], pts[0][1]))
if 'off' in results and 'strong' in results:
    need(results['strong'] < results['off'] * 0.6, 'Strong steadies a shaky hand: %.2f px from straight vs %.2f with it off' % (results['strong'], results['off']))
kmcp.text('set_pen', steady_hand='light')   # (the default: leave no trace)
print('STEADY OK' if fails == 0 else 'STEADY FAILED %d' % fails)
sys.exit(1 if fails else 0)
PYEOF
rc=$?
pkill -f -- "-Dkinseam.steadyRun=true"
grep -q "Exception" "$KINSEAM_DIR/steady-run.log" && { echo "FAIL exceptions in the log"; grep -m3 -A3 Exception "$KINSEAM_DIR/steady-run.log"; exit 1; }
exit $rc
