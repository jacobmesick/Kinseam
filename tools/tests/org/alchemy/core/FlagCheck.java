package org.alchemy.core;

/** The Flag source's chain (AlcFlag): pinned, keeps its length, bends, follows the wind and the fluid. Headless. */
public class FlagCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static final AlcFlag.Air STILL = new AlcFlag.Air() {

        public void velocity(float x, float y, float[] out) {
            out[0] = 0;
            out[1] = 0;
        }
    };

    /** a straight stroke from (x0,y0), n points spaced d, heading angle a (radians) */
    static float[][] line(float x0, float y0, int n, float d, double a) {
        float[] xs = new float[n], ys = new float[n];
        for (int i = 0; i < n; i++) {
            xs[i] = x0 + (float) (Math.cos(a) * d * i);
            ys[i] = y0 + (float) (Math.sin(a) * d * i);
        }
        return new float[][]{xs, ys};
    }

    static AlcFlag flag(float[][] l, int pin) {
        AlcFlag f = AlcFlag.make(l[0], l[1], l[0].length, pin, 7);
        f.wind = 0;
        f.flutter = 0;
        f.droop = 0;
        f.stiffness = 30;
        f.weight = 40;
        return f;
    }

    static void run(AlcFlag f, AlcFlag.Air air, float secs) {
        int steps = Math.round(secs * 120);
        for (int i = 0; i < steps; i++) {
            f.step(air, 1600, 1000, 1 / 120f);
        }
    }

    /** where the stroke's points are now */
    static float[][] now(AlcFlag f, float[][] l) {
        int n = l[0].length;
        float[] dx = new float[n], dy = new float[n], x = new float[n], y = new float[n];
        f.offsets(dx, dy);
        for (int i = 0; i < n; i++) {
            x[i] = l[0][i] + dx[i];
            y[i] = l[1][i] + dy[i];
        }
        return new float[][]{x, y};
    }

    static float len(float[][] p) {
        float s = 0;
        for (int i = 1; i < p[0].length; i++) {
            s += Math.hypot(p[0][i] - p[0][i - 1], p[1][i] - p[1][i - 1]);
        }
        return s;
    }

    /** how much the line turns, in total (radians) */
    static double bend(float[][] p) {
        double t = 0;
        int n = p[0].length;
        for (int i = 2; i < n; i++) {
            double a1 = Math.atan2(p[1][i - 1] - p[1][i - 2], p[0][i - 1] - p[0][i - 2]);
            double a2 = Math.atan2(p[1][i] - p[1][i - 1], p[0][i] - p[0][i - 1]);
            double d = a2 - a1;
            while (d > Math.PI) {
                d -= 2 * Math.PI;
            }
            while (d < -Math.PI) {
                d += 2 * Math.PI;
            }
            t += Math.abs(d);
        }
        return t;
    }

    public static void main(String[] a) throws Exception {
        // a horizontal 300 px stroke, pinned at its start (left), in a wind blowing down (angle +90 from the line)
        float[][] l = line(400, 300, 101, 3, 0);
        AlcFlag f = flag(l, 0);
        f.wind = 200;
        f.angle = 90;
        run(f, STILL, 3);
        float[][] p = now(f, l);
        need(Math.hypot(p[0][0] - 400, p[1][0] - 300) < 0.01, "the pinned start doesn't move");
        need(p[1][100] > 300 + 200 && Math.abs(p[0][100] - 400) < 80, "the free end swings downwind (below the pin): " + p[0][100] + "," + p[1][100]);
        need(Math.abs(len(p) - 300) < 300 * 0.03, "it keeps its length: " + len(p));
        // still air: it stays as drawn
        AlcFlag g = flag(l, 0);
        run(g, STILL, 2);
        float[][] q = now(g, l);
        float most = 0;
        for (int i = 0; i < 101; i++) {
            most = Math.max(most, (float) Math.hypot(q[0][i] - l[0][i], q[1][i] - l[1][i]));
        }
        need(most < 0.5f, "no wind, no droop, still water: it stays where it was drawn (" + most + " px)");
        // wind 0 by default angle: along the line away from the pin - it streams straight out
        AlcFlag st = flag(l, 0);
        st.wind = 300;
        run(st, STILL, 2);
        need(bend(now(st, l)) < 0.3 && Math.abs(now(st, l)[0][100] - 700) < 10, "Wind angle 0 streams it straight out from the pin");
        // droop: no wind, it hangs down
        AlcFlag d = flag(l, 0);
        d.droop = 100;
        run(d, STILL, 6);
        float[][] dp = now(d, l);
        need(dp[1][100] > 300 + 200, "Droop 100 and no wind: it hangs down from the pin: " + dp[1][100]);
        // flutter keeps it moving in a steady wind
        AlcFlag fl = flag(l, 0);
        fl.wind = 250;
        fl.flutter = 100;
        run(fl, STILL, 2);
        float[][] p1 = now(fl, l);
        run(fl, STILL, 0.25f);
        float[][] p2 = now(fl, l);
        float moved = 0;
        for (int i = 0; i < 101; i++) {
            moved = Math.max(moved, (float) Math.hypot(p2[0][i] - p1[0][i], p2[1][i] - p1[1][i]));
        }
        need(moved > 5, "Flutter keeps it waving in a steady wind (" + moved + " px in 0.25 s)");
        need(Math.abs(len(p2) - 300) < 300 * 0.03, "and it still keeps its length: " + len(p2));
        AlcFlag nf = flag(l, 0);
        nf.wind = 250;
        run(nf, STILL, 3);
        float[][] n1 = now(nf, l);
        run(nf, STILL, 0.25f);
        float[][] n2 = now(nf, l);
        float still = 0;
        for (int i = 0; i < 101; i++) {
            still = Math.max(still, (float) Math.hypot(n2[0][i] - n1[0][i], n2[1][i] - n1[1][i]));
        }
        need(still < moved / 3, "without Flutter it settles into the wind (" + still + " px)");
        // stiffness: a sail bends less than silk under a crosswind with flutter
        double[] bends = new double[2];
        int k = 0;
        for (float stiff : new float[]{0, 100}) {
            AlcFlag s = flag(l, 0);
            s.wind = 250;
            s.angle = 60;
            s.flutter = 80;
            s.stiffness = stiff;
            double sum = 0;
            run(s, STILL, 1);
            for (int i = 0; i < 20; i++) {
                run(s, STILL, 0.05f);
                sum += bend(now(s, l));
            }
            bends[k++] = sum;
        }
        need(bends[1] < bends[0] * 0.7, "Stiffness 100 bends less than 0: " + bends[1] + " < " + bends[0]);
        // pin end / both
        AlcFlag e = flag(l, 1);
        e.wind = 200;
        e.angle = 90;
        run(e, STILL, 3);
        float[][] ep = now(e, l);
        need(Math.hypot(ep[0][100] - 700, ep[1][100] - 300) < 0.01 && ep[1][0] < 300 - 200, "Pinned at End: the end stays, the start swings (angle 0 points from the end back along the line, +90 turns it clockwise: up)");
        AlcFlag b = flag(l, 2);
        b.wind = 400;
        b.angle = 90;
        b.flutter = 100;
        run(b, STILL, 3);
        float[][] bp = now(b, l);
        need(Math.hypot(bp[0][0] - 400, bp[1][0] - 300) < 0.01 && Math.hypot(bp[0][100] - 700, bp[1][100] - 300) < 0.01, "Both ends: both stay");
        need(bp[1][50] > 320 && Math.abs(len(bp) - 300) < 300 * 0.04, "and the middle bows downwind, length kept: " + bp[1][50] + ", " + len(bp));
        // the canvas fluid alone moves it
        AlcFlag fz = flag(l, 0);
        run(fz, new AlcFlag.Air() {

            public void velocity(float x, float y, float[] out) {
                out[0] = 0;
                out[1] = -150;
            }
        }, 3);
        need(now(fz, l)[1][100] < 300 - 200, "the canvas fluid alone carries it (upward current: it streams up)");
        // edge: pinned near the bottom, wind down: stays on the canvas
        float[][] el = line(400, 900, 101, 3, 0);
        AlcFlag ef = flag(el, 0);
        ef.wind = 300;
        ef.angle = 90;
        run(ef, STILL, 3);
        float[][] epp = now(ef, el);
        float maxY = 0;
        for (int i = 0; i < 101; i++) {
            maxY = Math.max(maxY, epp[1][i]);
        }
        need(maxY <= 1000, "it stays on the canvas (lowest " + maxY + ")");
        AlcFlag off = flag(el, 0);
        off.keepEdge = false;
        off.wind = 300;
        off.angle = 90;
        run(off, STILL, 3);
        need(now(off, el)[1][100] > 1000, "unless the edge is off");
        // ease: wind eases out, it settles
        AlcFlag es = flag(l, 0);
        es.wind = 250;
        es.flutter = 60;
        run(es, STILL, 1);
        es.ease = 0;
        run(es, STILL, 2);
        float s2 = es.speed();
        run(es, STILL, 8);
        need(s2 < 3 && es.speed() < 1, "eased out: it settles under the 1 px/s the brush stops it at (" + s2 + " px/s after 2 s, " + es.speed() + " after 10 s: Stiffness slowly eases it back to its drawn bend)");
        // dots and 2 points
        need(AlcFlag.make(new float[]{5}, new float[]{5}, 1, 0, 1) == null, "a dot: no flag");
        float[][] two = {{100, 100}, {100, 100}};
        AlcFlag tw = AlcFlag.make(two[0], two[1], 2, 0, 1);
        if (tw != null) {
            tw.wind = 300;
            run(tw, STILL, 1);
            float[] dx = new float[2], dy = new float[2];
            tw.offsets(dx, dy);
            need(!Float.isNaN(dx[1]) && Math.abs(dx[1]) < 1, "two points on top of each other: nothing wild");
        } else {
            need(true, "two points on top of each other: no flag");
        }
        // a long stroke: bounded cost
        float[][] lg = line(10, 500, 2001, 1, 0);
        AlcFlag big = flag(lg, 0);
        big.wind = 300;
        big.angle = 40;
        big.flutter = 80;
        run(big, STILL, 0.5f);
        long t0 = System.nanoTime();
        for (int i = 0; i < 240; i++) {
            big.step(STILL, 1600, 1000, 1 / 120f);
        }
        double ms = (System.nanoTime() - t0) / 1e6 / 240;
        need(ms < 0.5, "a 2000 px flag: " + String.format("%.3f", ms) + " ms a step");
        // points between nodes follow the line between them
        float[][] mp = now(f, l);
        boolean smooth = true;
        for (int i = 1; i < 101; i++) {
            if (Math.hypot(mp[0][i] - mp[0][i - 1], mp[1][i] - mp[1][i - 1]) > 3.5) {
                smooth = false;
            }
        }
        need(smooth, "points between the chain's nodes stay evenly along it");
        // moved(): only after it moves
        AlcFlag mv = flag(l, 0);
        mv.moved();
        run(mv, STILL, 0.5f);
        need(!mv.moved(), "moved(): false while it hangs still");
        mv.wind = 200;
        mv.angle = 90;
        run(mv, STILL, 0.2f);
        need(mv.moved(), "true once it moves");
        System.out.println(fails == 0 ? "FLAG OK" : "FLAG FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
