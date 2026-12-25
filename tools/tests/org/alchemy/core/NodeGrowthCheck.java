// needs module: brushLab
package org.alchemy.core;

import java.awt.geom.GeneralPath;
import java.awt.geom.PathIterator;
import java.awt.geom.Rectangle2D;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Cells, Contours, Particles and a Grow that grows: under the same music each draws what a slider brush's layer draws */
public class NodeGrowthCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    // ---------------------------------------------------------------- the music

    static void put(Object o, String name, Object v) throws Exception {
        Field f = GraphStrokeCheck.field(o, name);
        f.set(o, v);
    }

    /** the palette strip */
    static List<java.awt.Color> strip = new ArrayList<java.awt.Color>();
    /** the toolbar's Size */
    static int size = 100;
    static int kicks = 100, snares = 100, hats = 100;

    /** what every brush hears now: how loud, how much bass, how bright; and a hit of each kind, or not */
    static void sound(float level, float bass, float bright, boolean kick, boolean snare, boolean hat) throws Exception {
        AlcAudio a = AlcAudio.get();
        Object s = GraphStrokeCheck.field(a, "spectrum").get(a);
        put(a, "level", level);
        put(a, "bass", bass);
        put(s, "brightness", bright);
        kicks += kick ? 1 : 0;
        snares += snare ? 1 : 0;
        hats += hat ? 1 : 0;
        put(a, "beatCount", kicks);
        Object n = GraphStrokeCheck.field(s, "hitCount").get(s);
        java.lang.reflect.Array.setInt(n, AlcAudio.SNARE, snares);
        java.lang.reflect.Array.setInt(n, AlcAudio.HAT, hats);
    }

    /** a short tune: frame k of it */
    static void tune(int k) throws Exception {
        float swing = 0.5f + 0.5f * (float) Math.sin(k * 0.9);
        sound(0.1f + 0.3f * swing, 0.2f + 0.6f * swing, 0.3f + 0.4f * swing, k % 5 == 2, k % 10 == 7, k % 3 == 1);
    }

    static void silence() throws Exception {
        sound(0, 0, 0, false, false, false);
    }

    // ---------------------------------------------------------------- what is drawn

    /** a shape on the canvas, kept */
    static final class Shape {

        String look;
        float[] pts;
        /** where in it each piece of the path starts */
        int[] starts = new int[64];
        /** the pieces, sorted */
        List<float[]> bits;
    }

    static List<Shape> shapes(AlcCanvas c) {
        List<AlcShape> all = new ArrayList<AlcShape>(c.shapes);
        all.addAll(c.createShapes);
        List<Shape> l = new ArrayList<Shape>();
        for (AlcShape s : all) {
            GeneralPath p = s.getPath();
            if (p.getCurrentPoint() == null || s.getAlpha() == 0) {
                continue;
            }
            Shape q = new Shape();
            q.look = AlcGraph.hex(s.getColor()) + " " + s.getAlpha() + (s.getStyle() == AlcConstants.STYLE_STROKE ? " line " + Math.round(s.getLineWidth() * 100) : "");
            q.pts = new float[256];
            int n = 0, m = 0;
            float[] f = new float[6];
            for (PathIterator it = p.getPathIterator(null); !it.isDone(); it.next()) {
                int t = it.currentSegment(f), k = t == PathIterator.SEG_CLOSE ? 0 : t == PathIterator.SEG_CUBICTO ? 6 : t == PathIterator.SEG_QUADTO ? 4 : 2;
                if (n + k > q.pts.length) {
                    q.pts = java.util.Arrays.copyOf(q.pts, n * 2);
                }
                if (t == PathIterator.SEG_MOVETO) {
                    if (m == q.starts.length) {
                        q.starts = java.util.Arrays.copyOf(q.starts, m * 2);
                    }
                    q.starts[m++] = n;
                }
                System.arraycopy(f, 0, q.pts, n, k);
                n += k;
            }
            java.awt.GradientPaint paint = s.getGradientPaint();
            if (paint != null) {   // its two ends, as one more piece
                q.pts = java.util.Arrays.copyOf(q.pts, Math.max(q.pts.length, n + 4));
                q.starts = java.util.Arrays.copyOf(q.starts, Math.max(q.starts.length, m + 1));
                q.starts[m++] = n;
                q.pts[n++] = (float) paint.getPoint1().getX();
                q.pts[n++] = (float) paint.getPoint1().getY();
                q.pts[n++] = (float) paint.getPoint2().getX();
                q.pts[n++] = (float) paint.getPoint2().getY();
            }
            q.look += (paint == null ? "" : " to " + AlcGraph.hex(paint.getColor1()) + AlcGraph.hex(paint.getColor2()))
                    + (s.getGrain() == null || s.getGrain().length() == 0 ? "" : " grain " + s.getGrain().replace(' ', '_')) + (s.getShading() == 0 ? "" : " shaded " + s.getShading() + "/" + Math.round(s.getShadeDepth() * 100));
            q.pts = java.util.Arrays.copyOf(q.pts, n);
            q.starts = java.util.Arrays.copyOf(q.starts, m);
            l.add(q);
        }
        Collections.sort(l, new Comparator<Shape>() {

            public int compare(Shape a, Shape b) {
                return a.look.compareTo(b.look);
            }
        });
        // the same colour in several shapes is one, its pieces in the order they stand on the canvas
        for (int i = 0; i < l.size(); i++) {
            Shape s = l.get(i);
            final List<float[]> bits = new ArrayList<float[]>();
            int n = 0;
            for (; i < l.size() && l.get(i).look.equals(s.look); l.remove(i)) {
                Shape q = l.get(i);
                n += q.pts.length;
                for (int k = 0; k < q.starts.length; k++) {
                    bits.add(java.util.Arrays.copyOfRange(q.pts, q.starts[k], k + 1 < q.starts.length ? q.starts[k + 1] : q.pts.length));
                }
            }
            Collections.sort(bits, new Comparator<float[]>() {

                public int compare(float[] a, float[] b) {
                    int c = a.length - b.length;
                    for (int k = 0; k < a.length && c == 0; k++) {
                        c = Float.compare(a[k], b[k]);
                    }
                    return c;
                }
            });
            Shape one = new Shape();
            one.look = s.look;
            one.pts = new float[n];
            one.bits = bits;
            n = 0;
            for (float[] b : bits) {
                System.arraycopy(b, 0, one.pts, n, b.length);
                n += b.length;
            }
            l.add(i, one);
        }
        return l;
    }

    /** how two drawings differ ("": they don't, to a twentieth of a pixel and one colour level) */
    static String differ(List<Shape> a, List<Shape> b) {
        if (a.size() != b.size()) {
            return a.size() + " shapes, " + b.size() + " shapes: " + looks(a) + " / " + looks(b);
        }
        for (int i = 0; i < a.size(); i++) {
            Shape x = a.get(i), y = b.get(i);
            if (!near(x.look, y.look)) {
                return "shape " + i + " is " + x.look + ", " + y.look;
            }
            if (x.pts.length != y.pts.length) {
                return "shape " + i + " (" + x.look + ") has " + x.pts.length + " numbers, " + y.pts.length;
            }
            // each piece has its own on the other side: two that start in the same place may be sorted either way
            boolean[] taken = new boolean[y.bits.size()];
            for (int k = 0; k < x.bits.size(); k++) {
                float[] p = x.bits.get(k);
                boolean found = false;
                for (int j = 0; j < taken.length && !found; j++) {
                    int o = (k + (j % 2 == 0 ? j / 2 : taken.length - 1 - j / 2)) % taken.length;
                    if (!taken[o] && close(p, y.bits.get(o))) {
                        found = taken[o] = true;
                    }
                }
                if (!found) {
                    return "shape " + i + " (" + x.look + ") piece " + k + " of " + taken.length + " has no match: " + start(p) + " / " + (k < taken.length ? start(y.bits.get(k)) : "");
                }
            }
        }
        return "";
    }

    private static String start(float[] p) {
        return java.util.Arrays.toString(java.util.Arrays.copyOf(p, Math.min(8, p.length))) + " of " + p.length;
    }

    private static boolean close(float[] a, float[] b) {
        boolean c = a.length == b.length;
        for (int i = 0; c && i < a.length; i++) {
            c = Math.abs(a[i] - b[i]) <= 0.05f;
        }
        return c;
    }

    private static boolean near(String a, String b) {
        if (a.equals(b)) {
            return true;
        }
        String[] x = a.split(" "), y = b.split(" ");
        if (x.length != y.length || Math.abs(Integer.parseInt(x[1]) - Integer.parseInt(y[1])) > 1 || !a.substring(a.indexOf(' ', 8) < 0 ? a.length() : a.indexOf(' ', 8)).equals(b.substring(b.indexOf(' ', 8) < 0 ? b.length() : b.indexOf(' ', 8)))) {
            return false;
        }
        int p = Integer.parseInt(x[0].substring(1), 16), q = Integer.parseInt(y[0].substring(1), 16);
        for (int s = 0; s < 24; s += 8) {
            if (Math.abs((p >> s & 255) - (q >> s & 255)) > 1) {
                return false;
            }
        }
        return true;
    }

    static String looks(List<Shape> l) {
        StringBuilder b = new StringBuilder();
        for (Shape s : l) {
            b.append(s.look).append(" (").append(s.pts.length).append("), ");
        }
        return b.length() > 200 ? b.substring(0, 200) + "..." : b.toString();
    }

    /** a frame, now */
    static void moment(GraphStrokeCheck.Bench b) throws Exception {
        ListShapesCheck.unpaced(b.box.module);
        b.box.enter();
        try {
            b.animate.invoke(b.box.module);
        } finally {
            b.box.exit();
        }
    }

    /** a brush's drawing: halfway, as the pen lifts, and at moments of the tune after */
    static List<List<Shape>> draw(AlcModule lab, AlcRecipe r) throws Exception {

        silence();
        // the same moment, and the same hits before it: what sparkles goes by both
        kicks = snares = hats = 100;
        silence();
        GraphStrokeCheck.Bench.now = 5000000;
        GraphStrokeCheck.Bench b = new GraphStrokeCheck.Bench(lab, "x", GraphStrokeCheck.STILL);
        for (String f : new String[]{"growKick", "cellKick", "cellHat", "contKick", "emitKick", "emitSnare", "emitHat", "pathKick"}) {
            put(b.box.module, f, 100);
        }
        b.box.canvas.swatch = new java.util.ArrayList<java.awt.Color>(strip);
        put(b.box.module, "sizePct", size);
        put(b.box.module, "emitHatAt", 0L);
        put(b.box.module, "lastFrame", 5000000L);
        List<List<Shape>> l = new ArrayList<List<Shape>>();
        try {
            GraphStrokeCheck.field(b.box.module, "heard").set(b.box.module, new AlcGraphHeard());
            AlcRecipes.sandboxRecipe = r;
            b.frame();
            for (int k = 0; k <= 40; k++) {
                b.pen(k, 0.3f + 0.7f * k / 40);
                if (k == 0) {
                    put(b.box.module, "lastFrame", GraphStrokeCheck.Bench.now);   // the pen came down on a frame
                }
                moment(b);
                if (k == 20) {
                    l.add(shapes(b.box.canvas));
                }
            }
            b.lift();
            moment(b);
            l.add(shapes(b.box.canvas));
            for (int k = 1; k <= 25; k++) {
                tune(k);
                b.frame();
                if (k == 3 || k == 8 || k == 12 || k == 25) {
                    l.add(shapes(b.box.canvas));
                }
            }
            silence();
            b.frames(3);
            l.add(shapes(b.box.canvas));
            return l;
        } finally {
            silence();
            b.close();
        }
    }

    static AlcRecipe list(String type, String set) {
        StringBuilder b = new StringBuilder("name = List\npath.smooth = 0\npath.jitter = 0\npath.wave = 0\npath.taper = 0\nlayer = " + type + "\nL1.colour = mine\nL1.opacity = 255\n");
        for (String s : set.split("; *")) {
            b.append("L1.").append(s).append('\n');
        }
        return AlcRecipe.parse(b.toString());
    }

    static final String END = "node l layer 0 0\nwire x.%s -> l.a\nwire c.o -> l.c\nnode out brush 0 0\nwire l.o -> out.1\n";

    static AlcRecipe nodes(String type, String set) {
        StringBuilder b = new StringBuilder("nodebrush = 1\nname = Nodes\nnode pen pen 0 0\nnode x " + type + " 0 0\nset x.like = 1\nwire pen.o -> x.a\nnode c mine 0 0\n");
        for (String s : set.split("; *")) {
            b.append(s.matches("(node|wire|set) .*") ? s : "set x." + s).append('\n');
        }
        return AlcRecipe.ofGraph("Nodes", AlcGraph.read(b + String.format(END, "grow".equals(type) ? "m" : "o")));
    }

    static final String[] WHEN = {"halfway", "as the pen lifts", "3 frames on", "8 frames on", "12 frames on", "25 frames on", "when it goes quiet"};

    /** the same settings on both: the same drawing at every moment. moves: and it isn't the same all the time */
    static void both(AlcModule lab, String what, String type, String listSet, String nodeType, String nodeSet, boolean moves) throws Exception {
        AlcRecipe n = nodes(nodeType, nodeSet);
        need(n.graph.kept.isEmpty() && n.graph.problems().isEmpty(), what + " reads " + n.graph.kept + n.graph.problems());
        List<List<Shape>> a = draw(lab, list(type, listSet)), b = draw(lab, n);
        String bad = "";
        for (int i = 0; i < a.size() && bad.length() == 0; i++) {
            String d = differ(a.get(i), b.get(i));
            bad = d.length() == 0 ? "" : WHEN[i] + ": " + d;
        }
        need(bad.length() == 0, what + " draws what the slider brush draws. " + (bad.length() == 0 ? looks(a.get(3)) : bad));
        need(!moves || differ(a.get(1), a.get(3)).length() > 0, what + " moves");
    }

    static void same(AlcModule lab, String what, String type, String nodeType, String set, boolean moves) throws Exception {
        both(lab, what, type, set, nodeType, set, moves);
    }

    static void check(AlcModule lab) throws Exception {
        for (String p : AlcCells.PATTERNS) {
            same(lab, "cells " + p, "cells", "cells", "pattern = " + p + "; angle = 20; burst = 60; flip = 50; sparkle = 60", true);
        }
        both(lab, "a mesh that wobbles", "cells", "cellstyle = mesh; wobble = 60; swell = 50; width = 3", "cells", "style = mesh; wobble = 60; swell = 50; width = 3", true);
        both(lab, "strings", "cells", "cellstyle = strings; wobble = 80; vary = 0; focus = 40", "cells", "style = strings; wobble = 80; vary = 0; focus = 40", true);
        for (String f : AlcContours.FIELDS) {
            both(lab, "contours " + f, "contours", "field = " + f + "; push = 60; roll = 40; swell = 50; index = 4; rough = 20", "contours",
                    "field = " + f + "; push = 60; roll = 40; swell = 50; index = 4; rough = 20", true);
        }
        same(lab, "contours, moire", "contours", "contours", "field = rings; moire = 60; sway = 50; snap = 70; drift = 30", true);
        for (String on : AlcEmit.TRIGGERS) {
            both(lab, "particles on " + on, "emit", "emiton = " + on + "; twinkle = " + ("drawing".equals(on) ? 0 : 70) + "; settle = 50; swirl = 40; gravity = 30", "particles",
                    "rate = 20; on = " + on + "; twinkle = " + ("drawing".equals(on) ? 0 : 70) + "; settle = 50; swirl = 40; gravity = 30; by = age", true);
        }
        for (String p : AlcEmit.PARTICLES) {
            both(lab, "particles, " + p, "emit", "emiton = beat; particle = " + p + "; shape = spark; fade = 0; stretch = 3; spin = 90; growth = 100", "particles",
                    "on = beat; particle = " + p + "; shape = spark; fade = 0; stretch = 3; spin = 90; growth = 100", true);
        }
        for (String f : AlcGrow.FORMS) {
            same(lab, "grow " + f, "grow", "grow", "form = " + f + "; speed = 80; spurts = 60; still = 30; glow = 80; fine = 60", true);
        }
        same(lab, "grow, all at once", "grow", "grow", "speed = 0; seeds = 3", false);
    }

    static AlcGraphRun run(AlcGraph g) {
        return new AlcGraphRun(g, GraphRunCheck.ink(40, 5), new AlcRecipe().pinsNow());
    }

    /** what a slider brush can't do: any path, several of them, any colour; and what must not go wrong */
    static void more(AlcModule lab) throws Exception {
        // numbers that make no sense, from a file and down a wire
        for (String t : new String[]{"cells", "contours", "particles", "grow"}) {
            StringBuilder b = new StringBuilder("nodebrush = 1\nnode pen pen 0 0\nnode x " + t + " 0 0\nwire pen.o -> x.a\nnode m number 0 0\nset m.value = 1e30\nnode l layer 0 0\n");
            for (AlcNodes.Setting s : AlcNodes.get(t).settings) {
                b.append("set x.").append(s.key).append(" = ").append(s.choices != null ? "lava" : "NaN").append('\n');
            }
            AlcGraph g = AlcGraph.read(b + "wire x." + ("grow".equals(t) ? "m" : "o") + " -> l.a\nnode out brush 0 0\nwire l.o -> out.1\n");
            boolean ok = true;
            for (AlcNodes.Setting s : AlcNodes.get(t).settings) {
                ok &= s.choices != null ? AlcRecipe.indexOf(s.choices, g.choice(g.node("x"), s.key)) >= 0 : g.num(g.node("x"), s.key) >= s.min && g.num(g.node("x"), s.key) <= s.max;
            }
            need(ok, t + ": numbers that make no sense are held to the limits");
            AlcRecipe r = AlcRecipe.ofGraph("wild", g);
            List<List<Shape>> d = draw(lab, r);
            need(d.size() == WHEN.length && !d.get(3).isEmpty(), t + " still draws (" + looks(d.get(3)) + ")");
        }
        // several paths, a gradient along, and nothing at all coming in
        String many = "node g grow 0 0; set g.seeds = 3; set g.branches = 0; wire pen.o -> g.a; wire g.o -> x.a; size = 14; band = 24; burst = 60";
        AlcRecipe r = nodes("cells", many);
        AlcGraph g = AlcGraph.read(r.graph.write("many").replace("node c mine 0 0", "node c gradient 0 0").replace("set x.like = 1\n", ""));
        List<List<Shape>> d = draw(lab, AlcRecipe.ofGraph("many", g));
        need(g.into("x", "a").from.equals("g") && d.get(1).size() > 4 && differ(d.get(1), d.get(3)).length() > 0, "cells along every branch, in a gradient, bursting: " + looks(d.get(1)));
        AlcGraph none = AlcGraph.read(nodes("particles", "speed = 100").graph.write("none").replace("wire pen.o -> x.a\n", ""));
        need(draw(lab, AlcRecipe.ofGraph("none", none)).get(3).isEmpty(), "Particles with nothing plugged in draw nothing");
        // two of the same node don't do the same
        String two = nodes("particles", "on = drawing").graph.write("two").replace("set x.like = 1\n", "");
        AlcGraph h = AlcGraph.read(two + "node y particles 0 0\nset y.on = drawing\nwire pen.o -> y.a\nnode k layer 0 0\nwire y.o -> k.a\nwire k.o -> out.2\n");
        need(h.layers().size() == 2, "two Particles nodes");
        // the same stroke again is the same
        need(differ(draw(lab, AlcRecipe.ofGraph("two", h)).get(4), draw(lab, AlcRecipe.ofGraph("two", h)).get(4)).length() == 0, "drawn again just the same");
        // it rests when there is nothing to do, and Hush's Hold waits
        need(!run(nodes("cells", "size = 30").graph).lives() && run(nodes("cells", "burst = 30").graph).lives() && !run(nodes("grow", "seeds = 3").graph).lives() && run(nodes("grow", "speed = 100").graph).lives()
                && !run(nodes("contours", "moire = 50").graph).lives() && run(nodes("contours", "moire = 50; drift = 10").graph).lives(), "only what can move by itself is kept moving");
        // the branches of a Grow that grows get longer, and tips with them
        AlcGraph tips = AlcGraph.read(nodes("grow", "speed = 100; still = 100").graph.write("tips").replace("wire x.m -> l.a", "node dot dots 0 0\nset dot.size = 6\nwire x.t -> dot.a\nwire dot.o -> l.a"));
        d = draw(lab, AlcRecipe.ofGraph("tips", tips));
        need(!d.get(1).isEmpty() && differ(d.get(1), d.get(3)).length() > 0, "Tips ride on the ends as it grows: " + looks(d.get(1)) + " > " + looks(d.get(3)));
        // what the Lab shows of them, to look at
        if (System.getProperty("pictures") != null) {
            String[][] show = {{"cells", "burst = 60"}, {"cells", "pattern = hexagons; style = mesh"}, {"cells", "style = strings; wobble = 80"}, {"contours", "field = follow; index = 4"}, {"contours", "field = rings; moire = 60"},
                {"particles", "speed = 300"}, {"grow", "speed = 100; still = 100; glow = 100"}};
            java.awt.image.BufferedImage all = new java.awt.image.BufferedImage(1280, 1600, java.awt.image.BufferedImage.TYPE_INT_RGB);
            java.awt.Graphics2D p = all.createGraphics();
            p.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            for (int i = 0; i < show.length; i++) {
                AlcGraphRun q = run(nodes(show[i][0], show[i][1]).graph);
                AlcGraphParts.Music m = new GraphRunCheck.Fake().set("Level", 0.4f).set("Bass", 0.6f).set("Note", 0.7f);
                for (int k = 0; k < 14; k++) {
                    ((GraphRunCheck.Fake) m).hits.put("Kick random", (long) (k / 12));
                    q.advance(50, m, k * 50, 100);
                    q.layout(k * 50);
                }
                java.awt.Graphics2D s = (java.awt.Graphics2D) p.create(i % 2 * 640, i / 2 * 400, 640, 400);
                s.scale(1.5, 1.5);
                s.setColor(java.awt.Color.WHITE);
                for (AlcGraphRun.Piece o : q.shown()) {
                    o.paint(s);
                }
            }
            javax.imageio.ImageIO.write(all, "png", new java.io.File(System.getProperty("pictures"), "growth.png"));
        }
        // the sections
        need(AlcNodes.summary(nodes("cells", "burst = 30; sparkle = 5").graph, nodes("cells", "burst = 30; sparkle = 5").graph.node("x"), "music").equals("Burst, Sparkle"), "a folded section says what is on");
        // .47 keeps what it doesn't know; this reads it back
        String w = nodes("cells", "burst = 30").graph.write("x");
        need(w.contains("set x.like = 1\n") && AlcGraph.read(w).write("x").equals(w), "written and read again the same");
    }

    public static void main(String[] args) throws Exception {
        final AlcModule lab = ListShapesCheck.lab();
        javax.swing.SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                AlcRecipes.sandboxSeed = 42L;
                try {
                    more(lab);
                    check(lab);
                } catch (Exception ex) {
                    ex.printStackTrace();
                    fails++;
                }
            }
        });
        System.out.println(fails == 0 ? "OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
