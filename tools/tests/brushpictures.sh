#!/bin/bash
# Brush pictures: a Brush Lab brush gets a picture of its stroke the first time it is saved (not on
# later saves); Update picture (brush_lab action picture) remakes it and one per variation; the
# pictures show the stroke; deleting the brush deletes them.
# Run from the repo root after ./build.sh and ./build-module.sh modules-2.0/brushLab <run>/modules:
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python with Pillow> DISPLAY=:99 tools/tests/brushpictures.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.picRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt" "$KINSEAM_DIR/Brushes/Pic Test.brush" "$KINSEAM_DIR/Brushes/Pictures/Pic Test"*
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dalchemy.audioDemo=true -Dkinseam.picRun=true -jar Kinseam.jar > pic-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
KINSEAM_DIR="$KINSEAM_DIR" timeout 300 "$PY" - <<'PYEOF'
import sys, os, json, time
sys.path.insert(0, 'tools/tests'); import kmcp
from PIL import Image
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
P = os.path.join(os.environ['KINSEAM_DIR'], 'Brushes', 'Pictures')
base, up = os.path.join(P, 'Pic Test.png'), os.path.join(P, 'Pic Test [Up].png')
def inked(f):
    im = Image.open(f).convert('RGB'); w, h = im.size
    return sum(1 for x in range(0, w, 2) for y in range(0, h, 2) if max(im.getpixel((x, y))) > 120)
text = 'name = Pic Test\nlayer = ribbon\nL1.width = 8\n'
kmcp.text('set_colors', second_color='#3366CC')
second = lambda: json.loads(kmcp.text('kinseam_status')).get('second_color', '').upper()
before = second()
kmcp.text('brush_lab', action='save', name='Pic Test', text=text)
time.sleep(1.5)
need(os.path.isfile(base), 'the first save makes a picture')
if os.path.isfile(base):
    need(inked(base) > 30, 'it shows the stroke (%d inked samples)' % inked(base))
    t0 = os.path.getmtime(base)
    time.sleep(1.1)
    kmcp.text('brush_lab', action='save', name='Pic Test', text=text + 'variation = Up\n[Up] L1.width = 30\n')
    time.sleep(1.5)
    need(os.path.getmtime(base) == t0, 'a later save leaves the picture alone')
    need(not os.path.isfile(up), 'and makes no variation picture by itself')
    r = kmcp.text('brush_lab', action='picture', name='Pic Test')
    time.sleep(0.5)
    need(os.path.getmtime(base) > t0 and os.path.isfile(up), 'Update picture remakes it and one per variation: %s' % r)
    if os.path.isfile(up):
        need(inked(up) > inked(base), 'the variation\'s picture shows its own stroke (wider: %d > %d)' % (inked(up), inked(base)))
kmcp.text('set_colors', color='#E03020')
if os.path.isfile(base):
    kmcp.text('brush_lab', action='picture', name='Pic Test'); time.sleep(0.5)
    im = Image.open(base).convert('RGB'); red = sum(1 for p in im.getdata() if abs(p[0] - 0xE0) + abs(p[1] - 0x30) + abs(p[2] - 0x20) < 12)
    need(red > 100, 'and it is in the colour you draw with (%d red)' % red)
need(second() == before == '#3366CC', 'drawing pictures leaves your Secondary colour alone (%s, was %s)' % (second(), before))
kmcp.text('brush_lab', action='delete', name='Pic Test')
time.sleep(0.5)
need(not os.path.isfile(base) and not os.path.isfile(up), 'deleting the brush deletes its pictures')
print('BRUSH PICTURES OK' if fails == 0 else 'BRUSH PICTURES FAILED (%d)' % fails)
sys.exit(1 if fails else 0)
PYEOF
code=$?
pkill -f -- "-Dkinseam.picRun=true"
for i in $(seq 30); do pgrep -f -- "-Dkinseam.picRun=true" >/dev/null || break; sleep 1; done
exit $code
