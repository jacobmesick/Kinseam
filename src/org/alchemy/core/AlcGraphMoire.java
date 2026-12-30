/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.geom.GeneralPath;
import java.util.ArrayList;
import java.util.List;
import org.alchemy.core.AlcGraphParts.At;
import org.alchemy.core.AlcGraphParts.Marks;
import org.alchemy.core.AlcGraphParts.Path;

/**
 * Kinseam: what the Moire brush is made of, as a node: two sets of fine lines in a band along the path. One stays, the other turns
 * and shakes with the music, and where they cross, wide waves run through them.
 */
final class AlcGraphMoire extends AlcGraphLife.Living {

    static final String[] PATTERNS = {"lines", "rings", "follow"};
    private static final int RINGS = 1, FOLLOW = 2;
    private static final float FAR = 1e6f, SAMPLE = 3;
    private static final int MOST = 200000;

    /** The band along one line: how far each point of a grid is from it */
    private static final class Band {

        Path a;
        int w, h;
        float x0, y0, cell, radius, cx, cy, dx = 1, dy;
        float[] far;

        Band(Path a, float radius, float gap, float width, float height) {
            this.a = a;
            this.radius = radius;
            float minX = Float.MAX_VALUE, minY = minX, maxX = -minX, maxY = -minX;
            for (int i = 0; i < a.n; i++) {
                minX = Math.min(minX, a.xs[i]);
                minY = Math.min(minY, a.ys[i]);
                maxX = Math.max(maxX, a.xs[i]);
                maxY = Math.max(maxY, a.ys[i]);
                cx += a.xs[i] / a.n;
                cy += a.ys[i] / a.n;
            }
            minX = Math.max(-20, minX - radius - 20);
            minY = Math.max(-20, minY - radius - 20);
            maxX = Math.min(width + 20, maxX + radius + 20);
            maxY = Math.min(height + 20, maxY + radius + 20);
            cell = Math.max(4, Math.min(10, gap * 1.3f));
            while (((maxX - minX) / cell + 2) * ((maxY - minY) / cell + 2) > MOST) {
                cell *= 1.2f;
            }
            x0 = minX;
            y0 = minY;
            w = Math.max(2, (int) Math.ceil((maxX - x0) / cell) + 1);
            h = Math.max(2, (int) Math.ceil((maxY - y0) / cell) + 1);
            far = new float[w * h];
            java.util.Arrays.fill(far, FAR);
            float ex = a.xs[a.n - 1] - a.xs[0], ey = a.ys[a.n - 1] - a.ys[0], l = (float) Math.hypot(ex, ey);
            if (l > 10) {
                dx = ex / l;
                dy = ey / l;
            }
            AlcGraphSmoke.Spot q = new AlcGraphSmoke.Spot();
            Path[] one = {a};
            int n = Math.max(1, Math.round(a.len / SAMPLE));
            for (int i = 0; i <= n; i++) {
                q.find(one, a.len * i / n);
                stamp(q.x, q.y);
            }
        }

        private void stamp(float x, float y) {
            float r = radius + cell * 2;
            int i0 = Math.max(0, (int) Math.floor((x - r - x0) / cell)), i1 = Math.min(w - 1, (int) Math.ceil((x + r - x0) / cell));
            int j0 = Math.max(0, (int) Math.floor((y - r - y0) / cell)), j1 = Math.min(h - 1, (int) Math.ceil((y + r - y0) / cell));
            for (int j = j0; j <= j1; j++) {
                float ey = y0 + j * cell - y;
                for (int i = i0; i <= i1; i++) {
                    float ex = x0 + i * cell - x, d = ex * ex + ey * ey;
                    if (d < r * r && d < far[j * w + i] * far[j * w + i]) {
                        far[j * w + i] = (float) Math.sqrt(d);
                    }
                }
            }
        }

