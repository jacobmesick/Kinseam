package org.alchemy.create;

import java.awt.Color;

/**
 * Headless check of the Tessellation brush's maths.
 * <pre>
 * javac -cp dist/Kinseam.jar -d /tmp/tm modules-2.0/tessellation/src/org/alchemy/create/TessMath.java tools/tests/org/alchemy/create/TessMathCheck.java
 * java -Djava.awt.headless=true -cp /tmp/tm:dist/Kinseam.jar org.alchemy.create.TessMathCheck
 * </pre>
 */
public class TessMathCheck {

    static int fails = 0;

    static void need(boolean ok, String what) {
        if (!ok) {
            System.out.println("FAIL " + what);
            fails++;
        }
    }

    public static void main(String[] args) {
        String[] names = {"Triangles", "Squares", "Hexagons", "Diamonds"};
        int[] corners = {3, 4, 6, 4};
        int[] subs = {2, 1, 1, 3};
        for (int type = 0; type < 4; type++) {
            double s = 20;
            need(TessMath.subCount(type) == subs[type], names[type] + " sub count");
            // the tiles of one cell fill the cell exactly: no gaps, no overlap
            double cell = TessMath.cellArea(type, s), sum = 0;
            for (int k = 0; k < TessMath.subCount(type); k++) {
                double[][] p = TessMath.tile(type, s, 3, -2, k);
                need(p.length == corners[type], names[type] + " corners: " + p.length);
                sum += Math.abs(TessMath.area(p));
            }
            need(Math.abs(sum - cell) < 1e-6, names[type] + " tiles fill the cell: " + sum + " vs " + cell);
            // tile size is about the size asked for
            double[][] p = TessMath.tile(type, s, 0, 0, 0);
            double tileArea = Math.abs(TessMath.area(p));
            need(tileArea > s * s * 0.15 && tileArea < s * s * 1.2, names[type] + " tile area near size^2: " + tileArea);
            // the cell range covers a box: every point in it is inside some tile of the range
            int[] r = TessMath.cellRange(type, s, -50, -40, 70, 30);
            java.util.Random rnd = new java.util.Random(4);
            int missed = 0;
            for (int q = 0; q < 300; q++) {
                double x = -50 + rnd.nextDouble() * 120, y = -40 + rnd.nextDouble() * 70;
                boolean in = false;
                for (int i = r[0]; i <= r[1] && !in; i++) {
                    for (int j = r[2]; j <= r[3] && !in; j++) {
                        for (int k = 0; k < TessMath.subCount(type) && !in; k++) {
                            in = TessMath.contains(TessMath.tile(type, s, i, j, k), x, y);
                        }
                    }
                }
                if (!in) {
                    missed++;
                }
            }
            need(missed == 0, names[type] + " range covers the box (missed " + missed + ")");
        }
        // nearest point on a polyline: distance and arc length
        float[][] line = {{0, 0}, {100, 0}, {100, 100}};
        double[] n = TessMath.nearest(line, 50, 10);
        need(Math.abs(n[0] - 10) < 1e-6 && Math.abs(n[1] - 50) < 1e-6, "nearest on first leg: " + n[0] + "," + n[1]);
        n = TessMath.nearest(line, 110, 60);
        need(Math.abs(n[0] - 10) < 1e-6 && Math.abs(n[1] - 160) < 1e-6, "nearest on second leg: " + n[0] + "," + n[1]);
        n = TessMath.nearest(new float[][]{{5, 5}}, 8, 9);
        need(Math.abs(n[0] - 5) < 1e-6 && n[1] == 0, "nearest to a single point");
        // keys are unique per tile
        need(TessMath.key(1, 2, 0) != TessMath.key(2, 1, 0) && TessMath.key(-1, 0, 2) != TessMath.key(-1, 0, 1), "keys unique");
        // palette
        Color[] rb = {Color.RED, Color.BLUE};
        need(TessMath.paletteAt(rb, 0).equals(Color.RED) && TessMath.paletteAt(rb, 0.5).equals(Color.BLUE)
                && TessMath.paletteAt(rb, 1.0).equals(Color.RED), "palette wraps");
        need(TessMath.paletteAt(new Color[]{Color.GREEN}, 0.3).equals(Color.GREEN)
                && TessMath.paletteAt(new Color[0], 0).equals(Color.WHITE), "palette one colour / empty");
        if (fails > 0) {
            System.exit(1);
        }
        System.out.println("TessMathCheck OK");
    }
}
