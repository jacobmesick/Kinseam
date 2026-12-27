#!/bin/bash
# The Show List in the whole app: added from the brush list, each brush gets its test stroke, Page Down and Page Up step
# through it with real keys, rows are clicked and dragged with a real mouse, a deleted variation is passed over, and the
# list and its tab are there after a restart.
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/showlist.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
rm -f "$KINSEAM_DIR/show-list.txt"
run() {
  rm -f "$KINSEAM_DIR/mcp/port.txt"
  (cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true -Dkinseam.showlistRun=true \
     -Dkinseam.noCosts=true -jar Kinseam.jar > showlist-run.log 2>&1 &)
  for i in $(seq 45); do
    KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && return 0
    sleep 1
  done
  echo "FAIL Kinseam starts with MCP"; exit 1
}
stop() { pkill -f -- "-Dkinseam.showlistRun=true"; for i in $(seq 20); do pgrep -f -- "-Dkinseam.showlistRun=true" >/dev/null || break; sleep 0.5; done; }
cat > "$KINSEAM_DIR/showlist_lib.py" <<'PYEOF'
import sys, os, json, time, subprocess
sys.path.insert(0, 'tools/tests'); import kmcp
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what, flush=True)
    if not ok: fails += 1
def pen(*c): subprocess.run([os.environ['JAVA'], 'tools/tests/robot/Pen.java'] + list(c), stderr=subprocess.DEVNULL); time.sleep(.5)
def sl(**a):
    t = kmcp.text('show_list', **a)
    try: return json.loads(t)
    except ValueError: need(False, 'show_list %s: %s' % (a, t)); sys.exit(1)
def names(r): return [b['name'] for b in r['brushes']]
def used(r=None): return [b['name'] for b in (r or sl())['brushes'] if b['in_use']]
def rows(): return json.loads(kmcp.text('show_panel', panel='brush_list'))
def ready():
    for i in range(60):
        r = sl()
        if 'getting' not in r['standing']: return r
        time.sleep(.5)
    return r
PYEOF
code=0
stop; run; sleep 2
PYTHONPATH="$KINSEAM_DIR" KINSEAM_DIR="$KINSEAM_DIR" JAVA="$JAVA" timeout 150 "$PY" - <<'PYEOF' || code=1
from showlist_lib import *
import showlist_lib
need(sl()['brushes'] == [], 'it starts empty')
was = rows()['place']['inside']
kmcp.text('show_panel', panel='brush_list', inside=False); time.sleep(1)   # its own window: there a click used to put the keys in the search box
B = 'ShowTest'
kmcp.call('brush_lab', action='delete', name=B)
t = kmcp.text('brush_lab', action='get', name='Ribbon')
said = kmcp.text('brush_lab', action='save', name=B, text=t.rstrip() + '\nvariation = Fast\n[Fast]\nL1.width = 60\n')
have = 'Fast' in kmcp.text('brush_lab', action='get', name=B)
need(have, 'a test brush with a variation' + ('' if have else ': ' + said + ' | ' + t[:300]))
sl(action='add', brush='Vine'); sl(action='add', brush=B, variation='Fast'); r = sl(action='add', brush='Fireflies'); r = sl(action='add', brush='Ribbon')
need(names(r) == ['Vine', B + ': Fast', 'Fireflies', 'Ribbon'], 'four on it, in order: %s' % names(r))
r = ready()
need(r['standing'] == 'ready' and all(b['state'] == 'ready' for b in r['brushes']), 'each had its test stroke: %s' % [b['state'] for b in r['brushes']])
kmcp.text('select_brush', name='Shapes'); kmcp.text('run_menu', path='Show/Show List'); time.sleep(1)
p = rows()
need(p['rows'][0] == 'header SHOW LIST' and len(p['rows']) == 5, 'its tab shows those and no others: %s' % p['rows'])
pen('move 800 600')
got = []
for k in range(5):
    pen('key PAGE_DOWN'); got += used()
