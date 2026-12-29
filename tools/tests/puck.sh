#!/bin/bash
# The Brush Puck sizes a brush that has its own Size (Brush Lab): drag across it and Size follows;
# on other brushes it still sets Line Weight. Also the [ and ] keys.
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/puck.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
JBIN=$(dirname "$JAVA")
D=$(mktemp -d); "$JBIN/javac" -d "$D" tools/tests/org/alchemy/core/RobotDrag.java || { echo "FAIL compile RobotDrag"; exit 1; }
# the puck shown, at a known place
P="$HOME/.java/.userPrefs/org/alchemy/pucks"; mkdir -p $P
cat > $P/prefs.xml <<'XML'
<?xml version="1.0" encoding="UTF-8" standalone="no"?>
<!DOCTYPE map SYSTEM "http://java.sun.com/dtd/preferences.dtd">
<map MAP_XML_VERSION="1.0">
  <entry key="shown0" value="true"/>
  <entry key="x0" value="700"/>
  <entry key="y0" value="500"/>
</map>
XML
pkill -f -- "-Dkinseam.puckRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dkinseam.puckRun=true -jar Kinseam.jar > puck-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
sleep 2
KINSEAM_DIR="$KINSEAM_DIR" DRAG="$JBIN/java -cp $D org.alchemy.core.RobotDrag" timeout 200 "$PY" - <<'PYEOF'
import sys, os, json, time, subprocess
sys.path.insert(0, 'tools/tests'); import kmcp
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
def ctl(key):
    t = kmcp.text('list_controls', brush=key.split('/')[0], filter=key.split('/')[1])
    if not t.startswith('['): return None
    for c in json.loads(t):
        if c['key'] == key: return c['value']
def drag(dx):
    # inside the puck (centre 748, 548), well clear of the rim
    subprocess.run(os.environ['DRAG'].split() + ['748', '548', str(748 + dx), '548'], check=True); time.sleep(0.4)
def weight(): return json.loads(kmcp.text('kinseam_status')).get('line_width')

kmcp.text('select_brush', name='Brush Lab')
kmcp.text('set_control', key='Brush Lab/Size', value=100); time.sleep(0.3)
drag(60)
s = ctl('Brush Lab/Size')
need(s is not None and s > 140, 'dragging the puck right makes a Brush Lab brush bigger (Size %s)' % s)
drag(-90)
s2 = ctl('Brush Lab/Size')
need(s2 is not None and s2 < s, 'and left makes it smaller (Size %s)' % s2)
kmcp.text('set_control', key='Brush Lab/Size', value=300); time.sleep(0.2)
drag(80)
need(ctl('Brush Lab/Size') == 300, 'Size stops at its top (300)')

# the [ and ] keys: Size in 10% steps on a Brush Lab brush
def key(code):
    subprocess.run(os.environ['DRAG'].split() + ['key', '640', '300', str(code)], check=True); time.sleep(0.4)
kmcp.text('set_control', key='Brush Lab/Size', value=100); time.sleep(0.2)
key(93)   # ]
need(ctl('Brush Lab/Size') == 110, '] makes a Brush Lab brush 10%% bigger (Size %s)' % ctl('Brush Lab/Size'))
key(91); key(91)   # [ [
need(ctl('Brush Lab/Size') == 90, '[ makes it smaller (Size %s)' % ctl('Brush Lab/Size'))

kmcp.text('select_brush', name='Shapes')
w0 = weight()
drag(60)
w1 = weight()
need(w0 is not None and w1 is not None and w1 > w0, 'on other brushes the puck still sets Line Weight (%s -> %s)' % (w0, w1))

log = open(os.path.join(os.environ['KINSEAM_DIR'], 'puck-run.log')).read()
need('Exception' not in log, 'no exceptions in the log')
print('PUCK TESTS OK' if fails == 0 else 'PUCK TESTS FAILED (%d)' % fails)
sys.exit(1 if fails else 0)
PYEOF
code=$?
pkill -f -- "-Dkinseam.puckRun=true"
rm -f $P/prefs.xml
for i in $(seq 30); do pgrep -f -- "-Dkinseam.puckRun=true" >/dev/null || break; sleep 1; done
exit $code
