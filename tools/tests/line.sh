#!/bin/bash
# The plain Line: still while music plays until its Music is turned on, and strokes of Alchemy's old
# brushes in a saved canvas (drawn in .58) that go on moving whatever Line is set to, also when saved again.
# Run from the repo root after ./build.sh and ./build-module.sh modules-2.0/line <run>/modules:
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/line.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.lineRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dalchemy.audioDemo=true -Dkinseam.noPictures=true -Dkinseam.lineRun=true -jar Kinseam.jar > line-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
KINSEAM_DIR="$KINSEAM_DIR" timeout 150 "$PY" - <<'PYEOF'
import sys, os, re, time
sys.path.insert(0, 'tools/tests'); import kmcp
T = kmcp.text
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
D = os.environ['KINSEAM_DIR']; OLD = os.path.abspath('tools/tests/data/speed-shapes-58.kcanvas')
def outline():
    out = os.path.join(D, 'line-test.svg')
    if os.path.exists(out): os.remove(out)
    T('canvas_file', action='export_vector', path=out)
    for i in range(40):
        if os.path.exists(out) and re.search(r'</svg\s*>', open(out).read()): break
        time.sleep(.1)
    s = open(out).read(); os.remove(out)
    return tuple(re.findall(r'<path[^>]*?\sd="([^"]*)"', s))
def looks(n=8):
    l = []
    for i in range(n): l.append(outline()); time.sleep(.17)
    return l
def moving(l): return len(set(l)) > len(l) // 2
def music(on): T('set_control', key='Line/Music', value=on); time.sleep(.3)
def stroke(): T('draw_stroke', points=[[.3, .4], [.45, .4], [.6, .4]], duration_ms=400); time.sleep(.5)

T('select_brush', name='Line'); T('set_pen', style='stroke', line_width=3); T('clear_canvas'); time.sleep(.5)
none = len(outline()); stroke(); l = looks()
need(len(l[0]) == none + 1 and len(set(l)) == 1, 'a new Line stays still while music plays (%d looks at it, %d different)' % (len(l), len(set(l))))
nums = [float(v) for v in re.findall(r'-?\d+\.?\d*', l[0][-1])]; y = nums[1::2]
need(max(y) - min(y) < 3, 'and a straight stroke is straight (%.1f px)' % (max(y) - min(y)))
music(True); need(moving(looks()), 'Music on: it moves')
music(False); need(len(set(looks())) == 1, 'Music off again: still')

for what, path in (('an old canvas', OLD), ('saved again', os.path.join(D, 'line-test.kcanvas'))):
    if path != OLD: T('canvas_file', action='save', path=path)
    T('clear_canvas'); T('canvas_file', action='open', path=path); time.sleep(.6)
    need(moving(looks()), what + ": the Speed Shapes stroke moves with the music, Line's Music off")
stroke(); l = looks()
need(moving([k[0] for k in l]) != moving([k[-1] for k in l]), 'a Line drawn next to it stays still')
os.remove(os.path.join(D, 'line-test.kcanvas')); T('clear_canvas')
sys.exit(1 if fails else 0)
PYEOF
code=$?
grep -a "^java.*Exception\|^Exception" "$KINSEAM_DIR/line-run.log" && { echo "FAIL errors in the log"; code=1; }
pkill -f -- "-Dkinseam.lineRun=true"
exit $code
