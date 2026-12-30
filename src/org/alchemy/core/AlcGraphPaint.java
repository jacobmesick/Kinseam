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
import java.util.Arrays;
import java.util.List;
import org.alchemy.core.AlcGraphParts.At;
import org.alchemy.core.AlcGraphParts.Ink;
import org.alchemy.core.AlcGraphParts.Marks;
import org.alchemy.core.AlcGraphParts.Path;

/** Kinseam: node brushes: tools you could hold, a flat nib and a spray can */
final class AlcGraphPaint {

    /** points a Spray throws at most, for each length of a long stroke */
    static final int MAX_DROPS = 2500;
    /** ...and paint that runs */
    static final int MAX_DRIPS = 200;

    private AlcGraphPaint() {
    }

    // ---------------------------------------------------------------- nib

    static final class Nib extends AlcGraphNodes.Op {

        /** a pen this far over leans for sure (radians) */
        private static final float SURE = 0.2f;
        /** where a right hand's pen leans, radians clockwise from straight up: Angle is Angle there */
        private static final double RIGHT_HAND = Math.PI * 3 / 4;

        /** the tip's angle at each point of a line, degrees anticlockwise from lying flat; it never jumps because a circle closes */
        float[] angles(Path a) {
            Ink k = run.ink;
            At p = new At();
            float[] v = new float[a.n];
            boolean with = set("held").index(run.mid) == 1 && k.lean != null;
            double off = Double.NaN;
            for (int i = 0; i < a.n && with && Double.isNaN(off); i++) {   // as it first leaned, from the start
                int j = a.ink[i];
                if (j < k.lean.length && !Float.isNaN(k.lean[j])) {
                    off = Math.IEEEremainder(k.lean[j] - RIGHT_HAND, 2 * Math.PI) * Math.max(0, Math.min(1, k.tilt[j] / SURE));
                }
            }
            for (int i = 0; i < a.n; i++) {
                a.at(i, p);
                int j = a.ink[i];
                float lean = with && j < k.lean.length ? k.lean[j] : Float.NaN;
                if (!Float.isNaN(lean)) {
                    float sure = Math.max(0, Math.min(1, k.tilt[j] / SURE));
                    off += Math.IEEEremainder(lean - RIGHT_HAND - off, 2 * Math.PI) * sure * sure * 0.4;   // eased: a sensor shakes
                }
                v[i] = set("angle").at(p) - (Double.isNaN(off) ? 0 : (float) Math.toDegrees(off));
            }
            return v;
        }

        @Override
        void make() {
            Path[] from = flowed();
            Tip[] tips = new Tip[from.length];
            boolean two = set("sides").index(run.mid) == 0;
            At p = new At();
            for (int l = 0; l < from.length; l++) {
                Path a = from[l];
                float[] w = new float[a.n], h = new float[a.n], d = angles(a);
                for (int i = 0; i < a.n; i++) {
                    a.at(i, p);
                    w[i] = Math.max(0.25f, set("width").at(p) / 2 * a.thin(i));
                    h[i] = Math.max(0.25f, w[i] * set("thickness").at(p) / 100);
                }
                tips[l] = new Tip(a, w, h, d, two, 3 * run.ink.scale);
            }
            marks = new Swept(tips, 1);
        }
    }

    /** Lines as a round pen draws them, as thick at each point as a setting says */
    static Marks round(Path[] from, AlcGraphNodes.Val size, float reach) {
        Tip[] tips = new Tip[from.length];
        At p = new At();
        for (int l = 0; l < from.length; l++) {
            Path a = from[l];
            float[] w = new float[a.n];
            for (int i = 0; i < a.n; i++) {
                a.at(i, p);
                w[i] = Math.max(0.25f, size.at(p) / 2 * a.thin(i));
            }
            tips[l] = new Tip(a, w, w, new float[a.n], false, reach);
        }
        return new Swept(tips, 1);
    }

    /** One line and the tip that goes along it */
    private static final class Tip {

        final Path a;
        /** half the tip's width and thickness, and the way it lies */
        final float[] w, h, tx, ty;
        /** each step's: the furthest of the tip to the left of the way it goes, from the tip's middle, at its start and its end */
        final float[] sx, sy, ex, ey;
        /** which side of the paper each step shows */
        final byte[] side;

