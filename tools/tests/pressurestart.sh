#!/bin/bash
# Brush Lab and a pen tablet: a stroke wired to Pressure starts at the pen's real pressure, not with a
# big first mark (a tablet reports no pressure yet as it touches down); a quick tap gets the middle size;
# the mouse still draws full size.
# Run from the repo root after ./build.sh and ./build-module.sh modules-2.0/brushLab <run>/modules:
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python with Pillow> DISPLAY=:99 tools/tests/pressurestart.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.pressRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt" "$KINSEAM_DIR/Brushes/Press Test.brush"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dalchemy.audioDemo=true -Dkinseam.pressRun=true -jar Kinseam.jar > press-run.log 2>&1 &)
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

kmcp.text('set_colors', color='#FFFFFF', background='#000000')
kmcp.text('brush_lab', action='save', name='Press Test', text='name = Press Test\nlayer = dots\nL1.spacing = 3\nL1.size = 6\n'
          'L1.scatter = 0\nwire = L1.size <- Pressure, straight, 1 .. 4, ink\n')
kmcp.text('select_brush', name='Press Test')
kmcp.text('set_control', key='Brush Lab/Size', value=100)
line = [[0.5, 0.2, 0.3], [0.5, 0.8, 0.3]]

fresh(); draw(line, 'stylus')
ws = widths(img())
need(len(ws) > 50, 'the stylus stroke drew (%d rows)' % len(ws))
if ws:
    mid = sorted(w for y, w in ws)[len(ws) // 2]
    top = max(w for y, w in ws[:12])
    need(top <= mid * 1.35, 'a stylus stroke starts at its pressure, no big first mark (top %d, middle %d)' % (top, mid))

fresh(); draw([[0.5, 0.2, 0], [0.5, 0.8, 0]], 'mouse')   # a mouse has no pressure
wm = widths(img())
if wm and ws:
    mm = sorted(w for y, w in wm)[len(wm) // 2]
    need(mm > mid * 1.5, 'the mouse (no pressure) still draws full size (%d vs stylus %d)' % (mm, mid))

fresh(); draw([[0.5, 0.5, 0.3]], 'stylus', ms=0)
wt = widths(img())
need(len(wt) > 0, 'a quick stylus tap still leaves a mark (%d rows)' % len(wt))

kmcp.text('brush_lab', action='delete', name='Press Test')
print('PRESSURE START OK' if fails == 0 else 'PRESSURE START FAILED (%d)' % fails)
sys.exit(1 if fails else 0)
PYEOF
code=$?
pkill -f -- "-Dkinseam.pressRun=true"
for i in $(seq 30); do pgrep -f -- "-Dkinseam.pressRun=true" >/dev/null || break; sleep 1; done
exit $code
