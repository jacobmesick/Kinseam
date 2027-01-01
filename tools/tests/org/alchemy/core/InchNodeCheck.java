package org.alchemy.core;

import java.awt.geom.Rectangle2D;

/** Rolling copies: what Inchworm nodes is made of */
public final class InchNodeCheck {

    static void need(boolean ok, String what) {
        VineNodeCheck.need(ok, what);
    }

    /** a stroke, or a circle of 100 px */
    static AlcGraphRun run(String more, boolean circle, boolean filled) {
        AlcGraph g = AlcGraph.read("nodebrush = 1\nnode out brush 0 0\nnode pen pen 0 0\nnode r rolling 0 0\nset r.swell = 0\nwire pen.o -> r.a\nnode ra ramp 0 0\nset ra.from = my two\n"
                + "node l layer 0 0\nwire r.o -> l.a\nwire ra.o -> l.c\nwire l.o -> out.1\nnode m layer 0 0\nwire r.main -> m.a\nwire ra.o -> m.c\nwire m.o -> out.2\n"
                + "node i layer 0 0\nwire r.in -> i.a\nwire ra.o -> i.c\nwire i.o -> out.3\n" + more);
        need(g.problems().isEmpty(), "reads " + g.problems());
        AlcGraphParts.Ink k = GraphRunCheck.ink(60, 7);
        for (int i = 0; circle && i < 60; i++) {
            k.xs[i] = 300 + 100 * (float) Math.cos(i * Math.PI * 2 / 59);
            k.ys[i] = 300 + 100 * (float) Math.sin(i * Math.PI * 2 / 59);
        }
        k.filled = filled;
        return new AlcGraphRun(g, k, new AlcGraphPins());
    }

    static double wide(AlcGraphRun r, int layer, int i) {
        Rectangle2D b = null;
        for (AlcGraphRun.Piece p : r.shown()) {
            if (p.layer == layer && i-- == 0) {
                b = p.path.getBounds2D();
            }
        }
        return b == null ? 0 : b.getWidth();
    }

    static int many(AlcGraphRun r, int layer) {
        int n = 0;
        for (AlcGraphRun.Piece p : r.shown()) {
            n += p.layer == layer ? 1 : 0;
        }
        return n;
    }

    static boolean near(double a, double b) {
        return Math.abs(a - b) < 3;
    }

    public static void main(String[] args) throws Exception {
        GraphRunCheck.Fake m = FieldNodeCheck.quiet().set("Bass", 0);
        m.hits.put("Kick random", 0L);
        AlcGraph g = AlcGraph.read(AlcGraphBrushes.BUILT_IN.get("Inchworm nodes"));
        need(g.kept.isEmpty() && g.problems().isEmpty(), "Inchworm nodes reads without a word " + g.kept + g.problems());

        AlcGraphRun r = run("", true, false);
        VineNodeCheck.play(r, m, 32);
        need(many(r, 0) == 3 && many(r, 1) == 1 && many(r, 2) == 0, "three copies and the stroke");
        need(near(wide(r, 1, 0), 200) && near(wide(r, 0, 2), 232) && near(wide(r, 0, 0), 296), "round the shape a Gap apart, the furthest at the back (" + wide(r, 0, 2) + ", " + wide(r, 0, 0) + ")");
        m.hits.put("Kick random", 1L);
        double most = 0;
        for (int i = 0; i < 20; i++) {
            VineNodeCheck.play(r, m, 32);
            most = Math.max(most, wide(r, 0, 0));
        }
        need(most > 330, "a kick rolls them out (" + most + ")");
        VineNodeCheck.play(r, m, 1000);
        need(near(wide(r, 0, 0), 296), "and lets them back in");

        r = run("set r.way = both\nset r.copies = 12\nset r.gap = 40\n", true, false);
        VineNodeCheck.play(r, m, 32);
        need(many(r, 0) == 12 && many(r, 2) == 12 && wide(r, 2, 11) > 0 && wide(r, 2, 11) < wide(r, 2, 0) && wide(r, 2, 0) < 200, "inside too, smaller and smaller, never through the middle");
        need(r.op("r").paths.length == 24, "and as paths");

        r = run("", true, true);
        VineNodeCheck.play(r, m, 32);
        need(near(wide(r, 0, 0), 200), "filled: back in the shape between beats");
        r = run("set r.colours = along each\n", false, false);
        VineNodeCheck.play(r, m, 32);
        boolean all = true;
        for (AlcGraphRun.Piece p : r.shown()) {
            all &= p.paint() != null && !p.paint().getColor1().equals(p.paint().getColor2());
        }
        need(all && many(r, 0) == 3, "along each: every one blends from the first colour to the last");
        System.exit(VineNodeCheck.fails == 0 ? 0 : 1);
    }
}
