#!/bin/bash
# Replay buffer: record the output with the music, save the last seconds as MP4s shaped for social media
# (Fit pads with the background colour, Crop fills), with and without sound. Needs ffmpeg and ffprobe.
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python with Pillow> DISPLAY=:99 [FFMPEG=<an ffmpeg to use>] tools/tests/replay.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.replayRun=true"; sleep 1
OUT=$(mktemp -d)
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dalchemy.audioDemo=true -Dkinseam.replayRun=true -Dkinseam.replayDebug=true -Dkinseam.replayDir="$OUT" ${FFMPEG:+-Dkinseam.ffmpeg=$FFMPEG} -jar Kinseam.jar > replay-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
OUT="$OUT" KINSEAM_DIR="$KINSEAM_DIR" timeout 600 "$PY" - <<'PYEOF'
import sys, os, json, time, subprocess, threading
sys.path.insert(0, 'tools/tests'); import kmcp
kmcp.TIMEOUT = 300   # a save makes the MP4 before it answers
from PIL import Image
OUT = os.environ['OUT']
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what, flush=True)
    if not ok: fails += 1
def probe(f):
    r = subprocess.run(['ffprobe', '-v', 'error', '-show_streams', '-show_format', '-of', 'json', f], capture_output=True, text=True)
    return json.loads(r.stdout)
def frame(f, t):
    p = os.path.join(OUT, 'f.png')
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-ss', str(t), '-i', f, '-frames:v', '1', p], check=True)
    return Image.open(p).convert('RGB')
def loudness(f):
    r = subprocess.run(['ffmpeg', '-v', 'info', '-i', f, '-af', 'volumedetect', '-f', 'null', '-'], capture_output=True, text=True)
    for l in r.stderr.splitlines():
        if 'mean_volume' in l:
            return float(l.split('mean_volume:')[1].split('dB')[0])
    return -999
st = kmcp.obj('replay', action='status')
need(st['on'] is False and st['ffmpeg'] is True, 'starts off; ffmpeg found')
menu = kmcp.text('list_menu', filter='Replay')
need('Output/Replay Buffer' in menu and 'Output/Save Replay' in menu and 'Output/Save Replay As...' in menu, 'the Output menu has Replay Buffer, Save Replay, Save Replay As...')
need('Brushes/Gesture Clips...' in kmcp.text('list_menu', filter='Clips'), 'Clips... is now Gesture Clips... (it records strokes, not video)')
kmcp.text('run_menu', path='Session/Replay Buffer')
for i in range(40):
    if kmcp.obj('replay', action='status')['on']: break
    time.sleep(0.5)
need(kmcp.obj('replay', action='status')['on'] is True, 'Session > Replay Buffer turns it on')
time.sleep(6)
before = set(os.listdir(OUT))
kmcp.text('run_menu', path='Session/Save Replay')
made = []
for i in range(120):
    made = [f for f in os.listdir(OUT) if f.endswith('.mp4') and f not in before]
    if made and os.path.getsize(os.path.join(OUT, made[0])) > 0 and 'moov' in open(os.path.join(OUT, made[0]), 'rb').read(200000).decode('latin-1'): break
    time.sleep(0.5)
time.sleep(1)
need(len(made) == 1 and made[0].endswith('9x16.mp4'), 'Session > Save Replay saves with the kept choices (Vertical): %s' % made)
kmcp.text('run_menu', path='Session/Replay Buffer')
for i in range(20):
    if not kmcp.obj('replay', action='status')['on']: break
    time.sleep(0.5)
need(kmcp.obj('replay', action='status')['on'] is False, 'and Replay Buffer again turns it off')
for f in made: os.remove(os.path.join(OUT, f))
need('needs ffmpeg' not in kmcp.text('replay', action='save').lower() and 'off' in kmcp.text('replay', action='save').lower(), 'saving while off says to turn it on')
kmcp.text('set_colors', color='#FFFFFF', background='#203040')
kmcp.text('select_brush', name='Shapes')
kmcp.text('set_pen', line_width=8, style='stroke')   # a hairline fades away in a 1080 video
kmcp.text('clear_canvas')
fps0 = kmcp.obj('performance').get('fps', 0) if kmcp.text('performance').startswith('{') else 0
t = kmcp.text('replay', action='start')
need(kmcp.obj('replay', action='status')['on'] is True, 'the buffer turns on: ' + t[:80])
# draw for a while: strokes across the middle
stop = [False]
def scribble():
    k = 0
    while not stop[0]:
        y = 0.3 + 0.4 * ((k * 37) % 10) / 10
        kmcp.text('draw_stroke', points=[[0.1, y], [0.5, y + 0.1], [0.9, y]], pen='mouse', duration_ms=500)
        k += 1
        time.sleep(0.3)
