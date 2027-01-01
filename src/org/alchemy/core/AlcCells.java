/*
 * Kinseam - Cells: a region cut into cells (Brush Lab's cells layer).
 * A region (a band along a stroke, or the loop a stroke closes) is cut into Voronoi cells or the
 * tiles of a regular tiling (AlcTessMath), each a polygon with its centre, its place along the
 * stroke, its direction from the region's middle, a weight and a shade. Every frame the cells are
 * moved with the music: a burst throws them out and they spring back, a flip turns them over like
 * cards, the bass swells them into the gaps, their corners sway; or, as strings, their edges
 * vibrate in standing waves.
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Shape;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public final class AlcCells {

    /** voronoi, then AlcTessMath's tilings in its order */
    public static final String[] PATTERNS = {"voronoi", "triangles", "squares", "hexagons", "diamonds", "bricks", "basketweave",
        "herringbone", "octagons", "trihex", "snub", "cairo", "kites"};
    public static final String[] STYLES = {"fill", "mesh", "strings"};
    /** most cells one layer of one stroke makes */
    public static final int CAP = 3000;
    /** how far a full burst throws the outermost cells, px, and turns them, radians */
    static final float BURST_PX = 90, BURST_TURN = 1.4f;
    /** how far along the stroke a flipping cell takes to turn over (of the stroke's length) */
    public static final float FLIP_SPAN = 0.15f;

    /** one cell */
    public static final class Cell {

        /** its corners, x y x y ... (the gap already taken off) */
        public float[] poly;
        public float cx, cy;
        /** 0..1 along the stroke; its direction out from the middle; 0..1 how far it is thrown; 0..1 its own shade */
        public float along, dx, dy, weight, shade;
        public int spin, index;
    }

    /** what a layer asks for */
    public static final class Params {

        public String pattern = "voronoi";
        /** cell size px, gap px, the tiling's angle (degrees), Focus 0..100 (voronoi: smaller cells in the middle) */
        public float size = 30, gap = 2, angle, focus;
        public long seed = 1;
        /** voronoi: so many cells whatever the size (0: as many as fit) */
        public int count;
    }

    /** the music this frame, for a stroke's cells (all 0..1 but flipHead, along the stroke, NaN: none) */
    public static final class Motion {

        public float burst, swell, wobble, flipHead = Float.NaN, flip, time;
        /** how much a cell swells to fill: the gap it was cut with, px */
        public float gap;
    }

    private AlcCells() {
    }

    /** Cut the region into cells; xs, ys (n points) the stroke, for each cell's place along it */
    public static List<Cell> plan(Area region, float[] xs, float[] ys, int n, Params p) {
        List<Cell> out = new ArrayList<Cell>();
        Rectangle2D b = region.getBounds2D();
        if (b.getWidth() < 2 || b.getHeight() < 2) {
            return out;
        }
        float size = Math.max(3, p.size);
        Random r = new Random(p.seed * 0x9E3779B97F4A7C15L + 29);
        int type = indexOf(PATTERNS, p.pattern) - 1;
        if (type < 0) {
            voronoi(out, region, b, size, p, r);
        } else {
            tiles(out, region, b, type, size, p);
        }
        // their places: along the stroke, out from the middle, a weight and a shade
        float mx = (float) b.getCenterX(), my = (float) b.getCenterY();
        float maxR = (float) Math.hypot(b.getWidth(), b.getHeight()) / 2;
        float[] arc = new float[Math.max(1, n)];
        for (int i = 1; i < n; i++) {
            arc[i] = arc[i - 1] + (float) Math.hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1]);
        }
        float total = n > 1 ? arc[n - 1] : 0;
        int stride = Math.max(1, n / 400);
        for (int k = 0; k < out.size(); k++) {
            Cell c = out.get(k);
            c.index = k;
            float best = Float.MAX_VALUE;
            int bi = 0;
            for (int i = 0; i < n; i += stride) {
                float d = (xs[i] - c.cx) * (xs[i] - c.cx) + (ys[i] - c.cy) * (ys[i] - c.cy);
                if (d < best) {
                    best = d;
                    bi = i;
                }
            }
            c.along = total > 0 ? arc[bi] / total : 0.5f;
            float dx = c.cx - mx, dy = c.cy - my, d = (float) Math.hypot(dx, dy);
            if (d < 1) {
                double a = r.nextDouble() * Math.PI * 2;
                dx = (float) Math.cos(a);
                dy = (float) Math.sin(a);
                d = 1;
            }
            c.dx = dx / d;
            c.dy = dy / d;
            c.weight = (0.5f + 0.5f * r.nextFloat()) * (0.4f + 0.6f * Math.min(1f, d / Math.max(1, maxR)));
            c.shade = r.nextFloat();
            c.spin = r.nextBoolean() ? 1 : -1;
        }
        return out;
    }

    /** Is a place in the region? The same answer as the Area's own contains(), which looks at every edge: this only at those as high up */
    static final class Inside {

        private final Area region;
        private final Rectangle2D box;
        private final double top, step;
        /** each edge: its ends, the upper one first, and how far left and right it goes (a curve's ends are NaN) */
        private final double[] x0, y0, x1, y1, lo, hi;
        private final int[][] rows;

        Inside(Area region) {
            this.region = region;
            box = region.getBounds2D();
            double[] c = new double[6];
            List<double[]> edges = new ArrayList<double[]>();
            double sx = 0, sy = 0, px = 0, py = 0;
            for (java.awt.geom.PathIterator it = region.getPathIterator(null); !it.isDone(); it.next()) {
                int k = it.currentSegment(c), n = k == java.awt.geom.PathIterator.SEG_QUADTO ? 2 : k == java.awt.geom.PathIterator.SEG_CUBICTO ? 3 : 1;
                if (k == java.awt.geom.PathIterator.SEG_MOVETO) {
                    sx = px = c[0];
                    sy = py = c[1];
                    continue;
                }
                if (k == java.awt.geom.PathIterator.SEG_CLOSE) {
                    c[0] = sx;
                    c[1] = sy;
                }
                double ex = c[n * 2 - 2], ey = c[n * 2 - 1], l = Math.min(px, ex), h = Math.max(px, ex);
                for (int i = 0; i < n; i++) {
                    l = Math.min(l, c[i * 2]);
                    h = Math.max(h, c[i * 2]);
                }
                if (py != ey) {
                    boolean down = py < ey;
                    edges.add(new double[]{n > 1 ? Double.NaN : down ? px : ex, down ? py : ey, down ? ex : px, down ? ey : py, l, h});
                }
                px = ex;
                py = ey;
            }
            int n = edges.size(), many = Math.max(1, Math.min(4096, n));
            x0 = new double[n];
            y0 = new double[n];
            x1 = new double[n];
            y1 = new double[n];
            lo = new double[n];
            hi = new double[n];
            top = box.getMinY();
            step = Math.max(1e-9, box.getHeight() / many);
            int[] size = new int[many];
            rows = new int[many][];
            for (int pass = 0; pass < 2; pass++) {
                for (int i = 0; i < n; i++) {
                    double[] e = edges.get(i);
                    x0[i] = e[0];
                    y0[i] = e[1];
                    x1[i] = e[2];
                    y1[i] = e[3];
                    lo[i] = e[4];
                    hi[i] = e[5];
                    for (int j = row(e[1]), to = row(e[3]); j <= to; j++) {
                        if (pass == 1) {
                            rows[j][size[j]] = i;
                        }
                        size[j]++;
                    }
                }
                for (int j = 0; j < many && pass == 0; j++) {
                    rows[j] = new int[size[j]];
                    size[j] = 0;
                }
            }
        }

        private int row(double y) {
            return Math.max(0, Math.min(rows.length - 1, (int) ((y - top) / step)));
        }

        boolean has(double x, double y) {
            if (!box.contains(x, y)) {
                return false;
            }
            boolean in = false;
            for (int i : rows[row(y)]) {
                if (y < y0[i] || y >= y1[i] || x >= hi[i]) {
                    continue;
                }
                if (x >= lo[i]) {
                    if (x0[i] != x0[i]) {
                        // beside a curve: the Area knows. One at a time: its curves keep what they last worked out
                        synchronized (region) {
                            return region.contains(x, y);
                        }
                    }
                    if (x >= (x0[i] == x1[i] || y <= y0[i] ? x0[i] : x0[i] + (y - y0[i]) * (x1[i] - x0[i]) / (y1[i] - y0[i]))) {
                        continue;
                    }
                }
                in = !in;
            }
            return in;
        }
    }

    private static void voronoi(List<Cell> out, final Area region, Rectangle2D b, float size, final Params p, Random r) {
        final Inside in = new Inside(region);
        double area = size(region);
        int want = (int) Math.max(2, Math.min(CAP, area / (size * size * 0.85)));
        float mx = (float) b.getCenterX(), my = (float) b.getCenterY();
        float maxR = (float) Math.hypot(b.getWidth(), b.getHeight()) / 2;
        float focus = Math.max(0, Math.min(100, p.focus)) / 100f;
        if (focus > 0) {
            want = Math.min(CAP, (int) (want * (1 + focus)));
        }
        want = p.count > 0 ? Math.min(CAP, p.count) : want;
        float[] sx = new float[want], sy = new float[want];
        int made = 0, tries = 0;
        while (made < want && tries < want * 60) {
            tries++;
            float x = (float) (b.getX() + r.nextFloat() * b.getWidth());
            float y = (float) (b.getY() + r.nextFloat() * b.getHeight());
            if (!in.has(x, y)) {
                continue;
            }
            float d = (float) Math.hypot(x - mx, y - my) / Math.max(1, maxR);
            if (r.nextFloat() > 1f - focus * 0.85f * Math.min(1f, d)) {
                continue;   // Focus: fewer seeds away from the middle, so the cells there are bigger
            }
            sx[made] = x;
            sy[made] = y;
            made++;
        }
        if (made < 2) {
            return;
        }
        final float[][] cells = AlcVoronoi.cells(sx, sy, made, made,
                (float) b.getMinX() - 2, (float) b.getMinY() - 2, (float) b.getMaxX() + 2, (float) b.getMaxY() + 2);
        // which go over the edge is looked up side by side; an Area can't be used by two threads at once, so the trimming is done in turn
        final float[][] shrunk = new float[made][];
        final boolean[] over = new boolean[made];
        java.util.function.IntConsumer trim = new java.util.function.IntConsumer() {

            public void accept(int i) {
                float[] of = cells[i];
                float[] poly = of == null || of.length < 6 ? null : AlcVoronoi.inset(of, Math.max(0, p.gap) / 2f);
                if (poly == null || poly.length < 6) {
                    return;
                }
                shrunk[i] = poly;
                for (int q = 0; q < poly.length && !over[i]; q += 2) {
                    over[i] = !in.has(poly[q], poly[q + 1]);
                }
            }
        };
        if (made >= 24) {
            AlcParallel.forEach(made, trim);
        } else {
            for (int i = 0; i < made; i++) {
                trim.accept(i);
            }
        }
        int[] edge = new int[made];
        int edges = 0;
        for (int i = 0; i < made; i++) {
            if (shrunk[i] != null && over[i]) {
                edge[edges++] = i;
            }
        }
        trim(region, shrunk, java.util.Arrays.copyOf(edge, edges), nearby && (long) edges * in.lo.length > WHOLE);
        for (int i = 0; i < made && out.size() < CAP; i++) {
            float[] poly = shrunk[i];
            if (poly != null && poly.length >= 6) {
                out.add(cell(poly));
            }
        }
    }

    /** trim against the part of the region nearby? (off: against all of it, for the tests) */
    static boolean nearby = true;
    /** a line with no more than this, cells at the edge times edges, is trimmed to all of it: that is quick, and it draws to the last bit as it always did */
    private static final int WHOLE = 12000;
    /** so few cells are trimmed as they are */
    private static final int FEW = 3;

    /**
     * Trim these cells to the region (null: nothing left). Trimming looks at every edge of what it trims to, and a long
     * line has both more cells and more edges: so the cells are halved, side by side, each half with the piece of the region round it
     */
    private static void trim(Area region, float[][] cells, int[] which, boolean halve) {
        if (which.length <= FEW || !halve) {
            for (int i : which) {
                GeneralPath g = new GeneralPath();
                AlcVoronoi.addTo(g, cells[i]);
                Area a = new Area(g);
                a.intersect(region);
                cells[i] = a.isEmpty() ? null : outer(a);
            }
            return;
        }
        double[] all = box(cells, which);
        final int side = all[2] - all[0] >= all[3] - all[1] ? 0 : 1;
        // in order of where they are, the cell's number along with it
        long[] order = new long[which.length];
        for (int k = 0; k < which.length; k++) {
            order[k] = (long) Math.round((cells[which[k]][side] - all[side]) * 16) << 32 | which[k];
        }
        java.util.Arrays.sort(order);
        int half = which.length / 2;
        for (int part = 0; part < 2; part++) {
            int from = part == 0 ? 0 : half, to = part == 0 ? half : which.length;
            int[] some = new int[to - from];
            for (int k = from; k < to; k++) {
                some[k - from] = (int) order[k];
            }
            double[] b = box(cells, some);
            Area piece = new Area(new Rectangle2D.Double(b[0] - 1, b[1] - 1, b[2] - b[0] + 2, b[3] - b[1] + 2));
            piece.intersect(region);
            trim(piece, cells, some, true);
        }
    }

    /** the box round these cells: left, top, right, bottom */
    private static double[] box(float[][] cells, int[] which) {
        double[] b = {Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (int i : which) {
            float[] c = cells[i];
            for (int q = 0; q < c.length; q += 2) {
                b[0] = Math.min(b[0], c[q]);
                b[1] = Math.min(b[1], c[q + 1]);
                b[2] = Math.max(b[2], c[q]);
                b[3] = Math.max(b[3], c[q + 1]);
            }
        }
        return b;
    }

    private static void tiles(List<Cell> out, Area region, Rectangle2D b, int type, float size, Params p) {
        double th = Math.toRadians(p.angle);
        double cos = Math.cos(th), sin = Math.sin(th);
        // the region's box in the tiling's own (unturned) frame
        double[][] corners = {{b.getMinX(), b.getMinY()}, {b.getMaxX(), b.getMinY()}, {b.getMaxX(), b.getMaxY()}, {b.getMinX(), b.getMaxY()}};
        double x0 = Double.MAX_VALUE, y0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y1 = -Double.MAX_VALUE;
        for (double[] c : corners) {
            double u = c[0] * cos + c[1] * sin, v = -c[0] * sin + c[1] * cos;
            x0 = Math.min(x0, u);
            y0 = Math.min(y0, v);
            x1 = Math.max(x1, u);
            y1 = Math.max(y1, v);
        }
        int[] range = AlcTessMath.cellRange(type, size, x0, y0, x1, y1);
        int subs = AlcTessMath.subCount(type);
        Inside in = new Inside(region);
        float half = Math.max(0, p.gap) / 2f;
        for (int i = range[0]; i <= range[1]; i++) {
            for (int j = range[2]; j <= range[3]; j++) {
                for (int k = 0; k < subs; k++) {
                    if (out.size() >= CAP) {
                        return;
                    }
                    double[][] t = AlcTessMath.tile(type, size, i, j, k);
                    double[] m = AlcTessMath.centroid(t);
                    double cx = m[0] * cos - m[1] * sin, cy = m[0] * sin + m[1] * cos;
                    if (!in.has(cx, cy)) {
                        continue;   // whole tiles whose middle is in the region
                    }
                    float[] poly = new float[t.length * 2];
                    for (int q = 0; q < t.length; q++) {
                        // the gap: each corner pulled in towards the middle
                        double ux = t[q][0] - m[0], uy = t[q][1] - m[1];
                        double d = Math.hypot(ux, uy);
                        double f = d <= half ? 0 : (d - half) / d;
                        double px = m[0] + ux * f, py = m[1] + uy * f;
                        poly[q * 2] = (float) (px * cos - py * sin);
                        poly[q * 2 + 1] = (float) (px * sin + py * cos);
                    }
                    out.add(cell(poly));
                }
            }
        }
    }

    private static Cell cell(float[] poly) {
        Cell c = new Cell();
        c.poly = poly;
        float x = 0, y = 0;
        int k = poly.length / 2;
        for (int q = 0; q < k; q++) {
            x += poly[q * 2];
            y += poly[q * 2 + 1];
        }
        c.cx = x / k;
        c.cy = y / k;
        return c;
    }

    /** the first closed outline of an area, as x y pairs (null: none) */
    private static float[] outer(Area a) {
        java.awt.geom.PathIterator it = a.getPathIterator(null, 0.5);
        float[] c = new float[6];
        List<Float> pts = new ArrayList<Float>();
        while (!it.isDone()) {
            int t = it.currentSegment(c);
            if (t == java.awt.geom.PathIterator.SEG_CLOSE) {
                break;
            }
            pts.add(c[0]);
            pts.add(c[1]);
            it.next();
        }
        if (pts.size() < 6) {
            return null;
        }
        float[] o = new float[pts.size()];
        for (int i = 0; i < o.length; i++) {
            o[i] = pts.get(i);
        }
        return o;
    }

    /** the area of a region, px squared */
    public static double size(Area a) {
        java.awt.geom.PathIterator it = a.getPathIterator(null, 1);
        double area = 0, sx = 0, sy = 0, px = 0, py = 0;
        float[] c = new float[6];
        while (!it.isDone()) {
            int t = it.currentSegment(c);
            if (t == java.awt.geom.PathIterator.SEG_MOVETO) {
                sx = px = c[0];
                sy = py = c[1];
            } else if (t == java.awt.geom.PathIterator.SEG_LINETO) {
                area += px * c[1] - c[0] * py;
                px = c[0];
                py = c[1];
            } else if (t == java.awt.geom.PathIterator.SEG_CLOSE) {
                area += px * sy - sx * py;
                px = sx;
                py = sy;
            }
            it.next();
        }
        return Math.abs(area / 2);
    }

    /** a band w px wide along the stroke, with round ends */
    public static Area band(float[] xs, float[] ys, int n, float w) {
        Path2D.Float line = new Path2D.Float();
        line.moveTo(xs[0], ys[0]);
        for (int i = 1; i < n; i++) {
            line.lineTo(xs[i], ys[i]);
        }
        if (n == 1) {
            line.lineTo(xs[0] + 0.01f, ys[0]);
        }
        Shape s = new java.awt.BasicStroke(Math.max(1, w), java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND).createStrokedShape(line);
        return new Area(s);
    }

    /** whether the cell turns over in a flip (Flip: how many do, 0..1) */
    public static boolean flips(Cell c, long seed, float flip) {
        return hash01(seed, c.index * 7 + 3) < flip;
    }

    /** 0..1: how far the cell has turned in the flip wave whose head is at head along the stroke (NaN: none) */
    public static float flipPhase(Cell c, float head) {
        if (Float.isNaN(head)) {
            return 0;
        }
        float f = (head - c.along) / FLIP_SPAN;
        return f <= 0 || f >= 1 ? 0 : f;
    }

    /** whether a hat lights the cell this time (sparkle 0..1, at most a sixth of them) */
    public static boolean sparkles(Cell c, long seed, float sparkle) {
        return hash01(seed, c.index * 13 + 5) < sparkle / 6f;
    }

    /** Add the cell, moved by the music, to the path; flipping: whether it turns over */
    public static void add(Cell c, Motion m, boolean flipping, GeneralPath into) {
        float[] p = c.poly;
        int k = p.length / 2;
        float scale = 1;
        if (m.swell > 0 && m.gap > 0) {
            // the bass grows it into the gap round it
            float r = radius(c);
            scale = 1 + m.swell * m.gap / Math.max(1, r);
        }
        float fx = 1;
        if (flipping) {
            fx = (float) Math.abs(Math.cos(Math.PI * flipPhase(c, m.flipHead)));
        }
        float ox = 0, oy = 0;
        double turn = 0;
        if (m.burst > 0) {
            ox = c.dx * c.weight * m.burst * BURST_PX;
            oy = c.dy * c.weight * m.burst * BURST_PX;
            turn = c.spin * c.weight * m.burst * BURST_TURN;
        }
        double cs = Math.cos(turn), sn = Math.sin(turn);
        for (int q = 0; q < k; q++) {
            float ux = (p[q * 2] - c.cx) * scale * fx, uy = (p[q * 2 + 1] - c.cy) * scale;
            if (m.wobble > 0) {
                // its corners sway, each its own way
                double ph = m.time * 2.1 + (c.index * 17 + q * 5) % 31;
                ux += (float) (Math.sin(ph) * m.wobble * 4);
                uy += (float) (Math.cos(ph * 1.3) * m.wobble * 4);
            }
            float x = (float) (c.cx + ox + ux * cs - uy * sn), y = (float) (c.cy + oy + ux * sn + uy * cs);
            if (q == 0) {
                into.moveTo(x, y);
            } else {
                into.lineTo(x, y);
            }
        }
        into.closePath();
    }

    /**
     * Add the cell's edges as strings, half w wide, swinging amp px in harmonic h at time t, to the path.
     * An edge two cells share is drawn once (seen holds the edges drawn so far), its swing set by where
     * it is, so neighbours agree.
     */
    public static void strings(Cell c, float w, float amp, int h, float t, java.util.Set<Long> seen, GeneralPath into) {
        float[] p = c.poly;
        int k = p.length / 2;
        for (int q = 0; q < k; q++) {
            float ax = p[q * 2], ay = p[q * 2 + 1], bx = p[((q + 1) % k) * 2], by = p[((q + 1) % k) * 2 + 1];
            if (ax > bx || ax == bx && ay > by) {
                // one way round for every edge, so a shared edge is the same string from either cell
                float tx = ax, ty = ay;
                ax = bx;
                ay = by;
                bx = tx;
                by = ty;
            }
            long key = edgeKey(ax, ay, bx, by);
            if (seen != null && !seen.add(key)) {
                continue;
            }
            float len = (float) Math.hypot(bx - ax, by - ay);
            if (len < 0.5f) {
                continue;
            }
            float nx = -(by - ay) / len, ny = (bx - ax) / len;
            int steps = Math.max(2, Math.min(24, (int) (len / 4)));
            float swing = (float) (amp * Math.sin(t * 6.0 + (ax + bx) * 0.031 + (ay + by) * 0.047));
            float[] x = new float[steps + 1], y = new float[steps + 1];
            for (int i = 0; i <= steps; i++) {
                float f = i / (float) steps;
                // a standing wave pinned at both ends: h humps
                float d = swing * (float) Math.sin(Math.PI * Math.max(1, h) * f);
                x[i] = ax + (bx - ax) * f + nx * d;
                y[i] = ay + (by - ay) * f + ny * d;
            }
            into.moveTo(x[0] + nx * w, y[0] + ny * w);
            for (int i = 1; i <= steps; i++) {
                into.lineTo(x[i] + nx * w, y[i] + ny * w);
            }
            for (int i = steps; i >= 0; i--) {
                into.lineTo(x[i] - nx * w, y[i] - ny * w);
            }
            into.closePath();
        }
    }

    /** an edge's key: its ends to the nearest half pixel */
    static long edgeKey(float ax, float ay, float bx, float by) {
        long a = (Math.round(ax * 2) & 0xFFFFL) << 48 | (Math.round(ay * 2) & 0xFFFFL) << 32;
        long b = (Math.round(bx * 2) & 0xFFFFL) << 16 | (Math.round(by * 2) & 0xFFFFL);
        return a | b;
    }

    /** Add a dot of radius r at each corner of the cell */
    public static void points(Cell c, float r, GeneralPath into) {
        if (r <= 0) {
            return;
        }
        for (int q = 0; q < c.poly.length; q += 2) {
            into.append(new Ellipse2D.Float(c.poly[q] - r, c.poly[q + 1] - r, r * 2, r * 2), false);
        }
    }

    /** the cell's outline as a closed path (for the mesh) */
    public static void outline(Cell c, GeneralPath into) {
        Motion still = new Motion();
        add(c, still, false, into);
    }

    /** how far its corners are from its middle, on average */
    static float radius(Cell c) {
        float s = 0;
        int k = c.poly.length / 2;
        for (int q = 0; q < k; q++) {
            s += (float) Math.hypot(c.poly[q * 2] - c.cx, c.poly[q * 2 + 1] - c.cy);
        }
        return s / Math.max(1, k);
    }

    static float hash01(long seed, long i) {
        long h = seed * 0x9E3779B97F4A7C15L + i * 0xBF58476D1CE4E5B9L;
        h ^= h >>> 31;
        h *= 0x94D049BB133111EBL;
        h ^= h >>> 29;
        return (h >>> 40) / (float) (1L << 24);
    }

    static int indexOf(String[] a, String v) {
        for (int i = 0; i < a.length; i++) {
            if (a[i].equals(v)) {
                return i;
            }
        }
        return -1;
    }
}
