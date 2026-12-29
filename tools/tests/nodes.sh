#!/bin/bash
# Node brushes in the running program, with the real mouse: New... > Nodes, nodes dragged in from
# the browser, wires drawn, a wire that isn't allowed refused with its reason, Save, drawing with it,
# an SVG chosen for a node, previews opened from the menu and with P, several nodes boxed, moved and copied to another brush, groups folded, opened, saved and used elsewhere, a slider brush converted to nodes, a pin moving a finished stroke (again with Stage Lock on), Undo and Redo, SVG as paths, and
# the saved brush still there after a restart.
# PARTS=select runs only that part, without the restart.
#   KINSEAM_DIR=<run folder> JAVA=<java 22+> PY=<python> DISPLAY=:99 tools/tests/nodes.sh
set -u
cp dist/Kinseam.jar "$KINSEAM_DIR/"
JBIN=$(dirname "$JAVA")
D=$(mktemp -d); "$JBIN/javac" -d "$D" tools/tests/org/alchemy/core/RobotDrag.java || { echo "FAIL compile RobotDrag"; exit 1; }
B=$(mktemp -d)   # brushes of its own
start() {
  pkill -f -- "-Dkinseam.nodesRun=true"; sleep 1
  rm -f "$KINSEAM_DIR/mcp/port.txt"
  (cd "$KINSEAM_DIR" && nohup "$JAVA" --enable-native-access=ALL-UNNAMED -Djava.library.path=lib -Dkinseam.mcp=true \
     -Dalchemy.audioDemo=true -Dkinseam.noPictures=true -Dkinseam.brushesDir="$B" -Dkinseam.nodesRun=true -jar Kinseam.jar > "$1" 2>&1 &)
  for i in $(seq 45); do
    KINSEAM_DIR="$KINSEAM_DIR" "$PY" -c "import sys; sys.path.insert(0,'tools/tests'); import kmcp; kmcp.call('performance')" >/dev/null 2>&1 && return 0
    sleep 2
  done
  echo "FAIL Kinseam starts with MCP"; exit 1
}
part() {
  KINSEAM_DIR="$KINSEAM_DIR" ROBOT="$JBIN/java -cp $D org.alchemy.core.RobotDrag" SHOT="${SHOT:-}" PART="$1" timeout 300 "$PY" - <<'PYEOF'
import sys, os, json, time, re, subprocess
sys.path.insert(0, 'tools/tests'); import kmcp
from PIL import ImageGrab
import numpy as np
kmcp.TIMEOUT = 60
D = os.environ['KINSEAM_DIR']
fails = 0
def need(ok, what):
    global fails
    print(('ok   ' if ok else 'FAIL ') + what, flush=True)
    if not ok: fails += 1
def robot(*a):
    subprocess.run(os.environ['ROBOT'].split() + [str(x) for x in a], check=True, timeout=60)
    time.sleep(0.5)
def where(): return json.loads(kmcp.text('brush_lab', action='where'))
def click(b):
    p = where()['buttons'].get(b)
    need(p is not None, 'there is a button ' + b)
    if p: robot('click', *p)
def drag(a, b): robot(a[0], a[1], b[0], b[1])
def screen(): return ImageGrab.grab(xdisplay=os.environ.get('DISPLAY', ':99')).convert('RGB')
def canvas():
    k = json.loads(kmcp.text('kinseam_status'))
    w, h = [int(v) for v in k['canvas'].split()[0].split('x')]
    o = k.get('canvas_on_screen') or {'x': 0, 'y': 0}
    return screen().crop((o['x'] + 305, o['y'] + 115, o['x'] + w, o['y'] + h - 90))   # between the panels
def ink(im, colour=None):
    a = np.asarray(im).astype(int)
    if colour is None:   # against the empty canvas
        return int((np.abs(a - np.asarray(clean).astype(int)).sum(axis=2) > 60).sum())
    return int((np.abs(a - np.array(colour)).max(axis=2) < 24).sum())
def clear():
    global clean
    kmcp.text('clear_canvas'); time.sleep(0.8); clean = canvas()
def strokes(): return json.loads(kmcp.text('performance'))['strokes']
def draw(y): kmcp.text('draw_stroke', points=[[0.36, y], [0.5, y - 0.1], [0.7, y + 0.1], [0.9, y]], duration_ms=500); time.sleep(0.8)
STEM = (62, 142, 114)   # Night Vine's
def key(end):
    m = re.search(r'([^"/\n]*/' + end + r')\b', kmcp.text('list_controls', filter=end))
    return m.group(1).strip('- ') if m else None

kmcp.text('set_colors', color='#FFFFFF', second_color='#808080', alpha=255, blend='normal')
if os.environ['PART'] == 'make':
    # ---- the built-in brushes, drawn without the Lab
    kmcp.text('set_pen', canvas_fluid='off')
    for n, low in (('Night Vine', 1500), ('Kick Mirror', 300), ('Colour Play', 300), ('Pressure Drives Everything', 300), ('Ladybugs', 2000),
                   ('Stained Glass', 5000), ('Contour Map', 1000), ('Fireflies', 300), ('Rose Window', 1500), ('Meadow', 1500)):
        need(kmcp.text('brush_lab', action='list').count('- ' + n + ' (nodes)') == 1, n + ' comes with Kinseam')
        kmcp.text('brush_lab', action='use', name=n); clear()
        draw(0.5)
        c = ink(canvas())
        need(strokes() > 0 and c > low, n + ' draws (%d ink px)' % c)

    # ---- a pin moves a stroke that is already drawn; the same with Stage Lock on
    kmcp.text('brush_lab', action='use', name='Night Vine'); clear()
    for lock in (False, True):
        if lock: kmcp.text('run_menu', path='File/Stage Lock'); time.sleep(0.5)
        clear()
        k = key('Pin 1')
        need(k is not None, 'Properties has Pin 1: %s' % k)
        kmcp.text('set_control', key=k, value=0); draw(0.5); thin = ink(canvas(), STEM)   # the stem alone: the branches are different every time
        kmcp.text('set_control', key=k, value=100); time.sleep(1.5); fat = ink(canvas(), STEM)
        need(fat > thin * 1.2, 'Pin 1 (Stem width) changes the finished stroke%s: %d to %d px' % (' with Stage Lock on' if lock else '', thin, fat))
        if lock: kmcp.text('run_menu', path='File/Stage Lock'); time.sleep(0.5)

    # ---- undo and redo while its live layers move
    panel = __import__('json').loads(kmcp.text('layout', action='list'))['panels']['brushpanel']['open']
    kmcp.text('show_panel', panel='brushes', show=False); time.sleep(0.5)   # its moving preview may float over the canvas
    clear(); draw(0.5); each = strokes(); draw(0.6); n = strokes()   # a stroke is a shape for each layer
    kmcp.text('undo'); time.sleep(0.8); one = strokes()
    kmcp.text('redo'); time.sleep(0.8)
    need(each == 3 and n == 6 and one == 3 and strokes() == 6, 'undo and redo take whole strokes, layers that came later too: %d %d %d' % (n, one, strokes()))
    kmcp.text('undo'); time.sleep(0.5); kmcp.text('undo'); time.sleep(0.8)
    left = ink(canvas())
    need(strokes() == 0 and left < 200, 'undoing both leaves nothing behind (%d shapes, %d px)' % (strokes(), left))
    if panel: kmcp.text('show_panel', panel='brushes'); time.sleep(0.5)
    kmcp.text('redo'); time.sleep(0.8)
    need(strokes() == 3 and ink(canvas()) > 1500, 'and redo draws it again')
    svg = os.path.join(D, 'nodes-test.svg')
    if os.path.exists(svg): os.remove(svg)
    kmcp.text('canvas_file', action='export_vector', format='svg', path=svg)
    for i in range(20):
        if os.path.exists(svg): break
        time.sleep(0.5)
    s = open(svg, errors='replace').read() if os.path.exists(svg) else ''
    need(s.count('<path') >= 3 and '<image' not in s, 'the SVG is paths only: %d paths' % s.count('<path'))
    if s: os.remove(svg)
    kmcp.text('clear_canvas')

    # ---- a new one, by hand
    kmcp.text('brush_lab', action='open'); time.sleep(1.5)
    click('New...'); time.sleep(0.8)
    click('Nodes'); click('Create brush'); time.sleep(1.2)
    w = where()
    need('canvas' in w and any(k.startswith('ribbon') for k in w.get('sockets', {})), 'New... > Nodes opens the node view with a brush to start from: %s' % sorted(w.get('sockets', {}))[:6])
    def add(name, search, fx, fy):
        click('Add node'); time.sleep(0.4); w = where(); had = set(k.split('.')[0] for k in w['sockets'])
        need('search' in w, 'Add node drops the list down')
        robot('fill', w['search'][0], w['search'][1], search); time.sleep(0.5)
        w = where(); p = w['browser'].get(name)
        need(p is not None, 'searching "%s" finds %s' % (search, name))
        c = w['canvas']
        drag(p, (c[0] + int(c[2] * fx), c[1] + int(c[3] * fy))); time.sleep(0.5)
        w = where(); new = set(k.split('.')[0] for k in w['sockets']) - had
        need(w['browser'] == {}, 'and the list is gone')
        need(len(new) == 1, 'dragging %s in adds it: %s' % (name, new))
        return new.pop() if new else '?'
    grow = add('Grow', 'grow', 0.30, 0.68)
    stamps = add('Stamps', 'stamps', 0.58, 0.68)
    kick = add('Kick', 'kick', 0.06, 0.68)
    layer = add('Layer', 'layer', 0.86, 0.68)
    def wire(a, b):
        s = where()['sockets']
        need(a in s and b in s, 'sockets %s and %s are in sight' % (a, b))
        if a in s and b in s: drag(s[a], s[b])
        return where()['status']
    print('     ' + ' '.join(sorted(where()['sockets'])))
    wire('pen.o', grow + '.a')
    wire(grow + '.t', stamps + '.a')
    wire(stamps + '.o', layer + '.a')
    wire(kick + '.o', stamps + '.size')
    said = wire(layer + '.o', 'ribbon1.a')
    need('plugs only into the Brush' in said, 'a Layer into the Ribbon is refused, and the Lab says why: ' + said)
    wire(layer + '.o', 'brush.2')
    if os.environ.get('SHOT'): screen().save(os.environ['SHOT'])
    click('Save'); time.sleep(1.5)
    t = kmcp.text('brush_lab', action='get', name='My Brush')
    for a in ('pen.o -> %s.a' % grow, '%s.t -> %s.a' % (grow, stamps), '%s.o -> %s.a' % (stamps, layer), '%s.o -> %s.size' % (kick, stamps), '%s.o -> brush.2' % layer):
        need('wire ' + a in t, 'saved: wire ' + a)
    need('-> ribbon1.a' in t and 'wire %s.o -> ribbon1' % layer not in t, 'the refused wire is not there')
    # ---- an SVG of the artist's own, through the real chooser
    F = '/tmp/kinseam-svg-test'; os.makedirs(F, exist_ok=True)
    open(F + '/flag.svg', 'w').write('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 40 20"><style>.a{fill:#ff20c0}</style><rect class="a" width="20" height="20"/><path fill="#20c0ff" d="M20 0h20v20h-20z"/></svg>')
    kmcp.text('brush_lab', action='save', name='My Flags', text='nodebrush = 1\nnode pen pen 0 0\nnode al along 235 0\nset al.spacing = 70\nnode s mysvg 470 0\nset s.size = 60\nnode l layer 705 0\nnode out brush 940 0\n'
        'wire pen.o -> al.a\nwire al.o -> s.a\nwire s.o -> l.a\nwire l.o -> out.1\n')
    kmcp.text('brush_lab', action='use', name='My Flags'); time.sleep(1.5)
    robot('click', *where()['files']['s']); time.sleep(1.5)
    if os.environ.get('SHOT'): screen().save(os.environ['SHOT'] + '.chooser.png')
    robot('keys', F + '/flag.svg\n', 'N'); time.sleep(1.5)
    said = where()['status']
    need(said == 'flag.svg: 2 shapes, 2 colours.', 'the chosen file is read: ' + said)
    click('Undo'); time.sleep(0.5); a = where()['status']; click('Redo'); time.sleep(0.5)
    need(a == 'Undone.' and where()['status'] == 'Done again.', 'undo and redo take it: %s' % a)
    click('Save'); time.sleep(1.5)
    t = kmcp.text('brush_lab', action='get', name='My Flags')
    need('svg s name = flag.svg' in t and t.count('\nsvg s #') == 2, 'the brush carries its drawing')
    os.remove(F + '/flag.svg'); os.rmdir(F)
    need(any(x.startswith('My Brush') for x in json.loads(kmcp.text('list_brushes'))['brushes']), 'it is in the brush list')
elif os.environ['PART'] == 'select':
    # ---- several nodes: a box, Ctrl+click, moving, copying into another brush, Space+drag
    CTRL, SPACE = 17, 32
    def held(k, a, b=None): robot('with', k, a[0], a[1], *(b or a))
    def keys(k): robot('with', CTRL, k)
    def still():   # its Weight comes in a little later, and the canvas is fitted again
        w = where(); t = time.time(); same = 0
        while same < 6 and time.time() < t + 20:
            time.sleep(0.5); v = where(); same = same + 1 if v['sockets'] == w['sockets'] else 0; w = v
        return w
    def picked(): return sorted(where()['selected'])
    kmcp.text('set_pen', canvas_fluid='off')
    kmcp.text('brush_lab', action='save', name='Bare', text='nodebrush = 1\nnode pen pen 0 0\nnode r ribbon 235 0\nset r.width = 4\nnode l layer 470 0\nnode out brush 940 0\nwire pen.o -> r.a\nwire r.o -> l.a\nwire l.o -> out.1\n')
    kmcp.text('brush_lab', action='use', name='Bare'); clear(); draw(0.5); alone = strokes()
    kmcp.text('brush_lab', action='use', name='Night Vine'); kmcp.text('brush_lab', action='open'); time.sleep(1.5)
    was = kmcp.text('brush_lab', action='get', name='Night Vine')
    w = still(); s = w['sockets']; c = w['canvas']
    need(w['selected'] == [], 'none is selected at first')
    xs = [v[0] for v in s.values()]; ys = [v[1] for v in s.values()]
    top, left, right, low = min(ys) - 25, min(xs) - 8, max(xs) + 12, max(ys) + 25
    robot(left, top, right, low); every = picked()
    need(len(every) == 18, 'a box round the whole brush selects all of it: %d' % len(every))
    if os.environ.get('SHOT'): screen().save(os.environ['SHOT'] + '.select.png')
    held(CTRL, [s['ki.o'][0] - 25, s['ki.o'][1]]); n = picked()
    need(set(every) - set(n) == {'ki'}, 'Ctrl+click takes one out: %s' % (set(every) - set(n)))
    held(CTRL, [s['ki.o'][0] - 25, s['ki.o'][1]])
    need(picked() == every, 'and puts it back')
    keys(67)   # Ctrl+C
    need(where()['status'] == '16 nodes copied.', 'Ctrl+C: ' + where()['status'])
    held(SPACE, [left + 5, low + 5], [left + 45, low + 35]); s2 = where()['sockets']
    need(all(abs(s2[k][0] - s[k][0] - 40) <= 2 and abs(s2[k][1] - s[k][1] - 30) <= 2 for k in s) and picked() == every, 'Space+drag moves the view, and all stay selected')
    kmcp.text('brush_lab', action='use', name='Bare'); time.sleep(1.5)
    w = still(); c = w['canvas']; need(w['selected'] == [], 'another brush: none selected')
    robot('click', c[0] + 30, c[1] + c[3] - 40)
    keys(86); time.sleep(0.8)   # Ctrl+V
    w = where(); need(w['status'] == '16 nodes pasted.' and len(w['selected']) == 16, 'Ctrl+V in another brush: ' + w['status'])
    robot('key', c[0] + 30, c[1] + c[3] - 40, 70); w = still(); s = w['sockets']; n = w['selected']   # F
    k = [i for i in n if i.startswith('srckick')][0]; a = s[k + '.o']
    robot(a[0] - 20, a[1], a[0] - 20, a[1] + 40); s2 = where()['sockets']
    m = [s2[k + '.o'][0] - a[0], s2[k + '.o'][1] - a[1]]
    need(abs(m[0]) <= 12 and abs(m[1] - 40) <= 12, 'a dragged node follows the mouse, to the nearest line of the grid: %s' % m)
    need(all(abs(s2[q][1] - s[q][1] - (m[1] if q.split('.')[0] in n else 0)) <= 2 and abs(s2[q][0] - s[q][0] - (m[0] if q.split('.')[0] in n else 0)) <= 2 for q in s), 'dragging one of them moves them all, and only them')
    if os.environ.get('SHOT'): screen().save(os.environ['SHOT'] + '.select.png')
    keys(90); s2 = where()['sockets']   # Ctrl+Z
    need(all(abs(s2[q][1] - s[q][1]) <= 2 for q in s) and picked() == sorted(n), 'one undo puts them back')
    click('Save'); time.sleep(1.5)
    t = kmcp.text('brush_lab', action='get', name='Bare')
    need(t.count('\nnode ') == 20 and t.count('-> out.') == 4 and t.count('wire pen.o') == 2, 'saved whole: fed by the Pen path, its layers on the Brush: %d nodes, %d layers, %d from the pen' % (t.count('\nnode '), t.count('-> out.'), t.count('wire pen.o')))
    need(kmcp.text('brush_lab', action='get', name='Night Vine') == was, 'the brush it came from is as it was')
    clear(); draw(0.5)   # the Lab stands before it: how it looks is seen after the restart
    need(strokes() == alone + 3, 'and it draws its own line and the vine: %d shapes, %d before' % (strokes(), alone))
    kmcp.text('clear_canvas')
elif os.environ['PART'] == 'previews':
    # ---- previews: from the menu and with P, live, on the test stroke, never on the canvas
    text = re.sub(r'^.*?(nodebrush = 1)', r'\1', kmcp.text('brush_lab', action='get', name='Night Vine'), flags=re.S)
    kmcp.text('brush_lab', action='save', name='Seen', text=re.sub(r'name = .*', 'name = Seen', text, count=1))
    kmcp.text('brush_lab', action='use', name='Seen'); clear(); draw(0.5); plain = strokes(); time.sleep(1)
    kmcp.text('brush_lab', action='open'); time.sleep(1.5)
    def shot(r): return np.asarray(screen().crop((r[0] + 3, r[1] + 3, r[0] + r[2] - 3, r[1] + r[3] - 3))).astype(int)
    def differ(a, b): return a.shape == b.shape and int((np.abs(a - b).sum(axis=2) > 60).sum())
    w = where(); need(w['previews'] == {}, 'no preview is open at first')
    x, y = w['sockets']['ki.o']; robot('rclick', x - 25, y); robot('click', x - 5, y + 14); time.sleep(0.8)   # the first in the menu
    w = where(); need(list(w['previews']) == ['ki'], 'Show preview in the menu opens it: %s' % w['previews'])
    if 'ki' in w['previews']:
        r = w['previews']['ki']; a = shot(r); time.sleep(0.8); b = shot(r)
        need(differ(a, b) > 40, 'the kick runs through it (%s px changed)' % differ(a, b))
    x, y = w['sockets']['out.1'] if 'out.1' in w['sockets'] else w['sockets']['brush.1']; robot('click', x + 30, y)
    robot('key', x + 30, y, 80); time.sleep(1)
    w = where(); end = [k for k in w['previews'] if k != 'ki']
    need(len(end) == 1, 'P opens the selected one: %s' % sorted(w['previews']))
    if end:
        r = w['previews'][end[0]]; a = shot(r); t = w['stroke']
        robot(t[0] + 30, t[1] + 20, t[0] + t[2] - 30, t[1] + 24); time.sleep(1.2); b = shot(r)
        high = lambda p: float(np.nonzero(np.abs(p - p[-1][0]).sum(axis=2) > 60)[0].mean() / len(p))   # how far down its middle is: the vine itself is different every time
        need(high(a) > 0.4 and high(b) < high(a) - 0.12 and differ(a, b) > 100, 'it follows a stroke drawn along the top of the test stroke: its middle %.2f of the way down, then %.2f' % (high(a), high(b)))
    before = kmcp.text('brush_lab', action='get', name='Seen')
    if os.environ.get('SHOT'): screen().save(os.environ['SHOT'] + '.previews.png')
    click('Save'); time.sleep(1.5)
    t = kmcp.text('brush_lab', action='get', name='Seen')
    need('preview' not in before and t.count('.preview = on') == 2, 'Save keeps which are open')
    need(strokes() == plain, 'the canvas has what it had: %d shapes' % strokes())
elif os.environ['PART'] == 'groups':
    # ---- groups: Ctrl+G and a name, open and folded with a double-click, saved to My groups, put in another brush
    def keys(k): robot('with', 17, k)
    kmcp.text('set_pen', canvas_fluid='off')
    kmcp.text('brush_lab', action='use', name='Meadow'); kmcp.text('brush_lab', action='open'); time.sleep(2)
    w = where(); need(sorted(w['groups']) == ['Flowers', 'Stem'] and 'wa.wavelength' not in w['sockets'], 'Meadow opens with its two groups folded: %s' % sorted(w['groups']))
    if os.environ.get('SHOT'): screen().save(os.environ['SHOT'] + '.folded.png')
    robot('twice', *w['groups']['Stem']); time.sleep(0.5); w = where()
    need('wa.wavelength' in w['sockets'], 'a double-click opens one')
    if os.environ.get('SHOT'): screen().save(os.environ['SHOT'] + '.open.png')
    robot('twice', *w['groups']['Stem']); time.sleep(0.5); w = where()
    need('wa.wavelength' not in w['sockets'], 'and one on its title folds it')
    text = 'nodebrush = 1\nname = Folds\nnode pen pen 0 0\nnode w wave 235 0\nnode r ribbon 470 0\nset r.width = 20\nnode l layer 705 0\nnode out brush 940 0\nwire pen.o -> w.a\nwire w.o -> r.a\nwire r.o -> l.a\nwire l.o -> out.1\n'
    kmcp.text('brush_lab', action='save', name='Folds', text=text)
    kmcp.text('brush_lab', action='use', name='Folds'); time.sleep(1.5); clear(); draw(0.5); plain, shapes = ink(canvas()), strokes()
    kmcp.text('brush_lab', action='open'); time.sleep(1); s = where()['sockets']
    robot(s['w.a'][0] + 6, s['w.a'][1] + 160, s['r.a'][0] + 30, s['r.a'][1]); need(sorted(where()['selected']) == ['r', 'w'], 'two are selected with a box')
    keys(71); time.sleep(0.6); robot('keys', 'swing\n'); time.sleep(0.6); w = where()   # Ctrl+G, its name
    need(len(w['groups']) == 1 and [k.lower() for k in w['groups']] == ['swing'] and 'w.wavelength' not in w['sockets'], 'Ctrl+G and a name: %s' % w['groups'])
    if w['groups']:
        x, y = list(w['groups'].values())[0]
        robot('rclick', x, y); time.sleep(0.4)
        if os.environ.get('SHOT'): screen().save(os.environ['SHOT'] + '.menu.png')
        robot('click', x + 30, y + 78); time.sleep(0.8); w = where()   # the fourth in the menu
        need('is in My groups' in w['status'], 'Save group: ' + w['status'])
    click('Save'); time.sleep(1.5)
    t = kmcp.text('brush_lab', action='get', name='Folds')
    need('group g1.nodes = w r' in t, 'the brush is saved with its group')
    clear(); draw(0.5); now = ink(canvas()); need(strokes() == shapes, 'and draws as many shapes as before: %d and %d' % (strokes(), shapes))
    kmcp.text('brush_lab', action='use', name='Night Vine'); kmcp.text('brush_lab', action='open'); time.sleep(1.5)
    click('Add node'); time.sleep(0.4); q = where()['search']; robot('fill', q[0], q[1], 'swing'); time.sleep(0.6); w = where()
    mine = [k for k in w['browser'] if k.lower() == 'swing']; need(len(mine) == 1, 'My groups has it, in another brush: %s' % sorted(w['browser']))
    if mine:
        c = w['canvas']; b = w['browser'][mine[0]]; robot(b[0], b[1], c[0] + c[2] // 2, c[1] + c[3] - 60); time.sleep(0.8); w = where()
        need([k.lower() for k in w['groups']] == ['swing'] and len(w['selected']) == 2, 'dragged from there onto the canvas: %s' % w['status'])
    keys(90); time.sleep(0.5); need(where()['groups'] == {}, 'one undo takes it out')
    kmcp.text('clear_canvas')
elif os.environ['PART'] == 'convert':
    # ---- a slider brush made into nodes, by the button and by Claude
    kmcp.text('set_pen', canvas_fluid='off')
    kmcp.text('brush_lab', action='use', name='Silk Strands'); clear(); draw(0.5); a, was = canvas(), strokes(); n = ink(a)
    slider = kmcp.text('brush_lab', action='get', name='Silk Strands')
    kmcp.text('brush_lab', action='open'); time.sleep(1.5)
    click('Convert to Nodes'); time.sleep(2.5)
    if os.environ.get('SHOT'): screen().save(os.environ['SHOT'] + '.convert.png')
    l = kmcp.text('brush_lab', action='list')
    need('- Silk Strands nodes (nodes)' in l, 'the button makes the copy')
    need('Convert to Nodes' not in where()['buttons'] and where().get('sockets'), 'and opens it; a node brush has no such button')
    need(kmcp.text('brush_lab', action='get', name='Silk Strands') == slider, 'the slider brush is as it was')
    clear(); draw(0.5)
    need(strokes() == was > 0, 'it draws as many shapes: %d and %d' % (strokes(), was))
    said = kmcp.text('brush_lab', action='convert', name='Kaleidoscope')
    need('Kaleidoscope nodes' in said and 'as it was' in said, 'Claude can convert one: ' + said)
    try: said = kmcp.text('brush_lab', action='convert', name='Glitter Fall')
    except Exception as ex: said = str(ex)
    need('particles' in said, 'one that nodes cannot draw is refused, with the part: ' + said)
    # ---- a new living part, with a variation
    kmcp.text('brush_lab', action='save', name='Alive', text='nodebrush = 1\nnode pen pen 0 0\nnode c cells 235 0\nset c.band = 60\nnode r ramp 235 300\nset r.from = own\nset r.c1 = #ff2050\nset r.c2 = #20ff60\nset r.colours = 2\n'
        'node l layer 470 0\nnode out brush 705 0\nwire pen.o -> c.a\nwire c.o -> l.a\nwire r.o -> l.c\nwire l.o -> out.1\nvariation = Wide\n[Wide] c.band = 140\n')
    kmcp.text('brush_lab', action='use', name='Alive'); time.sleep(1)
    need('[Wide] c.band = 140' in kmcp.text('brush_lab', action='get', name='Alive'), 'a node brush keeps its variation')
else:
    # ---- after a restart
    need('- My Brush (nodes)' in kmcp.text('brush_lab', action='list'), 'the brush is still there after a restart')
    said = kmcp.text('brush_lab', action='save', name='Two Inks', text='nodebrush = 1\nname = Two Inks\nnode pen pen 0 0\nnode r1 ribbon 235 0\nset r1.width = 40\nnode l1 layer 470 0\n'
        'set l1.c1 = #ff2050\nnode r2 ribbon 235 200\nset r2.width = 12\nnode l2 layer 470 200\nset l2.c1 = #20ff60\nnode out brush 705 0\n'
        'wire pen.o -> r1.a\nwire pen.o -> r2.a\nwire r1.o -> l1.a\nwire r2.o -> l2.a\nwire l1.o -> out.1\nwire l2.o -> out.2\nwire l1.o -> r2.a\n')
    need(said.count('\n') == 1 and 'l1.o -> r2.a: ' in said, "Claude's save says which wire is wrong: " + said)
    kmcp.text('select_brush', name='My Brush'); clear()
    draw(0.5); c = ink(canvas())
    need(strokes() > 0 and c > 500, 'and draws (%d ink px)' % c)
    kmcp.text('select_brush', name='Two Inks'); clear()
    draw(0.5); im = canvas(); a, b = ink(im, (255, 32, 80)), ink(im, (32, 255, 96))
    need(a > 1500 and b > 800, 'both layers are drawn in their colours, the second in front: %d and %d px' % (a, b))
    kmcp.text('select_brush', name='My Flags'); clear()
    draw(0.5); im = canvas(); a, b = ink(im, (255, 32, 192)), ink(im, (32, 192, 255))
    need(a > 2000 and b > 2000, "the SVG's colours are on the canvas, its file long gone: %d and %d px" % (a, b))
    svg = os.path.join(D, 'nodes-test.svg')
    if os.path.exists(svg): os.remove(svg)
    kmcp.text('canvas_file', action='export_vector', format='svg', path=svg)
    for i in range(20):
        if os.path.exists(svg): break
        time.sleep(0.5)
    s = open(svg, errors='replace').read() if os.path.exists(svg) else ''
    need('<path' in s and '<image' not in s and re.search('#ff20c0|255, ?32, ?192', s, re.I) and re.search('#20c0ff|32, ?192, ?255', s, re.I), 'and in the SVG Kinseam saves, as paths')
    if s: os.remove(svg)
    need(kmcp.text('brush_lab', action='nodes').count('\n') > 60, 'Claude can read what the nodes are')
    kmcp.text('select_brush', name='Bare'); clear()
    draw(0.5); im = canvas(); a, b, c = ink(im), ink(im, STEM), ink(im, (242, 184, 75))
    stars = [c]   # they swell on each kick and are tiny between two: look for as long as three kicks
    for i in range(24):
        time.sleep(0.04); stars.append(ink(canvas(), (242, 184, 75)))
    if os.environ.get('SHOT'): im.save(os.environ['SHOT'] + '.bare.png')
    need(a > 4000 and b > 1000 and max(stars) > 1000, 'the vine pasted into another brush is on the canvas: %d px, %d of its stem, up to %d of its stars' % (a, b, max(stars)))
    need(min(stars) * 2 < max(stars), 'and its stars swell with the kicks: %d to %d px' % (min(stars), max(stars)))
    kmcp.text('brush_lab', action='use', name='Silk Strands'); clear(); draw(0.5); a = ink(canvas())
    kmcp.text('brush_lab', action='use', name='Silk Strands nodes'); clear(); draw(0.5); b = ink(canvas())
    need(a > 1000 and abs(a - b) < 0.2 * a, 'the converted brush covers what the slider brush does: %d and %d px' % (a, b))
    kmcp.text('brush_lab', action='use', name='Alive'); clear(); draw(0.5); im = canvas()
    if os.environ.get('SHOT'): im.save(os.environ['SHOT'] + '.alive.png')   # (the reddest end is behind the left panel)
    need(ink(im, (223, 64, 82)) > 300 and ink(im, (32, 255, 96)) > 300, 'Cells run from one colour of the Ramp to the other: %d and %d px' % (ink(im, (223, 64, 82)), ink(im, (32, 255, 96))))
    # ---- Alternate swaps its two colours on the beat, on a stroke that is already drawn
    kmcp.text('brush_lab', action='save', name='Swaps', text='nodebrush = 1\nnode pen pen 0 0\nnode r ribbon 235 0\nset r.width = 30\nnode a alternate 235 200\nset a.c1 = #ff2050\nset a.c2 = #20ff60\nset a.swap = beat\nset a.every = 0\n'
        'node l layer 470 0\nnode out brush 705 0\nwire pen.o -> r.a\nwire r.o -> l.a\nwire a.o -> l.c\nwire l.o -> out.1\n')
    kmcp.text('brush_lab', action='use', name='Swaps'); clear(); draw(0.5); seen = ''; t = time.time()
    while time.time() < t + 5:
        im = canvas(); seen += 'r' if ink(im, (255, 32, 80)) > 2000 else 'g' if ink(im, (32, 255, 96)) > 2000 else ''
    turns = len(re.sub(r'(.)\1+', r'\1', seen)) - 1
    need(5 <= turns <= 12 and strokes() == 1, 'Alternate swaps on the beat: %d times in 5 s at 128 BPM (%s)' % (turns, seen))
    kmcp.text('brush_lab', action='use', name='Seen'); kmcp.text('brush_lab', action='open'); time.sleep(2)
    need(len(where()['previews']) == 2, 'the same previews are open after a restart: %s' % sorted(where()['previews']))
    clear(); draw(0.5); a = strokes(); kmcp.text('brush_lab', action='use', name='Night Vine'); clear(); draw(0.5)
    need(a == strokes() > 0, 'and the brush draws what it draws without them: %d and %d shapes' % (a, strokes()))
    kmcp.text('clear_canvas')
sys.exit(1 if fails else 0)
PYEOF
}
rc=0
start nodes-run.log
for p in ${PARTS:-make previews select groups convert}; do part $p || rc=1; done
[ -n "${PARTS:-}" ] || start nodes-run2.log
[ -n "${PARTS:-}" ] || part again || rc=1
pkill -f -- "-Dkinseam.nodesRun=true"
if grep -a "Exception" "$KINSEAM_DIR/nodes-run.log" $([ -n "${PARTS:-}" ] || echo "$KINSEAM_DIR/nodes-run2.log"); then echo "FAIL errors in the log"; rc=1; fi
[ $rc = 0 ] && echo "NODES TESTS OK" || echo "NODES TESTS FAILED"
exit $rc
