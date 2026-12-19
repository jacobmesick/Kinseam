#!/bin/bash
# Clips through MCP: record, fire (place, size, instant, animating), draw at the same time,
# undo, the cap of 8, clips inside Songs, Clear, and Sets carrying Clips.
# Run from the repo root after ./build.sh:
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/clips.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.clipsRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
CLIPS=$(mktemp -d)
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dkinseam.clipsRun=true -Dkinseam.clipsDir="$CLIPS" -jar Kinseam.jar > clips-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
CLIPS="$CLIPS" KINSEAM_DIR="$KINSEAM_DIR" timeout 240 "$PY" - <<'PYEOF'
import sys, json, time, os
sys.path.insert(0, 'tools/tests'); import kmcp
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
def strokes(): return json.loads(kmcp.text('kinseam_status')).get('strokes')
def clips(): return json.loads(kmcp.text('clips'))
size = json.loads(kmcp.text('canvas_size'))
W, H = [int(v) for v in size['canvas'].split('x')]

kmcp.text('clear_canvas')
kmcp.text('select_brush', name='Pulse Shapes')
kmcp.text('set_control', key='Pulse Shapes/Spin', value=80)   # turns even without music
kmcp.text('set_control', key='Pulse Shapes/Shape', value='Triangle')   # a dot looks the same turned
kmcp.text('clips', action='record')
kmcp.text('draw_stroke', points=[[0.3,0.3],[0.4,0.35],[0.5,0.3],[0.6,0.4]], duration_ms=500)
kmcp.text('draw_shape', shape='circle', x=0.45, y=0.5, size=0.12, duration_ms=500)
time.sleep(0.5)
r = kmcp.text('clips', action='stop', name='Test')
need('2 strokes' in r, 'recording two strokes saves a clip: ' + r)
c = clips()
rec = [x for x in c['clips'] if x['name'] == 'Test'][0]
need(os.path.isfile(os.path.join(os.environ['CLIPS'], 'Test.kclip')), 'the clip is a file in the Clips folder')
kmcp.text('select_brush', name='Kintsugi')

kmcp.text('clear_canvas')
need(strokes() == 0, 'a clear canvas')
kmcp.text('clips', action='fire', name='Test', x=0.3, y=0.4, size=50, speed='instant')
p = clips()['playing']
need(len(p) == 1 and p[0]['strokes'] > 0 and strokes() >= p[0]['strokes'], 'instant: the whole clip lands at once: %s' % p)
cx, cy = p[0]['x'] + p[0]['w'] / 2.0, p[0]['y'] + p[0]['h'] / 2.0
need(abs(cx - 0.3 * W) < 0.08 * W and abs(cy - 0.4 * H) < 0.08 * H, 'it lands around the spot asked for (%d,%d of %dx%d)' % (cx, cy, W, H))
need(p[0]['w'] < rec['width'] * 0.75 + 40, 'at about half its recorded size (%d vs %d)' % (p[0]['w'], rec['width']))
f1 = p[0]['fingerprint']; time.sleep(1.0); f2 = clips()['playing'][0]['fingerprint']
need(f1 != f2, 'its brush keeps animating it (Pulse Shapes)')
need(json.loads(kmcp.text('kinseam_status')).get('brush') == 'Kintsugi', 'the brush in hand stays Kintsugi')

n0 = strokes()
kmcp.text('clips', action='fire', name='Test', x=0.7, y=0.6, size=40, speed=1)
kmcp.text('draw_shape', shape='line', x=0.5, y=0.85, size=0.1, duration_ms=400)
time.sleep(2.5)
pl = clips()['playing']
need(len(pl) == 2 and pl[1]['strokes'] > 0, 'a clip drawing at 1x while a stroke is drawn by hand: both land')
need(strokes() > n0 + pl[1]['strokes'], 'and the hand-drawn stroke is there too')
before = strokes(); clip_n = pl[1]['strokes']
kmcp.text('undo')
time.sleep(0.3)
need(strokes() <= before - 1, 'undo takes the hand stroke')
kmcp.text('undo')
time.sleep(0.5)
after = strokes()
need(after <= before - 1 - clip_n + 2, 'the next undo takes the whole clip in one step (%d -> %d, clip %d)' % (before, after, clip_n))

