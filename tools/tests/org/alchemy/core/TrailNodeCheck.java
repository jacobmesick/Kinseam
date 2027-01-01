package org.alchemy.core;

import java.util.ArrayList;
import java.util.List;

/** Strokes back, Speed stretch and Line or shape: what Gradient Trail nodes and Line nodes are made of */
public final class TrailNodeCheck {

    static final boolean[] GONE = new boolean[40];

    static void need(boolean ok, String what) {
        VineNodeCheck.need(ok, what);
    }

    static AlcGraphRun stroke(AlcGraph g, AlcGraphTrail.Row row, final int i) {
        AlcGraphParts.Ink k = GraphRunCheck.ink(40, 7 + i);
        k.row = row;
        k.here = new AlcGraphLand.Here() {

            public boolean here() {
                return !GONE[i];
            }
        };
        return new AlcGraphRun(g, k, new AlcGraphPins());
    }

    static int alpha(AlcGraphRun r) {
        AlcGraphRun.Piece p = VineNodeCheck.of(r.shown(), 0);
        return p == null ? 0 : p.alpha;
    }

    public static void main(String[] args) throws Exception {
        GraphRunCheck.Fake quiet = FieldNodeCheck.quiet().set("Bass", 0);
        AlcGraph g = AlcGraph.read(AlcGraphBrushes.BUILT_IN.get("Gradient Trail nodes"));
        need(g.kept.isEmpty() && g.problems().isEmpty(), "Gradient Trail nodes reads without a word " + g.kept + g.problems());
        AlcGraphTrail.Row row = new AlcGraphTrail.Row();
        List<AlcGraphRun> all = new ArrayList<AlcGraphRun>();
        for (int i = 0; i < 30; i++) {
            all.add(stroke(g, row, i));
        }
        for (int k = 0; k < 3; k++) {
            for (AlcGraphRun r : all) {
                GraphRunCheck.frame(r, quiet, 100);
            }
        }
        java.awt.Color first = VineNodeCheck.of(all.get(29).shown(), 0).colour, old = VineNodeCheck.of(all.get(5).shown(), 0).colour, half = VineNodeCheck.of(all.get(17).shown(), 0).colour;
        need(first.getRGB() == all.get(29).ink.c1.getRGB(), "the newest is in Primary " + first);
        need(old.getRGB() == all.get(5).ink.c2.getRGB(), "the last of the trail in Secondary " + old);
        need(half.getRed() == 0x90, "and halfway halfway " + half);
        need(alpha(all.get(29)) == 255 && alpha(all.get(9)) == 255 && alpha(all.get(7)) == 153 && alpha(all.get(5)) == 51 && alpha(all.get(4)) == 0, "the oldest five fade out " + alpha(all.get(9)) + " " + alpha(all.get(7)) + " " + alpha(all.get(5)) + " " + alpha(all.get(4)));
        GONE[29] = GONE[28] = true;
        for (int k = 0; k < 2; k++) {
            for (AlcGraphRun r : all) {
                GraphRunCheck.frame(r, quiet, 100);
            }
        }
        need(alpha(all.get(4)) > 0 && VineNodeCheck.of(all.get(27).shown(), 0).colour.getRGB() == first.getRGB(), "two undone: the trail moves back");

        AlcGraphRun r = GraphRunCheck.run("node s strokesback 0 0\nset s.bpm = 300\nset s.length = 6\nnode v lines 0 0\nwire pen.o -> v.a\nnode l layer 0 0\nset l.c1 = #000000\nset l.c2 = #ffffff\nwire s.o -> l.c\nwire v.o -> l.a\nwire l.o -> out.1\n");
        VineNodeCheck.play(r, quiet, 32);
        int was = VineNodeCheck.of(r.shown(), 0).colour.getRed();
        VineNodeCheck.play(r, quiet, 1200);
        need(was < 30 && VineNodeCheck.of(r.shown(), 0).colour.getRed() > 240, "Steps a minute: it grows older by itself");

        String line = "node d drawnline 0 0\nset d.weight = 200\nwire pen.o -> d.a\nnode l layer 0 0\nwire d.o -> l.a\nwire l.o -> out.1\n";
        r = GraphRunCheck.run(line);
        r.ink.weight = 3;
        VineNodeCheck.play(r, quiet, 32);
        need(VineNodeCheck.of(r.shown(), 0).width == 6, "a line of the toolbar's weight, twice over (" + VineNodeCheck.of(r.shown(), 0).width + ")");
        r = GraphRunCheck.run(line);
        r.ink.filled = true;
        VineNodeCheck.play(r, quiet, 32);
        need(Float.isNaN(VineNodeCheck.of(r.shown(), 0).width), "or filled, when it says Fill");
        r = GraphRunCheck.run(line + "node a src-along 0 0\nwire a.o -> l.c\n");
        VineNodeCheck.play(r, quiet, 32);
        need(r.shown().size() == 8, "a colour that runs along cuts it up (" + r.shown().size() + ")");
        double gap = 0;
        for (int i = 1; i < 8; i++) {   // each part starts where the one before stopped
            double[] at = new double[6];
            r.shown().get(i).path.getPathIterator(null).currentSegment(at);
            java.awt.geom.Point2D end = r.shown().get(i - 1).path.getCurrentPoint();
            gap = Math.max(gap, Math.hypot(at[0] - end.getX(), at[1] - end.getY()));
        }
        need(gap < 0.01, "without gaps (" + gap + ")");
        AlcGraphParts.Ink tap = GraphRunCheck.ink(1, 5);
        r = new AlcGraphRun(AlcGraph.read(AlcGraphBrushes.BUILT_IN.get("Line nodes")), tap, new AlcGraphPins());
        VineNodeCheck.play(r, quiet, 32);
        need(r.shown().size() == 1 && r.shown().get(0).path.getBounds2D().getWidth() > 0, "Line nodes: a tap makes a dot");

        AlcGraphParts.Ink fast = GraphRunCheck.ink(101, 3);
        for (int i = 0; i < 101; i++) {   // 1 px a ms, straight to the right
            fast.xs[i] = 100 + i * 4;
            fast.ys[i] = 200;
            fast.ts[i] = i * 4;
        }
        r = new AlcGraphRun(AlcGraph.read("nodebrush = 1\nnode out brush 0 0\nnode pen pen 0 0\n" + ("node s stretch 0 0\nwire pen.o -> s.a\n" + line.replace("pen.o", "s.o"))), fast, new AlcGraphPins());
        VineNodeCheck.play(r, quiet, 32);
        double far = r.shown().get(0).path.getBounds2D().getMaxX() - 500;
        need(Math.abs(far - 8 * 0.5 * 15) < 1, "Stretch: as the old brush with a tablet that reports every 8 ms (" + far + ")");
        System.exit(VineNodeCheck.fails == 0 ? 0 : 1);
    }
}
