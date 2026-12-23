#!/bin/bash
# Brush Lab colour "palette" (the palette strip) with Pick random, end to end: set_colors puts five
# colours in the strip; filled shapes with Pick random each take one of them (several different ones),
# with Pick order every shape takes the first, and dots with Pick random mix them within one stroke.
# Every colour drawn is one of the strip's. Run from the repo root after ./build.sh:
#   KINSEAM_DIR=<a working Kinseam folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/palette_pick.sh
set -u
pkill -f -- "-Dkinseam.pickRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
  -Dkinseam.pickRun=true -Dkinseam.noPictures=true -jar Kinseam.jar > pick-run.log 2>&1 &)
up=0
for i in $(seq 60); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
[ $up = 1 ] || { echo "FAIL Kinseam did not start"; exit 1; }
KINSEAM_DIR="$KINSEAM_DIR" "$PY" - <<'EOF'
import sys, os, re, math, time
sys.path.insert(0, 'tools/tests'); import kmcp
kmcp.TIMEOUT = 60
D = os.environ['KINSEAM_DIR']
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
STRIP = ['#e6194b', '#3cb44b', '#ffe119', '#4363d8', '#f58231']
r = kmcp.obj('set_colors', palette=STRIP, color='#ffffff', second_color='#000000')
need([c.lower() for c in r.get('palette', [])] == STRIP, 'set_colors puts the colours in the palette strip: %s' % r.get('palette'))
NAMED = {'white': '#ffffff', 'black': '#000000'}
def fills(path):
    # the shapes' fills, from Batik's style="fill:rgb(r,g,b)" (or a named colour), as #rrggbb
    out = []
    for m in re.finditer(r'fill:(rgb\((\d+),(\d+),(\d+)\)|[a-z]+)', open(path).read()):
        if m.group(2):
            out.append('#%02x%02x%02x' % (int(m.group(2)), int(m.group(3)), int(m.group(4))))
        else:
            out.append(NAMED.get(m.group(1), m.group(1)))
    return [c for c in out if c != '#101010']   # the background
def blobs(brush, n, tag):
    kmcp.text('clear_canvas'); time.sleep(0.3)
    kmcp.text('brush_lab', action='use', name=brush)
    for k in range(n):
        cx, cy, rr = 0.08 + 0.09 * (k % 10), 0.3 + 0.3 * (k // 10), 0.035
        kmcp.text('draw_stroke', points=[[cx + rr * 0.625 * math.cos(2 * math.pi * j / 16), cy + rr * math.sin(2 * math.pi * j / 16)] for j in range(17)], duration_ms=60)
    time.sleep(0.5)
    p = os.path.join(D, 'pick-%s.svg' % tag)
    kmcp.text('canvas_file', action='export_vector', path=p)
    return [c for c in fills(p) if c not in ('#ffffff', '#000000')]
kmcp.text('brush_lab', action='save', name='Pick Random', text='name = Pick Random\nlayer = shape\nL1.style = fill\nL1.colour = palette\nL1.pick = random\n')
kmcp.text('brush_lab', action='save', name='Pick Order', text='name = Pick Order\nlayer = shape\nL1.style = fill\nL1.colour = palette\n')
kmcp.text('brush_lab', action='save', name='Pick Dots', text='name = Pick Dots\nlayer = dots\nL1.size = 8\nL1.spacing = 10\nL1.colour = palette\nL1.pick = random\n')
got = blobs('Pick Random', 20, 'random')
need(len(got) >= 20, '20 shapes drawn with Pick random (%d fills)' % len(got))
need(all(c in STRIP for c in got), 'every one is a palette strip colour')
need(len(set(got)) >= 3, 'and they differ: %d of the 5 colours used' % len(set(got)))
got = blobs('Pick Order', 6, 'order')
need(len(got) >= 6 and set(got) == {STRIP[0]}, 'with Pick order every shape takes the first colour: %s' % sorted(set(got)))
kmcp.text('clear_canvas'); time.sleep(0.3)
kmcp.text('brush_lab', action='use', name='Pick Dots')
kmcp.text('draw_stroke', points=[[0.1 + 0.8 * i / 40, 0.5] for i in range(41)], duration_ms=400)
time.sleep(0.5)
p = os.path.join(D, 'pick-dots.svg'); kmcp.text('canvas_file', action='export_vector', path=p)
got = [c for c in fills(p) if c not in ('#ffffff', '#000000')]
need(len(set(got)) >= 3 and all(c in STRIP for c in got), 'one stroke of dots mixes the strip colours: %s' % sorted(set(got)))
kmcp.obj('set_colors', palette=['#4363d8'])
got = blobs('Pick Random', 3, 'changed')
need(set(got) == {'#4363d8'}, 'a changed strip is used by the next strokes: %s' % sorted(set(got)))
for n in ('Pick Random', 'Pick Order', 'Pick Dots'):
    kmcp.text('brush_lab', action='delete', name=n)
print('PALETTE PICK TESTS OK' if fails == 0 else '%d FAILED' % fails)
sys.exit(1 if fails else 0)
EOF
rc=$?
pkill -f -- "-Dkinseam.pickRun=true"
exit $rc
