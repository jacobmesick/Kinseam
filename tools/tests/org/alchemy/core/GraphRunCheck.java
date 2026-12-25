package org.alchemy.core;

import java.awt.Color;
import java.awt.geom.GeneralPath;
import java.awt.geom.PathIterator;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Node brushes: what a graph draws, what it works out again, and what it does when something is wrong */
public class GraphRunCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    /** Music that is whatever the check says */
    static class Fake implements AlcGraphParts.Music {

        final Map<String, Float> is = new HashMap<String, Float>();
        final Map<String, Long> hits = new HashMap<String, Long>();

        public float now(String source) {
            Float f = is.get(source);
            return f == null ? 0 : f;
        }

        public long hits(String source) {
            Long l = hits.get(source);
            return l == null ? 0 : l;
        }

        public float[] wave() {
            float[] w = new float[256];
            for (int i = 0; i < w.length; i++) {
                w[i] = (float) Math.sin(i / 9.0);
            }
            return w;
        }

        public float[] bands() {
            float[] w = new float[32];
            for (int i = 0; i < w.length; i++) {
                w[i] = 1 - i / 32f;
            }
            return w;
        }

        public float level() {
            return now("Level");
        }

        public float bass() {
            return now("Bass");
        }

        public float tempo() {
            return 120;
        }

        public float note() {
            return now("Note");
        }

        Fake set(String s, float v) {
            is.put(s, v);
            return this;
        }
    }

    static AlcGraphParts.Ink ink(int n, long seed) {
        AlcGraphParts.Ink k = new AlcGraphParts.Ink();
        k.seed = seed;
        k.scale = 1;
        k.steps = 8;
        k.c1 = new Color(0x3090C0);
        k.c2 = new Color(0xF0A040);
        k.strip = Arrays.asList(Color.RED, Color.GREEN, Color.BLUE);
        k.cx = 320;
        k.cy = 200;
        k.xs = new float[n];
        k.ys = new float[n];
        k.ps = new float[n];
        k.sp = new float[n];
        k.tilt = new float[n];
        k.ts = new float[n];
        for (int i = 0; i < n; i++) {
            float t = n < 2 ? 0 : i / (n - 1f);
            k.xs[i] = 96 + 448 * t;
            k.ys[i] = 200 - 120 * (float) Math.sin(t * Math.PI * 2);
            k.ps[i] = 0.3f + 0.7f * t;
            k.sp[i] = t;
            k.tilt[i] = 0.5f;
            k.ts[i] = i * 16;
        }
        k.n = n;
        return k;
    }

    static AlcGraphRun run(String nodes, AlcGraphParts.Ink k, AlcGraphPins pins) {
        return new AlcGraphRun(AlcGraph.read("nodebrush = 1\nnode out brush 0 0\nnode pen pen 0 0\n" + nodes), k, pins);
    }

    static AlcGraphRun run(String nodes) {
        return run(nodes, ink(90, 7), new AlcGraphPins());
    }

    static long now = 1000;

    static List<AlcGraphRun.Piece> frame(AlcGraphRun r, AlcGraphParts.Music m, int reaction) {
        now += 16;
        r.advance(16, m, now, reaction);
        return r.layout(now);
    }

    static String print(List<AlcGraphRun.Piece> l) {
        StringBuilder b = new StringBuilder();
        float[] q = new float[6];
        for (AlcGraphRun.Piece p : l) {
            b.append('\n').append(p.layer).append(' ').append(p.colour.getRGB()).append(' ').append(p.alpha).append(':');
            for (PathIterator it = p.path.getPathIterator(null); !it.isDone(); it.next()) {
                int t = it.currentSegment(q), c = t == PathIterator.SEG_CLOSE ? 0 : t == PathIterator.SEG_CUBICTO ? 6 : t == PathIterator.SEG_QUADTO ? 4 : 2;
                b.append(t);
                for (int i = 0; i < c; i++) {
                    b.append(',').append(q[i]);
                }
            }
        }
        return b.toString();
    }

    static int closes(GeneralPath p) {
        int k = 0;
        for (PathIterator it = p.getPathIterator(null); !it.isDone(); it.next()) {
            k += it.currentSegment(new float[6]) == PathIterator.SEG_CLOSE ? 1 : 0;
        }
        return k;
    }

    static int[] layers(List<AlcGraphRun.Piece> l) {
        int[] a = new int[l.size()];
        for (int i = 0; i < a.length; i++) {
            a[i] = l.get(i).layer;
        }
        return a;
    }

    /** how wide a level band is across its middle point, from its outline of 2n points */
    static float width(GeneralPath p, int n, int i) {
        float[][] pts = new float[2 * n][];
        int k = 0;
        for (PathIterator it = p.getPathIterator(null); !it.isDone(); it.next()) {
            float[] q = new float[6];
            if (it.currentSegment(q) != PathIterator.SEG_CLOSE && k < pts.length) {
                pts[k++] = q;
            }
        }
        return (float) Math.hypot(pts[i][0] - pts[2 * n - 1 - i][0], pts[i][1] - pts[2 * n - 1 - i][1]);
    }

    static final String VINE = "node ki src-kick 0 0\nnode cu curve 0 0\nset cu.shape = ease out\nset cu.lo = 0.35\nset cu.hi = 1.5\nnode pr src-pressure 0 0\n"
            + "node gr grow 0 0\nnode w wave 0 0\nnode r1 ribbon 0 0\nnode r2 ribbon 0 0\nset r2.width = 4\nnode st stamps 0 0\nset st.size = 17\n"
            + "node l1 layer 0 0\nnode l2 layer 0 0\nnode l3 layer 0 0\nset l3.c1 = #f7c65c\n"
            + "wire pen.o -> w.a\nwire w.o -> r1.a\nwire pr.o -> r1.width\nwire pen.o -> gr.a\nwire gr.o -> r2.a\nwire gr.t -> st.a\nwire ki.o -> cu.a\nwire cu.o -> st.size\n"
            + "wire r1.o -> l1.a\nwire r2.o -> l2.a\nwire st.o -> l3.a\nwire l1.o -> out.1\nwire l2.o -> out.2\nwire l3.o -> out.3\n";
    static final String LINE = "node r ribbon 0 0\nset r.width = 20\nnode l layer 0 0\nwire pen.o -> r.a\nwire r.o -> l.a\nwire l.o -> out.1\n";

    public static void main(String[] args) {
        Fake quiet = new Fake();
        // pressureDrivesWidth
        AlcGraphRun r = run(LINE + "node p src-pressure 0 0\nwire p.o -> r.width\n");
        List<AlcGraphRun.Piece> l = frame(r, quiet, 100);
        need(l.size() == 1 && Math.abs(width(l.get(0).path, 90, 45) / 2 - 20 * r.ink.ps[45] / 2) < 0.1f, "pressure drives width");
        AlcGraphParts.Ink big = ink(90, 7);
        big.scale = 2;
        need(Math.abs(width(frame(run(LINE, big, new AlcGraphPins()), quiet, 100).get(0).path, 90, 45) - 40) < 0.1f, "the toolbar's Size scales lengths");

        // vineDraws, sameTwice
        r = run(VINE);
        l = frame(r, quiet, 100);
        need(Arrays.equals(layers(l), new int[]{0, 1, 2}), "three layers, back to front: " + Arrays.toString(layers(l)));
        need(closes(l.get(2).path) == closes(l.get(1).path) && closes(l.get(2).path) > 10, "a star on every tip (" + closes(l.get(2).path) + " of " + closes(l.get(1).path) + ")");
        need(l.get(2).colour.getRGB() == 0xfff7c65c && l.get(0).alpha == 255, "the layer's own colour and opacity");
        String one = print(l);
        need(print(frame(run(VINE), quiet, 100)).equals(one), "the same seed draws the same");
        need(!print(frame(run(VINE, ink(90, 8), new AlcGraphPins()), quiet, 100)).equals(one), "another seed draws another");
        need(print(frame(run(VINE.replace("node ki", "node zz number 5 5\nnode ki")), quiet, 100)).equals(one), "a node beside the brush changes nothing");

        // kickOnlyMovesStars, stillWhenStill
        now += 16;
        r.advance(16, quiet, now, 100);
        need(!r.changed(), "still when the music holds still");
        long grown = r.work().get("gr")[2], ribbons = r.work().get("l2")[2], stars = r.work().get("l3")[2];
        AlcGraphRun.Piece back = l.get(1);
        Fake kick = new Fake().set("Kick", 1);
        now += 16;
        r.advance(16, kick, now, 100);
        need(r.changed(), "a kick is a change");
        List<AlcGraphRun.Piece> l2 = r.layout(now);
        need(r.work().get("gr")[2] == grown && r.work().get("l2")[2] == ribbons && r.work().get("l3")[2] == stars + 1 && l2.get(1) == back,
                "a kick into the stars' size works out only the stars again");
        need(l2.get(2).path.getBounds2D().getWidth() > l.get(2).path.getBounds2D().getWidth(), "...and they are bigger");
        need(r.lives() && !run(LINE).lives(), "a brush with live music moves after the pen lifts; one without doesn't");

        // drawnKeepsValue
        AlcGraphParts.Ink k = ink(90, 7);
        float[] bass = new float[90];
        Arrays.fill(bass, 0.5f);
        k.drawn.put("Bass", bass);
        String drawn = LINE + "node b src-bass 0 0\nset b.when = drawn\nwire b.o -> r.width\n";
        need(AlcGraphRun.drawnSources(AlcGraph.read("nodebrush = 1\n" + drawn)).toString().equals("[Bass]"), "it says which sources to keep as the pen draws");
        r = run(drawn, k, new AlcGraphPins());
        need(Math.abs(width(frame(r, new Fake().set("Bass", 1), 100).get(0).path, 90, 45) - 10) < 0.1f && !r.lives(), "As drawn keeps the value from when it was drawn");

        // reactionZero
        String live = LINE + "node b src-bass 0 0\nwire b.o -> r.width\n";
        need(Math.abs(width(frame(run(live), new Fake().set("Bass", 0.5f), 0).get(0).path, 90, 45) - 20) < 0.1f, "Reaction 0: live music does nothing");
        r = run(live);
        frame(r, new Fake().set("Bass", 0.5f), 100);
        need(Math.abs(width(frame(r, new Fake().set("Bass", 0.5f), 50).get(0).path, 90, 45) - 15) < 0.1f, "Reaction 50: half of it, at once");

        // countsStepOnHits
        r = run("node g grow 0 0\nset g.seeds = 8\nnode r ribbon 0 0\nnode l layer 0 0\nnode b src-bass 0 0\nwire pen.o -> g.a\nwire b.o -> g.seeds\nwire g.o -> r.a\nwire r.o -> l.a\nwire l.o -> out.1\n");
        Fake m = new Fake().set("Bass", 0.5f);
        frame(r, m, 100);
        long made = r.work().get("g")[2];
        for (int i = 0; i < 5; i++) {
            frame(r, m.set("Bass", i % 2 == 0 ? 1 : 0.5f), 100);
        }
        need(r.work().get("g")[2] == made, "a count doesn't jump about with every flicker of the bass");
        m.hits.put("Kick random", 1L);
        frame(r, m.set("Bass", 1), 100);
        need(r.work().get("g")[2] == made + 1, "...it takes its new value on a kick");
        m.set("Bass", 0.25f);
        for (int i = 0; i < 9; i++) {
            frame(r, m, 100);
        }
        need(r.work().get("g")[2] == made + 2, "...or once it has stayed there a moment");

        // noBadNumbers
        String bad = "";
        for (float v : new float[]{Float.NaN, 1e30f, -5, Float.POSITIVE_INFINITY}) {
            String s = print(frame(run(VINE + "wire ki.o -> gr.length\nwire ki.o -> w.wave\nwire ki.o -> r2.width\n"), new Fake().set("Kick", v), 200));
            bad += s.contains("NaN") || s.contains("Infinity") ? " " + v : "";
        }
        need(bad.length() == 0, "no bad numbers come out, whatever the music gives" + bad);

        // trimmed
        r = run("node a along 0 0\nset a.spacing = 2\nnode s stamps 0 0\nnode l layer 0 0\nwire pen.o -> a.a\nwire a.o -> s.a\nwire s.o -> l.a\nwire l.o -> out.1\n", ink(90, 7), new AlcGraphPins());
        for (int i = 0; i < 90; i++) {
            r.ink.xs[i] = i % 2 == 0 ? 0 : 600;
        }
        l = frame(r, quiet, 100);
        int most = 1500 * AlcPerfGuard.get().getLongestStroke();
        need(closes(l.get(0).path) == most && r.trimmed().equals(java.util.Collections.singletonMap("a", most)), "marks stop at " + most + ", as a list brush's do, and it says so: " + r.trimmed());

        // oneNodeFails
        AlcGraphNodes.Maker was = AlcGraphNodes.MAKERS.get("grow");
        AlcGraphNodes.MAKERS.put("grow", new AlcGraphNodes.Maker() {

            public AlcGraphNodes.Op make() {
                return new AlcGraphNodes.Op() {

                    void make() {
                        throw new IllegalStateException("on purpose");
                    }
                };
            }
        });
        r = run(VINE);
        l = frame(r, quiet, 100);
        need(Arrays.equals(layers(l), new int[]{0}) && "This node stopped working: on purpose".equals(r.failed("gr")) && r.failed("r1") == null, "one node fails: the rest draws, and it says which");
        AlcGraphNodes.MAKERS.put("grow", was);

        // pinAll, pinNew, pinGone
        for (String affects : new String[]{"all", "new"}) {
            AlcGraphPins pins = new AlcGraphPins();
            String pin = LINE + "node p pin 0 0\nset p.affects = " + affects + "\nwire p.o -> r.width\n";
            r = run(pin, ink(90, 7), pins);
            frame(r, quiet, 100);
            pins.set("p", 0.5f);
            now += 16;
            r.advance(16, quiet, now, 100);
            boolean moved = r.changed();
            float w = width(r.layout(now).get(0).path, 90, 45), after = width(frame(run(pin, ink(90, 7), pins), quiet, 100).get(0).path, 90, 45);
            need(moved == "all".equals(affects) && Math.abs(w - (moved ? 10 : 20)) < 0.1f && Math.abs(after - 10) < 0.1f, "a pin for " + affects + " strokes: old one " + w + ", next one " + after);
        }
        AlcGraphPins none = new AlcGraphPins();
        none.set("someone-else", 0);
        need(frame(run(LINE + "node p pin 0 0\nset p.v = 0.5\nwire p.o -> r.width\n", ink(90, 7), none), quiet, 100).size() == 1, "a pin nobody moved is where the brush saved it");
        need(Math.abs(width(frame(run(LINE + "node p pin 0 0\nset p.v = 0.5\nnode b src-bass 0 0\nwire b.o -> p.a\nwire p.o -> r.width\n"), new Fake().set("Bass", 1), 100).get(0).path, 90, 45) - 10) < 0.1f,
                "a pin turns the signal through it down");
        need(AlcGraphPins.of("A") == AlcGraphPins.of("A") && AlcGraphPins.of("A") != AlcGraphPins.of("B"), "a brush's strokes share its pins");

        // colours: few pieces however many marks
        l = frame(run("node a along 0 0\nset a.spacing = 2\nnode s stamps 0 0\nnode l layer 0 0\nnode x src-random 0 0\nwire pen.o -> a.a\nwire a.o -> s.a\nwire s.o -> l.a\nwire x.o -> l.c\nwire l.o -> out.1\n"), quiet, 100);
        need(l.size() > 4 && l.size() <= 8, "a signal into Colour blends the swatches in Steps (" + l.size() + " pieces)");
        l = frame(run(LINE + "node x src-along 0 0\nwire x.o -> l.c\n"), quiet, 100);
        need(l.size() >= 6 && l.size() <= 8 && !l.get(0).colour.equals(l.get(l.size() - 1).colour), "...and along a ribbon too (" + l.size() + ")");
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
