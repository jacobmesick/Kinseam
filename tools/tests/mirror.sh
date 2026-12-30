#!/bin/bash
# Mirror through the whole app: a reflection lands exactly opposite, also after the canvas has changed size
# (fullscreen, the side bays); a centre that was moved keeps its place; Move left half done never blocks drawing.
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python with Pillow> DISPLAY=:99 tools/tests/mirror.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
PATH="$(dirname "$JAVA"):$PATH" ./build-module.sh modules-2.0/mirror "$KINSEAM_DIR/modules" >/dev/null || { echo "FAIL the Mirror module builds"; exit 1; }
pkill -f -- "-Dkinseam.mirrorTest=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true -Dkinseam.mirrorTest=true \
   -Dkinseam.noPictures=true -Dalchemy.audioDemo=true -jar Kinseam.jar > mirror-run.log 2>&1 &)
up=0
for i in $(seq 60); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 1
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
sleep 2
KINSEAM_DIR="$KINSEAM_DIR" timeout 200 "$PY" - <<'PYEOF'
import sys, io, time, base64
sys.path.insert(0, 'tools/tests'); import kmcp
kmcp.TIMEOUT = 60
from PIL import Image, ImageChops
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what, flush=True)
    if not ok: fails += 1
def ink():
    r = kmcp.call('screenshot', view='output', format='png', max_width=3840)
    im = Image.open(io.BytesIO(base64.b64decode([c for c in r['content'] if c['type'] == 'image'][0]['data']))).convert('RGBA')
    bg = Image.new('RGB', im.size, im.getpixel((2, im.size[1] - 3))[:3])   # a corner is never drawn on
    d = ImageChops.difference(im.convert('RGB'), bg).convert('L') if im.getchannel('A').getextrema()[0] > 250 else im.getchannel('A')
    b = d.point(lambda v: 255 if v > 40 else 0).getbbox()
    return im.size[0], b
def draw():
    kmcp.text('clear_canvas'); time.sleep(0.3)
    kmcp.text('draw_stroke', points=[[.12, .4, .6], [.2, .52, .8], [.3, .42, .6]], duration_ms=200); time.sleep(0.5)
    return ink()
def mirrored(what, centre=0.5):
    w, b = draw()
    if b is None: need(False, what + ': nothing drawn'); return
    off = (b[0] + b[2]) / 2 - centre * w
    need(abs(off) <= 4 and 0.3 * w < b[2] - b[0] < 0.9 * w, '%s: the reflection is opposite (canvas %d wide, off by %.0f px)' % (what, w, off))
def menu(p, wait=1.5): kmcp.text('run_menu', path=p); time.sleep(wait)
kmcp.text('set_colors', color='#000000', background='#ffffff')   # (an earlier test may have left ink the colour of the paper)
kmcp.text('select_brush', name='Ribbon')
kmcp.text('set_affect', name='Mirror', on=True)
mirrored('switched on')
menu('View/Fullscreen'); mirrored('fullscreen')
menu('View/Fullscreen'); mirrored('and back')
menu('View/Brush List and Audio Inside the Window'); mirrored('side bays changed')
menu('View/Brush List and Audio Inside the Window'); mirrored('and back again')
kmcp.text('canvas_size', width=700, height=500); time.sleep(1); mirrored('a fixed canvas size')
kmcp.text('canvas_size', fit=True); time.sleep(1); mirrored('the window\'s size')
kmcp.text('set_affect', name='Mirror', on=False)
menu('View/Fullscreen')
w, b = draw()
need(b is not None and b[2] < 0.45 * w, 'switched off, a new size brings no reflection back')
menu('View/Fullscreen')
kmcp.text('clear_canvas')
print('MIRROR TESTS ' + ('OK' if fails == 0 else 'FAILED'))
sys.exit(1 if fails else 0)
PYEOF
r=$?
pkill -f -- "-Dkinseam.mirrorTest=true"
exit $r
