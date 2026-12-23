package org.alchemy.core;

import java.awt.BasicStroke;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.util.ArrayList;
import java.util.List;

/**
 * Kinseam test: a Driftwood piece made of several layers (Leaf: a wide see-through halo, a fill and
 * a thin rim) bumps with its outer silhouette only - one ring of particles round everything solid,
 * not a ring for every edge of every layer - so a few touching leaves stay cheap to step.
 */
public class DriftLayersCheck {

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

    /** a leaf as Brush Lab hands it over: halo outline 16, fill, rim outline 4 (all the same ellipse) */
    static List<Shape> leaf(float x, float y) {
        Ellipse2D.Float e = new Ellipse2D.Float(x, y, 50, 80);
        List<Shape> out = new ArrayList<Shape>();
        out.add(stroked(e, 16));
        out.add(e);
        out.add(stroked(e, 4));
        return out;
    }

    public static void main(String[] a) {
        AlcDrift.Body b = AlcDrift.body(leaf(100, 100), 10, 90, 40);
        // its silhouette: the ellipse grown by 8 px each side, about 66 x 96; perimeter ~ 260 px
        double per = Math.PI * (3 * (33 + 48) - Math.sqrt((3 * 33 + 48) * (33 + 3 * 48)));
        int want = (int) Math.round(per / AlcDrift.R);
        need(b != null && Math.abs(b.count() - want) <= want / 10 + 2,
                "a three-layer leaf has one ring of particles round its outside: " + (b == null ? 0 : b.count()) + " (about " + want + ")");
        float reachWant = 48 + AlcDrift.R;   // the farthest particle, plus its own radius
        need(b != null && Math.abs(b.reach - reachWant) < 3, "and reaches to the halo's outer edge: " + (b == null ? 0 : b.reach) + " px");

        AlcDrift.Body one = AlcDrift.body(java.util.Collections.<Shape>singletonList(new Ellipse2D.Float(0, 0, 50, 80)), 10, 90, 40);
        int perOne = (int) Math.round(Math.PI * (3 * (25 + 40) - Math.sqrt((3 * 25 + 40) * (25 + 3 * 40))) / AlcDrift.R);
        need(one != null && Math.abs(one.count() - perOne) <= 2, "a single shape is lined as before: " + (one == null ? 0 : one.count()));

        // seven leaves piled up touching, as they gather against a wall: a step stays quick
        List<AlcDrift.Body> pile = new ArrayList<AlcDrift.Body>();
        for (int k = 0; k < 7; k++) {
            AlcDrift.Body p = AlcDrift.body(leaf(300 + (k % 4) * 45, 300 + (k / 4) * 70), 10, 90, 40);
            p.w = 3;   // spinning, so the step takes substeps as in a lively pond
            pile.add(p);
        }
        long best = Long.MAX_VALUE;
        for (int s = 0; s < 40; s++) {
            long t0 = System.nanoTime();
            AlcDrift.step(pile, null, null, true, 1280, 720, 1 / 60f);
            best = Math.min(best, System.nanoTime() - t0);
        }
        System.out.println(String.format("     seven touching leaves: %.2f ms a water step", best / 1e6));
        need(best < 2_000_000L, "seven touching leaves step in under 2 ms: " + String.format("%.2f ms", best / 1e6));

        System.out.println(fails == 0 ? "DRIFT LAYERS CHECKS OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
