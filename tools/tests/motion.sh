#!/bin/bash
# Motion styles through MCP: the motion tool, Scenes keep Motion, and Scatter really moves strokes.
# Run from the repo root after ./build.sh:
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/motion.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.motionRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dkinseam.motionRun=true -jar Kinseam.jar > motion-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
KINSEAM_DIR="$KINSEAM_DIR" timeout 120 "$PY" - <<'PYEOF'
import sys, json, time, os
sys.path.insert(0, 'tools/tests'); import kmcp
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
r = kmcp.obj('motion', on=False, style='Scatter', spin=0, zoom=80, drift_x=0, drift_y=0, music=0, kick=0, breathe=0, centre='Middle')
need(r['style'] == 'Scatter' and r['zoom'] == 80 and r['on'] is False, 'motion tool sets and reports: %s' % r)
bad = kmcp.call('motion', style='Spiral')
need(bad.get('isError') and 'Together' in bad['content'][0]['text'], 'an unknown style is an error naming the styles')
bad = kmcp.call('motion', breathe=3)
need(bad.get('isError'), 'breathe 3 is an error')
# Scatter moves what is drawn. Circuit Trace leaves still strokes (Motion leaves strokes a live brush animates alone).
kmcp.text('clear_canvas')
kmcp.text('select_brush', name='Circuit Trace')
kmcp.text('draw_shape', shape='circle', x=0.7, y=0.5, size=0.1)
def shot():
    r = kmcp.call('screenshot')
    return [c for c in r['content'] if c['type'] == 'image'][0]['data']
time.sleep(1.0)
# (a busy computer draws the picture softer for a while, Auto resolution: compare two at full resolution)
def sharp():
    end = time.time() + 20
    while time.time() < end and kmcp.obj('performance')['render_scale'] < 1: time.sleep(.3)
for i in range(5):
    sharp(); a = shot(); time.sleep(1.0); a2 = shot()
    if a == a2 or kmcp.obj('performance')['render_scale'] == 1 and i > 2: break
need(a == a2, 'the circle keeps still while Motion is off')
kmcp.obj('motion', on=True)
time.sleep(1.5)
kmcp.obj('motion', on=False)
b = shot()
need(a2 != b, 'Scatter moves what is drawn (the screenshot changed)')
# Scenes keep Motion
kmcp.obj('motion', style='Whirlpool', breathe=2, centre='Pen', fog=55)
kmcp.text('scenes', action='save', name='ZZ motion test'); time.sleep(0.5)
d = os.environ['KINSEAM_DIR']
f = [os.path.join(d, 'Scenes', n) for n in os.listdir(os.path.join(d, 'Scenes')) if n.startswith('ZZ motion test')]
line = [l for l in open(f[0]) if l.startswith('motion=')] if f else []
need(line and line[0].strip() == 'motion=off;3;0;80;0;0;0;0;2;2;55', 'the scene file has the motion line: %s' % line)
kmcp.obj('motion', style='Together', breathe=0, centre='Middle')
kmcp.text('scenes', action='go', name='ZZ motion test', bars=0, on_bar=False)
time.sleep(1)
r = kmcp.obj('motion')
need(r['style'] == 'Whirlpool' and r['breathe'] == 2 and r['centre'] == 'Pen', 'opening the scene brings Motion back: %s' % r)
for n in f: os.remove(n)
kmcp.obj('motion', style='Together', zoom=5, spin=5, music=50, kick=30, breathe=0, centre='Middle')
print('MOTION TESTS ' + ('OK' if fails == 0 else 'FAILED'))
sys.exit(1 if fails else 0)
PYEOF
code=$?
pkill -f -- "-Dkinseam.motionRun=true"
exit $code
