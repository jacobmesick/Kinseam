#!/bin/bash
# Tessellation through MCP: with Grid on, strokes share one canvas grid and fill in each other's
# empty cells (the same stroke twice adds nothing; crossing strokes share the crossing); with Grid
# off each stroke is its own; undo frees the cells; all twelve tilings draw.
# Run from the repo root after ./build.sh and ./build-module.sh modules-2.0/tessellation <run>/modules:
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/tessellation.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.tessRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dkinseam.tessRun=true -jar Kinseam.jar > tess-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
KINSEAM_DIR="$KINSEAM_DIR" timeout 300 "$PY" - <<'PYEOF'
import sys, json, time
sys.path.insert(0, 'tools/tests'); import kmcp
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
def shapes(): return json.loads(kmcp.text('kinseam_status')).get('strokes')
def ctl(k, v): return kmcp.call('set_control', key='Tessellation/' + k, value=v)
A = [[0.15, 0.5], [0.5, 0.52], [0.85, 0.5]]
B = [[0.5, 0.15], [0.48, 0.5], [0.5, 0.85]]
def draw(p):
    kmcp.text('draw_stroke', points=p, duration_ms=500); time.sleep(0.4)

kmcp.text('select_brush', name='Tessellation')
ctls = json.loads(kmcp.text('list_controls', brush='Tessellation'))
keys = {c['key']: c for c in ctls}
need('Tessellation/Grid' in keys, 'a Grid switch')
tl = keys.get('Tessellation/Tiles', {}).get('choices', [])
need(len(tl) == 12 and tl[:4] == ['Triangles', 'Squares', 'Hexagons', 'Diamonds'], 'twelve tilings, the old four first: %s' % tl)
r = ctl('Grid', True)
ctl('Tiles', 'Hexagons'); ctl('Size', 22); ctl('Width', 120); ctl('Angle', 0)

kmcp.text('clear_canvas'); draw(A); nA = shapes()
kmcp.text('clear_canvas'); draw(B); nB = shapes()
need(nA > 20 and nB > 20, 'each stroke lays tiles (%d, %d)' % (nA, nB))
kmcp.text('clear_canvas'); draw(A); draw(A)
need(shapes() == nA, 'Grid on: the same stroke again adds no tiles (%d vs %d)' % (shapes(), nA))
kmcp.text('clear_canvas'); draw(A); draw(B); nAB = shapes()
need(nAB < nA + nB - 5, 'Grid on: crossing strokes share the crossing (%d < %d)' % (nAB, nA + nB))
kmcp.text('clear_canvas'); draw(A)
kmcp.text('clear_canvas'); draw(A); kmcp.text('undo'); time.sleep(0.3); draw(A)
need(shapes() == nA, 'undo frees the cells for the next stroke (%d vs %d)' % (shapes(), nA))
kmcp.text('clear_canvas'); draw(A); ctl('Size', 30); draw(A)
need(shapes() > nA + 10, 'a different Size makes its own grid (%d)' % shapes())
ctl('Size', 22)
ctl('Grid', False)
kmcp.text('clear_canvas'); draw(A); oA = shapes()
kmcp.text('clear_canvas'); draw(B); oB = shapes()
kmcp.text('clear_canvas'); draw(A); draw(B)
need(shapes() == oA + oB, 'Grid off: each stroke is its own (%d vs %d)' % (shapes(), oA + oB))
kmcp.text('clear_canvas'); draw(A); draw(A)
need(shapes() == 2 * oA, 'Grid off: the same stroke twice lays its tiles twice, as before (%d)' % shapes())
ctl('Grid', True)
for t in tl:
    ctl('Tiles', t); kmcp.text('clear_canvas'); draw(A)
    need(shapes() > 5, '%s draws (%d tiles)' % (t, shapes()))
ctl('Tiles', 'Hexagons')
kmcp.text('clear_canvas'); draw(A); before = shapes()
sz = json.loads(kmcp.text('canvas_size'))['canvas']
w, h = [int(v) for v in sz.split('x')]
kmcp.text('canvas_size', width=w - 37, height=h - 23)   # the window changes size
pts = [[x * w / (w - 37.0), y * h / (h - 23.0)] for x, y in A]   # the same place on screen
draw(pts)
need(shapes() == before, 'after the canvas changes size, strokes still merge with the ones there (%d vs %d)' % (shapes(), before))
kmcp.text('canvas_size', fit=True)
kmcp.text('clear_canvas')
print('TESSELLATION TESTS ' + ('OK' if fails == 0 else 'FAILED'))
sys.exit(1 if fails else 0)
PYEOF
code=$?
pkill -f -- "-Dkinseam.tessRun=true"
exit $code
