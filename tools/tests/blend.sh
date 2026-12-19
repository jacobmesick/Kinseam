#!/bin/bash
# Blend modes through MCP: set_colors takes a blend and reports it; Add crossings glow while
# Normal ones cover; each stroke keeps the blend it was drawn with (after the choice changes,
# after undo/redo, and once it settles into the canvas's cached pictures); a Brush Lab stroke
# keeps the blend it started with when the choice changes mid-stroke.
# With GPU=1 the same checks run with the graphics card on (skipped if there is no card).
# Run from the repo root after ./build.sh and ./build-module.sh modules-2.0/brushLab <run>/modules:
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python with Pillow> DISPLAY=:99 [GPU=1] tools/tests/blend.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.blendRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
EXTRA=""
[ "${GPU:-0}" = 1 ] && EXTRA="-Dkinseam.gpu=true"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dalchemy.audioDemo=true -Dkinseam.blendRun=true $EXTRA -jar Kinseam.jar > blend-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
KINSEAM_DIR="$KINSEAM_DIR" GPU="${GPU:-0}" timeout 300 "$PY" - <<'PYEOF'
import sys, os, json, time, base64, io, threading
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
def at(im, fx, fy):
    w, h = im.size
    return im.getpixel((int(fx * w), int(fy * h)))
def colours(**a):
    return json.loads(kmcp.text('set_colors', **a))

if os.environ.get('GPU') == '1':
    g = json.loads(kmcp.text('performance')).get('gpu', '')
    time.sleep(2)
    g = json.loads(kmcp.text('performance')).get('gpu', '')
    if 'not available' in g or 'processor' in g.split(' - ')[0].lower():
        print('GPU: skipped (no card): ' + g)
        print('BLEND TESTS OK')
        sys.exit(0)
    print('GPU: ' + g)

kmcp.text('effects', on=False)   # screen effects (trails, glow) would tint the crossings
sel = kmcp.text('select_brush', name='Brush Lab')
need('Brush Lab' in sel, 'Brush Lab selected: ' + sel[:60])
kmcp.text('set_control', key='Brush Lab/Recipe', value='Ribbon')
kmcp.text('set_control', key='Brush Lab/Size', value=300)

# set_colors takes a blend and reports it; bad names are a plain error
r = colours(blend='add', alpha=255, background='#000000')
need(r.get('blend') == 'add', 'set_colors blend=add reports add: %s' % r)
st = json.loads(kmcp.text('kinseam_status'))
need(st.get('blend') == 'add', 'status shows the blend: %s' % st.get('blend'))
need(st.get('alpha_locked') is True, 'transparency is locked by default, so picking colours keeps it: %s' % st.get('alpha_locked'))
colours(alpha=90)
r = colours(color='#3366FF')
need(r.get('alpha') == 90 and r.get('blend') == 'add', 'a new colour keeps the transparency and the blend: %s' % r)
r = colours(swap=True)
need(r.get('alpha') == 90 and r.get('blend') == 'add', 'swapping the colours keeps them too: %s' % r)
colours(alpha=255)
e = kmcp.call('set_colors', blend='nope')
need(e.get('isError') and 'screen' in json.dumps(e), 'an unknown blend is an error naming the modes')

def cross(first, second, wait=0.8):
    kmcp.text('clear_canvas'); time.sleep(0.3)
    colours(color='#FF0000', blend=first)
    kmcp.text('draw_stroke', points=[[0.1, 0.5], [0.9, 0.5]], duration_ms=300)
    colours(color='#00FF00', blend=second)
    kmcp.text('draw_stroke', points=[[0.5, 0.1], [0.5, 0.9]], duration_ms=300)
    time.sleep(wait)
    return at(img(), 0.5, 0.5)

p = cross('normal', 'normal')
need(p[1] > 200 and p[0] < 60, 'Normal: the second stroke covers the first %s' % (p,))
p = cross('normal', 'add')
need(p[0] > 200 and p[1] > 200, 'Add: the crossing glows yellow %s' % (p,))
if os.environ.get('GPU') == '1':
    g = json.loads(kmcp.text('performance')).get('gpu', '')
    need('blend mode' not in g, 'Add stays on the card: ' + g)
