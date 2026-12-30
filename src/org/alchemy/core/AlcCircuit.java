/*
 * Circuit Trace geometry - turns a loose hand path into octilinear traces
 * (horizontal, vertical and 45 degree runs), like circuit boards or subway maps.
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.List;

/** Pure geometry, no Swing: snapping a hand path to 8 directions and building filled outlines. */
public class AlcCircuit {

    public static final int CORNER_SHARP = 0, CORNER_CUT = 1, CORNER_ROUND = 2;
    public static final int PAD_NONE = 0, PAD_DOT = 1, PAD_SQUARE = 2, PAD_RING = 3;
    private static final double R2 = Math.sqrt(0.5);
    /** the 8 directions, index 0 = right, going clockwise on screen (y down) */
    static final double[][] DIRS = {
        {1, 0}, {R2, R2}, {0, 1}, {-R2, R2}, {-1, 0}, {-R2, -R2}, {0, -1}, {R2, -R2}
    };

    // ---- settings
    public double snap = 24;        // how far the hand must stray before the trace turns
    public double minRun = 14;      // shortest straight run (stops staircases)
    public double grid = 0;         // 0 = free, otherwise corners land on this grid

    // ---- state: committed vertices (corners), their widths, and the live run
    final List<Point2D.Double> verts = new ArrayList<Point2D.Double>();
    final List<Double> widths = new ArrayList<Double>();       // width of the run starting at verts[i]
    public final List<Boolean> pressed = new ArrayList<Boolean>();    // hard press at this corner
    int dir = -1;
    Point2D.Double liveEnd;
    double liveWidth;

    public void start(double x, double y, double width) {
        verts.clear();
        widths.clear();
        pressed.clear();
        Point2D.Double p = new Point2D.Double(onGrid(x), onGrid(y));
        verts.add(p);
        widths.add(width);
        pressed.add(false);
        dir = -1;
        recent.clear();
        liveEnd = new Point2D.Double(p.x, p.y);
        liveWidth = width;
    }

    private double onGrid(double v) {
        return grid > 0 ? Math.round(v / grid) * grid : v;
    }

    static int quantize(double dx, double dy) {
        double a = Math.atan2(dy, dx);
        int k = (int) Math.round(a / (Math.PI / 4));
        return ((k % 8) + 8) % 8;
    }

    /** smallest turn (in 45 degree steps, -4..4) from direction a to b */
    static int turn(int a, int b) {
        int t = ((b - a) % 8 + 8) % 8;
        return t > 4 ? t - 8 : t;
    }

    /** Length along a run, snapped so the end lands on the grid */
    private double snapLength(double len, int d) {
        if (grid <= 0) {
            return len;
        }
        double step = (d % 2 == 1) ? grid * Math.sqrt(2) : grid;
        return Math.max(0, Math.round(len / step) * step);
    }

    // recent hand positions, to read which way the hand is heading
    private final java.util.ArrayDeque<double[]> recent = new java.util.ArrayDeque<double[]>();

    /** Which of the 8 directions the hand has been heading over roughly the last snap pixels */
    private int heading(double x, double y) {
        recent.addLast(new double[]{x, y});
        double span = Math.max(8, snap * 0.8);
        while (recent.size() > 2) {
            double[] f = recent.peekFirst();
            if (Math.hypot(x - f[0], y - f[1]) > span) {
                recent.removeFirst();
            } else {
                break;
            }
        }
        double[] f = recent.peekFirst();
        if (Math.hypot(x - f[0], y - f[1]) < span * 0.5) {
            return -1;
        }
        return quantize(x - f[0], y - f[1]);
    }

