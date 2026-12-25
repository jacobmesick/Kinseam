"""Times 40 node-brush strokes in a private copy of Kinseam: its own folder, its own settings (kept in memory)."""
import glob, json, os, shutil, statistics, subprocess, sys, time
HERE = os.path.abspath(sys.argv[1])   # a folder of its own, with this repository in 'src'
SRC, RUN, CLS, MOD = (os.path.join(HERE, d) for d in ('src', 'run', 'classes', 'modclasses'))
INST = os.path.join(os.path.expanduser('~'), 'Kinseam')   # the installed one: its Java and its card library are copied
JAVA = os.path.join(INST, 'runtime', 'bin', 'java.exe')

PREFS = '''package org.alchemy.core;
import java.util.*; import java.util.prefs.*;
public class MemPrefs implements PreferencesFactory {
  static final class N extends AbstractPreferences { final Map<String,String> v = new TreeMap<String,String>(); final Map<String,N> k = new TreeMap<String,N>();
    N(N p, String n) { super(p, n); }
    protected void putSpi(String a, String b) { v.put(a, b); } protected String getSpi(String a) { return v.get(a); } protected void removeSpi(String a) { v.remove(a); }
    protected void removeNodeSpi() { } protected String[] keysSpi() { return v.keySet().toArray(new String[0]); } protected String[] childrenNamesSpi() { return k.keySet().toArray(new String[0]); }
    protected AbstractPreferences childSpi(String n) { N c = k.get(n); if (c == null) k.put(n, c = new N(this, n)); return c; } protected void syncSpi() { } protected void flushSpi() { } }
  static final N U = new N(null, ""), S = new N(null, "");
  public Preferences userRoot() { return U; } public Preferences systemRoot() { return S; }
}'''

def build():
    os.makedirs(RUN, exist_ok=True)
    shutil.copy(os.path.join(INST, 'Kinseam.jar'), RUN)
    for d in ('lib', 'modules', 'textures', 'shapes'):
        if not os.path.isdir(os.path.join(RUN, d)):
            shutil.copytree(os.path.join(INST, d), os.path.join(RUN, d))
    for d in (CLS, MOD):
        shutil.rmtree(d, ignore_errors=True); os.makedirs(d)
    p = os.path.join(HERE, 'MemPrefs.java'); open(p, 'w').write(PREFS)
    def javac(files, out, cp):
        lst = os.path.join(HERE, 'files.txt')
        open(lst, 'w').write('\n'.join('"' + f.replace('\\', '/') + '"' for f in files))
        r = subprocess.run(['javac', '--release', '8', '-nowarn', '-encoding', 'ISO-8859-1', '-cp', cp, '-d', out, '@' + lst], capture_output=True, text=True)
        if r.returncode: print(r.stderr[-3000:]); sys.exit(1)
    jar = os.path.join(RUN, 'Kinseam.jar')
    core = [f for d in ('core', 'spout', 'mcp') for f in glob.glob(os.path.join(SRC, 'src', 'org', 'alchemy', d, '**', '*.java'), recursive=True)]
    javac(core + [p], CLS, jar)
    m = os.path.join(SRC, 'modules-2.0', 'brushLab')
    javac(glob.glob(os.path.join(m, 'src', '**', '*.java'), recursive=True), MOD, CLS + ';' + jar)
    shutil.copy(os.path.join(m, 'plugin.xml'), MOD)
    if os.path.isdir(os.path.join(m, 'data')): shutil.copytree(os.path.join(m, 'data'), os.path.join(MOD, 'data'))
    z = os.path.join(RUN, 'modules', 'org.alchemy.create.brushLab-1.0.0')
    shutil.make_archive(z, 'zip', MOD)

LIST = '''name = List Vine
layer = grow
L1.form = roots
L1.speed = 0
L1.width = 3
layer = ribbon
L2.width = 13
layer = grow
L3.form = needles
L3.speed = 0
wire = L1.width <- Kick, ease out, 0.35 .. 1.5, live
wire = L2.width <- Bass, straight, 0.5 .. 1.2, live
wire = L3.width <- Kick, ease out, 0.35 .. 1.5, live
'''

