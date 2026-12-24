/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Tessellation brush maths
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;

/**
 * The tilings, in the grid's own frame: a lattice of cells (i, j), each split into one to six
 * tiles. Triangles: rhombic cells of two triangles. Squares. Hexagons: one per cell. Diamonds:
 * each hexagon split into three rhombi from its centre (tumbling blocks). Bricks: rows offset by
 * half a brick. Basketweave: square blocks of two bricks, turning by cell. Herringbone: 2:1 bricks
 * in a zigzag. Octagons & Squares (4.8.8). Hexagons & Triangles (trihexagonal, 3.6.3.6). Squares &
 * Triangles (snub square, 3.3.4.3.4). Cairo: pentagons, the snub square tiling's dual. Kites: each
 * hexagon split into six kites. Every tile is convex.
 */
public final class AlcTessMath {

    public static final int TRIANGLES = 0, SQUARES = 1, HEXAGONS = 2, DIAMONDS = 3, BRICKS = 4, BASKETWEAVE = 5,
            HERRINGBONE = 6, OCTAGONS = 7, TRIHEX = 8, SNUB = 9, CAIRO = 10, KITES = 11;
    public static final int COUNT = 12;
    public static final String[] NAMES = {"Triangles", "Squares", "Hexagons", "Diamonds", "Bricks", "Basketweave", "Herringbone",
        "Octagons & Squares", "Hexagons & Triangles", "Squares & Triangles", "Cairo", "Kites"};
    private static final double R3 = Math.sqrt(3), R2 = Math.sqrt(2);
    /** the snub square and Cairo motifs, for a cell of size 1 */
    private static final double[][][] SNUB_UNIT = snubUnit(), CAIRO_UNIT = cairoUnit();

    private AlcTessMath() {
    }

    public static int subCount(int type) {
        switch (type) {
            case TRIANGLES:
            case BASKETWEAVE:
            case HERRINGBONE:
            case OCTAGONS:
                return 2;
            case DIAMONDS:
            case TRIHEX:
                return 3;
            case CAIRO:
                return 4;
            case SNUB:
            case KITES:
                return 6;
            default:
                return 1;
        }
    }

    /**
     * 0 or 1: in the mixed tilings the kind of shape (octagon / square, hexagon / triangle,
     * square / triangle); in Basketweave, Herringbone, Cairo and Kites which way the tile lies.
     */
    public static int kind(int type, int i, int j, int k) {
        switch (type) {
            case OCTAGONS:
            case HERRINGBONE:
                return k;
            case TRIHEX:
                return k == 0 ? 0 : 1;
            case SNUB:
                return k < 2 ? 0 : 1;
            case BASKETWEAVE:
                return (i + j) & 1;
            case CAIRO:
            case KITES:
                return k & 1;
            default:
                return 0;
        }
    }

    /** True for the tilings that mix two kinds of shape */
    public static boolean mixed(int type) {
        return type == OCTAGONS || type == TRIHEX || type == SNUB;
    }

    /** The lattice: {ax, ay, bx, by} */
    private static double[] basis(int type, double s) {
        switch (type) {
            case TRIANGLES:
                return new double[]{s, 0, s / 2, s * R3 / 2};
            case SQUARES:
            case BASKETWEAVE:
            case OCTAGONS:
            case SNUB:
            case CAIRO:
                return new double[]{s, 0, 0, s};
            case BRICKS:
                return new double[]{s, 0, s / 2, s / 2};
            case HERRINGBONE: {
                double u = s / 2;
                return new double[]{u, u, 2 * u, -2 * u};
            }
            case TRIHEX: {
                double e = s / 2;
                return new double[]{2 * e, 0, e, e * R3};
            }
            default: {
                double r = s / 2;   // hexagon corner radius
                return new double[]{R3 * r, 0, R3 * r / 2, 1.5 * r};
            }
        }
    }