    /** Feed the next hand position. Returns true if a corner was placed. */
    public boolean add(double x, double y, double width, boolean hardPress) {
        Point2D.Double c = verts.get(verts.size() - 1);
        double vx = x - c.x, vy = y - c.y;
        double dist = Math.hypot(vx, vy);
        liveWidth = width;
        int head = heading(x, y);
        if (dir < 0) {
            if (dist >= Math.max(4, minRun * 0.5)) {
                dir = quantize(vx, vy);
            } else {
                liveEnd = new Point2D.Double(c.x, c.y);
                return false;
            }
        }
        double[] d = DIRS[dir];
        double along = vx * d[0] + vy * d[1];
        double off = Math.abs(vx * d[1] - vy * d[0]);
        double runLen = snapLength(Math.max(0, along), dir);
        liveEnd = new Point2D.Double(c.x + d[0] * runLen, c.y + d[1] * runLen);
        // turn when the hand has strayed from the run AND is heading a new way
        // (or has doubled back behind the corner)
        boolean backwards = along < -snap * 0.5;
        if (!backwards && (off < snap * 0.5 || head < 0 || head == dir)) {
            return false;
        }
        int want = backwards ? quantize(vx, vy) : head;
        int t = turn(dir, want);
        if (t == 0) {
            return false;
        }
        // never turn more than 90 degrees in one corner (keeps traces clean, avoids spikes)
        if (t > 2) {
            want = (dir + 2) % 8;
        } else if (t < -2) {
            want = (dir + 6) % 8;
        }
        // put the corner where the new direction, traced back from the hand, meets the run
        double[] q = DIRS[want];
        double det = d[0] * q[1] - d[1] * q[0];
        double sAlong = Math.abs(det) < 1e-9 ? along : (vx * q[1] - vy * q[0]) / det;
        sAlong = snapLength(Math.max(0, Math.min(sAlong, Math.max(0, along))), dir);
        if (sAlong < minRun && verts.size() > 1) {
            // run too short to be worth a corner: re-aim it instead
            dir = want;
            liveEnd = new Point2D.Double(c.x, c.y);
            return false;
        }
        if (sAlong < 1e-6) {
            // first run: just re-aim from the start point
            dir = want;
            liveEnd = new Point2D.Double(c.x, c.y);
            return false;
        }
        Point2D.Double end = new Point2D.Double(c.x + d[0] * sAlong, c.y + d[1] * sAlong);
        verts.add(end);
        widths.add(width);
        pressed.add(hardPress);
        dir = want;
        double[] nd = DIRS[dir];
        double nl = snapLength(Math.max(0, (x - end.x) * nd[0] + (y - end.y) * nd[1]), dir);
        liveEnd = new Point2D.Double(end.x + nd[0] * nl, end.y + nd[1] * nl);
        return true;
    }

    /** The full polyline: committed corners plus the live end */
    public List<Point2D.Double> polyline() {
        List<Point2D.Double> pts = new ArrayList<Point2D.Double>(verts);
        Point2D.Double last = verts.get(verts.size() - 1);
        if (liveEnd != null && (liveEnd.x != last.x || liveEnd.y != last.y)) {
            pts.add(liveEnd);
        }
        return pts;
    }

    public double widthOf(int run) {
        return run < widths.size() ? widths.get(run) : liveWidth;
    }

    /**
     * A copy of the polyline shifted sideways by offset (for parallel "bus" lines).
     * Works because every turn is 90 degrees or less.
     */
    public static List<Point2D.Double> offset(List<Point2D.Double> pts, double offset) {
        if (offset == 0 || pts.size() < 2) {
            return pts;
        }
        List<Point2D.Double> out = new ArrayList<Point2D.Double>(pts.size());
        for (int i = 0; i < pts.size(); i++) {
            double[] n1 = null, n2 = null;
            if (i > 0) {
                n1 = normal(pts.get(i - 1), pts.get(i));
            }
            if (i < pts.size() - 1) {
                n2 = normal(pts.get(i), pts.get(i + 1));
            }
            if (n1 == null) {
                n1 = n2;
            }
            if (n2 == null) {
                n2 = n1;
            }
            double mx = n1[0] + n2[0], my = n1[1] + n2[1];
            double k = 1 + n1[0] * n2[0] + n1[1] * n2[1];
            Point2D.Double p = pts.get(i);
            if (k < 1e-6) {
                out.add(new Point2D.Double(p.x + n1[0] * offset, p.y + n1[1] * offset));
            } else {
                out.add(new Point2D.Double(p.x + mx / k * offset, p.y + my / k * offset));
            }
        }
        return out;
    }

    private static double[] normal(Point2D.Double a, Point2D.Double b) {
        double dx = b.x - a.x, dy = b.y - a.y, l = Math.hypot(dx, dy);
        if (l < 1e-9) {
            return new double[]{0, 0};
        }
        return new double[]{-dy / l, dx / l};
    }

    // ------------------------------------------------------------- variation

