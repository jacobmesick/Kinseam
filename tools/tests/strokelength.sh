#!/bin/bash
# Longest Brush Lab stroke (Performance window): at 1x a very long stroke stops drawing part way, as
# before; at a higher setting the same stroke draws to its end. The setting is kept.
# Run from the repo root after ./build.sh and ./build-module.sh modules-2.0/brushLab <run>/modules:
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python with Pillow> DISPLAY=:99 tools/tests/strokelength.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.lenRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt" "$KINSEAM_DIR/Brushes/Len Test.brush"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dalchemy.audioDemo=true -Dkinseam.lenRun=true -jar Kinseam.jar > len-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
KINSEAM_DIR="$KINSEAM_DIR" timeout 300 "$PY" - <<'PYEOF'
import sys, os, json, time, base64, io
sys.path.insert(0, 'tools/tests'); import kmcp
from PIL import Image
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
def img():
    r = kmcp.call('screenshot', format='png', max_width=800)
    return Image.open(io.BytesIO(base64.b64decode([c for c in r['content'] if c['type'] == 'image'][0]['data']))).convert('RGB')
def inked_rows(im):
    """which of the 8 passes (by height) have ink"""
    w, h = im.size
    out = []
    for k in range(8):
        y = int((0.1 + 0.1 * k) * h)
        out.append(any(max(im.getpixel((x, yy))) > 60 for x in range(int(w * 0.1), int(w * 0.9), 2) for yy in (y - 2, y, y + 2)))
    return out
# eight passes, left to right then right to left, one under the other: a very long stroke
pts = []
for k in range(8):
    y = 0.1 + 0.1 * k
    xs = (0.1, 0.9) if k % 2 == 0 else (0.9, 0.1)
    pts += [[xs[0], y], [xs[1], y]]
def perf(**a): return json.loads(kmcp.text('performance', **a))

kmcp.text('set_colors', color='#FFFFFF', background='#000000')
kmcp.text('brush_lab', action='save', name='Len Test', text='name = Len Test\nlayer = dots\nL1.spacing = 2\nL1.size = 3\nL1.scatter = 0\n')
kmcp.text('select_brush', name='Len Test')
kmcp.text('set_control', key='Brush Lab/Size', value=100)
need(perf().get('longest_stroke') == 2, 'the default is 2x: %s' % perf().get('longest_stroke'))
p = perf(longest_stroke=1)
need(p.get('longest_stroke') == 1, 'performance sets it: %s' % p.get('longest_stroke'))
kmcp.text('clear_canvas'); time.sleep(0.3)
kmcp.text('draw_stroke', points=pts, duration_ms=2500); time.sleep(1)
a = inked_rows(img())
need(a[0] and not a[7], 'at 1x the long stroke stops part way (passes drawn: %s)' % a)
perf(longest_stroke=8)
kmcp.text('clear_canvas'); time.sleep(0.3)
kmcp.text('draw_stroke', points=pts, duration_ms=2500); time.sleep(1)
b = inked_rows(img())
need(all(b), 'at 8x the same stroke draws to its end (passes drawn: %s)' % b)
perf(longest_stroke=2)
kmcp.text('brush_lab', action='delete', name='Len Test')
print('STROKE LENGTH OK' if fails == 0 else 'STROKE LENGTH FAILED (%d)' % fails)
sys.exit(1 if fails else 0)
PYEOF
code=$?
pkill -f -- "-Dkinseam.lenRun=true"
for i in $(seq 30); do pgrep -f -- "-Dkinseam.lenRun=true" >/dev/null || break; sleep 1; done
exit $code