        Tip(Path a, float[] w, float[] h, float[] degrees, boolean two, float reach) {
            this.a = a;
            this.w = w;
            this.h = h;
            int n = a.n, m = Math.max(0, n - 1);
            tx = new float[n];
            ty = new float[n];
            for (int i = 0; i < n; i++) {
                double d = Math.toRadians(degrees[i]);
                tx[i] = (float) Math.cos(d);
                ty[i] = (float) -Math.sin(d);
            }
            sx = new float[m];
            sy = new float[m];
            ex = new float[m];
            ey = new float[m];
            side = new byte[m];
            int lo = 0, hi = 0;
            float nx = 0, ny = 1;
            for (int i = 0; i < m; i++) {
                // the way it goes, over a few px either side: one step on whole pixels says little
                while (lo < i && (a.u[i] - a.u[lo + 1]) * a.len >= reach) {
                    lo++;
                }
                hi = Math.max(hi, i + 1);
                while (hi < n - 1 && (a.u[hi] - a.u[i + 1]) * a.len < reach) {
                    hi++;
                }
                float dx = a.xs[hi] - a.xs[lo], dy = a.ys[hi] - a.ys[lo], d = (float) Math.hypot(dx, dy);
                if (d < 0.7f * (a.u[hi] - a.u[lo]) * a.len) {   // round a sharp corner: as this step goes
                    dx = a.xs[i + 1] - a.xs[i];
                    dy = a.ys[i + 1] - a.ys[i];
                    d = (float) Math.hypot(dx, dy);
                }
                if (d > 0) {
                    nx = -dy / d;
                    ny = dx / d;
                }
                float in = nx * (tx[i] + tx[i + 1]) + ny * (ty[i] + ty[i + 1]);
                side[i] = (byte) (two && in < 0 ? 1 : 0);
                far(i, nx, ny, sx, sy, i);
                far(i + 1, nx, ny, ex, ey, i);
            }
        }

        /** the place on the tip at point i that is furthest along (nx, ny) */
        private void far(int i, float nx, float ny, float[] x, float[] y, int to) {
            float t = (nx * tx[i] + ny * ty[i]) * w[i], b = (-nx * ty[i] + ny * tx[i]) * h[i], l = Math.max(1e-6f, (float) Math.hypot(t, b));
            t *= w[i] / l;
            b *= h[i] / l;
            x[to] = t * tx[i] - b * ty[i];
            y[to] = t * ty[i] + b * tx[i];
        }

        /** the tip itself, going round the same way as the band */
        int tip(int i, GeneralPath out) {
            float ax = tx[i] * w[i], ay = ty[i] * w[i], bx = -ty[i] * h[i], by = tx[i] * h[i], x = a.xs[i], y = a.ys[i], k = 0.5523f;
            out.moveTo(x + ax, y + ay);
            out.curveTo(x + ax - k * bx, y + ay - k * by, x + k * ax - bx, y + k * ay - by, x - bx, y - by);
            out.curveTo(x - k * ax - bx, y - k * ay - by, x - ax - k * bx, y - ay - k * by, x - ax, y - ay);
            out.curveTo(x - ax + k * bx, y - ay + k * by, x - k * ax + bx, y - k * ay + by, x + bx, y + by);
            out.curveTo(x + k * ax + bx, y + k * ay + by, x + ax + k * bx, y + ay + k * by, x + ax, y + ay);
            out.closePath();
            return 6;
        }

        /** does the edge jump at a point between two steps, more than so many px? */
        private boolean jumps(int i, float px) {
            return Math.abs(ex[i - 1] - sx[i]) + Math.abs(ey[i - 1] - sy[i]) > px;
        }

        /** the band from step f to before step t */
        int band(int f, int t, GeneralPath out) {
            int c = 0;
            for (int i = f; i < t; i++, c++) {
                if (i == f) {
                    out.moveTo(a.xs[i] + sx[i], a.ys[i] + sy[i]);
                } else if (jumps(i, 0.3f)) {
                    out.lineTo(a.xs[i] + sx[i], a.ys[i] + sy[i]);
                    c++;
                }
                out.lineTo(a.xs[i + 1] + ex[i], a.ys[i + 1] + ey[i]);
            }
            for (int i = t - 1; i >= f; i--, c++) {
                out.lineTo(a.xs[i + 1] - ex[i], a.ys[i + 1] - ey[i]);
                if (i == f || jumps(i, 0.3f)) {
                    out.lineTo(a.xs[i] - sx[i], a.ys[i] - sy[i]);
                    c++;
                }
            }
            out.closePath();
            for (int i = f; i <= t; i++) {   // round the corners, and at both ends
                if (i == 0 || i == a.n - 1 || jumps(i, 1)) {
                    c += tip(i, out);
                }
            }
            return c + 2;
        }
    }

