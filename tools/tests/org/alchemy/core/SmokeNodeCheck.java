package org.alchemy.core;

import java.awt.Color;
import java.awt.geom.Rectangle2D;
import java.util.HashSet;
import java.util.Set;

/** Glitter, Music stipple, Smoke puffs, Smoke wisps, and what Field lines learnt for Perlin Flow nodes */
public final class SmokeNodeCheck {

    static void need(boolean ok, String what) {
        VineNodeCheck.need(ok, what);
    }

    /** music the check turns up and down */
    static final class Song extends GraphRunCheck.Fake {

        float loud = 0.8f, note = 0.5f;
        long kicks, hats;

        @Override
        public float now(String s) {
            return loud;
        }

        @Override
        public long hits(String s) {
            return s.startsWith("Kick") ? kicks : s.startsWith("Hat") ? hats : 0;
        }

        @Override
        public float level() {
            return loud;
        }

        @Override
        public float bass() {
            return loud;
        }

        @Override
        public float note() {
            return note;
        }

        @Override
        public float range(float lo, float hi) {
            return loud;
        }
    }

    static AlcGraphRun run(String node, String more) {
        AlcGraph g = AlcGraph.read("nodebrush = 1\nnode out brush 0 0\nnode pen pen 0 0\nnode l layer 0 0\nwire l.o -> out.1\nnode x " + node + " 0 0\nwire pen.o -> x.a\n" + more);
        need(g.problems().isEmpty(), "reads " + g.problems());
        AlcGraphParts.Ink k = GraphRunCheck.ink(100, 7);
        for (int i = 0; i < 100; i++) {
            k.xs[i] = 100 + i * 4;
            k.ys[i] = 300;
        }
        k.weight = 1;
        return new AlcGraphRun(g, k, new AlcGraphPins());
    }

    static Rectangle2D box(AlcGraphRun r) {
        Rectangle2D b = null;
        for (AlcGraphRun.Piece p : r.shown()) {
            if (p.path != null && p.path.getCurrentPoint() != null) {
                b = b == null ? p.path.getBounds2D() : b.createUnion(p.path.getBounds2D());
            }
        }
        return b == null ? new Rectangle2D.Float() : b;
    }

    static int points(AlcGraphRun r, int layer) {
        int n = 0;
        for (AlcGraphRun.Piece p : r.shown()) {
            for (java.awt.geom.PathIterator i = p.path.getPathIterator(null); p.layer == layer && !i.isDone(); i.next()) {
                n++;
            }
        }
        return n;
    }

