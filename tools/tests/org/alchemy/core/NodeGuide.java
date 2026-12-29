package org.alchemy.core;

import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import javax.swing.SwingUtilities;

/**
 * The node by node part of docs/NODES.md, written from the program's own list of nodes, and a picture of each at work:
 * the node as the Brush Lab draws it, what plugs into it, and what the small brush in examples.txt makes of one stroke.
 * NodeGuide words [pictures]: the words, and the pictures too. NodeGuideCheck fails when
 * the words are out of date. Run by tools/manual/node-guide.sh.
 */
public final class NodeGuide {

    static final String MARK = "<!-- From here on this page is written by tools/manual/node-guide.sh. Change tools/manual/nodes/examples.txt, not this. -->";
    static final File PAGE = new File("docs/NODES.md"), PICTURES = new File("docs/manual/nodes"), EXAMPLES = new File("tools/manual/nodes/examples.txt");
    static final Color CANVAS = new Color(0x16181c);

    static final class Example {

        String tip = "", stroke = "wave", at = "quiet";
        final List<List<String>> chains = new ArrayList<List<String>>();
        final Map<String, String> sets = new LinkedHashMap<String, String>();
        final Map<String, String> drawings = new HashMap<String, String>();
    }

    static final Map<String, String> SAYS = new HashMap<String, String>();

    static Map<String, Example> examples() throws Exception {
        Map<String, Example> all = new LinkedHashMap<String, Example>();
        Example x = null;
        for (String s : Files.readAllLines(EXAMPLES.toPath(), StandardCharsets.US_ASCII)) {
            s = s.trim();
            if (s.length() == 0 || s.startsWith("#")) {
                continue;
            } else if (s.startsWith("% ")) {
                SAYS.put(s.substring(2, s.indexOf(' ', 2)), s.substring(s.indexOf(' ', 2) + 1));
            } else if (s.startsWith("@ ")) {
                all.put(s.substring(2), x = new Example());
            } else if (x.tip.length() == 0) {
                x.tip = s;
            } else if (s.startsWith("set ")) {
                x.sets.put(s.substring(4, s.indexOf('=')).trim(), s.substring(s.indexOf('=') + 1).trim());
            } else if (s.startsWith("stroke = ")) {
                x.stroke = s.substring(9);
            } else if (s.startsWith("at = ")) {
                x.at = s.substring(5);
            } else if (s.startsWith("drawing ")) {
                x.drawings.put(s.substring(8, s.indexOf('=')).trim(), s.substring(s.indexOf('=') + 1).trim());
            } else {
                List<String> l = new ArrayList<String>();
                for (String p : s.split(">")) {
                    l.add(p.trim());
                }
                x.chains.add(l);
            }
        }
        return all;
    }

    private static String node(String s) {
        return s.contains(".") ? s.substring(0, s.indexOf('.')) : s;
    }

    /** "layer2" is a second Layer; a source's name can end in a number itself */
    private static String type(String id) {
        return AlcNodes.get(id) != null ? id : id.replaceFirst("[0-9]+$", "");
    }