        float at(float x, float y) {
            float fx = (x - x0) / cell, fy = (y - y0) / cell, top = radius * 1.5f;
            int i = (int) Math.floor(fx), j = (int) Math.floor(fy);
            if (i < 0 || j < 0 || i >= w - 1 || j >= h - 1) {
                return top;
            }
            fx -= i;
            fy -= j;
            int k = j * w + i;
            float p = Math.min(far[k], top), q = Math.min(far[k + 1], top), r = Math.min(far[k + w], top), s = Math.min(far[k + w + 1], top);
            return (p + (q - p) * fx) * (1 - fy) + (r + (s - r) * fx) * fy;
        }
    }

    private List<Band> bands = new ArrayList<Band>();
    private float turn, snap, bassEnv, busy, time;
    private boolean drew;
    private long still;
    private Marks top;

    @Override
    boolean lives() {
        return on("drift", "bass", "kick", "shimmer");
    }

    @Override
    Marks marks(String out) {
        return "top".equals(out) ? top : marks;
    }

    @Override
    long stamp(String out) {
        if (drew) {
            still = stamp;
            drew = false;
        }
        return "top".equals(out) ? stamp : still;
    }

    @Override
    boolean step(float dt) {
        drew |= stamp > own;
        time += dt;
        bassEnv = Math.max(bass, bassEnv * (float) Math.exp(-dt * 5));
        busy = Math.max(Math.min(1, run.music.now("Change")), busy * (float) Math.exp(-dt * 4));
        turn += dt * share("drift") * 0.035f;
        snap = (kick ? share("kick") * 0.035f : snap) * (float) Math.exp(-dt * 6);
        return true;
    }

    @Override
    void make() {
        int kind = set("pattern").index(run.mid);
        float radius = Math.max(4, now("size") / 2), gap = Math.max(2, now("spacing")), half = Math.max(0.35f, gap * now("weight") / 200);
        boolean settled = settled(radius, gap, half, kind);
        if (fresh() || !settled || marks == null) {
            bands = new ArrayList<Band>();
            for (Path a : from()) {
                if (a.n > 0) {
                    bands.add(new Band(a, radius, gap, run.ink.cx * 2, run.ink.cy * 2));
                }
            }
            marks = new Set(kind, gap, half, false);
        }
        top = new Set(kind, gap, half, true);
        cost = 1;
        for (Band b : bands) {
            cost += (int) (b.w * b.h * b.cell / gap / 8);
        }
    }

    /** One set of lines, clipped to the bands. A mark is all of them in one band */
    private final class Set extends Marks {

        private final List<Band> of = bands;
        private final int kind;
        private final float gap, half;
        private final boolean moves;

        Set(int kind, float gap, float half, boolean moves) {
            this.kind = kind;
            this.gap = gap;
            this.half = half;
            this.moves = moves;
        }

        @Override
        int count() {
            return of.size();
        }

        @Override
        void at(int i, At p) {
            of.get(i).a.middle(p);
            p.k = p.m = i;
        }

        @Override
        int draw(int i, GeneralPath out) {
            Band b = of.get(i);
            float seed = AlcGraphParts.chance(seed(b.a.id), 1), rest = share("angle"), push = share("bass") * bassEnv, big = moves ? 1 + snap : 1;
            float jit = moves ? share("shimmer") * 2.5f * busy : 0, tx = jit * (float) Math.sin(time * 23 + seed * 9), ty = jit * (float) Math.cos(time * 19 + seed * 5);
            if (kind == RINGS) {
                float off = moves ? gap * (0.6f + rest * 5 + push * 4) : 0;
                double a = turn * 25 + seed * 6.28;
                return rings(b, out, b.cx + off * (float) Math.cos(a) + tx, b.cy + off * (float) Math.sin(a) + ty, gap * big);
            }
            if (kind == FOLLOW) {
                float wide = moves ? big * (1.06f + rest * 0.2f + push * 0.1f + (float) Math.sin(turn * 12) * 0.04f) : 1;
                return follow(b, out, tx, ty, moves ? turn * 40 % gap : 0, 1 / (gap * wide));
            }
            double phi = moves ? rest * 0.105 + turn + push * 0.06 + Math.sin(time * 0.37 + seed * 6.28) * 0.004 : 0;
            float c = (float) Math.cos(phi), s = (float) Math.sin(phi);
            return lines(b, out, b.cx + tx, b.cy + ty, b.dx * c - b.dy * s, b.dx * s + b.dy * c, gap * big);
        }

