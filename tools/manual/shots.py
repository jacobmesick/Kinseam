"""The manual's window pictures on this computer's system (Windows, Mac or Linux):
docs/manual/main-<tag>.png (the whole window, with the Spout or Syphon button) and
docs/manual/output-<tag>.png (the Spout / Syphon options window).
Kinseam must be running with MCP and the demo music (tools/manual/start.sh). KINSEAM_DIR as for kmcp.
Usage: shots.py <tag>   e.g. windows, mac. GitHub's Windows and Mac machines run it (.github/workflows/manual-shots.yml)."""
import base64, io, os, sys, time
sys.path.insert(0, os.path.join(os.path.dirname(__file__), '..', 'tests'))
import kmcp
from PIL import Image

tag = sys.argv[1] if len(sys.argv) > 1 else 'here'
os.makedirs(os.path.join('docs', 'manual'), exist_ok=True)

def save(path, **args):
    r = kmcp.call('screenshot', format='png', **args)
    imgs = [c for c in r['content'] if c['type'] == 'image']
    if not imgs:
        raise SystemExit('no picture for %s: %s' % (path, r['content'][0].get('text')))
    im = Image.open(io.BytesIO(base64.b64decode(imgs[0]['data']))).convert('RGB')
    im.save(path, optimize=True)
    print('wrote', path, im.size)

def shape(brush, s, x, y, size, ms=900):
    kmcp.text('select_brush', name=brush)
    kmcp.text('draw_shape', shape=s, x=x, y=y, size=size, duration_ms=ms)

kmcp.text('canvas_size', fit=True)
kmcp.text('show_panel', panel='audio', show=True)
kmcp.text('show_panel', panel='brushes', show=True)
kmcp.text('clear_canvas')
kmcp.text('set_colors', color='#ff3d7f', second_color='#33d1ff', background='#101018')
shape('Silk Ribbon', 'wave', 0.5, 0.32, 0.2, 1200)
kmcp.text('set_colors', color='#ffd23d', second_color='#ff3d7f')
shape('Frequency Bloom', 'circle', 0.3, 0.66, 0.14)
kmcp.text('set_colors', color='#33d1ff', second_color='#8a5cff')
shape('Glitter', 'spiral', 0.7, 0.66, 0.16, 1200)
time.sleep(2.0)
save(os.path.join('docs', 'manual', 'main-%s.png' % tag), view='window', max_width=1600)

kmcp.text('show_panel', panel='spout', show=True)
time.sleep(1.0)
title = 'Syphon' if tag == 'mac' else 'Spout'
save(os.path.join('docs', 'manual', 'output-%s.png' % tag), view='panel', title=title, max_width=900)
kmcp.text('show_panel', panel='spout', show=False)
