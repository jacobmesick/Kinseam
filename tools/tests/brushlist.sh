#!/bin/bash
# The brush list on the left (BRUSHES tab): the brush in use is highlighted and opened to its presets,
# the highlight follows other ways of changing brush, clicking rows changes brush and loads presets,
# presets rename and delete, search, the L key, and the right panel without its tiles.
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/brushlist.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
JBIN=$(dirname "$JAVA")
D=$(mktemp -d); "$JBIN/javac" -d "$D" tools/tests/org/alchemy/core/RobotDrag.java || { echo "FAIL compile RobotDrag"; exit 1; }
pkill -f -- "-Dkinseam.listRun=true"; sleep 1
rm -f "$KINSEAM_DIR/mcp/port.txt"
(cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
   -Dkinseam.listRun=true -jar Kinseam.jar > list-run.log 2>&1 &)
up=0
for i in $(seq 45); do
  KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && { up=1; break; }
  sleep 2
done
if [ $up = 0 ]; then echo "FAIL Kinseam starts with MCP"; exit 1; fi
sleep 2
KINSEAM_DIR="$KINSEAM_DIR" ROBOT="$JBIN/java -cp $D org.alchemy.core.RobotDrag" timeout 300 "$PY" - <<'PYEOF'
import sys, os, json, time, subprocess
sys.path.insert(0, 'tools/tests'); import kmcp
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what)
    if not ok: fails += 1
def robot(*a):
    subprocess.run(os.environ['ROBOT'].split() + [str(x) for x in a], stderr=subprocess.DEVNULL, check=True)
    time.sleep(0.7)
def lst():
    return json.loads(kmcp.text('show_panel', panel='brush_list'))
def row(r, text):
    for i, t in enumerate(r['rows']):
        if t.startswith(text):
            return i
    return -1