colours(blend='normal')
time.sleep(0.5)
p = at(img(), 0.5, 0.5)
need(p[0] > 200 and p[1] > 200, 'changing the choice leaves drawn strokes as they were %s' % (p,))
time.sleep(3)   # long enough for the strokes to settle into cached pictures
p = at(img(), 0.5, 0.5)
need(p[0] > 200 and p[1] > 200, 'still yellow once the strokes settle %s' % (p,))
kmcp.text('undo'); time.sleep(0.4)
kmcp.text('redo'); time.sleep(0.8)
p = at(img(), 0.5, 0.5)
need(p[0] > 200 and p[1] > 200, 'still yellow after undo and redo %s' % (p,))
# a saved canvas keeps each stroke's blend, whatever the toolbar shows when it is opened
kmcp.text('canvas_file', action='save', path=os.path.join(os.environ['KINSEAM_DIR'], 'blend-saved'))
colours(blend='multiply')
kmcp.text('draw_stroke', points=[[0.1, 0.1], [0.3, 0.1]], duration_ms=100)   # a pen-down on Multiply
kmcp.text('clear_canvas'); time.sleep(0.3)
kmcp.text('canvas_file', action='open', path=os.path.join(os.environ['KINSEAM_DIR'], 'blend-saved'))
time.sleep(0.8)
p = at(img(), 0.5, 0.5)
need(p[0] > 200 and p[1] > 200, 'a reopened canvas keeps its Add stroke as Add %s' % (p,))
q = at(img(), 0.2, 0.5)
need(q[0] > 200 and q[1] < 60, 'and its Normal stroke as Normal, though the toolbar is on Multiply %s' % (q,))
colours(blend='normal')
# (the Brush Lab takes transparency from the recipe's Opacity)
kmcp.text('brush_lab', action='save', name='Half Ribbon', text='name = Half Ribbon\nlayer = ribbon\nL1.width = 12\nL1.opacity = 128\n')
kmcp.text('set_control', key='Brush Lab/Recipe', value='Half Ribbon')
p = cross('normal', 'add')
need(abs(p[0] - 128) <= 6 and abs(p[1] - 128) <= 6 and p[2] < 6, 'half-transparent Add: half red plus half green %s' % (p,))
# translucent Add that saturates: the same on the processor and the card (true plus)
colours(background='#808080', color='#FFFFFF')
kmcp.text('clear_canvas'); time.sleep(0.3)
colours(blend='add')
kmcp.text('draw_stroke', points=[[0.1, 0.5], [0.9, 0.5]], duration_ms=300)
kmcp.text('draw_stroke', points=[[0.5, 0.1], [0.5, 0.9]], duration_ms=300)
time.sleep(0.8)
p = at(img(), 0.5, 0.5); q = at(img(), 0.2, 0.5)
need(min(p) >= 250 and min(q) >= 250, 'half-transparent white Add over grey saturates to white %s %s' % (p, q))
colours(blend='normal', background='#000000')
kmcp.text('set_control', key='Brush Lab/Recipe', value='Ribbon')
kmcp.text('brush_lab', action='delete', name='Half Ribbon')
p = cross('screen', 'screen')
need(p[0] > 200 and p[1] > 200, 'Screen: the crossing glows too %s' % (p,))
p = cross('normal', 'multiply')
need(max(p) < 40, 'Multiply: red times green is dark %s' % (p,))
p = cross('normal', 'lighten')
need(p[0] > 200 and p[1] > 200, 'Lighten: keeps the lighter of each %s' % (p,))
if os.environ.get('GPU') == '1':
    g = json.loads(kmcp.text('performance')).get('gpu', '')
    need('blend mode' in g, 'with Lighten on the canvas the card hands the frame to the processor: ' + g)
if os.environ.get('GPU') == '1':
    # with effects on, a choice that sends frames to the processor says so (effects pause)
    kmcp.text('effects', on=True, settings={'Glow': 40})   # an effect that does something (a fresh setup has all at 0)
    r = colours(blend='lighten')
    need('effects' in r.get('note', ''), 'choosing Lighten with effects on warns that effects pause: %s' % r.get('note'))
    r = colours(blend='add')
    need('note' not in r or 'pause' not in r['note'], 'Add with effects on does not: %s' % r.get('note'))
    kmcp.text('effects', on=False, settings={'Glow': 0})
    colours(blend='normal')
else:
    r = colours(blend='lighten')
    need('note' not in r, 'no note when the processor draws anyway: %s' % r.get('note'))
    colours(blend='normal')
p = cross('normal', 'difference')
need(p[0] > 200 and p[1] > 200, 'Difference: red minus green %s' % (p,))