def main():
    if 'build' in sys.argv: build()
    os.environ['KINSEAM_DIR'] = RUN
    sys.path.insert(0, os.path.join(SRC, 'tools', 'tests'))
    import kmcp
    kmcp.TIMEOUT = 60
    port = os.path.join(RUN, 'mcp', 'port.txt')
    if os.path.exists(port): os.remove(port)
    log = open(os.path.join(HERE, 'run.log'), 'w')
    k = subprocess.Popen([JAVA, '--enable-native-access=ALL-UNNAMED', '-XX:+UseZGC', '-XX:SoftMaxHeapSize=768m', '-Djava.library.path=lib', '-Dkinseam.mcp=true',
        '-Dalchemy.audioDemo=true', '-Dkinseam.noPictures=true', '-Djava.util.prefs.PreferencesFactory=org.alchemy.core.MemPrefs',
        '-cp', CLS + ';Kinseam.jar', 'org.alchemy.core.Alchemy'], cwd=RUN, stdout=log, stderr=subprocess.STDOUT)
    try:
        for _ in range(60):
            try: kmcp.text('performance'); break
            except Exception: time.sleep(1)
        else:
            print('did not start'); return
        time.sleep(4)
        def perf(sec):
            json.loads(kmcp.text('performance')); time.sleep(1.5); kmcp.text('performance'); l = []
            for _ in range(int(sec * 2)):
                time.sleep(0.5); l.append(json.loads(kmcp.text('performance')))
            g = lambda q: round(statistics.median(x[q] for x in l), 2)
            return 'fps %s  clock %s  ms/frame %s  worst stall %s  scale %s  shapes %d  %s' % (g('fps'), g('clock_fps'), g('ms_per_frame'), max(x['worst_stall_ms'] for x in l), g('render_scale'), l[-1]['strokes'], l[-1]['gpu'])
        def strokes(n):
            kmcp.text('clear_canvas')
            for i in range(n):
                y, x = 0.12 + 0.76 * (i % 10) / 9.0, 0.05 + 0.23 * (i // 10)
                kmcp.text('draw_stroke', points=[[x, y], [x + 0.06, y - 0.05], [x + 0.13, y + 0.05], [x + 0.2, y]], duration_ms=60)
            time.sleep(2)
        s = json.loads(kmcp.text('kinseam_status')); print(s['canvas'], s['music'], flush=True)
        print('saved:', kmcp.text('brush_lab', action='save', text=LIST)[:80])
        kmcp.text('clear_canvas'); print('empty                  ', perf(3), flush=True)
        import re
        for n in ('Night Vine', 'Ladybugs'):   # each with every preview open, under a name of its own
            t = re.sub(r'^.*?(nodebrush = 1)', r'\1', kmcp.text('brush_lab', action='get', name=n), flags=re.S)
            t = re.sub(r'name = .*', 'name = ' + n + ' seen', t, count=1)
            print('saved:', kmcp.text('brush_lab', action='save', text=re.sub(r'(?m)^node (\S+) .*$', r'\g<0>\nset \1.preview = on', t))[:80])
        for n in ('Night Vine', 'Ladybugs'):
            kmcp.text('brush_lab', action='use', name=n)
            strokes(40); print('%-23s' % n, perf(6), flush=True)
            kmcp.text('brush_lab', action='open'); time.sleep(4)
            print('  with the Lab open    ', perf(8), flush=True)
            kmcp.text('brush_lab', action='use', name=n + ' seen'); time.sleep(4)
            print('  every preview open   ', perf(8), flush=True)
            w = json.loads(kmcp.text('brush_lab', action='where')); print('  Lab parts:', len(w.get('sockets', {})), 'sockets,', len(w.get('previews', {})), 'previews')
        import random
        rnd = random.Random(1); svg = ''
        for i in range(60):
            svg += 'svg s #%06x 255 M' % rnd.randrange(1 << 24) + 'L'.join('%d %d' % (i % 8 * 120 - 470 + rnd.randrange(110), i // 8 * 120 - 470 + rnd.randrange(110)) for _ in range(66)) + 'Z\n'
        svg = svg.replace('\\n', '\n')
        print(kmcp.text('brush_lab', action='save', text='nodebrush = 1\nname = Limit\nnode pen pen 0 0\nnode k src-kick 0 100\nnode al along 200 0\nset al.spacing = 20\nnode s mysvg 400 0\nset s.size = 60\n' + svg +
            'node l layer 600 0\nnode out brush 800 0\nwire pen.o -> al.a\nwire al.o -> s.a\nwire k.o -> s.size\nwire s.o -> l.a\nwire l.o -> out.1\n')[:70])
        kmcp.text('brush_lab', action='use', name='Limit'); kmcp.text('clear_canvas')
        kmcp.text('draw_stroke', points=[[0.05, 0.5], [0.3, 0.2], [0.6, 0.8], [0.95, 0.5]], duration_ms=400); time.sleep(2)
        print('one stroke at the limit ', perf(5), flush=True)
        print(kmcp.text('brush_lab', action='list')[:0] + 'done')
    finally:
        k.terminate(); k.wait(20); log.close()
        t = open(os.path.join(HERE, 'run.log'), errors='replace').read()
        print('errors in the log:', t.count('Exception'))
        for l in t.splitlines():
            if 'Exception' in l: print('  ' + l[:200]); break
main()
