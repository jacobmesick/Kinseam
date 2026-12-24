#!/bin/bash
# Docking: tool panels as tabs in the side bays, the named layouts (Perform, Build Brushes, Set Up),
# Save Current as / Reset, and Tab keeping the status in sight. Puts the arrangement back at the end.
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/docking.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.dockingRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dkinseam.dockingRun=true -Dkinseam.noPictures=true -jar Kinseam.jar > docking-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" </dev/null >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
sleep 2

KINSEAM_DIR="$KINSEAM_DIR" timeout 300 "$PY" - <<'PYEOF'
import sys, os, json, time
sys.path.insert(0, 'tools/tests'); import kmcp
kmcp.TIMEOUT = 60
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1

def lay(**a):
    r = kmcp.text('layout', **a)
    time.sleep(0.8)
    return r
def state():
    return json.loads(kmcp.text('layout', action='list'))
def where(s, k): return s['panels'][k]['where']
def opened(s, k): return s['panels'][k]['open']

start = state()
need(set(start['layouts']) == {'Perform', 'Build Brushes', 'Set Up'}, 'three layouts: %s' % start['layouts'])
# keep how things were (in the Set Up slot) to put back at the end
lay(action='save', name='Set Up')

lay(action='reset')
said = lay(action='apply', name='Perform')
s = state()
need(where(s, 'dock') == 'left' and opened(s, 'dock'), 'Perform: the brush list on the left, open')
need(where(s, 'scenes') == 'right' and opened(s, 'scenes') and s['right_tabs'] == ['Scenes'], 'Perform: Scenes alone on the right: %s' % s['right_tabs'])
need(not opened(s, 'brushpanel') and not opened(s, 'lab'), 'Perform: nothing else open')

lay(action='apply', name='Set Up')
s = state()
need(all(where(s, k) == 'right' and opened(s, k) for k in ('spout', 'layers', 'effects')), 'Set Up: Spout, Visual Performance, Effects on the right')
need(len(s['right_tabs']) == 3 and 'Effects' in s['right_tabs'], 'as three tabs: %s' % s['right_tabs'])
need(not opened(s, 'scenes'), 'Set Up: Scenes closed')
need(opened(s, 'dock') and where(s, 'dock') == 'left', 'Set Up: Audio on the left')

lay(action='apply', name='Build Brushes')
s = state()
need(where(s, 'brushpanel') == 'right' and opened(s, 'brushpanel') and opened(s, 'lab'), 'Build Brushes: Brushes panel right, Brush Lab open')
need(not opened(s, 'spout') and not opened(s, 'effects'), 'Build Brushes: the Set Up panels are closed')

# a panel moved next to the brush list: the dock's own two tabs join the strip
lay(action='apply', name='Perform')
lay(action='move', panel='scenes', where='left')
s = state()
need(s['left_tabs'] == ['BRUSHES', 'AUDIO', 'Scenes'], 'Scenes moved left shares the strip with BRUSHES / AUDIO: %s' % s['left_tabs'])
need(s['right_tabs'] == [] and opened(s, 'scenes'), 'and left the right side, still open')
os.system('import -window root /tmp/claude-0/s/790428039647/scratchpad/docking-left.png 2>/dev/null')

# Save Current as, then another layout, then back
lay(action='save', name='Perform')
lay(action='apply', name='Build Brushes')
lay(action='apply', name='Perform')
s = state()
need(where(s, 'scenes') == 'left' and opened(s, 'scenes'), 'Save Current as Perform keeps Scenes on the left')
lay(action='reset')
lay(action='apply', name='Perform')
s = state()
need(where(s, 'scenes') == 'right', 'Reset: Perform puts Scenes back on the right')

# Tab: everything hidden but the canvas and the status
said = lay(action='hide_all')
s = state()
need(s['hidden'] and s['status_floating'], 'Tab hides everything and the status floats: %s' % said)
os.system('import -window root /tmp/claude-0/s/790428039647/scratchpad/docking-tab.png 2>/dev/null')
lay(action='hide_all')
s = state()
need(not s['hidden'] and not s['status_floating'] and opened(s, 'scenes') and opened(s, 'dock'), 'Tab again: the status is back in the menu bar, the panels back')

try:
    kmcp.text('layout', action='apply', name='Nope')
    need(False, 'an unknown layout is refused')
except Exception as e:
    need('No layout' in str(e), 'an unknown layout is refused: ' + str(e)[:60])

# put things back as they were
lay(action='move', panel='scenes', where='window')
for k in ('scenes', 'echoes', 'palette', 'clips', 'songs', 'player', 'spout', 'layers', 'effects'):
    lay(action='move', panel=k, where=start['panels'][k]['where'])
lay(action='apply', name='Set Up')
lay(action='reset')
print('FAILED %d' % fails if fails else 'DOCKING OK')
sys.exit(1 if fails else 0)
PYEOF
rc=$?
pkill -f -- "-Dkinseam.dockingRun=true"
exit $rc