# a Song plays its blend changes back (written as a file: the recorder takes the real pen, not MCP)
kmcp.text('set_control', key='Brush Lab/Recipe', value='Ribbon')
acts = ['0 G 0.0 0.0 0.0 ff000000', '0 C 0.0 0.0 0.0 ffff0000', '0 L 0.0 0.0 255.0', '0 M 0.0 0.0 0.0',
        '0 B 0.0 0.0 0.0 Brush Lab', '0 K 0.0 0.0 0.0 Brush Lab/C:Recipe=@Ribbon', '0 K 0.0 0.0 0.0 Brush Lab/S:Size=300']
for i in range(21):
    acts.append('%d %s %.4f 0.5000 1.0 3' % (500 + i * 15, 'P' if i == 0 else 'D', 0.1 + 0.8 * i / 20))
acts.append('815 R 0.9000 0.5000 0.0 3')
acts += ['1000 C 0.0 0.0 0.0 ff00ff00', '1000 M 0.0 0.0 1.0']
for i in range(21):
    acts.append('%d %s 0.5000 %.4f 1.0 3' % (1200 + i * 15, 'P' if i == 0 else 'D', 0.1 + 0.8 * i / 20))
acts.append('1515 R 0.5000 0.9000 0.0 3')
sd = os.path.join(os.environ['KINSEAM_DIR'], 'Songs'); os.makedirs(sd, exist_ok=True)
open(os.path.join(sd, 'BlendSong.kinseam'), 'w').write('KINSEAM-SONG 1\ntitle=BlendSong\nbpm=120.0\nlength=2000\ncanvas=640x360\nbrushes=Brush Lab\nosc=\n---\n' + '\n'.join(acts) + '\n')
colours(blend='normal', color='#FFFFFF')
kmcp.text('clear_canvas'); time.sleep(0.3)
kmcp.text('songs', action='play', title='BlendSong', start='now'); time.sleep(4)
p = at(img(), 0.5, 0.5)
need(p[0] > 200 and p[1] > 200, 'a Song replays the Add stroke as Add %s' % (p,))
kmcp.text('songs', action='stop'); time.sleep(0.3)
# a Song recorded before blend modes plays back Normal, whatever the toolbar is on
old = [x for x in acts if ' M ' not in x]
open(os.path.join(sd, 'OldSong.kinseam'), 'w').write('KINSEAM-SONG 1\ntitle=OldSong\nbpm=120.0\nlength=2000\ncanvas=640x360\nbrushes=Brush Lab\nosc=\n---\n' + '\n'.join(old) + '\n')
colours(blend='add', color='#FFFFFF')
kmcp.text('clear_canvas'); time.sleep(0.3)
kmcp.text('songs', action='play', title='OldSong', start='now'); time.sleep(4)
p = at(img(), 0.5, 0.5)
need(p[1] > 200 and p[0] < 60, 'an old Song (no blend in it) plays back Normal though the toolbar is on Add %s' % (p,))
kmcp.text('songs', action='stop'); time.sleep(0.3)
colours(blend='normal')

# a Brush Lab stroke keeps the blend it started with, though the choice changes while drawing
kmcp.text('clear_canvas'); time.sleep(0.3)
colours(color='#FF2000', second_color='#FF8000', background='#0000FF', blend='normal', alpha=255)
kmcp.text('set_control', key='Brush Lab/Recipe', value='Swath')
kmcp.text('set_control', key='Brush Lab/Size', value=100)
t = threading.Thread(target=lambda: kmcp.text('draw_stroke', points=[[0.1, 0.5], [0.4, 0.3], [0.6, 0.7], [0.9, 0.5]], duration_ms=2500))
t.start(); time.sleep(0.4)
colours(blend='add')
t.join(); time.sleep(0.8)
im = img()
red = added = 0
for y in range(0, im.size[1], 2):
    for x in range(0, im.size[0], 2):
        q = im.getpixel((x, y))
        if q[0] > 40:
            red += 1
            if q[2] > 245: added += 1
need(red > 1000, 'the Swath stroke draws (%d px)' % red)
need(added < red * 0.02, 'the whole stroke kept Normal (%d of %d px look added)' % (added, red))
colours(blend='normal', background='#000000')
kmcp.text('set_control', key='Brush Lab/Size', value=100)

# SVG and PDF export keep each stroke's blend (PDF has no Add: it is written as Screen)
import re
def export(fmt, name):
    path = os.path.join(os.environ['KINSEAM_DIR'], 'blend-export-' + name)
    if os.path.exists(path + '.' + fmt): os.remove(path + '.' + fmt)
    kmcp.text('canvas_file', action='export_vector', format=fmt, path=path)
    return open(path + '.' + fmt, 'rb').read()
