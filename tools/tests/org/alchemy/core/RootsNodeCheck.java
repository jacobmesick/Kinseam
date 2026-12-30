package org.alchemy.core;

import java.awt.geom.Rectangle2D;
import java.util.List;

/** The Roots node: the Roots brush's shapes, its life with the music, and its parts one by one */
public final class RootsNodeCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        fails += ok ? 0 : 1;
    }

    static final String PARTS = "node v roots 0 0\nset v.grow = 100\nwire pen.o -> v.a\nnode l1 layer 0 0\nwire v.base -> l1.a\nwire l1.o -> out.1\n"
            + "node l2 layer 0 0\nwire v.o -> l2.a\nwire l2.o -> out.2\nnode l3 layer 0 0\nwire v.sap -> l3.a\nwire l3.o -> out.3\n";

    static double reach(AlcGraphRun r, boolean down) {
        Rectangle2D b = null, line = VineNodeCheck.of(r.shown(), 0).path.getBounds2D();
        for (AlcGraphRun.Piece p : r.shown()) {
            if (p.layer == 1 && !p.path.getBounds2D().isEmpty()) {
                b = b == null ? p.path.getBounds2D() : b.createUnion(p.path.getBounds2D());
            }
        }
        return b == null ? 0 : down ? b.getMaxY() - line.getMaxY() : line.getMinY() - b.getMinY();
    }

    static GraphRunCheck.Fake loud() {
        return new GraphRunCheck.Fake().set("Level", 0.8f);
    }

    static GraphRunCheck.Fake kick(GraphRunCheck.Fake m, long n) {
        m.hits.put("Kick random", n);
        return m;
    }

    public static void main(String[] args) throws Exception {
        need(VineNodeCheck.maths("src/org/alchemy/core/AlcRoot.java", "AlcRoot").equals(VineNodeCheck.maths("modules-2.0/roots/src/org/alchemy/create/RootMath.java", "RootMath")),
                "the node's roots are the Roots brush's, line for line");
        GraphRunCheck.Fake m = kick(loud(), 1);
        AlcGraphRun r = GraphRunCheck.run(PARTS);
        VineNodeCheck.play(r, m, 500);
        double early = reach(r, true);
        int few = r.op("v").marks("o").count();
        VineNodeCheck.play(r, m, 8000);
        double late = reach(r, true);
        need(late > 60 && late > early + 30 && r.op("v").marks("o").count() > few, "they grow down and branch (" + early + " > " + late + " px)");
        need(r.op("v").marks("sap").count() == 0, "no sap without a kick");
        need(r.op("v").points.n == r.op("v").marks("o").count(), "a tip for each root");
        String still = GraphRunCheck.print(r.shown());
        VineNodeCheck.play(r, m, 500);
        need(still.equals(GraphRunCheck.print(r.shown())), "full grown, they stay as they are");
        AlcGraphParts.Marks grown = r.op("v").marks("o");
        VineNodeCheck.play(r, kick(m, 2), 200);
        need(r.op("v").marks("o") == grown, "sap leaves the grown roots alone, so they aren't drawn again");
        need(r.op("v").marks("sap").count() > 0, "a kick sends sap (" + r.op("v").marks("sap").count() + ")");
        VineNodeCheck.play(r, m, 5000);
        need(r.op("v").marks("sap").count() == 0 && still.equals(GraphRunCheck.print(r.shown())), "and it runs out");
        boolean beat = false;
        for (int i = 0; i < 40; i++) {
            VineNodeCheck.play(r, m.set("Level", 0), 160);
            beat |= r.op("v").marks("sap").count() > 0;
        }
        need(beat, "in silence the sap beats");
        AlcGraphRun none = GraphRunCheck.run(PARTS + "set v.sap = 0\n");
        VineNodeCheck.play(none, kick(loud(), 1), 500);
        VineNodeCheck.play(none, kick(loud(), 2), 200);
        need(none.op("v").marks("sap").count() == 0, "Sap 0: none");

        AlcGraphRun slow = GraphRunCheck.run(PARTS), fast = GraphRunCheck.run(PARTS);
        VineNodeCheck.play(slow, loud(), 800);
        VineNodeCheck.play(fast, loud().set("Bass", 1).set("Change", 1), 800);
        need(reach(fast, true) > reach(slow, true) * 1.3, "bass makes them grow faster (" + reach(slow, true) + ", " + reach(fast, true) + ")");

        r = GraphRunCheck.run(PARTS + "set v.direction = 180\n");
        VineNodeCheck.play(r, loud(), 8000);
        need(reach(r, false) > 60 && reach(r, true) < 20, "turned round, they grow up (" + reach(r, false) + ")");
        String a = GraphRunCheck.print(VineNodeCheck.play(GraphRunCheck.run(PARTS), loud(), 1600)), b = GraphRunCheck.print(VineNodeCheck.play(GraphRunCheck.run(PARTS), loud(), 1600));
        need(a.equals(b), "the same stroke makes the same roots");
        r = GraphRunCheck.run(PARTS, GraphRunCheck.ink(1, 7), new AlcGraphPins());
        VineNodeCheck.play(r, loud(), 3000);
        need(r.op("v").marks("o").count() >= 3, "a tap makes a tuft (" + r.op("v").marks("o").count() + ")");

        AlcGraph g = AlcGraph.read(AlcGraphBrushes.BUILT_IN.get("Roots nodes"));
        need(g.kept.isEmpty() && g.problems().isEmpty(), "Roots nodes reads without a word " + g.kept + g.problems());
        r = new AlcGraphRun(g, GraphRunCheck.ink(90, 7), new AlcGraphPins());
        List<AlcGraphRun.Piece> l = VineNodeCheck.play(r, loud(), 9000);
        need(l.size() > 3 && r.trimmed().isEmpty(), "Roots nodes draws (" + l.size() + " pieces) " + r.trimmed());
        System.exit(fails == 0 ? 0 : 1);
    }
}
