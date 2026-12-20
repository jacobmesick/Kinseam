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

        if (fails > 0) {
            System.out.println(fails + " failed");
            System.exit(1);
        }
        System.out.println("AreaFillCheck OK");
    }
}
