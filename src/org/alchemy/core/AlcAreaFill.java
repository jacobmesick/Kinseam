/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Kinseam area fill geometry.
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.GeneralPath;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Geometry for filling an area: the inside of a drawn loop, rows laid across a
 * region, and the enclosed area around a tap (a flood fill of the canvas lines,
 * traced back into a vector outline).
 */
public final class AlcAreaFill {

    /** Most rows one region gets, whatever the spacing. */
    static final int MAX_ROWS = 2000;
    /** The tap picture is drawn at this scale of the canvas. */
    static final float TAP_SCALE = 0.5f;

    private AlcAreaFill() {
    }

    /**
     * The inside of a loop (closed straight from the last point to the first),
     * even-odd, so both lobes of a figure eight fill.
     *
     * @return the region, or null with fewer than 3 points or less inside than minArea
     */
    public static Area loop(float[] xs, float[] ys, int n, double minArea) {
        if (xs == null || ys == null) {
            return null;
        }
        n = Math.min(n, Math.min(xs.length, ys.length));
        if (n < 3) {
            return null;
        }
        double[] lx = new double[n];
        double[] ly = new double[n];
        int m = 0;
        for (int i = 0; i < n; i++) {
            if (Float.isFinite(xs[i]) && Float.isFinite(ys[i])) {
                lx[m] = xs[i];
                ly[m] = ys[i];
                m++;
            }
        }
        if (m < 3) {
            return null;
        }
        // fewer points, same outline (within half a pixel): everything after is quicker
        GeneralPath p = new GeneralPath(Path2D.WIND_EVEN_ODD);
        addLoop(p, Arrays.copyOf(lx, m), Arrays.copyOf(ly, m), 1, 0.5);
        Area a = new Area(p);
        if (a.isEmpty() || size(a) < minArea) {
            return null;
        }
        return a;
    }

    /** The area inside a region (sum of its outlines' areas). */
    public static double size(Area a) {
        double total = 0;
        double sub = 0;
        double fx = 0;
        double fy = 0;
        double lx = 0;
        double ly = 0;
        double[] c = new double[6];
        for (PathIterator it = a.getPathIterator(null, 0.5); !it.isDone(); it.next()) {
            int t = it.currentSegment(c);
            if (t == PathIterator.SEG_MOVETO) {
                total += sub;
                sub = 0;
                fx = lx = c[0];
                fy = ly = c[1];
            } else if (t == PathIterator.SEG_LINETO) {
                sub += lx * c[1] - c[0] * ly;
                lx = c[0];
                ly = c[1];
            } else if (t == PathIterator.SEG_CLOSE) {
                sub += lx * fy - fx * ly;
                lx = fx;
                ly = fy;
            }
        }
        total += sub;
        return Math.abs(total) / 2;
    }

    /**
     * Rows across a region along the angle (degrees, 0 = left to right), a
     * spacing apart, each a polyline {xs, ys} with points about every step.
     * Rows sit on a grid fixed to the canvas so fills side by side line up.
     */
    public static List<float[][]> rows(Area region, double angleDeg, float spacing, float step) {
        return rows(region, angleDeg, spacing, step, 0);
    }