    public static double cellArea(int type, double s) {
        double[] b = basis(type, s);
        return Math.abs(b[0] * b[3] - b[1] * b[2]);
    }

    private static double[][] rect(double x0, double y0, double x1, double y1) {
        return new double[][]{{x0, y0}, {x1, y0}, {x1, y1}, {x0, y1}};
    }

    private static double[][] placed(double[][] unit, double s, double ox, double oy) {
        double[][] p = new double[unit.length][];
        for (int q = 0; q < unit.length; q++) {
            p[q] = new double[]{ox + unit[q][0] * s, oy + unit[q][1] * s};
        }
        return p;
    }

    /** Tile k of cell (i, j): its corners, in order */
    public static double[][] tile(int type, double s, int i, int j, int k) {
        double[] b = basis(type, s);
        double ox = i * b[0] + j * b[2], oy = i * b[1] + j * b[3];
        switch (type) {
            case TRIANGLES:
                if (k == 0) {
                    return new double[][]{{ox, oy}, {ox + b[0], oy + b[1]}, {ox + b[2], oy + b[3]}};
                }
                return new double[][]{{ox + b[0], oy + b[1]}, {ox + b[0] + b[2], oy + b[1] + b[3]}, {ox + b[2], oy + b[3]}};
            case SQUARES:
                return rect(ox, oy, ox + s, oy + s);
            case BRICKS:
                return rect(ox, oy, ox + s, oy + s / 2);
            case BASKETWEAVE:
                if (((i + j) & 1) == 0) {
                    return k == 0 ? rect(ox, oy, ox + s, oy + s / 2) : rect(ox, oy + s / 2, ox + s, oy + s);
                }
                return k == 0 ? rect(ox, oy, ox + s / 2, oy + s) : rect(ox + s / 2, oy, ox + s, oy + s);
            case HERRINGBONE: {
                double u = s / 2;
                return k == 0 ? rect(ox, oy, ox + 2 * u, oy + u) : rect(ox + 2 * u, oy - u, ox + 3 * u, oy + u);
            }
            case OCTAGONS: {
                double e = s / (1 + R2);
                if (k == 1) {
                    double d = e / R2;   // the small square, turned 45 degrees, at the lattice point
                    return new double[][]{{ox + d, oy}, {ox, oy + d}, {ox - d, oy}, {ox, oy - d}};
                }
                double cx = ox + s / 2, cy = oy + s / 2, h = s / 2, g = e / 2;
                return new double[][]{{cx + h, cy + g}, {cx + g, cy + h}, {cx - g, cy + h}, {cx - h, cy + g},
                    {cx - h, cy - g}, {cx - g, cy - h}, {cx + g, cy - h}, {cx + h, cy - g}};
            }
            case TRIHEX: {
                double e = s / 2, hy = e * R3 / 2;
                if (k == 0) {
                    double[][] v = new double[6][];
                    for (int q = 0; q < 6; q++) {
                        double a = q * Math.PI / 3;
                        v[q] = new double[]{ox + e * Math.cos(a), oy + e * Math.sin(a)};
                    }
                    return v;
                }
                double sy = k == 1 ? hy : -hy;
                return new double[][]{{ox + e, oy}, {ox + 1.5 * e, oy + sy}, {ox + 0.5 * e, oy + sy}};
            }
            case SNUB:
                return placed(SNUB_UNIT[k], s, ox, oy);
            case CAIRO:
                return placed(CAIRO_UNIT[k], s, ox, oy);
            default: {
                double r = s / 2;
                double[][] v = new double[6][];
                for (int q = 0; q < 6; q++) {
                    double a = Math.PI / 6 + q * Math.PI / 3;   // pointy top
                    v[q] = new double[]{ox + r * Math.cos(a), oy + r * Math.sin(a)};
                }
                if (type == HEXAGONS) {
                    return v;
                }
                if (type == KITES) {
                    double[] m0 = mid(v[k], v[(k + 1) % 6]), m1 = mid(v[(k + 1) % 6], v[(k + 2) % 6]);
                    return new double[][]{{ox, oy}, m0, v[(k + 1) % 6], m1};
                }
                int q = k * 2;
                return new double[][]{{ox, oy}, v[q], v[(q + 1) % 6], v[(q + 2) % 6]};
            }
        }
    }

