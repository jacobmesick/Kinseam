#!/bin/bash
# Topography colour blend through MCP: where two strokes of different colours overlap, the lines
# take in-between colours (no hard, stepped seam); Blend 0 keeps the old hard switch; a lone
# stroke keeps its own colour; undo takes the mix away again.
# Run from the repo root after ./build.sh and ./build-module.sh modules-2.0/topography <run>/modules:
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/topography.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.topoRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dkinseam.topoRun=true -jar Kinseam.jar > topo-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
KINSEAM_DIR="$KINSEAM_DIR" timeout 300 "$PY" - <<'PYEOF'
import sys, os, re, math, time
sys.path.insert(0, 'tools/tests'); import kmcp
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
RED, BLUE = (255, 51, 102), (51, 204, 255)
def colours():
    p = os.path.join(os.environ['KINSEAM_DIR'], 'topo-test.svg')
    kmcp.text('canvas_file', action='export_vector', format='svg', path=p)
    s = open(p).read()
    # only groups that draw lines (the background rect has no stroke colour)
    return set(tuple(int(v) for v in m) for m in re.findall(r'stroke:rgb\((\d+),(\d+),(\d+)\)', s))
def ctl(k, v): return kmcp.call('set_control', key='Topography/' + k, value=v)
def a(): kmcp.text('draw_stroke', points=[[0.25 + i * 0.009, 0.55 + 0.06 * math.sin(i / 6.0)] for i in range(55)], duration_ms=600); time.sleep(0.8)
def b(): kmcp.text('draw_stroke', points=[[0.5 + 0.05 * math.cos(i / 8.0), 0.2 + i * 0.012] for i in range(55)], duration_ms=600); time.sleep(1.2)

kmcp.text('clear_canvas'); kmcp.text('select_brush', name='Topography'); time.sleep(0.5)
names = [c['key'] for c in __import__('json').loads(kmcp.text('list_controls')) if c['key'].startswith('Topography/')]
need('Topography/Blend' in names, 'there is a Blend slider')
ctl('Blend', 60)
kmcp.text('set_colors', color='#FF3366'); a()
c = colours()
need(c == {RED}, 'a lone stroke keeps its own colour: %s' % sorted(c))
kmcp.text('set_colors', color='#33CCFF'); b()
c = colours()
mid = [x for x in c if x not in (RED, BLUE)]
need(len(mid) >= 4, 'overlapping strokes blend through in-between colours (%d of them)' % len(mid))
need(all(min(RED[i], BLUE[i]) - 2 <= x[i] <= max(RED[i], BLUE[i]) + 2 for x in mid for i in range(3)),
     'every in-between colour lies between the two strokes\' colours')
kmcp.text('undo'); time.sleep(0.8)
c = colours()
need(c == {RED}, 'undoing the blue stroke takes the mix away: %s' % sorted(c))
kmcp.text('redo'); time.sleep(0.8)
c = colours()
need(len([x for x in c if x not in (RED, BLUE)]) >= 4, 'redo brings the blend back')
# last: a slider change is an undo step of its own
ctl('Blend', 0); time.sleep(0.6)
c = colours()
need(c == {RED, BLUE}, 'Blend 0 keeps the hard switch: %s' % sorted(c))
print('TOPOGRAPHY TESTS OK' if fails == 0 else 'TOPOGRAPHY TESTS FAILED (%d)' % fails)
sys.exit(1 if fails else 0)
PYEOF
code=$?
pkill -f -- "-Dkinseam.topoRun=true"
for i in $(seq 30); do pgrep -f -- "-Dkinseam.topoRun=true" >/dev/null || break; sleep 1; done
exit $code
