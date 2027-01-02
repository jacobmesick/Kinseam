"""The manual's picture of the whole window and of an open group in the brush list: docs/manual/main.png, brush-groups.png.
Kinseam must be running with MCP and the demo music (tools/manual/start.sh) on a 1600x1000 X display (DISPLAY) with nothing
else on it: the side panels are windows of their own, so the whole screen is taken. KINSEAM_DIR as for kmcp."""
import json, os, sys, time
sys.path.insert(0, os.path.join(os.path.dirname(__file__), '..', 'tests'))
import kmcp
from PIL import ImageGrab

def shape(brush, s, x, y, size, ms=900, lab=False):
    if lab:
        kmcp.text('brush_lab', action='use', name=brush)
    else:
        kmcp.text('select_brush', name=brush)
    kmcp.text('draw_shape', shape=s, x=x, y=y, size=size, duration_ms=ms)

def screen():
    im = ImageGrab.grab(xdisplay=os.environ['DISPLAY']).convert('RGB')
    return im.crop(im.point(lambda v: 255 if v > 8 else 0).getbbox())

kmcp.text('canvas_size', fit=True)
kmcp.text('clear_canvas')
kmcp.text('set_colors', color='#ff3d7f', second_color='#33d1ff', background='#101018')
shape('Silk Ribbon', 'wave', 0.64, 0.3, 0.16, 1200)
kmcp.text('set_colors', color='#33d1ff', second_color='#8a5cff')
shape('Glitter', 'spiral', 0.84, 0.68, 0.14, 1200)
kmcp.text('set_colors', color='#ffd23d', second_color='#ff3d7f')
shape('Night Vine', 'circle', 0.47, 0.7, 0.14, 1200, lab=True)
time.sleep(6)
main = screen()
main.save('docs/manual/main.png', optimize=True)
print('main', main.size)
rows = json.loads(kmcp.text('show_panel', panel='brush_list'))['rows']
print([r for r in rows if 'under Vine' in r or r.startswith('brush Vine')])
main.crop((0, 0, 300, 420)).save('docs/manual/brush-groups.png', optimize=True)