    private static double[] mid(double[] a, double[] b) {
        return new double[]{(a[0] + b[0]) / 2, (a[1] + b[1]) / 2};
    }

    private static double[] polar(double cx, double cy, double r, double deg) {
        double a = Math.toRadians(deg);
        return new double[]{cx + r * Math.cos(a), cy + r * Math.sin(a)};
    }

    /**
     * Snub square tiling in a unit cell: a square at the origin turned 15 degrees, one at the
     * cell's middle turned -15 degrees, and the four triangles between (edge 1 / sqrt(2 + sqrt 3)).
     */
    private static double[][][] snubUnit() {
        double e = 1 / Math.sqrt(2 + R3), d = e / R2, c = 0.5;
        double[] a60 = polar(0, 0, d, 60), a150 = polar(0, 0, d, 150), a240 = polar(0, 0, d, 240), a330 = polar(0, 0, d, 330);
        double[] b30 = polar(c, c, d, 30), b120 = polar(c, c, d, 120), b210 = polar(c, c, d, 210), b300 = polar(c, c, d, 300);
        double[] w30 = polar(c - 1, c, d, 30);          // the middle square of the cell to the left
        double[] sw120 = polar(c - 1, c - 1, d, 120);   // ... and of the cell down-left
        return new double[][][]{
            {a60, a150, a240, a330},
            {b30, b120, b210, b300},
            {a60, a330, b300},
            {a60, b120, w30},
            {a60, w30, a150},
            {a150, a240, sw120}};
    }

    /** Cairo pentagons: round each of the snub cell's four corners, the middles of the five tiles there */
    private static double[][][] cairoUnit() {
        java.util.List<double[][]> faces = new java.util.ArrayList<double[][]>();
        for (int di = -1; di <= 1; di++) {
            for (int dj = -1; dj <= 1; dj++) {
                for (double[][] f : SNUB_UNIT) {
                    faces.add(placed(f, 1, di, dj));
                }
            }
        }
        double[][] corners = SNUB_UNIT[0];
        double[][][] out = new double[corners.length][][];
        for (int v = 0; v < corners.length; v++) {
            final double[] at = corners[v];
            java.util.List<double[]> mids = new java.util.ArrayList<double[]>();
            for (double[][] f : faces) {
                for (double[] p : f) {
                    if (Math.hypot(p[0] - at[0], p[1] - at[1]) < 1e-9) {
                        mids.add(centroid(f));
                        break;
                    }
                }
            }
            java.util.Collections.sort(mids, new java.util.Comparator<double[]>() {
                public int compare(double[] p, double[] q) {
                    return Double.compare(Math.atan2(p[1] - at[1], p[0] - at[0]), Math.atan2(q[1] - at[1], q[0] - at[0]));
                }
            });
            out[v] = mids.toArray(new double[mids.size()][]);
        }
        return out;
    }

    /** Cells {i0, i1, j0, j1} whose tiles cover the box (grid frame) */
    public static int[] cellRange(int type, double s, double x0, double y0, double x1, double y1) {
        double[] b = basis(type, s);
        double det = b[0] * b[3] - b[1] * b[2];
        double iMin = Double.MAX_VALUE, iMax = -Double.MAX_VALUE, jMin = Double.MAX_VALUE, jMax = -Double.MAX_VALUE;
        double[][] c = {{x0, y0}, {x1, y0}, {x1, y1}, {x0, y1}};
        for (double[] p : c) {
            double i = (p[0] * b[3] - p[1] * b[2]) / det, j = (b[0] * p[1] - b[1] * p[0]) / det;
            iMin = Math.min(iMin, i);
            iMax = Math.max(iMax, i);
            jMin = Math.min(jMin, j);
            jMax = Math.max(jMax, j);
        }
        // a cell's tiles reach up to about two cells from its origin (hexagons are centred on it,
        // herringbone and Cairo tiles lean out)
        return new int[]{(int) Math.floor(iMin) - 2, (int) Math.ceil(iMax) + 2, (int) Math.floor(jMin) - 2, (int) Math.ceil(jMax) + 2};
    }

