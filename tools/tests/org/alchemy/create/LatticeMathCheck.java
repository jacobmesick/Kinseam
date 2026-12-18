/*
 * Kinseam test: Harmonic Lattice's maths.
 * Run from the repo root after ./build.sh:
 *   javac -cp dist/Kinseam.jar -d /tmp/lm modules-2.0/harmonicLattice/src/org/alchemy/create/LatticeMath.java tools/tests/org/alchemy/create/LatticeMathCheck.java
 *   java -Djava.awt.headless=true -cp /tmp/lm:dist/Kinseam.jar org.alchemy.create.LatticeMathCheck
 */
package org.alchemy.create;

import java.awt.Color;
import java.awt.geom.GeneralPath;
import java.awt.geom.PathIterator;

public class LatticeMathCheck {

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
        // lattice points
        double s = 20;
        double[] p = LatticeMath.node(LatticeMath.SQUARES, s, 2, 3);
        check(near(p[0], 40) && near(p[1], 60), "square node (2,3) at (40,60)");
        p = LatticeMath.node(LatticeMath.TRIANGLES, s, 1, 1);
        check(near(p[0], 30) && near(p[1], 10 * Math.sqrt(3)), "triangle node (1,1) at (30, 17.3)");
        int[][] nt = LatticeMath.neighbours(LatticeMath.TRIANGLES), ns = LatticeMath.neighbours(LatticeMath.SQUARES);
        check(nt.length == 3 && ns.length == 2, "3 string directions on triangles, 2 on squares");
        for (int[] o : nt) {
            double[] q = LatticeMath.node(LatticeMath.TRIANGLES, s, o[0], o[1]);
            check(near(Math.hypot(q[0], q[1]), s), "triangle neighbour is one cell away");
        }
        for (int[] o : ns) {
            double[] q = LatticeMath.node(LatticeMath.SQUARES, s, o[0], o[1]);
            check(near(Math.hypot(q[0], q[1]), s), "square neighbour is one cell away");
        }
        // the cell range covers every node inside a box
        for (int type : new int[]{LatticeMath.TRIANGLES, LatticeMath.SQUARES}) {
            int[] r = LatticeMath.range(type, s, -55, 13, 71, 120);
            boolean all = true;
            for (int i = -30; i <= 30; i++) {
                for (int j = -30; j <= 30; j++) {
                    double[] q = LatticeMath.node(type, s, i, j);
                    boolean in = q[0] >= -55 && q[0] <= 71 && q[1] >= 13 && q[1] <= 120;
                    if (in && (i < r[0] || i > r[1] || j < r[2] || j > r[3])) {
                        all = false;
                    }
                }
            }
            check(all, "range covers the box, type " + type);
        }
        check(LatticeMath.key(3, -4) != LatticeMath.key(-4, 3) && LatticeMath.key(3, -4) == LatticeMath.key(3, -4), "keys tell (i,j) apart");

        // standing waves: pinned at both ends, n humps in between
        for (double n : new double[]{1, 2, 2.5, 3.7, 8}) {
            check(near(LatticeMath.mode(0, n), 0) && near(LatticeMath.mode(1, n), 0), "string pinned at both ends, n=" + n);
        }
        check(near(LatticeMath.mode(0.5, 1), 1), "first harmonic peaks in the middle");
        check(near(LatticeMath.mode(0.5, 2), 0) && near(LatticeMath.mode(0.25, 2), 1), "second harmonic: a node in the middle");
        check(near(LatticeMath.mode(0.3, 2.5), 0.5 * LatticeMath.mode(0.3, 2) + 0.5 * LatticeMath.mode(0.3, 3)), "between harmonics: a blend");

        // pitch picks the harmonic
        check(near(LatticeMath.harmonic(0, 6), 1) && near(LatticeMath.harmonic(1, 6), 6), "lowest note 1, highest note the top harmonic");
        check(near(LatticeMath.harmonic(0.5, 5), 3), "middle note, middle harmonic");
        check(LatticeMath.pitchClass(440) == 9 && LatticeMath.pitchClass(261.63) == 0 && LatticeMath.pitchClass(880) == 9, "A is 9, C is 0, octaves match");
        check(LatticeMath.pitchClass(0) == -1, "no pitch: no class");

        // plucks travel down the stroke
        check(near(LatticeMath.pluck(1000, 1000, 0, 1500, 300), 1), "pluck at the start, at once");
        check(near(LatticeMath.pluck(1100, 1000, 300, 1500, 300), 0), "not reached 300 px down yet");
        check(near(LatticeMath.pluck(1200, 1000, 300, 1500, 300), 1), "reaches 300 px down after 200 ms");
        check(near(LatticeMath.pluck(1500, 1000, 0, 1500, 500), Math.exp(-1)), "decays with tau");
        check(near(LatticeMath.pluck(1500, -1, 0, 1500, 500), 0), "no pluck yet");

        // a string: a closed thin strip between its two ends
        GeneralPath g = new GeneralPath();
        LatticeMath.string(g, 0, 0, 100, 0, 0, 1, 1, 10);
        double[] c = new double[6];
        int pts = 0;
        double minY = 1e9, maxY = -1e9, minX = 1e9, maxX = -1e9;
        for (PathIterator it = g.getPathIterator(null); !it.isDone(); it.next()) {
            if (it.currentSegment(c) != PathIterator.SEG_CLOSE) {
                pts++;
                minY = Math.min(minY, c[1]);
                maxY = Math.max(maxY, c[1]);
                minX = Math.min(minX, c[0]);
                maxX = Math.max(maxX, c[0]);
            }
        }
        check(pts == 4, "a still string is one thin quad: " + pts);
        check(near(minY, -1) && near(maxY, 1) && near(minX, 0) && near(maxX, 100), "still string spans the ends, 2 px wide");
        g = new GeneralPath();
        LatticeMath.string(g, 0, 0, 100, 0, 6, 1, 1, 10);
        double peak = 0;
        pts = 0;
        for (PathIterator it = g.getPathIterator(null); !it.isDone(); it.next()) {
            if (it.currentSegment(c) != PathIterator.SEG_CLOSE) {
                pts++;
                peak = Math.max(peak, Math.abs(c[1]));
            }
        }
        check(pts == 22, "a moving string has 10 pieces a side: " + pts);
        check(near(peak, 7), "it swings by the amplitude (plus half its width): " + peak);

        // colours
        Color[] two = {Color.RED, Color.BLUE};
        check(LatticeMath.paletteAt(two, 0).equals(Color.RED) && LatticeMath.paletteAt(two, 0.5).equals(Color.BLUE), "palette");
        check(LatticeMath.paletteAt(new Color[0], 0).equals(Color.WHITE), "empty palette is white");
        Color n9 = LatticeMath.noteColour(9), n0 = LatticeMath.noteColour(0);
        check(!n9.equals(n0) && LatticeMath.noteColour(12).equals(n0), "twelve note colours, C again after B");
        check(LatticeMath.mix(Color.BLACK, Color.WHITE, 0.5).getRed() == 128, "mix halfway");

        System.out.println(fails == 0 ? "LatticeMathCheck: all passed" : "LatticeMathCheck: " + fails + " failed");
        System.exit(fails == 0 ? 0 : 1);
    }
}
