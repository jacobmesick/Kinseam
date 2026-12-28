// needs module: brushLab
package org.alchemy.core;

import java.awt.event.MouseEvent;
import java.awt.geom.GeneralPath;
import java.awt.geom.PathIterator;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Node brushes keep up: the same picture (branches and two ribbons) as a list brush and as nodes, 40
 * strokes, one thread, a kick that never holds still. Each pair of batches is timed back to back and
 * the middle ratio counts, so another program running beside it doesn't decide.
 */
public class GraphSpeedCheck {

    static final int STROKES = 40;
    static final double LIMIT = 1.3;
    static final long WARM_MS = Long.getLong("warm", 2000), RUN_MS = Long.getLong("run", 3500);
    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static Field field(Class<?> c, String name) throws Exception {
        Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    static int points(GeneralPath p) {
        int k = 0;
        for (PathIterator it = p.getPathIterator(null); !it.isDone(); it.next()) {
            k++;
        }
        return k;
    }

    static final String LIST = "name = Race\nlayer = grow\nL1.form = roots\nL1.speed = 0\nL1.colour = mine\nlayer = ribbon\nL2.width = 30\nL2.colour = mine\nlayer = ribbon\nL3.width = 12\nL3.colour = mine\n";
    static final String NODES = "nodebrush = 1\nnode k src-kick 0 0\nnode c curve 0 0\nset c.lo = 0.5\nset c.hi = 1.5\nwire k.o -> c.a\nnode pen pen 0 0\nnode g grow 0 0\nnode r1 ribbon 0 0\nset r1.width = 3\n"
            + "node r2 ribbon 0 0\nset r2.width = 30\nnode r3 ribbon 0 0\nset r3.width = 12\nnode l1 layer 0 0\nnode l2 layer 0 0\nnode l3 layer 0 0\nnode out brush 0 0\n"
            + "wire pen.o -> g.a\nwire g.o -> r1.a\nwire pen.o -> r2.a\nwire pen.o -> r3.a\nwire r1.o -> l1.a\nwire r2.o -> l2.a\nwire r3.o -> l3.a\nwire l1.o -> out.1\nwire l2.o -> out.2\nwire l3.o -> out.3\n";

    /** list and node nanoseconds a stroke (middle of the batches), the middle ratio, and points a stroke of each */
    static double[] race(AlcModule lab, String[] listWires, String nodeWires) throws Exception {
        AlcRecipe r = AlcRecipe.parse(LIST);
        for (String t : listWires) {
            AlcRecipe.Wire w = new AlcRecipe.Wire(t, "Kick");
            w.from = 0.5f;
            w.to = 1.5f;
            w.live = true;
            w.decay = 0;
            r.wires.add(w);
        }
        AlcGraph g = AlcGraph.read(NODES + nodeWires);
        AlcPreviewSandbox box = AlcPreviewSandbox.create(lab, 1280, 800);
        try {
            AlcRecipes.sandboxRecipe = r;
            long now = 1000000;
            for (int k = 0; k < STROKES; k++) {
                for (int i = 0; i <= 90; i++) {
                    float t = i / 90f;
                    AlcTime.setVirtual(now += 16);
                    box.pen(i == 0 ? MouseEvent.MOUSE_PRESSED : MouseEvent.MOUSE_DRAGGED, 1280 * (0.1f + 0.8f * t), 100 + 600f * k / STROKES
                            - 80 * (float) Math.sin(t * Math.PI * 2), 0.3f + 0.7f * t);
                }
                box.pen(MouseEvent.MOUSE_RELEASED, 1280 * 0.9f, 100 + 600f * k / STROKES, 1);
            }
            AlcTime.setVirtual(-1);
            Class<?> c = box.module.getClass();
            List<?> all = new ArrayList<Object>((List<?>) field(c, "live").get(box.module));
            need(all.size() == STROKES, "every stroke is live in the list brush (" + all.size() + ")");
            Class<?> sc = all.get(0).getClass();
            Method layout = c.getDeclaredMethod("layoutStroke", sc, long.class);
            layout.setAccessible(true);
            Field pending = field(sc, "pending"), env = field(sc, "env");
            GraphRunCheck.Fake music = new GraphRunCheck.Fake();
            AlcGraphRun[] runs = new AlcGraphRun[all.size()];
            long back = 1;   // 1 / 31 in 64 bits, to give both the same branches
            for (int i = 0; i < 6; i++) {
                back *= 2 - 31 * back;
            }
            for (int k = 0; k < runs.length; k++) {
                Object s = all.get(k);
                AlcGraphParts.Ink ink = new AlcGraphParts.Ink();
                ink.n = field(sc, "n").getInt(s);
                ink.xs = (float[]) field(sc, "xs").get(s);
                ink.ys = (float[]) field(sc, "ys").get(s);
                ink.ps = (float[]) field(sc, "ps").get(s);
                ink.sp = (float[]) field(sc, "sp").get(s);
                ink.tilt = (float[]) field(sc, "tilt").get(s);
                ink.ts = (float[]) field(sc, "ts").get(s);
                ink.seed = (field(sc, "seed").getLong(s) * 31 - "g".hashCode() * 1000003L) * back;
                runs[k] = new AlcGraphRun(g, ink, new AlcGraphPins());
            }
            List<Double> a = new ArrayList<Double>(), b = new ArrayList<Double>(), ratio = new ArrayList<Double>();
            long pa = 0, pb = 0;
            long t0 = System.nanoTime();
            box.enter();
            try {
                for (int f = 0; System.nanoTime() - t0 < (WARM_MS + RUN_MS * 2) * 1000000L; f++) {
                    float kick = 0.5f + 0.5f * (float) Math.sin(f * 0.7);
                    music.set("Kick", kick);
                    now += 16;
                    long[] ns = new long[2];
                    for (int turn = 0; turn < 2; turn++) {
                        long t = System.nanoTime();
                        if ((turn + f) % 2 == 0) {
                            for (Object s : all) {
                                @SuppressWarnings("unchecked")
                                Map<AlcRecipe.Wire, Float> e = (Map<AlcRecipe.Wire, Float>) env.get(s);
                                for (AlcRecipe.Wire w : ((AlcRecipe) field(sc, "recipe").get(s)).wires) {
                                    e.put(w, kick);
                                }
                                pending.set(s, new ArrayList<Object>());
                                layout.invoke(box.module, s, now);
                            }
                            ns[0] = System.nanoTime() - t;
                        } else {
                            for (AlcGraphRun x : runs) {
                                x.advance(16, music, now, 100);
                                x.layout(now);
                            }
                            ns[1] = System.nanoTime() - t;
                        }
                    }
                    if (System.nanoTime() - t0 > WARM_MS * 1000000L) {
                        a.add(ns[0] / (double) STROKES);
                        b.add(ns[1] / (double) STROKES);
                        ratio.add(ns[1] / (double) ns[0]);
                    }
                }
                for (int k = 0; k < runs.length; k++) {
                    for (Object p : (List<?>) pending.get(all.get(k))) {
                        GeneralPath q = (GeneralPath) field(p.getClass(), "g").get(p);
                        AlcInk ink = (AlcInk) field(p.getClass(), "ink").get(p);   // (the new engine: points, not an outline)
                        pa += q != null ? points(q) : ink != null ? points(ink.outline()) : 0;
                    }
                    for (AlcGraphRun.Piece p : runs[k].layout(now)) {
                        pb += points(p.path);
                    }
                }
            } finally {
                box.exit();
            }
            return new double[]{mid(a), mid(b), mid(ratio), pa / (double) STROKES, pb / (double) STROKES};
        } finally {
            AlcRecipes.sandboxRecipe = null;
            box.dispose();
            AlcTime.setVirtual(-1);
        }
    }

    /** My SVG, a drawing of 3 colours and 60 points, against Stamps: nanoseconds a point, each */
    static double[] drawings() {
        StringBuilder svg = new StringBuilder();
        for (int k = 0; k < 3; k++) {
            svg.append("svg s #").append(k).append("04080 255 M").append(k * 200 - 500).append(" -500");
            for (int i = 1; i < 19; i++) {
                svg.append('L').append(k * 200 - 500 + i * 30).append(' ').append(i % 2 * 500);
            }
            svg.append("Z\n");
        }
        AlcGraphRun[][] r = new AlcGraphRun[2][40];
        for (int k = 0; k < 40; k++) {
            r[0][k] = GraphRunCheck.run("node ki src-kick 0 0\nnode al along 0 0\nset al.spacing = 6\nnode s stamps 0 0\nnode l layer 0 0\nwire pen.o -> al.a\nwire al.o -> s.a\nwire ki.o -> s.size\n"
                    + "wire s.o -> l.a\nwire l.o -> out.1\n", GraphRunCheck.ink(90, k), new AlcGraphPins());
            r[1][k] = GraphRunCheck.run("node ki src-kick 0 0\nnode al along 0 0\nset al.spacing = 33\nnode s mysvg 0 0\nnode l layer 0 0\n" + svg + "wire pen.o -> al.a\nwire al.o -> s.a\nwire ki.o -> s.size\n"
                    + "wire s.o -> l.a\nwire l.o -> out.1\n", GraphRunCheck.ink(90, k), new AlcGraphPins());
        }
        GraphRunCheck.Fake m = new GraphRunCheck.Fake();
        List<Double> a = new ArrayList<Double>(), b = new ArrayList<Double>();
        long[] n = new long[2];
        for (int f = 0; f < 700; f++) {
            m.set("Kick", 0.5f + 0.5f * (float) Math.sin(f * 0.7));
            for (int turn = 0; turn < 2; turn++) {
                int w = (turn + f) % 2;
                long t = System.nanoTime();
                for (AlcGraphRun x : r[w]) {
                    GraphRunCheck.frame(x, m, 100);
                }
                t = System.nanoTime() - t;
                if (n[w] == 0) {
                    for (AlcGraphRun x : r[w]) {
                        for (AlcGraphRun.Piece p : x.layout(GraphRunCheck.now)) {
                            n[w] += points(p.path);
                        }
                    }
                }
                if (f > 300) {
                    (w == 0 ? a : b).add(t / (double) n[w]);
                }
            }
        }
        return new double[]{mid(a), mid(b), n[0] / 40, n[1] / 40};
    }

    static double mid(List<Double> l) {
        Double[] d = l.toArray(new Double[0]);
        Arrays.sort(d);
        return d[d.length / 2];
    }

    static void say(String what, double[] t) {
        need(Math.abs(t[3] - t[4]) <= t[3] * 0.05, what + ": the same picture (" + Math.round(t[3]) + " and " + Math.round(t[4]) + " points a stroke)");
        need(t[2] <= LIMIT, String.format(java.util.Locale.ROOT, "%s: list %.3f ms a stroke, nodes %.3f ms, %.2f times (limit %.1f)", what, t[0] / 1e6, t[1] / 1e6, t[2], LIMIT));
    }

    /** one very long stroke (6000 px, a kick that never holds still), and how long each playful node takes for it at its limit */
    static void limits() {
        String head = "nodebrush = 1\nnode k src-kick 0 0\nnode c curve 0 0\nset c.lo = 0.6\nset c.hi = 1.2\nwire k.o -> c.a\nnode pen pen 0 0\nnode l layer 0 0\nnode out brush 0 0\nwire l.o -> out.1\n",
                line = "node r ribbon 0 0\nset r.width = 1\nwire x.o -> r.a\nwire r.o -> l.a\n";
        String[][] all = {{"Stamps", "node a along 0 0\nset a.spacing = 2\nnode x stamps 0 0\nwire pen.o -> a.a\nwire a.o -> x.a\nwire c.o -> x.size\nwire x.o -> l.a\n"},
            {"Rays", "node x rays 0 0\nset x.spacing = 2\nwire pen.o -> x.a\nwire c.o -> x.length\nwire x.o -> l.a\n"},
            {"Weave", "node o overshoot 0 0\nset o.copies = 1\nset o.throw = 300\nnode x weave 0 0\nset x.spacing = 2\nset x.bow = 20\nwire pen.o -> o.a\nwire o.o -> x.a\nwire c.o -> x.bow\nwire x.o -> l.a\n"},
            {"Weave, near", "node x weave 0 0\nset x.join = near\nset x.spacing = 2\nset x.reach = 200\nwire pen.o -> x.a\nwire c.o -> x.reach\nwire x.o -> l.a\n"},
            {"Spray", "node x spray 0 0\nset x.density = 400\nnode d dots 0 0\nset d.size = 4\nwire pen.o -> x.a\nwire c.o -> x.radius\nwire x.o -> d.a\nwire d.o -> l.a\n"},
            {"Overshoot", "node x overshoot 0 0\nset x.copies = 24\nset x.throw = 200\nwire pen.o -> x.a\nwire c.o -> x.throw\n" + line},
            {"Orbit", "node x orbit 0 0\nset x.radius = 40\nwire pen.o -> x.a\nwire c.o -> x.radius\n" + line},
            {"Nib", "node x nib 0 0\nwire pen.o -> x.a\nwire c.o -> x.width\nwire x.o -> l.a\n"},
            {"Feedback", "node r ribbon 0 0\nset r.width = 6\nnode x feedback 0 0\nset x.echoes = 40\nwire pen.o -> r.a\nwire c.o -> r.width\nwire r.o -> x.a\nwire x.o -> l.a\n"},
            {"Drips", "node x drips 0 0\nset x.amount = 100\nwire pen.o -> x.a\nwire c.o -> x.length\n" + line}};
        GraphRunCheck.Fake music = new GraphRunCheck.Fake();
        AlcGraphRun[] r = new AlcGraphRun[all.length];
        List<List<Double>> ms = new ArrayList<List<Double>>();
        long now = 1000000;
        for (int i = 0; i < all.length; i++) {
            AlcGraphParts.Ink k = GraphRunCheck.ink(2000, 3);
            for (int j = 0; j < 2000; j++) {
                float t = j / 1999f;
                k.xs[j] = 60 + 4800 * t + 40 * (float) Math.sin(t * 100);
                k.ys[j] = 300 + 90 * (float) Math.cos(t * 100);
                k.sp[j] = 0.25f + 0.15f * (float) Math.sin(t * 20);
                k.ts[j] = t * 1500;
            }
            k.held = 1500;
            k.born = now - 1500;
            r[i] = new AlcGraphRun(AlcGraph.read(head + all[i][1]), k, new AlcGraphPins());
            ms.add(new ArrayList<Double>());
        }
        long t0 = System.nanoTime();
        for (int f = 0; f < 60 || System.nanoTime() - t0 < 2 * WARM_MS * 1000000L; f++) {   // in turn, so a busy moment hits them all
            now += 16;
            music.set("Kick", 0.5f + 0.5f * (float) Math.sin(f * 0.7));
            for (int i = 0; i < r.length; i++) {
                long t = System.nanoTime();
                r[i].advance(16, music, now, 100);
                r[i].layout(now);
                ms.get(i).add((System.nanoTime() - t) / 1e6);
            }
        }
        double[] mid = new double[r.length];
        for (int i = 0; i < r.length; i++) {
            List<Double> l = new ArrayList<Double>(ms.get(i).subList(ms.get(i).size() / 2, ms.get(i).size()));
            java.util.Collections.sort(l);
            mid[i] = l.get(l.size() / 10);   // the quiet moments: another program running beside it doesn't decide
            need(r[i].op("x").failed == null && mid[i] <= MOST * mid[0], String.format("%s at its limit: %.2f ms a frame, Stamps %.2f", all[i][0], mid[i], mid[0]));
        }
    }

    /** a playful node at its limit takes no more than so many times what Stamps does at its own */
    static final double MOST = 7;

    public static void main(String[] args) throws Exception {
        final AlcModule lab = ListShapesCheck.lab();
        javax.swing.SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                try {
                    say("everything moves", race(lab, new String[]{"L1.length", "L2.width", "L3.width"}, "wire c.o -> g.length\nwire c.o -> r2.width\nwire c.o -> r3.width\n"));
                    say("the ribbons move, the branches rest", race(lab, new String[]{"L2.width", "L3.width"}, "wire c.o -> r2.width\nwire c.o -> r3.width\n"));
                } catch (Exception ex) {
                    throw new RuntimeException(ex);
                }
            }
        });
        limits();
        double[] d = drawings();
        need(d[1] <= d[0] * LIMIT, String.format(java.util.Locale.ROOT, "My SVG: %.1f ns a point, Stamps %.1f (%.0f and %.0f points a stroke; limit %.1f times)", d[1], d[0], d[3], d[2], LIMIT));
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