    /** What the tips cover: a mark for each stretch that shows one side */
    private static final class Swept extends Marks {

        private final Tip[] tips;
        /** each stretch's line, first step and the step after its last */
        private int[] line = new int[8], from = new int[8], to = new int[8];
        private int n;

        Swept(Tip[] tips, int steps) {
            this.tips = tips;
            for (int l = 0; l < tips.length; l++) {
                int m = tips[l].side.length;
                if (tips[l].a.n > 0) {
                    add(l, 0);
                }
                for (int i = 1; i < m; i++) {
                    if (tips[l].side[i] != tips[l].side[i - 1] || (long) i * steps / m != (long) (i - 1) * steps / m) {
                        to[n - 1] = i;
                        add(l, i);
                    }
                }
                if (tips[l].a.n > 0) {
                    to[n - 1] = m;
                }
            }
        }

        private void add(int l, int f) {
            if (n == line.length) {
                line = Arrays.copyOf(line, n * 2);
                from = Arrays.copyOf(from, n * 2);
                to = Arrays.copyOf(to, n * 2);
            }
            line[n] = l;
            from[n++] = f;
        }

        @Override
        int count() {
            return n;
        }

        @Override
        void at(int i, At p) {
            Tip t = tips[line[i]];
            t.a.at((from[i] + to[i]) / 2, p);
            p.id = AlcGraphParts.mix(t.a.id, row(i));   // by chance: each side of a line has one colour
        }

        @Override
        int row(int i) {
            Tip t = tips[line[i]];
            return t.side.length == 0 ? 0 : t.side[from[i]];
        }

        @Override
        int draw(int i, GeneralPath out) {
            Tip t = tips[line[i]];
            if (t.side.length == 0) {
                return t.tip(0, out);
            }
            // stretches of one side overlap a little, so no hair shows between two colours
            boolean on = to[i] < t.side.length && t.side[to[i]] == t.side[from[i]];
            return t.band(from[i], to[i] + (on ? 1 : 0), out);
        }

        @Override
        Marks cut(int steps) {
            return new Swept(tips, steps);
        }
    }

    // ---------------------------------------------------------------- spray

    /** Points thrown round a line. Each has its own number, so drawing on or a new Density never moves one */
    static final class Spray extends AlcGraphNodes.Op {

        /** closer than this to where it stopped the pen is still there, px; any slow line takes this long to get that far, ms; it builds up for so long, ms */
        private static final float STILL = 6, SLOW = 150, FULL = 4000;
        /** a quick tap is this much line, px */
        private static final float PUFF = 30;
        private static final double GOLDEN = Math.PI * (3 - Math.sqrt(5));
        private static final int LOOSE = 0, SUNFLOWER = 1;

        private float held = -1;
        private AlcGraphNodes.Gather g;
        private final At p = new At();
        private float scale, keep, radius, soft, density, part;
        private int kind;
        private long wanted, seed, room;

        @Override
        void advance() {
            super.advance();
            Ink k = run.ink;
            if (k.down && k.n > 0 && k.held - held > 30 && set("builds").at(run.mid) > 0) {
                float r = k.held - k.ts[since()];
                if (r > SLOW && r < SLOW + FULL + 60) {   // the pen waits: more comes
                    own = stamp = run.change();
                    run.grew = true;
                }
            }
        }

        /** the first point of the place the pen is at now */
        private int since() {
            Ink k = run.ink;
            int a = k.n - 1;
            while (a > 0 && Math.hypot(k.xs[a - 1] - k.xs[k.n - 1], k.ys[a - 1] - k.ys[k.n - 1]) <= STILL) {
                a--;
            }
            return a;
        }

        @Override
        void make() {
            Path[] from = flowed();
            held = run.ink.held;
            scale = run.ink.scale;
            seed = seed(0);
            kind = set("pattern").index(run.mid);
            part = AlcGraphPlay.part(set("detail"), run.mid);
            float[] waits = waits();
            long max = MAX_DROPS * run.longest;
            keep = 1;
            for (int go = 0; go < 2 && (go == 0 || keep < 1); go++) {   // too many: again, with as many as there is room for
                g = new AlcGraphNodes.Gather();
                room = max;
                wanted = 0;
                for (Path a : from) {
                    if (a.n > 0) {
                        line(a, waits);
                    }
                }
                if (go == 0 && wanted > max) {
                    keep = 0.97f * max / wanted;
                    trimmed = (int) max;
                }
            }
            points = g.done();
        }

