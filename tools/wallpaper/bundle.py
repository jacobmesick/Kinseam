"""Everything a wallpaper needs, inside its index.html: nothing can be left behind when it is copied or imported.
python3 bundle.py <wallpaper folder>"""
import base64, os, sys

d = sys.argv[1]
read = lambda f: open(os.path.join(d, f), encoding='utf-8').read()
page = read('index.html')
for f in ('data.js', 'viewer.js'):
    tag = '<script src="%s"></script>' % f
    assert page.count(tag) == 1, f
    page = page.replace(tag, '<script>\n' + read(f).replace('</', '<\\/') + '\n</script>')
for f, kind in (('signature.png', 'image/png'), ('kinseam.svg', 'image/svg+xml')):
    path = os.path.join(d, f)
    if os.path.exists(path):
        page = page.replace('src="%s"' % f, 'src="data:%s;base64,%s"' % (kind, base64.b64encode(open(path, 'rb').read()).decode()))
    elif f == 'signature.png':
        import re
        page = re.sub(r'<img id="signature"[^>]*>', '', page)
open(os.path.join(d, 'index.html'), 'w', encoding='utf-8', newline='').write(page)
for f in ('data.js', 'viewer.js', 'signature.png', 'kinseam.svg'):
    if os.path.exists(os.path.join(d, f)): os.remove(os.path.join(d, f))
print('One file: %.1f MB' % (os.path.getsize(os.path.join(d, 'index.html')) / 1e6))
