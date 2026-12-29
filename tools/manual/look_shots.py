"""The manual's pictures of the node view and Puppet Layers. Run by tools/manual/node_steps.sh with SCRIPT=tools/manual/look_shots.py."""
import base64, io, json, math, os, subprocess, sys, time
sys.path.insert(0, 'tools/tests'); import kmcp
from PIL import Image, ImageGrab
kmcp.TIMEOUT = 60
OUT = os.environ.get('OUT', 'docs/manual')
T = kmcp.text

mouse = subprocess.Popen(os.environ['ROBOT'].split(), stdin=subprocess.PIPE, stdout=subprocess.PIPE, text=True)
def robot(*a):
    mouse.stdin.write('\t'.join(str(x) for x in a) + '\n'); mouse.stdin.flush()
    if mouse.stdout.readline().strip() != 'done': sys.exit('the mouse stopped')
    time.sleep(0.3)
def screen(): return ImageGrab.grab(xdisplay=os.environ.get('DISPLAY', ':99')).convert('RGB')
def cut(im, x, y, r, b):
    k = im.width / 1600.0; return im.crop([round(v * k) for v in (x, y, r, b)])
def save(im, name, wide=1800):
    im.thumbnail((wide, wide)); im.save(os.path.join(OUT, name + '.png'), optimize=True); print(name, im.size, flush=True)
def where(): return json.loads(T('brush_lab', action='where'))
def click(b): robot('click', *where()['buttons'][b])
def lab():
    w = where(); return cut(screen(), w['canvas'][0] - 3, w['buttons']['Add node'][1] - 22, w['stroke'][0] + w['stroke'][2] + 6, w['canvas'][1] + w['canvas'][3] + 24)
def canvas():
    x, y, w, h = where()['canvas']; return cut(screen(), x, y, x + w, y + h - 52)   # without the zoom buttons
def trim(im):
    """The canvas without its empty edges: what differs from the grid"""
    import numpy as np
    a = np.asarray(im).astype(int).max(axis=2) > 165
    a[:20] = a[-20:] = False; a[:, :20] = a[:, -20:] = False   # the edge that says it has the keys
    ys, xs = np.where(a[:, 20:-20].any(axis=1))[0], np.where(a[20:-20].any(axis=0))[0]
    return im.crop((max(0, xs[0] - 30), max(0, ys[0] - 30), min(im.width, xs[-1] + 30), min(im.height, ys[-1] + 30)))
def use(name):
    T('brush_lab', action='use', name=name); T('brush_lab', action='open'); time.sleep(2.5); click('Fit'); time.sleep(0.6)

def picture():
    c = [x for x in kmcp.call('screenshot', format='png', max_width=1600)['content'] if x['type'] == 'image'][0]
    return Image.open(io.BytesIO(base64.b64decode(c['data']))).convert('RGB')

# Puppet Layers
def P(**a): return T('puppet', **a)
T('clear_canvas'); T('set_colors', color='#FFC45E', second_color='#8FC3CC', alpha=255, blend='normal')
P(action='sample', name='Moth'); P(action='symmetry', on=True)
for n, v in (('Kick', .7), ('Bass', .35), ('Snare', .1), ('Wave 1 bar', .5), ('Wave 4 bars', .6), ('Intensity', .4)): P(action='play', name=n, value=v)
T('brush_lab', action='use', name='Night Vine')
def paint(part, ys):
    P(action='paint_on', node=part); time.sleep(1)
    for y in ys:
        T('draw_stroke', points=[[0.38 + 0.24 * i / 30, y + 0.05 * math.sin(i / 30 * 6.3)] for i in range(31)], duration_ms=500); time.sleep(.5)
paint('Left lower wing', (.42, .58)); paint('Left upper wing', (.38, .5, .62))
time.sleep(1); save(cut(screen(), 288, 180, 1562, 820), 'puppet-one-layer')
P(action='paint_on', node='whole')
for n in ('Left upper wing', 'Right upper wing', 'Left lower wing', 'Right lower wing', 'Body', 'Left feeler', 'Right feeler'): P(action='audience', node=n, on=True)
time.sleep(1.5)
b = picture(); save(b.crop((b.width // 8, 0, b.width * 7 // 8, b.height)), 'puppet-painted')
T('show_panel', panel='puppets'); time.sleep(2.5); save(cut(screen(), 210, 110, 1390, 890), 'puppet-layers')
T('show_panel', panel='puppets', show=False); P(action='clear'); time.sleep(1)

# the node view
T('clear_canvas'); use('Night Vine'); time.sleep(1.5); save(lab(), 'node-view')
s = where()['sockets']; g = [k for k in s if k.startswith('g') and k.endswith('.seeds')][0]
robot('click', s[g][0] + 30, s[g][1]); time.sleep(0.5); robot('move', s[g][0] + 34, s[g][1] + 1); time.sleep(0.8); save(lab(), 'node-one')
click('Add node'); time.sleep(0.8); w = where()
x, y = w['canvas'][0] - 3, w['buttons']['Add node'][1] - 22
save(cut(screen(), x, y, x + 560, y + 560), 'node-add', 900); robot('key', w['canvas'][0] + w['canvas'][2] // 2, w['canvas'][1] + 20, 27)

# a group, folded and open
use('Meadow'); a = trim(canvas()); p = where()['groups']['Stem']; robot('twice', *p); time.sleep(1); click('Fit'); time.sleep(0.6); b = trim(canvas())
h = min(a.height, b.height); a, b = [i.resize((round(i.width * h / i.height), h), Image.LANCZOS) for i in (a, b)]
im = Image.new('RGB', (a.width + b.width + 16, h), 'white'); im.paste(a, (0, 0)); im.paste(b, (a.width + 16, 0)); save(im, 'node-group')

# an SVG in a node, and its previews
use('Ladybugs'); a = trim(canvas())
for n in sorted(set(k.split('.')[0] for k in where()['sockets'])):
    s = where()['sockets']; o = s.get(n + '.o') or s.get(n + '.1')
    x = o[0] - 40 if n + '.o' in s else o[0] + 60
    robot('click', x, o[1] if n + '.o' in s else o[1] - 26); robot('key', x, o[1], 80)
click('Fit'); time.sleep(2.5); save(trim(canvas()), 'node-previews', 1500)
T('clear_canvas'); T('draw_stroke', points=[[0.05 + 0.9 * i / 40, 0.5 - 0.22 * math.sin(i / 40 * 6.3)] for i in range(41)], duration_ms=700); time.sleep(1.5)
b = picture(); b = b.crop((0, round(b.height * .2), b.width, round(b.height * .8)))
a, b = [i.resize((1500, round(i.height * 1500 / i.width)), Image.LANCZOS) for i in (a, b)]
im = Image.new('RGB', (1500, a.height + b.height), 'white'); im.paste(a, (0, 0)); im.paste(b, (0, a.height)); save(im, 'node-svg')