def click_row(text, kind='click'):
    r = lst()
    i = row(r, text)
    if i < 0 or r['screen'][i] is None:
        return False
    x, y, w, h = r['screen'][i]
    robot(kind, x + w // 2, y + h // 2)
    return True
def status():
    return json.loads(kmcp.text('kinseam_status'))
def slider(brush):
    t = kmcp.text('list_controls', brush=brush)
    if not t.startswith('['):
        return None
    for c in json.loads(t):
        if c.get('type') == 'slider':
            return c
    return None
def value(key):
    t = kmcp.text('list_controls', brush=key.split('/')[0], filter=key.split('/')[1])
    if not t.startswith('['):
        return None
    for c in json.loads(t):
        if c['key'] == key:
            return c.get('value')
    return None

# clean presets for the test brushes
for b in ('Glitter', 'Vine'):
    for p in json.loads(kmcp.text('brush_presets', action='list', brush=b))['presets']:
        kmcp.text('brush_presets', action='delete', brush=b, name=p)

kmcp.text('select_brush', name='Glitter')
r = lst()
need(r['tab'] == 'brushes', 'the brush list opens on the BRUSHES tab')
need(row(r, 'brush Glitter (0) open current') >= 0 and row(r, 'save Glitter') == row(r, 'brush Glitter') + 1,
     'the brush in use is highlighted and open, with Save as preset')
need(r['screen'][row(r, 'brush Glitter')] is not None, 'and scrolled into view')

# presets nest under their brush
s = slider('Glitter')
need(s is not None, 'Glitter has a slider: %s' % (s and s['key']))
lo, hi = s['min'] + (s['max'] - s['min']) // 5, s['max'] - (s['max'] - s['min']) // 5
kmcp.text('set_control', key=s['key'], value=lo); kmcp.text('brush_presets', action='save', brush='Glitter', name='Low')
kmcp.text('set_control', key=s['key'], value=hi); kmcp.text('brush_presets', action='save', brush='Glitter', name='High')
time.sleep(0.5)
r = lst()
g = row(r, 'brush Glitter')
need(r['rows'][g:g + 4] == ['brush Glitter (2) open current', 'preset Glitter/High loaded', 'preset Glitter/Low', 'save Glitter'],
     'presets nest under the brush, the one last saved marked: %s' % r['rows'][g:g + 4])

# click a preset: it loads
need(click_row('preset Glitter/Low'), 'the Low row is on screen')
need(value(s['key']) == lo, 'clicking a preset loads it: %s (want %s)' % (value(s['key']), lo))
need(row(lst(), 'preset Glitter/Low loaded') >= 0, 'and it is marked as loaded')

# rename and delete (the right-click menu uses these)
kmcp.text('brush_presets', action='rename', brush='Glitter', name='Low', to='Soft')
time.sleep(0.5)
r = lst()
need(row(r, 'preset Glitter/Soft loaded') >= 0 and row(r, 'preset Glitter/Low') < 0, 'a renamed preset keeps its place as loaded: %s' % r['rows'][g:g + 4])
kmcp.text('brush_presets', action='delete', brush='Glitter', name='High')
time.sleep(0.5)
need(row(lst(), 'preset Glitter/High') < 0 and row(lst(), 'brush Glitter (1)') >= 0, 'a deleted preset leaves the list')

# the highlight follows other ways of choosing a brush (keys, MIDI, Scenes all select the brush like this)
kmcp.text('select_brush', name='Vine')
time.sleep(0.5)
r = lst()
need(row(r, 'brush Vine (0) open current') >= 0 and row(r, 'brush Glitter (1)') >= 0 and row(r, 'brush Glitter (1) open') < 0,
     'the highlight follows the brush in use')

# click a brush row on screen: that brush is used
r = lst()
pick = next((t for i, t in enumerate(r['rows']) if t.startswith('brush ') and 'current' not in t and r['screen'][i] is not None), None)
name = pick[6:pick.rindex(' (')] if pick else None
need(pick is not None and click_row(pick), 'a brush row is on screen: %s' % name)
need(status()['brush'] == name, 'clicking a brush uses it: %s (want %s)' % (status()['brush'], name))
kmcp.text('select_brush', name='Glitter')

# a Brush Lab brush of the artist's sits under MY BRUSH LAB BRUSHES
kmcp.text('brush_lab', action='save', text='name = List Test\nlayer = ribbon\n')
time.sleep(0.8)
r = lst()
h = row(r, 'header MY BRUSH LAB BRUSHES')
need(h >= 0 and row(r, 'brush List Test') > h, 'your Brush Lab brushes come under their own heading')
kmcp.text('brush_lab', action='delete', name='List Test')

# search
sb = lst()['search']
robot('type', sb[0] + 20, sb[1] + sb[3] // 2, 'glitt')
r = lst()
need(r['rows'][:2] in (['header PARTICLES', 'brush Glitter (1) open current'], ['header PARTICLES', 'brush Glitter (1) current'])
     and all('litt' in t.lower() or t.startswith('header') or t.startswith('preset') for t in r['rows']),
     'search keeps the matching brushes, in their folders: %s' % r['rows'])
robot('key', sb[0] + 20, sb[1] + sb[3] // 2, 27)   # Escape clears and gives the keys back
r = lst()
need(len(r['rows']) > 20, 'Escape clears the search: %d rows' % len(r['rows']))

# folders: A to Z inside (Line, the brush Kinseam starts with, before the rest), and a click on a heading rolls it up (the brush in use stays), another opens it
r = lst()
if row(r, 'header LINE closed') >= 0:   # rolled up by an earlier run (it is kept)
    click_row('header LINE closed')
    r = lst()
need(row(r, 'header LINE') >= 0 and row(r, 'header BRUSH LAB EXAMPLES') > row(r, 'header LINE'), 'a folder for each kind, then the examples')
start = row(r, 'header LINE') + 1
names = []
for t in r['rows'][start:]:
    if t.startswith('header'):
        break
    if t.startswith('brush '):
        names.append(t[6:].rsplit(' (', 1)[0])
need(len(names) > 3 and names == sorted(names, key=lambda n: (n != 'Line', n.lower(), n)), 'Line, then A to Z in the Line folder: %s' % names[:6])
pick = 'Circuit Trace'   # (one of Kinseam's: not an example, nor Brush Lab, whose presets can fill the list)
kmcp.text('select_brush', name=pick)   # near the top of the folder, so its heading is on screen
time.sleep(1.0)
r = lst()
before = len(r['rows'])
need(click_row('header LINE'), 'the Line heading is on screen')
r = lst()
others = [n for n in names if n != pick]
need(row(r, 'header LINE closed') >= 0 and len(r['rows']) < before and not any(t.startswith('brush ' + n + ' (') for t in r['rows'] for n in others)
     and row(r, 'brush ' + pick + ' (') >= 0,
     'clicking it rolls the folder up, the brush in use still showing (%d rows from %d)' % (len(r['rows']), before))
need(click_row('header LINE closed'), 'and it is still there')
r = lst()
need(row(r, 'header LINE closed') < 0 and len(r['rows']) == before, 'another click opens it again')
need(r.get('focus') != 'text', 'and a click in the list gives the keys back to the canvas: %s' % r.get('focus'))

# a MIDI pad for a brush of the list (here an example), named in the mappings
m = json.loads(kmcp.text('midi_mappings', action='map', key='brush:smoke trail', note=99))
need(m['mappings'].get('brush:Smoke Trail', '').lower().startswith('note'), 'a pad picks a brush of the list: %s' % m['mappings'].get('brush:Smoke Trail'))
bad = kmcp.call('midi_mappings', action='map', key='brush:No Such Brush', note=98)
need('No brush' in json.dumps(bad), 'and not one that is not there')
kmcp.text('midi_mappings', action='unmap', key='brush:Smoke Trail')

# the L key hides and shows the list
from PIL import ImageGrab
def dock_seen():
    # the gold BRUSHES tab title just above the list's search box, wherever the bay sits (under the
    # toolbar, or at the top when the toolbars are hidden); when the list is hidden that place is canvas
    full = ImageGrab.grab(xdisplay=os.environ.get('DISPLAY', ':99'))
    im = full.crop((max(0, sb[0] - 15), max(0, sb[1] - 60), sb[0] + 110, sb[1])).convert('RGB')
    return sum(1 for (r, g, b) in im.getdata() if r > 150 and g > 100 and b < 110 and r - b > 80) > 15, full
def dock_shown(want=True):
    # waits up to 2 s for the repaint; on a miss keeps the screen for a look
    for i in range(20):
        seen, full = dock_seen()
        if seen == want:
            return seen
        time.sleep(0.1)
    full.save(os.path.join(os.environ.get('KINSEAM_DIR', '.'), 'brushlist-miss.png'))
    return seen
need(dock_shown(), 'the list is on screen')
robot('key', 650, 300, 76)
need(not dock_shown(False), 'L hides it')
robot('key', 650, 300, 76)
need(dock_shown(), 'L shows it again')

log = open(os.path.join(os.environ['KINSEAM_DIR'], 'list-run.log')).read()
need('Exception' not in log, 'no exceptions' + ('' if 'Exception' not in log else ': ' + log[log.index('Exception') - 200:log.index('Exception') + 300]))
print('BRUSH LIST OK' if fails == 0 else 'BRUSH LIST FAILED %d' % fails)
sys.exit(1 if fails else 0)
PYEOF
r=$?
pkill -f -- "-Dkinseam.listRun=true"
exit $r