kmcp.text('clear_canvas')
need(strokes() == 0 and clips()['animating'] == 0, 'Clear stops every clip and leaves nothing')
time.sleep(0.5)
need(strokes() == 0, 'nothing comes back after Clear')

for i in range(9):
    kmcp.text('clips', action='fire', name='Test', x=0.1 + 0.09 * i, y=0.5, size=20, speed='instant')
c = clips()
need(c['animating'] == 8, 'at most 8 animate at once: %d' % c['animating'])
kmcp.text('clear_canvas')

kmcp.text('songs', action='record')
time.sleep(0.3)
kmcp.text('clips', action='fire', name='Test', x=0.5, y=0.5, size=60, speed=4)
time.sleep(1.2)
kmcp.text('songs', action='stop_recording', title='ZZ clip song test')
kmcp.text('clear_canvas')
kmcp.text('songs', action='play', title='ZZ clip song test', start='now')
time.sleep(1.5)
pl = clips()['playing']
need(len(pl) >= 1 and pl[0]['name'] == 'Test' and strokes() > 0, 'a song fires its clip again when it plays')
kmcp.text('clips', action='record')
kmcp.text('draw_shape', shape='circle', x=0.2, y=0.7, size=0.08, duration_ms=300)
time.sleep(0.3)
r = kmcp.call('clips', action='stop', name='Test')
need(r.get('isError') and clips()['recording'], 'saving over an existing clip asks first, and keeps recording: %s' % kmcp.text('clips', action='list')[:0])
r = kmcp.text('clips', action='stop', name='Over song')
need('1 stroke' in r, 'your own stroke is recorded while a song plays: ' + r)
kmcp.text('clips', action='delete', name='Over song')
kmcp.text('songs', action='stop')
for d in ('Songs',):
    for fn in os.listdir(os.path.join(os.environ['KINSEAM_DIR'], d)):
        if fn.startswith('ZZ clip song test'): os.remove(os.path.join(os.environ['KINSEAM_DIR'], d, fn))

r = kmcp.text('sets', action='save', name='ZZ clips set test', overwrite=True)
s = json.loads(kmcp.text('sets', action='show', name='ZZ clips set test'))
need('Test.kclip' in s.get('clips', []), 'a saved set carries the clips: %s' % s.get('clips'))
need('clip' in s.get('holds', ''), 'and says so: ' + s.get('holds', ''))
os.remove(os.path.join(os.environ['CLIPS'], 'Test.kclip'))
kmcp.text('sets', action='open', name='ZZ clips set test', mode='add')
need(os.path.isfile(os.path.join(os.environ['CLIPS'], 'Test.kclip')), 'opening the set brings the clip back')
for fn in os.listdir(os.path.join(os.environ['KINSEAM_DIR'], 'Sets')):
    if fn.startswith('ZZ clips set test'): os.remove(os.path.join(os.environ['KINSEAM_DIR'], 'Sets', fn))
kmcp.text('select_brush', name='Pulse Shapes'); kmcp.text('set_control', key='Pulse Shapes/Spin', value=0)
kmcp.text('set_control', key='Pulse Shapes/Shape', value='Dot')
kmcp.text('clear_canvas')
print('CLIPS TESTS ' + ('OK' if fails == 0 else 'FAILED'))
sys.exit(1 if fails else 0)
PYEOF
code=$?
pkill -f -- "-Dkinseam.clipsRun=true"
# wait for it to close, so the next test starts on a quiet run folder and port
for i in $(seq 30); do pgrep -f -- "-Dkinseam.clipsRun=true" >/dev/null || break; sleep 1; done
rm -rf "$CLIPS"
exit $code
