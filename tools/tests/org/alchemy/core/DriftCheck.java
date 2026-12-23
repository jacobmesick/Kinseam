package org.alchemy.core;

import java.awt.BasicStroke;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Driftwood (AlcDrift): rigid pieces carried and turned by a current, bumping on their outlines. Headless. */
public class DriftCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static final float W = 960, H = 600, DT = 1 / 60f;

    static List<Shape> one(Shape s) {
        return Collections.singletonList(s);
    }

    static AlcDrift.Body rect(float x, float y, float w, float h, float weight, float spin, float bounce) {
        return AlcDrift.body(one(new Rectangle2D.Float(x, y, w, h)), weight, spin, bounce);
    }

    static void run(List<AlcDrift.Body> bs, AlcDrift.Current c, AlcWalls still, boolean edge, float sec) {
        for (int k = 0; k < Math.round(sec / DT); k++) {
            AlcDrift.step(bs, c, still, edge, W, H, DT);
        }
    }

    static float minDist(AlcDrift.Body a, AlcDrift.Body b) {
        float[] p = new float[2], q = new float[2];
        float m = Float.MAX_VALUE;
        for (int i = 0; i < a.count(); i++) {
            a.particle(i, p);
            for (int j = 0; j < b.count(); j++) {
                b.particle(j, q);
                m = Math.min(m, (float) Math.hypot(p[0] - q[0], p[1] - q[1]));
            }
        }
        return m;
    }

    public static void main(String[] args) {
        AlcDrift.Current east = (x, y, o) -> {
            o[0] = 100;
            o[1] = 0;
        };
        // a current carries it: light at once, heavy slowly
        AlcDrift.Body light = rect(300, 295, 100, 10, 0, 0, 30), heavy = rect(300, 295, 100, 10, 100, 0, 30);
        run(new ArrayList<>(Arrays.asList(light)), east, null, false, 1);
        run(new ArrayList<>(Arrays.asList(heavy)), east, null, false, 1);
        need(light.vx > 70, "Weight 0 follows the current at once (" + light.vx + " of 100 px/s after 1 s)");
        need(heavy.vx < 0.6f * light.vx && heavy.vx > 0, "Weight 100 lags (" + heavy.vx + " px/s)");
        need(light.cx > 350 + 40, "and it moved with it (centre " + light.cx + ")");
        // a swirl turns it with Spin, not without
        AlcDrift.Body sp = rect(430, 295, 100, 10, 0, 100, 30), still = rect(430, 295, 100, 10, 0, 0, 30);
        AlcDrift.Current swirl = (x, y, o) -> {
            o[0] = -(y - 300);
            o[1] = (x - 480);
        };
        float[] a0 = new float[2], b0 = new float[2];
        sp.particle(0, a0);
        sp.particle(sp.count() / 2, b0);
        float d0 = (float) Math.hypot(a0[0] - b0[0], a0[1] - b0[1]);
        run(new ArrayList<>(Arrays.asList(sp)), swirl, null, false, 2);
        run(new ArrayList<>(Arrays.asList(still)), swirl, null, false, 2);
        need(sp.w > 0.5f, "Spin 100: a swirl turns it (" + sp.w + " rad/s)");
        need(Math.abs(still.w) < 0.05f, "Spin 0: it doesn't turn (" + still.w + ")");
        sp.particle(0, a0);
        sp.particle(sp.count() / 2, b0);
        float d1 = (float) Math.hypot(a0[0] - b0[0], a0[1] - b0[1]);
        need(Math.abs(d1 - d0) < 1e-2f && Math.abs(sp.angle) > 0.5f, "it keeps its shape while it turns (" + d0 + " -> " + d1 + ", angle " + sp.angle + ")");
        // two pieces meet: they never overlap, and Bounce says how they part
        float[] apart = new float[2];
        for (int k = 0; k < 2; k++) {
            float bounce = k == 0 ? 0 : 100;
            AlcDrift.Body a = rect(250, 280, 80, 40, 100, 0, bounce), b = rect(530, 280, 80, 40, 100, 0, bounce);
            a.vx = 300;
            b.vx = -300;
            List<AlcDrift.Body> bs = new ArrayList<>(Arrays.asList(a, b));
            float closest = Float.MAX_VALUE;
            for (int s = 0; s < 90; s++) {
                AlcDrift.step(bs, null, null, false, W, H, DT);
                closest = Math.min(closest, minDist(a, b));
            }
            need(closest >= 2 * a.radius() - 1, "Bounce " + (int) bounce + ": they never overlap (closest " + closest + ", 2r " + 2 * a.radius() + ")");
            apart[k] = b.vx - a.vx;
        }
        need(apart[1] > apart[0] + 100, "Bounce 100 parts them faster than Bounce 0 (" + apart[1] + " vs " + apart[0] + ")");
        // the real outline: a small piece goes into a C's mouth and meets its back, not its hull
        Shape cArc = new BasicStroke(6).createStrokedShape(new Arc2D.Float(400, 220, 160, 160, 45, 270, Arc2D.OPEN));
        AlcDrift.Body cee = AlcDrift.body(one(cArc), 100, 0, 30);
        AlcDrift.Body peb = AlcDrift.body(one(new Ellipse2D.Float(530, 290, 20, 20)), 100, 0, 30);   // heavy: it coasts in
        peb.vx = -200;
        List<AlcDrift.Body> cp = new ArrayList<>(Arrays.asList(cee, peb));
        float least = Float.MAX_VALUE;
        for (int s = 0; s < 90; s++) {
            AlcDrift.step(cp, null, null, false, W, H, DT);
            least = Math.min(least, peb.cx);
        }
        need(least < 470, "a pebble goes into the C's mouth, past its hull (it got to x " + least + ", the mouth is at 537)");
        need(minDist(cee, peb) >= 2 * peb.radius() - 1, "and meets its inside, not through it");
        // walls and the canvas edge hold it, even fast
        AlcWalls wall = new AlcWalls((int) W, (int) H, 96);
        wall.begin();
        wall.fill(new Rectangle2D.Float(600, 200, 100, 200));
        wall.end();
        AlcDrift.Body fast = rect(400, 290, 60, 20, 100, 0, 30);
        fast.vx = 1500;
        run(new ArrayList<>(Arrays.asList(fast)), null, wall, true, 1.5f);
        boolean in = false;
        float[] p = new float[2];
        for (int i = 0; i < fast.count(); i++) {
            fast.particle(i, p);
            in |= wall.solidAt(p[0], p[1]) || p[0] > 600;
        }
        need(!in, "a fast piece doesn't pass through a wall (centre " + fast.cx + ")");
        AlcDrift.Body left = rect(60, 290, 60, 20, 100, 0, 30);
        left.vx = -600;
        run(new ArrayList<>(Arrays.asList(left)), null, null, true, 1.5f);
        float minX = Float.MAX_VALUE;
        for (int i = 0; i < left.count(); i++) {
            left.particle(i, p);
            minX = Math.min(minX, p[0]);
        }
        need(minX >= 0, "the canvas edge holds it (leftmost " + minX + ")");
        // drawn on top of each other: they part gently
        AlcDrift.Body o1 = rect(400, 280, 80, 40, 40, 50, 30), o2 = rect(410, 285, 80, 40, 40, 50, 30);
        List<AlcDrift.Body> ov = new ArrayList<>(Arrays.asList(o1, o2));
        run(ov, null, null, true, 1.5f);
        need(Math.hypot(o1.vx, o1.vy) < 300 && Math.hypot(o2.vx, o2.vy) < 300 && minDist(o1, o2) >= 2 * o1.radius() - 1.5f,
                "drawn overlapping, they part gently (" + Math.hypot(o1.vx, o1.vy) + " px/s, closest " + minDist(o1, o2) + ")");
        // a dot is a body
        AlcDrift.Body dot = AlcDrift.body(one(new Ellipse2D.Float(100, 100, 1, 1)), 40, 50, 30);
        need(dot != null && dot.count() >= 1, "a dot is a body");
        need(AlcDrift.body(Collections.<Shape>emptyList(), 40, 50, 30) == null, "nothing: no body");
        // Motion's carry: sampled where it is drawn
        AlcDrift.Current right = (x, y, o) -> {
            o[0] = x > 500 ? 100 : 0;
            o[1] = 0;
        };
        AlcDrift.Body carried = rect(320, 295, 60, 10, 0, 0, 30), plain = rect(320, 295, 60, 10, 0, 0, 30);
        carried.carry = AffineTransform.getTranslateInstance(200, 0);
        run(new ArrayList<>(Arrays.asList(carried)), right, null, false, 0.5f);
        run(new ArrayList<>(Arrays.asList(plain)), right, null, false, 0.5f);
        need(carried.vx > 50 && Math.abs(plain.vx) < 1, "with Motion's carry it feels the current where it is drawn (" + carried.vx + " vs " + plain.vx + ")");
        // place: where a point drawn on it is now
        AlcDrift.Body pl = rect(100, 100, 20, 20, 0, 0, 30);
        pl.cx += 50;
        pl.angle = (float) Math.PI;
        float[] q = new float[2];
        pl.place(100, 100, q);
        need(Math.abs(q[0] - 170) < 0.5f && Math.abs(q[1] - 120) < 0.5f, "place moves a drawn point with the piece (" + q[0] + ", " + q[1] + ")");
        // a raft of pebbles jostling makes little garbage: the bump check reuses its grid
        List<AlcDrift.Body> raft = new ArrayList<>();
        for (int k = 0; k < 24; k++) {
            raft.add(AlcDrift.body(one(new Ellipse2D.Float(300 + (k % 6) * 22, 200 + (k / 6) * 22, 20, 20)), 20, 80, 70));
        }
        for (int k = 0; k < 60; k++) {
            AlcDrift.step(raft, swirl, null, true, W, H, DT);
        }
        com.sun.management.ThreadMXBean mx = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        long tid = Thread.currentThread().getId(), a0b = mx.getThreadAllocatedBytes(tid);
        for (int k = 0; k < 100; k++) {
            AlcDrift.step(raft, swirl, null, true, W, H, DT);
        }
        long perStep = (mx.getThreadAllocatedBytes(tid) - a0b) / 100;
        need(perStep < 20000, "24 jostling pebbles allocate little a step (" + perStep + " bytes)");
        System.out.println(fails == 0 ? "DRIFT OK" : "DRIFT FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
