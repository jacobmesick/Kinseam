#!/bin/bash
# Living SVG through MCP: export a drawing, open it finished and drawn again, save it again,
# undo, Clear, an ordinary SVG and a brush this Kinseam doesn't have.
# Run from the repo root after ./build.sh:
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/living.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.livingRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
OUT=$(mktemp -d)
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dkinseam.livingRun=true -jar Kinseam.jar > living-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
OUT="$OUT" KINSEAM_DIR="$KINSEAM_DIR" timeout 240 "$PY" - <<'PYEOF'
import sys, json, time, os, base64, gzip
import xml.etree.ElementTree as ET
sys.path.insert(0, 'tools/tests'); import kmcp
OUT = os.environ['OUT']
NS = '{urn:kinseam:living}drawing'
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
def strokes(): return json.loads(kmcp.text('kinseam_status')).get('strokes')
def save(n):
    p = os.path.join(OUT, n); kmcp.text('canvas_file', action='export_vector', path=p); return p
def rec(p): return gzip.decompress(base64.b64decode(ET.parse(p).getroot().find('.//' + NS).text)).decode().splitlines()
def lines(t, k): return [l for l in t if l.startswith(k + '=')]
def open_it(p, way): return kmcp.text('canvas_file', action='open_living', path=p, way=way)
def playing(): return json.loads(kmcp.text('canvas_file', action='living'))['playing']

kmcp.text('clear_canvas')
kmcp.text('brush_lab', action='use', name='Pulse Lines')
for y in (.3, .5, .7):
    kmcp.text('draw_shape', shape='wave', x=.5, y=y, size=.2, duration_ms=300)
kmcp.text('undo'); time.sleep(.5)
p = save('a.svg'); t = rec(p)
need(len(lines(t, 'stroke')) == 2, 'two strokes in the file, not the undone one')
need(len(lines(t, 'recipe')) >= 1 and len(lines(t, 'seed')) == 2 and len(lines(t, 'pen')) > 0, 'with the brush, the seeds and the pen')
n = strokes()
kmcp.text('clear_canvas'); kmcp.text('select_brush', name='Shapes')
open_it(p, 'finished'); time.sleep(1)
need(strokes() == n and playing()[0]['strokes'] == 2, 'opened finished: the same shapes (%d)' % strokes())
need(json.loads(kmcp.text('kinseam_status')).get('brush') == 'Shapes', 'the brush in hand stays Shapes')
t2 = rec(save('b.svg'))
need(all(lines(t, k) == lines(t2, k) for k in ('pen', 'recipe', 'seed')), 'saved again: the same pen, brush and seeds')
kmcp.text('undo'); need(strokes() == 0, 'one undo takes the drawing off')
kmcp.text('redo'); need(strokes() == n, 'redo puts it back')
kmcp.text('clear_canvas'); open_it(p, 'redraw'); time.sleep(.2)
early = strokes(); time.sleep(6)
need(early < n and strokes() == n, 'drawn again: stroke by stroke (%d, then %d)' % (early, strokes()))
open_it(p, 'redraw'); kmcp.text('clear_canvas'); time.sleep(.7)
need(strokes() == 0 and not playing(), 'Clear stops one being drawn')
q = os.path.join(OUT, 'plain.svg'); open(q, 'w').write('<svg xmlns="http://www.w3.org/2000/svg"><path d="M0 0L9 9"/></svg>')
need('only the picture' in open_it(q, 'finished') and strokes() == 0, 'an ordinary SVG: says it holds only the picture')
r = ET.parse(p); e = r.getroot().find('.//' + NS)
e.text = base64.b64encode(gzip.compress(('\n'.join(t) + '\n').replace('stroke=Brush Lab', 'stroke=Not Here').encode())).decode()
q = os.path.join(OUT, 'missing.svg'); r.write(q); open_it(q, 'finished'); time.sleep(.5)
need(strokes() > 0, 'a brush this Kinseam lacks: its shapes stand still')
kmcp.text('clear_canvas')
print('LIVING PASS' if fails == 0 else 'LIVING FAIL %d' % fails)
sys.exit(1 if fails else 0)
PYEOF
code=$?
pkill -f -- "-Dkinseam.livingRun=true"
# wait for it to close, so the next test starts on a quiet run folder and port
for i in $(seq 30); do pgrep -f -- "-Dkinseam.livingRun=true" >/dev/null || break; sleep 1; done
rm -rf "$OUT"
exit $code
