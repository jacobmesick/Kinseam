#!/bin/bash
# The Show Log: a show starts when the picture first goes out, notes brushes, modifiers, Clear and the canvas's
# size, keeps small pictures, takes marks (menu and the M key), and says how it ended.
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python with Pillow> DISPLAY=:99 tools/tests/showlog.sh
set -u
JBIN=$(dirname "$JAVA")
D=$(mktemp -d); "$JBIN/javac" -d "$D" tools/tests/org/alchemy/core/RobotDrag.java || { echo "FAIL compile RobotDrag"; exit 1; }
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.showlogRun=true"; sleep 1
OUT=$(mktemp -d)
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && exec "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true -Dalchemy.audioDemo=true \
   -Dkinseam.spoutDryRun=true -Dkinseam.showPictureMs=6000 -Dkinseam.showlogRun=true -Dkinseam.replayDir="$OUT" -jar Kinseam.jar > showlog-run.log 2>&1) &
up=0
for i in $(seq 60); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 1
done
[ $up = 1 ] || { echo "FAIL Kinseam did not start"; exit 1; }
ROBOT="$JBIN/java -cp $D org.alchemy.core.RobotDrag" OUT="$OUT" KINSEAM_DIR="$KINSEAM_DIR" timeout 200 "$PY" - <<'PYEOF'
import sys, os, time, glob, subprocess
sys.path.insert(0, 'tools/tests'); import kmcp
kmcp.TIMEOUT = 60
from PIL import Image
OUT = os.environ['OUT']
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what, flush=True)
    if not ok: fails += 1
def shows(): return sorted(glob.glob(OUT + '/Shows/*'))
def log():
    try: return open(shows()[-1] + '/show.txt', encoding='utf-8').read()
    except (IndexError, FileNotFoundError): return ''   # not written yet
def wait(part, s=8):
    end = time.time() + s
    while time.time() < end:
        if part in log(): return True
        time.sleep(.2)
    return False
menu = kmcp.text('list_menu', filter='Show/')
need(all(x in menu for x in ('Show/Show Log', 'Show/Mark This', "Show/Open the Show's Folder")), 'the Show menu has Show Log, Mark This and the folder')
if '[on]' not in [l for l in menu.splitlines() if 'Show/Show Log' in l][0]:
    kmcp.text('run_menu', path='Show/Show Log')
    kmcp.text('run_menu', path='Show/Show Log')
kmcp.text('spout', on=False); time.sleep(2.5)
n0 = len(shows())
if n0 == 0:
    need('No show yet' in kmcp.text('read_log', which='show'), 'no picture out, no show')
kmcp.text('spout', on=True)
need(wait('Picture out: Spout'), 'the show starts when the picture goes out')
need(len(shows()) == max(1, n0), 'one folder for it')
kmcp.text('set_affect', name='Mirror', on=True)
need(wait('Modifiers on: Mirror'), 'Mirror on is noted')
kmcp.text('set_affect', name='Mirror', on=False)
need(wait('Modifiers on: none (was Mirror)'), 'and off')
kmcp.text('set_colors', color='#000000', background='#ffffff')   # (an earlier test may have left ink the colour of the paper)
kmcp.text('draw_stroke', points=[[.2, .3, .6], [.5, .6, .8], [.7, .4, .6]], duration_ms=200)
kmcp.text('clear_canvas')
need(wait('  Clear ('), 'Clear is noted')
kmcp.text('draw_stroke', points=[[.2, .3, .6], [.5, .6, .8], [.7, .4, .6]], duration_ms=200)
kmcp.text('run_menu', path='Show/Mark This')
need(wait('=== MARK 1 ==='), 'a mark')
time.sleep(1)
m = glob.glob(shows()[-1] + '/Mark 1 *.jpg')
need(len(m) == 1 and len(set(Image.open(m[0]).convert('L').resize((200, 120)).getdata())) > 3, 'with a picture of the drawing')
need(wait(', drawing Mark 1 '), 'and the drawing itself, named in the log')
def svg(k):
    end = time.time() + 8
    while time.time() < end:
        f = glob.glob(shows()[-1] + '/Mark %d *.svg' % k)
        if f: return f[0]
        time.sleep(.2)
f = svg(1); kmcp.text('clear_canvas')
need(f and '1' in kmcp.text('canvas_file', action='open_living', path=f, way='finished') and kmcp.obj('kinseam_status')['strokes'] > 0, 'cleared, it comes back from the mark')
im = Image.open(__import__('io').BytesIO(__import__('base64').b64decode(open(f).read().split('base64,')[1].split('"')[0])))
need(im.size[0] >= 640, 'other apps see a photo of it: %dx%d' % im.size)
need(not glob.glob(shows()[-1] + '/*.part'), 'nothing half written')
robot = os.environ['ROBOT'].split()
subprocess.run(robot + ['click', '700', '12'], check=False)   # the empty right of the menu bar: Kinseam has the keys
subprocess.run(robot + ['key', '700', '12', '77'], check=False)
need(wait('=== MARK 2 ==='), 'the M key marks too')
if kmcp.obj('replay', action='status')['ffmpeg']:
    kmcp.obj('replay', action='start'); time.sleep(4)
    for i in range(3): kmcp.text('run_menu', path='Show/Mark This')   # a nervous finger
    need(wait('Replay saved: ', 60), 'with the Replay Buffer on, a mark saves a replay')
    time.sleep(3)
    need(log().count('Replay saved: ') == 1 and log().count('=== MARK') == 5, 'three quick marks share one replay')
    kmcp.obj('replay', action='stop')
need(wait('Canvas '), "the canvas's size is there")
need(wait('Now: sound up to'), 'how it stands, with the minute picture')
small = [p for p in glob.glob(shows()[-1] + '/*.jpg') if 'Mark' not in p]
need(bool(small) and Image.open(small[0]).size[0] <= 640, 'small pictures: %d' % len(small))
need('=== MARK 1 ===' in kmcp.text('read_log', which='show', lines=200), 'read_log show reads it')
need('No new picture' not in log(), 'a picture that flows raises no alarm')
kmcp.text('run_menu', path='Show/Show Log')
need(wait('The Show Log was switched off'), 'unticked: the show is over')
n = len(shows()); time.sleep(2.5)
need(len(shows()) == n, 'and no other starts')
kmcp.text('run_menu', path='Show/Mark This'); time.sleep(1.5)
need(len(shows()) == n + 1 and '=== MARK 1 ===' in log(), 'a mark still works, in a show of its own')
kmcp.text('set_affect', name='Mirror', on=True); kmcp.text('clear_canvas'); time.sleep(2.5)
kmcp.text('set_affect', name='Mirror', on=False)
need('Clear (' not in log() and 'Mirror' not in log().split('=== MARK 1 ===')[1].split('\n', 1)[1], 'and only the marks: off is off')
kmcp.text('run_menu', path='Show/Show Log')
time.sleep(1.5)
subprocess.run(['pkill', '-TERM', '-f', '--', '-Dkinseam.showlogRun=true'])
need(wait('Kinseam closed', 10), 'closing Kinseam ends the show')
err = open(os.path.join(os.environ['KINSEAM_DIR'], 'showlog-run.log'), errors='replace').read()
need('AlcShow' not in err, 'no errors from it')
print(log())
print('SHOW LOG OK' if fails == 0 else 'FAILED %d' % fails)
sys.exit(1 if fails else 0)
PYEOF
rc=$?
pkill -f -- "-Dkinseam.showlogRun=true"
rm -rf "$OUT" "$D"
exit $rc
