"""Your first node brush, step by step, with the real mouse. Run by tools/manual/node_steps.sh."""
import base64, json, math, os, re, subprocess, sys, time
sys.path.insert(0, 'tools/tests'); import kmcp
from PIL import ImageGrab
kmcp.TIMEOUT = 60
OUT = os.environ.get('OUT', 'docs/manual/nodes')

mouse = subprocess.Popen(os.environ['ROBOT'].split(), stdin=subprocess.PIPE, stdout=subprocess.PIPE, text=True)
def robot(*a):
    mouse.stdin.write('\t'.join(str(x) for x in a).replace('\n', '\\n') + '\n'); mouse.stdin.flush()
    if mouse.stdout.readline().strip() != 'done': sys.exit('the mouse stopped')
    time.sleep(0.25)
def where(): return json.loads(kmcp.text('brush_lab', action='where'))
def need(ok, what):
    print(('ok   ' if ok else 'FAIL ') + what, flush=True)
    if not ok:
        screen().save(os.path.join('/tmp', 'node-steps-fail.png')); sys.exit(1)
def click(b):
    p = where()['buttons'].get(b); need(p is not None, 'button ' + b); robot('click', *p)
def screen(): return ImageGrab.grab(xdisplay=os.environ.get('DISPLAY', ':99')).convert('RGB')
def lab(im):
    """The Brush Lab's own part of the screen: from its first button to the end of its test stroke"""
    w = where(); k = im.width / 1600.0
    x = w['canvas'][0] - 3 if w['canvas'][0] < 450 else w['search'][0] - 26   # the browser may be shut
    y, r = w['buttons']['New...'][1] - 22, w['stroke'][0] + w['stroke'][2] + 6
    return im.crop([round(v * k) for v in (x, y, r, w['canvas'][1] + w['canvas'][3] + 24)])
def shot(name, kick=False):
    im = lab(screen())
    if kick:   # the fullest test stroke of a beat or so
        w = where(); x, y, wide, high = w['stroke']; all = []
        for i in range(16):
            s = screen(); q = s.width / 1600.0
            t = s.crop([round(v * q) for v in (x, y, x + wide, y + high)]).convert('L')
            all.append((sum(t.histogram()[:235]), i, s)); time.sleep(0.03)
        im = lab(max(all)[2])
    im.thumbnail((1800, 1800)); im.save(os.path.join(OUT, 'step-%s.png' % name), optimize=True)
def nodes(w): return set(k.split('.')[0] for k in w['sockets'])
def place(name, to):
    """A node dragged in from the browser"""
    w = where(); had = nodes(w)
    robot('fill', w['search'][0], w['search'][1], name.lower()); w = where()
    need(name in w['browser'], 'searching finds ' + name)
    robot(*(w['browser'][name] + to)); w = where(); new = nodes(w) - had
    need(len(new) == 1, '%s is in: %s %s' % (name, new, w['status']))
    return new.pop()
def at(fx, fy):
    c = where()['canvas']; return [round(c[0] + c[2] * fx), round(c[1] + c[3] * fy)]
def halfway(a, b):
    s = where()['sockets']; return [round((s[a][0] + s[b][0]) / 2), round((s[a][1] + s[b][1]) / 2)]
def wire(a, b):
    s = where()['sockets']; robot(*(s[a] + s[b])); return where()['status']
def number(socket, v):
    """Double-click a slider and type"""
    s = where()['sockets']; n = socket.split('.')[0]; x, y = s[socket]
    robot('twice', round(x + (s[n + '.o'][0] - x) * 0.56), y); robot('keys', '%s\n' % v)
def fit(): click('Fit'); time.sleep(0.3)
def move(n, to):
    s = where()['sockets']; p = s[n + '.o']; robot(p[0] - 40, p[1], *to)
def text(): click('Save'); time.sleep(1); return kmcp.text('brush_lab', action='get', name='My Brush')

kmcp.text('brush_lab', action='open'); time.sleep(1.5)
click('New...'); time.sleep(0.8)
click('Nodes')
im = screen(); x, y = where()['buttons']['Create brush']; k = im.width / 1600.0   # only the little window
im.crop([round(v * k) for v in (x - 207, y - 180, x + 90, y + 20)]).save(os.path.join(OUT, 'step-1-new.png'), optimize=True)
click('Create brush'); time.sleep(1.5); shot('2-start')

# 3: pressure makes it swell
p = place('Pressure', at(0.16, 0.22))
wire(p + '.o', 'ribbon1.width'); number('ribbon1.width', 40); fit(); time.sleep(0.6); shot('3-pressure')
# 4: a node dropped on a wire
t = place('Taper', halfway('pen.o', 'ribbon1.a')); fit(); time.sleep(0.6); shot('4-taper')
# 5: a second layer
a = place('Points along', at(0.24, 0.72)); st = place('Stamps', at(0.48, 0.72)); l = place('Layer', at(0.72, 0.72)); fit()
wire('pen.o', a + '.a'); wire(a + '.o', st + '.a'); wire(st + '.o', l + '.a'); wire(l + '.o', 'brush.2')
number(a + '.spacing', 44); number(st + '.size', 34); time.sleep(3.5); shot('5-stamps')
# 6: the kick opens the stamps, and a Curve on its wire keeps them in sight in between
k = place('Kick', at(0.10, 0.80)); wire(k + '.o', st + '.size'); fit()
c = place('Curve', halfway(k + '.o', st + '.size')); fit(); number(c + '.lo', 0.4); number(c + '.hi', 1.4); time.sleep(0.6); shot('6-kick', kick=True)
# 7: colours
pa = place('Palette', at(0.60, 0.78)); click('More'); click('Node browser'); fit(); wire(pa + '.o', l + '.c'); time.sleep(0.6); shot('7-colour', kick=True)
# 8: what doesn't fit
said = wire(l + '.o', 'ribbon1.a'); shot('8-refused'); need('plugs only into the Brush' in said, said); time.sleep(5)
# 9: a slider of its own
x, y = halfway(c + '.o', st + '.size'); robot('rclick', x, y); shot('9-menu'); robot('click', x + 30, y + 14); time.sleep(0.6); fit(); shot('9-pin', kick=True)
need(any(n.startswith('pin') for n in nodes(where())), 'the wire is pinned: ' + where()['status'])
# 10: previews
for n in (a, st, l):
    s = where()['sockets']; p = (s[n + '.o'][0] - 40, s[n + '.o'][1] - 10); robot('click', *p); robot('key', *p, 80)
fit(); time.sleep(0.6); shot('10-previews', kick=True)
print(text())

# 11: on the canvas, in the colours it was given
kmcp.text('clear_canvas'); time.sleep(0.5)
for y, h in ((0.25, 0.13), (0.52, -0.15), (0.80, 0.11)):
    kmcp.text('draw_stroke', points=[[0.1 + 0.8 * i / 40, y - h * math.sin(i / 40 * 2 * math.pi)] for i in range(41)], duration_ms=700); time.sleep(0.4)
time.sleep(1); best = b''
for i in range(6):   # the one with most on it, on a kick
    c = [x for x in kmcp.call('screenshot', format='png', max_width=1600)['content'] if x['type'] == 'image'][0]
    best = max(best, base64.b64decode(c['data']), key=len)
open(os.path.join(OUT, 'step-11-canvas.png'), 'wb').write(best)
