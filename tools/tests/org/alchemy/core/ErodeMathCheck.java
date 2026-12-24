/*
 * Kinseam test: Erode's maths.
 * Run from the repo root after ./build.sh:
 *   javac -cp dist/Kinseam.jar -d /tmp/em modules-2.0/erode/src/org/alchemy/affect/AlcErodeMath.java tools/tests/org/alchemy/affect/ErodeMathCheck.java
 *   java -Djava.awt.headless=true -cp /tmp/em:dist/Kinseam.jar org.alchemy.core.ErodeMathCheck
 */
package org.alchemy.core;

import java.awt.geom.Area;
import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;
import java.util.Random;

public class ErodeMathCheck {

    static int fails;

    static void check(boolean ok, String what) {
        if (!ok) {
            fails++;
            System.out.println("FAIL: " + what);
        }
    }

    static boolean near(double a, double b) {
        return Math.abs(a - b) < 1e-6;
    }

    static double area(java.awt.Shape s) {
        // pixel count on a coarse grid: enough to compare
        Rectangle2D b = s.getBounds2D();
        int n = 0;
        for (double x = b.getMinX(); x < b.getMaxX(); x += 1) {
            for (double y = b.getMinY(); y < b.getMaxY(); y += 1) {
                if (s.contains(x + 0.5, y + 0.5)) {
                    n++;
                }
            }
        }
        return n;
    }

    public static void main(String[] a) {
        // ageing: a stroke takes Life bars; 4 bars at 120 BPM = 8 s
        double bar = 2000;
        check(near(AlcErodeMath.step(0, 1000, bar, 4), 1000 / 8000.0), "one second of an 8 s life");
        check(near(AlcErodeMath.step(0.99, 1000, bar, 4), 1), "never past 1");
        check(AlcErodeMath.step(0.2, 16, bar, 1) > AlcErodeMath.step(0.2, 16, bar, 8), "shorter life ages faster");
        check(near(AlcErodeMath.chip(0.5, 0), 0.5) && AlcErodeMath.chip(0.5, 50) > 0.5, "a kick chips some off");
        check(near(AlcErodeMath.chip(0.98, 100), 1), "a chip never goes past 1");

        // steps: the outline is only rebuilt when the step changes
        check(AlcErodeMath.stage(0, 12) == 0 && AlcErodeMath.stage(0.5, 12) == 6 && AlcErodeMath.stage(1, 12) == 12, "stages");

        // fading: whole until the last quarter, then gone at 1
        check(near(AlcErodeMath.fade(0), 1) && near(AlcErodeMath.fade(0.7), 1), "whole while it erodes");
        check(near(AlcErodeMath.fade(1), 0), "gone at the end");
        check(AlcErodeMath.fade(0.8) > AlcErodeMath.fade(0.9), "fades out over the last quarter");

        // thinning lines
        check(near(AlcErodeMath.width(10, 0, 60), 10), "full width at first");
        check(AlcErodeMath.width(10, 1, 60) < 10 && AlcErodeMath.width(10, 1, 60) >= 0.4 * 10 - 1e-9, "thinner at the end, not to nothing");
        check(near(AlcErodeMath.width(10, 1, 0), 10), "Thin 0 keeps the width");

        // bites: radius grows with age, Crumble scales it, none at the start
        check(near(AlcErodeMath.bite(8, 0, 50), 0), "no bites at first");
        check(AlcErodeMath.bite(8, 0.5, 50) < AlcErodeMath.bite(8, 1, 50), "bites grow");
        check(AlcErodeMath.bite(8, 1, 100) > AlcErodeMath.bite(8, 1, 20), "Crumble makes them bigger");

        // seeds come from the outline (edges erode first) and stay put
        float[] outline = {0, 0, 200, 0, 200, 40, 0, 40};
        float[] s1 = AlcErodeMath.seeds(new Random(7), outline, 30, 6);
        float[] s2 = AlcErodeMath.seeds(new Random(7), outline, 30, 6);
        check(s1.length == 30 * 3, "x, y, size per seed");
        check(java.util.Arrays.equals(s1, s2), "same seed, same bites");
        boolean onEdge = true;
        for (int i = 0; i < 30; i++) {
            float x = s1[i * 3], y = s1[i * 3 + 1];
            onEdge &= x >= -1 && x <= 201 && y >= -1 && y <= 41;
            check(s1[i * 3 + 2] > 0, "bite sizes are positive");
        }
        check(onEdge, "bites start on the stroke");

        // eroding a filled shape takes area away, more as it ages, and stays inside the original
        GeneralPath box = new GeneralPath();
        box.moveTo(0, 0);
        box.lineTo(200, 0);
        box.lineTo(200, 40);
        box.lineTo(0, 40);
        box.closePath();
        double full = area(box);
        GeneralPath e1 = AlcErodeMath.erode(box, s1, 0.3, 60);
        GeneralPath e2 = AlcErodeMath.erode(box, s1, 0.9, 60);
        double a1 = area(e1), a2 = area(e2);
        check(a1 < full && a2 < a1, "more is gone as it ages: " + full + " > " + a1 + " > " + a2);
        check(a2 > 0, "something is left before the end");
        Area out = new Area(e2);
        out.subtract(new Area(box));
        check(out.isEmpty(), "nothing grows outside the stroke");
        check(near(area(AlcErodeMath.erode(box, s1, 0, 60)), full), "age 0 is the stroke as drawn");

        // pits: some bites start inside the stroke, not only on its edge
        float[] pits = AlcErodeMath.pits(new Random(5), box, 10, 6);
        check(pits.length == 10 * 3, "x, y, size per pit");
        boolean inside = true;
        for (int i = 0; i < 10; i++) {
            inside &= box.contains(pits[i * 3], pits[i * 3 + 1]);
        }
        check(inside, "pits are inside the stroke");
        check(AlcErodeMath.pits(new Random(5), new GeneralPath(), 10, 6).length == 0, "an empty stroke has no pits");

        // lines break into dashes: the gaps grow
        float[] line = {0, 0, 300, 0};
        double l1 = AlcErodeMath.dashedLength(AlcErodeMath.dash(line, new Random(3), 0.3, 60));
        double l2 = AlcErodeMath.dashedLength(AlcErodeMath.dash(line, new Random(3), 0.9, 60));
        check(near(AlcErodeMath.dashedLength(AlcErodeMath.dash(line, new Random(3), 0, 60)), 300), "whole line at first");
        check(l1 < 300 && l2 < l1 && l2 > 0, "gaps grow: " + l1 + " > " + l2);

        System.out.println(fails == 0 ? "ErodeMathCheck OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