kmcp.text('set_control', key='Brush Lab/Recipe', value='Ribbon')
kmcp.text('clear_canvas'); time.sleep(0.3)
colours(color='#FF0000', blend='normal')
kmcp.text('draw_stroke', points=[[0.1, 0.3], [0.9, 0.3]], duration_ms=200)
svg = export('svg', 'normal').decode('utf-8', 'replace')
need('<path' in svg and 'mix-blend-mode' not in svg, 'an all-Normal SVG has no blend modes in it')
colours(blend='add')
kmcp.text('draw_stroke', points=[[0.1, 0.5], [0.9, 0.5]], duration_ms=200)
colours(blend='screen')
kmcp.text('draw_stroke', points=[[0.1, 0.7], [0.9, 0.7]], duration_ms=200)
colours(blend='multiply')
kmcp.text('draw_stroke', points=[[0.5, 0.1], [0.5, 0.9]], duration_ms=200)
colours(blend='normal')
svg = export('svg', 'mixed').decode('utf-8', 'replace')
need(re.search(r'mix-blend-mode\s*:\s*plus-lighter', svg) is not None, 'SVG: the Add stroke is written as plus-lighter')
need(re.search(r'mix-blend-mode\s*:\s*screen', svg) is not None, 'SVG: the Screen stroke is written as screen')
need(re.search(r'mix-blend-mode\s*:\s*multiply', svg) is not None, 'SVG: the Multiply stroke is written as multiply')
need(svg.count('mix-blend-mode') <= svg.count('<path') - 1, 'SVG: the Normal stroke has no blend mode')
pdf = export('pdf', 'mixed')
need(re.search(rb'/BM\s*/Screen', pdf) is not None, 'PDF: Add and Screen are written as /BM /Screen')
need(re.search(rb'/BM\s*/Multiply', pdf) is not None, 'PDF: Multiply is written as /BM /Multiply')
kmcp.text('clear_canvas'); time.sleep(0.3)
kmcp.text('draw_stroke', points=[[0.1, 0.3], [0.9, 0.3]], duration_ms=200)
pdf = export('pdf', 'normal')
need(re.search(rb'/BM\s*/(Screen|Multiply)', pdf) is None, 'an all-Normal PDF has no blend modes in it')
import shutil, subprocess
if shutil.which('pdftoppm'):
    # the PDF looks right: Add (as Screen) glows yellow, and a Normal stroke after it still covers
    kmcp.text('clear_canvas'); time.sleep(0.3)
    colours(color='#FF0000', blend='normal', background='#000000')
    kmcp.text('draw_stroke', points=[[0.1, 0.5], [0.9, 0.5]], duration_ms=200)
    colours(color='#00FF00', blend='add')
    kmcp.text('draw_stroke', points=[[0.3, 0.1], [0.3, 0.9]], duration_ms=200)
    colours(color='#0000FF', blend='normal')
    kmcp.text('draw_stroke', points=[[0.7, 0.1], [0.7, 0.9]], duration_ms=200)
    export('pdf', 'look')
    base = os.path.join(os.environ['KINSEAM_DIR'], 'blend-export-look')
    subprocess.run(['pdftoppm', '-png', '-r', '36', '-singlefile', base + '.pdf', base], check=True)
    im = Image.open(base + '.png').convert('RGB')
    p, q = at(im, 0.3, 0.5), at(im, 0.7, 0.5)
    need(p[0] > 200 and p[1] > 200 and p[2] < 60, 'PDF: the Add crossing is yellow %s' % (p,))
    need(q[2] > 200 and q[0] < 60 and q[1] < 60, 'PDF: a Normal stroke after it still covers %s' % (q,))
else:
    print('skip PDF look (no pdftoppm)')

if os.environ.get('GPU') == '1':
    g = json.loads(kmcp.text('performance')).get('gpu', '')
    print('GPU after: ' + g)
kmcp.text('clear_canvas')
print('BLEND TESTS ' + ('OK' if fails == 0 else 'FAILED'))
sys.exit(1 if fails else 0)
PYEOF
code=$?
grep -q "Exception" "$KINSEAM_DIR/blend-run.log" && { echo "FAIL exceptions in the log:"; grep -m3 -A3 "Exception" "$KINSEAM_DIR/blend-run.log"; code=1; }
pkill -f -- "-Dkinseam.blendRun=true"
exit $code