    /** A polyline with a width and hard-press flag for each point / run */
    public static final class Built {

        public final List<Point2D.Double> pts = new ArrayList<Point2D.Double>();
        public double[] w;
        public boolean[] hard;
    }

    private static double[] unit(Point2D.Double a, Point2D.Double b) {
        double dx = b.x - a.x, dy = b.y - a.y, l = Math.hypot(dx, dy);
        return l < 1e-9 ? new double[]{1, 0, 0} : new double[]{dx / l, dy / l, l};
    }

    /**
     * Break long runs into segments with random 45 degree doglegs: the trace steps
     * sideways on a diagonal, runs on, and steps back. Seeded per run, so the parts
     * already drawn never change while the stroke grows.
     * @param chance 0..1 how often a dogleg appears
     */
    public static Built jogs(List<Point2D.Double> pts, double[] runW, boolean[] hard, long seed, double chance, double sc) {
        return jogs(pts, runW, hard, seed, chance, sc, 1);
    }

    /** @param size how big each 45 degree step is (1 = normal, 0.3 = small) */
    public static Built jogs(List<Point2D.Double> pts, double[] runW, boolean[] hard, long seed, double chance, double sc, double size) {
        Built b = new Built();
        List<Double> w = new ArrayList<Double>();
        List<Boolean> h = new ArrayList<Boolean>();
        b.pts.add(pts.get(0));
        h.add(hard != null && hard.length > 0 && hard[0]);
        for (int i = 0; i + 1 < pts.size(); i++) {
            Point2D.Double a = pts.get(i), e = pts.get(i + 1);
            double rw = runW[Math.min(i, runW.length - 1)];
            double[] u = unit(a, e);
            double len = u[2];
            if (chance > 0 && len > sc * 5) {
                java.util.Random r = new java.util.Random(seed * 7919L + i * 104729L);
                double s = sc * (1 + r.nextDouble() * 4);
                while (true) {
                    double step = Math.max(1.5, sc * (0.8 + r.nextDouble() * 1.6) * size);       // sideways = along, so 45 degrees
                    double plateau = sc * (1 + r.nextDouble() * 5);
                    double gapAfter = sc * (2 + r.nextDouble() * 9);
                    boolean take = r.nextDouble() < chance;
                    double side = r.nextBoolean() ? 1 : -1;
                    if (s + 2 * step + plateau > len - sc) {
                        break;
                    }
                    if (take) {
                        double nx = -u[1] * side, ny = u[0] * side;
                        double x1 = a.x + u[0] * s, y1 = a.y + u[1] * s;
                        double x2 = x1 + (u[0] + nx) * step, y2 = y1 + (u[1] + ny) * step;
                        double x3 = x2 + u[0] * plateau, y3 = y2 + u[1] * plateau;
                        double x4 = x3 + (u[0] - nx) * step, y4 = y3 + (u[1] - ny) * step;
                        double[][] q = {{x1, y1}, {x2, y2}, {x3, y3}, {x4, y4}};
                        for (double[] c : q) {
                            w.add(rw);
                            b.pts.add(new Point2D.Double(c[0], c[1]));
                            h.add(false);
                        }
                        s += 2 * step + plateau;
                    }
                    s += gapAfter;
                }
            }
            w.add(rw);
            b.pts.add(e);
            h.add(hard != null && i + 1 < hard.length && hard[i + 1]);
        }
        b.w = new double[Math.max(1, w.size())];
        for (int i = 0; i < w.size(); i++) {
            b.w[i] = w.get(i);
        }
        if (w.isEmpty()) {
            b.w[0] = runW.length > 0 ? runW[0] : 4;
        }
        b.hard = new boolean[h.size()];
        for (int i = 0; i < h.size(); i++) {
            b.hard[i] = h.get(i);
        }
        return b;
    }

