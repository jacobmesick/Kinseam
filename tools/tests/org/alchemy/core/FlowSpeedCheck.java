package org.alchemy.core;

/**
 * Kinseam test: the canvas fluid's speed-ups change nothing you can see.
 * - AlcFluid.force (a stroke stirring the water) gives the same push as working out the bell curve
 *   cell by cell.
 * - AlcFlow.advanceAll (strokes moved through the water on several cores) leaves every stroke
 *   exactly where moving them one at a time does.
 * - A live frame takes at most maxSteps steps of catch-up (no slowdown that feeds itself).
 * Prints how long the work takes, one core and several.
 */
public class FlowSpeedCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static final int FLUID = AlcRecipe.indexOf(AlcFlow.SOURCES, "fluid");

    /** a swirling fluid on a 1280 x 720 canvas, like a show's, at Medium */
    static AlcFluid water() {
        AlcFluid f = new AlcFluid(1280, 720, 96);
        f.curl = 70;
        f.thickness = 40;
        java.util.Random r = new java.util.Random(3);
        for (int k = 0; k < 60; k++) {
            f.stir(80 + r.nextFloat() * 1120, 80 + r.nextFloat() * 560, (r.nextFloat() - 0.5f) * 900, (r.nextFloat() - 0.5f) * 900, 50, 0.8f);
        }
        for (int k = 0; k < 30; k++) {
            f.step();
        }
        return f;
    }

    /** n wavy Tide Ink strokes in the water */
    static AlcFlow.State[] strokes(int n, AlcFlow.Params[] ps, AlcFluid f) {
        AlcFlow.State[] ss = new AlcFlow.State[n];
        java.util.Random r = new java.util.Random(11);
        for (int k = 0; k < n; k++) {
            AlcFlow.Params p = new AlcFlow.Params();
            p.source = FLUID;
            p.strength = 60;
            p.size = 180;
            p.flowTime = 60;
            p.edge = true;
            p.w = 1280;
            p.h = 720;
            p.seed = k;
            p.fluid = f;
            p.inkHalf = 3;
            int pts = 160;
            float[] xs = new float[pts], ys = new float[pts];
            float y0 = 60 + r.nextFloat() * 600, ph = r.nextFloat() * 6;
            for (int i = 0; i < pts; i++) {
                xs[i] = 60 + 1160f * i / (pts - 1);
                ys[i] = y0 + 20 * (float) Math.sin(i / 12.0 + ph);
            }
            ps[k] = p;
            ss[k] = new AlcFlow.State(xs, ys, pts, p);
        }
        return ss;
    }

    static boolean same(AlcFlow.State a, AlcFlow.State b) {
        return java.util.Arrays.equals(a.dx, b.dx) && java.util.Arrays.equals(a.dy, b.dy) && a.ms == b.ms && a.done == b.done;
    }

    public static void main(String[] args) {
        // 1. the push of a stroke stirring the water: separable bell curve = cell by cell
        AlcFluid f = new AlcFluid(1280, 720, 96);
        float[][] at = {{640, 360, 72}, {5, 5, 72}, {1275, 700, 40}, {300.7f, 222.2f, 13}, {900, 100, 200}};
        double worst = 0;
        for (float[] q : at) {
            f.force(q[0], q[1], 30, -20, q[2]);
        }
        float[] gu = f.pushes(true), gv = f.pushes(false);
        float[] ru = new float[gu.length], rv = new float[gv.length];
        for (float[] q : at) {
            // the old way, written out: exp() at every cell within 1.5 radii
            float rr = Math.max(f.cell, q[2]);
            int ci = (int) (q[0] / f.cell) + 1, cj = (int) (q[1] / f.cell) + 1, reach = (int) Math.ceil(rr * 1.5f / f.cell);
            for (int j = Math.max(1, cj - reach); j <= Math.min(f.ny, cj + reach); j++) {
                for (int i = Math.max(1, ci - reach); i <= Math.min(f.nx, ci + reach); i++) {
                    float dx = (i - 0.5f) * f.cell - q[0], dy = (j - 0.5f) * f.cell - q[1];
                    float k = (float) Math.exp(-(dx * dx + dy * dy) / (rr * rr));
                    if (k > 1e-4f) {
                        int c = i + (f.nx + 2) * j;
                        ru[c] += 30 * k;
                        rv[c] += -20 * k;
                    }
                }
            }
        }
        double total = 0;
        for (int c = 0; c < gu.length; c++) {
            worst = Math.max(worst, Math.max(Math.abs(gu[c] - ru[c]), Math.abs(gv[c] - rv[c])));
            total += Math.abs(ru[c]) + Math.abs(rv[c]);
        }
        need(total > 100 && worst < 0.01, "a stroke's push on the water is the same as cell by cell: largest difference " + worst + " (of pushes up to 30)");

        // 2. strokes moved on several cores end exactly where one at a time leaves them
        int n = 48;
        AlcFluid w1 = water(), w2 = water();
        AlcFlow.Params[] p1 = new AlcFlow.Params[n], p2 = new AlcFlow.Params[n];
        AlcFlow.State[] s1 = strokes(n, p1, w1), s2 = strokes(n, p2, w2);
        double[] to = new double[n];
        int oldCores = AlcParallel.getCores();
        AlcParallel.setCores(Math.max(2, AlcParallel.maxCores()));
        boolean allSame = true, anyMoved = false;
        long serialNs = 0, parallelNs = 0;
        for (int step = 1; step <= 60; step++) {
            w1.step();
            w2.step();
            java.util.Arrays.fill(to, step * AlcFluid.STEP_MS);
            long t0 = System.nanoTime();
            for (int k = 0; k < n; k++) {
                anyMoved |= AlcFlow.advance(s1[k], p1[k], to[k]);
            }
            long t1 = System.nanoTime();
            boolean[] moved = AlcFlow.advanceAll(s2, p2, to, Integer.MAX_VALUE);
            long t2 = System.nanoTime();
            if (step > 10) {   // after the warm-up
                serialNs += t1 - t0;
                parallelNs += t2 - t1;
            }
            for (int k = 0; k < n; k++) {
                allSame &= same(s1[k], s2[k]);
            }
            allSame &= moved.length == n;
        }
        need(anyMoved, "the strokes move in the water");
        need(allSame, n + " strokes moved on " + AlcParallel.getCores() + " cores end exactly where one at a time leaves them, every step of a second");
        System.out.println(String.format("     moving %d strokes a water step: one core %.2f ms, %d cores %.2f ms", n, serialNs / 50 / 1e6,
                AlcParallel.getCores(), parallelNs / 50 / 1e6));
        AlcParallel.setCores(1);
        AlcFlow.State[] s3 = strokes(n, new AlcFlow.Params[n], w1);
        AlcFlow.Params[] p3 = new AlcFlow.Params[n];
        s3 = strokes(n, p3, w1);
        java.util.Arrays.fill(to, AlcFluid.STEP_MS);
        AlcFlow.advanceAll(s3, p3, to, Integer.MAX_VALUE);
        need(s3[0].ms > 0, "with Cores at 1 they are moved on the calling thread");
        AlcParallel.setCores(oldCores);

        // 3. catch-up is capped for a live frame
        AlcFluid w3 = water();
        AlcFlow.Params[] p4 = new AlcFlow.Params[1];
        AlcFlow.State[] s4 = strokes(1, p4, w3);
        AlcFlow.advanceAll(s4, p4, new double[]{2000}, 4);
        need(Math.abs(s4[0].ms - 2000) < 1e-6, "after a 2 s gap the stroke's clock is up to date: " + s4[0].ms);
        double moved4 = 0;
        for (int i = 0; i < s4[0].dx.length; i++) {
            moved4 = Math.max(moved4, Math.hypot(s4[0].dx[i], s4[0].dy[i]));
        }
        AlcFlow.Params[] p5 = new AlcFlow.Params[1];
        AlcFlow.State[] s5 = strokes(1, p5, w3);
        AlcFlow.advance(s5[0], p5[0], 4 * AlcFlow.STEP_MS);
        double moved5 = 0;
        for (int i = 0; i < s5[0].dx.length; i++) {
            moved5 = Math.max(moved5, Math.hypot(s5[0].dx[i], s5[0].dy[i]));
        }
        need(moved4 > 0 && Math.abs(moved4 - moved5) < 1e-4, "but it moved only 4 steps' worth (" + moved4 + " px), not 2 s worth");
        AlcFlow.State[] s6 = strokes(1, new AlcFlow.Params[1], w3);
        AlcFlow.Params[] p6 = new AlcFlow.Params[1];
        s6 = strokes(1, p6, w3);
        AlcFlow.advance(s6[0], p6[0], 1000);
        need(Math.abs(s6[0].ms - 1000) < 1e-6, "advance without a cap still works through the whole gap (saving, tests)");

        System.out.println(fails == 0 ? "FLOW SPEED CHECKS OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
