/*
 * Kinseam test: Silk Ribbon's maths.
 * Run from the repo root after ./build.sh:
 *   javac -cp dist/Kinseam.jar -d /tmp/sm modules-2.0/silkRibbon/src/org/alchemy/create/SilkMath.java tools/tests/org/alchemy/create/SilkMathCheck.java
 *   java -Djava.awt.headless=true -cp /tmp/sm:dist/Kinseam.jar org.alchemy.create.SilkMathCheck
 */
package org.alchemy.create;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

public class SilkMathCheck {

    static int fails;

    static void check(boolean ok, String what) {
        if (!ok) {
            fails++;
            System.out.println("FAIL: " + what);
        }
    }

    static boolean near(Color a, Color b) {
        return Math.abs(a.getRed() - b.getRed()) <= 1 && Math.abs(a.getGreen() - b.getGreen()) <= 1 && Math.abs(a.getBlue() - b.getBlue()) <= 1;
    }

    static double maxAmp(double u, double rPh, double rFq) {
        double m = 0;
        for (int i = 0; i <= 20000; i++) {
            m = Math.max(m, Math.abs(SilkMath.sway(i / 20000.0, 0.7, u, 0, rPh, rFq, 50)));
        }
        return m;
    }

    public static void main(String[] a) {
        Color[] rb = {Color.RED, Color.BLUE};
        check(near(SilkMath.paletteAt(rb, 0), Color.RED), "palette at 0 is red");
        check(near(SilkMath.paletteAt(rb, 0.5), Color.BLUE), "palette at 0.5 is blue");
        check(near(SilkMath.paletteAt(rb, 1.0), Color.RED), "palette wraps at 1");
        check(near(SilkMath.paletteAt(rb, -0.5), Color.BLUE), "palette wraps below 0");
        check(near(SilkMath.paletteAt(new Color[]{Color.GREEN}, 0.3), Color.GREEN), "one-colour palette");
        check(near(SilkMath.paletteAt(new Color[0], 0), Color.WHITE), "empty palette is white");
        check(near(SilkMath.paletteAt(null, 0), Color.WHITE), "null palette is white");
        check(SilkMath.spectrum().length == 6, "spectrum has 6 hues");
        check(SilkMath.taper(0) < 0.01 && SilkMath.taper(1) < 0.01, "taper is 0 at the ends");
        check(Math.abs(SilkMath.taper(0.5) - 1) < 1e-9, "taper is 1 in the middle");
        double r = 0.42;
        check(SilkMath.colourOffset(-1, 0, r, 0) < SilkMath.colourOffset(1, 0, r, 0), "weave 0 offsets follow u");
        check(Math.abs(SilkMath.colourOffset(-0.3, 1, r, 1.7) - r) < 1e-12, "weave 1 offset is the strand's own value");
        check(Math.abs(maxAmp(-0.5, 1.0, 2.5) - 3.5) < 1e-3 && Math.abs(maxAmp(0.5, 5.0, 5.5) - 3.5) < 1e-3, "phase 0: every strand sways 3.5 px");
        check(Math.abs(SilkMath.sheenAlpha(0.6 / (Math.PI * 1.3)) - 0.9) < 1e-9, "sheen peaks at 0.9");
        List<float[]> line = new ArrayList<float[]>();
        line.add(new float[]{0, 0});
        line.add(new float[]{40, 0});
        line.add(new float[]{100, 0});
        float[][] rs = SilkMath.resample(line, 10);
        check(rs.length == 11, "100 px line at step 10 gives 11 points, got " + rs.length);
        for (int i = 1; i < rs.length; i++) {
            check(Math.abs(Math.hypot(rs[i][0] - rs[i - 1][0], rs[i][1] - rs[i - 1][1]) - 10) < 0.01, "even spacing at " + i);
        }
        List<float[]> one = new ArrayList<float[]>();
        one.add(new float[]{5, 5});
        check(SilkMath.resample(one, 10).length == 1, "one point gives one point");
        if (fails > 0) {
            System.exit(1);
        }
        System.out.println("SilkMathCheck OK");
    }
}
