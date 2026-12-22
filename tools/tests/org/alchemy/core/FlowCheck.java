package org.alchemy.core;

/**
 * Brush Lab Flow, part 1: the per-stroke flow fields (Turbulence, Whirlpool, Rise), Flow time and
 * Ease out, the canvas edge as a wall, Bounce and the wander limit.
 */
public class FlowCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static AlcFlow.Params params(int source) {
        AlcFlow.Params p = new AlcFlow.Params();
        p.source = source;
        p.strength = 60;
        p.size = 120;
        p.detail = 2;
        p.change = 30;
        p.flowTime = 3;
        p.easeOut = 2;
        p.bounce = 30;
        p.edge = true;
        p.w = 800;
        p.h = 600;
        p.seed = 42;
        p.cx = 400;
        p.cy = 300;
        return p;
    }

    /** a horizontal stroke across the middle, points 2 px apart */
    static float[][] line(float x0, float y, int n) {
        float[] xs = new float[n], ys = new float[n];
        for (int i = 0; i < n; i++) {
            xs[i] = x0 + 2 * i;
            ys[i] = y;
        }
        return new float[][]{xs, ys};
    }

    public static void main(String[] a) {
        int TURB = AlcRecipeIndex.of(AlcFlow.SOURCES, "turbulence"), WHIRL = AlcRecipeIndex.of(AlcFlow.SOURCES, "whirlpool"),
                RISE = AlcRecipeIndex.of(AlcFlow.SOURCES, "rise");
        need(AlcFlow.SOURCES[0].equals("off") && TURB > 0 && WHIRL > 0 && RISE > 0, "sources: off, turbulence, whirlpool, rise");
        need(java.util.Arrays.asList(AlcFlow.WALLS).contains("off") && java.util.Arrays.asList(AlcFlow.WALLS).contains("edge"), "walls: off, edge");

        // Turbulence swirls without bunching up: the field has no divergence (Bridson 11.3)
        AlcFlow.Params tp = params(TURB);
        float[] v = new float[2], v2 = new float[2];
        double worst = 0, typical = 0;
        float h = 0.5f;
        for (int k = 0; k < 200; k++) {
            float x = 50 + (k * 37) % 700, y = 50 + (k * 53) % 500;
            AlcFlow.velocity(tp, x + h, y, 1.0, v);
            AlcFlow.velocity(tp, x - h, y, 1.0, v2);
            double dudx = (v[0] - v2[0]) / (2 * h);
            AlcFlow.velocity(tp, x, y + h, 1.0, v);
            AlcFlow.velocity(tp, x, y - h, 1.0, v2);
            double dvdy = (v[1] - v2[1]) / (2 * h);
            worst = Math.max(worst, Math.abs(dudx + dvdy));
            AlcFlow.velocity(tp, x, y, 1.0, v);
            typical += Math.hypot(v[0], v[1]) / 200;
        }
        need(typical > 10, "turbulence moves things: typical speed " + Math.round(typical) + " px/s");
        need(worst < typical / tp.size * 0.05, "turbulence doesn't bunch marks up (divergence " + String.format("%.4f", worst) + ")");

        // the same stroke ends up in the same place however the frames come
        float[][] l = line(200, 300, 150);
        AlcFlow.State one = new AlcFlow.State(l[0], l[1], 150, tp), many = new AlcFlow.State(l[0], l[1], 150, tp);
        AlcFlow.advance(one, tp, 1500);
        for (int f = 1; f <= 100; f++) {
            AlcFlow.advance(many, tp, 15 * f);
        }
        double diff = 0, moved = 0;
        for (int i = 0; i < 150; i++) {
            diff = Math.max(diff, Math.hypot(one.dx[i] - many.dx[i], one.dy[i] - many.dy[i]));
            moved = Math.max(moved, Math.hypot(one.dx[i], one.dy[i]));
        }
        need(moved > 5, "a turbulent stroke flows (" + Math.round(moved) + " px in 1.5 s)");
        need(diff < 1e-3, "one big step or 100 frames: the same place (" + diff + " px apart)");

        // Flow time, then Ease out
        need(AlcFlow.ease(0, 3, 2) == 1 && AlcFlow.ease(2.99, 3, 2) == 1, "full strength until Flow time");
        boolean falls = true, smooth = true;
        float prev = 1;
        for (int k = 0; k <= 100; k++) {
            float e = AlcFlow.ease(3 + 2 * k / 100.0, 3, 2);
            falls &= e <= prev + 1e-6f;
            smooth &= Math.abs(e - prev) < 0.05f;
            prev = e;
        }
        need(falls && smooth, "Ease out slows it smoothly, with no jump");
        need(AlcFlow.ease(5, 3, 2) == 0 && AlcFlow.ease(9, 3, 2) == 0, "still after Flow time + Ease out");
        need(AlcFlow.ease(3.01, 3, 0) == 0, "Ease out 0 stops dead at Flow time");
        need(AlcFlow.ease(1000, 60, 2) == 1, "Flow time 60 means never");

        AlcFlow.State st = new AlcFlow.State(l[0], l[1], 150, tp);
        boolean movedBefore = AlcFlow.advance(st, tp, 2000);
        AlcFlow.advance(st, tp, 5000);
        need(movedBefore && st.done, "the stroke is done after Flow time + Ease out");
        float[] snapX = st.dx.clone();
        boolean movedAfter = AlcFlow.advance(st, tp, 9000);
        need(!movedAfter && java.util.Arrays.equals(snapX, st.dx), "and moves no more after that (so it stops costing)");
        AlcFlow.Params never = params(TURB);
        never.flowTime = 60;
        AlcFlow.State ns = new AlcFlow.State(l[0], l[1], 150, never);
        AlcFlow.advance(ns, never, 20000);
        need(!ns.done && AlcFlow.advance(ns, never, 20100), "Never keeps flowing");

        // Whirlpool turns round its centre; Rise goes up
        AlcFlow.Params wp = params(WHIRL);
        AlcFlow.velocity(wp, 400 + 120, 300, 0, v);
        need(Math.abs(v[0]) < Math.abs(v[1]) * 0.05 && Math.abs(v[1]) > 10, "a whirlpool turns round its centre");
        AlcFlow.velocity(wp, 400, 300, 0, v);
        need(Math.hypot(v[0], v[1]) < 1, "and is still at its very centre");
        AlcFlow.Params rp = params(RISE);
        double up = 0;
        for (int k = 0; k < 50; k++) {
            AlcFlow.velocity(rp, 100 + k * 13, 400, k * 0.1, v);
            up += -v[1] / 50;
        }
        need(up > rp.strength * 0.7, "rise lifts marks (" + Math.round(up) + " px/s up)");
        // Rise wavers like smoke, and Detail adds small swirls inside the big ones (as for Turbulence)
        double[] spread = new double[2];
        for (int d = 0; d < 2; d++) {
            AlcFlow.Params dp = params(RISE);
            dp.size = 120;
            dp.detail = d == 0 ? 1 : 3;
            double s1 = 0, s2 = 0;
            int m = 0;
            for (int i = 0; i < 40; i++) {
                for (int j = 0; j < 20; j++) {
                    AlcFlow.velocity(dp, 20 + i * 7, 100 + j * 9, 0, v);
                    s1 += v[0];
                    s2 += v[0] * v[0];
                    m++;
                }
            }
            spread[d] = Math.sqrt(Math.max(0, s2 / m - (s1 / m) * (s1 / m)));
        }
        need(spread[0] > rp.strength * 0.15, "rise wavers sideways (" + Math.round(spread[0]) + " px/s spread)");
        need(spread[1] > spread[0] * 1.15, "and Detail 3 wavers more than Detail 1 (" + Math.round(spread[1]) + " vs " + Math.round(spread[0]) + ")");

        // the canvas edge holds; a point drawn off the canvas isn't yanked in
        AlcFlow.Params ep = params(RISE);
        ep.strength = 400;
        ep.flowTime = 60;
        float[][] low = line(100, 40, 100);
        AlcFlow.State es = new AlcFlow.State(low[0], low[1], 100, ep);
        AlcFlow.advance(es, ep, 3000);
        boolean inside = true;
        for (int i = 0; i < 100; i++) {
            float x = low[0][i] + es.dx[i], y = low[1][i] + es.dy[i];
            inside &= x >= 0 && x <= ep.w && y >= 0 && y <= ep.h;
        }
        need(inside, "with Canvas edge nothing flows off the canvas");
        float[] ox = {-30, -28}, oy = {300, 300};
        AlcFlow.Params sp = params(WHIRL);
        sp.cx = -29;
        sp.cy = 400;
        sp.strength = 0;
        AlcFlow.State os = new AlcFlow.State(ox, oy, 2, sp);
        AlcFlow.advance(os, sp, 500);
        need(os.dx[0] == 0 && os.dy[0] == 0, "a point drawn off the canvas isn't yanked onto it");
        AlcFlow.Params off = params(RISE);
        off.edge = false;
        off.strength = 400;
        off.flowTime = 60;
        off.size = 600;
        AlcFlow.State fs = new AlcFlow.State(low[0], low[1], 100, off);
        AlcFlow.advance(fs, off, 3000);
        need(low[1][0] + fs.dy[0] < 0, "with Walls off a stroke can rise off the top");

        // Bounce: 0 slides along the wall, 100 bounces back off it
        AlcFlow.Params b0 = params(RISE), b1 = params(RISE);
        b0.strength = b1.strength = 300;
        b0.detail = b1.detail = 1;
        b0.bounce = 0;
        b1.bounce = 100;
        b0.flowTime = b1.flowTime = 60;
        float[] wx = {400}, wy = {6};
        AlcFlow.State s0 = new AlcFlow.State(wx, wy, 1, b0), s1 = new AlcFlow.State(wx, wy, 1, b1);
        AlcFlow.advance(s0, b0, 100);
        AlcFlow.advance(s1, b1, 100);
        need(wy[0] + s0.dy[0] < 1.5f && wy[0] + s1.dy[0] > wy[0] + s0.dy[0] + 1, "Bounce 0 sits on the wall, 100 bounces back off it ("
                + (wy[0] + s0.dy[0]) + " vs " + (wy[0] + s1.dy[0]) + ")");

        // the wander limit keeps open strokes near where they were drawn
        AlcFlow.Params wl = params(RISE);
        wl.edge = false;
        wl.strength = 400;
        wl.flowTime = 60;
        AlcFlow.State ws = new AlcFlow.State(l[0], l[1], 150, wl);
        AlcFlow.advance(ws, wl, 10000);
        double far = 0;
        for (int i = 0; i < 150; i++) {
            far = Math.max(far, Math.hypot(ws.dx[i], ws.dy[i]));
        }
        need(far <= wl.size * 1.5 + 0.5, "a stroke wanders no further than 1.5 x Swirl size (" + Math.round(far) + " px)");

        System.out.println(fails == 0 ? "FLOW OK" : "FLOW FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}

/** (test helper) */
class AlcRecipeIndex {
    static int of(String[] a, String s) {
        for (int i = 0; i < a.length; i++) {
            if (a[i].equals(s)) {
                return i;
            }
        }
        return -1;
    }
}
