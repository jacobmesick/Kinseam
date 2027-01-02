"""One picture per brush for the manual: docs/manual/brushes/<name>.jpg and docs/BRUSHES.md.
Kinseam must be running with MCP and the demo music (tools/manual/start.sh). KINSEAM_DIR as for kmcp.
Each brush draws the same three strokes (a wave, a circle, a spiral) in the same two colours.
With brush names as arguments, only those are shot again ("nodes": every node version); the others keep their pictures."""
import base64, io, json, os, re, sys, time
sys.path.insert(0, os.path.join(os.path.dirname(__file__), '..', 'tests'))
import kmcp
from PIL import Image

OUT = os.path.join('docs', 'manual', 'brushes')
os.makedirs(OUT, exist_ok=True)

def slug(name):
    return re.sub(r'[^a-z0-9]+', '-', name.lower()).strip('-')

def frame():
    r = kmcp.call('screenshot', view='output', max_width=480, format='png')
    data = [c for c in r['content'] if c['type'] == 'image'][0]['data']
    return Image.open(io.BytesIO(base64.b64decode(data))).convert('RGB')

def picture(path, frames=1):
    shots = [frame() for _ in range(frames)]   # brushes that flash: the fullest of some
    max(shots, key=lambda im: sum(im.convert('L').histogram()[40:])).save(path, quality=85)

info = kmcp.obj('list_brushes')
brushes = [b.split('  <-')[0].strip() for b in info['brushes']]
kmcp.text('canvas_size', width=960, height=540)
for name in ('Mirror', 'Repeat'):
    try:
        kmcp.text('set_affect', name=name, on=False)
    except Exception:
        pass
rows = []
only = set(sys.argv[1:])
nodes = [b + ' nodes' for b in brushes if b != 'Brush Lab']   # the same brushes, made of nodes
if 'nodes' in only:
    only.update(nodes)
for name in brushes + nodes:
    f = slug(name) + '.jpg'
    if only and name not in only and os.path.exists(os.path.join(OUT, f)):
        rows.append((name, f))
        continue
    kmcp.text('clear_canvas')
    if name in nodes:
        kmcp.text('brush_lab', action='use', name=name)
    else:
        kmcp.text('select_brush', name=name)
    kmcp.text('set_colors', color='#ff3d7f', second_color='#33d1ff', background='#101018')
    kmcp.text('draw_shape', shape='wave', x=0.5, y=0.3, size=0.18, duration_ms=900)
    kmcp.text('draw_shape', shape='circle', x=0.27, y=0.68, size=0.2, duration_ms=700)
    kmcp.text('draw_shape', shape='spiral', x=0.73, y=0.68, size=0.2, duration_ms=900)
    flash = name.startswith('Lightning')
    time.sleep(.2 if flash else 1.6)   # animated brushes move with the demo music
    picture(os.path.join(OUT, f), 25 if flash else 1)
    rows.append((name, f))
    print('ok', name)
kmcp.text('clear_canvas')
kmcp.text('canvas_size', fit=True)

md = ['# Kinseam brushes', '',
      'Every brush drawing the same three strokes (a wave, a circle and a spiral) in the same two colours, '
      'a moment after drawing, with music playing. Animated brushes keep moving, so yours will not look exactly like this. '
      'The [README](../README.md#what-kinseam-adds-to-alchemy) says what each one does. '
      'Made by `tools/manual/brush_gallery.py`.', '']
def table(rows):
    for i in range(0, len(rows), 3):
        group = rows[i:i + 3]
        md.append('| ' + ' | '.join(n for n, _ in group) + ' |')
        md.append('|' + '---|' * len(group))
        md.append('| ' + ' | '.join('![%s](manual/brushes/%s)' % (n, f) for n, f in group) + ' |')
        md.append('')
table(rows[:len(brushes)])
md += ['## The same brushes, made of nodes', '',
       'Open one in the Brush Lab to see how it is made and to change any part of it. They draw the way the old ones do, not line for line: '
       'chance plays a part in many of them. [The manual](MANUAL.md#the-old-brushes-as-nodes) has more.', '']
table(rows[len(brushes):])
# recipes shot by hand (kept when the brushes are shot again)
md += ['## Brush Lab recipes', '',
       'Swath, with **Blend: Add** on a dark background (three slow strokes with the demo music).', '',
       '| Swath |', '|---|', '| ![Swath](manual/brushes/swath.jpg) |', '']
open(os.path.join('docs', 'BRUSHES.md'), 'w').write('\n'.join(md))
print('wrote %d brushes' % len(rows))
