package org.alchemy.core;

/** Burst apart, Shards, Living cells and Wash: what Particle Burst, Voronoi Shatter, Voronoi Cellular Weave and Ink Bleed nodes are made of */
public final class ShatterNodeCheck {

    static void need(boolean ok, String what) {
        VineNodeCheck.need(ok, what);
    }

    static double wide(AlcGraphRun r) {
        return SmokeNodeCheck.box(r).getHeight();
    }

    public static void main(String[] args) throws Exception {
        for (String b : new String[]{"Particle Burst nodes", "Ink Bleed nodes", "Voronoi Shatter nodes", "Voronoi Cellular Weave nodes"}) {
            AlcGraph g = AlcGraph.read(AlcGraphBrushes.BUILT_IN.get(b));
            need(g.kept.isEmpty() && g.problems().isEmpty(), b + " reads without a word " + g.kept + g.problems());
        }
        SmokeNodeCheck.Song m = new SmokeNodeCheck.Song();

        // burst apart
        String dots = "node b burstapart 0 0\nnode d dots 0 0\nset d.size = 4\nwire x.o -> b.a\nwire b.o -> d.a\nwire d.o -> l.a\n";
        AlcGraphRun r = SmokeNodeCheck.run("along", dots);
        VineNodeCheck.play(r, m, 100);
        double flat = wide(r);
        AlcGraphRun.Piece was = r.shown().get(0);
        VineNodeCheck.play(r, m, 100);
        need(flat < 5 && was == r.shown().get(0), "the points rest till a kick (" + flat + ")");
        m.kicks++;
        VineNodeCheck.play(r, m, 120);
        double out = wide(r);
        VineNodeCheck.play(r, m, 5000);
        need(out > 30 && Math.abs(wide(r) - flat) < 0.5, "a kick throws them out and they come back (" + out + " " + wide(r) + ")");
        r = SmokeNodeCheck.run("along", dots + "set b.on = once\n");
        VineNodeCheck.play(r, m, 500);
        int solid = r.shown().get(0).alpha;
        out = wide(r);
        need(out > 30 && !r.spent(), "once: they burst by themselves (" + out + ")");
        VineNodeCheck.play(r, m, 1500);
        need(r.shown().get(0).alpha < solid, "fade");
        VineNodeCheck.play(r, m, 2000);
        need(r.spent(), "and are gone");

        // shards
        String shards = "wire x.o -> l.a\nset x.cells = 30\nset x.vary = 0\n";
        r = SmokeNodeCheck.run("shards", shards);
        VineNodeCheck.play(r, m, 100);
        flat = wide(r);
        int n = 0;
        for (java.awt.geom.PathIterator i = r.shown().get(0).path.getPathIterator(null); !i.isDone(); i.next()) {
            n += i.currentSegment(new float[6]) == java.awt.geom.PathIterator.SEG_MOVETO ? 1 : 0;
        }
        need(n > 24 && n <= 30 && Math.abs(flat - 60) < 6, "a straight line: a band in so many shards (" + n + ", " + flat + ")");
        m.kicks++;
        VineNodeCheck.play(r, m, 80);
        out = wide(r);
        VineNodeCheck.play(r, m, 5000);
        need(out > flat + 5 && Math.abs(wide(r) - flat) < 1, "a kick shatters it, and it snaps back (" + flat + " " + out + " " + wide(r) + ")");
        r = SmokeNodeCheck.run("shards", shards + "set x.then = drift on\nset x.on = snares\n");
        VineNodeCheck.play(r, m, 100);
        m.kicks++;
        VineNodeCheck.play(r, m, 100);
        need(Math.abs(wide(r) - flat) < 6, "on snares: not on a kick");
        r = SmokeNodeCheck.run("shards", shards + "set x.then = drift on\n");
        VineNodeCheck.play(r, m, 100);
        m.kicks++;
        VineNodeCheck.play(r, m, 3000);
        out = wide(r);
        m.kicks++;
        VineNodeCheck.play(r, m, 3000);
        need(out > flat + 20 && wide(r) > out + 20, "drift on: each hit further (" + out + " " + wide(r) + ")");

        // living cells
        r = SmokeNodeCheck.run("livingcells", "node d dots 0 0\nnode k layer 0 0\nwire x.o -> l.a\nwire x.hearts -> d.a\nwire d.o -> k.a\nwire k.o -> out.2\n");
        VineNodeCheck.play(r, m, 32);
        need(r.op("x").points.n > 50 && r.op("x").marks.count() == r.op("x").points.n, "a heart in every cell (" + r.op("x").points.n + ")");
        float at = r.op("x").points.xs[10];
        VineNodeCheck.play(r, m, 500);
        float then = r.op("x").points.xs[10];
        need(at != then && Math.abs(at - then) < 28, "they wander (" + at + " " + then + ")");
        need(!Float.isNaN(r.shown().get(0).width), "a web is lines");
        r = SmokeNodeCheck.run("livingcells", "wire x.o -> l.a\nset x.draw = filled\n");
        VineNodeCheck.play(r, m, 32);
        need(Float.isNaN(r.shown().get(0).width) && r.shown().size() > 3, "filled cells come in shades (" + r.shown().size() + ")");

        // wash
        String two = "node k layer 0 0\nwire x.o -> l.a\nwire x.edge -> k.a\nwire k.o -> out.2\n";
        r = SmokeNodeCheck.run("wash", two);
        VineNodeCheck.play(r, m, 32);
        flat = wide(r);
        need(r.shown().size() == 25, "24 glazes and an edge (" + r.shown().size() + ")");
        VineNodeCheck.play(r, m, 6000);
        out = wide(r);
        was = r.shown().get(0);
        m.kicks++;
        VineNodeCheck.play(r, m, 500);
        need(out > flat + 20 && was == r.shown().get(0), "it bleeds, and is still when dry (" + flat + " " + out + ")");
        r = SmokeNodeCheck.run("wash", two + "set x.wetness = 0\n");
        VineNodeCheck.play(r, m, 32);
        double dry = wide(r);
        VineNodeCheck.play(r, m, 3000);
        need(Math.abs(wide(r) - dry) < 1, "dry paint doesn't bleed");
        System.exit(VineNodeCheck.fails == 0 ? 0 : 1);
    }
}