    /** Rows as above, each moved sideways by offset (px, to the right of the angle) */
    public static List<float[][]> rows(Area region, double angleDeg, float spacing, float step, float offset) {
        List<float[][]> out = new ArrayList<>();
        if (!Float.isFinite(offset)) {
            offset = 0;
        }
        if (region == null || region.isEmpty()) {
            return out;
        }
        double th = Math.toRadians(angleDeg);
        Area r = region.createTransformedArea(AffineTransform.getRotateInstance(-th));
        Rectangle2D b = r.getBounds2D();
        if (!(spacing > 0.5f) || !Float.isFinite(spacing)) {
            spacing = 0.5f;
        }
        if (b.getHeight() / spacing > MAX_ROWS) {
            spacing = (float) (b.getHeight() / MAX_ROWS);
        }
        if (!(step > 0.5f) || !Float.isFinite(step)) {
            step = 0.5f;
        }
        List<double[]> edges = edges(r);
        double cos = Math.cos(th);
        double sin = Math.sin(th);
        double[] xs = new double[16];
        long k0 = (long) Math.floor((b.getMinY() - offset) / spacing - 0.5);
        for (long k = k0;; k++) {
            double y = (k + 0.5) * spacing + offset;
            if (y < b.getMinY()) {
                continue;
            }
            if (y > b.getMaxY()) {
                break;
            }
            int n = 0;
            for (double[] e : edges) {
                if ((e[1] <= y) != (e[3] <= y)) {
                    double x = e[0] + (y - e[1]) * (e[2] - e[0]) / (e[3] - e[1]);
                    if (n == xs.length) {
                        xs = Arrays.copyOf(xs, n * 2);
                    }
                    xs[n++] = x;
                }
            }
            Arrays.sort(xs, 0, n);
            for (int i = 0; i + 1 < n; i += 2) {
                double xa = xs[i];
                double xb = xs[i + 1];
                if (xb - xa < 0.5) {
                    continue;
                }
                int m = Math.max(2, (int) Math.ceil((xb - xa) / step) + 1);
                float[] px = new float[m];
                float[] py = new float[m];
                for (int j = 0; j < m; j++) {
                    double u = xa + (xb - xa) * j / (m - 1);
                    px[j] = (float) (u * cos - y * sin);
                    py[j] = (float) (u * sin + y * cos);
                }
                out.add(new float[][] {px, py});
            }
        }
        return out;
    }

    /**
     * Straight lines across the region along the angle, a spacing apart (moved sideways by
     * offset), each halfWidth either side of its row, cut exactly at the region's edge.
     * Rows are straight, so each line is one four-cornered band.
     */
    public static GeneralPath lines(Area region, double angleDeg, float spacing, float offset, float halfWidth) {
        GeneralPath p = new GeneralPath();
        if (region == null || region.isEmpty()) {
            return p;
        }
        double th = Math.toRadians(angleDeg);
        float nx = (float) -Math.sin(th) * halfWidth;
        float ny = (float) Math.cos(th) * halfWidth;
        GeneralPath band = new GeneralPath();
        for (float[][] row : rows(region, angleDeg, spacing, Float.MAX_VALUE, offset)) {
            int last = row[0].length - 1;
            float x0 = row[0][0];
            float y0 = row[1][0];
            float x1 = row[0][last];
            float y1 = row[1][last];
            band.reset();
            band.moveTo(x0 - nx, y0 - ny);
            band.lineTo(x1 - nx, y1 - ny);
            band.lineTo(x1 + nx, y1 + ny);
            band.lineTo(x0 + nx, y0 + ny);
            band.closePath();
            // each band cut on its own: one Area of hundreds of bands is far slower
            Area a = new Area(band);
            a.intersect(region);
            p.append(a, false);
        }
        return p;
    }

