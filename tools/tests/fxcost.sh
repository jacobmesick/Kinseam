#!/bin/bash
# Effects cost: with Draw with: Graphics card and the effects on, the card times each effects stage
# and brush_cost live reports them; with the effects off they cost nothing. Skipped without a card.
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/fxcost.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
pkill -f -- "-Dkinseam.fxRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true -Dkinseam.fxRun=true \
   -Dkinseam.gpu=true -Dkinseam.noPictures=true -Dalchemy.audioDemo=true -jar Kinseam.jar > fx-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
sleep 3
KINSEAM_DIR="$KINSEAM_DIR" timeout 200 "$PY" - <<'PYEOF'
import sys, json, time
sys.path.insert(0, 'tools/tests'); import kmcp
kmcp.TIMEOUT = 60
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
g = json.dumps(kmcp.obj('performance'))
if 'not available' in g or 'Graphics card' not in g:
    print('SKIP no graphics card: ' + g[:120]); print('FX COST OK'); sys.exit(0)
kmcp.text('effects', on=True, settings={"Trails": 70, "Glow": 60, "Blur": 30, "Kaleidoscope": 6})
kmcp.text('select_brush', name='Glitter')
kmcp.text('draw_stroke', points=[[0.1, 0.5, 0.8], [0.5, 0.4, 0.8], [0.9, 0.5, 0.8]], duration_ms=400)
time.sleep(4)
r = kmcp.obj('brush_cost', action='live')
st = r.get('effects_by_stage_ms', {})
need(isinstance(r.get('effects_ms'), (int, float)) and r['effects_ms'] > 0, 'the card times the effects: %s ms' % r.get('effects_ms'))
need(len(st) == 5 and all(st[k] > 0 for k in ('Trails', 'Glow', 'Blur')), 'stage by stage: %s' % st)
kmcp.text('effects', on=False, settings={"Trails": 70, "Glow": 40, "Blur": 0, "Kaleidoscope": 0})   # (the defaults: leave no trace)
time.sleep(3.5)
r = kmcp.obj('brush_cost', action='live')
need(r.get('effects_ms') == 0, 'effects off: they cost nothing (%s)' % r.get('effects_ms'))
print('FX COST OK' if fails == 0 else 'FX COST FAILED %d' % fails)
sys.exit(1 if fails else 0)
PYEOF
rc=$?
pkill -f -- "-Dkinseam.fxRun=true"
grep -q "Exception" "$KINSEAM_DIR/fx-run.log" && { echo "FAIL exceptions in the log"; grep -m3 -A3 Exception "$KINSEAM_DIR/fx-run.log"; exit 1; }
exit $rc
