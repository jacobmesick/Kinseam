#!/bin/bash
# The Vine brush through MCP, on the demo loop with breaks (8 s of music, 8 s almost silent; a
# drop when the music comes back): it grows along the stroke after the pen lifts; petals fall
# on the drop; it wilts brown in the quiet and greens again with the music; undo takes it away;
# the frame rate holds with a dozen vines.
# Run from the repo root after ./build.sh and ./build-module.sh modules-2.0/vine <run>/modules:
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python with Pillow> DISPLAY=:99 tools/tests/vine.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.vineRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dalchemy.audioDemo=true -Dalchemy.audioDemoBreak=8,8 -Dkinseam.vineRun=true -jar Kinseam.jar > vine-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
KINSEAM_DIR="$KINSEAM_DIR" timeout 300 "$PY" - <<'PYEOF'
import sys, json, time, base64, io
sys.path.insert(0, 'tools/tests'); import kmcp
from PIL import Image
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
def img():
    r = kmcp.call('screenshot', format='png', max_width=640)
    return Image.open(io.BytesIO(base64.b64decode([c for c in r['content'] if c['type'] == 'image'][0]['data']))).convert('RGB')
def count(im, test, box=None):
    w, h = im.size
    x0, y0, x1, y1 = box or (0, 0, 1, 1)
    n = 0
    for y in range(int(y0 * h), int(y1 * h), 2):
        for x in range(int(x0 * w), int(x1 * w), 2):
            if test(im.getpixel((x, y))): n += 1
    return n
ink = lambda p: max(p) > 40
green = lambda p: p[1] > p[0] + 25 and p[1] > p[2] + 10
pink = lambda p: p[0] > 180 and p[2] > 110 and p[1] < 170
def status(): return json.loads(kmcp.text('audio_status'))
def loud(want, limit=25):
    t = time.time()
    while time.time() - t < limit and (status()['level'] >= 0.03) != want: time.sleep(0.2)

need('Vine' in kmcp.text('list_brushes'), 'Vine is in the brush list')
kmcp.text('clear_canvas')
kmcp.text('select_brush', name='Vine')
kmcp.text('set_colors', color='#F07AAE', background='#000000')
for k, v in [('Vine/Grow', 30), ('Vine/Flowers', 100), ('Vine/Shed', 100), ('Vine/Wilt', 100), ('Vine/Colours', 'Garden')]:
    kmcp.text('set_control', key=k, value=v)
# it grows along the stroke after the pen lifts
loud(True)
kmcp.text('draw_stroke', points=[[0.08, 0.3], [0.5, 0.3], [0.92, 0.3]], duration_ms=250); time.sleep(0.3)
far0 = count(img(), ink, (0.2, 0.15, 0.5, 0.5))
time.sleep(3.5)
far1 = count(img(), ink, (0.2, 0.15, 0.5, 0.5))
need(far1 > far0 + 20, 'the vine grows along the stroke after the pen lifts (%d -> %d)' % (far0, far1))
kmcp.text('set_control', key='Vine/Grow', value=100)
kmcp.text('draw_stroke', points=[[0.08, 0.6], [0.5, 0.6], [0.92, 0.6]], duration_ms=250); time.sleep(1.5)
# petals fall on the drop: pink below the top vine, where none was
d0 = status()['drops']
loud(False)
t = time.time()
while status()['drops'] == d0 and time.time() - t < 30: time.sleep(0.05)
need(status()['drops'] > d0, 'a drop came')
time.sleep(0.25)
before = count(img(), pink, (0, 0.42, 1, 0.52))
time.sleep(1.5)
after = count(img(), pink, (0, 0.42, 1, 0.52))
need(after > before + 3, 'petals fall from the flowers on the drop (%d -> %d)' % (before, after))
# green with the music, brown in the quiet, green again
time.sleep(3)
g_music = count(img(), green)
loud(False); time.sleep(5.5)
g_quiet = count(img(), green)
need(g_quiet < g_music * 0.5, 'it wilts in the quiet (green %d -> %d)' % (g_music, g_quiet))
loud(True); time.sleep(4)
g_back = count(img(), green)
need(g_back > g_quiet * 1.5, 'and greens again with the music (%d)' % g_back)
# undo takes the last vine away
n = json.loads(kmcp.text('performance'))['strokes']
kmcp.text('undo'); time.sleep(0.5)
need(json.loads(kmcp.text('performance'))['strokes'] < n, 'undo removes a vine')
# a dozen vines: the frame rate holds
for i in range(12):
    y = 0.1 + i * 0.07
    kmcp.text('draw_stroke', points=[[0.05, y], [0.35, y + 0.05], [0.65, y - 0.03], [0.95, y + 0.02]], duration_ms=200)
time.sleep(4)
fps = json.loads(kmcp.text('performance')).get('fps', 0)
need(fps >= 40, 'a dozen vines keep the frame rate (%s fps)' % fps)
kmcp.text('clear_canvas')
print('VINE TESTS ' + ('OK' if fails == 0 else 'FAILED'))
sys.exit(1 if fails else 0)
PYEOF
code=$?
grep -q "Exception" "$KINSEAM_DIR/vine-run.log" && { echo "FAIL exceptions in the log:"; grep -m3 -A3 "Exception" "$KINSEAM_DIR/vine-run.log"; code=1; }
pkill -f -- "-Dkinseam.vineRun=true"
# wait for it to close, so the next test starts on a quiet run folder and port
for i in $(seq 30); do pgrep -f -- "-Dkinseam.vineRun=true" >/dev/null || break; sleep 1; done
exit $code
