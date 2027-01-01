package org.alchemy.core;

import java.util.Arrays;

/** Stained Glass on one long line while it is drawn and the bass moves its Band: the pen doesn't wait for the glass, which follows it */
public final class LongLineCheck {

    static final int POINTS = 1500;

    static AlcGraphParts.Ink ink() {
        AlcGraphParts.Ink k = GraphRunCheck.ink(POINTS, 7);
        float[][] l = CellTrimCheck.rows(POINTS);
        System.arraycopy(l[0], 0, k.xs, 0, POINTS);
        System.arraycopy(l[1], 0, k.ys, 0, POINTS);
        Arrays.fill(k.ps, 0.6f);
        k.weight = 1;
        k.down = true;
        return k;
    }

    public static void main(String[] args) throws Exception {
        AlcGraph g = AlcGraph.read(AlcGraphBrushes.BUILT_IN.get(args.length > 0 ? args[0] : "Stained Glass"));
        double early = 0, late = 0;
        int changes = 0, frames = 0;
        boolean same = false;
        for (int pass = 0; pass < 2; pass++) {   // (the first warms up)
            AlcGraphLife.background = true;
            AlcGraphParts.Ink k = ink();
            AlcGraphPins pins = new AlcGraphPins();
            SmokeNodeCheck.Song m = new SmokeNodeCheck.Song();
            AlcGraphRun r = new AlcGraphRun(g, k, pins);
            early = late = changes = frames = 0;
            long was = 0;
            int step = pass == 0 ? 15 : 5;
            for (int n = 5; n <= POINTS; n += step, frames++) {
                k.n = n;
                pins.set("p1", Math.round(40 + 12 * (float) Math.sin(n * 0.14)) / 100f);
                long t = System.nanoTime();
                VineNodeCheck.play(r, m, 16);
                double ms = (System.nanoTime() - t) / 1e6;
                if (n > POINTS / 3) {
                    late += ms;
                } else {
                    early += ms;
                }
                long look = n > POINTS * 2 / 3 ? CellCutsCheck.look(r) : 0;
                changes += look != 0 && look != was ? 1 : 0;
                was = look;
                Thread.sleep(Math.max(0, 16 - (long) ms));
            }
            k.down = false;
            pins.set("p1", 0.45f);
            AlcGraphLife.background = false;
            AlcGraphParts.Ink k2 = ink();
            k2.down = false;
            AlcGraphPins pins2 = new AlcGraphPins();
            pins2.set("p1", 0.45f);
            AlcGraphRun sure = new AlcGraphRun(g, k2, pins2);
            m.loud = 0;
            VineNodeCheck.play(sure, m, 16);
            AlcGraphLife.background = true;
            same = false;
            for (int i = 0; i < 200 && !same; i++) {
                VineNodeCheck.play(r, m, 16);
                same = CellCutsCheck.look(r) == CellCutsCheck.look(sure);
                Thread.sleep(10);
            }
        }
        early /= frames / 3.0;
        late /= frames * 2 / 3.0;
        System.out.printf("%.1f ms a frame on the first third of the line, %.1f on the rest; the glass changed %d times on the last third%n", early, late, changes);
        VineNodeCheck.need(late < 8, "the pen doesn't wait for the glass");
        VineNodeCheck.need(changes >= 10, "the glass follows the pen");
        VineNodeCheck.need(same, "once the pen lifts it is the glass of the whole line, as if cut at once");
        System.out.println("(last look " + same + ")");
        System.exit(VineNodeCheck.fails == 0 ? 0 : 1);
    }
}
