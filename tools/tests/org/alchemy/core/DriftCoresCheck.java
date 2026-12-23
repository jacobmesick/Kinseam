package org.alchemy.core;

import java.awt.BasicStroke;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.util.ArrayList;
import java.util.List;

/**
 * Kinseam test: Driftwood pieces bump side by side on the cores (the same result as on one core,
 * to the bit), and a fast piece bumps with every other particle (it is moving: nobody can see the
 * difference), back to all of them once it slows.
 */
public class DriftCoresCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static Shape stroked(Shape s, float w) {
        return new BasicStroke(w, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND).createStrokedShape(s);
    }

    /** the example Leaf as Brush Lab hands it over: halo outline 16, fill, rim outline 4 */
    static AlcDrift.Body leaf(float x, float y) {
        Ellipse2D.Float e = new Ellipse2D.Float(x, y, 50, 80);
        List<Shape> out = new ArrayList<Shape>();
        out.add(stroked(e, 16));
        out.add(e);
        out.add(stroked(e, 4));
        return AlcDrift.body(out, 10, 90, 40);
    }

    /** 216 leaves in rows, each just touching its neighbours, all moving a little */
    static List<AlcDrift.Body> pile() {
        List<AlcDrift.Body> l = new ArrayList<AlcDrift.Body>();
        for (int k = 0; k < 216; k++) {
            AlcDrift.Body b = leaf(20 + (k % 18) * 62, 20 + (k / 18) * 92);
            b.vx = 30 * (float) Math.sin(k * 1.3);
            b.vy = 30 * (float) Math.cos(k * 0.7);
            b.w = 0.5f * (float) Math.sin(k * 2.1);
            l.add(b);
        }
        return l;
    }

    /** a gentle swirl of water */
    static final AlcDrift.Current SWIRL = new AlcDrift.Current() {

        public void velocity(float x, float y, float[] out) {
            out[0] = 40 * (float) Math.sin(y / 120);
            out[1] = 40 * (float) Math.cos(x / 150);
        }
    };

    static float[] run(int cores, int steps) {
        AlcParallel.setCores(cores);
        List<AlcDrift.Body> p = pile();
        for (int s = 0; s < steps; s++) {
            AlcDrift.step(p, SWIRL, null, true, 1280, 1200, 1 / 60f);
        }
        float[] st = new float[p.size() * 6];
        for (int i = 0; i < p.size(); i++) {
            AlcDrift.Body b = p.get(i);
            st[i * 6] = b.cx;
            st[i * 6 + 1] = b.cy;
            st[i * 6 + 2] = b.angle;
            st[i * 6 + 3] = b.vx;
            st[i * 6 + 4] = b.vy;
            st[i * 6 + 5] = b.w;
        }
        return st;
    }

    static double bestMs(int cores) {
        AlcParallel.setCores(cores);
        List<AlcDrift.Body> p = pile();
        long best = Long.MAX_VALUE;
        for (int s = 0; s < 30; s++) {
            long t0 = System.nanoTime();
            AlcDrift.step(p, SWIRL, null, true, 1280, 1200, 1 / 60f);
            best = Math.min(best, System.nanoTime() - t0);
        }
        return best / 1e6;
    }

    /** the closest two particles of a and b come, px */
    static float gap(AlcDrift.Body a, AlcDrift.Body b) {
        float[] p = new float[2], q = new float[2];
        float best = Float.MAX_VALUE;
        for (int i = 0; i < a.count(); i++) {
            a.particle(i, p);
            for (int j = 0; j < b.count(); j++) {
                b.particle(j, q);
                best = Math.min(best, (float) Math.hypot(p[0] - q[0], p[1] - q[1]));
            }
        }
        return best;
    }

    public static void main(String[] args) {
        int was = AlcParallel.getCores(), most = AlcParallel.maxCores();
        try {
            int many = Math.max(2, most);
            float[] one = run(1, 40), lots = run(many, 40);
            boolean same = java.util.Arrays.equals(one, lots);
            need(same, "216 leaves, 40 steps: on " + many + " cores the same to the bit as on 1");

            // a fast leaf bumps with every other particle; a slow one with all of them
            AlcParallel.setCores(1);
            AlcDrift.Body a = leaf(100, 100), b = leaf(164, 100);
            List<AlcDrift.Body> two = new ArrayList<AlcDrift.Body>();
            two.add(a);
            two.add(b);
            AlcDrift.step(two, null, null, false, 2000, 2000, 1 / 60f);
            need(AlcDrift.lastHashed == a.count() + b.count(), "two slow leaves touching: all their particles bump ("
                    + AlcDrift.lastHashed + " of " + (a.count() + b.count()) + ")");
            a.vx = -400;   // moving off: only it is fast
            AlcDrift.step(two, null, null, false, 2000, 2000, 1 / 60f);
            int half = (a.count() + 1) / 2 + b.count();
            need(AlcDrift.lastHashed == half, "one of them fast: it bumps with every other particle ("
                    + AlcDrift.lastHashed + ", want " + half + ")");

            // and a fast leaf thrown at a still one still stops at it, not through it
            AlcDrift.Body t = leaf(100, 300), s = leaf(260, 300);
            t.vx = 600;
            t.weight = 100;
            List<AlcDrift.Body> pair = new ArrayList<AlcDrift.Body>();
            pair.add(t);
            pair.add(s);
            float closest = Float.MAX_VALUE;
            for (int k = 0; k < 90; k++) {
                AlcDrift.step(pair, null, null, false, 4000, 4000, 1 / 60f);
                closest = Math.min(closest, gap(t, s));
            }
            need(closest > AlcDrift.R, "a fast leaf thrown at a still one bumps it, never passes through: closest "
                    + String.format("%.1f px", closest));
            need(s.cx > 260 + 33 + 5, "and shoves it along: " + String.format("%.0f px", s.cx - 293));

            double ms1 = bestMs(1), msN = bestMs(many);
            System.out.println(String.format("     216 leaves a water step: %.2f ms on 1 core, %.2f ms on %d", ms1, msN, many));
            if (most >= 8) {   // a small or busy machine's timings are too noisy to judge sharing by
                need(msN < ms1 * 0.6, "on " + many + " cores a step takes under 60% of one core's time: "
                        + String.format("%.0f%%", 100 * msN / ms1));
            }
            need(ms1 < 6, "216 leaves step in under 6 ms even on one core: " + String.format("%.2f ms", ms1));
        } finally {
            AlcParallel.setCores(was);   // the artist's own setting back
        }
        System.out.println(fails == 0 ? "DRIFT CORES CHECKS OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
