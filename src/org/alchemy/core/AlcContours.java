/*
 * Kinseam - Contours: lines traced from a field over a region (Brush Lab's contours layer).
 * A region (a band along a stroke, or the loop a stroke closes) gets a field on a fine grid:
 * parallel lines, rings round its middle, lines that follow the stroke, or a ridge (a hill along
 * the stroke, like a survey map). Its contour lines are traced with marching squares. A second,
 * nearly identical set of lines can lie on top, turned and stretched a little: where the two sets
 * cross, large interference (moire) waves appear and sweep through the band when the top set
 * moves. The music moves the lines: a step out on each kick, a steady roll, the bass swelling the
 * field and turning the top set.
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.geom.Area;
import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;

public final class AlcContours {

    public static final String[] FIELDS = {"lines", "rings", "follow", "ridge"};
    /** most grid points one layer of one stroke uses (the cells get bigger past it) */
    public static final int MAX_NODES = 120000;
    /** most line pieces one layer of one stroke traces in a frame */
    public static final int MAX_PIECES = 60000;
    /** how the lines pick their colour slot */
    public static final int BY_LEVEL = 0, BY_ALONG = 1, BY_DEPTH = 2, BY_RANDOM = 3;

    /** what a layer asks for */
    public static final class Params {

        public String field = "lines";
        /** px between lines, the lines' angle (degrees, lines), Rough 0..100 */
        public float spacing = 8, angle, rough;
        public long seed = 1;
    }

    /** a region's field on a grid, made again only when what it is made from changes */
    public static final class Grid {

        public float x0, y0, cell, cx, cy;
        public int w, h;
        /** the field in line units at each grid point (lines at whole numbers + 0.5) */
        public float[] base;
        /** 0..1 along the stroke, and 0..1 from the stroke's middle line (band) or the loop's edge (loop) out */
        public float[] along, depth;
        /** the cells (by their top left grid point) with all four corners in the region */
        public int[] cells;
        public int count;
        /** the field's place in FIELDS, its spacing (px), how far the region reaches from the stroke or the loop's edge (px), a loop's */
        int kind;
        float spacing, reach;
        boolean loop;
    }

    /** the music this frame (phase in line units; turn radians and scale for the top set; interfere 0: no top set) */
    public static final class Motion {

        public float phase, swell, turn, scale = 1;
        public boolean top;
    }

    private AlcContours() {
    }

    /**
     * The field over the region: the loop's region when region is not null, else a band bandW px wide
     * along the stroke (xs, ys, n points).
     */
    public static Grid plan(final Area region, float[] xs, float[] ys, int n, float bandW, Params p) {
        final Grid g = new Grid();
        if (n == 1 && region != null) {   // a tap: an area and one point
            return plan(region, new float[]{xs[0], xs[0]}, new float[]{ys[0], ys[0]}, 2, bandW, p);
        }
        if (n < 2) {
            g.base = new float[0];
            g.cells = new int[0];
            return g;
        }
        final float half = Math.max(1, bandW / 2);
        Rectangle2D b;
        if (region != null) {
            b = region.getBounds2D();
        } else {
            float minx = Float.MAX_VALUE, miny = Float.MAX_VALUE, maxx = -Float.MAX_VALUE, maxy = -Float.MAX_VALUE;
            for (int i = 0; i < n; i++) {
                minx = Math.min(minx, xs[i]);
                maxx = Math.max(maxx, xs[i]);
                miny = Math.min(miny, ys[i]);
                maxy = Math.max(maxy, ys[i]);
            }
            b = new Rectangle2D.Float(minx - half, miny - half, maxx - minx + 2 * half, maxy - miny + 2 * half);
        }
        float spacing = Math.max(1.5f, p.spacing);
        float cell = Math.max(1.5f, Math.min(4, spacing / 3));
        while ((b.getWidth() / cell + 2) * (b.getHeight() / cell + 2) > MAX_NODES) {
            cell *= 1.25f;
        }
        g.cell = cell;
        g.x0 = (float) b.getX() - cell;
        g.y0 = (float) b.getY() - cell;
        g.w = (int) Math.ceil(b.getWidth() / cell) + 3;
        g.h = (int) Math.ceil(b.getHeight() / cell) + 3;
        int nodes = g.w * g.h;
        // the stroke, thinned to at most 240 pieces, for each point's distance to it and place along it
        int step = Math.max(1, (n - 1) / 240);
        final int m = (n - 1) / step + 1 + ((n - 1) % step == 0 ? 0 : 1);
        final float[] sx = new float[m], sy = new float[m], sa = new float[m];
        float[] arc = AlcLab.arc(xs, ys, n);
        float total = Math.max(1e-3f, arc[n - 1]);
        for (int j = 0, i = 0; j < m; j++, i = Math.min(n - 1, i + step)) {
            int k = j == m - 1 ? n - 1 : i;
            sx[j] = xs[k];
            sy[j] = ys[k];
            sa[j] = arc[k] / total;
        }
        // the middle: the middle of the stroke's points
        double mx = 0, my = 0;
        for (int i = 0; i < n; i++) {
            mx += xs[i];
            my += ys[i];
        }
        g.cx = (float) (mx / n);
        g.cy = (float) (my / n);
        final float[] dist = new float[nodes];
        g.along = new float[nodes];
        g.depth = new float[nodes];
        final boolean[] in = new boolean[nodes];
        final float[] deepest = new float[g.h];
        final AlcStretches line = new AlcStretches(sx, sy, m);
        final AlcCells.Inside inside = region == null ? null : new AlcCells.Inside(region);
        // each row on its own, side by side
        AlcParallel.forEach(g.h, new java.util.function.IntConsumer() {

            @Override
            public void accept(int yi) {
                float y = g.y0 + yi * g.cell;
                int near = 0;
                for (int xi = 0; xi < g.w; xi++) {
                    float x = g.x0 + xi * g.cell;
                    int at = yi * g.w + xi;
                    float best = Float.MAX_VALUE, al = 0, within = line.within(x, y, near);   // (the piece nearest to the place before)
                    for (int s = 0; s < line.count; s++) {
                        if (line.beyond(s, x, y, within)) {
                            continue;
                        }
                        for (int j = s * AlcStretches.LONG, to = Math.min(m - 1, j + AlcStretches.LONG); j < to; j++) {
                            float ax = sx[j], ay = sy[j], bx = sx[j + 1] - ax, by = sy[j + 1] - ay;
                            float ll = bx * bx + by * by;
                            float t = ll < 1e-6f ? 0 : Math.max(0, Math.min(1, ((x - ax) * bx + (y - ay) * by) / ll));
                            float ex = x - ax - bx * t, ey = y - ay - by * t;
                            float d = ex * ex + ey * ey;
                            if (d < best) {
                                best = d;
                                al = sa[j] + (sa[j + 1] - sa[j]) * t;
                                near = j;
                            }
                        }
                    }
                    float d = (float) Math.sqrt(best);
                    dist[at] = d;
                    g.along[at] = al;
                    in[at] = inside != null ? inside.has(x, y) : d <= half;
                    if (inside != null && in[at]) {
                        deepest[yi] = Math.max(deepest[yi], d);
                    }
                }
            }
        });
        float maxIn = 1;
        for (float d : deepest) {
            maxIn = Math.max(maxIn, d);
        }
        float reach = region != null ? maxIn : half;
        String f = p.field;
        g.kind = Math.max(0, indexOf(FIELDS, f));
        g.spacing = spacing;
        g.reach = reach;
        g.loop = region != null;
        double a = Math.toRadians(p.angle);
        float ca = (float) Math.cos(a), sa2 = (float) Math.sin(a);
        float rough = Math.max(0, Math.min(100, p.rough)) / 100f * 1.2f;
        float noiseScale = 1f / (spacing * 3);
        g.base = new float[nodes];
        for (int yi = 0; yi < g.h; yi++) {
            float y = g.y0 + yi * cell;
            for (int xi = 0; xi < g.w; xi++) {
                float x = g.x0 + xi * cell;
                int at = yi * g.w + xi;
                float d = dist[at];
                // 0 at the stroke (band) or the loop's edge, 1 at the band's edge or the loop's deepest point
                float dep = Math.min(1, d / reach);
                g.depth[at] = dep;
                float v;
                if ("rings".equals(f)) {
                    v = (float) Math.hypot(x - g.cx, y - g.cy) / spacing;
                } else if ("follow".equals(f)) {
                    v = d / spacing;
                } else if ("ridge".equals(f)) {
                    // a hill: highest along the stroke (band) or in the loop's middle, nothing at the edge
                    float hgt = region != null ? (float) Math.sin(Math.PI / 2 * dep) : 0.5f * (1 + (float) Math.cos(Math.PI * dep));
                    v = hgt * reach / spacing;
                } else {
                    v = ((x - g.cx) * ca + (y - g.cy) * sa2) / spacing;
                }
                if (rough > 0) {
                    float r = rough * (noise(x * noiseScale, y * noiseScale, p.seed) - 0.5f) * 2;
                    // a ridge's ground is flat at the region's edge: no specks of lines out there
                    v += "ridge".equals(f) ? r * Math.min(1, v * 3 * spacing / Math.max(1, reach)) : r;
                }
                g.base[at] = v;
            }
        }
        // the cells inside the region
        int[] cells = new int[(g.w - 1) * (g.h - 1)];
        int c = 0;
        for (int yi = 0; yi < g.h - 1; yi++) {
            for (int xi = 0; xi < g.w - 1; xi++) {
                int at = yi * g.w + xi;
                if (in[at] && in[at + 1] && in[at + g.w] && in[at + g.w + 1]) {
                    cells[c++] = at;
                }
            }
        }
        g.cells = cells;
        g.count = c;
        return g;
    }

    /** the field seen through the top set's turn and stretch about the middle (NaN: off the grid) */
    static float top(Grid g, int at, Motion m, float cos, float sin) {
        int xi = at % g.w, yi = at / g.w;
        float x = g.x0 + xi * g.cell - g.cx, y = g.y0 + yi * g.cell - g.cy;
        float qx = (x * cos + y * sin) / m.scale + g.cx, qy = (-x * sin + y * cos) / m.scale + g.cy;
        float fx = (qx - g.x0) / g.cell, fy = (qy - g.y0) / g.cell;
        int ix = (int) Math.floor(fx), iy = (int) Math.floor(fy);
        if (ix < 0 || iy < 0 || ix >= g.w - 1 || iy >= g.h - 1) {
            return Float.NaN;
        }
        float tx = fx - ix, ty = fy - iy;
        int k = iy * g.w + ix;
        float a = g.base[k], b = g.base[k + 1], c = g.base[k + g.w], d = g.base[k + g.w + 1];
        return (a * (1 - tx) + b * tx) * (1 - ty) + (c * (1 - tx) + d * tx) * ty;
    }

    /**
     * Trace the lines into paths (slots of them, each piece by the rule by), the heavy (index) lines,
     * every index-th, into heavy (index 0: none). The top set, when the motion has one, too. Pieces traced.
     */
    public static int trace(Grid g, Motion m, int slots, int by, int index, long seed, GeneralPath[] paths, GeneralPath heavy) {
        if (g.count == 0) {
            return 0;
        }
        float k = 1 + m.swell * 0.4f;
        Pieces[] bufs = new Pieces[paths.length];
        for (int i = 0; i < bufs.length; i++) {
            bufs[i] = new Pieces();
        }
        Pieces hv = new Pieces();
        float[] v = new float[g.base.length];
        for (int i = 0; i < v.length; i++) {
            v[i] = g.base[i] * k - m.phase;
        }
        // follow and ridge: only the levels whose whole line fits (a line just born by the stroke, or about to
        // leave the region, is thinner than a cell or cut by the edge, and would trace as dashes)
        float lo = -Float.MAX_VALUE, hi = Float.MAX_VALUE;
        float rim = 1.5f * g.cell / Math.max(1, g.reach);
        if (g.kind == 2) {
            lo = 1.5f * g.cell / g.spacing * k - m.phase;
            hi = (g.reach - 1.5f * g.cell) / g.spacing * k - m.phase;
        } else if (g.kind == 3) {
            float top = g.loop ? 1 - (float) (Math.PI * Math.PI / 8) * rim * rim : 1 - (float) (Math.PI * Math.PI / 4) * rim * rim;
            hi = top * g.reach / g.spacing * k - m.phase;
        }
        int pieces = trace(g, v, slots, by, index, seed, bufs, heavy != null ? hv : null, 0, lo, hi, 0);
        if (m.top && pieces < MAX_PIECES) {
            float cos = (float) Math.cos(m.turn), sin = (float) Math.sin(m.turn);
            for (int i = 0; i < v.length; i++) {
                float t = top(g, i, m, cos, sin);
                v[i] = Float.isNaN(t) ? Float.NaN : t * k - m.phase;
            }
            pieces += trace(g, v, slots, by, 0, seed + 7, bufs, heavy != null ? hv : null, pieces, lo, hi, 1);
        }
        for (int i = 0; i < bufs.length; i++) {
            bufs[i].join(paths[i]);
        }
        if (heavy != null) {
            hv.join(heavy);
        }
        return pieces;
    }

    private static int trace(Grid g, float[] v, int slots, int by, int index, long seed, Pieces[] paths, Pieces heavy, int done,
            float lo, float hi, int pass) {
        int pieces = 0;
        float cell = g.cell;
        float[] px = new float[4], py = new float[4];
        long[] pk = new long[4];
        for (int c = 0; c < g.count && done + pieces < MAX_PIECES; c++) {
            int at = g.cells[c];
            float a = v[at], b = v[at + 1], d = v[at + g.w], e = v[at + g.w + 1];
            if (Float.isNaN(a) || Float.isNaN(b) || Float.isNaN(d) || Float.isNaN(e)) {
                continue;
            }
            float levLo = Math.min(Math.min(a, b), Math.min(d, e)), levHi = Math.max(Math.max(a, b), Math.max(d, e));
            int k0 = (int) Math.ceil(Math.max(lo, levLo) - 0.5f), k1 = (int) Math.floor(Math.min(hi, levHi) - 0.5f);
            if (k1 < k0) {
                continue;
            }
            int xi = at % g.w, yi = at / g.w;
            float x0 = g.x0 + xi * cell, y0 = g.y0 + yi * cell;
            for (int lv = k0; lv <= k1; lv++) {
                float L = lv + 0.5f;
                // each crossing's key: the grid edge it is on (shared by the two cells there) and the line
                long tag = (long) pass << 12 | (lv & 0xFFF);
                // corners a (top left) b (top right) e (bottom right) d (bottom left): where each edge crosses L
                int q = 0;
                if ((a < L) != (b < L)) {
                    pk[q] = (long) at * 2 << 13 | tag;
                    px[q] = x0 + cell * (L - a) / (b - a);
                    py[q++] = y0;
                }
                if ((b < L) != (e < L)) {
                    pk[q] = ((long) (at + 1) * 2 + 1) << 13 | tag;
                    px[q] = x0 + cell;
                    py[q++] = y0 + cell * (L - b) / (e - b);
                }
                if ((d < L) != (e < L)) {
                    pk[q] = (long) (at + g.w) * 2 << 13 | tag;
                    px[q] = x0 + cell * (L - d) / (e - d);
                    py[q++] = y0 + cell;
                }
                if ((a < L) != (d < L)) {
                    pk[q] = ((long) at * 2 + 1) << 13 | tag;
                    px[q] = x0;
                    py[q++] = y0 + cell * (L - a) / (d - a);
                }
                if (q < 2) {
                    continue;
                }
                Pieces into;
                if (index > 0 && Math.floorMod(lv, index) == 0 && heavy != null) {
                    into = heavy;
                } else {
                    int s = 0;
                    if (slots > 1) {
                        s = by == BY_ALONG ? (int) (g.along[at] * slots)
                                : by == BY_DEPTH ? (int) (g.depth[at] * slots)
                                : by == BY_RANDOM ? (int) (hash01(lv, seed) * slots)
                                : Math.floorMod(lv, slots);
                        s = Math.max(0, Math.min(slots - 1, s));
                    }
                    into = paths[s];
                }
                if (q == 4) {
                    // a saddle: the middle decides which corners join
                    float mid = (a + b + d + e) / 4;
                    if ((mid < L) == (a < L)) {
                        into.add(px[0], py[0], px[1], py[1], pk[0], pk[1]);
                        into.add(px[2], py[2], px[3], py[3], pk[2], pk[3]);
                    } else {
                        into.add(px[0], py[0], px[3], py[3], pk[0], pk[3]);
                        into.add(px[1], py[1], px[2], py[2], pk[1], pk[2]);
                    }
                    pieces += 2;
                } else {
                    into.add(px[0], py[0], px[1], py[1], pk[0], pk[1]);
                    pieces++;
                }
            }
        }
        return pieces;
    }

    /** line pieces, joined end to end into lines when they are drawn (fewer, smoother paths in the SVG) */
    static final class Pieces {

        float[] f = new float[64];
        /** each end's key: the grid edge it lies on, and which line (a piece meets the next one at the same key) */
        long[] keys = new long[32];
        int n;

        void add(float ax, float ay, float bx, float by, long ka, long kb) {
            if (n * 4 + 4 > f.length) {
                f = java.util.Arrays.copyOf(f, f.length * 2);
                keys = java.util.Arrays.copyOf(keys, keys.length * 2);
            }
            f[n * 4] = ax;
            f[n * 4 + 1] = ay;
            f[n * 4 + 2] = bx;
            f[n * 4 + 3] = by;
            keys[n * 2] = ka;
            keys[n * 2 + 1] = kb;
            n++;
        }

        /** the pieces as lines into p: each piece's ends meet at most one other piece's (one crossing of an edge, two cells) */
        void join(GeneralPath p) {
            if (n == 0) {
                return;
            }
            // the end each end meets (piece * 2 + which end; -1: none): the first two with the same key, found in a
            // table of ends, each looked for from its key's own place on
            int size = Integer.highestOneBit(Math.max(8, n * 2)) << 2, mask = size - 1;
            int[] table = new int[size], met = new int[n * 2];
            java.util.Arrays.fill(met, -1);
            for (int i = 0; i < n * 2; i++) {
                long k = keys[i], h = k * 0x9E3779B97F4A7C15L;
                int q = (int) (h >>> 40) & mask;
                while (table[q] != 0 && keys[table[q] - 1] != k) {
                    q = q + 1 & mask;
                }
                if (table[q] == 0) {
                    table[q] = i + 1;
                } else if (met[table[q] - 1] < 0) {
                    met[table[q] - 1] = i;
                    met[i] = table[q] - 1;
                } else {
                    met[i] = table[q] - 1;   // (a third: it joins on to the first)
                }
            }
            boolean[] used = new boolean[n];
            for (int i = 0; i < n; i++) {
                if (used[i]) {
                    continue;
                }
                // back to the start of its line (or round a closed one)
                int piece = i, end = 0, steps = 0;
                while (steps++ < n) {
                    int o = met[piece * 2 + end];
                    if (o < 0 || o / 2 == i || used[o / 2]) {
                        break;
                    }
                    piece = o / 2;
                    end = 1 - o % 2;
                }
                // forwards from there: enter at end, leave at the other
                p.moveTo(f[(piece * 2 + end) * 2], f[(piece * 2 + end) * 2 + 1]);
                while (true) {
                    used[piece] = true;
                    int out = piece * 2 + 1 - end;
                    p.lineTo(f[out * 2], f[out * 2 + 1]);
                    int o = met[out];
                    if (o < 0 || used[o / 2]) {
                        break;
                    }
                    piece = o / 2;
                    end = o % 2;
                }
            }
        }
    }

    /** smooth value noise 0..1 */
    static float noise(float x, float y, long seed) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y);
        float fx = x - ix, fy = y - iy;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        float a = hash01(ix * 73856093 ^ iy * 19349663, seed), b = hash01((ix + 1) * 73856093 ^ iy * 19349663, seed);
        float c = hash01(ix * 73856093 ^ (iy + 1) * 19349663, seed), d = hash01((ix + 1) * 73856093 ^ (iy + 1) * 19349663, seed);
        return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy;
    }

    static float hash01(long v, long seed) {
        long h = v * 0x9E3779B97F4A7C15L + seed * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return (h >>> 40) / (float) (1L << 24);
    }

    public static int indexOf(String[] a, String s) {
        for (int i = 0; i < a.length; i++) {
            if (a[i].equals(s)) {
                return i;
            }
        }
        return -1;
    }
}