        /** straight lines through the band, each cut where it leaves it */
        private int lines(Band b, GeneralPath out, float cx, float cy, float dx, float dy, float gap) {
            float lo = Float.MAX_VALUE, hi = -lo, from = lo, to = hi;
            for (int k = 0; k < 4; k++) {   // how far the grid's corners are, along and across
                float x = b.x0 + (k & 1) * (b.w - 1) * b.cell - cx, y = b.y0 + (k >> 1) * (b.h - 1) * b.cell - cy, v = x * -dy + y * dx, u = x * dx + y * dy;
                lo = Math.min(lo, v);
                hi = Math.max(hi, v);
                from = Math.min(from, u);
                to = Math.max(to, u);
            }
            int made = 0;
            float nx = -dy * half, ny = dx * half;
            for (int q = (int) Math.ceil(lo / gap - 0.5f); (q + 0.5f) * gap < hi; q++) {
                float v = (q + 0.5f) * gap, ox = cx - dy * v, oy = cy + dx * v, was = b.radius, in = Float.NaN;
                for (float u = from; u < to + b.cell * 2; u += b.cell) {
                    float d = b.at(ox + dx * u, oy + dy * u) - b.radius;
                    if (d <= 0 && Float.isNaN(in)) {
                        in = was > 0 ? u + b.cell * d / Math.max(1e-6f, was - d) : u;
                    } else if (d > 0 && !Float.isNaN(in)) {
                        float end = u - b.cell * d / Math.max(1e-6f, d - was);
                        out.moveTo(ox + dx * in + nx, oy + dy * in + ny);
                        out.lineTo(ox + dx * end + nx, oy + dy * end + ny);
                        out.lineTo(ox + dx * end - nx, oy + dy * end - ny);
                        out.lineTo(ox + dx * in - nx, oy + dy * in - ny);
                        out.closePath();
                        made += 4;
                        in = Float.NaN;
                    }
                    was = d;
                }
            }
            return made;
        }

        private int rings(Band b, GeneralPath out, float cx, float cy, float gap) {
            float most = 0;
            for (int k = 0; k < 4; k++) {
                most = Math.max(most, (float) Math.hypot(b.x0 + (k & 1) * (b.w - 1) * b.cell - cx, b.y0 + (k >> 1) * (b.h - 1) * b.cell - cy));
            }
            int made = 0;
            for (int q = 0; (q + 0.5f) * gap < most; q++) {
                float r = (q + 0.5f) * gap;
                int n = Math.max(12, (int) Math.ceil(Math.PI * 2 * r / Math.max(b.cell, Math.sqrt(r) * 1.4f)));
                double step = Math.PI * 2 / n;
                int first = 0;
                while (first < n && b.at(cx + r * (float) Math.cos(first * step), cy + r * (float) Math.sin(first * step)) <= b.radius) {
                    first++;   // (start where it is outside, so that no piece is cut in two)
                }
                if (first == n) {
                    made += arc(out, cx, cy, r, 0, Math.PI * 2, n);
                    continue;
                }
                float was = 1;
                double in = Double.NaN;
                for (int k = first; k <= first + n; k++) {
                    double a = k * step;
                    float d = b.at(cx + r * (float) Math.cos(a), cy + r * (float) Math.sin(a)) - b.radius;
                    if (d <= 0 && Double.isNaN(in)) {
                        in = a + step * d / Math.max(1e-6f, was - d);
                    } else if (d > 0 && !Double.isNaN(in)) {
                        double end = a - step * d / Math.max(1e-6f, d - was);
                        made += arc(out, cx, cy, r, in, end, Math.max(1, (int) Math.ceil((end - in) / step)));
                        in = Double.NaN;
                    }
                    was = d;
                }
            }
            return made;
        }

