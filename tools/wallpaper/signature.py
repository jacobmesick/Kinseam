"""A signature, photographed or drawn, as a see-through mark: how dark the ink is becomes how solid it is.
python3 signature.py <picture> <signature.png> [#colour]"""
import sys
import numpy as np
from PIL import Image, ImageFilter, ImageOps

src = ImageOps.exif_transpose(Image.open(sys.argv[1]))
colour = sys.argv[3] if len(sys.argv) > 3 else '#F6E3B4'
if src.mode in ('RGBA', 'LA') and np.asarray(src.getchannel('A')).min() < 250:
    a = np.asarray(src.getchannel('A')).astype('f4') / 255                    # already see-through
else:
    g = src.convert('L'); g.thumbnail((2000, 2000))
    v = np.asarray(g).astype('f4')
    if np.median(v) < 110: v = 255 - v                                        # light ink on a dark ground
    paper = np.asarray(Image.fromarray(v.astype('u1')).filter(ImageFilter.MaxFilter(9)).filter(ImageFilter.GaussianBlur(max(g.size) / 25))).astype('f4')
    d = np.clip(1 - v / np.maximum(paper, 1), 0, 1)                           # against the paper around it: shadows go
    a = np.clip((d - .12) / max(.1, np.percentile(d, 99.7) * .75 - .12), 0, 1)
ys, xs = np.where(a > .3)
if len(xs) == 0: sys.exit('No signature found in that picture')
m = 12; a = a[max(0, ys.min() - m):ys.max() + m, max(0, xs.min() - m):xs.max() + m]
rgb = [int(colour[i:i + 2], 16) for i in (1, 3, 5)]
out = Image.fromarray(np.dstack([np.full(a.shape, c, 'u1') for c in rgb] + [(a * 255).astype('u1')]), 'RGBA')
out.thumbnail((1200, 320)); out.save(sys.argv[2])
print('Signature %dx%d' % out.size)
