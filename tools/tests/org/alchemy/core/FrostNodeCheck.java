package org.alchemy.core;

import java.awt.geom.PathIterator;

/** Mycelium, Crack, Fairy lights, Moire and Frost: what five of the old brushes are made of */
public final class FrostNodeCheck {

    static void need(boolean ok, String what) {
        VineNodeCheck.need(ok, what);
    }

    static int pieces(AlcGraphRun r) {
        int n = 0;
        for (AlcGraphRun.Piece p : r.shown()) {
            for (PathIterator i = p.path.getPathIterator(null); !i.isDone(); i.next()) {
                n += i.currentSegment(new float[6]) == PathIterator.SEG_MOVETO ? 1 : 0;
            }
        }
        return n;
    }

    static double high(AlcGraphRun r) {
        return SmokeNodeCheck.box(r).getHeight();
    }

    public static void main(String[] args) throws Exception {
        for (String b : new String[]{"Mycelium nodes", "Kintsugi nodes", "Christmas Lights nodes", "Moire nodes", "Frost nodes"}) {
            AlcGraph g = AlcGraph.read(AlcGraphBrushes.BUILT_IN.get(b));
            need(g.kept.isEmpty() && g.problems().isEmpty(), b + " reads without a word " + g.kept + g.problems());
        }
        SmokeNodeCheck.Song m = new SmokeNodeCheck.Song();

        // mycelium
        String two = "node k layer 0 0\nwire x.o -> l.a\nwire x.pulse -> k.a\nwire k.o -> out.2\n";
        AlcGraphRun r = SmokeNodeCheck.run("mycelium", two);
        VineNodeCheck.play(r, m, 32);
        double flat = high(r);
        VineNodeCheck.play(r, m, 3000);
        double out = high(r);
        need(flat < 15 && out > 30, "threads grow off the line (" + flat + " " + out + ")");
        int n = r.shown().size();
        m.kicks++;
        VineNodeCheck.play(r, m, 100);
        need(r.shown().size() == n + 1, "a kick sends a pulse along them");
        VineNodeCheck.play(r, m, 60000);
        AlcGraphRun.Piece was = r.shown().get(0);
        need(r.shown().size() == n, "that is gone at the end");
        VineNodeCheck.play(r, m, 500);
        need(was == r.shown().get(0), "grown threads rest");
        r = SmokeNodeCheck.run("mycelium", two + "set x.spread = 1\nset x.grow = 100\n");
        VineNodeCheck.play(r, m, 20000);
        n = 0;
        for (PathIterator i = r.shown().get(0).path.getPathIterator(null); !i.isDone(); i.next()) {
            n++;
        }
        need(n < 90 + 48 * 3, "Spread: it rests when it has grown that much (" + n + ")");

        // crack
        two = "node k layer 0 0\nwire x.o -> l.a\nwire x.shadow -> k.a\nwire k.o -> out.2\nset x.hits = 0\n";
        r = SmokeNodeCheck.run("crack", two);
        VineNodeCheck.play(r, m, 32);
        double early = SmokeNodeCheck.box(r).getWidth();
        VineNodeCheck.play(r, m, 500);
        double later = SmokeNodeCheck.box(r).getWidth();
        VineNodeCheck.play(r, m, 8000);
        double full = SmokeNodeCheck.box(r).getWidth();
        need(early < later && later < full && full > 280, "a crack spreads along the line (" + early + " " + later + " " + full + ")");
        java.awt.Color c = r.shown().get(0).colour;
        boolean shone = false;
        for (int i = 0; i < 20; i++) {
            VineNodeCheck.play(r, m, 100);
            shone |= !c.equals(r.shown().get(0).colour);
        }
        need(shone, "light runs over it");
        r = SmokeNodeCheck.run("crack", two + "set x.grows = at once\nset x.shine = 0\n");
        VineNodeCheck.play(r, m, 32);
        was = r.shown().get(0);
        need(SmokeNodeCheck.box(r).getWidth() > 280, "or it is there at once");
        VineNodeCheck.play(r, m, 500);
        need(was == r.shown().get(0), "and rests, without Shine");

        // fairy lights
        r = SmokeNodeCheck.run("fairylights", "wire x.o -> l.a\nset x.spacing = 10\nset x.pattern = strobe\n");
        VineNodeCheck.play(r, m, 32);
        n = pieces(r);
        need(n >= 38 && n <= 41, "a bulb every so often (" + n + ")");
        VineNodeCheck.play(r, m, 480);
        int dark = r.shown().get(0).alpha;
        m.kicks++;
        VineNodeCheck.play(r, m, 32);
        need(r.shown().get(0).alpha > dark + 40, "strobe flashes on a kick (" + dark + " " + r.shown().get(0).alpha + ")");
        r = SmokeNodeCheck.run("fairylights", "wire x.o -> l.a\nset x.spacing = 10\n");
        VineNodeCheck.play(r, m, 32);
        was = r.shown().get(0);
        need(r.shown().size() == 2, "chase: some lit, some dark (" + r.shown().size() + ")");
        VineNodeCheck.play(r, m, 700);
        need(!was.path.getBounds2D().equals(r.shown().get(0).path.getBounds2D()) || was != r.shown().get(0), "they march on, with no music too");

        // moire
        for (String k : AlcGraphMoire.PATTERNS) {
            two = "node k layer 0 0\nwire x.o -> l.a\nwire x.top -> k.a\nwire k.o -> out.2\nset x.pattern = " + k + "\n";
            r = SmokeNodeCheck.run("moire", two);
            VineNodeCheck.play(r, m, 32);
            java.awt.geom.Rectangle2D b = SmokeNodeCheck.box(r);
            need(r.shown().size() == 2 && b.getHeight() > 115 && b.getHeight() < 150 && b.getWidth() > 400, k + ": two sets of lines fill the band (" + b + ")");
            was = r.shown().get(0);
            AlcGraphRun.Piece top = r.shown().get(1);
            VineNodeCheck.play(r, m, 200);
            need(was == r.shown().get(0) && top != r.shown().get(1), k + ": one rests, the other moves");
        }

        // frost
        two = "node k layer 0 0\nwire x.o -> l.a\nwire x.glints -> k.a\nwire k.o -> out.2\n";
        r = SmokeNodeCheck.run("frost", two);
        VineNodeCheck.play(r, m, 500);
        early = high(r);
        VineNodeCheck.play(r, m, 30000);
        full = high(r);
        n = r.shown().size();
        need(early > 2 && full > early + 30 && full < 160, "needles grow off the line (" + early + " " + full + ")");
        was = r.shown().get(0);
        m.kicks++;
        VineNodeCheck.play(r, m, 100);
        need(r.shown().size() > n && was == r.shown().get(0), "a kick makes them glint, and they rest");
        VineNodeCheck.play(r, m, 600);
        need(r.shown().size() == n, "for a moment");
        System.exit(VineNodeCheck.fails == 0 ? 0 : 1);
    }
}