th = threading.Thread(target=scribble); th.start()
time.sleep(12)
perf = kmcp.text('performance')
print('performance while recording:', perf[:200])
st = kmcp.obj('replay', action='status')
need(10 <= st['kept_seconds'] <= 14, 'it counts the seconds kept (%d)' % st['kept_seconds'])
r = kmcp.obj('replay', action='save', seconds=15, format='vertical', quality='high', fit=True, sound=True)
f1 = r['file']
need(os.path.isfile(f1) and f1.endswith('9x16.mp4') and os.path.dirname(f1) == OUT, 'a vertical clip is saved in the folder: ' + os.path.basename(f1))
need('Only' in r['note'], 'asked for 15 s with 12 kept: says so (' + r['note'] + ')')
p = probe(f1)
v = [s for s in p['streams'] if s['codec_type'] == 'video'][0]
a = [s for s in p['streams'] if s['codec_type'] == 'audio']
need(v['codec_name'] == 'h264' and v['width'] == 1080 and v['height'] == 1920 and v['pix_fmt'] == 'yuv420p', 'H.264 1080x1920 yuv420p')
need(len(a) == 1 and a[0]['codec_name'] == 'aac', 'AAC sound')
dur = float(p['format']['duration'])
need(10 <= dur <= 14.5, 'about the 12 s kept (%.2f s)' % dur)
need(len(a) == 1 and abs(float(a[0]['duration']) - float(v['duration'])) < 0.15, 'the sound is as long as the picture (%s vs %s)' % (a[0]['duration'] if a else '-', v['duration']))
need(loudness(f1) > -50, 'the sound is the music, not silence (%.1f dB)' % loudness(f1))
im = frame(f1, dur - 1)
top, mid = im.getpixel((540, 60)), im.getpixel((540, 960))
need(all(abs(x - y) < 12 for x, y in zip(top, (0x20, 0x30, 0x40))), 'Fit: above the canvas is the background colour %s' % (top,))
ink = sum(1 for x in range(0, 1080, 4) for y in range(660, 1260, 4) if min(im.getpixel((x, y))) > 200)
need(ink > 30, 'the drawing is in the middle (%d light pixels)' % ink)
r2 = kmcp.obj('replay', action='save', seconds=15, format='square', quality='small', fit=False, sound=False)
p2 = probe(r2['file'])
v2 = [s for s in p2['streams'] if s['codec_type'] == 'video'][0]
need(v2['width'] == 720 and v2['height'] == 720 and not [s for s in p2['streams'] if s['codec_type'] == 'audio'], 'Square, Smaller, Sound off: 720x720, no sound track')
im2 = frame(r2['file'], 2)
edge = sum(1 for x in list(range(0, 12)) + list(range(708, 720)) for y in range(0, 720, 2) if min(im2.getpixel((x, y))) > 200)
need(edge > 3, 'Crop: fills the frame (the strokes run off its sides: %d light pixels at the edges)' % edge)
time.sleep(8)   # now more than 15 s kept
r3 = kmcp.obj('replay', action='save', seconds=15, format='wide', quality='high')
p3 = probe(r3['file'])
v3 = [s for s in p3['streams'] if s['codec_type'] == 'video'][0]
d3 = float(p3['format']['duration'])
need(v3['width'] == 1920 and v3['height'] == 1080 and 14.5 <= d3 <= 15.6 and r3['note'] == '', 'Wide: 1920x1080, a full 15 s (%.2f)' % d3)
need(float(v3['r_frame_rate'].split('/')[0]) / float(v3['r_frame_rate'].split('/')[1]) == 30, '30 frames a second')
stop[0] = True; th.join()
kmcp.text('replay', action='stop')
need(kmcp.obj('replay', action='status')['on'] is False, 'the buffer turns off')
print('REPLAY OK' if fails == 0 else 'REPLAY FAILED %d' % fails)
sys.exit(1 if fails else 0)
PYEOF
code=$?
pkill -f -- "-Dkinseam.replayRun=true"; sleep 2
# a broken ffmpeg: turning the buffer on says so (instead of recording nothing)
printf '#!/bin/sh\necho "this ffmpeg is broken" >&2\nexit 1\n' > "$OUT/ffmpeg"; chmod +x "$OUT/ffmpeg"
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dkinseam.replayRun=true -Dkinseam.ffmpeg="$OUT/ffmpeg" -jar Kinseam.jar > replay-run2.log 2>&1 &)
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && break
  sleep 2
done
KINSEAM_DIR="$KINSEAM_DIR" "$PY" - <<'PYEOF' || code=1
import sys; sys.path.insert(0, 'tools/tests'); import kmcp
t = kmcp.text('replay', action='start')
ok = 'stopped at once' in t and 'broken' in t and kmcp.obj('replay', action='status')['on'] is False
print(('ok   ' if ok else 'FAIL ') + 'a broken ffmpeg: says so and stays off (' + t[:120] + ')')
sys.exit(0 if ok else 1)
PYEOF
pkill -f -- "-Dkinseam.replayRun=true"
rm -rf "$OUT"
[ $code = 0 ] && echo "REPLAY ALL OK" || echo "REPLAY FAILED"
exit $code
