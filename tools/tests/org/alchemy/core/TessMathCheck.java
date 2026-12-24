package org.alchemy.core;

import java.awt.Color;

/**
 * Headless check of the Tessellation brush's maths.
 * <pre>
 * Run with the core checks (it is in the core now, AlcTessMath):
 *   bash checks.sh TessMathCheck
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

    static boolean convex(double[][] p) {
        int sign = 0;
        for (int q = 0; q < p.length; q++) {
            double[] a = p[q], b = p[(q + 1) % p.length], c = p[(q + 2) % p.length];
            double cr = (b[0] - a[0]) * (c[1] - b[1]) - (b[1] - a[1]) * (c[0] - b[0]);
            if (Math.abs(cr) < 1e-9) {
                continue;
            }
            int sg = cr > 0 ? 1 : -1;
            if (sign != 0 && sg != sign) {
                return false;
            }
            sign = sg;
        }
        return true;
    }

    /** within 1e-6 of a tile's edge: a point there belongs to two tiles, so it isn't counted */
    static boolean nearEdge(double[][] p, double x, double y) {
        for (int q = 0; q < p.length; q++) {
            double[] a = p[q], b = p[(q + 1) % p.length];
            double dx = b[0] - a[0], dy = b[1] - a[1], l2 = dx * dx + dy * dy;
            double t = Math.max(0, Math.min(1, ((x - a[0]) * dx + (y - a[1]) * dy) / l2));
            if (Math.hypot(x - a[0] - dx * t, y - a[1] - dy * t) < 1e-6) {
                return true;
            }
        }
        return false;
    }

    public static void main(String[] args) {
        String[] names = {"Triangles", "Squares", "Hexagons", "Diamonds", "Bricks", "Basketweave", "Herringbone",
            "Octagons & Squares", "Hexagons & Triangles", "Squares & Triangles", "Cairo", "Kites"};
        int[] subs = {2, 1, 1, 3, 1, 2, 2, 2, 3, 6, 4, 6};
        need(AlcTessMath.COUNT == 12, "twelve tilings: " + AlcTessMath.COUNT);
        for (int type = 0; type < 12; type++) {
            double s = 20;
            need(AlcTessMath.subCount(type) == subs[type], names[type] + " sub count");
            need(names[type].equals(AlcTessMath.NAMES[type]), names[type] + " name: " + AlcTessMath.NAMES[type]);
            // the tiles of one cell fill the cell exactly, anywhere on the grid
            for (int[] cell : new int[][]{{3, -2}, {-7, 5}}) {
                double area = AlcTessMath.cellArea(type, s), sum = 0;
                for (int k = 0; k < AlcTessMath.subCount(type); k++) {
                    double[][] p = AlcTessMath.tile(type, s, cell[0], cell[1], k);
                    need(p.length >= 3 && convex(p), names[type] + " tile " + k + " is convex");
                    sum += Math.abs(AlcTessMath.area(p));
                    int kd = AlcTessMath.kind(type, cell[0], cell[1], k);
                    need(kd == 0 || kd == 1, names[type] + " kind 0/1");
                }
                need(Math.abs(sum - area) < 1e-6, names[type] + " tiles fill the cell: " + sum + " vs " + area);
            }
            // tile size is about the size asked for
            double[][] p = AlcTessMath.tile(type, s, 0, 0, 0);
            double tileArea = Math.abs(AlcTessMath.area(p));
            need(tileArea > s * s * 0.04 && tileArea < s * s * 1.2, names[type] + " tile area near size^2: " + tileArea);
            // every point is inside exactly one tile (no gaps, no overlaps), near and far from the origin
            for (double[] c : new double[][]{{0, 0}, {500, -300}, {-420, 260}}) {
                int[] r = AlcTessMath.cellRange(type, s, c[0] - 50, c[1] - 40, c[0] + 70, c[1] + 30);
                java.util.Random rnd = new java.util.Random(4);
                int bad = 0;
                for (int q = 0; q < 400; q++) {
                    double x = c[0] - 50 + rnd.nextDouble() * 120, y = c[1] - 40 + rnd.nextDouble() * 70;
                    int in = 0;
                    boolean edge = false;
                    for (int i = r[0]; i <= r[1]; i++) {
                        for (int j = r[2]; j <= r[3]; j++) {
                            for (int k = 0; k < AlcTessMath.subCount(type); k++) {
                                double[][] t = AlcTessMath.tile(type, s, i, j, k);
                                if (nearEdge(t, x, y)) {
                                    edge = true;
                                } else if (AlcTessMath.contains(t, x, y)) {
                                    in++;
                                }
                            }
                        }
                    }
                    if (!edge && in != 1) {
                        bad++;
                    }
                }
                need(bad == 0, names[type] + " covers every point once near (" + c[0] + "," + c[1] + "): " + bad + " bad");
            }
        }
        int[] sides = {3, 4, 6, 4, 4, 4, 4, 8, 6, 4, 5, 4};   // tile 0 of each
        for (int type = 0; type < 12; type++) {
            need(AlcTessMath.tile(type, 20, 2, 1, 0).length == sides[type], AlcTessMath.NAMES[type] + " first tile sides");
        }
        need(AlcTessMath.tile(AlcTessMath.CAIRO, 20, 0, 0, 3).length == 5 && AlcTessMath.tile(AlcTessMath.SNUB, 20, 0, 0, 5).length == 3,
                "Cairo tiles are pentagons, the snub tiling's last are triangles");
        for (int k = 0; k < 6; k++) {
            for (int k2 = k + 1; k2 < 6; k2++) {
                need(AlcTessMath.key(-3, 4, k) != AlcTessMath.key(-3, 4, k2), "keys unique for six tiles a cell");
            }
        }
        // nearest point on a polyline: distance and arc length
        float[][] line = {{0, 0}, {100, 0}, {100, 100}};
        double[] n = AlcTessMath.nearest(line, 50, 10);
        need(Math.abs(n[0] - 10) < 1e-6 && Math.abs(n[1] - 50) < 1e-6, "nearest on first leg: " + n[0] + "," + n[1]);
        n = AlcTessMath.nearest(line, 110, 60);
        need(Math.abs(n[0] - 10) < 1e-6 && Math.abs(n[1] - 160) < 1e-6, "nearest on second leg: " + n[0] + "," + n[1]);
        n = AlcTessMath.nearest(new float[][]{{5, 5}}, 8, 9);
        need(Math.abs(n[0] - 5) < 1e-6 && n[1] == 0, "nearest to a single point");
        // keys are unique per tile
        need(AlcTessMath.key(1, 2, 0) != AlcTessMath.key(2, 1, 0) && AlcTessMath.key(-1, 0, 2) != AlcTessMath.key(-1, 0, 1), "keys unique");
        // palette
        Color[] rb = {Color.RED, Color.BLUE};
        need(AlcTessMath.paletteAt(rb, 0).equals(Color.RED) && AlcTessMath.paletteAt(rb, 0.5).equals(Color.BLUE)
                && AlcTessMath.paletteAt(rb, 1.0).equals(Color.RED), "palette wraps");
        need(AlcTessMath.paletteAt(new Color[]{Color.GREEN}, 0.3).equals(Color.GREEN)
                && AlcTessMath.paletteAt(new Color[0], 0).equals(Color.WHITE), "palette one colour / empty");
        if (fails > 0) {
            System.exit(1);
        }
        System.out.println("TessMathCheck OK");
    }
}
