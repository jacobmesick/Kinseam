#!/bin/bash
# Drawing by hand: a pen that reports 250 times a second must not have the canvas painted 250 times a second,
# a Clear pressed right after the stroke comes at once, and the input log says what arrived.
# Run from the repo root after ./build.sh and ./build-module.sh modules-2.0/brushLab <run>/modules:
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/drawrate.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.rateRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt" "$KINSEAM_DIR/kinseam-input.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dalchemy.audioDemo=true -Dkinseam.noPictures=true -Dkinseam.rateRun=true -jar Kinseam.jar > rate-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
KINSEAM_DIR="$KINSEAM_DIR" JAVA="$JAVA" timeout 200 "$PY" - <<'PYEOF'
import sys, os, json, time, re, subprocess
sys.path.insert(0, 'tools/tests'); import kmcp
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
run = os.environ['KINSEAM_DIR']
kmcp.text('select_brush', name='Folded Nib')
kmcp.text('clear_canvas'); time.sleep(5)
# (clear of the panels, open or not)
cmds = ['move 640 420', 'down']
for k in range(5):
    cmds += ['drag 1120 %d' % (440 + 12 * k), 'drag 1120 %d' % (560 + 12 * k), 'drag 640 %d' % (560 + 12 * k), 'drag 640 %d' % (440 + 12 * k)]
pen = subprocess.Popen([os.environ['JAVA'], 'tools/tests/robot/Pen.java'] + cmds + ['wait 100', 'up'])
seen = []
while pen.poll() is None:
    try:
        r = open(os.path.join(run, 'kinseam-perf.txt'), errors='replace').read()
        paints = float(re.search(r'Screen repaints: ([\d.]+)', r).group(1))
        asked = re.search(r'pen / mouse input\s+[\d.]+\s+(\d+)', r)
        seen.append((float(asked.group(1)) if asked else 0, paints))
    except (OSError, AttributeError):
        pass
    time.sleep(0.5)
busy = [s for s in seen if s[0] >= 120]
need(len(busy) > 0, 'the pointer really moved often enough (events a second, paints a second): %s' % sorted(set(seen))[-4:])
if busy:
    worst = max(p for _, p in busy)
    need(worst <= 100, 'the canvas is painted at most about twice a frame while drawing: %.0f a second' % worst)
time.sleep(1)
def pixels():
    import base64, io
    from PIL import Image
    r = kmcp.call('screenshot', format='png', max_width=800)
    im = Image.open(io.BytesIO(base64.b64decode([c for c in r['content'] if c['type'] == 'image'][0]['data']))).convert('L')
    lo = im.getextrema()
    return lo[1] - lo[0]
need(pixels() > 40, 'the whole stroke is on the canvas')
# a wide stroke and then Clear (Ctrl+Backspace) at once: it must not wait behind the painting
r = subprocess.run([os.environ['JAVA'], 'tools/tests/robot/Pen.java'] + cmds[:12] + ['up', 'ctrlkey BACK_SPACE'])
time.sleep(1)
need(pixels() < 40, 'Clear right after a stroke clears')
time.sleep(4)
log = open(os.path.join(run, 'kinseam-input.txt')).read()
need('canvas took 1' in log and 'cleared 1' in log and 'press 1' in log, 'the input log has the press, and the Clear')
need('BACK' not in log and 'keys 2' in log, 'the input log counts keys and does not name them')
sys.exit(1 if fails else 0)
PYEOF
code=$?
pkill -f -- "-Dkinseam.rateRun=true"
for i in $(seq 30); do pgrep -f -- "-Dkinseam.rateRun=true" >/dev/null || break; sleep 1; done
exit $code
