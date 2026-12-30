#!/bin/bash
# A saved canvas comes back moving, through MCP: its strokes are drawn again behind the saved picture and take its place,
# one for one; Clear, Undo and saving meanwhile; a canvas saved before this, and a damaged one, open still.
# Run from the repo root after ./build.sh:
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/canvasalive.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.canvasAliveRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
OUT=$(mktemp -d)
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dkinseam.canvasAliveRun=true -jar Kinseam.jar > canvasalive-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
OUT="$OUT" KINSEAM_DIR="$KINSEAM_DIR" timeout 240 "$PY" - <<'PYEOF'
import sys, json, time, os, base64, gzip
import xml.etree.ElementTree as ET
sys.path.insert(0, 'tools/tests'); import kmcp
OUT = os.environ['OUT']
NS = '{urn:kinseam:living}drawing'
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
def strokes(): return json.loads(kmcp.text('kinseam_status')).get('strokes')
def save(n):
    p = os.path.join(OUT, n); kmcp.text('canvas_file', action='export_vector', path=p); return p
def rec(p): return gzip.decompress(base64.b64decode(ET.parse(p).getroot().find('.//' + NS).text)).decode().splitlines()
def lines(t, k): return [l for l in t if l.startswith(k + '=')]
def keep(n):
    p = os.path.join(OUT, n); kmcp.text('canvas_file', action='save', path=p); return p
def again(p): kmcp.text('clear_canvas'); return kmcp.text('canvas_file', action='open', path=p)
def wait(s=20):
    t = time.time()
    while time.time() - t < s:
        p = playing()
        if not p or not p[0]['waiting']: break
        time.sleep(.5)
    return time.time() - t
def raw(p): return gzip.decompress(open(p, 'rb').read())
def playing(): return json.loads(kmcp.text('canvas_file', action='living'))['playing']

kmcp.text('clear_canvas')
N = [('l', 'Neon Lines'), ('l', 'Night Vine'), ('m', 'Roots'), ('m', 'Vine'), ('m', 'Harmonic Lattice'), ('m', 'Pulse Shapes')]
for i, (k, n) in enumerate(N):
    kmcp.text('select_brush', name=n) if k == 'm' else kmcp.text('brush_lab', action='use', name=n)
    kmcp.text('draw_stroke', points=[[.2 + .02 * j, .12 + .15 * i + .02 * (j % 2), .8] for j in range(21)], duration_ms=200)
time.sleep(7)
a = strokes(); f = keep('a.kcanvas')
said = again(f); p = playing()
need('Added 6 strokes' in said and strokes() == a, 'the saved picture is there at once: %s shapes, %s saved' % (strokes(), a))
need(len(p) == 1 and p[0]['of'] == 5 and p[0]['waiting'] > 0, 'five strokes are drawn again (Pulse Shapes moves by itself): %s' % p)
g = keep('early.kcanvas')
took = wait(); p = playing()
need(p and p[0]['waiting'] == 0 and p[0]['shapes'] > 0, 'all five took their places in %.1f s' % took)
need(abs(strokes() - a) <= 3, 'none twice, none missing: %s shapes, %s saved' % (strokes(), a))
time.sleep(1); q = playing()
need(q[0]['fingerprint'] != p[0]['fingerprint'], 'they move')
r = rec(save('again.svg'))
need(len(lines(r, 'stroke')) == 6 and len(lines(r, 'still')) == 0, 'as a living SVG all six are known: %d' % len(lines(r, 'stroke')))
kmcp.text('clear_canvas'); time.sleep(.5); need(strokes() == 0 and not playing(), 'Clear takes them all off')
kmcp.text('undo'); time.sleep(1); q = playing(); time.sleep(1); p = playing()
need(p and p[0]['shapes'] == q[0]['shapes'] > 0 and p[0]['fingerprint'] != q[0]['fingerprint'], 'Undo brings them back, moving: %s' % p)
b = keep('b.kcanvas'); again(b); wait(); p = playing()
need(p and p[0]['waiting'] == 0 and p[0]['of'] == 5, 'saved and opened once more: the same')
again(g); wait(); p = playing()
need(p and p[0]['waiting'] == 0 and p[0]['of'] == 5, 'saved while the strokes were still coming: the same')
again(f); kmcp.text('select_brush', name='Line'); n = strokes()
kmcp.text('draw_stroke', points=[[.1, .5], [.9, .5]], duration_ms=100); time.sleep(.5)
m = strokes(); kmcp.text('undo'); time.sleep(.3)
need(m > n and strokes() == n, 'a stroke drawn meanwhile, and only that, is undone: %s, %s, %s' % (n, m, strokes()))
kmcp.text('draw_stroke', points=[[.1, .5], [.9, .5]], duration_ms=100); time.sleep(.5); m = strokes(); wait()
x = strokes(); kmcp.text('undo'); time.sleep(.3)
need(strokes() == x - (m - n), 'and so it is once they came: %s, %s' % (x, strokes()))
again(f); time.sleep(.3); kmcp.text('clear_canvas'); time.sleep(3)
need(strokes() == 0 and not playing(), 'Clear while they come: nothing comes after it')
kmcp.text('clear_canvas'); kmcp.text('brush_lab', action='use', name='Neon Lines')
for i in range(45): kmcp.text('draw_stroke', points=[[.1, .1 + .017 * i], [.8, .12 + .017 * i]], duration_ms=60)
time.sleep(2); m = strokes(); again(keep('many.kcanvas')); wait(); time.sleep(.5); p = playing()
need(p[0]['shapes'] == m and strokes() == m, 'of 45 strokes every shape moves: %d of %d' % (p[0]['shapes'], m))
d = raw(f); i = d.rfind(b'KLIV')
old = os.path.join(OUT, 'old.kcanvas'); open(old, 'wb').write(gzip.compress(d[:i])); again(old)
need(strokes() == a and not playing(), 'a canvas saved before this opens as it did: %s shapes, still' % strokes())
bad = os.path.join(OUT, 'bad.kcanvas'); open(bad, 'wb').write(gzip.compress(d[:i + 900])); again(bad)
need(strokes() == a and not playing(), 'a damaged one opens, still')
def look():   # where every shape is, saved or drawn again
    p = os.path.join(OUT, 'look.svg'); kmcp.text('canvas_file', action='export_vector', path=p); t = ET.parse(p).getroot()
    return [e.get('d') for e in t.iter() if e.tag.endswith('}path')]
again(f); wait(); time.sleep(.5); x = look(); time.sleep(.7); need(look() != x, 'opened, it moves')
kmcp.text('freeze'); time.sleep(1); x = look(); time.sleep(1.2); need(look() == x and strokes() == a, 'Freeze holds an opened canvas still')
z = keep('frozen.kcanvas'); again(z); time.sleep(3); y = look(); time.sleep(1)
need(not playing() and look() == y and len(y) == len(x), 'a frozen canvas, saved and opened, stays frozen: %d, %d shapes' % (len(x), len(y)))
print('size: %d bytes, %d without' % (os.path.getsize(f), os.path.getsize(old)))
kmcp.text('clear_canvas')
print('CANVAS ALIVE ' + ('OK' if not fails else 'FAILED: %d' % fails))
sys.exit(1 if fails else 0)
PYEOF
R=$?
pkill -f -- "-Dkinseam.canvasAliveRun=true"; rm -rf "$OUT"
exit $R
