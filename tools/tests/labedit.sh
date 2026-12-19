#!/bin/bash
# Recipe brushes and Edit: a saved Brush Lab recipe is a brush of its own (list_brushes,
# select_brush, the status); deleting it takes it away; module names still win; the Edit view of
# a built-in brush wires its sliders to the music and Save as preset keeps the wires.
# Run from the repo root after ./build.sh and ./build-module.sh modules-2.0/brushLab <run>/modules:
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/labedit.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.labeditRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt" "$KINSEAM_DIR/Brushes/Test Glow.brush"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dalchemy.audioDemo=true -Dkinseam.labeditRun=true -jar Kinseam.jar > labedit-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
KINSEAM_DIR="$KINSEAM_DIR" PART="${PART:-all}" timeout 300 "$PY" - <<'PYEOF'
import sys, os, json, time
sys.path.insert(0, 'tools/tests'); import kmcp
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
def brushes():
    return json.loads(kmcp.text('list_brushes'))['brushes']
def status():
    return json.loads(kmcp.text('kinseam_status'))

# ---- recipe brushes
kmcp.text('brush_lab', action='save', name='Test Glow', text='name = Test Glow\nlayer = lines\nL1.count = 3\n')
b = brushes()
need(any(x.startswith('Test Glow') for x in b), 'a saved recipe is in the brush list: %s' % [x for x in b if 'Glow' in x])
need(b.index(next(x for x in b if x.startswith('Test Glow'))) > b.index(next(x for x in b if x.startswith('Brush Lab'))), 'after the brushes that come with Kinseam')
need(not any(x.startswith('Swath') for x in b), 'built-in recipes are not separate brushes')
r = kmcp.text('select_brush', name='Test Glow')
st = status()
need(st.get('brush') == 'Brush Lab' and st.get('recipe') == 'Test Glow', 'select_brush picks Brush Lab with the recipe: %s / %s' % (st.get('brush'), st.get('recipe')))
need(any(x.startswith('Test Glow') and 'selected' in x for x in brushes()), 'the list marks the recipe brush as selected')
kmcp.text('draw_stroke', points=[[0.2, 0.5], [0.8, 0.5]], duration_ms=200)
kmcp.text('brush_lab', action='delete', name='Test Glow')
time.sleep(0.5)
need(not any(x.startswith('Test Glow') for x in brushes()), 'a deleted recipe leaves the list')
st = status()
need(st.get('brush') == 'Brush Lab' and st.get('recipe') not in (None, 'Test Glow'), 'Brush Lab stays on a recipe that exists: %s' % st.get('recipe'))
kmcp.text('select_brush', name='Glitter')
need(status().get('brush') == 'Glitter', 'select_brush still picks a module by name')

if os.environ.get('PART') != 'list':
    # ---- the Edit view of a built-in brush
    e = json.loads(kmcp.text('brush_lab', action='edit'))
    need(e.get('view') == 'brush' and e.get('brush') == 'Glitter', 'Edit on Glitter opens the brush view: %s' % e)
    sl = e.get('sliders', [])
    need(len(sl) > 0, 'the brush view lists Glitter\'s sliders: %s' % sl)
    s0 = sl[0] if sl else 'Size'
    kmcp.text('brush_lab', action='wire', key=s0, source='Kick', depth=50, smooth=10)
    m = kmcp.text('modulation', action='list')
    need(('Glitter/' + s0) in m and 'Kick' in m, 'a wire from the brush view is a Modulation binding: %s' % m[:200])
    kmcp.text('brush_lab', action='save_preset', name='Lab test')
    kmcp.text('brush_lab', action='unwire', key=s0)
    need(('Glitter/' + s0) not in kmcp.text('modulation', action='list'), 'unwire takes it off')
    kmcp.text('brush_presets', action='load', name='Lab test')
    need(('Glitter/' + s0) in kmcp.text('modulation', action='list'), 'loading the preset puts the wire back')
    kmcp.text('brush_lab', action='unwire', key=s0)
    kmcp.text('brush_presets', action='delete', name='Lab test')
    # review #1: a preset without a wire puts its own value back, not the wired slider's old home
    import re
    def size():
        t = kmcp.text('list_controls', brush='Glitter', filter=s0)
        m = re.search(r'Glitter/' + re.escape(s0) + r'\D*?(-?\d+)', t)
        return int(m.group(1)) if m else None
    kmcp.text('set_control', key='Glitter/' + s0, value=35)
    saved = size()
    kmcp.text('brush_lab', action='save_preset', name='Lab plain')
    kmcp.text('set_control', key='Glitter/' + s0, value=5)
    kmcp.text('brush_lab', action='wire', key=s0, source='Kick', depth=50, smooth=10)
    kmcp.text('brush_presets', action='load', name='Lab plain')
    time.sleep(0.5)
    need(('Glitter/' + s0) not in kmcp.text('modulation', action='list'), 'a preset without the wire takes it off')
    v = size()
    need(v == saved and v != 5, 'and the slider has the preset\'s value: %s (saved %s)' % (v, saved))
    kmcp.text('brush_presets', action='delete', name='Lab plain')
    kmcp.text('select_brush', name='Brush Lab')
    e = json.loads(kmcp.text('brush_lab', action='edit'))
    need(e.get('view') == 'recipe', 'Edit on Brush Lab opens the recipe view: %s' % e)

print('LABEDIT TESTS OK' if fails == 0 else 'LABEDIT TESTS FAILED %d' % fails)
sys.exit(1 if fails else 0)
PYEOF
rc=$?
pkill -f -- "-Dkinseam.labeditRun=true"
exit $rc
