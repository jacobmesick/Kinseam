package org.alchemy.core;

import java.awt.BasicStroke;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;

/**
 * Kinseam test: the wall map with floating pieces keeps its still part between builds and draws
 * only the pieces again on top (the same map as drawing it all afresh), and a floating piece is
 * drawn as its one outline, not every layer.
 */
public class WallsOverCheck {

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

    static List<Shape> layers(float x, float y) {
        Ellipse2D.Float e = new Ellipse2D.Float(x, y, 50, 80);
        List<Shape> out = new ArrayList<Shape>();
        out.add(stroked(e, 16));
        out.add(e);
        out.add(stroked(e, 4));
        return out;
    }

    /** a box with an open top (a container) and a bar: the still walls */
    static void still(AlcWalls w) {
        w.line(new Rectangle2D.Float(100, 300, 400, 300), 6);
        w.fill(new Rectangle2D.Float(800, 100, 40, 500));
    }

    static boolean same(AlcWalls a, AlcWalls b) {
        if (!java.util.Arrays.equals(a.cells(), b.cells())) {
            return false;
        }
        for (float y = 5; y < 720; y += 13) {
            for (float x = 5; x < 1280; x += 13) {
                if (Math.abs(a.distance(x, y) - b.distance(x, y)) > 1e-4f || a.enclosed(x, y) != b.enclosed(x, y)) {
                    return false;
                }
            }
        }
        return true;
    }

    public static void main(String[] args) {
        AlcDrift.Body leaf = AlcDrift.body(layers(300, 380), 10, 90, 40);
        Shape out = leaf.outline();
        need(out != null, "a floating piece has its one outline to be a wall with");
        Rectangle2D ob = out == null ? new Rectangle2D.Float() : out.getBounds2D();
        need(Math.abs(ob.getWidth() - 66) < 1.5 && Math.abs(ob.getHeight() - 96) < 1.5,
                "its outline is everything solid together (the halo's outer edge): "
                + String.format("%.0f x %.0f", ob.getWidth(), ob.getHeight()));

        // the leaf moved and turned: drawn afresh, and drawn over the kept still part
        leaf.cx += 37;
        leaf.cy -= 21;
        leaf.angle = 0.6f;
        Shape moved = leaf.move().createTransformedShape(out);
        AlcWalls fresh = new AlcWalls(1280, 720, 160);
        fresh.begin();
        still(fresh);
        fresh.fill(moved);
        fresh.end();

        AlcWalls over = new AlcWalls(1280, 720, 160);
        need(over.beginOver(7), "the first build draws the still part");
        still(over);
        over.keepBase();
        over.fill(AffineTransform.getTranslateInstance(-60, 0).createTransformedShape(out));   // where it was before
        over.end();
        need(!over.beginOver(7), "the next build keeps it (nothing still changed)");
        over.fill(moved, leaf.outlineHalf());
        over.end();
        need(same(fresh, over), "kept still part + the piece drawn on top: the same map as drawing it all afresh");
        need(over.beginOver(8), "a still wall changed: the still part is drawn again");
        over.end();

        // drawing 216 leaves: their one outline each against their three layers each
        List<Shape> one = new ArrayList<Shape>(), three = new ArrayList<Shape>();   // three: the leaves' ellipses
        List<Float> halves = new ArrayList<Float>();
        for (int k = 0; k < 216; k++) {
            float x = 20 + (k % 18) * 62, y = 20 + (k / 18) * 58;
            AlcDrift.Body b = AlcDrift.body(layers(x, y), 10, 90, 40);
            one.add(b.outline());
            halves.add(b.outlineHalf());
            three.add(new Ellipse2D.Float(x, y, 50, 80));
        }
        long bestOne = Long.MAX_VALUE, bestThree = Long.MAX_VALUE;
        AlcWalls w = new AlcWalls(1280, 720, 160);
        for (int r = 0; r < 15; r++) {
            long t0 = System.nanoTime();
            w.beginOver(1);
            for (int i = 0; i < one.size(); i++) {
                w.fill(one.get(i), halves.get(i));
            }
            w.end();
            bestOne = Math.min(bestOne, System.nanoTime() - t0);
            t0 = System.nanoTime();
            w.begin();
            for (Shape e : three) {   // as Brush Lab drew them: halo line 16, fill, rim line 4
                w.line(e, 16);
                w.fill(e);
                w.line(e, 4);
            }
            w.end();
            bestThree = Math.min(bestThree, System.nanoTime() - t0);
        }
        System.out.println(String.format("     216 leaves into the wall map: %.2f ms as outlines, %.2f ms as layers", bestOne / 1e6, bestThree / 1e6));
        need(bestOne < bestThree * 0.6, "as one outline each they draw in under 60% of the time: "
                + String.format("%.0f%%", 100.0 * bestOne / bestThree));

        System.out.println(fails == 0 ? "WALLS OVER CHECKS OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