        /** how long the pen waited at each point of the ink, ms: at the first point of the place */
        private float[] waits() {
            Ink k = run.ink;
            float[] w = new float[k.n];
            for (int a = 0; a < k.n;) {
                int b = a + 1;
                while (b < k.n && Math.hypot(k.xs[b] - k.xs[a], k.ys[b] - k.ys[a]) <= STILL) {
                    b++;
                }
                w[a] = Math.max(0, Math.min(FULL, (b < k.n ? k.ts[b] : Math.max(k.held, k.ts[k.n - 1])) - k.ts[a] - SLOW));
                a = b;
            }
            return w;
        }

        private void line(Path a, float[] waits) {
            AlcGraphNodes.Val many = set("density");
            float most = many.s.max;
            // flowers are laid out by the sliders: a beat opens them, it doesn't push them along
            float base = Math.max(1, set("radius").base) * scale;
            int seeds = Math.max(1, Math.round(many.base * 2 * base / (100 * scale)));
            float step = kind == LOOSE ? 100 * scale / most : 2 * base;
            long id = AlcGraphParts.mix(a.id + salt, kind);
            int i = -1, k = 0;
            float d0 = 0, d1 = 0, r0 = 0, r1 = 0, s0 = 0, s1 = 0;
            for (double s = kind == LOOSE ? -PUFF * scale : 0; s <= a.len + 0.001; s += step, k++) {
                float f = a.len > 0 ? (float) Math.max(0, Math.min(1, s / a.len)) : 0;
                int was = i;
                i = Math.max(0, i);
                while (i < a.n - 2 && a.u[i + 1] <= f) {
                    i++;
                }
                int j = Math.min(i + 1, a.n - 1);
                if (i != was) {
                    a.at(i, p);
                    d0 = many.at(p);
                    r0 = set("radius").at(p) * a.thin(i);
                    s0 = set("soft").at(p) / 100;
                    a.at(j, p);
                    d1 = many.at(p);
                    r1 = set("radius").at(p) * a.thin(j);
                    s1 = set("soft").at(p) / 100;
                }
                float d = a.u[j] - a.u[i], t = a.len > 0 && d > 0 ? Math.max(0, Math.min(1, (f - a.u[i]) / d)) : 0;
                p.x = a.xs[i] + (a.xs[j] - a.xs[i]) * t;
                p.y = a.ys[i] + (a.ys[j] - a.ys[i]) * t;
                p.u = a.len > 0 ? f : 0.5f;
                p.ink = a.ink[t < 0.5f ? i : j];
                density = d0 + (d1 - d0) * t;
                radius = r0 + (r1 - r0) * t;
                soft = s0 + (s1 - s0) * t;
                long c = AlcGraphParts.mix(id, k);
                if (kind == LOOSE) {
                    if (AlcGraphParts.chance(seed, c) < density / most) {
                        loose(c);
                    }
                } else {
                    flower(c, 0, share(seeds, many.base), seeds);
                }
            }
            // where the pen waited
            for (int n = 0, last = -1; n < a.n; n++) {
                int at = a.ink[n];
                if (at == last || at >= waits.length || !(waits[at] > 0)) {
                    continue;
                }
                last = at;
                a.at(n, p);
                density = many.at(p);
                radius = set("radius").at(p) * a.thin(n);
                soft = set("soft").at(p) / 100;
                float sec = waits[at] / 1000, fast = set("builds").at(p) / 50;
                long c = AlcGraphParts.mix(id, -1 - at);
                if (kind == LOOSE) {
                    for (int q = 0; q < (int) (density * sec * fast); q++) {
                        loose(AlcGraphParts.mix(c, q));
                    }
                } else {   // a flower that opens for as long as you wait
                    flower(c, 0, Math.max(0, Math.round(share(seeds, many.base) * sec * fast)), seeds);
                }
            }
        }

        private int share(int seeds, float base) {
            return base > 0 ? Math.round(seeds * density / base) : 0;
        }

        /** a point anywhere round p */
        private void loose(long id) {
            wanted++;
            if (keep < 1 && AlcGraphParts.chance(seed + 3, id) >= keep || part < 1 && AlcGraphParts.chance(seed + 5, id) >= part) {
                return;
            }
            float c = AlcGraphParts.chance(seed + 2, id);
            put(id, 2 * Math.PI * AlcGraphParts.chance(seed + 1, id), radius * (float) Math.sqrt(c) * (1 - soft + soft * c));
        }

