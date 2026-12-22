#!/bin/bash
# Render a video of a set through MCP: a Song recorded live is played against a mix file frame by
# frame and written to an MP4 with the mix as its sound. Checks the video's size, length and sound,
# that the Song's strokes appear at the right time in the video (the render's clock, not the
# computer's), that the brushes hear the mix (quiet half vs kick half), and that Kinseam is live after.
# Run from the repo root after ./build.sh (needs ffmpeg + ffprobe):
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python with Pillow> DISPLAY=:99 tools/tests/render.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.renderRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
W=$(mktemp -d)
# the mix: 2 s of silence (the offset), then 6 s quiet hum, then 6 s of kicks at 120 BPM
ffmpeg -v error -f lavfi -i "anullsrc=r=44100:cl=mono:d=2" -f lavfi -i "sine=f=70:r=44100:d=6" \
  -f lavfi -i "sine=f=55:r=44100:d=6" -filter_complex \
  "[1]volume=0.02[q];[2]volume='if(lt(mod(t,0.5),0.09),0.9,0)':eval=frame[k];[0][q][k]concat=n=3:v=0:a=1" "$W/mix.wav"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dkinseam.renderRun=true ${FFMPEG:+-Dkinseam.ffmpeg=$FFMPEG} -jar Kinseam.jar > render-run.log 2>&1 &)
up=0
for i in $(seq 60); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
KINSEAM_DIR="$KINSEAM_DIR" WORK="$W" timeout 400 "$PY" - <<'PYEOF'
import sys, os, json, time, subprocess, io, warnings
warnings.simplefilter('ignore', DeprecationWarning)
sys.path.insert(0, 'tools/tests'); import kmcp
from PIL import Image
W = os.environ['WORK']
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
def frame(path, sec):
    raw = subprocess.run(['ffmpeg', '-v', 'error', '-ss', '%.3f' % sec, '-i', path, '-frames:v', '1', '-f', 'image2pipe', '-vcodec', 'png', '-'],
                         capture_output=True).stdout
    return Image.open(io.BytesIO(raw)).convert('RGB')
def ink(im):
    bg = im.getpixel((2, 2))
    return sum(1 for p in im.getdata() if sum(abs(a - b) for a, b in zip(p, bg)) > 60)
def diff(a, b):
    return sum(sum(abs(x - y) for x, y in zip(p, q)) for p, q in zip(a.getdata(), b.getdata()))
def render(**args):
    print(kmcp.text('render_video', **args))
    for i in range(300):
        st = kmcp.obj('render_video')
        if not st['busy']:
            return st['state']
        time.sleep(1)
    return 'timed out'

# a Song (written as a file: the recorder takes the real pen, not MCP drawing): nothing for 3 s,
# then a wave drawn over 0.5 s with a brush that swells and jumps with the bass and kick
import math
acts = ['0 G 0.0 0.0 0.0 ff000000', '0 C 0.0 0.0 0.0 ffffffff', '0 B 0.0 0.0 0.0 Pulse Shapes']
for i in range(26):
    k = 'P' if i == 0 else 'D'
    acts.append('%d %s %.4f %.4f 1.0 3' % (3000 + i * 20, k, 0.15 + 0.7 * i / 25, 0.5 + 0.2 * math.sin(i / 4.0)))
acts.append('3520 R 0.8500 0.5000 0.0 3')
acts.append('11500 W 0.0 0.0 1.0')
songs_dir = os.path.join(os.environ['KINSEAM_DIR'], 'Songs')
os.makedirs(songs_dir, exist_ok=True)
open(os.path.join(songs_dir, 'RenderTest.kinseam'), 'w').write(
    'KINSEAM-SONG 1\ntitle=RenderTest\nbpm=120.0\nlength=11500\ncanvas=1024x640\nbrushes=Pulse Shapes\nosc=\n---\n' + '\n'.join(acts) + '\n')
kmcp.text('clear_canvas')

out = os.path.join(W, 'set.mp4')
state = render(songs=['RenderTest'], mix=os.path.join(W, 'mix.wav'), offset_ms=2000, width=640, height=360, fps=25, out=out)
need(state.startswith('Done'), 'the render finishes: ' + state)
probe = json.loads(subprocess.run(['ffprobe', '-v', 'error', '-print_format', 'json', '-show_streams', '-show_format', out],
                                  capture_output=True, text=True).stdout or '{}')
v = [s for s in probe.get('streams', []) if s['codec_type'] == 'video']
a = [s for s in probe.get('streams', []) if s['codec_type'] == 'audio']
need(v and v[0]['width'] == 640 and v[0]['height'] == 360, 'a 640x360 video')
need(len(a) == 1, 'with the mix as its sound')
dur = float(probe.get('format', {}).get('duration', 0))
need(11.0 < dur < 14.0, 'as long as the song plus a moment (%.2f s; the song is about 11.5 s)' % dur)
# the stroke was drawn 3 s into the song: not there at 2.5 s, there from 3.8 s
need(ink(frame(out, 2.5)) == 0, 'nothing on screen before the stroke (2.5 s)')
need(ink(frame(out, 3.8)) > 200, 'the stroke appears on time (3.8 s)')
# quiet hum until 6 s of the song, kicks after: the shapes pulse more in the kick half
quiet = sum(diff(frame(out, t), frame(out, t + 0.12)) for t in (4.2, 4.6, 5.0, 5.4))
loud = sum(diff(frame(out, t), frame(out, t + 0.12)) for t in (7.0, 7.4, 7.8, 8.2))
need(loud > quiet * 1.5, 'the brush hears the mix: more change with kicks (%d) than in the hum (%d)' % (loud, quiet))
# Kinseam is live again
time.sleep(1)
st = kmcp.obj('render_video')
kmcp.text('clear_canvas')
kmcp.text('draw_shape', shape='circle', x=0.5, y=0.5, size=0.2, duration_ms=200)
time.sleep(0.5)
need(json.loads(kmcp.text('performance'))['strokes'] >= 1 and not st['busy'], 'Kinseam draws live again after the render')
need('Rendering' not in kmcp.text('audio_status'), 'the music input is no longer held by the render')
# a missing mix is refused in plain words
try:
    r = kmcp.call('render_video', songs=['RenderTest'], mix=os.path.join(W, 'nope.wav'))
    need('No mix file' in json.dumps(r), 'a missing mix file is refused')
except Exception as e:
    need(False, 'a missing mix file is refused: %s' % e)
print('RENDER OK' if fails == 0 else 'RENDER FAILED (%d)' % fails)
sys.exit(1 if fails else 0)
PYEOF
r=$?
pkill -f -- "-Dkinseam.renderRun=true"
rm -f "$KINSEAM_DIR"/Songs/RenderTest*.kinseam
[ $r = 0 ] && rm -rf "$W" || echo "kept $W"
exit $r