    /** The example as a brush, its nodes in columns */
    static AlcGraph graph(String name, Example x) throws Exception {
        Map<String, Integer> col = new LinkedHashMap<String, Integer>();
        StringBuilder wires = new StringBuilder();
        int layer = 0;
        List<String[]> joins = new ArrayList<String[]>();
        for (List<String> c : x.chains) {
            for (int i = 0; i < c.size(); i++) {
                String s = c.get(i), n = node(s);
                if (!col.containsKey(n)) {
                    col.put(n, 0);
                }
                if (i > 0) {
                    String from = c.get(i - 1), out = i == 1 && from.contains(".") ? from.substring(from.indexOf('.') + 1) : "o";
                    String port = s.contains(".") ? s.substring(s.indexOf('.') + 1) : "brush".equals(n) ? "" + ++layer : "a";
                    wires.append("wire ").append(node(from)).append('.').append(out).append(" -> ").append(n).append('.').append(port).append('\n');
                    joins.add(new String[]{node(from), n});
                }
            }
        }
        for (int k = 0; k < col.size(); k++) {
            for (String[] j : joins) {
                col.put(j[1], Math.max(col.get(j[1]), col.get(j[0]) + 1));
            }
        }
        // what only feeds one place sits just before it
        for (int k = 0; k < col.size(); k++) {
            for (String n : col.keySet()) {
                int least = 99;
                for (String[] j : joins) {
                    least = j[0].equals(n) ? Math.min(least, col.get(j[1])) : least;
                }
                if (least < 99) {
                    col.put(n, least - 1);
                }
            }
        }
        StringBuilder b = new StringBuilder("nodebrush = 1\n");
        for (Map.Entry<String, Integer> n : col.entrySet()) {
            b.append("node ").append(n.getKey()).append(' ').append(type(n.getKey())).append(' ').append(n.getValue() * 260).append(" 0\n");
        }
        for (Map.Entry<String, String> s : x.sets.entrySet()) {
            b.append("set ").append(s.getKey()).append(" = ").append(s.getValue()).append('\n');
        }
        AlcGraph g = AlcGraph.read(b.append(wires).toString());
        for (Map.Entry<String, String> d : x.drawings.entrySet()) {
            for (AlcGraph.Node n : AlcGraph.read(AlcGraphBrushes.BUILT_IN.get(d.getValue())).nodes) {
                if (n.drawing != null) {
                    g.node(d.getKey()).drawing = n.drawing;
                }
            }
        }
        String wrong = g.kept + " " + g.problems();
        for (AlcGraph.Node n : g.nodes) {
            wrong += n.unknown ? " no node " + n.type : "";
        }
        for (AlcGraph.Wire w : g.wires) {
            wrong += w.broken != null ? " wire " + w.from + "-" + w.to + ": " + w.broken : "";
        }
        for (Map.Entry<String, String> s : x.sets.entrySet()) {
            String k = s.getKey().substring(s.getKey().indexOf('.') + 1);
            AlcGraph.Node n = g.node(node(s.getKey()));
            AlcNodes.Setting t = n == null || n.unknown ? null : AlcNodes.get(n.type).setting(k);
            wrong += k.equals("pin") || k.equals("name") ? "" : t == null ? " no setting " + s.getKey() : t.choices != null && AlcRecipe.indexOf(t.choices, s.getValue()) < 0 ? " no choice " + s
                    : t.choices == null && t.colour == null && t.clamp(Float.parseFloat(s.getValue())) != Float.parseFloat(s.getValue()) ? " out of range " + s : "";
        }
        if (!wrong.equals("[] []")) {
            throw new IllegalStateException(name + ": " + wrong);
        }
        return g;
    }

    // ---------------------------------------------------------------- the pictures

    /** Music as the pictures need it: a kick every beat at 120, and the rest swinging along */
    static final class Song implements AlcGraphParts.Music {

        double ms;

        public float now(String s) {
            double beat = ms % 500 / 500, bar = ms % 2000 / 2000;
            if (s.startsWith("Kick") || s.startsWith("Beat") || s.startsWith("Snare")) {
                return (float) Math.exp(-beat * 6);
            } else if (s.startsWith("Wave")) {
                return (float) (0.5 - 0.5 * Math.cos(bar * 2 * Math.PI));
            }
            return 0.55f + 0.35f * (float) Math.sin(ms / 170);
        }

        public long hits(String s) {
            return (long) (ms / 500);
        }

        public float[] wave() {
            float[] w = new float[256];
            for (int i = 0; i < w.length; i++) {
                w[i] = (float) (0.6 * Math.sin(i / 5.0) + 0.4 * Math.sin(i / 2.1));
            }
            return w;
        }

        public float[] bands() {
            float[] w = new float[32];
            for (int i = 0; i < w.length; i++) {
                w[i] = (float) Math.max(0.08, (1 - i / 40.0) * (0.55 + 0.45 * Math.sin(i * 1.9)));
            }
            return w;
        }

        public float level() {
            return now("Level");
        }

        public float bass() {
            return now("Bass");
        }

        public float note() {
            return 0.5f;
        }

        public float tempo() {
            return 120;
        }
    }

