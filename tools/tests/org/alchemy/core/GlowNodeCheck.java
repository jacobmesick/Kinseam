package org.alchemy.core;

import java.awt.GradientPaint;

/** Glow: what Light Painting nodes is made of */
public final class GlowNodeCheck {

    static void need(boolean ok, String what) {
        VineNodeCheck.need(ok, what);
    }

    static AlcGraphRun run(String more, AlcGraphTrail.Row row) {
        AlcGraph g = AlcGraph.read("nodebrush = 1\nnode out brush 0 0\nnode pen pen 0 0\nnode w glow 0 0\nset w.breathe = 0\nwire pen.o -> w.a\nnode r ramp 0 0\nset r.from = my two\n"
                + "node l layer 0 0\nwire w.o -> l.a\nwire r.o -> l.c\nwire l.o -> out.1\n" + more);
        need(g.problems().isEmpty(), "reads " + g.problems());
        AlcGraphParts.Ink k = GraphRunCheck.ink(60, 7);
        k.row = row;
        AlcGraphRun r = new AlcGraphRun(g, k, new AlcGraphPins());
        AlcGraphTrail.count(r);
        return r;
    }

    public static void main(String[] args) throws Exception {
        GraphRunCheck.Fake m = FieldNodeCheck.quiet().set("Bass", 0);
        m.hits.put("Kick random", 0L);
        AlcGraph g = AlcGraph.read(AlcGraphBrushes.BUILT_IN.get("Light Painting nodes"));
        need(g.kept.isEmpty() && g.problems().isEmpty(), "Light Painting nodes reads without a word " + g.kept + g.problems());

        AlcGraphRun r = run("set w.strobe = 100\n", null);
        VineNodeCheck.play(r, m, 48);
        int n = r.shown().size(), dark = 0, blends = 0;
        need(n > 5 && n <= AlcGraphRun.SLOTS, "a few pieces a ring, never more than a layer has room for (" + n + ")");
        double first = r.shown().get(0).path.getBounds2D().getHeight();
        need(r.shown().get(0).alpha < 40 && r.shown().get(n - 1).alpha == 255, "the wide halo faint, the core solid");
        need(r.shown().get(0).path.getBounds2D().getWidth() > 0 && first > 0, "and drawn");
        for (AlcGraphRun.Piece p : r.shown()) {
            GradientPaint q = p.paint();
            blends += q != null && q.getColor1().getAlpha() == p.alpha ? 1 : 0;
        }
        need(blends > n / 2, "each blends into the next, as solid as its ring (" + blends + " of " + n + ")");
        m.hits.put("Kick random", 1L);
        VineNodeCheck.play(r, m, 16);
        for (AlcGraphRun.Piece p : r.shown()) {
            dark += p.alpha < 10 ? 1 : 0;
        }
        need(dark > 0, "a kick: dashes (" + dark + ")");
        VineNodeCheck.play(r, m, 2000);
        need(r.shown().get(n - 1).alpha == 255, "and whole again");

        AlcGraphRun three = run("node ro rows 0 0\nwire pen.o -> ro.a\nwire ro.o -> w.a\n", null);
        VineNodeCheck.play(three, m, 48);
        need(three.shown().size() <= AlcGraphRun.SLOTS && three.shown().size() > 5, "copies of the line share the pieces (" + three.shown().size() + ")");

        AlcGraphTrail.Row row = new AlcGraphTrail.Row();
        AlcGraphRun[] many = new AlcGraphRun[40];
        for (int i = 0; i < many.length; i++) {
            many[i] = run("set w.bloom = 100\n", row);
        }
        VineNodeCheck.play(many[0], m, 48);
        need(many[0].shown().size() < n, "a crowd: fewer pieces each (" + many[0].shown().size() + ")");
        int was = many[0].shown().get(0).alpha;
        m.set("Bass", 1);
        VineNodeCheck.play(many[0], m, 48);
        need(many[0].shown().get(0).alpha > was, "and the first still blooms with the bass");
        System.exit(VineNodeCheck.fails == 0 ? 0 : 1);
    }
}
