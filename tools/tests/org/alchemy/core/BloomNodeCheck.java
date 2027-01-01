package org.alchemy.core;

/** Flowers: what Frequency Bloom nodes is made of */
public final class BloomNodeCheck {

    static void need(boolean ok, String what) {
        VineNodeCheck.need(ok, what);
    }

    static AlcGraphRun run(String more) {
        AlcGraph g = AlcGraph.read("nodebrush = 1\nnode out brush 0 0\nnode pen pen 0 0\nnode a along 0 0\nset a.spacing = 5000\nwire pen.o -> a.a\nnode f flowers 0 0\nwire a.o -> f.a\nnode r ramp 0 0\nset r.from = my two\n"
                + "node l layer 0 0\nwire f.o -> l.a\nwire r.o -> l.c\nwire l.o -> out.1\n" + more);
        need(g.problems().isEmpty(), "reads " + g.problems());
        return new AlcGraphRun(g, GraphRunCheck.ink(60, 7), new AlcGraphPins());
    }

    static double wide(AlcGraphRun r, int i) {
        return r.shown().get(i).path.getBounds2D().getHeight();
    }

    public static void main(String[] args) throws Exception {
        GraphRunCheck.Fake m = FieldNodeCheck.quiet().set("Bass", 0).set("Highs", 0);
        for (String s : new String[]{"Kick random", "Snare random", "Hat random"}) {
            m.hits.put(s, 0L);
        }
        AlcGraph g = AlcGraph.read(AlcGraphBrushes.BUILT_IN.get("Frequency Bloom nodes"));
        need(g.kept.isEmpty() && g.problems().isEmpty(), "Frequency Bloom nodes reads without a word " + g.kept + g.problems());
        AlcGraphRun r = run("");
        VineNodeCheck.play(r, m, 48);
        need(r.shown().size() == 7, "an edge and a fill for each ring, and the hearts (" + r.shown().size() + ")");
        java.awt.Color gold = r.shown().get(0).colour;
        need(gold.equals(r.shown().get(2).colour) && gold.equals(r.shown().get(6).colour) && !gold.equals(r.shown().get(1).colour) && !r.shown().get(1).colour.equals(r.shown().get(5).colour),
                "gold under each ring, which has its own colour");
        double shut = wide(r, 1), in = wide(r, 5);
        m.hits.put("Kick random", 1L);
        VineNodeCheck.play(r, m, 64);
        need(wide(r, 1) > shut + 2 && wide(r, 5) < in + 2, "a kick opens the outer ring only (" + shut + " > " + wide(r, 1) + ")");
        VineNodeCheck.play(r, m, 3000);
        m.hits.put("Hat random", 1L);
        shut = wide(r, 1);
        in = wide(r, 5);
        VineNodeCheck.play(r, m, 64);
        need(wide(r, 5) > in + 1 && wide(r, 1) < shut + 2, "a hat the inner one");
        r = run("set f.edge = 0\nset f.rings = 2\n");
        VineNodeCheck.play(r, m, 48);
        int n = 0;
        for (AlcGraphRun.Piece p : r.shown()) {
            n += p.path.getBounds2D().isEmpty() ? 0 : 1;
        }
        need(n == 3, "no edge, two rings: two and the hearts (" + n + ")");
        r = run("set a.spacing = 40\nset f.colours = flower by flower\n");
        VineNodeCheck.play(r, m, 48);
        need(r.shown().size() > 10 && r.shown().size() <= AlcGraphRun.SLOTS, "flower by flower: more colours (" + r.shown().size() + ")");
        System.exit(VineNodeCheck.fails == 0 ? 0 : 1);
    }
}
