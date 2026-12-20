package org.alchemy.core;

import java.awt.BasicStroke;
import java.awt.Shape;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;

/** Area fill geometry: loops, rows across a region, tap flood fill. */
public class AreaFillCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static double area(Area a) {
        // area by sampling (good enough for checks)
        Rectangle2D b = a.getBounds2D();
        double n = 0;
        for (double y = b.getMinY() + 0.25; y < b.getMaxY(); y += 0.5) {
            for (double x = b.getMinX() + 0.25; x < b.getMaxX(); x += 0.5) {
                if (a.contains(x, y)) {
                    n++;
                }
            }
        }
        return n * 0.25;
    }

    static GeneralPath squarePath(float x0, float y0, float x1, float y1, float gap) {
        GeneralPath p = new GeneralPath();
        if (gap > 0) {
            // open square: gap on the top side
            float mx = (x0 + x1) / 2;
            p.moveTo(mx + gap / 2, y0);
            p.lineTo(x1, y0);
            p.lineTo(x1, y1);
            p.lineTo(x0, y1);
            p.lineTo(x0, y0);
            p.lineTo(mx - gap / 2, y0);
        } else {
            p.moveTo(x0, y0);
            p.lineTo(x1, y0);
            p.lineTo(x1, y1);
            p.lineTo(x0, y1);
            p.closePath();
        }
        return p;
    }

    public static void main(String[] args) {
        // loop
        float[] sx = {100, 200, 200, 100};
        float[] sy = {100, 100, 200, 200};
        Area sq = AlcAreaFill.loop(sx, sy, 4, 50);
        need(sq != null && Math.abs(area(sq) - 10000) < 200, "square loop area ~ 10000");
        need(AlcAreaFill.loop(new float[] {0, 50, 100}, new float[] {0, 0.5f, 1}, 3, 50) == null,
                "near-straight line -> null");
        need(AlcAreaFill.loop(new float[] {1, 2}, new float[] {1, 2}, 2, 50) == null, "two points -> null");
        // figure eight: (0,0)->(100,100)->(100,0)->(0,100)
        Area f8 = AlcAreaFill.loop(new float[] {0, 100, 100, 0}, new float[] {0, 100, 0, 100}, 4, 10);
        need(f8 != null && f8.contains(90, 50) && f8.contains(10, 50), "figure eight: both lobes");

        // rows at 0 degrees
        List<float[][]> rows = AlcAreaFill.rows(sq, 0, 10, 5);
        boolean inside = true;
        boolean horiz = true;
        for (float[][] r : rows) {
            float[] xs = r[0];
            float[] ys = r[1];
            for (int i = 0; i < xs.length; i++) {
                if (xs[i] < 99 || xs[i] > 201 || ys[i] < 99 || ys[i] > 201) {
                    inside = false;
                }
                if (Math.abs(ys[i] - ys[0]) > 0.01) {
                    horiz = false;
                }
            }
            float len = xs[xs.length - 1] - xs[0];
            if (Math.abs(Math.abs(len) - 100) > 2) {
                horiz = false;
            }
        }
        need(rows.size() >= 9 && rows.size() <= 11, "rows at 0: 9-11 rows (" + rows.size() + ")");
        need(inside, "rows inside the square");
        need(horiz, "rows at 0 horizontal, ~100 long");
        boolean vert = true;
        for (float[][] r : AlcAreaFill.rows(sq, 90, 10, 5)) {
            for (int i = 0; i < r[0].length; i++) {
                if (Math.abs(r[0][i] - r[0][0]) > 0.01) {
                    vert = false;
                }
            }
        }
        need(vert, "rows at 90 vertical");
        float[] ex = AlcAreaFill.extent(sq, 0);
        need(Math.abs(ex[0] - 100) < 0.5 && Math.abs(ex[1] - 200) < 0.5, "extent at 0 = 100..200");
        need(AlcAreaFill.rows(sq, 0, 0, 5).size() < 1000, "zero spacing does not run away");

        // rows with a sideways offset: each sits that far from the plain grid
        List<float[][]> off = AlcAreaFill.rows(sq, 0, 10, 5, 3);
        need(!off.isEmpty() && Math.abs(off.get(0)[1][0] - 108) < 0.01, "rows offset 3 start at y 108");

        // a region for quick questions
        AlcAreaFill.Region reg = new AlcAreaFill.Region(sq);
        need(reg.classify(new Rectangle2D.Float(140, 140, 20, 20)) == 1, "box inside -> 1");
        need(reg.classify(new Rectangle2D.Float(10, 10, 20, 20)) == 0, "box outside -> 0");
        need(reg.classify(new Rectangle2D.Float(190, 140, 20, 20)) == -1, "box across the edge -> -1");
        need(reg.classify(new Rectangle2D.Float(195, 150, 4, 4)) != 1, "small box near the edge is not called inside");
        GeneralPath marks = new GeneralPath();
        marks.append(new Ellipse2D.Float(180, 140, 20, 20), false);
        reg.clipInto(marks, new Ellipse2D.Float(190, 140, 20, 20));
        need(marks.contains(195, 150), "a clipped mark overlapping another leaves no hole");
        need(!marks.contains(205, 150) && marks.contains(198, 150), "the clipped mark stops at the edge");
        GeneralPath back = new GeneralPath();
        AlcAreaFill.Region reg2 = new AlcAreaFill.Region(sq);
        GeneralPath ccw = new GeneralPath();
        ccw.moveTo(190, 140);
        ccw.lineTo(190, 160);
        ccw.lineTo(210, 160);
        ccw.lineTo(210, 140);
        ccw.closePath();
        // a sibling mark wound the same (unusual) way, then the clipped one over it
        back.append(ccw.createTransformedShape(java.awt.geom.AffineTransform.getTranslateInstance(-8, 0)), false);
        reg2.clipInto(back, ccw);
        need(back.contains(192, 150) && back.contains(185, 150), "a mark wound the other way keeps its winding when clipped");
        AlcAreaFill.Region big = new AlcAreaFill.Region(AlcAreaFill.loop(new float[] {5, 1915, 1915, 5},
                new float[] {5, 5, 1075, 1075}, 4, 10));
        long t0 = System.nanoTime();
        GeneralPath many = new GeneralPath();
        for (int i = 0; i < 6000; i++) {
            float mx = (i * 37) % 1920;
            float my = (i * 53) % 1080;
            Ellipse2D.Float e = new Ellipse2D.Float(mx - 20, my - 8, 40, 16);
            int c = big.classify(e.getBounds2D());
            if (c == 1) {
                many.append(e, false);
            } else if (c == -1) {
                big.clipInto(many, e);
            }
        }
        long ms = (System.nanoTime() - t0) / 1000000;
        need(ms < 400, "6000 marks over a whole canvas classify and clip quickly (" + ms + " ms)");

        // lines across a region: straight rows, a ribbon each, cut at the edge; quick on a whole canvas
        Area whole = AlcAreaFill.loop(new float[] {5, 1915, 1915, 5}, new float[] {5, 5, 1075, 1075}, 4, 10);
        long l0 = System.nanoTime();
        GeneralPath lp = AlcAreaFill.lines(whole, 37, 4, 0, 1);
        long lms = (System.nanoTime() - l0) / 1000000;
        need(lms < 25, "a whole-canvas lines fill at rows 4 lays out quickly (" + lms + " ms)");
        Rectangle2D lb = lp.getBounds2D();
        need(lb.getMinX() >= 4.5 && lb.getMaxX() <= 1915.5 && lb.getMinY() >= 4.5 && lb.getMaxY() <= 1075.5,
                "lines stay inside the region " + lb);
        GeneralPath sqLines = AlcAreaFill.lines(sq, 0, 10, 0, 1);
        need(sqLines.contains(150, 105) && sqLines.contains(102, 145) && !sqLines.contains(150, 110),
                "lines run edge to edge on the rows, gaps between");

        // tap
        List<Shape> walls = new ArrayList<>();
        List<Float> widths = new ArrayList<>();
        walls.add(squarePath(100, 100, 300, 300, 0));
        widths.add(2f);
        Area t = AlcAreaFill.tap(walls, widths, 640, 480, 200, 200, 0);
        need(t != null && t.contains(200, 200) && !t.contains(50, 50), "tap inside a stroked square");
        if (t != null) {
            Rectangle2D b = t.getBounds2D();
            need(Math.abs(b.getMinX() - 101) < 3 && Math.abs(b.getMaxX() - 299) < 3
                    && Math.abs(b.getMinY() - 101) < 3 && Math.abs(b.getMaxY() - 299) < 3,
                    "tap area close to the inner square " + b);
        }
        need(AlcAreaFill.tap(walls, widths, 640, 480, 50, 50, 0) == null, "tap outside -> null");
        need(AlcAreaFill.tap(walls, widths, 640, 480, 100, 200, 0) == null, "tap on the wall -> null");

        List<Shape> open = new ArrayList<>();
        open.add(squarePath(100, 100, 300, 300, 6));
        need(AlcAreaFill.tap(open, widths, 640, 480, 200, 200, 0) == null, "6 px gap, Gap 0 -> null");
        Area g5 = AlcAreaFill.tap(open, widths, 640, 480, 200, 200, 5);
        need(g5 != null && g5.contains(200, 200) && !g5.contains(50, 50), "6 px gap, Gap 5 -> area");

        // filled shape as a wall (width 0 = fill) and an island
        List<Shape> ring = new ArrayList<>();
        List<Float> rw = new ArrayList<>();
        ring.add(squarePath(100, 100, 300, 300, 0));
        rw.add(2f);
        ring.add(new Ellipse2D.Float(180, 180, 40, 40));
        rw.add(0f);
        Area isl = AlcAreaFill.tap(ring, rw, 640, 480, 130, 130, 0);
        need(isl != null && isl.contains(130, 130) && !isl.contains(200, 200) && isl.contains(260, 260),
                "island stays out");
        need(AlcAreaFill.tap(ring, rw, 640, 480, 200, 200, 0) == null, "tap on a filled shape -> null");
        need(AlcAreaFill.tap(walls, widths, 640, 480, -5, 900, 0) == null, "tap off canvas -> null");
        // a thin filled ring (a fine Brush Lab line) still holds
        for (float tw : new float[] {1f, 0.6f}) {
            Area thin = new Area(new Rectangle2D.Float(100, 100, 200, 200));
            thin.subtract(new Area(new Rectangle2D.Float(100 + tw, 100 + tw, 200 - 2 * tw, 200 - 2 * tw)));
            List<Shape> tl = new ArrayList<>();
            tl.add(thin);
            List<Float> tz = new ArrayList<>();
            tz.add(0f);
            Area tf = AlcAreaFill.tap(tl, tz, 640, 480, 200, 200, 0);
            need(tf != null && tf.contains(200, 200) && !tf.contains(50, 50), "a " + tw + " px filled ring is a wall for Tap");
        }

        if (fails > 0) {
            System.out.println(fails + " failed");
            System.exit(1);
        }
        // review I3: a strip of a polygon (even one that crosses itself) without Area, the same as Area's
        float[][] polys = {{100, 100, 300, 100, 300, 300, 100, 300}, {100, 100, 300, 300, 300, 100, 100, 300}, {50, 50, 400, 80, 120, 260, 380, 300, 60, 200}};
        for (float[] pp : polys) {
            int pn = pp.length / 2;
            float[] xs = new float[pn], ys = new float[pn];
            java.awt.geom.GeneralPath gp = new java.awt.geom.GeneralPath(java.awt.geom.GeneralPath.WIND_NON_ZERO);
            for (int i = 0; i < pn; i++) {
                xs[i] = pp[2 * i];
                ys[i] = pp[2 * i + 1];
                if (i == 0) gp.moveTo(xs[i], ys[i]); else gp.lineTo(xs[i], ys[i]);
            }
            gp.closePath();
            for (float ang : new float[]{0, 30, 90, 135}) {
                float[] e = AlcAreaFill.extent(new java.awt.geom.Area(gp), ang);
                float a0 = e[0] + (e[1] - e[0]) * 0.3f, b0 = e[0] + (e[1] - e[0]) * 0.55f;
                java.awt.geom.GeneralPath st = AlcAreaFill.strip(xs, ys, pn, ang, a0, b0);
                java.awt.geom.Area want = new java.awt.geom.Area(gp);
                java.awt.geom.Rectangle2D r = new java.awt.geom.Rectangle2D.Float(a0, -2000, b0 - a0, 4000);
                want.intersect(new java.awt.geom.Area(java.awt.geom.AffineTransform.getRotateInstance(Math.toRadians(ang)).createTransformedShape(r)));
                double got = AlcAreaFill.size(new java.awt.geom.Area(st)), exp = AlcAreaFill.size(want);
                need(Math.abs(got - exp) <= Math.max(2, exp * 0.01), "strip of a " + pn + "-point polygon at " + ang + " deg: " + got + " vs " + exp);
            }
        }
        float[] e2 = AlcAreaFill.extent(new float[]{0, 100, 50}, new float[]{0, 0, 80}, 3, 90);
        need(Math.abs(e2[0]) < 0.01 && Math.abs(e2[1] - 80) < 0.01, "extent of points along 90 deg: " + e2[0] + ".." + e2[1]);
        System.out.println("AreaFillCheck OK");
    }
}
