"""Kinseam wallpaper (a test): the five baked runs -> one data.js for the viewer.
python3 pack.py <raw base> <out folder> <title> [zoom] [glow, 0 to 1]
Only outlines and colours go in: no brush, setting, pen point, seed or sound."""
import sys, json, gzip, base64, math, struct
import numpy as np

KEYS = 5            # quiet, bass, mid, high, kick
BASE_STEP, KEY_FRAMES = 2, 10
Q = 16              # sixteenths of a pixel

def load(path):
    b = open(path, 'rb').read(); o = 0
    def i():
        nonlocal o
        v = struct.unpack_from('>i', b, o)[0]; o += 4; return v
    def s():
        nonlocal o
        n = i(); v = b[o:o + n].decode(); o += n; return v
    def f():
        nonlocal o
        n = i(); v = np.frombuffer(b, '>f4', n, o).astype('f4'); o += 4 * n; return v
    w, h, bg, fps, F, _ = [i() for _ in range(6)]
    fr = []
    for _ in range(F):
        d = {}
        for _ in range(i()):
            n = s(); ops = s(); bl = i(); fi = i(); od = i(); mi = f(); ex = f(); xy = f()
            d[n] = (ops, bl, fi, od, ex, xy, mi)
        fr.append(d)
    return w, h, bg & 0xffffff, fps, fr

def subpaths(ops):
    """where each piece of an outline starts and ends, in points"""
    out, n, start = [], 0, 0
    for c in ops:
        if c == 'M' and n > start:
            out.append((start, n)); start = n
        n += {'M': 1, 'L': 1, 'Q': 2, 'C': 3}.get(c, 0)
    if n > start: out.append((start, n))
    return out

def drift(run, subs, turns=False):
    """how far pieces wander or turn during one steady sound, against their size: over 1 they travel"""
    a = run[0]; worst = []
    for s, e in subs[:80]:
        if e - s < 3: continue
        z0 = a[s:e, 0] + 1j * a[s:e, 1]; c0 = z0.mean(); z0 = z0 - c0
        size = max(2.0, np.abs(z0).max()); m = 0
        for f in run[::3]:
            z = f[s:e, 0] + 1j * f[s:e, 1]; c = z.mean()
            turn = abs(np.angle((np.conj(z0) * (z - c)).sum())) / math.radians(30)
            m = max(m, 0 if turns else abs(c - c0) / size / 1.2, turn if (np.abs(z0).max() > 2) else 0)
        worst.append(m)
    return float(np.median(worst)) if worst else 0.0

def groups(rest, subs):
    """pieces that sit together (the petals of one flower), as lists of points"""
    mid = [rest[s:e].mean(axis=0) for s, e in subs]
    rad = [max(2.0, float(np.abs(rest[s:e] - m).max())) for (s, e), m in zip(subs, mid)]
    left, out = set(range(len(subs))), []
    while left:
        todo, g = [left.pop()], []
        while todo:
            i = todo.pop(); g.append(i)
            near = [j for j in left if np.hypot(*(mid[i] - mid[j])) < 1.3 * (rad[i] + rad[j])]
            left.difference_update(near); todo += near
        out.append(np.concatenate([np.arange(*subs[i]) for i in g]))
    return out

def unturned(now, rest, gs):
    """now, with each group turned back to how it stands at rest: what is left is how it opens and swells"""
    out = now.copy()
    for g in gs:
        a = rest[g, 0] + 1j * rest[g, 1]; b = now[g, 0] + 1j * now[g, 1]
        a0, b0 = a.mean(), b.mean(); t = (np.conj(a - a0) * (b - b0)).sum()
        if abs(t) > 0:
            b = (b - b0) * np.conj(t / abs(t)) + b0
            out[g, 0], out[g, 1] = b.real, b.imag
    return out

def joints(base):
    """a puppet's parts: for each sound, how each turns about its own joint and where the joint is, 30 times a second"""
    out = {}
    tr = []
    for k in range(KEYS):
        d = {}
        try: lines = open(f'{base}.{k}.parts').read().split('\n')
        except OSError: return out
        for l in lines:
            a = l.split()
            if a: d.setdefault(a[1], []).append([float(v) for v in a[2:]])
        tr.append({u: np.array(v) for u, v in d.items()})
    for u in tr[0]:
        if not all(u in t and len(t[u]) == len(tr[0][u]) for t in tr): continue
        al = np.concatenate([t[u] for t in tr])          # x' = m0 x + m2 y + m4, y' = m1 x + m3 y + m5
        am = al - al.mean(axis=0)                        # the joint: the point that moves least
        A = np.concatenate([am[:, [0, 2]], am[:, [1, 3]]]); b = -np.concatenate([am[:, 4], am[:, 5]])
        c = np.linalg.lstsq(A, b, rcond=None)[0] if np.abs(A).max() > 1e-4 else np.zeros(2)
        flip = al[0, 0] * al[0, 3] - al[0, 1] * al[0, 2] < 0
        keys = []
        for t in tr:
            m = t[u]; th = np.unwrap(np.arctan2(m[:, 1], m[:, 0])); at = np.stack([m[:, 0] * c[0] + m[:, 2] * c[1] + m[:, 4], m[:, 1] * c[0] + m[:, 3] * c[1] + m[:, 5]], 1)
            v = np.column_stack([np.degrees(th), at])
            n = 60; w = np.linspace(0, 1, n)[:, None]     # the end runs into the beginning: it can go round for ever
            v = np.concatenate([v[-n:] * (1 - w) + v[:n] * w, v[n:-n]])[::2]
            keys.append([[round(float(x), 2) for x in v.mean(axis=0)], [[round(float(x), 2) for x in r] for r in v - v.mean(axis=0)]])
        out[u] = dict(c=[round(float(x), 2) for x in c], s=round(float(np.hypot(al[:, 0], al[:, 1]).mean()), 4), f=int(flip), k=keys)
    return out

