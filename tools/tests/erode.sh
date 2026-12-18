#!/bin/bash
# Erode through MCP: ink wears away and the stroke leaves the canvas; turning Erode off gives a
# stroke back whole; frozen lines break up; the frame rate holds with a dozen strokes eroding.
# Run from the repo root after ./build.sh and ./build-module.sh modules-2.0/erode <run>/modules:
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python with Pillow> DISPLAY=:99 tools/tests/erode.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.erodeRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dalchemy.audioDemo=true -Dkinseam.erodeRun=true -jar Kinseam.jar > erode-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
KINSEAM_DIR="$KINSEAM_DIR" timeout 180 "$PY" - <<'PYEOF'
import sys, json, time, base64, io
sys.path.insert(0, 'tools/tests'); import kmcp
from PIL import Image
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
def ink():
    r = kmcp.call('screenshot')
    im = Image.open(io.BytesIO(base64.b64decode([c for c in r['content'] if c['type'] == 'image'][0]['data']))).convert('RGB')
    bg = im.getpixel((2, 2))
    return sum(1 for p in im.getdata() if sum(abs(a - b) for a, b in zip(p, bg)) > 60)
def strokes():
    return json.loads(kmcp.text('performance'))['strokes']
need('on' in kmcp.text('set_affect', name='Erode', on=True), 'Erode turns on')
kmcp.text('set_control', key='Erode/Kick', value=0)
kmcp.text('set_control', key='Erode/Life', value=2)
# 1. a filled circle wears away, then leaves (2 bars at the demo loop's 128 BPM = 3.75 s)
kmcp.text('clear_canvas')
kmcp.text('select_brush', name='Texture Fill')
kmcp.text('draw_shape', shape='circle', x=0.5, y=0.5, size=0.3); time.sleep(0.3)
a = ink(); time.sleep(1.8); b = ink()
need(b < a * 0.97, 'the circle has lost ink half way: %d -> %d' % (a, b))
time.sleep(3.0)
need(ink() == 0 and strokes() == 0, 'after its life it has left the canvas')
# 2. turning Erode off brings a half-eroded stroke back whole
kmcp.text('set_control', key='Erode/Life', value=8)
kmcp.text('draw_shape', shape='circle', x=0.5, y=0.5, size=0.3); time.sleep(0.3)
a = ink(); time.sleep(8.0); b = ink()
kmcp.text('set_affect', name='Erode', on=False); time.sleep(0.5)
c = ink()
need(b < a and abs(c - a) < a * 0.01, 'off gives it back whole: %d -> %d -> %d' % (a, b, c))
kmcp.text('set_affect', name='Erode', on=True)
# 3. a line brush's strokes break up once frozen
kmcp.text('clear_canvas')
kmcp.text('set_control', key='Erode/Life', value=2)
kmcp.text('select_brush', name='Circuit Trace')
kmcp.text('draw_shape', shape='circle', x=0.5, y=0.5, size=0.3); time.sleep(0.3)
time.sleep(0.3); kmcp.text('freeze')
a = ink(); time.sleep(2.5); b = ink()
need(b < a * 0.7, 'frozen lines break up and thin: %d -> %d' % (a, b))
# 4. a dozen eroding strokes keep the frame rate
kmcp.text('clear_canvas')
kmcp.text('set_control', key='Erode/Life', value=16)
kmcp.text('select_brush', name='Texture Fill')
for i in range(12):
    kmcp.text('draw_shape', shape='circle', x=0.15 + 0.07 * i, y=0.3 + 0.03 * (i % 4), size=0.12)
time.sleep(4)
p = json.loads(kmcp.text('performance'))
need(p['clock_fps'] > 30, 'clock keeps up with 12 eroding strokes: %s fps' % p['clock_fps'])
kmcp.text('clear_canvas')
kmcp.text('set_affect', name='Erode', on=False)
# 5. Everything: strokes drawn before Erode was on wear away too
kmcp.text('set_control', key='Erode/Life', value=2)
kmcp.text('draw_shape', shape='circle', x=0.5, y=0.5, size=0.3); time.sleep(0.5)
a = ink()
kmcp.text('set_affect', name='Erode', on=True)
kmcp.text('set_control', key='Erode/Erode', value='Everything')
time.sleep(5.0)
need(a > 0 and ink() == 0, 'Everything wears away what was already there: %d -> %d' % (a, ink()))
kmcp.text('set_control', key='Erode/Erode', value='New strokes')
kmcp.text('set_affect', name='Erode', on=False)
print('ERODE TESTS ' + ('OK' if fails == 0 else 'FAILED'))
sys.exit(1 if fails else 0)
PYEOF
code=$?
pkill -f -- "-Dkinseam.erodeRun=true"
exit $code
