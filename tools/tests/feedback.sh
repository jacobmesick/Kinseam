#!/bin/bash
# Feedback: a key press flashes what it did at once (W: "Swap colours"; a number key: "Brush: <name>"),
# and a long job (saving the replay) shows in the status while it runs and is gone after.
# Run from the repo root after ./build.sh:
#   KINSEAM_DIR=<a working Kinseam folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/feedback.sh
set -u
JBIN=$(dirname "$JAVA")
D=$(mktemp -d); "$JBIN/javac" -d "$D" tools/tests/org/alchemy/core/RobotDrag.java || { echo "FAIL compile RobotDrag"; exit 1; }
pkill -f -- "-Dkinseam.feedbackRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
  -Dkinseam.feedbackRun=true -Dkinseam.noPictures=true -jar Kinseam.jar > feedback-run.log 2>&1 &)
up=0
for i in $(seq 60); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
[ $up = 1 ] || { echo "FAIL Kinseam did not start"; exit 1; }
sleep 3

KINSEAM_DIR="$KINSEAM_DIR" ROBOT="$JBIN/java -cp $D org.alchemy.core.RobotDrag" SHOT="${SHOT:-/tmp/feedback.png}" "$PY" - <<'PYEOF'
import sys, os, time, json, subprocess
sys.path.insert(0, 'tools/tests'); import kmcp
kmcp.TIMEOUT = 60
D = os.environ['KINSEAM_DIR']
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
def status():
    return json.loads(kmcp.text('kinseam_status'))
def key(code):
    # a click on the empty right of the menu bar gives the window the keys without drawing
    subprocess.run(os.environ['ROBOT'].split() + ['click', '700', '12'], check=False)
    subprocess.run(os.environ['ROBOT'].split() + ['key', '700', '12', str(code)], check=False)

key(87)   # W: Swap Colours
time.sleep(0.3)
s = status()
need((s.get('last_flash') or '').lower().startswith('swap colo'), 'W flashes what it did: %r' % s.get('last_flash'))
subprocess.run(['import', '-window', 'root', os.environ['SHOT']], check=False)
key(87)   # and back
time.sleep(0.3)

before = s['brush']
key(50)   # 2: the second brush in the toolbar
time.sleep(0.4)
s = status()
flash = s.get('last_flash') or ''
if s['brush'] != before:
    need(flash == 'Brush: ' + s['brush'], 'a number key flashes the brush it picked: %r' % flash)
else:
    need(len(flash) > 0, 'a number key flashes something: %r' % flash)
kmcp.text('select_brush', name=before)

# a long job shows in the status while it runs
r = kmcp.call('replay', action='start')
time.sleep(5)
kmcp.text('draw_stroke', points=[[0.2 + i / 40.0, 0.5] for i in range(20)], duration_ms=300)
time.sleep(4)
import threading
saver = threading.Thread(target=lambda: kmcp.call('replay', action='save', seconds=15))
saver.start()   # the save waits until it is written: watch the status meanwhile
seen = None
for i in range(60):
    b = status().get('busy')
    if b:
        seen = b
        break
    time.sleep(0.05)
log = open(os.path.join(D, 'feedback-run.log'), errors='replace').read()
need(seen is not None and seen.startswith('Saving the replay') or 'busy - Saving the replay' in log,
     'saving the replay shows as a job: %r' % seen)
saver.join(120)
for i in range(20):
    if not status().get('busy'):
        break
    time.sleep(0.5)
need(status().get('busy') is None, 'and it goes when the save is done')
kmcp.call('replay', action='stop')

print('FEEDBACK OK' if fails == 0 else 'FAILED %d' % fails)
sys.exit(1 if fails else 0)
PYEOF
rc=$?
pkill -f -- "-Dkinseam.feedbackRun=true"
exit $rc
