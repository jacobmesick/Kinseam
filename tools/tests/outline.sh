#!/bin/bash
# The stroke outline through MCP: it shows on the canvas on screen and never in the output
# (what Spout / Syphon / NDI send); Recent fades after a few seconds; View > Stroke Outline sets it.
# Run from the repo root after ./build.sh:
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/outline.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.outlineRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
# start from the default Recent time, whatever an earlier run (one cut short, say) left saved
P="$HOME/.java/.userPrefs/org/alchemy/kinseam/prefs.xml"
[ -f "$P" ] && sed -i '/key="strokeOutlineRecentMs"/d' "$P"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dkinseam.outlineRun=true -jar Kinseam.jar > outline-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
KINSEAM_DIR="$KINSEAM_DIR" timeout 200 "$PY" - <<'PYEOF'
import sys, json, time
sys.path.insert(0, 'tools/tests'); import kmcp
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
def shot(view):
    r = kmcp.call('screenshot', view=view, format='png')
    return [c for c in r['content'] if c['type'] == 'image'][0]['data']
def outline(name):
    return kmcp.text('run_menu', path='View/Stroke Outline/' + name)
menu = kmcp.text('list_menu', filter='Stroke Outline')
need('Stroke Outline/Recent' in menu and 'Stroke Outline/All' in menu, 'View > Stroke Outline is in the menu')
outline('Off')
kmcp.text('clear_canvas')
kmcp.text('select_brush', name='Texture Fill')
kmcp.text('draw_stroke', points=[[0.2, 0.5], [0.4, 0.4], [0.6, 0.6], [0.8, 0.5]], duration_ms=400); time.sleep(0.8)
canvas_off, out_off = shot('canvas'), shot('output')
outline('All'); time.sleep(0.5)
need(shot('canvas') != canvas_off, 'All: the outline shows on screen')
need(shot('output') == out_off, 'All: the output is untouched')
time.sleep(4.5); outline('Recent'); time.sleep(0.5)
need(shot('canvas') == canvas_off, 'Recent: an old stroke has no outline')
kmcp.text('draw_stroke', points=[[0.2, 0.3], [0.5, 0.25], [0.8, 0.3]], duration_ms=300); time.sleep(0.6)

outline('Off'); time.sleep(0.4); canvas_off2 = shot('canvas')
outline('Recent'); time.sleep(0.4)
need(shot('canvas') != canvas_off2, 'Recent: a new stroke is outlined')
time.sleep(5.5)
need(shot('canvas') == canvas_off2, 'Recent: the outline fades away after a few seconds')
outline('Off')
kmcp.text('clear_canvas')
print('OUTLINE TESTS ' + ('OK' if fails == 0 else 'FAILED'))
sys.exit(1 if fails else 0)
PYEOF
code=$?
pkill -f -- "-Dkinseam.outlineRun=true"
exit $code
