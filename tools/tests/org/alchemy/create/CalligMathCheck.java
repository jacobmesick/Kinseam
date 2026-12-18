/*
 * Kinseam test: Waveform Calligraphy's maths.
 * Run from the repo root after ./build.sh:
 *   javac -cp dist/Kinseam.jar -d /tmp/cm modules-2.0/waveformCalligraphy/src/org/alchemy/create/CalligMath.java tools/tests/org/alchemy/create/CalligMathCheck.java
 *   java -Djava.awt.headless=true -cp /tmp/cm:dist/Kinseam.jar org.alchemy.create.CalligMathCheck
 */
package org.alchemy.create;

import java.awt.geom.GeneralPath;
import java.awt.geom.PathIterator;
import java.awt.geom.Rectangle2D;

public class CalligMathCheck {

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

    public static void main(String[] a) {
        // the broad nib: thickest across it, the hairline along it
        double nib = Math.toRadians(30);
        check(near(CalligMath.nib(nib, nib, 0.1), 0.1), "moving along the nib: hairline");
        check(near(CalligMath.nib(nib + Math.PI / 2, nib, 0.1), 1), "moving across the nib: full width");
        check(near(CalligMath.nib(nib + Math.PI, nib, 0.1), 0.1), "backwards along the nib: hairline too");
        check(CalligMath.nib(nib + 0.5, nib, 0.1) > 0.1 && CalligMath.nib(nib + 0.5, nib, 0.1) < 1, "in between");

        // ends taper in, the middle is full
        check(near(CalligMath.taper(0, 200, 20), 0) && near(CalligMath.taper(200, 200, 20), 0), "ends are points");
        check(near(CalligMath.taper(100, 200, 20), 1), "middle is full");
        check(CalligMath.taper(5, 200, 20) < CalligMath.taper(15, 200, 20), "tapers in");
        check(CalligMath.taper(5, 8, 20) >= 0 && CalligMath.taper(4, 8, 20) <= 1, "short strokes stay in range");

        // recording the waveform: the newest 'count' slices of 'stride' samples, each averaged
        // (a smooth edge, not aliased steps), oldest first
        float[] w = new float[100];
        for (int i = 0; i < 100; i++) {
            w[i] = i;
        }
        float[] r = CalligMath.record(w, 100, 3, 10);
        check(r.length == 3 && near(r[0], 74.5) && near(r[1], 84.5) && near(r[2], 94.5), "newest 3 slices of 10, averaged: " + r[0] + " " + r[1] + " " + r[2]);
        r = CalligMath.record(w, 100, 30, 10);
        check(near(r[0], 0) && near(r[29], 94.5), "never reaches before the start: " + r[0]);
        float[] alt = new float[100];
        for (int i = 0; i < 100; i++) {
            alt[i] = i % 2 == 0 ? 1 : -1;
        }
        check(Math.abs(CalligMath.record(alt, 100, 1, 10)[0]) < 1e-6, "a fast buzz averages out");
        check(CalligMath.record(null, 0, 4, 10).length == 4 && CalligMath.record(null, 0, 4, 10)[0] == 0, "no waveform: flat");

        // recorded values ease on from the last point, so the edge flows on between pen moves
        float[] f = CalligMath.follow(0, new float[]{1, 1, 1}, 0.5f);
        check(near(f[0], 0.5) && near(f[1], 0.75) && near(f[2], 0.875), "eases towards the new values: " + f[0] + " " + f[1] + " " + f[2]);
        f = CalligMath.follow(0.2f, new float[]{-1, 1}, 1f);
        check(near(f[0], -1) && near(f[1], 1), "k 1: no easing");
        check(CalligMath.follow(0.3f, new float[0], 0.5f).length == 0, "nothing new: nothing");

        // the waveform scaled to its recent peak
        check(near(CalligMath.norm(0.1f, 0.2f), 0.5), "half the peak is 0.5");
        check(near(CalligMath.norm(0.01f, 0.001f), 0.2), "near silence is not blown up");
        check(near(CalligMath.norm(0.9f, 0.2f), 1), "never past 1");

        // drying
        check(near(CalligMath.wet(100000, 0), 1), "Dry 0: wet for ever");
        check(near(CalligMath.wet(4000, 5), 1), "wet until the dry time");
        check(near(CalligMath.wet(5500, 5), 0.5), "drying over a second");
        check(near(CalligMath.wet(7000, 5), 0), "then dry");

        // the outline: a closed shape round the stroke, its half-widths each side
        float[][] pts = new float[11][];
        for (int i = 0; i <= 10; i++) {
            pts[i] = new float[]{i * 10, 50};
        }
        double[] left = new double[11], right = new double[11];
        java.util.Arrays.fill(left, 4);
        java.util.Arrays.fill(right, 6);
        GeneralPath g = new GeneralPath();
        CalligMath.outline(g, pts, 11, left, right);
        Rectangle2D b = g.getBounds2D();
        check(near(b.getMinX(), 0) && near(b.getMaxX(), 100), "outline spans the stroke");
        check(near(b.getHeight(), 10), "outline is left + right wide: " + b.getHeight());
        int n = 0;
        double[] c = new double[6];
        for (PathIterator it = g.getPathIterator(null); !it.isDone(); it.next()) {
            if (it.currentSegment(c) != PathIterator.SEG_CLOSE) {
                n++;
            }
        }
        check(n == 22, "one point each side per sample: " + n);
        GeneralPath one = new GeneralPath();
        CalligMath.outline(one, pts, 1, left, right);
        check(one.getCurrentPoint() == null, "a single sample draws nothing");

        System.out.println(fails == 0 ? "CalligMathCheck: all passed" : "CalligMathCheck: " + fails + " failed");
        System.exit(fails == 0 ? 0 : 1);
    }
}