    static AlcGraphParts.Ink ink(String stroke) {
        int n = 220;
        AlcGraphParts.Ink k = new AlcGraphParts.Ink();
        k.seed = 11;
        k.c1 = new Color(0x8fc3c9);
        k.c2 = new Color(0xddb65c);
        k.strip.add(new Color(0xe0563f));
        k.strip.add(new Color(0xf7c65c));
        k.strip.add(new Color(0x6fb894));
        k.cx = 320;
        k.cy = 200;
        k.xs = new float[n];
        k.ys = new float[n];
        k.ps = new float[n];
        k.sp = new float[n];
        k.tilt = new float[n];
        k.ts = new float[n];
        k.raw = new float[n];
        k.hit = new float[n];
        k.lean = new float[n];
        double t0 = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (n - 1.0), a = t * 2 * Math.PI, x = 80 + 480 * t, y = 200 - 90 * Math.sin(a);
            if ("loop".equals(stroke)) {
                double r = 125 + 26 * Math.sin(3 * a);
                x = 320 + 1.35 * r * Math.cos(a);
                y = 200 + r * Math.sin(a);
            } else if ("petal".equals(stroke)) {
                x = 345 + 150 * t;
                y = 200 - 75 * Math.sin(t * Math.PI);
            } else if ("short".equals(stroke)) {
                x = 180 + 280 * t;
                y = 200 - 30 * Math.sin(a);
            } else if ("fast".equals(stroke)) {
                x = 60 + 330 * t;
                y = 250 - 100 * Math.sin(t * Math.PI);
            } else if ("shaky".equals(stroke)) {
                y += 7 * Math.sin(i * 0.9) + 5 * Math.sin(i * 2.3);
            }
            k.xs[i] = (float) x;
            k.ys[i] = (float) y;
            // pressed lightly, hard in the middle, lightly again
            double p = 0.12 + 0.88 * Math.pow(Math.sin(t * Math.PI), 1.6);
            k.raw[i] = (float) p;
            k.ps[i] = (float) (p * p);
            k.sp[i] = "fast".equals(stroke) ? (float) (0.4 + 0.6 * Math.sin(t * Math.PI)) : "slow".equals(stroke) ? 0.06f : 0.45f;
            k.tilt[i] = 0.5f;
            k.lean[i] = "lean".equals(stroke) ? (float) (a - Math.PI) : (float) (Math.PI / 4);
            k.hit[i] = i == 0 ? 0.4f : i == 90 ? 1 : i == 160 ? 0.7f : 0;
            // slow: it waits in two places
            t0 += "slow".equals(stroke) ? i == 70 ? 1100 : i == 150 ? 700 : 9 : 6;
            k.ts[i] = (float) t0;
        }
        k.n = n;
        return k;
    }

    static BufferedImage picture(String id, AlcGraph g, Example x) {
        AlcGraph.Node focus = null;
        String brush = null;
        for (AlcGraph.Node n : g.nodes) {
            focus = focus == null && n.type.equals(id) ? n : focus;
            brush = n.type.equals(AlcNodes.BRUSH) ? n.id : brush;
        }
        focus.preview = !AlcNodes.BRUSH.equals(id);
        AlcGraphEdit e = new AlcGraphEdit(g, new Runnable() {

            public void run() {
            }
        });
        e.pins(new AlcGraphPins());
        AlcNodeCanvas c = new AlcNodeCanvas(e);
        for (Component b : c.getComponents()) {
            c.remove(b);
        }
        // it and what plugs into it, each column stacked; the rest well below
        Set<String> show = new LinkedHashSet<String>();
        show.add(focus.id);
        for (AlcGraph.Wire w : g.wires) {
            if (w.to.equals(focus.id)) {
                show.add(w.from);
            }
        }
        Map<Float, Double> next = new TreeMap<Float, Double>();
        for (AlcNodeBox b : c.boxes()) {
            if (show.contains(b.n.id)) {
                Double y = next.get(b.n.x);
                b.n.y = (float) ((y == null ? 0 : y) + (b.n.preview ? AlcNodeBox.above(b.w) : 0));
                next.put(b.n.x, b.n.y + b.h + 22.0);
            }
        }
        for (AlcNodeBox b : c.boxes()) {
            b.n.y = show.contains(b.n.id) ? b.n.y : 1100;
        }
        c = new AlcNodeCanvas(e);
        c.setSize(3000, 3000);
        c.fit();
        if (c.zoom() < 1.09) {
            throw new IllegalStateException(id + ": zoom " + c.zoom());
        }
        // the stroke at work
        Song m = new Song();
        AlcGraphParts.Ink k = ink(x.stroke);
        AlcGraph.Node pen = null;
        for (AlcGraph.Node n : g.nodes) {
            pen = n.type.equals(AlcNodes.PEN) ? n : pen;
        }
        if (!"draw".equals(g.choice(pen, "fill"))) {
            k.region = AlcAreaFill.loop(k.xs, k.ys, k.n, AlcGraphNodes.LEAST);
        }
        Set<String> also = new LinkedHashSet<String>(show);
        for (String s : AlcGraphRun.drawnSources(g)) {
            float[] v = new float[k.xs.length];
            java.util.Random r = new java.util.Random(5);
            for (int i = 0; i < v.length; i++) {
                v[i] = r.nextFloat();
            }
            k.drawn.put(s, v);
        }
        AlcGraphRun run = new AlcGraphRun(g, k, new AlcGraphPins(), also);
        c.live(run);
        List<BufferedImage> made = new ArrayList<BufferedImage>();
        Rectangle2D view = new Rectangle2D.Double(0, 0, 640, 400);
        BufferedImage left = null;
        AlcNodePreview all = new AlcNodePreview(brush);
        long at = 1000;
        for (int f = 0; f < 400; f++) {
            m.ms = f * 16;
            at += 16;
            run.advance(16, m, at, 100);
            run.layout(at);
            c.live(run);
            double beat = m.ms % 500;
            c.previews(run, view, CANVAS, at);
            if (f < 300) {
                continue;
            }
            if (made.isEmpty() ? beat > 380 && beat < 400 : beat >= 40 && beat < 60) {
                made.add(all.draw(run, view, CANVAS, 640, 400));
                if (!"both".equals(x.at) || made.size() == 2) {
                    left = crop(c, show);
                    break;
                }
            }
        }
        // side by side
        int gap = 24, w = left.getWidth() + gap + 640, h = left.getHeight(), high = made.size() * 400 + (made.size() - 1) * gap;
        BufferedImage im = new BufferedImage(w, Math.max(h, high), BufferedImage.TYPE_INT_RGB);
        Graphics2D g2 = im.createGraphics();
        g2.setColor(Color.WHITE);
        g2.fillRect(0, 0, w, im.getHeight());
        g2.setColor(AlcNodeSkin.WELL);
        g2.fillRect(0, 0, left.getWidth(), im.getHeight());
        g2.drawImage(left, 0, (im.getHeight() - h) / 2, null);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        int y = (im.getHeight() - high) / 2;
        for (int i = 0; i < made.size(); i++) {
            g2.drawImage(made.get(i), left.getWidth() + gap, y, null);
            if (made.size() == 2) {
                g2.setColor(new Color(0xb8bcc4));
                g2.setFont(AlcNodeSkin.TEXT.deriveFont(24f));
                g2.drawString(i == 0 ? "between kicks" : "on the kick", left.getWidth() + gap + 18, y + 36);
            }
            y += 400 + gap;
        }
        g2.dispose();
        return im;
    }

    private static BufferedImage crop(AlcNodeCanvas c, Collection<String> ids) {
        Rectangle r = null;
        for (String id : ids) {
            AlcNodeBox b = c.box(id);
            java.awt.Point p = c.screen(b.n.x, b.top()), q = c.screen(b.n.x + b.w, b.y + b.h);
            Rectangle one = new Rectangle(p.x, p.y, q.x - p.x, q.y - p.y);
            r = r == null ? one : r.union(one);
        }
        r.grow(16, 14);
        double k = 1.7;
        BufferedImage im = new BufferedImage((int) (r.width * k), (int) (r.height * k), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = im.createGraphics();
        g.scale(k, k);
        g.translate(-r.x, -r.y);
        g.setClip(r);
        c.paint(g);
        g.dispose();
        return im;
    }

    // ---------------------------------------------------------------- the words

    /** "Pen path > Ribbon > Layer > Brush", and what plugs in from the side */
    private static String wiring(AlcGraph g, Example x) {
        StringBuilder b = new StringBuilder();
        for (List<String> c : x.chains) {
            b.append(b.length() == 0 ? "" : "; ");
            for (int i = 0; i < c.size(); i++) {
                String s = c.get(i), id = node(s), port = s.contains(".") ? s.substring(s.indexOf('.') + 1) : null;
                AlcNodes.Type t = AlcNodes.get(g.node(id).type);
                b.append(i == 0 ? "" : " \u2192 ").append(t.name);
                if (port != null) {
                    boolean out = i == 0;
                    String l = t.socket(port, out) != null ? t.socket(port, out).label : t.setting(port).label;
                    b.append(" (").append(l).append(")");
                }
            }
        }
        return b.toString();
    }

    private static String sockets(List<AlcNodes.Socket> l) {
        StringBuilder b = new StringBuilder();
        for (AlcNodes.Socket s : l) {
            String is = s.label.toLowerCase().equals(s.kind.word) ? "" : " (" + s.kind.one() + ")";
            b.append(b.length() == 0 ? "" : ", ").append("**").append(s.label).append("**").append(is);
        }
        return b.toString();
    }

    private static boolean takes(AlcNodes.Type t) {
        for (AlcNodes.Setting s : t.settings) {
            if (!s.fixed) {
                return true;
            }
        }
        return false;
    }

    private static String number(float v) {
        return v == Math.rint(v) ? "" + (int) v : ("" + v).replaceFirst("0+$", "");
    }

    private static String cell(String s) {
        return s.replace("|", "\\|").replace("*", "\\*").replace("\n", " ");
    }

    private static void settings(StringBuilder b, AlcNodes.Type t) {
        if (t.settings.isEmpty()) {
            return;
        }
        AlcGraph g = AlcGraph.read("nodebrush = 1\nnode n " + t.id + " 0 0\n" + (AlcNodes.BRUSH.equals(t.id) ? "" : "node out brush 0 0\n"));
        String section = null;
        b.append("| Setting | From, to | Starts at | Wire | What it does |\n|---|---|---|---|---|\n");
        for (AlcNodes.Setting s : t.settings) {
            if (s.section != null && !s.section.equals(section)) {
                section = s.section;
                b.append("| ***").append(AlcNodes.sectionName(section)).append("*** | | | | *").append(cell(AlcNodes.sectionTip(section))).append("* |\n");
            }
            String range, first;
            if (s.colour != null) {
                range = "a colour";
                first = "";
            } else if (s.choices != null) {
                range = String.join(", ", s.choices);
                first = s.choices[s.first];
            } else {
                range = number(s.min) + " to " + number(s.max);
                first = number(s.def);
            }
            b.append("| ").append(s.label).append(AlcNodes.shown(g, g.node("n"), s) ? "" : " \u00b0").append(" | ").append(range).append(" | ").append(first).append(" | ")
                    .append(s.fixed ? "by hand" : s.colour != null ? "colour" : s.whole ? "one value" : "all along").append(" | ").append(cell(SAYS.containsKey(t.id + "." + s.key) ? SAYS.get(t.id + "." + s.key) : s.tip)).append(" |\n");
        }
        b.append('\n');
    }

    /** Every node, as docs/NODES.md has it */
    static String words() throws Exception {
        Map<String, Example> ex = examples();
        StringBuilder b = new StringBuilder(MARK).append("\n\n");
        b.append("## What plugs into what\n\nEvery node, by what comes out of it and what goes into it.\n\n"
                + "| | Comes out of | Goes into |\n|---|---|---|\n");
        for (AlcNodes.Kind k : AlcNodes.Kind.values()) {
            List<String> from = new ArrayList<String>(), to = new ArrayList<String>();
            for (AlcNodes.Type t : AlcNodes.all()) {
                boolean out = false, in = false;
                for (AlcNodes.Socket s : t.out) {
                    out |= s.kind == k;
                }
                for (AlcNodes.Socket s : t.in) {
                    in |= s.kind == k;
                }
                if (out && AlcNodes.source(t.id) == null) {
                    from.add(t.name);
                }
                if (in) {
                    to.add(t.name);
                }
            }
            if (k == AlcNodes.Kind.SIGNAL) {
                from.add(0, "every node under Pen, Music, Waves on the tempo, Song sections, and Time and chance");
                to.add("the Layer's **Colour**");
                to.add("and **any setting** that takes a wire");
            } else if (k == AlcNodes.Kind.COLOUR) {
                to.add("and **any swatch**");
            } else if (k == AlcNodes.Kind.LAYER) {
                to.add("Brush, and nothing else");
            }
            b.append("| **").append(Character.toUpperCase(k.word.charAt(0))).append(k.word.substring(1)).append("** | ").append(String.join(", ", from)).append(" | ").append(String.join(", ", to)).append(" |\n");
        }
        b.append('\n');
        String[] about = {"Numbers that change, from the pen or the music. Plug one into a setting and it turns that setting up and down.",
            "The line you draw, and the nodes that bend it, cut it, copy it and grow from it.", "Places along a path, or inside it. Nothing shows until you put a mark on them.",
            "What is really drawn: bands, lines, dots, stamps and fills.", "What marks are painted with. They go into a Layer's **Colour**, or into any swatch.", "The last two steps of every brush."};
        for (int i = 0; i < AlcNodes.GROUPS.length; i++) {
            String group = AlcNodes.GROUPS[i];
            b.append("## ").append(group).append("\n\n").append(about[i]).append("\n\n");
            Map<String, List<AlcNodes.Type>> subs = new LinkedHashMap<String, List<AlcNodes.Type>>();
            for (AlcNodes.Type t : AlcNodes.all()) {
                if (t.group.equals(group)) {
                    if (!subs.containsKey(t.sub)) {
                        subs.put(t.sub, new ArrayList<AlcNodes.Type>());
                    }
                    subs.get(t.sub).add(t);
                }
            }
            for (Map.Entry<String, List<AlcNodes.Type>> en : subs.entrySet()) {
                b.append("### ").append(group).append(": ").append(en.getKey()).append("\n\n");
                boolean any = false;
                for (AlcNodes.Type t : en.getValue()) {
                    if (AlcNodes.source(t.id) != null) {
                        b.append(any ? "" : "| Node | What it gives |\n|---|---|\n").append("| **").append(t.name).append("** | ").append(cell(SAYS.containsKey(t.id) ? SAYS.get(t.id) : t.tip)).append(" |\n");
                        any = true;
                    }
                }
                if (any) {
                    b.append("\nThese have no inputs. **Value** comes out, from 0 to 1");
                    b.append("Pen".equals(en.getKey()) ? ", and belongs to the place on the line where the pen did it.\n\n"
                            : ". **When** is *live* (it goes on moving after the pen lifts) or *drawn* (each part of the line keeps the value it had when you drew it).\n\n");
                }
                for (AlcNodes.Type t : en.getValue()) {
                    Example x = ex.get(t.id);
                    boolean source = AlcNodes.source(t.id) != null;
                    if (x == null) {
                        if (source) {
                            continue;
                        }
                        throw new IllegalStateException("no example for " + t.id + " in " + EXAMPLES);
                    }
                    AlcGraph g = graph(t.id, x);
                    if (source) {
                        b.append("**").append(t.name).append(" at work.** ").append(x.tip).append("\n\n![").append(t.name).append(" at work](manual/nodes/").append(t.id).append(".png)\n\n");
                        b.append("*Wiring:* ").append(wiring(g, x)).append("\n\n");
                        continue;
                    }
                    b.append("#### ").append(t.name).append("\n\n").append(cell(t.tip)).append(t.tip.endsWith(".") ? "" : ".").append("\n\n");
                    b.append("![").append(t.name).append(" at work](manual/nodes/").append(t.id).append(".png)\n\n");
                    String in = sockets(t.in);
                    b.append("- **Goes in:** ").append(AlcNodes.BRUSH.equals(t.id) ? "**1**, **2**, **3** and so on, one for each Layer" : in.length() == 0 ? "nothing" + (takes(t) ? ", but its settings take wires" : "") : in).append('\n');
                    b.append("- **Comes out:** ").append(t.out.isEmpty() ? "nothing: this is the end" : sockets(t.out)).append('\n');
                    b.append("- **In the picture:** ").append(wiring(g, x)).append('\n');
                    b.append("- **Try:** ").append(x.tip).append("\n\n");
                    settings(b, t);
                }
            }
        }
        return b.toString();
    }

    static String now() throws Exception {
        return new String(Files.readAllBytes(PAGE.toPath()), StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    /** the part written by hand */
    static String page() throws Exception {
        String s = now();
        int i = s.indexOf(MARK);
        return i < 0 ? s.trim() + "\n\n" : s.substring(0, i);
    }

    public static void main(final String[] a) throws Exception {
        final Throwable[] bad = new Throwable[1];
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                try {
                    Files.write(PAGE.toPath(), (page() + words()).getBytes(StandardCharsets.UTF_8));
                    if (a.length > 0) {
                        String only = a.length > 1 ? a[1] : null;
                        PICTURES.mkdirs();
                        for (Map.Entry<String, Example> e : examples().entrySet()) {
                            if (only == null || (" " + only + " ").contains(" " + e.getKey() + " ")) {
                                BufferedImage im = picture(e.getKey(), graph(e.getKey(), e.getValue()), e.getValue());
                                javax.imageio.ImageIO.write(im, "png", new File(PICTURES, e.getKey() + ".png"));
                                System.out.println(e.getKey() + " " + im.getWidth() + "x" + im.getHeight());
                            }
                        }
                    }
                } catch (Throwable t) {
                    bad[0] = t;
                }
            }
        });
        if (bad[0] != null) {
            bad[0].printStackTrace();
            System.exit(1);
        }
        System.exit(0);
    }
}
