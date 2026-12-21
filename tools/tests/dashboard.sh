#!/bin/bash
# The Dashboard: a Brush Lab brush's pins (and its Variation list) sit at the top of the Properties
# panel, larger, above an All settings divider; all eight pins show there; a Lab brush with no pins
# shows a hint; other brushes have no dashboard; closing the panel hands the controls back as before.
# Run from the repo root after ./build.sh and ./build-module.sh modules-2.0/brushLab <run>/modules:
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/dashboard.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.dashRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt" "$KINSEAM_DIR/Brushes/Dash Five.brush" "$KINSEAM_DIR/Brushes/Dash None.brush"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dalchemy.audioDemo=true -Dkinseam.dashRun=true -jar Kinseam.jar > dash-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
KINSEAM_DIR="$KINSEAM_DIR" timeout 300 "$PY" - <<'PYEOF'
import sys, os, json, time
sys.path.insert(0, 'tools/tests'); import kmcp
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
def panel():
    time.sleep(0.6)
    return json.loads(kmcp.text('show_panel', panel='brushes'))
def names(rows): return [r['label'] for r in rows]

kmcp.text('select_brush', name='Brush Lab')
kmcp.text('set_control', key='Brush Lab/Recipe', value='Ink Brush')
p = panel()
d, s = p.get('dashboard', []), p.get('settings', [])
need(names(d) == ['Width', 'Taper', 'Jitter'], 'Ink Brush: its three pins are the dashboard, in order: %s' % names(d))
need('Size' in names(s) and 'Reaction' in names(s) and 'Width' not in names(s), 'the rest are under All settings: %s' % names(s))
if d and s:
    big = min(r['width'] for r in d)
    small = max(r['width'] for r in s if r['kind'] == 'slider')
    need(big > small, 'dashboard sliders are larger (%d > %d)' % (big, small))

kmcp.text('brush_lab', action='save', name='Dash Five', text='name = Dash Five\nlayer = dots\nL1.size = 6\nL1.spacing = 10\n'
          'path.smooth = 10\n'
          'pins = L1.size, L1.spacing, L1.scatter, path.smooth, path.wave\n'
          'variation = Calm\n[Calm] L1.size = 4\n')
kmcp.text('select_brush', name='Dash Five')
d = panel().get('dashboard', [])
need(len([r for r in d if r['kind'] == 'slider']) == 5, 'all five pins show on the dashboard (no More pins there): %s' % names(d))
need(not any(r['label'] == 'More pins' for r in panel().get('settings', [])), 'no More pins button in the panel')
need(d and d[0]['label'] == 'Variation', 'a brush with variations: the Variation list leads the dashboard: %s' % names(d))

kmcp.text('brush_lab', action='save', name='Dash None', text='name = Dash None\nlayer = dots\n')
kmcp.text('select_brush', name='Dash None')
d = panel().get('dashboard', [])
need(len(d) == 1 and d[0]['kind'] == 'hint', 'a Lab brush with no pins: the dashboard is a hint: %s' % d)

kmcp.text('select_brush', name='Glitter')
p = panel()
need(p.get('dashboard', []) == [], 'other brushes have no dashboard: %s' % p.get('dashboard'))
need(len(p.get('settings', [])) > 0, 'their settings show as before')

kmcp.text('select_brush', name='Dash Five')
panel()
kmcp.text('show_panel', panel='brushes', show=False); time.sleep(0.5)
c = json.loads(kmcp.text('list_controls', brush='Brush Lab'))
pins = [x for x in c if x.get('key', '').startswith('Brush Lab/Pin')]
need(len(pins) >= 5, 'closing the panel hands the pins back to the toolbar (%d)' % len(pins))
kmcp.text('brush_lab', action='delete', name='Dash Five')
kmcp.text('brush_lab', action='delete', name='Dash None')
print('DASHBOARD OK' if fails == 0 else 'DASHBOARD FAILED (%d)' % fails)
sys.exit(1 if fails else 0)
PYEOF
code=$?
pkill -f -- "-Dkinseam.dashRun=true"
for i in $(seq 30); do pgrep -f -- "-Dkinseam.dashRun=true" >/dev/null || break; sleep 1; done
exit $code
