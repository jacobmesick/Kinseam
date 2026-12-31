package org.alchemy.core;

import java.awt.geom.GeneralPath;

/** Turntable, Straight runs and Cutter: what Spin Shapes nodes is made of */
public final class SpinNodeCheck {

    static boolean gone;

    static void need(boolean ok, String what) {
        VineNodeCheck.need(ok, what);
    }

    static AlcGraphParts.Ink square(float x, float y, float half, AlcGraphSpin.Table t) {
        AlcGraphParts.Ink k = GraphRunCheck.ink(5, 9);
        float[] dx = {-1, 1, 1, -1, -1}, dy = {-1, -1, 1, 1, -1};
        for (int i = 0; i < 5; i++) {
            k.xs[i] = x + dx[i] * half;
            k.ys[i] = y + dy[i] * half;
        }
        k.cuts = t;
        k.scale = 1;
        return k;
    }

    static final String CUT = "nodebrush = 1\nnode out brush 0 0\nnode pen pen 0 0\nnode d drawnline 0 0\nset d.as = filled\nset d.corners = straight\nwire pen.o -> d.a\nnode k cutter 0 0\nwire d.o -> k.a\n"
            + "node l layer 0 0\nwire k.o -> l.a\nwire l.o -> out.1\nnode m layer 0 0\nwire k.edge -> m.a\nwire m.o -> out.2\n";

    static AlcGraphRun one(AlcGraphParts.Ink k, boolean cuts) {
        return new AlcGraphRun(AlcGraph.read(CUT + "set k.cuts = " + (cuts ? 100 : 0) + "\n"), k, new AlcGraphPins());
    }

    public static void main(String[] args) throws Exception {
        GraphRunCheck.Fake quiet = FieldNodeCheck.quiet().set("Bass", 0);
        AlcGraph g = AlcGraph.read(AlcGraphBrushes.BUILT_IN.get("Spin Shapes nodes"));
        need(g.kept.isEmpty() && g.problems().isEmpty(), "Spin Shapes nodes reads without a word " + g.kept + g.problems());
        AlcGraphRun r = new AlcGraphRun(g, GraphRunCheck.ink(40, 7), new AlcGraphPins());
        VineNodeCheck.play(r, quiet, 200);
        need(r.shown().size() == 2, "a stroke and its outline (" + r.shown().size() + ")");

        AlcGraphSpin.Table t = new AlcGraphSpin.Table();
        AlcGraphRun paint = one(square(300, 300, 100, t), false);
        AlcGraphParts.Ink kc = square(350, 300, 20, t), kl = square(300, 300, 100, t);
        kc.here = new AlcGraphLand.Here() {

            public boolean here() {
                return !gone;
            }
        };
        AlcGraphRun cut = one(kc, true), later = one(kl, false);
        for (int i = 0; i < 3; i++) {
            GraphRunCheck.frame(paint, quiet, 100);
            GraphRunCheck.frame(cut, quiet, 100);
            GraphRunCheck.frame(later, quiet, 100);
        }
        GeneralPath p = VineNodeCheck.of(paint.shown(), 0).path;
        need(!p.contains(350, 300) && p.contains(250, 300) && p.contains(380, 300), "a hole where the cutter is, paint round it");
        need(VineNodeCheck.of(cut.shown(), 0) == null && VineNodeCheck.of(cut.shown(), 1) != null, "the cutter is only a line");
        need(VineNodeCheck.of(later.shown(), 0).path.contains(350, 300), "strokes drawn after it are whole");
        need(VineNodeCheck.of(paint.shown(), 1).path.getBounds2D().getWidth() > 195, "the line goes round what is left");
        gone = true;
        for (int i = 0; i < 3; i++) {
            GraphRunCheck.frame(paint, quiet, 100);
        }
        need(VineNodeCheck.of(paint.shown(), 0).path.contains(350, 300), "undo the cutter: the hole closes");

        r = GraphRunCheck.run("node t turntable 0 0\nset t.slow = 90\nset t.fast = 90\nset t.react = 0\nset t.ways = clockwise\nwire pen.o -> t.a\nnode d drawnline 0 0\nwire t.o -> d.a\nnode l layer 0 0\nwire d.o -> l.a\nwire l.o -> out.1\n");
        GraphRunCheck.frame(r, quiet, 100);
        AlcGraphParts.Path a = r.op("t").paths[0];
        double x = a.xs[0] - r.ink.cx, y = a.ys[0] - r.ink.cy, before = Math.atan2(y, x), far = Math.hypot(x, y);
        VineNodeCheck.play(r, quiet, 512);
        a = r.op("t").paths[0];
        x = a.xs[0] - r.ink.cx;
        y = a.ys[0] - r.ink.cy;
        double by = Math.toDegrees(Math.atan2(y, x) - before);
        need(Math.abs(Math.hypot(x, y) - far) < 0.1 && Math.abs((by + 360) % 360 - 46) < 5, "it turns about the middle, 90 degrees a second (" + by + " in half a second)");

        r = GraphRunCheck.run("node t runs 0 0\nwire pen.o -> t.a\nnode d drawnline 0 0\nwire t.o -> d.a\nnode l layer 0 0\nwire d.o -> l.a\nwire l.o -> out.1\n");
        VineNodeCheck.play(r, quiet, 32);
        a = r.op("t").paths[0];
        int straight = 0;
        for (int i = 1; i < a.n; i++) {
            double w = Math.toDegrees(Math.atan2(a.ys[i] - a.ys[i - 1], a.xs[i] - a.xs[i - 1])) / 45;
            straight += Math.abs(w - Math.rint(w)) < 0.02 ? 1 : 0;
        }
        need(straight > a.n * 0.7, "straight runs along, across and slantwise (" + straight + " of " + a.n + ")");
        System.exit(VineNodeCheck.fails == 0 ? 0 : 1);
    }
}