    public static void main(String[] args) throws Exception {
        for (String b : new String[]{"Perlin Flow nodes", "Glitter nodes", "Stipple and Grain nodes", "Harmonic Smoke nodes", "Smoke Drift nodes"}) {
            AlcGraph g = AlcGraph.read(AlcGraphBrushes.BUILT_IN.get(b));
            need(g.kept.isEmpty() && g.problems().isEmpty(), b + " reads without a word " + g.kept + g.problems());
        }
        Song m = new Song();

        // field lines
        String lines = "node n lines 0 0\nset n.count = 1\nwire x.o -> n.a\nwire n.o -> l.a\nset x.kind = smooth\nset x.all = 40\nset x.beat = 0\nset x.length = 100\n";
        AlcGraphRun r = run("fieldlines", lines);
        VineNodeCheck.play(r, m, 32);
        need(r.op("x").paths.length == 40, "so many lines in all (" + r.op("x").paths.length + ")");
        need(!r.lives(), "and it rests when nothing moves it");
        r = run("fieldlines", lines + "set x.breathe = 50\n");
        m.loud = 0;
        VineNodeCheck.play(r, m, 32);
        float little = r.op("x").paths[0].len;
        m.loud = 1;
        VineNodeCheck.play(r, m, 32);
        float large = r.op("x").paths[0].len;
        need(little > 50 && little < 65 && large > 130, "the bass makes them reach (" + little + " > " + large + ")");
        r = run("fieldlines", lines + "set x.swing = 100\n");
        VineNodeCheck.play(r, m, 32);
        AlcGraphParts.Path p = r.op("x").paths[0];
        float ex = p.xs[p.n - 1];
        m.kicks++;
        VineNodeCheck.play(r, m, 200);
        p = r.op("x").paths[0];
        float swung = p.xs[p.n - 1];
        VineNodeCheck.play(r, m, 8000);
        p = r.op("x").paths[0];
        need(Math.abs(swung - ex) > 3 && Math.abs(p.xs[p.n - 1] - ex) < 1, "a kick swings them, and they come back (" + ex + " " + swung + " " + p.xs[p.n - 1] + ")");

        // glitter
        r = run("glitter", "wire x.o -> l.a\n");
        VineNodeCheck.play(r, m, 32);
        Set<Color> c = new HashSet<Color>();
        for (AlcGraphRun.Piece q : r.shown()) {
            c.add(q.colour);
        }
        need(c.size() == 3 && c.contains(Color.WHITE), "glitter: the colour, a tint and white " + c);
        AlcGraphRun.Piece was = r.shown().get(0);
        VineNodeCheck.play(r, m, 200);
        need(was != r.shown().get(0), "it twinkles");
        r = run("glitter", "wire x.o -> l.a\nset x.twinkle = 0\nset x.flash = 0\n");
        need(!r.lives(), "or stays still");

        // stipple
        String two = "node k layer 0 0\nwire x.o -> l.a\nwire x.grain -> k.a\nwire k.o -> out.2\n";
        r = run("stipple", two);
        m.loud = 0;
        VineNodeCheck.play(r, m, 2000);
        int quiet = points(r, 0);
        m.loud = 1;
        VineNodeCheck.play(r, m, 2000);
        int loud = points(r, 0);
        VineNodeCheck.play(r, m, 9000);
        int full = points(r, 0);
        need(quiet < loud / 5 && loud < full, "loud music shades faster (" + quiet + " " + loud + " " + full + ")");
        was = r.shown().get(0);
        AlcGraphRun.Piece last = r.shown().get(r.shown().size() - 1);
        VineNodeCheck.play(r, m, 200);
        need(was == r.shown().get(0) && last != r.shown().get(r.shown().size() - 1), "when it is full only the grain twinkles");
        r = run("stipple", two + "set x.fills = at once\n");
        VineNodeCheck.play(r, m, 32);
        need(points(r, 0) > full / 2, "or it is all there at once (" + points(r, 0) + ")");

        // puffs
        r = run("puffs", "wire x.o -> l.a\n");
        VineNodeCheck.play(r, m, 1500);
        Rectangle2D b = box(r);
        need(b.getMinY() < 290 && b.getHeight() > 40, "smoke rises (" + b + ")");
        r = run("puffs", "wire x.o -> l.a\nset x.rise = -100\n");
        VineNodeCheck.play(r, m, 1500);
        need(box(r).getCenterY() > 320, "or sinks (" + box(r) + ")");
        r = run("puffs", "wire x.o -> l.a\nset x.bursts = 0\nset x.amount = 100\n");
        m.note = 0;
        VineNodeCheck.play(r, m, 500);
        Color low = r.shown().get(0).colour;
        m.note = 1;
        VineNodeCheck.play(r, m, 500);
        need(!low.equals(r.shown().get(r.shown().size() - 1).colour), "low and high notes have colours of their own");
        VineNodeCheck.play(r, m, 60000);
        need(!r.spent() && r.shown().size() > 5 && r.shown().size() <= AlcGraphRun.SLOTS, "it goes on for good (" + r.shown().size() + ")");

        // wisps
        r = run("wisps", "wire x.o -> l.a\n");
        VineNodeCheck.play(r, m, 32);
        Set<Float> w = new HashSet<Float>();
        for (AlcGraphRun.Piece q : r.shown()) {
            w.add(q.width);
        }
        double at = box(r).getCenterY();
        int solid = r.shown().get(0).alpha;
        need(r.shown().size() == 14 && w.size() == 14, "14 wisps, each its own width (" + r.shown().size() + " " + w.size() + ")");
        VineNodeCheck.play(r, m, 5000);
        need(box(r).getCenterY() < at - 10 && r.shown().get(0).alpha < solid && !r.spent(), "they rise and fade (" + at + " " + box(r).getCenterY() + ")");
        VineNodeCheck.play(r, m, 4000);
        need(r.spent(), "and when they are gone the stroke can go");
        AlcGraph g = AlcGraph.read("nodebrush = 1\nnode out brush 0 0\nnode pen pen 0 0\nnode t mirror 0 0\nnode x wisps 0 0\nnode l layer 0 0\nwire pen.o -> t.a\nwire t.o -> x.a\nwire x.o -> l.a\nwire l.o -> out.1\nset x.rise = 0\n");
        r = new AlcGraphRun(g, GraphRunCheck.ink(100, 7), new AlcGraphPins());
        VineNodeCheck.play(r, m, 32);
        int moves = 0;
        for (java.awt.geom.PathIterator i = r.shown().get(0).path.getPathIterator(null); !i.isDone(); i.next()) {
            moves += i.currentSegment(new float[6]) == java.awt.geom.PathIterator.SEG_MOVETO ? 1 : 0;
        }
        need(moves == r.op("t").paths.length && moves > 1, "one on each of several lines (" + moves + " of " + r.op("t").paths.length + ")");
        r = run("wisps", "wire x.o -> l.a\nset x.life = 0\n");
        VineNodeCheck.play(r, m, 60000);
        need(!r.spent() && r.shown().size() == 14 && box(r).getMaxY() > 200, "with Life at 0 they hang in the air (" + box(r) + ")");
        System.exit(VineNodeCheck.fails == 0 ? 0 : 1);
    }
}
