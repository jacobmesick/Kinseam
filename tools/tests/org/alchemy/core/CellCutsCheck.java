package org.alchemy.core;

import java.awt.geom.PathIterator;

/** Stained Glass while the bass moves its Band: the same glass as when it is cut afresh every time, but each width is cut once */
public final class CellCutsCheck {

    static AlcGraphPins pins;

    static AlcGraphRun glass() {
        AlcGraphParts.Ink k = GraphRunCheck.ink(200, 7);
        for (int i = 0; i < 200; i++) {
            k.xs[i] = 100 + i * 4;
            k.ys[i] = 400 + (float) Math.sin(i * 0.06) * 150;
        }
        k.weight = 1;
        pins = new AlcGraphPins();
        return new AlcGraphRun(AlcGraph.read(AlcGraphBrushes.BUILT_IN.get("Stained Glass")), k, pins);
    }

    /** all it draws: every corner, colour and opacity */
    static long look(AlcGraphRun r) {
        long h = 17;
        float[] c = new float[6];
        for (AlcGraphRun.Piece p : r.shown()) {
            h = h * 31 + p.alpha;
            h = h * 31 + (p.colour == null ? 0 : p.colour.getRGB());
            for (PathIterator i = p.path.getPathIterator(null); !i.isDone(); i.next()) {
                h = h * 31 + i.currentSegment(c);
                h = h * 31 + Float.floatToIntBits(c[0]);
                h = h * 31 + Float.floatToIntBits(c[1]);
            }
        }
        return h;
    }

    static long[] play(boolean remember, long[] cuts, double[] ms) {
        AlcGraphLife.background = false;
        AlcGraphLife.remember = remember;
        GraphRunCheck.now = 1000;   // (the same clock each time)
        AlcGraphRun r = glass();
        SmokeNodeCheck.Song m = new SmokeNodeCheck.Song();
        long[] looks = new long[180];
        long c0 = AlcGraphLife.CUTS.get(), t0 = System.nanoTime();
        for (int i = 0; i < looks.length; i++) {
            m.loud = 0.5f + 0.4f * (float) Math.sin(i * 0.37);
            m.kicks += i % 23 == 5 ? 1 : 0;
            m.hats += i % 11 == 3 ? 1 : 0;
            pins.set("p1", Math.round(40 + 12 * (float) Math.sin(i * 0.7)) / 100f);
            VineNodeCheck.play(r, m, 16);
            looks[i] = look(r);
        }
        ms[0] = (System.nanoTime() - t0) / 1e6 / looks.length;
        cuts[0] = AlcGraphLife.CUTS.get() - c0;
        AlcGraphLife.remember = true;
        return looks;
    }

    public static void main(String[] args) throws Exception {
        long[] a = {0}, b = {0};
        double[] x = {0}, y = {0};
        play(false, a, x);   // (warm)
        long[] afresh = play(false, a, x), twice = play(false, a, x), kept = play(true, b, y);
        VineNodeCheck.need(java.util.Arrays.equals(afresh, twice), "(two runs as it was look the same)");
        VineNodeCheck.need(new java.util.HashSet<Long>(java.util.Arrays.asList(box(afresh))).size() > 100, "the glass moves with the music");
        VineNodeCheck.need(java.util.Arrays.equals(afresh, kept), "every frame looks the same, to the last corner and colour");
        VineNodeCheck.need(a[0] > 150 && b[0] <= 25, "each width is cut once: " + b[0] + " cuts in 180 frames, " + a[0] + " before");
        // behind the scenes: the drawing doesn't wait, and the glass gets there
        AlcGraphLife.background = true;
        GraphRunCheck.now = 1000;
        AlcGraphRun r = glass(), sure = null;
        SmokeNodeCheck.Song m = new SmokeNodeCheck.Song();
        m.loud = 0;
        VineNodeCheck.play(r, m, 16);
        long first = look(r);
        pins.set("p1", 0.62f);
        VineNodeCheck.play(r, m, 16);
        VineNodeCheck.need(look(r) == first, "a new width: the glass there stays while it is cut");
        for (int i = 0; i < 100 && look(r) == first; i++) {
            Thread.sleep(10);
            VineNodeCheck.play(r, m, 16);
        }
        AlcGraphLife.background = false;
        sure = glass();
        pins.set("p1", 0.62f);
        VineNodeCheck.play(sure, m, 16);
        VineNodeCheck.need(look(r) != first && look(r) == look(sure), "then it is the glass of that width, as if cut at once");
        System.out.printf("%.2f ms a frame before, %.2f now%n", x[0], y[0]);
        System.exit(VineNodeCheck.fails == 0 ? 0 : 1);
    }

    static Long[] box(long[] l) {
        Long[] o = new Long[l.length];
        for (int i = 0; i < o.length; i++) {
            o[i] = l[i];
        }
        return o;
    }
}