    public static long key(int i, int j, int k) {
        return (((long) i & 0xFFFFFFL) << 27) | (((long) j & 0xFFFFFFL) << 3) | (k & 7);
    }

    /** Signed area (shoelace) */
    public static double area(double[][] p) {
        double a = 0;
        for (int q = 0; q < p.length; q++) {
            double[] u = p[q], v = p[(q + 1) % p.length];
            a += u[0] * v[1] - v[0] * u[1];
        }
        return a / 2;
    }

    public static double[] centroid(double[][] p) {
        double x = 0, y = 0;
        for (double[] q : p) {
            x += q[0];
            y += q[1];
        }
        return new double[]{x / p.length, y / p.length};
    }

    /** Inside a convex polygon (either winding), edges included */
    public static boolean contains(double[][] p, double x, double y) {
        int sign = 0;
        for (int q = 0; q < p.length; q++) {
            double[] u = p[q], v = p[(q + 1) % p.length];
            double c = (v[0] - u[0]) * (y - u[1]) - (v[1] - u[1]) * (x - u[0]);
            if (Math.abs(c) < 1e-9) {
                continue;
            }
            int sg = c > 0 ? 1 : -1;
            if (sign == 0) {
                sign = sg;
            } else if (sg != sign) {
                return false;
            }
        }
        return true;
    }

    /** {distance, arc length at the nearest point} from (x, y) to the polyline */
    public static double[] nearest(float[][] pts, double x, double y) {
        if (pts.length == 1) {
            return new double[]{Math.hypot(x - pts[0][0], y - pts[0][1]), 0};
        }
        double best = Double.MAX_VALUE, bestS = 0, s = 0;
        for (int q = 0; q + 1 < pts.length; q++) {
            double ax = pts[q][0], ay = pts[q][1], dx = pts[q + 1][0] - ax, dy = pts[q + 1][1] - ay;
            double len2 = dx * dx + dy * dy, len = Math.sqrt(len2);
            double t = len2 < 1e-12 ? 0 : Math.max(0, Math.min(1, ((x - ax) * dx + (y - ay) * dy) / len2));
            double d = Math.hypot(x - (ax + dx * t), y - (ay + dy * t));
            if (d < best) {
                best = d;
                bestS = s + t * len;
            }
            s += len;
        }
        return new double[]{best, bestS};
    }

    /** x wraps into 0..1; smooth blend between neighbouring colours */
    public static Color paletteAt(Color[] pal, double x) {
        if (pal == null || pal.length == 0) {
            return Color.WHITE;
        }
        if (pal.length == 1) {
            return pal[0];
        }
        x -= Math.floor(x);
        double f = x * pal.length;
        int a = (int) f % pal.length, b = (a + 1) % pal.length;
        double t = f - Math.floor(f);
        t = t * t * (3 - 2 * t);
        Color c = pal[a], d = pal[b];
        return new Color((int) Math.round(c.getRed() + (d.getRed() - c.getRed()) * t),
                (int) Math.round(c.getGreen() + (d.getGreen() - c.getGreen()) * t),
                (int) Math.round(c.getBlue() + (d.getBlue() - c.getBlue()) * t));
    }

    public static Color[] spectrum() {
        Color[] c = new Color[6];
        for (int q = 0; q < 6; q++) {
            c[q] = Color.getHSBColor(q / 6f, 1f, 1f);
        }
        return c;
    }
}
