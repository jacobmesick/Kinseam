/*
 * Kinseam test: Frequency Bloom's maths.
 * Run from the repo root after ./build.sh:
 *   javac -cp dist/Kinseam.jar -d /tmp/bm modules-2.0/frequencyBloom/src/org/alchemy/create/BloomMath.java tools/tests/org/alchemy/create/BloomMathCheck.java
 *   java -Djava.awt.headless=true -cp /tmp/bm:dist/Kinseam.jar org.alchemy.create.BloomMathCheck
 */
package org.alchemy.create;

import java.awt.Color;

public class BloomMathCheck {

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

    static boolean near(Color a, Color b) {
        return Math.abs(a.getRed() - b.getRed()) <= 1 && Math.abs(a.getGreen() - b.getGreen()) <= 1 && Math.abs(a.getBlue() - b.getBlue()) <= 1;
    }

    public static void main(String[] a) {
        // a petal pointing right from (100, 50): base at inner, tip at inner + length
        double[][] p = BloomMath.petal(100, 50, 0, 5, 40, 8);
        check(p.length == 6, "a petal has 6 points (base, 2 controls, tip, 2 controls)");
        check(near(p[0][0], 105) && near(p[0][1], 50), "base sits 'inner' from the centre");
        check(near(p[3][0], 145) && near(p[3][1], 50), "tip sits inner + length from the centre");
        check(near(p[1][1] - 50, -(p[5][1] - 50)) && near(p[2][1] - 50, -(p[4][1] - 50)), "petal is mirror symmetric");
        check(Math.abs(p[1][1] - 50) <= 8 + 1e-9 && Math.abs(p[1][1] - 50) > 4, "widest control is at the half-width");
        double[][] q = BloomMath.petal(0, 0, Math.PI / 2, 0, 10, 2);
        check(near(q[3][0], 0) && near(q[3][1], 10), "angle turns the petal (pi/2 points down the screen)");

        // openness: rest when quiet, wide open on loud hits, never past 1
        check(near(BloomMath.openness(0.25, 0, 0, 0.7), 0.25 * BloomMath.REST), "silence: the rest openness");
        check(BloomMath.openness(0.25, 0.5, 0, 0.7) > BloomMath.openness(0.25, 0, 0, 0.7), "level opens it");
        check(BloomMath.openness(0.25, 0.5, 1, 0.7) > BloomMath.openness(0.25, 0.5, 0, 0.7), "a hit opens it more");
        check(near(BloomMath.openness(1, 1, 1, 1), 1), "never more than 1");
        check(near(BloomMath.openness(0.25, 1, 1, 0), 0.25 * BloomMath.REST), "React 0: the music does nothing");

        // the hit envelope ripples along the stroke
        check(near(BloomMath.hitEnv(1000, 1000, 0, 200), 1), "full at the hit");
        check(near(BloomMath.hitEnv(1200, 1000, 0, 200), Math.exp(-1)), "decays with tau");
        check(near(BloomMath.hitEnv(1050, 1000, 100, 200), 0), "not yet reached a later bloom");
        check(near(BloomMath.hitEnv(1100, 1000, 100, 200), 1), "reaches the later bloom after its delay");
        check(near(BloomMath.hitEnv(5000, -1, 0, 200), 0), "no hit yet: nothing");

        // layout: rings of petals, or the golden-angle spiral
        check(near(BloomMath.layoutAngle(2, 8, 0, 0), 2 * Math.PI * 2 / 8), "ring layout: evenly round");
        check(near(BloomMath.layoutAngle(2, 8, 1, 0), 2 * Math.PI * 2 / 8 + Math.PI / 8), "next ring sits between");
        check(near(BloomMath.layoutAngle(11, 8, 1, 1), 11 * BloomMath.GOLDEN), "spiral: petal k at k golden angles");

        // ring sizes and bands
        check(BloomMath.petalLength(50, 0, 1) > BloomMath.petalLength(50, 1, 1), "outer ring is longest");
        check(BloomMath.petalLength(50, 0, 0) < BloomMath.petalLength(50, 0, 1), "closed petals are shorter");
        check(BloomMath.petalLength(50, 0, 0) > 0, "a bud still shows");
        check(BloomMath.halfWidth(40, 8, 0) < BloomMath.halfWidth(40, 8, 1), "open petals are wider");
        check(BloomMath.halfWidth(40, 16, 1) < BloomMath.halfWidth(40, 6, 1), "more petals are narrower");
        check(BloomMath.band(0, 3) == BloomMath.BASS && BloomMath.band(1, 3) == BloomMath.MID && BloomMath.band(2, 3) == BloomMath.HIGH, "3 rings: bass, mids, highs from outside in");
        check(BloomMath.band(0, 2) == BloomMath.BASS && BloomMath.band(1, 2) == BloomMath.HIGH, "2 rings: bass and highs");
        check(BloomMath.band(0, 1) == BloomMath.BASS, "1 ring: bass");

        // colours
        Color[] two = {Color.RED, Color.BLUE};
        check(near(BloomMath.ringColour(two, 0, 3, 0), Color.RED), "two colours: outer ring is the first");
        check(near(BloomMath.ringColour(two, 2, 3, 0), Color.BLUE), "two colours: inner ring is the second");
        check(near(BloomMath.ringColour(two, 0, 1, 0), Color.RED), "one ring: the first colour");
        check(near(BloomMath.ringColour(new Color[0], 0, 3, 0), Color.WHITE), "empty palette is white");
        check(BloomMath.spectrum().length == 6, "spectrum has 6 hues");

        // a crowded canvas sheds gold rims, outer ring last
        check(BloomMath.rimRings(1500, 1500) == 3, "within budget: every ring has its rim");
        check(BloomMath.rimRings(1501, 1500) == 1, "over budget: the outer ring only");
        check(BloomMath.rimRings(3001, 1500) == 0, "over twice the budget: no rims");

        // growing in: starts at 0, overshoots a little, settles at 1
        check(near(BloomMath.grow(0), 0) && near(BloomMath.grow(1), 1) && near(BloomMath.grow(2), 1), "grow runs 0 to 1 and stays");
        double peak = 0;
        for (int i = 0; i <= 100; i++) {
            peak = Math.max(peak, BloomMath.grow(i / 100.0));
        }
        check(peak > 1.02 && peak < 1.2, "grow overshoots a little: " + peak);

        System.out.println(fails == 0 ? "BloomMathCheck: all passed" : "BloomMathCheck: " + fails + " failed");
        System.exit(fails == 0 ? 0 : 1);
    }
}