    /**
     * Tiny rectangles along the trace - like surface-mount parts on a board: blocks
     * sitting on the line, and now and then a pair of pads beside it.
     * @param density roughly how many per 100 px of trace
     */
    public static void bits(GeneralPath gp, List<Point2D.Double> pts, double[] w, long seed, double density, double sc) {
        if (density <= 0) {
            return;
        }
        for (int i = 0; i + 1 < pts.size(); i++) {
            Point2D.Double a = pts.get(i), e = pts.get(i + 1);
            double[] u = unit(a, e);
            double len = u[2];
            double rw = w[Math.min(i, w.length - 1)];
            java.util.Random r = new java.util.Random(seed * 6151L + i * 49157L);
            double s = sc * 2 + r.nextDouble() * 100 / density;
            while (true) {
                double bl = sc * (1.2 + r.nextDouble() * 2.2);   // length along the trace
                double bw = rw * (1.5 + r.nextDouble() * 1.4);   // across it
                boolean pair = r.nextDouble() < 0.3;
                double next = 30 / density + r.nextDouble() * 140 / density;
                if (s + bl > len - sc * 2) {
                    break;
                }
                double cx = a.x + u[0] * (s + bl / 2), cy = a.y + u[1] * (s + bl / 2);
                if (pair) {
                    // two small pads either side, like a capacitor
                    double side = rw * 1.7, ps = rw * 0.9;
                    rect(gp, cx - u[1] * side, cy + u[0] * side, u, ps, ps);
                    rect(gp, cx + u[1] * side, cy - u[0] * side, u, ps, ps);
                } else {
                    rect(gp, cx, cy, u, bl, bw);
                }
                s += bl + next;
            }
        }
    }

    /** rectangle centred on cx,cy, length along u, width across it */
    private static void rect(GeneralPath gp, double cx, double cy, double[] u, double length, double width) {
        double lx = u[0] * length / 2, ly = u[1] * length / 2;
        double wx = -u[1] * width / 2, wy = u[0] * width / 2;
        poly(gp, new double[]{cx - lx + wx, cy - ly + wy, cx + lx + wx, cy + ly + wy,
                    cx + lx - wx, cy + ly - wy, cx - lx - wx, cy - ly - wy});
    }

    // ------------------------------------------------------------- outlines

    /**
     * Build one filled outline for a polyline: a rectangle per run, joint shapes at the
     * corners and optional pads at the ends. Every piece has the same orientation, so the
     * non-zero fill shows their union (no holes where they overlap).
     */
    public static GeneralPath outline(List<Point2D.Double> pts, double[] runWidths, boolean[] hard,
            int corner, int pad, double padScale) {
        return outline(pts, runWidths, hard, corner, pad, padScale, 0, 0, 0);
    }

    /**
     * Where the random cuts go along one run: pairs of [start, end] distances.
     * Seeded per run, so they stay put while the stroke grows.
     */
    static double[] gaps(long seed, int run, double len, double chance, double sc) {
        if (chance <= 0) {
            return new double[0];
        }
        java.util.Random r = new java.util.Random(seed * 2654435761L + run * 40503L);
        double[] out = new double[16];
        int n = 0;
        double s = sc * (2 + r.nextDouble() * 6);
        while (true) {
            double g = sc * (1 + r.nextDouble() * 3);            // length of the empty cut
            double next = sc * (3 + r.nextDouble() * 14);
            boolean take = r.nextDouble() < chance;
            if (s + g > len - sc * 1.5) {
                break;
            }
            if (take) {
                if (n + 2 > out.length) {
                    out = java.util.Arrays.copyOf(out, out.length * 2);
                }
                out[n++] = s;
                out[n++] = s + g;
                s += g;
            }
            s += next;
        }
        return java.util.Arrays.copyOf(out, n);
    }