def main(base, out, title, zoom=1, glow=0):
    runs = [load(f'{base}.{k}') for k in range(KEYS)]
    w, h, bg, fps, quiet = runs[0]
    F = len(quiet)
    frames = [r[4] for r in runs]
    frames[4] = [frames[4][min(len(frames[4]) - 1, i // 2)] for i in range(F)]   # kicks are kept at half the rate
    bi = list(range(0, F, BASE_STEP)); ki = [round(j * (F - 1) / (KEY_FRAMES - 1)) for j in range(KEY_FRAMES)]
    names = sorted((n for n in quiet[0] if all(n in f for f in quiet)), key=lambda n: quiet[0][n][3])
    shapes, chunks, off, still, trav, moved, lead = [], [], 0, 0, 0, 0, {}
    parts = joints(base)
    def put(a):
        nonlocal off
        a = np.clip(np.nan_to_num(np.rint(a)), -32768, 32767).astype('<i2')
        d = np.diff(a, axis=0, prepend=np.zeros((1,) + a.shape[1:], '<i2')).astype('<i2')    # small numbers zip well
        chunks.append(d.tobytes()); at = off; off += a.size; return at
    for n in names:
        ops, blend, fill, _, ex, xy, mi = quiet[0][n]
        if len(xy) < 4: 
            alt = next((f[n] for f in quiet if len(f[n][5]) >= 4), None)
            if alt is None: continue
            ops, blend, fill, _, ex, xy, mi = alt
        same = lambda k: all(n in f and f[n][0] == ops for f in frames[k])
        pts = lambda k: np.stack([f[n][5].reshape(-1, 2) for f in frames[k]])
        ok = [same(k) for k in range(KEYS)]
        subs = subpaths(ops.rstrip('E')); src = 0; travels = False
        got = {k: pts(k) for k in range(KEYS) if ok[k]}
        if ok[0]:
            d = {k: drift(got[k], subs) for k in range(1, 4) if ok[k]}
            q0 = drift(got[0], subs)
            # dots that walk, and things that turn by themselves, are followed; the rest only bends
            if d and max(d.values()) > 1 and len(subs) == 1 and ('Z' in ops and len(xy) < 120 or q0 > 1):
                src = lead.setdefault(n.split(':')[0], max(d, key=d.get)); travels = True   # one stroke, one march
        s = dict(o=ops.rstrip('E'), e=int(ops.endswith('E')), b=blend, f=fill, n=len(xy) // 2)
        if len(mi): s['m'] = [[round(float(v), 4) for v in mi[i:i + 6]] for i in range(0, len(mi), 6)]   # Mirror's copies
        if ok[0]:
            s['p'] = put(got[src][bi] * Q)
            c = got[src][bi].mean(axis=1); hop = np.hypot(*np.diff(c, axis=0).T)
            if travels and len(xy) < 120:   # round again from the start: a jump, not a walk across the picture
                s['j'] = [int(i) for i in np.where((hop > .5 * np.hypot(*np.ptp(c, axis=0))) & (hop > 2 * np.median(hop)))[0]]
        else:
            s['p'] = put(np.stack([xy.reshape(-1, 2)] * len(bi)) * Q); still += 1
        s['x'] = [[round(float(v), 1) for v in f[n][4][:5]] for f in ([frames[src][i] for i in bi] if ok[0] else [quiet[0]])]
        if all(a == s['x'][0] for a in s['x']): s['x'] = s['x'][:1]
        if len(ex) > 5: s['g'] = [round(float(v), 1) for v in ex[5:]]
        s['d'] = [0] * 4; s['c'] = [0] * 4
        m0 = np.mean([f[n][4][:5] for f in frames[src]], axis=0) if all(n in f for f in frames[src]) else ex[:5]
        for k in range(1, KEYS):
            if not all(n in f for f in frames[k]): continue
            dc = np.mean([f[n][4][:5] for f in frames[k]], axis=0) - m0
            if np.abs(dc).max() > 1: s['c'][k - 1] = [round(float(v), 1) for v in dc]
            if travels or not ok[0] or not ok[k]: continue
            if drift(got[k], subs, True) > 1.3:   # spinning, not swaying
                dd = np.stack([unturned(got[k][f], got[0][f], groups(got[0][0], subs)) - got[0][f] for f in ki])
            else:
                dd = got[k][ki] - got[0][ki]
            if np.abs(dd).max() > .4: s['d'][k - 1] = put(dd * Q) + 1
        s['t'] = int(travels); trav += travels; moved += any(s['d'])
        part = n.split(':')[-1]
        if part in parts: s['r'] = part
        shapes.append(s)
    meta = dict(title=title, zoom=float(zoom), glow=float(glow), w=w, h=h, bg='#%06x' % bg, base=len(bi), keys=KEY_FRAMES, secs=F / fps, q=Q, parts=parts, shapes=shapes)
    blob = gzip.compress(b''.join(chunks), 9)
    with open(out + '/data.js', 'w') as f:
        f.write('window.KINSEAM=' + json.dumps(meta, separators=(',', ':')) + ';\nKINSEAM.z="' + base64.b64encode(blob).decode() + '";\n')
    print(f'{len(parts)} joints, {len(shapes)} shapes, {sum(s["n"] for s in shapes)} points; {moved} bend with the music, {trav} travel, {still} keep one outline; {len(blob) / 1e6:.1f} MB zipped')

main(*sys.argv[1:6])
