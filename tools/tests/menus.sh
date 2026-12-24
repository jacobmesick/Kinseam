#!/bin/bash
# Menus by task (File, Edit, Draw, Brushes, Audio, Output, Show, View, Settings, Open In, Help), old paths
# still run (scripts and MIDI say "Session/Scenes..."), and Settings > All Settings... opens one window.
# Run from the repo root after ./build.sh:
#   KINSEAM_DIR=<a working Kinseam folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/menus.sh
set -u
pkill -f -- "-Dkinseam.menusRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
  -Dkinseam.menusRun=true -Dkinseam.noPictures=true -jar Kinseam.jar > menus-run.log 2>&1 &)
up=0
for i in $(seq 60); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
[ $up = 1 ] || { echo "FAIL Kinseam did not start"; exit 1; }

KINSEAM_DIR="$KINSEAM_DIR" SHOT="${SHOT:-/tmp/menus.png}" SHOT2="${SHOT2:-/tmp/setup.png}" "$PY" - <<'PYEOF'
import sys, os, time, json, subprocess
sys.path.insert(0, 'tools/tests'); import kmcp
kmcp.TIMEOUT = 60
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
def status():
    return json.loads(kmcp.text('kinseam_status'))

menu = kmcp.text('list_menu')
tops = []
for line in menu.splitlines():
    t = line.strip().strip('",[]')
    if '/' in t and t.split('/')[0] not in tops:
        tops.append(t.split('/')[0])
need(tops == ['File', 'Edit', 'Draw', 'Brushes', 'Audio', 'Output', 'Show', 'View', 'Settings', 'Open In', 'Help'], 'menus by task: %s' % tops)
need('Session/' not in menu, 'no grab-bag Session menu')
for item in ('Draw/Steady Hand/Light', 'Brushes/Brush Lab...', 'Audio/Player...', 'Output/Replay Buffer', 'Show/Scenes...',
             'File/Keep Canvas Between Restarts', 'Settings/All Settings...'):
    need(item in menu, 'the menu has ' + item)

r = kmcp.call('run_menu', path='Settings/Steady Hand/Medium')
need(not r.get('isError') and '[on]' in [l for l in kmcp.text('list_menu', filter='Steady Hand/Medium').splitlines() if 'Medium' in l][0],
     'an old path (Settings/Steady Hand/Medium) still runs')
kmcp.text('run_menu', path='Draw/Steady Hand/Light')

kmcp.text('run_menu', path='Settings/All Settings...')
time.sleep(1.5)
need(status().get('settings_window') is True, 'All Settings... opens the Settings window')
subprocess.run(['import', '-window', 'root', os.environ['SHOT']], check=False)

kmcp.text('run_menu', path='Help/Check My Setup...')
for i in range(30):
    if status().get('setup_window'): break
    time.sleep(0.3)
need(status().get('setup_window') is True, 'Help > Check My Setup... opens its window')
time.sleep(4)   # the probes run in the background
subprocess.run(['import', '-window', 'root', os.environ.get('SHOT2', '/tmp/setup.png')], check=False)
log = open(os.path.join(os.environ['KINSEAM_DIR'], 'menus-run.log'), errors='replace').read()
need('Exception' not in log.split('Help/Check My Setup')[-1] if 'Help/Check My Setup' in log else 'AlcSetupCheck' not in log,
     'and nothing went wrong while it checked')

print('MENUS OK' if fails == 0 else 'FAILED %d' % fails)
sys.exit(1 if fails else 0)
PYEOF
rc=$?
pkill -f -- "-Dkinseam.menusRun=true"
exit $rc
