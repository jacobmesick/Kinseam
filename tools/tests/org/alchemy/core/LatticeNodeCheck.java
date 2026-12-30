package org.alchemy.core;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The Harmonic lattice node: its points and strings, what the music does to them, and its parts one by one */
public final class LatticeNodeCheck {

    static final String PARTS = "node v lattice 0 0\nwire pen.o -> v.a\nnode l1 layer 0 0\nwire v.o -> l1.a\nwire l1.o -> out.1\nnode l2 layer 0 0\nwire v.dots -> l2.a\nwire l2.o -> out.2\n"
            + "node l3 layer 0 0\nwire v.sparks -> l3.a\nwire l3.o -> out.3\nnode d dots 0 0\nset d.size = 1\nwire v.places -> d.a\nnode l4 layer 0 0\nwire d.o -> l4.a\nwire l4.o -> out.4\n";

    static void need(boolean ok, String what) {
        VineNodeCheck.need(ok, what);
    }

    static List<AlcGraphRun.Piece> play(AlcGraphRun r, GraphRunCheck.Fake m, int ms) {
        return VineNodeCheck.play(r, m, ms);
    }

    static double area(AlcGraphRun r, int layer) {
        AlcGraphRun.Piece p = VineNodeCheck.of(r.shown(), layer);
        return p == null ? 0 : p.path.getBounds2D().getWidth() * p.path.getBounds2D().getHeight();
    }

    static GraphRunCheck.Fake hit(GraphRunCheck.Fake m, String what, long n) {
        m.hits.put(what, n);
        return m;
    }

    /** the furthest a string is from its straight line, summed over some frames */
    static double swing(AlcGraphRun r, GraphRunCheck.Fake m, int frames) {
        double most = 0;
        for (int f = 0; f < frames; f++) {
            play(r, m, 16);
            java.awt.geom.Rectangle2D b = VineNodeCheck.of(r.shown(), 0).path.getBounds2D(), at = VineNodeCheck.of(r.shown(), 3).path.getBounds2D();
            most = Math.max(most, Math.max(b.getMaxY() - at.getMaxY(), at.getMinY() - b.getMinY()));
        }
        return most;
    }

    public static void main(String[] args) throws Exception {
        GraphRunCheck.Fake quiet = FieldNodeCheck.quiet().set("Bass", 0);
        AlcGraphRun r = GraphRunCheck.run(PARTS), again = GraphRunCheck.run(PARTS);
        String a = GraphRunCheck.print(play(r, quiet, 100));
        AlcGraphParts.Points p = r.op("v").points;
        need(p.n > 30, "a band of points (" + p.n + ")");
        double near = 1e9;
        for (int i = 1; i < p.n; i++) {
            near = Math.min(near, Math.hypot(p.xs[i] - p.xs[0], p.ys[i] - p.ys[0]));
        }
        need(Math.abs(near - 28) < 0.1, "as far apart as Size says (" + near + ")");
        need(r.shown().size() == 3 && VineNodeCheck.of(r.shown(), 2) == null, "strings, points and what sits on them; no sparkles yet (" + r.shown().size() + ")");
        need(a.equals(GraphRunCheck.print(play(again, quiet, 100))), "the same stroke makes the same lattice");
        java.awt.geom.GeneralPath sits = VineNodeCheck.of(r.shown(), 3).path;
        need(!a.equals(GraphRunCheck.print(play(r, quiet, 300))), "in silence the strings hum");
        need(VineNodeCheck.of(r.shown(), 3).path == sits, "and what sits on the points isn't made again");
        AlcGraphRun wide = GraphRunCheck.run(PARTS + "set v.width = 240\n"), squares = GraphRunCheck.run(PARTS + "set v.grid = squares\n");
        play(wide, quiet, 32);
        play(squares, quiet, 32);
        need(wide.op("v").points.n > p.n * 1.5, "a wider band has more (" + wide.op("v").points.n + ")");
        Set<Integer> rows = new HashSet<Integer>();
        AlcGraphParts.Points q = squares.op("v").points;
        for (int i = 0; i < q.n; i++) {
            rows.add(Math.round((q.xs[i] - q.xs[0]) * 100) % 2800);
        }
        need(rows.size() == 1, "Squares: straight up and down (" + rows + ")");

        double still = swing(r, quiet, 60);
        GraphRunCheck.Fake m = hit(hit(quiet, "Snare random", 1), "Kick random", 1);
        play(r, m, 32);
        double plucked = swing(r, hit(hit(quiet, "Snare random", 2), "Kick random", 2), 60);
        need(plucked > still + 1, "a hit plucks the strings (" + still + ", " + plucked + ")");
        play(r, quiet, 4000);
        need(swing(r, quiet, 60) < still + 0.5, "and they come to rest again");
        double dots = area(r, 1);
        play(r, RootsNodeCheck.loud().set("Bass", 1), 64);
        need(area(r, 1) > dots, "the bass swells the points");
        play(r, hit(quiet, "Hat random", 5), 32);
        play(r, hit(quiet, "Hat random", 6), 16);
        need(VineNodeCheck.of(r.shown(), 2) != null, "a hi-hat makes some sparkle");
        play(r, quiet, 1500);
        need(VineNodeCheck.of(r.shown(), 2) == null, "for a moment");

        AlcGraphRun c = GraphRunCheck.run(PARTS + "node s src-along 0 0\nwire s.o -> l1.c\n");
        play(c, quiet, 32);
        need(c.shown().size() > 5, "Along: in colours along the path (" + c.shown().size() + ")");

        AlcGraph g = AlcGraph.read(AlcGraphBrushes.BUILT_IN.get("Harmonic Lattice nodes"));
        need(g.kept.isEmpty() && g.problems().isEmpty(), "Harmonic Lattice nodes reads without a word " + g.kept + g.problems());
        r = new AlcGraphRun(g, GraphRunCheck.ink(90, 7), new AlcGraphPins());
        play(r, RootsNodeCheck.loud(), 500);
        need(r.shown().size() > 3 && r.trimmed().isEmpty(), "and draws (" + r.shown().size() + ") " + r.trimmed());
        System.exit(VineNodeCheck.fails == 0 ? 0 : 1);
    }
}