        /** so many seeds round p, from the middle out: all of them reach the edge */
        private void flower(long id, int from, int to, int all) {
            int ring = 0, first = 0, on = 1, rings = 0;
            for (int c = 1; c < all; c += 6 * rings) {
                rings++;
            }
            for (int i = from; i < to; i++) {
                float r;
                double way;
                if (kind == SUNFLOWER) {
                    r = (float) Math.sqrt((i + 0.5) / all);
                    way = i * GOLDEN;
                } else {
                    while (i >= first + on) {
                        first += on;
                        on = 6 * ++ring;
                    }
                    r = ring / (float) Math.max(1, rings);
                    way = 2 * Math.PI * (i - first) / on;
                }
                long c = AlcGraphParts.mix(id, i);
                if (soft > 0 && AlcGraphParts.chance(seed + 4, c) < soft * Math.min(1, r * r)) {
                    continue;
                }
                wanted++;
                if (AlcGraphPlay.keeps(i, part) && (keep >= 1 || AlcGraphParts.chance(seed + 3, c) < keep)) {
                    put(c, way, r * radius);
                }
            }
        }

        private void put(long id, double way, float r) {
            if (g.n >= room) {
                return;   // only counting from here on
            }
            float x = p.x, y = p.y, dx = AlcGraphPlay.cos(way), dy = AlcGraphPlay.sin(way);
            p.x = x + dx * r;
            p.y = y + dy * r;
            p.angle = (float) way;
            p.id = id;
            g.add(p, part < 1 ? 1 / (float) Math.sqrt(part) : 1);
            p.x = x;
            p.y = y;
        }
    }

    // ---------------------------------------------------------------- drips

    /** Paint that runs down where the pen was slow: each drip has its own number and its own time, so it needs to remember nothing */
    static final class Drips extends AlcGraphNodes.Op {

        /** the line is looked at in pieces of this many px; quicker than this over one is dry, ms; this much longer is as wet as it gets */
        private static final float CELL = 8, DRY = 50, WET = 4000;
        /** any wet line drips a little: this much for each piece, ms */
        private static final float STRAY = 14;
        /** paint enough for one drip at Amount 100, ms */
        private static final float ONE = 120;
        private static final int BENDS = 10;

        private float until, held = -1;
        private boolean busy;

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            live = true;
        }

        private float age() {
            return run.now - run.ink.born;
        }

        @Override
        void advance() {
            super.advance();
            Ink k = run.ink;
            boolean waits = k.down && k.n > 0 && k.held - held > 30 && k.held - k.ts[k.n - 1] > DRY && k.held - k.ts[k.n - 1] < WET + 100;
            if (waits || busy) {   // once more after the last has run down
                own = stamp = run.change();
                run.grew = true;
            }
        }

        @Override
        void make() {
            Path[] from = pathsIn();
            held = run.ink.held;
            until = 0;
            List<Path> out = new ArrayList<Path>();
            AlcGraphNodes.Gather tips = new AlcGraphNodes.Gather();
            int max = (int) (MAX_DRIPS * run.longest);
            float[][] wet = new float[from.length][], at = new float[from.length][];
            float all = 0;
            for (int l = 0; l < from.length; l++) {
                if (from[l].n > 0) {
                    wet[l] = new float[1 + (int) (from[l].len / (CELL * run.ink.scale))];
                    at[l] = new float[wet[l].length];
                    all += soak(from[l], wet[l], at[l]);
                }
            }
            float keep = Math.min(1, 0.85f * max / Math.max(1, all));
            trimmed = keep < 1 ? max : 0;
            for (int l = 0; l < from.length; l++) {
                if (from[l].n > 0) {
                    run(from[l], wet[l], at[l], keep, max, out, tips);
                }
            }
            paths = out.toArray(new Path[0]);
            points = tips.done();
            busy = age() < until;
        }

