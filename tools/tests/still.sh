#!/bin/bash
# Hush's Still through MCP, on the demo loop with breaks (8 s of music, 8 s almost silent):
# Motion holds in the quiet and moves with the music; "Brushes" leaves Motion running; you can
# still draw while it holds; turning Hush off lets go.
# Run from the repo root after ./build.sh and ./build-module.sh modules-2.0/hush <run>/modules:
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/still.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.stillRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dalchemy.audioDemo=true -Dalchemy.audioDemoBreak=8,8 -Dkinseam.stillRun=true -jar Kinseam.jar > still-run.log 2>&1 &)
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
def shot():
    r = kmcp.call('screenshot')
    return [c for c in r['content'] if c['type'] == 'image'][0]['data']
def level():
    return json.loads(kmcp.text('audio_status')).get('level') or 0
def wait(loud):
    # until the music is loud (or quiet) again, then a moment for Hush to ease
    t0 = time.time()
    while time.time() - t0 < 20 and (level() > 0.1) != loud:
        time.sleep(0.2)
    time.sleep(1.5)
def moving():
    a = shot(); time.sleep(0.6); return shot() != a
def strokes():
    return json.loads(kmcp.text('performance'))['strokes']
kmcp.text('clear_canvas')
kmcp.text('select_brush', name='Texture Fill')
kmcp.text('draw_shape', shape='circle', x=0.3, y=0.4, size=0.15); time.sleep(0.3)
kmcp.obj('motion', on=True, style='Together', spin=60, zoom=0, drift_x=0, drift_y=0, music=0, kick=0, breathe=0, centre='Middle')
need('on' in kmcp.text('set_affect', name='Hush', on=True), 'Hush turns on')
for k, v in [('Hush/Still', 'Brushes and Motion'), ('Hush/Ease', 1), ('Hush/Grey', 0), ('Hush/Dim', 0), ('Hush/Listen', 'Quiet parts')]:
    kmcp.text('set_control', key=k, value=v)
wait(True)
need(moving(), 'Motion moves while the music plays')
wait(False)
need(not moving(), 'everything holds in the quiet')
# drawing still works while it holds
n = strokes()
kmcp.text('draw_stroke', points=[[0.6, 0.6], [0.7, 0.65], [0.8, 0.6]], duration_ms=300); time.sleep(0.5)
need(strokes() > n, 'you can still draw while it holds')
wait(True)
need(moving(), 'and it moves again when the music comes back')
# Brushes only: Motion keeps going in the quiet
kmcp.text('set_control', key='Hush/Still', value='Brushes')
wait(False)
need(moving(), '"Brushes" leaves Motion running in the quiet')
# a live brush holds: Waveform Calligraphy's wet ink sways even in silence
kmcp.obj('motion', on=False)
kmcp.text('clear_canvas')
kmcp.text('select_brush', name='Waveform Calligraphy')
kmcp.text('set_control', key='Hush/Still', value='Off')
wait(False)
kmcp.text('draw_stroke', points=[[0.2, 0.5], [0.4, 0.45], [0.6, 0.55], [0.8, 0.5]], duration_ms=600); time.sleep(0.8)
need(moving(), 'with Still off the wet ink sways in the quiet')
kmcp.text('set_control', key='Hush/Still', value='Brushes'); time.sleep(0.3)
need(not moving(), 'with Still on Brushes it holds')
kmcp.text('set_control', key='Hush/Still', value='Off'); time.sleep(0.3)
need(moving(), 'and sways again when Still is off')
kmcp.text('clear_canvas')
kmcp.text('select_brush', name='Texture Fill')
kmcp.text('draw_shape', shape='circle', x=0.3, y=0.4, size=0.15); time.sleep(0.3)
kmcp.obj('motion', on=True)
wait(False)
# Hush off lets go at once, even in the quiet
kmcp.text('set_control', key='Hush/Still', value='Brushes and Motion')
time.sleep(1.0)
held = not moving()
kmcp.text('set_affect', name='Hush', on=False); time.sleep(0.3)
need(held and moving(), 'turning Hush off lets go (held before: %s)' % held)
kmcp.obj('motion', on=False)
kmcp.text('clear_canvas')
print('STILL TESTS ' + ('OK' if fails == 0 else 'FAILED'))
sys.exit(1 if fails else 0)
PYEOF
code=$?
pkill -f -- "-Dkinseam.stillRun=true"
exit $code