    /**
     * @param gapSeed   seed for the cuts
     * @param gapChance 0..1 how often a run is cut
     * @param sc        stroke scale (sizes the cuts)
     */
    public static GeneralPath outline(List<Point2D.Double> pts, double[] runWidths, boolean[] hard,
            int corner, int pad, double padScale, long gapSeed, double gapChance, double sc) {
        GeneralPath gp = new GeneralPath(GeneralPath.WIND_NON_ZERO, pts.size() * 12 + 40);
        if (pts.size() == 1) {
            double w = runWidths.length > 0 ? runWidths[0] : 4;
            poly(gp, circle(pts.get(0), w / 2, 16));
            return gp;
        }
        int runs = pts.size() - 1;
        for (int i = 0; i < runs; i++) {
            Point2D.Double a = pts.get(i), b = pts.get(i + 1);
            double w = runWidths[Math.min(i, runWidths.length - 1)];
            double len = a.distance(b);
            if (len < 1e-6) {
                continue;
            }
            double ux = (b.x - a.x) / len, uy = (b.y - a.y) / len;
            double nx = -uy * w / 2, ny = ux * w / 2;
            // sharp corners: extend runs by half their width so turns close into crisp corners
            double extA = (corner == CORNER_SHARP && i > 0) ? w / 2 : 0;
            double extB = (corner == CORNER_SHARP && i < runs - 1) ? w / 2 : 0;
            // the run, minus any random cuts: draw the pieces between them
            double[] cut = gaps(gapSeed, i, len, gapChance, sc);
            double from = -extA;
            for (int k = 0; k <= cut.length; k += 2) {
                double to = k < cut.length ? cut[k] : len + extB;
                if (to > from) {
                    double ax = a.x + ux * from, ay = a.y + uy * from;
                    double bx = a.x + ux * to, by = a.y + uy * to;
                    poly(gp, new double[]{ax + nx, ay + ny, bx + nx, by + ny, bx - nx, by - ny, ax - nx, ay - ny});
                }
                if (k < cut.length) {
                    from = cut[k + 1];
                }
            }
        }
        // corner joints
        for (int i = 1; i < pts.size() - 1; i++) {
            double w = Math.max(runWidths[Math.min(i - 1, runWidths.length - 1)], runWidths[Math.min(i, runWidths.length - 1)]);
            if (corner == CORNER_CUT) {
                poly(gp, circle(pts.get(i), w / 2 / Math.cos(Math.PI / 8), 8));   // octagon = 45 degree cut
            } else if (corner == CORNER_ROUND) {
                poly(gp, circle(pts.get(i), w / 2, 20));
            }
            if (hard != null && i < hard.length && hard[i]) {
                padShape(gp, pts.get(i), w * padScale, pad == PAD_NONE ? PAD_SQUARE : pad);
            }
        }
        // end pads
        if (pad != PAD_NONE) {
            double w0 = runWidths[0], w1 = runWidths[Math.min(runs - 1, runWidths.length - 1)];
            padShape(gp, pts.get(0), w0 * padScale, pad);
            padShape(gp, pts.get(pts.size() - 1), w1 * padScale, pad);
        }
        return gp;
    }

    private static void padShape(GeneralPath gp, Point2D.Double c, double size, int pad) {
        double r = size / 2;
        switch (pad) {
            case PAD_SQUARE:
                poly(gp, new double[]{c.x - r, c.y - r, c.x + r, c.y - r, c.x + r, c.y + r, c.x - r, c.y + r});
                break;
            case PAD_RING: {
                // outer circle, then the inner one wound the other way = a hole
                poly(gp, circle(c, r, 24));
                double[] in = circle(c, r * 0.5, 24);
                reverse(in);
                appendRaw(gp, in);
                break;
            }
            default:
                poly(gp, circle(c, r, 20));
        }
    }

    static double[] circle(Point2D.Double c, double r, int n) {
        double[] p = new double[n * 2];
        for (int k = 0; k < n; k++) {
            double a = Math.PI / 8 + 2 * Math.PI * k / n;
            p[2 * k] = c.x + r * Math.cos(a);
            p[2 * k + 1] = c.y + r * Math.sin(a);
        }
        return p;
    }

    private static double area(double[] p) {
        double s = 0;
        int n = p.length / 2;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            s += p[2 * i] * p[2 * j + 1] - p[2 * j] * p[2 * i + 1];
        }
        return s / 2;
    }

    private static void reverse(double[] p) {
        int n = p.length / 2;
        for (int i = 0; i < n / 2; i++) {
            int j = n - 1 - i;
            double tx = p[2 * i], ty = p[2 * i + 1];
            p[2 * i] = p[2 * j];
            p[2 * i + 1] = p[2 * j + 1];
            p[2 * j] = tx;
            p[2 * j + 1] = ty;
        }
    }

    /** Append a polygon wound the canonical way (negative area in screen coordinates) */
    private static void poly(GeneralPath gp, double[] p) {
        if (area(p) > 0) {
            reverse(p);
        }
        appendRaw(gp, p);
    }

    private static void appendRaw(GeneralPath gp, double[] p) {
        gp.moveTo((float) p[0], (float) p[1]);
        for (int i = 2; i < p.length; i += 2) {
            gp.lineTo((float) p[i], (float) p[i + 1]);
        }
        gp.closePath();
    }
}
