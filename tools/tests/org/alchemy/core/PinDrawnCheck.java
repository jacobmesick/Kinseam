package org.alchemy.core;

import java.awt.geom.Rectangle2D;

/** What MIDI Brush nodes is made of: pins read as the line is drawn, a line that swells, and a shake that scribbles */
public final class PinDrawnCheck {

    static AlcGraphRun run(String nodes, boolean filled) {
        AlcGraph g = AlcGraph.read("nodebrush = 1\nnode out brush 0 0\nnode pen pen 0 0\nnode l layer 0 0\nwire l.o -> out.1\nnode d drawnline 0 0\nwire d.o -> l.a\n" + nodes);
        VineNodeCheck.need(g.problems().isEmpty(), "reads " + g.problems());
        AlcGraphParts.Ink k = GraphRunCheck.ink(100, 7);
        for (int i = 0; i < 100; i++) {
            k.xs[i] = 100 + i * 4;
            k.ys[i] = 200;
        }
        k.filled = filled;
        for (String pin : AlcGraphRun.drawnPins(g).keySet()) {
            float[] v = new float[100];
            for (int i = 0; i < 100; i++) {
                v[i] = i < 50 ? 0.5f : 1;
            }
            k.drawn.put(pin, v);
        }
        return new AlcGraphRun(g, k, new AlcGraphPins());
    }

    static double tall(AlcGraphRun r, double x) {
        double h = 0;
        for (AlcGraphRun.Piece p : r.shown()) {
            java.awt.geom.Area a = new java.awt.geom.Area(p.path);
            a.intersect(new java.awt.geom.Area(new Rectangle2D.Double(x, 0, 1, 400)));
            h = Math.max(h, a.getBounds2D().getHeight());
        }
        return h;
    }

    static Rectangle2D box(AlcGraphRun r) {
        return r.shown().get(0).path.getBounds2D();
    }

    public static void main(String[] args) throws Exception {
        AlcGraph g = AlcGraph.read(AlcGraphBrushes.BUILT_IN.get("MIDI Brush nodes"));
        VineNodeCheck.need(g.kept.isEmpty() && g.problems().isEmpty(), "MIDI Brush nodes reads without a word " + g.kept + g.problems());
        VineNodeCheck.need(AlcGraphRun.drawnPins(g).size() == 5, "five of its pins are read as the line is drawn");
        GraphRunCheck.Fake m = FieldNodeCheck.quiet();
        String pin = "wire pen.o -> d.a\nset d.size = 20\nnode p pin 0 0\nset p.affects = drawn\nwire p.o -> d.size\n";
        AlcGraphRun r = run(pin, false);
        VineNodeCheck.play(r, m, 32);
        VineNodeCheck.need(Math.abs(tall(r, 150) - 10) < 0.5 && Math.abs(tall(r, 450) - 20) < 0.5, "the line is as thick as the pin stood there (" + tall(r, 150) + ", " + tall(r, 450) + ")");
        VineNodeCheck.need(box(r).getX() < 97 && box(r).getMaxX() > 505, "with round ends");
        r = run("wire pen.o -> d.a\nset d.size = 20\n", false);
        VineNodeCheck.play(r, m, 32);
        VineNodeCheck.need(r.shown().size() == 1 && r.shown().get(0).width == 20, "one size all along: a plain line of it");
        r = run(pin, true);
        VineNodeCheck.play(r, m, 32);
        VineNodeCheck.need(Float.isNaN(r.shown().get(0).width), "with the toolbar on Fill, a shape");

        r = run("node j jitter 0 0\nset j.jitter = 20\nset j.bumps = 6\nwire pen.o -> j.a\nwire j.o -> d.a\n", false);
        VineNodeCheck.play(r, m, 32);
        AlcGraphParts.Path a = r.op("j").paths[0];
        boolean back = false;
        for (int i = 1; i < a.n; i++) {
            back |= a.xs[i] < a.xs[i - 1];
        }
        VineNodeCheck.need(!back && box(r).getHeight() > 8, "without Loops it shakes sideways only");
        r = run("node j jitter 0 0\nset j.jitter = 20\nset j.bumps = 6\nset j.loops = 100\nwire pen.o -> j.a\nwire j.o -> d.a\n", false);
        VineNodeCheck.play(r, m, 32);
        a = r.op("j").paths[0];
        for (int i = 1; i < a.n; i++) {
            back |= a.xs[i] < a.xs[i - 1];
        }
        VineNodeCheck.need(back, "with Loops it runs back over itself");
        System.exit(VineNodeCheck.fails == 0 ? 0 : 1);
    }
}
