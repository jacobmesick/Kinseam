package org.alchemy.core;

import java.awt.geom.Rectangle2D;

/** Spectrum teeth and Sound wave: what Frequency Comb nodes and Oscilloscope Ribbon nodes are made of */
public final class SoundNodeCheck {

    static void need(boolean ok, String what) {
        VineNodeCheck.need(ok, what);
    }

    /** one tone, and a wave the check sets */
    static final class Tone extends GraphRunCheck.Fake {

        float at = 440, loud = 1;
        float[] wave;

        @Override
        public float range(float lo, float hi) {
            return lo <= at && at < hi ? loud : 0;
        }

        @Override
        public float[] wave() {
            return wave;
        }
    }

    static AlcGraphRun run(String more) {
        AlcGraph g = AlcGraph.read("nodebrush = 1\nnode out brush 0 0\nnode pen pen 0 0\nnode l layer 0 0\nwire l.o -> out.1\n" + more);
        need(g.problems().isEmpty(), "reads " + g.problems());
        AlcGraphParts.Ink k = GraphRunCheck.ink(100, 7);
        for (int i = 0; i < 100; i++) {
            k.xs[i] = 100 + i * 4;
            k.ys[i] = 200;
        }
        k.weight = 1;
        return new AlcGraphRun(g, k, new AlcGraphPins());
    }

    static Rectangle2D box(AlcGraphRun r) {
        return r.shown().get(0).path.getBounds2D();
    }

    static boolean near(double a, double b) {
        return Math.abs(a - b) < 1;
    }

    public static void main(String[] args) throws Exception {
        for (String b : new String[]{"Frequency Comb nodes", "Oscilloscope Ribbon nodes"}) {
            AlcGraph g = AlcGraph.read(AlcGraphBrushes.BUILT_IN.get(b));
            need(g.kept.isEmpty() && g.problems().isEmpty(), b + " reads without a word " + g.kept + g.problems());
        }
        Tone m = new Tone();
        String teeth = "node t teeth 0 0\nwire pen.o -> t.a\nwire t.o -> l.a\nset t.height = 100\nset t.tilt = 0\nset t.spacing = 10\n";
        AlcGraphRun r = run(teeth);
        VineNodeCheck.play(r, m, 32);
        Rectangle2D b = box(r);
        need(near(b.getHeight(), 100) && near(b.getMaxY(), 200), "the tone that sounds stands up to its height, on one side (" + b + ")");
        need(near(r.shown().get(0).width, 1), "drawn with the toolbar's line");
        m.loud = 0;
        VineNodeCheck.play(r, m, 32);
        double soon = box(r).getHeight();
        need(soon < 95 && soon > 40, "it falls back slowly (" + soon + ")");
        VineNodeCheck.play(r, m, 3000);
        need(box(r).getHeight() < 3, "and all the way");
        m.loud = 1;
        r = run(teeth + "set t.side = both\n");
        VineNodeCheck.play(r, m, 32);
        need(near(box(r).getHeight(), 200), "on both sides");
        r = run(teeth + "set t.as = skyline\n");
        VineNodeCheck.play(r, m, 32);
        need(Float.isNaN(r.shown().get(0).width) && near(box(r).getHeight(), 100), "a skyline is one filled shape");

        String wave = "node w soundwave 0 0\nwire pen.o -> w.a\nwire w.o -> l.a\nset w.height = 100\nset w.smooth = 0\n";
        r = run(wave);
        VineNodeCheck.play(r, m, 32);
        need(box(r).getHeight() < 0.1, "silence is a flat line");
        m.wave = new float[1024];
        for (int i = 0; i < 1024; i++) {
            m.wave[i] = (float) Math.sin(i / 20.0);
        }
        VineNodeCheck.play(r, m, 32);
        Rectangle2D first = box(r);
        need(near(first.getHeight(), 200) && r.op("w").paths.length == 1, "a full wave swings its height either way (" + first + ")");
        AlcGraphParts.Path p = r.op("w").paths[0];
        float at = p.ys[p.n / 3];
        for (int i = 0; i < 1024; i++) {
            m.wave[i] = (float) Math.sin((i + 37) / 20.0);
        }
        VineNodeCheck.play(r, m, 32);
        need(Math.abs(r.op("w").paths[0].ys[p.n / 3] - at) < 8, "and stands still as the sound runs on");
        r = run(wave + "set w.as = a band\n");
        VineNodeCheck.play(r, m, 32);
        need(Float.isNaN(r.shown().get(0).width) && near(box(r).getHeight(), 201), "as a band it is filled, both ways");
        AlcGraphParts.Music f = new GraphRunCheck.Fake();
        need(f.range(20, 60) > f.range(10000, 16000) && AlcGraphParts.Music.place(20000, 32) == 31, "music that knows only its bands knows tones by them");
        System.exit(VineNodeCheck.fails == 0 ? 0 : 1);
    }
}