    /** {min, max} of n points along the angle's direction (degrees). */
    public static float[] extent(float[] xs, float[] ys, int n, double angleDeg) {
        if (n < 1) {
            return new float[] {0, 0};
        }
        double th = Math.toRadians(angleDeg), cos = Math.cos(th), sin = Math.sin(th);
        double lo = Double.POSITIVE_INFINITY, hi = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < n; i++) {
            double p = xs[i] * cos + ys[i] * sin;
            lo = Math.min(lo, p);
            hi = Math.max(hi, p);
        }
        return new float[] {(float) lo, (float) hi};
    }

    /**
     * The part of the closed polygon (n points, filled non-zero, may cross itself) between a and b
     * along the angle (degrees), without Area: the polygon clipped to each side of the strip in turn
     * (clipping to a half-plane keeps the winding of every point inside it). O(n).
     */
    public static GeneralPath strip(float[] xs, float[] ys, int n, double angleDeg, float a, float b) {
        GeneralPath out = new GeneralPath(GeneralPath.WIND_NON_ZERO, n + 8);
        if (n < 3 || b <= a) {
            return out;
        }
        double th = Math.toRadians(angleDeg), cos = Math.cos(th), sin = Math.sin(th);
        float[][] p = clipHalf(xs, ys, n, cos, sin, a, true);
        p = clipHalf(p[0], p[1], p[0].length, cos, sin, b, false);
        int m = p[0].length;
        if (m < 3) {
            return out;
        }
        out.moveTo(p[0][0], p[1][0]);
        for (int i = 1; i < m; i++) {
            out.lineTo(p[0][i], p[1][i]);
        }
        out.closePath();
        return out;
    }

    /** Sutherland-Hodgman against one side: u = x cos + y sin >= limit (keepAbove) or <= limit */
    private static float[][] clipHalf(float[] xs, float[] ys, int n, double cos, double sin, float limit, boolean keepAbove) {
        float[] ox = new float[n * 2 + 2], oy = new float[n * 2 + 2];
        int m = 0;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            double ui = xs[i] * cos + ys[i] * sin - limit, uj = xs[j] * cos + ys[j] * sin - limit;
            boolean inI = keepAbove ? ui >= 0 : ui <= 0, inJ = keepAbove ? uj >= 0 : uj <= 0;
            if (inI) {
                ox[m] = xs[i];
                oy[m++] = ys[i];
            }
            if (inI != inJ) {
                double t = ui / (ui - uj);
                ox[m] = (float) (xs[i] + (xs[j] - xs[i]) * t);
                oy[m++] = (float) (ys[i] + (ys[j] - ys[i]) * t);
            }
        }
        return new float[][] {java.util.Arrays.copyOf(ox, m), java.util.Arrays.copyOf(oy, m)};
    }

    /** {min, max} of the region along the angle's direction (degrees). */
    public static float[] extent(Area region, double angleDeg) {
        double th = Math.toRadians(angleDeg);
        double cos = Math.cos(th);
        double sin = Math.sin(th);
        double lo = Double.POSITIVE_INFINITY;
        double hi = Double.NEGATIVE_INFINITY;
        double[] c = new double[6];
        if (region != null) {
            for (PathIterator it = region.getPathIterator(null, 0.5); !it.isDone(); it.next()) {
                int t = it.currentSegment(c);
                if (t == PathIterator.SEG_MOVETO || t == PathIterator.SEG_LINETO) {
                    double p = c[0] * cos + c[1] * sin;
                    lo = Math.min(lo, p);
                    hi = Math.max(hi, p);
                }
            }
        }
        if (lo > hi) {
            return new float[] {0, 0};
        }
        return new float[] {(float) lo, (float) hi};
    }

    /** The straight edges {x1, y1, x2, y2} of a region's flattened outline. */
    static List<double[]> edges(Area a) {
        List<double[]> out = new ArrayList<>();
        double[] c = new double[6];
        double fx = 0;
        double fy = 0;
        double lx = 0;
        double ly = 0;
        for (PathIterator it = a.getPathIterator(null, 0.25); !it.isDone(); it.next()) {
            int t = it.currentSegment(c);
            if (t == PathIterator.SEG_MOVETO) {
                fx = lx = c[0];
                fy = ly = c[1];
            } else if (t == PathIterator.SEG_LINETO) {
                if (ly != c[1]) {
                    out.add(new double[] {lx, ly, c[0], c[1]});
                }
                lx = c[0];
                ly = c[1];
            } else if (t == PathIterator.SEG_CLOSE) {
                if (ly != fy) {
                    out.add(new double[] {lx, ly, fx, fy});
                }
                lx = fx;
                ly = fy;
            }
        }
        return out;
    }

    /**
     * The area enclosed by lines around a tap. Walls are drawn into a half-size
     * picture (width 0 = a filled shape, else a line that wide), grown by gap so
     * small openings count as closed, and flooded from the tap.
     *
     * @return the enclosed area, or null if the tap is on a line, off the canvas,
     *         or the flood reaches the canvas edge (nothing encloses it)
     */
    public static Area tap(List<Shape> walls, List<Float> wallWidths, int w, int h, float x, float y, float gap) {
        if (w <= 0 || h <= 0 || !(x >= 0 && x < w && y >= 0 && y < h)) {
            return null;
        }
        int mw = Math.max(1, (int) Math.ceil(w * TAP_SCALE));
        int mh = Math.max(1, (int) Math.ceil(h * TAP_SCALE));
        BufferedImage img = new BufferedImage(mw, mh, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.scale(TAP_SCALE, TAP_SCALE);
        g.setColor(Color.WHITE);
        if (walls != null) {
            for (int i = 0; i < walls.size(); i++) {
                Shape s = walls.get(i);
                if (s == null) {
                    continue;
                }
                float lw = (wallWidths != null && i < wallWidths.size() && wallWidths.get(i) != null)
                        ? wallWidths.get(i) : 0;
                try {
                    if (lw > 0 && Float.isFinite(lw)) {
                        // a little wider than drawn, so a thin line has no holes
                        g.setStroke(new BasicStroke(Math.max(lw, 2) + 1,
                                BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                        g.draw(s);
                    } else {
                        g.fill(s);
                        // and its edge, so a filled line thinner than a picture pixel still holds
                        g.setStroke(new BasicStroke(1 / TAP_SCALE, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                        g.draw(s);
                    }
                } catch (RuntimeException e) {
                    // a shape that cannot be drawn is no wall
                }
            }
        }
        g.dispose();
        byte[] px = ((DataBufferByte) img.getRaster().getDataBuffer()).getData();
        int n = mw * mh;
        boolean[] wall = new boolean[n];
        for (int i = 0; i < n; i++) {
            wall[i] = px[i] != 0;
        }
        int tx = Math.min(mw - 1, (int) (x * TAP_SCALE));
        int ty = Math.min(mh - 1, (int) (y * TAP_SCALE));
        int start = ty * mw + tx;
        if (wall[start]) {
            return null;
        }
        int gr = (gap > 0 && Float.isFinite(gap)) ? (int) Math.ceil(Math.min(gap, 200) * TAP_SCALE) : 0;
        boolean[] grown = gr > 0 ? dilate(wall, mw, mh, gr) : wall;
        if (grown[start]) {
            // near a line: start from the closest open spot
            start = nearestOpen(wall, grown, mw, mh, start, gr + 1);
            if (start < 0) {
                return null;
            }
        }
        // flood (4-connected, so thin diagonal lines hold)
        boolean[] in = new boolean[n];
        int[] queue = new int[n];
        int head = 0;
        int tail = 0;
        queue[tail++] = start;
        in[start] = true;
        while (head < tail) {
            int p = queue[head++];
            int px0 = p % mw;
            int py0 = p / mw;
            if (px0 == 0 || py0 == 0 || px0 == mw - 1 || py0 == mh - 1) {
                return null; // open to the canvas edge
            }
            int[] nb = {p - 1, p + 1, p - mw, p + mw};
            for (int q : nb) {
                if (!in[q] && !grown[q]) {
                    in[q] = true;
                    queue[tail++] = q;
                }
            }
        }
        if (tail < 4) {
            return null;
        }
        if (gr > 0) {
            // grow back up to the lines, without crossing them
            int[] dist = new int[n];
            Arrays.fill(dist, -1);
            head = 0;
            for (int i = 0; i < tail; i++) {
                dist[queue[i]] = 0;
            }
            int end = tail;
            while (head < end) {
                int p = queue[head++];
                if (dist[p] >= gr) {
                    continue;
                }
                int px0 = p % mw;
                int py0 = p / mw;
                if (px0 > 0) {
                    end = reach(p - 1, p, dist, wall, in, queue, end);
                }
                if (px0 < mw - 1) {
                    end = reach(p + 1, p, dist, wall, in, queue, end);
                }
                if (py0 > 0) {
                    end = reach(p - mw, p, dist, wall, in, queue, end);
                }
                if (py0 < mh - 1) {
                    end = reach(p + mw, p, dist, wall, in, queue, end);
                }
            }
        }
        return trace(in, mw, mh, 1 / TAP_SCALE);
    }

    private static int reach(int q, int p, int[] dist, boolean[] wall, boolean[] in, int[] queue, int end) {
        if (dist[q] < 0 && !wall[q]) {
            dist[q] = dist[p] + 1;
            in[q] = true;
            queue[end++] = q;
        }
        return end;
    }

    /** The closest pixel (through open space) that is clear of the grown walls. */
    private static int nearestOpen(boolean[] wall, boolean[] grown, int mw, int mh, int start, int radius) {
        int n = mw * mh;
        int[] dist = new int[n];
        Arrays.fill(dist, -1);
        int[] queue = new int[n];
        int head = 0;
        int tail = 0;
        queue[tail++] = start;
        dist[start] = 0;
        while (head < tail) {
            int p = queue[head++];
            if (!grown[p]) {
                return p;
            }
            if (dist[p] >= radius) {
                continue;
            }
            int px0 = p % mw;
            int py0 = p / mw;
            int[] nb = {px0 > 0 ? p - 1 : -1, px0 < mw - 1 ? p + 1 : -1,
                py0 > 0 ? p - mw : -1, py0 < mh - 1 ? p + mw : -1};
            for (int q : nb) {
                if (q >= 0 && dist[q] < 0 && !wall[q]) {
                    dist[q] = dist[p] + 1;
                    queue[tail++] = q;
                }
            }
        }
        return -1;
    }

    /** Grow set pixels by r (a square), in two passes. */
    static boolean[] dilate(boolean[] src, int mw, int mh, int r) {
        boolean[] tmp = new boolean[src.length];
        boolean[] out = new boolean[src.length];
        for (int y = 0; y < mh; y++) {
            int row = y * mw;
            int count = 0;
            for (int x = 0; x < Math.min(r, mw); x++) {
                if (src[row + x]) {
                    count++;
                }
            }
            for (int x = 0; x < mw; x++) {
                int add = x + r;
                if (add < mw && src[row + add]) {
                    count++;
                }
                int drop = x - r - 1;
                if (drop >= 0 && src[row + drop]) {
                    count--;
                }
                tmp[row + x] = count > 0;
            }
        }
        for (int x = 0; x < mw; x++) {
            int count = 0;
            for (int y = 0; y < Math.min(r, mh); y++) {
                if (tmp[y * mw + x]) {
                    count++;
                }
            }
            for (int y = 0; y < mh; y++) {
                int add = y + r;
                if (add < mh && tmp[add * mw + x]) {
                    count++;
                }
                int drop = y - r - 1;
                if (drop >= 0 && tmp[drop * mw + x]) {
                    count--;
                }
                out[y * mw + x] = count > 0;
            }
        }
        return out;
    }

    /**
     * Trace a pixel set into a vector region: the pixels' boundary edges are
     * linked into loops, stairs smoothed into diagonals and the loops
     * simplified. Even-odd, so holes (islands) stay out.
     */
    static Area trace(boolean[] in, int mw, int mh, float scale) {
        int vw = mw + 1;
        int nv = vw * (mh + 1);
        // each vertex starts at most two boundary edges
        int[] out1 = new int[nv];
        int[] out2 = new int[nv];
        Arrays.fill(out1, -1);
        Arrays.fill(out2, -1);
        int edges = 0;
        for (int y = 0; y < mh; y++) {
            for (int x = 0; x < mw; x++) {
                int p = y * mw + x;
                if (!in[p]) {
                    continue;
                }
                int tl = y * vw + x;
                int tr = tl + 1;
                int bl = tl + vw;
                int br = bl + 1;
                if (y == 0 || !in[p - mw]) {
                    edges += link(out1, out2, tl, tr);
                }
                if (x == mw - 1 || !in[p + 1]) {
                    edges += link(out1, out2, tr, br);
                }
                if (y == mh - 1 || !in[p + mw]) {
                    edges += link(out1, out2, br, bl);
                }
                if (x == 0 || !in[p - 1]) {
                    edges += link(out1, out2, bl, tl);
                }
            }
        }
        GeneralPath path = new GeneralPath(Path2D.WIND_EVEN_ODD);
        int[] loop = new int[Math.max(4, edges + 1)];
        for (int v0 = 0; v0 < nv; v0++) {
            while (out1[v0] >= 0 || out2[v0] >= 0) {
                int len = 0;
                int v = v0;
                do {
                    loop[len++] = v;
                    int next;
                    if (out1[v] >= 0) {
                        next = out1[v];
                        out1[v] = -1;
                    } else {
                        next = out2[v];
                        out2[v] = -1;
                    }
                    v = next;
                } while (v != v0 && v >= 0 && len < loop.length);
                addLoop(path, loop, len, vw, scale);
            }
        }
        Area a = new Area(path);
        return a.isEmpty() ? null : a;
    }

    private static int link(int[] out1, int[] out2, int from, int to) {
        if (out1[from] < 0) {
            out1[from] = to;
        } else {
            out2[from] = to;
        }
        return 1;
    }

    /** Smooth (edge midpoints) and simplify one loop of pixel corners, then add it to the path. */
    private static void addLoop(GeneralPath path, int[] loop, int len, int vw, float scale) {
        if (len < 3) {
            return;
        }
        double[] xs = new double[len];
        double[] ys = new double[len];
        for (int i = 0; i < len; i++) {
            int a = loop[i];
            int b = loop[(i + 1) % len];
            xs[i] = ((a % vw) + (b % vw)) * 0.5;
            ys[i] = ((a / vw) + (b / vw)) * 0.5;
        }
        addLoop(path, xs, ys, scale, 0.6);
    }

    /** Simplify one closed loop (within tol) and add it to the path, scaled */
    private static void addLoop(GeneralPath path, double[] xs, double[] ys, float scale, double tol) {
        int len = xs.length;
        boolean[] keep = new boolean[len];
        // split the loop at point 0 and the point farthest from it
        int far = 0;
        double best = -1;
        for (int i = 1; i < len; i++) {
            double d = (xs[i] - xs[0]) * (xs[i] - xs[0]) + (ys[i] - ys[0]) * (ys[i] - ys[0]);
            if (d > best) {
                best = d;
                far = i;
            }
        }
        keep[0] = true;
        keep[far] = true;
        simplify(xs, ys, 0, far, keep, tol);
        simplify(xs, ys, far, len, keep, tol);
        boolean first = true;
        int kept = 0;
        for (int i = 0; i < len; i++) {
            if (!keep[i]) {
                continue;
            }
            kept++;
            float fx = (float) (xs[i] * scale);
            float fy = (float) (ys[i] * scale);
            if (first) {
                path.moveTo(fx, fy);
                first = false;
            } else {
                path.lineTo(fx, fy);
            }
        }
        if (kept >= 3) {
            path.closePath();
        }
    }

    /** Douglas-Peucker between a and b (b may equal len, meaning point 0). */
    private static void simplify(double[] xs, double[] ys, int a, int b, boolean[] keep, double tol) {
        int len = xs.length;
        int[] stack = new int[64];
        int sp = 0;
        stack[sp++] = a;
        stack[sp++] = b;
        while (sp > 0) {
            int hi = stack[--sp];
            int lo = stack[--sp];
            if (hi - lo < 2) {
                continue;
            }
            double ax = xs[lo];
            double ay = ys[lo];
            double bx = xs[hi % len];
            double by = ys[hi % len];
            double dx = bx - ax;
            double dy = by - ay;
            double dl = Math.sqrt(dx * dx + dy * dy);
            int idx = -1;
            double best = tol;
            for (int i = lo + 1; i < hi; i++) {
                double d;
                if (dl < 1e-9) {
                    d = Math.hypot(xs[i] - ax, ys[i] - ay);
                } else {
                    d = Math.abs((xs[i] - ax) * dy - (ys[i] - ay) * dx) / dl;
                }
                if (d > best) {
                    best = d;
                    idx = i;
                }
            }
            if (idx >= 0) {
                keep[idx] = true;
                if (sp + 4 > stack.length) {
                    stack = Arrays.copyOf(stack, stack.length * 2);
                }
                stack[sp++] = lo;
                stack[sp++] = idx;
                stack[sp++] = idx;
                stack[sp++] = hi;
            }
        }
    }

    /**
     * A region ready for many quick questions while marks are laid in it: is a box wholly
     * inside, wholly outside or across the edge (from a small picture of the region), and the
     * part of a mark inside it (cut against a nearby piece of the outline, not all of it).
     */
    public static final class Region {

        public final Area area;
        private final double x0, y0, cell;
        private final int gw, gh;
        /** summed counts of cells whose centre is inside, (gw + 1) x (gh + 1) */
        private final int[] sat;
        private final Map<Long, Area> pieces = new HashMap<>();
        private static final int TILE = 64;

        public Region(Area a) {
            area = a;
            Rectangle2D b = a.getBounds2D();
            double c = 2;
            while ((b.getWidth() / c + 3) * (b.getHeight() / c + 3) > 4000000) {
                c *= 2;
            }
            cell = c;
            x0 = Math.floor(b.getMinX()) - c;
            y0 = Math.floor(b.getMinY()) - c;
            gw = (int) Math.ceil((b.getMaxX() - x0) / c) + 2;
            gh = (int) Math.ceil((b.getMaxY() - y0) / c) + 2;
            BufferedImage img = new BufferedImage(gw, gh, BufferedImage.TYPE_BYTE_GRAY);
            Graphics2D g = img.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
            g.scale(1 / c, 1 / c);
            g.translate(-x0, -y0);
            g.setColor(Color.WHITE);
            g.fill(a);
            g.dispose();
            byte[] px = ((DataBufferByte) img.getRaster().getDataBuffer()).getData();
            sat = new int[(gw + 1) * (gh + 1)];
            for (int y = 0; y < gh; y++) {
                int run = 0;
                for (int x = 0; x < gw; x++) {
                    run += px[y * gw + x] != 0 ? 1 : 0;
                    sat[(y + 1) * (gw + 1) + x + 1] = sat[y * (gw + 1) + x + 1] + run;
                }
            }
        }

        private int inside(int ax, int ay, int bx, int by) {
            int w = gw + 1;
            return sat[(by + 1) * w + bx + 1] - sat[ay * w + bx + 1] - sat[(by + 1) * w + ax] + sat[ay * w + ax];
        }

        /** 1: the box is wholly inside; 0: wholly outside; -1: across the edge (or unsure) */
        public int classify(Rectangle2D r) {
            // the cells under the box, and one more all round: a cell is in when its centre is
            int ax = (int) Math.floor((r.getMinX() - x0) / cell) - 1;
            int ay = (int) Math.floor((r.getMinY() - y0) / cell) - 1;
            int bx = (int) Math.floor((r.getMaxX() - x0) / cell) + 1;
            int by = (int) Math.floor((r.getMaxY() - y0) / cell) + 1;
            if (bx < 0 || by < 0 || ax >= gw || ay >= gh || !(r.getWidth() >= 0)) {
                return 0;
            }
            boolean whole = ax >= 0 && ay >= 0 && bx < gw && by < gh;
            ax = Math.max(0, ax);
            ay = Math.max(0, ay);
            bx = Math.min(gw - 1, bx);
            by = Math.min(gh - 1, by);
            int in = inside(ax, ay, bx, by);
            if (in == 0) {
                return 0;
            }
            return whole && in == (bx - ax + 1) * (by - ay + 1) ? 1 : -1;
        }

        /** Add the part of s inside the region to out, wound the same way as s */
        public void clipInto(GeneralPath out, Shape s) {
            Rectangle2D b = s.getBounds2D();
            Area piece = area;
            long tx = (long) Math.floor(b.getCenterX() / TILE);
            long ty = (long) Math.floor(b.getCenterY() / TILE);
            if (b.getWidth() < TILE * 2 && b.getHeight() < TILE * 2) {
                Long key = (tx << 32) ^ (ty & 0xffffffffL);
                piece = pieces.get(key);
                if (piece == null) {
                    piece = new Area(new Rectangle2D.Double(tx * TILE - TILE * 1.5, ty * TILE - TILE * 1.5, TILE * 4, TILE * 4));
                    piece.intersect(area);
                    pieces.put(key, piece);
                }
            }
            Area a = new Area(s);
            a.intersect(piece);
            if (a.isEmpty()) {
                return;
            }
            if ((signed(s) >= 0) == (signed(a) >= 0)) {
                out.append(a, false);
            } else {
                appendReversed(out, a);
            }
        }
    }

    /** Signed area of a shape's outlines (the sign says which way they wind) */
    static double signed(Shape sh) {
        double total = 0;
        double fx = 0;
        double fy = 0;
        double lx = 0;
        double ly = 0;
        double[] c = new double[6];
        for (PathIterator it = sh.getPathIterator(null, 0.5); !it.isDone(); it.next()) {
            int t = it.currentSegment(c);
            if (t == PathIterator.SEG_MOVETO) {
                total += lx * fy - fx * ly;
                fx = lx = c[0];
                fy = ly = c[1];
            } else if (t == PathIterator.SEG_LINETO) {
                total += lx * c[1] - c[0] * ly;
                lx = c[0];
                ly = c[1];
            } else if (t == PathIterator.SEG_CLOSE) {
                total += lx * fy - fx * ly;
                lx = fx;
                ly = fy;
            }
        }
        total += lx * fy - fx * ly;
        return total / 2;
    }

    /** Append a shape's outlines to out, each wound the other way */
    static void appendReversed(GeneralPath out, Shape sh) {
        List<double[]> segs = new ArrayList<>();
        double[] c = new double[6];
        double sx = 0;
        double sy = 0;
        for (PathIterator it = sh.getPathIterator(null); !it.isDone(); it.next()) {
            int t = it.currentSegment(c);
            if (t == PathIterator.SEG_MOVETO) {
                flushReversed(out, sx, sy, segs);
                sx = c[0];
                sy = c[1];
            } else if (t == PathIterator.SEG_CLOSE) {
                flushReversed(out, sx, sy, segs);
            } else {
                double[] seg = new double[7];
                seg[0] = t;
                System.arraycopy(c, 0, seg, 1, 6);
                segs.add(seg);
            }
        }
        flushReversed(out, sx, sy, segs);
    }

    private static void flushReversed(GeneralPath out, double sx, double sy, List<double[]> segs) {
        if (segs.isEmpty()) {
            return;
        }
        // where each segment starts: the end of the one before (the first: the move)
        int n = segs.size();
        double[] px = new double[n + 1];
        double[] py = new double[n + 1];
        px[0] = sx;
        py[0] = sy;
        for (int i = 0; i < n; i++) {
            double[] s = segs.get(i);
            int k = s[0] == PathIterator.SEG_LINETO ? 1 : s[0] == PathIterator.SEG_QUADTO ? 3 : 5;
            px[i + 1] = s[k];
            py[i + 1] = s[k + 1];
        }
        out.moveTo(px[n], py[n]);
        for (int i = n - 1; i >= 0; i--) {
            double[] s = segs.get(i);
            if (s[0] == PathIterator.SEG_LINETO) {
                out.lineTo(px[i], py[i]);
            } else if (s[0] == PathIterator.SEG_QUADTO) {
                out.quadTo(s[1], s[2], px[i], py[i]);
            } else {
                out.curveTo(s[3], s[4], s[1], s[2], px[i], py[i]);
            }
        }
        out.closePath();
        segs.clear();
    }
}
