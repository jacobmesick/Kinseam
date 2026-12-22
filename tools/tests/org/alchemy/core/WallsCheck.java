package org.alchemy.core;

import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;

/**
 * Fluid Flow part 3: walls from shapes (AlcWalls), and both kinds of flow kept out of them.
 */
public class WallsCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static final int W = 960, H = 600;

    static AlcWalls box(boolean gap) {
        AlcWalls w = new AlcWalls(W, H, 96);
        w.begin();
        if (gap) {
            GeneralPath p = new GeneralPath();
            p.moveTo(420, 200);   // the top edge stops short: a 60 px gap at the top left
            p.lineTo(660, 200);
            p.lineTo(660, 440);
            p.lineTo(300, 440);
            p.lineTo(300, 200);
            p.lineTo(360, 200);
            w.line(p, 2);
        } else {
            w.line(new Rectangle2D.Float(300, 200, 360, 240), 2);
        }
        w.end();
        return w;
    }

    static AlcFlow.Params params(int source, AlcWalls w) {
        AlcFlow.Params p = new AlcFlow.Params();
        p.source = source;
        p.strength = 200;
        p.size = 40;
        p.detail = 1;
        p.change = 0;
        p.flowTime = AlcFlow.NEVER;
        p.w = W;
        p.h = H;
        p.edge = true;
        p.walls = w;
        p.seed = 5;
        return p;
    }

    public static void main(String[] a) {
        // ---- the map
        AlcWalls f = new AlcWalls(W, H, 96);
        need(f.nx == 96 && f.ny == 60 && f.empty(), "a new map is empty, at the canvas fluid's grid: " + f.nx + "x" + f.ny);
        f.begin();
        f.fill(new Rectangle2D.Float(400, 250, 200, 100));
        f.end();
        need(f.builds == 1 && !f.empty(), "built once");
        need(f.solidAt(500, 300) && !f.solidAt(500, 200) && !f.solidAt(300, 300), "a filled shape is solid inside, open outside");
        need(f.distance(500, 300) < -30 && f.distance(500, 150) > 80, "signed distance: " + f.distance(500, 300) + " inside, " + f.distance(500, 150) + " 100 px above");
        float[] n = new float[2];
        f.normal(405, 300, n);
        need(n[0] < -0.8f, "the way out of its left side points left: " + n[0] + ", " + n[1]);
        f.normal(500, 255, n);
        need(n[1] < -0.8f, "the way out of its top points up: " + n[0] + ", " + n[1]);
        need(!f.enclosed(500, 150), "open space round a solid shape isn't a container");

        AlcWalls b = box(false);
        need(b.solidAt(300, 300) && b.solidAt(480, 200) && !b.solidAt(480, 320), "an outline is a wall line with its inside open");
        need(b.enclosed(480, 320) && !b.enclosed(100, 100), "a closed outline is a container");
        AlcWalls thin = new AlcWalls(W, H, 96);
        thin.begin();
        thin.line(new Ellipse2D.Float(250, 150, 460, 300), 1);
        thin.end();
        need(thin.enclosed(480, 300), "a 1 px outline still makes an unbroken wall (thickened to the grid)");
        // a box drawn with a ribbon brush is a thin filled band, thinner than a cell: still a wall line
        java.awt.geom.Area ring = new java.awt.geom.Area(new Rectangle2D.Float(300, 200, 360, 240));
        ring.subtract(new java.awt.geom.Area(new Rectangle2D.Float(305, 205, 350, 230)));
        AlcWalls rb = new AlcWalls(W, H, 96);
        rb.begin();
        rb.fill(ring);
        rb.end();
        need(rb.enclosed(480, 320) && !rb.solidAt(480, 320), "a box drawn as a thin filled band (a ribbon) is a container");
        AlcWalls g = box(true);
        need(!g.enclosed(480, 320), "a box with a gap is open: it leaks");

        // ---- per-stroke flow and walls
        // Rise under a solid bar: it can't get through
        AlcWalls bar = new AlcWalls(W, H, 96);
        bar.begin();
        bar.fill(new Rectangle2D.Float(200, 200, 560, 40));
        bar.end();
        float[] xs = new float[40], ys = new float[40];
        for (int i = 0; i < 40; i++) {
            xs[i] = 300 + i * 8;
            ys[i] = 400;
        }
        AlcFlow.Params rp = params(AlcFlow.RISE, bar);
        rp.size = 400;
        AlcFlow.State rs = new AlcFlow.State(xs, ys, 40, rp);
        boolean neverIn = true, below = true;
        for (int t = 1; t <= 300; t++) {
            AlcFlow.advance(rs, rp, t * 10);
            for (int i = 0; i < 40; i++) {
                float x = xs[i] + rs.dx[i], y = ys[i] + rs.dy[i];
                neverIn &= bar.distance(x, y) > -bar.cell * 0.5f;
                below &= y > 230;
            }
        }
        need(neverIn, "a rising stroke never ends a step inside a wall");
        need(below && ys[20] + rs.dy[20] < 270, "it rises to the bar and stays under it: y " + (ys[20] + rs.dy[20]));

        // Bounce
        float[] px = {480}, py = {300};
        AlcFlow.Params p0 = params(AlcFlow.RISE, bar), p1 = params(AlcFlow.RISE, bar);
        p0.strength = p1.strength = 300;
        p0.size = p1.size = 400;
        p0.bounce = 0;
        p1.bounce = 100;
        AlcFlow.State s0 = new AlcFlow.State(px, py, 1, p0), s1 = new AlcFlow.State(px, py, 1, p1);
        float[] y1s = new float[200];
        for (int t = 1; t <= 200; t++) {
            AlcFlow.advance(s0, p0, t * 5);
            AlcFlow.advance(s1, p1, t * 5);
            y1s[t - 1] = py[0] + s1.dy[0];
        }
        float end0 = py[0] + s0.dy[0];
        need(end0 < 245 && end0 > 238, "Bounce 0 comes to rest against the wall (its edge at y 240): y " + end0);
        int hit = 0;
        while (hit < 199 && y1s[hit] > end0 + 1) {
            hit++;
        }
        float max1 = -1e9f;
        for (int t = hit; t < 200; t++) {
            max1 = Math.max(max1, y1s[t]);
        }
        need(hit < 199 && max1 > end0 + 3, "Bounce 100 reaches the wall and bounces back off it: back down to y " + max1);

        // drawn on top of a wall: not trapped
        float[] ix = {480, 484}, iy = {220, 220};
        AlcFlow.Params ip = params(AlcFlow.RISE, bar);
        ip.size = 400;
        AlcFlow.State is = new AlcFlow.State(ix, iy, 2, ip);
        AlcFlow.advance(is, ip, 1500);
        need(iy[0] + is.dy[0] < 195, "a stroke drawn on top of a wall isn't trapped in it: y " + (iy[0] + is.dy[0]));

        // a container: a rising stroke inside a box stays in, and can go further than the wander limit
        AlcWalls bx = box(false);
        float[] cx = new float[20], cy = new float[20];
        for (int i = 0; i < 20; i++) {
            cx[i] = 400 + i * 8;
            cy[i] = 420;
        }
        AlcFlow.Params cp = params(AlcFlow.RISE, bx);
        cp.size = 20;   // wander limit 30 px; the box's top is 200 px up
        AlcFlow.State cs = new AlcFlow.State(cx, cy, 20, cp);
        AlcFlow.advance(cs, cp, 4000);
        boolean in = true;
        for (int i = 0; i < 20; i++) {
            float x = cx[i] + cs.dx[i], y = cy[i] + cs.dy[i];
            in &= x > 300 && x < 660 && y > 200 && y < 440;
        }
        need(in, "a stroke in a box stays in the box");
        need(cy[10] + cs.dy[10] < 260, "and inside a container the wander limit is off (the walls are the limit): y " + (cy[10] + cs.dy[10]));

        // strokes are threads: a strong shearing flow doesn't pull neighbouring points far apart
        // (a long straight gap could cut across a wall)
        AlcFluid sh = new AlcFluid(W, H, 96);
        float[] tx = new float[100], ty = new float[100];
        for (int i = 0; i < 100; i++) {
            tx[i] = 480;
            ty[i] = 150 + i * 3;
        }
        AlcFlow.Params tp = params(AlcFlow.FLUID, null);
        tp.fluid = sh;
        AlcFlow.State ts = new AlcFlow.State(tx, ty, 100, tp);
        double tms = 0;
        for (int k = 0; k < 90; k++) {
            sh.stir(480, 200, 600, 0, 60, 0.6f);
            sh.stir(480, 400, -600, 0, 60, 0.6f);
            sh.step();
            tms += AlcFluid.STEP_MS;
            AlcFlow.advance(ts, tp, tms);
        }
        float longest = 0, len = 0;
        for (int i = 1; i < 100; i++) {
            float gx = tx[i] + ts.dx[i] - tx[i - 1] - ts.dx[i - 1], gy = ty[i] + ts.dy[i] - ty[i - 1] - ts.dy[i - 1];
            float d = (float) Math.hypot(gx, gy);
            longest = Math.max(longest, d);
            len += d;
        }
        need(len > 400, "a strong shearing flow stretches the stroke (297 px long when drawn, now " + len + ")");
        need(longest <= AlcFlow.MAX_GAP + 0.5f, "but no two neighbouring points end up more than " + AlcFlow.MAX_GAP + " px apart: " + longest);

        // ---- the canvas fluid and walls
        AlcFluid fl = new AlcFluid(W, H, 96);
        fl.setWalls(bx);
        for (int k = 0; k < 60; k++) {
            fl.stir(480, 320, 400, 150, 60, 0.4f);
            fl.step();
        }
        float[] v = new float[2];
        fl.sample(480, 320, v);
        float inside = (float) Math.hypot(v[0], v[1]);
        float outside = 0;
        for (int i = 1; i <= 96; i++) {
            for (float y : new float[]{100, 520}) {
                fl.sample(i * 10 - 5, y, v);
                outside = Math.max(outside, (float) Math.hypot(v[0], v[1]));
            }
        }
        need(inside > 30 && outside < inside * 0.03f, "fluid stirred in a closed box stays in the box: " + inside + " px/s inside, " + outside + " outside");
        need(fl.solidSpeed() == 0, "nothing flows in a wall cell");
        AlcFluid fg = new AlcFluid(W, H, 96);
        fg.setWalls(g);
        for (int k = 0; k < 90; k++) {
            fg.stir(390, 260, -100, -300, 50, 0.4f);
            fg.step();
        }
        fg.sample(390, 150, v);
        need(Math.hypot(v[0], v[1]) > 5, "a box with a gap leaks through the gap: " + Math.hypot(v[0], v[1]) + " px/s above it");
        fg.setWalls(null);
        need(fg.solidSpeed() == 0, "walls can be taken away");

        System.out.println(fails == 0 ? "WALLS OK" : "WALLS FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