need(got == ['Vine', B + ': Fast', 'Fireflies', 'Ribbon', 'Vine'], 'Page Down steps through, and round to the first: %s' % got)
pen('key PAGE_UP'); need(used() == ['Ribbon'], 'Page Up goes back: %s' % used())
kmcp.text('select_brush', name='Shapes'); need(used() == [], 'a brush off the list')
pen('key PAGE_DOWN'); need(used() == ['Vine'], 'then on from where it was: %s' % used())
t = rows()['tabs']; need(all(t.values()) and len(t) == 9, 'every tab of the list can be reached: %s' % [k for k in t if not t[k]])
def tab(n): x, y, w, h = rows()['tabs'][n]; pen('click %d %d' % (x + w // 2, y + h // 2))
tab('All'); need(rows()['rows'][0] != 'header SHOW LIST', 'All shows every brush again')
tab('Show'); need(rows()['rows'][0] == 'header SHOW LIST', 'Show comes back to the list')
def at(i): x, y, w, h = rows()['screen'][i]; return x + 100, y + h // 2
x, y = at(3); pen('click %d %d' % (x, y)); need(used() == ['Fireflies'], 'a click takes that one: %s' % used())
x4, y4 = at(4); x1, y1 = at(1)
pen('move %d %d' % (x4, y4), 'down', 'drag %d %d' % (x1, y1 + 4), 'wait 100', 'up')
r = sl(); need(names(r) == ['Ribbon', 'Vine', B + ': Fast', 'Fireflies'], 'dragged to the top: %s' % names(r))
need(used(r) == ['Fireflies'], 'dragging one doesn\'t take it: %s' % used(r))
kmcp.text('brush_lab', action='delete', name=B); time.sleep(.5)
r = ready(); need([b['state'] for b in r['brushes']] == ['ready', 'ready', 'missing', 'ready'], 'its brush deleted, it says missing: %s' % [b['state'] for b in r['brushes']])
pen('key PAGE_UP'); need(used() == ['Vine'], 'and the step passes over it: %s' % used())
kmcp.text('brush_presets', action='save', brush='Lightning', name='ShowTest')
sl(action='add', brush='Lightning', preset='ShowTest'); sl(action='move', number=5, to=3); ready()
kmcp.text('brush_presets', action='delete', brush='Lightning', name='ShowTest')
pen('key PAGE_DOWN'); need(used() == ['Fireflies'], 'a preset deleted since is passed over in one press: %s' % sl()['brushes'])
sl(action='remove', number=3)
kmcp.text('show_panel', panel='brush_list', inside=was); time.sleep(1)
sys.exit(1 if showlist_lib.fails else 0)
PYEOF
stop; run; sleep 1
PYTHONPATH="$KINSEAM_DIR" KINSEAM_DIR="$KINSEAM_DIR" JAVA="$JAVA" timeout 100 "$PY" - <<'PYEOF' || code=1
from showlist_lib import *
import showlist_lib
r = ready()
need(names(r) == ['Ribbon', 'Vine', 'ShowTest: Fast', 'Fireflies'], 'after a restart the list is there: %s' % names(r))
need(r['standing'] == '1 to look at', 'and has been tried again: %s' % r['standing'])
need(rows()['rows'][0] == 'header SHOW LIST', 'it opens on its tab')
import shutil
if os.environ.get('KEEP_PICTURE'):
    subprocess.run([os.environ['JAVA'], 'tools/tests/robot/Pen.java', 'move 800 600', 'key PAGE_DOWN', 'wait 200'])
    time.sleep(.2)
    subprocess.run([os.environ['JAVA'], os.environ['KEEP_PICTURE']])
kept = names(sl())
D = os.environ['KINSEAM_DIR']; B = 'ShowSetTest'
art = D + '/shapes/ShowTest/leaf.svg'; os.makedirs(os.path.dirname(art), exist_ok=True)
open(art, 'w').write('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><path d="M0 0L10 0L5 10Z"/></svg>')
kmcp.text('brush_lab', action='save', name=B, text='name = x\nlayer = stamps\nL1.shape = file:ShowTest/leaf.svg\nvariation = Fast\n[Fast]\nL1.size = 60\n'); time.sleep(1.5)
was = open(D + '/Brushes/' + B + '.brush').read()
need('ShowTest/leaf.svg' in was, 'a brush of my own with my own stamp')
said = kmcp.text('sets', action='save', name='showlist-test', overwrite=True)
sl(action='clear')
kmcp.text('brush_lab', action='delete', name=B); os.remove(art); time.sleep(.5)
gone = not os.path.exists(D + '/Brushes/' + B + '.brush')
said += kmcp.text('sets', action='open', name='showlist-test')
need(names(sl()) == kept, 'a saved set brings the list back: %s' % (names(sl()) or said))
f = D + '/Brushes/' + B + '.brush'
need(gone and os.path.exists(f) and open(f).read() == was, 'and the brushes I made, as they were')
need(os.path.exists(art) and os.path.exists(D + '/Brushes/Pictures/' + B + '.png'), 'their stamps and pictures too')
need(B in kmcp.text('select_brush', name=B), 'ready to draw with: %s' % kmcp.text('select_brush', name=B))
kmcp.text('brush_lab', action='delete', name=B); os.remove(art); os.rmdir(os.path.dirname(art))
r = sl(action='clear'); need(r['brushes'] == [], 'cleared')
x, y, w, h = rows()['tabs']['All']; pen('click %d %d' % (x + w // 2, y + h // 2))   # the tab is remembered: leave it as it was
need(rows()['rows'][0] != 'header SHOW LIST', 'and back on All')
sys.exit(1 if showlist_lib.fails else 0)
PYEOF
stop
grep -a "Exception" "$KINSEAM_DIR/showlist-run.log" | head -3
rm -f "$KINSEAM_DIR/show-list.txt" "$KINSEAM_DIR/showlist_lib.py" "$KINSEAM_DIR/Sets/showlist-test.kset"
[ $code = 0 ] && echo "SHOWLIST OK"
exit $code
