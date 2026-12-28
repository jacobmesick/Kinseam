#!/bin/bash
# The palette strip under the canvas: left click sets the drawing colour; right-click sets the Secondary colour.
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/palette_right.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
JBIN=$(dirname "$JAVA")
D=$(mktemp -d); "$JBIN/javac" -d "$D" tools/tests/org/alchemy/core/RobotDrag.java || { echo "FAIL compile RobotDrag"; exit 1; }
pkill -f -- "-Dkinseam.paletteRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dkinseam.paletteRun=true -jar Kinseam.jar > palette-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
sleep 2
KINSEAM_DIR="$KINSEAM_DIR" CLICK="$JBIN/java -cp $D org.alchemy.core.RobotDrag" timeout 120 "$PY" - <<'PYEOF'
import sys, os, json, time, subprocess
sys.path.insert(0, 'tools/tests'); import kmcp
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
def status():
    return json.loads(kmcp.text('kinseam_status'))
def click(kind, x, y):
    subprocess.run(os.environ['CLICK'].split() + [kind, str(x), str(y)], stderr=subprocess.DEVNULL, check=True)
    time.sleep(0.6)
# the strip: a row of swatches under the canvas, wherever the window's size puts it: look up from the bottom of the
# screen for a row with many saturated colours, then find two different swatches on it
from PIL import ImageGrab
shot = ImageGrab.grab(xdisplay=os.environ.get('DISPLAY', ':99'))
def px(x, y):
    return shot.getpixel((x, y))[:3]
def hexof(c):
    return '#%02X%02X%02X' % c
def swatches(y):
    # runs of one colour along the row; click the middle of a run
    runs = []
    x = 300
    while x < shot.width:
        c = px(x, y); e = x
        while e + 1 < shot.width and px(e + 1, y) == c:
            e += 1
        if max(c) - min(c) > 120 and e - x >= 6:
            runs.append(((x + e) // 2, c))
        x = e + 1
    return runs
rows = [y for y in range(shot.height - 5, 300, -5) if len(swatches(y)) > 8]
Y = rows[len(rows) // 2] if rows else 610
runs = swatches(Y)
need(len(runs) > 8, 'the palette strip is on screen (%d swatches)' % len(runs))
a, ca = runs[len(runs) // 4]
b, cb = next((r for r in runs[len(runs) // 4 + 2:] if r[1] != ca), runs[-1])
before = status()
click('rclick', a, Y)
s = status()
need(s['second_color'] == hexof(ca), 'right-click makes it the Secondary colour: %s (swatch %s)' % (s['second_color'], hexof(ca)))
need(s['color'] == before['color'], 'right-click leaves the drawing colour: %s' % s['color'])
click('click', b, Y)
s2 = status()
need(s2['color'] == hexof(cb), 'left click still sets the drawing colour: %s (swatch %s)' % (s2['color'], hexof(cb)))
need(s2['second_color'] == s['second_color'], 'left click leaves the Secondary colour')
log = open(os.path.join(os.environ['KINSEAM_DIR'], 'palette-run.log')).read()
need('Exception' not in log, 'no exceptions')
# leave the colours as they were (later tests draw with them)
kmcp.text('set_colors', color=before['color'], second_color=before['second_color'])
print('PALETTE RIGHT-CLICK OK' if fails == 0 else 'PALETTE RIGHT-CLICK FAILED %d' % fails)
sys.exit(1 if fails else 0)
PYEOF
r=$?
pkill -f -- "-Dkinseam.paletteRun=true"
exit $r