        private int arc(GeneralPath out, float cx, float cy, float r, double from, double to, int n) {
            for (int k = 0; k <= 2 * n + 1; k++) {
                double a = from + (to - from) * (k <= n ? k : 2 * n + 1 - k) / n;
                float p = k <= n ? r + half : Math.max(0, r - half), x = cx + p * (float) Math.cos(a), y = cy + p * (float) Math.sin(a);
                if (k == 0) {
                    out.moveTo(x, y);
                } else {
                    out.lineTo(x, y);
                }
            }
            out.closePath();
            return 2 * n + 2;
        }

        /** lines that trace the stroke: where the distance to it is so many gaps and a half */
        private int follow(Band b, GeneralPath out, float tx, float ty, float shift, float inv) {
            float least = Math.max(0.5f, b.cell * 1.3f * inv);
            int made = 0;
            float[] g = new float[b.w * b.h];
            for (int j = 0; j < b.h; j++) {
                for (int i = 0; i < b.w; i++) {
                    int k = j * b.w + i;
                    g[k] = b.far[k] >= FAR ? FAR : (b.at(b.x0 + i * b.cell - tx, b.y0 + j * b.cell - ty) + shift) * inv;
                }
            }
            float[] e = new float[8];
            for (int j = 0; j < b.h - 1; j++) {
                for (int i = 0; i < b.w - 1; i++) {
                    int k = j * b.w + i;
                    if (!(b.far[k] <= b.radius || b.far[k + 1] <= b.radius || b.far[k + b.w] <= b.radius || b.far[k + b.w + 1] <= b.radius)) {
                        continue;
                    }
                    float p = g[k], q = g[k + 1], r = g[k + b.w + 1], s = g[k + b.w], x = b.x0 + i * b.cell, y = b.y0 + j * b.cell;
                    float lo = Math.min(Math.min(p, q), Math.min(r, s)), hi = Math.max(Math.max(p, q), Math.max(r, s));
                    if (hi >= FAR) {
                        continue;
                    }
                    for (int c = (int) Math.ceil(lo - 0.5f); c + 0.5f < hi; c++) {
                        float l = c + 0.5f;
                        if (l <= lo || l < least) {
                            continue;
                        }
                        int n = 0;   // where it crosses the sides of the square, in turn
                        n = cross(e, n, p, q, l, x, y, b.cell, 0);
                        n = cross(e, n, q, r, l, x + b.cell, y, 0, b.cell);
                        n = cross(e, n, r, s, l, x + b.cell, y + b.cell, -b.cell, 0);
                        n = cross(e, n, s, p, l, x, y + b.cell, 0, -b.cell);
                        for (int m = 0; m + 3 < n; m += 4) {
                            made += piece(b, out, e[m], e[m + 1], e[m + 2], e[m + 3]);
                        }
                    }
                }
            }
            return made;
        }

        private int cross(float[] e, int n, float p, float q, float l, float x, float y, float dx, float dy) {
            if (p > l == q > l) {
                return n;
            }
            float t = (l - p) / (q - p);
            e[n] = x + dx * t;
            e[n + 1] = y + dy * t;
            return n + 2;
        }

        private int piece(Band b, GeneralPath out, float x0, float y0, float x1, float y1) {
            float p = b.at(x0, y0) - b.radius, q = b.at(x1, y1) - b.radius;
            if (p > 0 && q > 0) {
                return 0;
            }
            if (p > 0 || q > 0) {
                float t = p / (p - q), mx = x0 + (x1 - x0) * t, my = y0 + (y1 - y0) * t;
                if (p > 0) {
                    x0 = mx;
                    y0 = my;
                } else {
                    x1 = mx;
                    y1 = my;
                }
            }
            float dx = x1 - x0, dy = y1 - y0, l = (float) Math.sqrt(dx * dx + dy * dy);
            if (l < 1e-4f) {
                return 0;
            }
            float ex = dx / l * half * 0.5f, ey = dy / l * half * 0.5f, nx = -dy / l * half, ny = dx / l * half;
            out.moveTo(x0 - ex + nx, y0 - ey + ny);
            out.lineTo(x1 + ex + nx, y1 + ey + ny);
            out.lineTo(x1 + ex - nx, y1 + ey - ny);
            out.lineTo(x0 - ex - nx, y0 - ey - ny);
            out.closePath();
            return 4;
        }
    }
}
