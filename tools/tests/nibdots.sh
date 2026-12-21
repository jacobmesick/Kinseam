#!/bin/bash
# Dot nibs: a Brush Lab Dots layer draws its drawn nib instead of round dots; a variation can change it;
# a nib of two shapes takes turns. Run from the repo root after ./build.sh and ./build-module.sh
# modules-2.0/brushLab <run>/modules:
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python with Pillow> DISPLAY=:99 tools/tests/nibdots.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.nibRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt" "$KINSEAM_DIR/Brushes/Bulb Test.brush"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dalchemy.audioDemo=true -Dkinseam.nibRun=true -jar Kinseam.jar > nib-run.log 2>&1 &)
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
def widths(im):
    """ink width of each row of a vertical stroke, top to bottom (rows with no ink left out)"""
    w, h = im.size
    out = []
    for y in range(h):
        xs = [x for x in range(w) if max(im.getpixel((x, y))) > 60]
        if xs:
            out.append((y, max(xs) - min(xs) + 1))
    return out
def fresh(): kmcp.text('clear_canvas'); time.sleep(0.3)
def draw(pts, pen, ms=600):
    kmcp.text('draw_stroke', points=pts, pen=pen, duration_ms=ms); time.sleep(0.8)

def ink(im):
    w, h = im.size
    return sum(1 for x in range(0, w, 2) for y in range(0, h, 2) if max(im.getpixel((x, y))) > 60)
kmcp.text('set_colors', color='#FFFFFF', background='#000000')
BAR = 'M -0.5 -0.04 L 0.5 -0.04 L 0.5 0.04 L -0.5 0.04 Z'
SQUARE = 'M -0.5 -0.5 L 0.5 -0.5 L 0.5 0.5 L -0.5 0.5 Z'
kmcp.text('brush_lab', action='save', name='Nib Test', text='name = Nib Test\nlayer = dots\nL1.size = 30\nL1.spacing = 40\n'
          'variation = Bar\n[Bar] L1.nib = ' + BAR + '\nvariation = Square\n[Square] L1.nib = ' + SQUARE + '\n'
          'variation = Both\n[Both] L1.nib = ' + BAR + '|' + SQUARE + '\n')
kmcp.text('set_control', key='Brush Lab/Size', value=100)
line = [[0.2, 0.5], [0.8, 0.5]]
got = {}
for v in ['', 'Bar', 'Square', 'Both']:
    kmcp.text('select_brush', name='Nib Test', variation=v) if v else kmcp.text('select_brush', name='Nib Test')
    fresh(); draw(line, 'mouse')
    got[v] = ink(img())
print(got)
need(got[''] > 50, 'round dots draw (%d)' % got[''])
need(got['Bar'] < got[''] * 0.4, 'a thin-bar nib leaves far less ink than round dots (%d vs %d)' % (got['Bar'], got['']))
need(got['Square'] > got[''] * 1.1, 'a square nib leaves more ink than round dots (%d vs %d)' % (got['Square'], got['']))
need(got['Bar'] * 1.2 < got['Both'] < got['Square'], 'a two-shape nib takes turns: between the two (%d)' % got['Both'])
kmcp.text('brush_lab', action='delete', name='Nib Test')
print('DOT NIBS OK' if fails == 0 else 'DOT NIBS FAILED (%d)' % fails)
sys.exit(1 if fails else 0)
PYEOF
code=$?
pkill -f -- "-Dkinseam.nibRun=true"
for i in $(seq 30); do pgrep -f -- "-Dkinseam.nibRun=true" >/dev/null || break; sleep 1; done
exit $code