        /** how much paint each piece of a line got, ms, and when the pen was there; how many drips that makes */
        private float soak(Path a, float[] wet, float[] at) {
            Ink k = run.ink;
            float cell = CELL * run.ink.scale;
            Arrays.fill(at, -1);
            for (int i = 0; i < a.n; i++) {
                float t = k.ts[a.ink[i]], s1 = a.u[i] * a.len, s0 = i == 0 ? s1 : a.u[i - 1] * a.len;
                float ms = i == 0 ? 0 : Math.abs(t - k.ts[a.ink[i - 1]]);
                if (a.ink[i] == k.n - 1 && (i == a.n - 1 || a.ink[i + 1] != k.n - 1)) {
                    wet[Math.min(wet.length - 1, (int) (s1 / cell))] += Math.max(0, k.held - t);   // it stays on the last
                }
                int c0 = Math.min(wet.length - 1, (int) (s0 / cell)), c1 = Math.min(wet.length - 1, (int) (s1 / cell));
                for (int c = c0; c <= c1; c++) {
                    float part = c0 == c1 ? 1 : (Math.min(s1, (c + 1) * cell) - Math.max(s0, c * cell)) / (s1 - s0);
                    wet[c] += ms * Math.max(0, part);
                    at[c] = at[c] < 0 ? i == 0 ? t : Math.min(t, k.ts[a.ink[i - 1]]) : at[c];
                }
            }
            float all = 0;
            for (int c = 0; c < wet.length; c++) {
                wet[c] = STRAY + Math.max(0, Math.min(WET, wet[c] - DRY));
                all += wet[c] / ONE * set("amount").base / 100;
            }
            return all;
        }

        private void run(Path a, float[] wet, float[] at, float keep, int max, List<Path> out, AlcGraphNodes.Gather tips) {
            At p = new At();
            long seed = seed(0);
            float cell = CELL * run.ink.scale, age = age();
            int i = 0;
            for (int c = 0; c < wet.length; c++) {
                if (!(wet[c] > 0)) {
                    continue;
                }
                long id = AlcGraphParts.mix(a.id + salt, c);
                while (i < a.n - 1 && a.u[i + 1] * a.len <= c * cell) {
                    i++;
                }
                a.at(i, p);
                float many = wet[c] / ONE * set("amount").at(p) / 100 * keep, luck = AlcGraphParts.chance(seed, id);
                for (int q = 0; q + luck < many; q++) {
                    if (out.size() >= max) {
                        return;
                    }
                    long one = AlcGraphParts.mix(id, q);
                    // somewhere in this piece; as far along as the line goes
                    float s = Math.min(a.len, (c + AlcGraphParts.chance(seed + 1, one)) * cell);
                    int j = i;
                    while (j < a.n - 2 && a.u[j + 1] * a.len <= s) {
                        j++;
                    }
                    int e = Math.min(j + 1, a.n - 1);
                    float d = (a.u[e] - a.u[j]) * a.len, f = d > 0 ? Math.max(0, Math.min(1, (s - a.u[j] * a.len) / d)) : 0;
                    float x = a.xs[j] + (a.xs[e] - a.xs[j]) * f, y = a.ys[j] + (a.ys[e] - a.ys[j]) * f;
                    a.at(j, p);
                    float secs = set("runs").at(p) * 1000;
                    // it starts once there was paint enough for it
                    float start = at[c] + (wet[c] > STRAY ? DRY : 0) + (q + luck) * ONE / Math.max(0.01f, keep * set("amount").at(p) / 100), end = start + secs;
                    until = Math.max(until, end);
                    float gone = secs > 0 ? Math.max(0, Math.min(1, (age - start) / secs)) : 1;
                    gone = 1 - (1 - gone) * (1 - gone);   // quick at first, then it dries
                    float far = AlcGraphParts.chance(seed + 2, one), len = set("length").at(p) * (0.3f + 0.7f * far) * gone;
                    if (!(len > 0.5f)) {
                        continue;
                    }
                    float[] xs = new float[BENDS], ys = new float[BENDS], thin = new float[BENDS];
                    int[] ink = new int[BENDS];
                    for (int b = 0; b < BENDS; b++) {
                        float g = b / (BENDS - 1f);
                        xs[b] = x;
                        ys[b] = y + len * g;
                        thin[b] = a.thin(j) * (0.55f + 0.45f * (1 - g) * (1 - g) + 0.25f * g * g * g);   // wide where it leaves the line, a little fuller at its end
                        ink[b] = a.ink[j];
                    }
                    out.add(new Path(BENDS, xs, ys, thin, ink, one));
                    p.x = x;
                    p.y = y + len;
                    p.angle = (float) (Math.PI / 2);
                    p.id = one;
                    tips.add(p, a.thin(j) * (0.6f + 0.4f * far));
                }
            }
        }
    }
}
