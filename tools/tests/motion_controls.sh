#!/bin/bash
# Motion as controls through MCP: Motion/... sliders, lists, On and a pad per style; kept in step
# with the motion tool; MIDI-mappable; modulated by the music without the music's moves being
# saved as the setting; scenes keep the modulation.
# Run from the repo root after ./build.sh:
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/motion_controls.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.motionCtlRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dalchemy.audioDemo=true -Dkinseam.motionCtlRun=true -jar Kinseam.jar > motion-ctl-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
KINSEAM_DIR="$KINSEAM_DIR" timeout 120 "$PY" - <<'PYEOF'
import sys, json, time, os
sys.path.insert(0, 'tools/tests'); import kmcp
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
def ctl(key):
    r = json.loads(kmcp.text('list_controls', filter=key))
    return [x for x in r if x['key'] == key][0]
for k in ['Spin', 'Zoom', 'Drift X', 'Drift Y', 'Music', 'Kick push']:
    kmcp.call('modulation', action='remove', key='Motion/' + k)   # left over from an earlier run
kmcp.obj('motion', on=False, style='Together', spin=5, zoom=0, drift_x=0, drift_y=0, music=0, kick=0, breathe=0, centre='Middle')
keys = [x['key'] for x in json.loads(kmcp.text('list_controls', filter='Motion/'))]
want = ['Motion/Spin', 'Motion/Zoom', 'Motion/Drift X', 'Motion/Drift Y', 'Motion/Music', 'Motion/Kick push',
        'Motion/Style', 'Motion/Breathe', 'Motion/Centre', 'Motion/On',
        'Motion/Together', 'Motion/Each stroke', 'Motion/Scatter', 'Motion/Whirlpool']
need(all(k in keys for k in want), 'Motion has its controls: %s' % keys)
kmcp.text('set_control', key='Motion/Spin', value=40)
kmcp.text('set_control', key='Motion/Breathe', value='Every 4 bars')
r = kmcp.obj('motion')
need(r['spin'] == 40 and r['breathe'] == 4, 'set_control moves Motion: %s' % r)
kmcp.obj('motion', zoom=-33, centre='Pen'); time.sleep(0.5)
z, c = ctl('Motion/Zoom')['value'], ctl('Motion/Centre')['value']
need(z == -33 and c == 'Pen', 'the motion tool moves the controls: %s %s' % (z, c))
kmcp.text('set_control', key='Motion/Scatter', value=1); time.sleep(0.3)
r = kmcp.obj('motion')
need(r['on'] is True and r['style'] == 'Scatter', 'the Scatter pad picks Scatter and turns Motion on: %s' % r)
need(ctl('Motion/On')['value'] is True, 'and the On switch shows it')
kmcp.text('set_control', key='Motion/On', value=False); time.sleep(0.3)
need(kmcp.obj('motion')['on'] is False, 'the On switch turns Motion off')
m = kmcp.text('midi_mappings', action='map', key='Motion/Whirlpool', note=60)
need('Motion/Whirlpool' in kmcp.text('midi_mappings', action='list'), 'a style pad can be mapped to MIDI')
kmcp.text('midi_mappings', action='unmap', key='Motion/Whirlpool')
# modulation: the beat moves Zoom while Motion runs; the setting stays at its home
kmcp.obj('motion', zoom=10, on=True)
kmcp.text('modulation', action='set', key='Motion/Zoom', source='Beat', depth=80, smooth=0)
seen = set()
for i in range(25):
    seen.add(ctl('Motion/Zoom')['value']); time.sleep(0.08)
need(len(seen) > 3 and max(seen) > 20, 'the beat moves the Zoom slider: %s' % sorted(seen))
need(kmcp.obj('motion')['zoom'] == 10, 'the motion tool reports the setting (its home), not the beat')
kmcp.text('set_control', key='Motion/Spin', value=41)    # saves Motion while Zoom is moving
kmcp.text('scenes', action='save', name='ZZ motion ctl'); time.sleep(0.5)
d = os.environ['KINSEAM_DIR']
f = [os.path.join(d, 'Scenes', n) for n in os.listdir(os.path.join(d, 'Scenes')) if n.startswith('ZZ motion ctl')]
txt = open(f[0]).read() if f else ''
mline = [l for l in txt.splitlines() if l.startswith('motion=')]
need(mline and mline[0].split(';')[3] == '10', "the scene keeps Zoom's own setting, not the beat's: %s" % mline)
need('Motion/Zoom' in txt and 'Beat' in txt, 'and the modulation on Motion/Zoom')
for n in f: os.remove(n)
kmcp.text('modulation', action='remove', key='Motion/Zoom'); time.sleep(0.5)
need(ctl('Motion/Zoom')['value'] == 10, 'removing it puts the slider back home')
kmcp.obj('motion', on=False, style='Together', spin=5, zoom=5, breathe=0, centre='Middle')
print('MOTION CONTROLS TESTS ' + ('OK' if fails == 0 else 'FAILED'))
sys.exit(1 if fails else 0)
PYEOF
code=$?
pkill -f -- "-Dkinseam.motionCtlRun=true"
exit $code
