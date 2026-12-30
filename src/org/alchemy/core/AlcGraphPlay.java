/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;
import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.awt.geom.PathIterator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.alchemy.core.AlcGraphParts.At;
import org.alchemy.core.AlcGraphParts.Marks;
import org.alchemy.core.AlcGraphParts.Path;
import org.alchemy.core.AlcGraphParts.Points;

/** Kinseam: the Happy Accidents nodes: marks and lines that make something new of how you drew */
final class AlcGraphPlay {

    static final int MAX_THREADS = 1500;

    /** the steps on the beat, in beats */
    private static final double[] BEATS = {1 / 16.0, 1 / 8.0, 1 / 4.0, 1 / 2.0, 1, 2, 4, 8};

    /** the nearest step on the beat to a time, ms (the time itself: no tempo known, or no time at all) */
    static double onBeat(double ms, double bpm, double most) {
        double best = ms, off = Double.MAX_VALUE;
        for (double b : BEATS) {
            double d = bpm > 0 && ms > 0 && b <= most ? Math.abs(Math.log(b * 60000 / bpm / ms)) : Double.MAX_VALUE;
            if (d < off) {
                off = d;
                best = b * 60000 / bpm;
            }
        }
        return best;
    }

    private AlcGraphPlay() {
    }

    /** which way a ray points where its line heads a, radians. Mirrored: over the diagonal, x for y */
    static float way(String way, float a) {
        return "along".equals(way) ? a : "mirrored".equals(way) ? (float) Math.PI / 2 - a : a + (float) Math.PI / 2;
    }

    /** Places along lines, spacing px apart. More than max would fit: they open up evenly, so the end isn't left bare */
    static final class Steps {

        final Points points;
        /** which line each is on, and between which of its points (2.5: half way from 2 to 3) */
        int[] line = new int[64];
        float[] index = new float[64];
        private final AlcGraphNodes.Op op;
        private final AlcGraphNodes.Val spacing;
        private final int max;
        /** how many of them to keep (null: all) */
        private final AlcGraphNodes.Val detail;
        private AlcGraphNodes.Gather g;

        Steps(AlcGraphNodes.Op op, Path[] from, AlcGraphNodes.Val spacing, int max) {
            this(op, from, spacing, max, null);
        }

        Steps(AlcGraphNodes.Op op, Path[] from, AlcGraphNodes.Val spacing, int max, AlcGraphNodes.Val detail) {
            this.detail = detail;
            this.op = op;
            this.spacing = spacing;
            this.max = max;
            float open = 1;
            for (int go = 0;; go++) {
                g = new AlcGraphNodes.Gather();
                long all = 0;
                for (int l = 0; l < from.length; l++) {
                    all += walk(from[l], l, open);
                }
                if (all <= max || go == 4) {
                    break;
                }
                op.trimmed = max;
                open *= Math.max(1.001f, (float) all / max);
            }
            points = g.done();
            points.rows = true;
        }

        /** how much of the line either side says which way it goes there: one step of a pen on whole pixels says little */
        private static final float WAY = 8;

        /** a place s px along a line, looked for from point i on; the point before it */
        private static int place(Path a, float s, int i, float[] q) {
            float f = a.len > 0 ? Math.max(0, Math.min(1, s / a.len)) : 0;
            while (i < a.n - 2 && a.u[i + 1] <= f) {
                i++;
            }
            int j = Math.min(i + 1, a.n - 1);
            float d = a.u[j] - a.u[i], t = d > 0 ? Math.max(0, Math.min(1, (f - a.u[i]) / d)) : 0;
            q[0] = a.xs[i] + (a.xs[j] - a.xs[i]) * t;
            q[1] = a.ys[i] + (a.ys[j] - a.ys[i]) * t;
            return i;
        }

        /** one line's places; how many there are, kept or not */
        private int walk(Path a, int l, float open) {
            if (a.n < 1) {
                return 0;
            }
            At p = new At();
            float[] q0 = new float[2], q1 = new float[2];
            float way = WAY * op.run.ink.scale;
            int i = 0, k = 0, i0 = 0, i1 = 0, c = 0;
            for (float s = 0; s <= a.len + 0.001f; k++) {
                float f = a.len > 0 ? Math.min(1, s / a.len) : 0;
                while (i < a.n - 2 && a.u[i + 1] <= f) {
                    i++;
                }
                int j = Math.min(i + 1, a.n - 1);
                float d = a.u[j] - a.u[i], t = a.len > 0 && d > 0 ? Math.max(0, Math.min(1, (f - a.u[i]) / d)) : 0;
                p.x = a.xs[i] + (a.xs[j] - a.xs[i]) * t;
                p.y = a.ys[i] + (a.ys[j] - a.ys[i]) * t;
                i0 = place(a, s - way, i0, q0);
                i1 = place(a, s + way, i1, q1);
                boolean turns = q1[0] != q0[0] || q1[1] != q0[1];
                p.angle = (float) (turns ? Math.atan2(q1[1] - q0[1], q1[0] - q0[0]) : Math.atan2(a.ys[j] - a.ys[i], a.xs[j] - a.xs[i]));
                p.u = a.len > 0 ? f : 0.5f;
                p.ink = a.ink[t < 0.5f ? i : j];
                p.k = p.m = k;
                p.id = AlcGraphParts.mix(a.id + op.salt, k);
                boolean on = detail == null || keeps(k, part(detail, p));
                c += on ? 1 : 0;
                if (on && g.n < max) {
                    if (g.n == line.length) {
                        line = Arrays.copyOf(line, g.n * 2);
                        index = Arrays.copyOf(index, g.n * 2);
                    }
                    line[g.n] = l;
                    index[g.n] = i + t;
                    g.add(p, a.thin == null ? 1 : a.thin[i] + (a.thin[j] - a.thin[i]) * t);
                }
                s += Math.max(0.5f, spacing.at(p)) * open;
            }
            return c;
        }
    }

    // ---------------------------------------------------------------- rays

    /** Detail at a place, 0..1 */
    static float part(AlcGraphNodes.Val detail, At p) {
        return Math.max(0.05f, Math.min(1, detail.at(p) / 100) * detail.ease());
    }

    /** does number k of a row stay at this Detail? Halves first, then quarters: evenly, and none ever moves */
    static boolean keeps(int k, float part) {
        return part >= 1 || (Integer.reverse(k) >>> 1) / (float) (1 << 30) / 2 < part;
    }

    private static final int TURN = 4096;
    private static final float[] SIN = new float[TURN + 1];

    static {
        for (int i = 0; i <= TURN; i++) {
            SIN[i] = (float) Math.sin(2 * Math.PI * i / TURN);
        }
    }

    /** a quick sine, good to a millionth */
    static float sin(double a) {
        double t = a * (TURN / (2 * Math.PI)), f = Math.floor(t);
        int i = (int) ((long) f & TURN - 1);
        return SIN[i] + (SIN[i + 1] - SIN[i]) * (float) (t - f);
    }

    static float cos(double a) {
        return sin(a + Math.PI / 2);
    }

    /** A straight stroke at every step of a line */
    static final class Rays extends AlcGraphNodes.Op {

        @Override
        void make() {
            Points at = new Steps(this, flowed(), set("spacing"), (int) (AlcGraphRun.MAX_MARKS * run.longest), set("detail")).points;
            float[] dx = new float[at.n], dy = new float[at.n], half = new float[at.n];
            At p = new At();
            for (int i = 0; i < at.n; i++) {
                at.at(i, p);
                float a = way(set("way").choice(p), p.angle), l = set("length").at(p) / 2 * at.thin(i);
                dx[i] = (float) Math.cos(a) * l;
                dy[i] = (float) Math.sin(a) * l;
                half[i] = set("width").at(p) / 2 / part(set("detail"), p);
            }
            marks = new Bars(at, dx, dy, half);
        }

        @Override
        float half() {
            return Math.max(super.half(), follow() ? set("length").at(run.mid) / 2 : 0);
        }

        private boolean follow() {
            return set("follow").at(run.mid) > 0;
        }
    }

    /** Thin straight bars, each round its own place */
    static final class Bars extends Marks {

        private final Points at;
        /** half of each one's length, as a step, and half its width */
        private final float[] dx, dy, half;

        Bars(Points at, float[] dx, float[] dy, float[] half) {
            this.at = at;
            this.dx = dx;
            this.dy = dy;
            this.half = half;
        }

        @Override
        int count() {
            return at.n;
        }

        @Override
        void at(int i, At p) {
            at.at(i, p);
        }

        @Override
        int draw(int i, GeneralPath out) {
            float l = (float) Math.hypot(dx[i], dy[i]);
            if (l < 0.05f || half[i] <= 0) {
                return 0;   // nothing to see
            }
            float x = at.xs[i], y = at.ys[i], a = -dy[i] / l * half[i], b = dx[i] / l * half[i];
            out.moveTo(x - dx[i] + a, y - dy[i] + b);
            out.lineTo(x + dx[i] + a, y + dy[i] + b);
            out.lineTo(x + dx[i] - a, y + dy[i] - b);
            out.lineTo(x - dx[i] - a, y - dy[i] - b);
            out.closePath();
            return 5;
        }
    }

    // ---------------------------------------------------------------- overshoot

    /** Copies of a line flung on the way it was going, further where it was drawn faster */
    static final class Overshoot extends AlcGraphNodes.Many {

        /** how much of the line either side decides the way and the speed: fewer, and every shake of the hand is thrown too */
        private static final int EASE = 4;
        private static final float EASE_PX = 22;

        @Override
        void fill(Path[] from) {
            int want = Math.round(set("copies").at(run.mid));
            float part = part(set("detail"), run.mid);
            from = from.clone();   // (they are another node's, and others may use them)
            float[][] dxs = new float[from.length][], dys = new float[from.length][];
            long points = 0;
            for (int l = 0; l < from.length; l++) {
                if (from[l].n > 0 && want > 0) {
                    float[] dx = new float[from[l].n], dy = new float[from[l].n];
                    fling(from[l], dx, dy);
                    if (!bent) {
                        int[] at = fewer(from[l], dx, dy);
                        from[l] = pick(from[l], at);
                        dx = pick(dx, at);
                        dy = pick(dy, at);
                    }
                    dxs[l] = dx;
                    dys[l] = dy;
                }
                points += from[l].n;
            }
            if (points < 1) {
                return;
            }
            // every line gets as many: no line is left without
            int c = (int) Math.max(0, Math.min(want, Math.min(AlcGraphRun.MAX_PATHS / from.length, AlcGraphRun.MAX_POINTS * run.longest / points) - 1));
            for (int l = 0; l < from.length; l++) {
                Path a = from[l];
                if (!add(a)) {
                    return;
                }
                if (a.n < 1 || c < 1) {
                    continue;
                }
                float[] dx = dxs[l], dy = dys[l], thin = a.thin;
                if (part < 1) {   // fewer copies, each wider
                    thin = new float[a.n];
                    for (int i = 0; i < a.n; i++) {
                        thin[i] = a.thin(i) / part;
                    }
                }
                for (int k = 1; k <= c; k++) {
                    if (!keeps(c - k, part)) {
                        continue;
                    }
                    float f = k / (float) c;
                    float[] x = new float[a.n], y = new float[a.n];
                    for (int i = 0; i < a.n; i++) {
                        x[i] = a.xs[i] + dx[i] * f;
                        y[i] = a.ys[i] + dy[i] * f;
                    }
                    Path q = new Path(a.n, x, y, thin, a.ink, AlcGraphParts.mix(a.id + salt, k));
                    q.kept = a.kept;
                    q.whole = a.whole;
                    if (!add(q)) {
                        return;
                    }
                }
            }
            if (c < want) {
                trimmed = c + 1;
            }
        }

        /** no copy is further from what it was than this, and no two points further apart, px */
        private static final float OFF = 0.3f, APART = 12;
        private static final int AHEAD = 24;

        /**
         * The points worth keeping: a pen gives far more than a curve needs. The copies lie between the line and the
         * furthest one, so what is close enough for those two is for all of them.
         */
        private int[] fewer(Path a, float[] dx, float[] dy) {
            int[] at = new int[a.n];
            int c = 1;
            float off = OFF * run.ink.scale, apart = APART * run.ink.scale;
            for (int i = 0; i < a.n - 1;) {
                int j = i + 1;
                while (j + 1 < a.n && j + 1 - i <= AHEAD && straight(a, dx, dy, i, j + 1, 0, off, apart) && straight(a, dx, dy, i, j + 1, 1, off, apart)) {
                    j++;
                }
                at[c++] = i = j;
            }
            return Arrays.copyOf(at, Math.min(c, a.n));
        }

        /** is the line, flung out by f of the way, straight enough from point i to point j? */
        private static boolean straight(Path a, float[] dx, float[] dy, int i, int j, float f, float off, float apart) {
            float x = a.xs[i] + dx[i] * f, y = a.ys[i] + dy[i] * f, wx = a.xs[j] + dx[j] * f - x, wy = a.ys[j] + dy[j] * f - y, l = wx * wx + wy * wy;
            if (l > apart * apart) {
                return false;
            }
            for (int k = i + 1; k < j; k++) {
                float vx = a.xs[k] + dx[k] * f - x, vy = a.ys[k] + dy[k] * f - y, t = l > 0 ? Math.max(0, Math.min(1, (vx * wx + vy * wy) / l)) : 0;
                float ex = vx - wx * t, ey = vy - wy * t;
                if (ex * ex + ey * ey > off * off) {
                    return false;
                }
            }
            return true;
        }

        private static float[] pick(float[] v, int[] at) {
            float[] q = new float[at.length];
            for (int i = 0; i < q.length; i++) {
                q[i] = v[at[i]];
            }
            return q;
        }

        private static Path pick(Path a, int[] at) {
            if (at.length == a.n) {
                return a;
            }
            int[] ink = new int[at.length];
            for (int i = 0; i < ink.length; i++) {
                ink[i] = a.ink[at[i]];
            }
            Path q = new Path(at.length, pick(a.xs, at), pick(a.ys, at), a.thin == null ? null : pick(a.thin, at), ink, a.id);
            q.kept = at;
            q.whole = a.n;
            q.area = a.area;   // its holes
            return q;
        }

        /** how far each point of a line flies */
        private void fling(Path a, float[] dx, float[] dy) {
            int[] lo = new int[a.n], hi = new int[a.n];
            float ease = EASE_PX * run.ink.scale;
            for (int i = 0, l = 0, h = 0; i < a.n; i++) {
                while (l < i - EASE && (a.u[i] - a.u[l + 1]) * a.len >= ease) {
                    l++;
                }
                while (h < a.n - 1 && (h < i + EASE || (a.u[h] - a.u[i]) * a.len < ease)) {
                    h++;
                }
                lo[i] = l;
                hi[i] = h;
            }
            float[] sp = run.ink.sp;
            float[] x = new float[a.n], y = new float[a.n], v = new float[a.n];
            for (int i = 0; i < a.n; i++) {
                v[i] = sp == null ? 0 : sp[a.ink[i]];
            }
            v = eased(v, lo, hi);
            for (int i = 0; i < a.n; i++) {
                float along = Math.max(1e-3f, (a.u[hi[i]] - a.u[lo[i]]) * a.len);
                x[i] = (a.xs[hi[i]] - a.xs[lo[i]]) / along * v[i];   // (round a sharp corner it is shorter: no spikes)
                y[i] = (a.ys[hi[i]] - a.ys[lo[i]]) / along * v[i];
            }
            x = eased(x, lo, hi);
            y = eased(y, lo, hi);
            At p = new At();
            for (int i = 0; i < a.n; i++) {
                a.at(i, p);
                float t = set("throw").at(p);
                double side = Math.PI / 2 * set("sideways").at(p) / 100;
                float cos = (float) Math.cos(side) * t, sin = (float) Math.sin(side) * t;
                dx[i] = x[i] * cos - y[i] * sin;
                dy[i] = x[i] * sin + y[i] * cos;
            }
        }

        /** each value, the average of the ones from lo to hi */
        private static float[] eased(float[] v, int[] lo, int[] hi) {
            double[] sum = new double[v.length + 1];
            for (int i = 0; i < v.length; i++) {
                sum[i + 1] = sum[i] + v[i];
            }
            float[] e = new float[v.length];
            for (int i = 0; i < v.length; i++) {
                e[i] = (float) ((sum[hi[i] + 1] - sum[lo[i]]) / (hi[i] + 1 - lo[i]));
            }
            return e;
        }
    }

    // ---------------------------------------------------------------- weave

    /** Threads between places on lines */
    static final class Weave extends AlcGraphNodes.Op {

        /** the threads: where each starts (Points) and ends */
        private AlcGraphNodes.Gather start;
        private float[] tx, ty;

        @Override
        void make() {
            Path[] a = flowed(), b = in.get("b") == null ? AlcGraphParts.NO_PATHS : others(a, flowed("b"));
            String join = set("join").choice(run.mid);
            int max = (int) (MAX_THREADS * run.longest);
            start = new AlcGraphNodes.Gather();
            tx = new float[256];
            ty = new float[256];
            if (a.length == 0) {
                marks = null;
                return;
            }
            boolean self = b.length == 0, next = self && a.length > 1;
            if ("near".equals(join)) {
                near(a, b, max);
            } else {
                Path[] from = next ? Arrays.copyOf(a, a.length - 1) : a;
                boolean times = "times".equals(join);
                float[] q = new float[2];
                At p = new At();
                Steps at = new Steps(this, from, set("spacing"), max, set("detail"));
                for (int i = 0; i < at.points.n; i++) {
                    Path f = from[at.line[i]], to = next ? a[at.line[i] + 1] : self ? f : b[at.line[i] % b.length];
                    at.points.at(i, p);
                    if (times) {
                        float u = p.u * set("times").at(p);
                        on(to, (u - (float) Math.floor(u)) * (to.n - 1), true, q);
                    } else if (to != f) {   // copies of one line: point to point, however they were bent
                        float same = same(f, to, at.index[i]);
                        on(to, same >= 0 ? same : p.u * (to.n - 1), same < 0, q);
                    } else if (p.u <= 0.5f) {
                        on(to, (p.u + 0.5f) * (to.n - 1), true, q);   // alone: half the line further on
                    } else {
                        continue;
                    }
                    thread(p, at.points.thin(i), q[0], q[1]);
                }
            }
            finish();
        }

        /** are they one line, though Overshoot may have left out points of either? */
        private static boolean same(Path a, Path b) {
            if (a.kept == null && b.kept == null) {
                return a.n == b.n && Arrays.equals(a.xs, b.xs) && Arrays.equals(a.ys, b.ys);
            }
            if ((a.kept == null ? a.n : a.whole) != (b.kept == null ? b.n : b.whole)) {
                return false;
            }
            for (int i = 0; i < a.n; i++) {   // wherever both have the point (the ends, at least), it is in one place
                int o = a.kept == null ? i : a.kept[i], j = b.kept == null ? o : Arrays.binarySearch(b.kept, o);
                if (j >= 0 && (a.xs[i] != b.xs[j] || a.ys[i] != b.ys[j])) {
                    return false;
                }
            }
            return true;
        }

        /** where a place on one line is on another made from the same points (-1: they have nothing to do with each other) */
        private static float same(Path f, Path to, float i) {
            if ((f.kept == null ? f.n : f.whole) != (to.kept == null ? to.n : to.whole)) {
                return -1;
            }
            if (f.kept != null && f.n > 1) {
                int k = Math.max(0, Math.min(f.n - 2, (int) i));
                i = f.kept[k] + (f.kept[k + 1] - f.kept[k]) * (i - k);
            }
            if (to.kept == null || to.n < 2) {
                return i;
            }
            int k = Arrays.binarySearch(to.kept, (int) i);
            k = Math.max(0, Math.min(to.n - 2, k < 0 ? -k - 2 : k));
            return k + Math.min(1, (i - to.kept[k]) / (to.kept[k + 1] - to.kept[k]));
        }

        /** the lines in b that aren't in a already: Rows and Mirror copies hand on the line itself too */
        private static Path[] others(Path[] a, Path[] b) {
            List<Path> l = new ArrayList<Path>();
            for (Path q : b) {
                boolean there = false;
                for (int i = 0; i < a.length && !there; i++) {
                    there = same(a[i], q);
                }
                if (!there) {
                    l.add(q);
                }
            }
            return l.toArray(new Path[0]);
        }

        /** a place on a line: point f, or (byLength) that part of its length, f of n - 1 */
        private static void on(Path a, float f, boolean byLength, float[] q) {
            int i;
            float t;
            if (byLength) {
                float u = a.n < 2 ? 0 : f / (a.n - 1);
                int k = Arrays.binarySearch(a.u, 0, a.n, u);
                i = Math.max(0, Math.min(a.n - 2, k < 0 ? -k - 2 : k));
                float d = a.n < 2 ? 0 : a.u[i + 1] - a.u[i];
                t = d > 0 ? Math.max(0, Math.min(1, (u - a.u[i]) / d)) : 0;
            } else {
                i = Math.max(0, Math.min(a.n - 2, (int) f));
                t = f - i;
            }
            int j = Math.min(i + 1, a.n - 1);
            q[0] = a.xs[i] + (a.xs[j] - a.xs[i]) * t;
            q[1] = a.ys[i] + (a.ys[j] - a.ys[i]) * t;
        }

        private void thread(At p, float thin, float x, float y) {
            if (start.n == tx.length) {
                tx = Arrays.copyOf(tx, tx.length * 2);
                ty = Arrays.copyOf(ty, ty.length * 2);
            }
            tx[start.n] = x;
            ty[start.n] = y;
            start.add(p, thin);
        }

        /** places within reach of each other: fewer the further apart they are, and never the ones next door */
        private void near(Path[] a, Path[] b, int max) {
            AlcGraphNodes.Val reach = set("reach");
            Path[] all = Arrays.copyOf(a, a.length + b.length);
            System.arraycopy(b, 0, all, a.length, b.length);
            Steps at = new Steps(this, all, set("spacing"), PLACES * (int) run.longest);
            Points p = at.points;
            float[] far = new float[p.n];
            At q = new At();
            float most = 1;
            for (int i = 0; i < p.n; i++) {
                p.at(i, q);
                most = Math.max(most, far[i] = reach.at(q));
            }
            // a grid of squares as big as the longest thread: only neighbours are looked at
            java.util.HashMap<Long, int[]> grid = new java.util.HashMap<Long, int[]>();
            int[] next = new int[p.n];
            int[] one = new int[p.n], two = new int[p.n];
            float[] rank = new float[p.n];
            int c = 0;
            long seed = seed(0);
            for (int i = 0; i < p.n; i++) {
                int gx = (int) Math.floor(p.xs[i] / most), gy = (int) Math.floor(p.ys[i] / most);
                int tried = 0;
                for (int k = 0; k < 9; k++) {
                    int[] head = grid.get(cell(gx + k % 3 - 1, gy + k / 3 - 1));
                    for (int j = head == null ? -1 : head[0]; j >= 0 && tried < CROWD; j = next[j]) {
                        if (b.length > 0 && at.line[i] < a.length == at.line[j] < a.length || at.line[i] == at.line[j] && i - j < 2) {
                            continue;
                        }
                        float dx = p.xs[i] - p.xs[j], dy = p.ys[i] - p.ys[j], d = (float) Math.sqrt(dx * dx + dy * dy), r = Math.min(far[i], far[j]);
                        tried++;
                        if (d > r || d < 0.5f) {
                            continue;
                        }
                        float luck = AlcGraphParts.chance(seed, AlcGraphParts.mix(p.id[j], p.id[i]));
                        if (luck > 1.15f - d / r) {
                            continue;
                        }
                        if (c == one.length) {
                            one = Arrays.copyOf(one, c * 2);
                            two = Arrays.copyOf(two, c * 2);
                            rank = Arrays.copyOf(rank, c * 2);
                        }
                        one[c] = i;
                        two[c] = j;
                        rank[c++] = AlcGraphParts.chance(seed + 1, AlcGraphParts.mix(p.id[i], p.id[j]));
                    }
                }
                long key = cell(gx, gy);
                int[] head = grid.get(key);
                next[i] = head == null ? -1 : head[0];
                if (head == null) {
                    grid.put(key, new int[]{i});
                } else {
                    head[0] = i;
                }
            }
            float keep = Math.min(part(set("detail"), run.mid), c > max ? max / (float) c : 1);   // too many: by chance, so they thin out all over
            trimmed = c > max ? max : trimmed;
            for (int i = 0; i < c && start.n < max; i++) {
                if (keep == 1 || rank[i] < keep) {
                    p.at(one[i], q);
                    thread(q, Math.min(p.thin(one[i]), p.thin(two[i])), p.xs[two[i]], p.ys[two[i]]);
                }
            }
        }

        /** places looked at for near, and how many neighbours each */
        private static final int PLACES = 6000, CROWD = 70;

        private static long cell(int x, int y) {
            return (long) x << 32 | y & 0xffffffffL;
        }

        private void finish() {
            Points p = start.done();
            float[] half = new float[p.n], bow = new float[p.n];
            At q = new At();
            for (int i = 0; i < p.n; i++) {
                p.at(i, q);
                half[i] = set("width").at(q) / 2 * p.thin(i) / part(set("detail"), "near".equals(set("join").choice(run.mid)) ? run.mid : q);
                bow[i] = set("bow").at(q) / 100;
            }
            marks = new Threads(p, tx, ty, half, bow);
        }
    }

    /** Thin threads, straight or bent */
    static final class Threads extends Marks {

        private final Points from;
        private final float[] tx, ty, half, bow;

        Threads(Points from, float[] tx, float[] ty, float[] half, float[] bow) {
            this.from = from;
            this.tx = tx;
            this.ty = ty;
            this.half = half;
            this.bow = bow;
        }

        float[] ends(int i) {
            return new float[]{from.xs[i], from.ys[i], tx[i], ty[i]};
        }

        @Override
        int count() {
            return from.n;
        }

        @Override
        void at(int i, At p) {
            from.at(i, p);
        }

        @Override
        int draw(int i, GeneralPath out) {
            float x = from.xs[i], y = from.ys[i], dx = tx[i] - x, dy = ty[i] - y, l = (float) Math.hypot(dx, dy);
            if (l < 0.05f || half[i] <= 0) {
                return 0;
            }
            float a = -dy / l * half[i], b = dx / l * half[i];
            out.moveTo(x + a, y + b);
            if (bow[i] == 0) {
                out.lineTo(tx[i] + a, ty[i] + b);
                out.lineTo(tx[i] - a, ty[i] - b);
                out.lineTo(x - a, y - b);
            } else {
                float mx = x + dx / 2 - dy * bow[i], my = y + dy / 2 + dx * bow[i];
                out.quadTo(mx + a, my + b, tx[i] + a, ty[i] + b);
                out.lineTo(tx[i] - a, ty[i] - b);
                out.quadTo(mx - a, my - b, x - a, y - b);
            }
            out.closePath();
            return 5;
        }
    }

    // ---------------------------------------------------------------- feedback

    /** Shapes as they were at one moment, one after another: later changes to their settings can't reach them */
    private static final class Frozen {

        private byte[] kinds = new byte[64];
        private float[] xy = new float[256];
        private int k, c;
        /** where each shape starts in them */
        private int[] kindAt, xyAt;
        At[] at;
        float[] alpha;
        int n;

        /** its marks, each a shape */
        static Frozen marks(Marks m, List<AlcCopies.Set> copies) {
            Frozen f = new Frozen();
            f.room(m.count());
            for (int i = 0; i < f.n; i++) {
                GeneralPath g = new GeneralPath(GeneralPath.WIND_NON_ZERO);
                m.draw(i, g);
                At p = f.at[i] = new At();
                p.slot = -1;
                p.m = p.k = i;
                m.at(i, p);
                f.alpha[i] = m.alpha(i);
                f.add(i, g, copies);
            }
            return f.trim();
        }

        /** marks in colours of their own: a shape for each part of each set */
        static Frozen parts(Marks m, List<AlcCopies.Set> copies) {
            Frozen f = new Frozen();
            int parts = m.parts(), sets = m.sets();
            f.room(parts * sets);
            for (int s = 0; s < sets; s++) {
                for (int j = 0; j < parts; j++) {
                    GeneralPath g = new GeneralPath(GeneralPath.WIND_NON_ZERO);
                    for (int i = 0; i < m.count(); i++) {
                        if (m.set(i) == s) {
                            m.drawPart(i, j, g);
                        }
                    }
                    f.alpha[s * parts + j] = m.setAlpha(s);
                    f.add(s * parts + j, g, copies);
                }
            }
            return f.trim();
        }

        /** it is kept a while, with many others: no more room than it needs */
        private Frozen trim() {
            kinds = Arrays.copyOf(kinds, k);
            xy = Arrays.copyOf(xy, c);
            return this;
        }

        private void room(int n) {
            this.n = n;
            kindAt = new int[n + 1];
            xyAt = new int[n + 1];
            at = new At[n];
            alpha = new float[n];
        }

        private void add(int i, GeneralPath g, List<AlcCopies.Set> copies) {
            for (AlcCopies.Set s : copies) {
                g = AlcCopies.apply(g, s);
            }
            float[] q = new float[6];
            for (PathIterator it = g.getPathIterator(null); !it.isDone(); it.next()) {
                int t = it.currentSegment(q), many = numbers(t);
                if (k == kinds.length) {
                    kinds = Arrays.copyOf(kinds, k * 2);
                }
                if (c + many > xy.length) {
                    xy = Arrays.copyOf(xy, xy.length * 2);
                }
                kinds[k++] = (byte) t;
                System.arraycopy(q, 0, xy, c, many);
                c += many;
            }
            kindAt[i + 1] = k;
            xyAt[i + 1] = c;
        }

        private static int numbers(int kind) {
            return kind == PathIterator.SEG_CLOSE ? 0 : kind == PathIterator.SEG_CUBICTO ? 6 : kind == PathIterator.SEG_QUADTO ? 4 : 2;
        }

        int points() {
            return k;
        }

        boolean empty(int i) {
            return kindAt[i] == kindAt[i + 1];
        }

        /** add shape i to a shape, moved */
        int draw(int i, AffineTransform t, GeneralPath out) {
            float[] q = new float[6];
            for (int j = kindAt[i], x = xyAt[i]; j < kindAt[i + 1]; j++) {
                int many = numbers(kinds[j]);
                t.transform(xy, x, q, 0, many / 2);
                x += many;
                switch (kinds[j]) {
                    case PathIterator.SEG_MOVETO:
                        out.moveTo(q[0], q[1]);
                        break;
                    case PathIterator.SEG_LINETO:
                        out.lineTo(q[0], q[1]);
                        break;
                    case PathIterator.SEG_QUADTO:
                        out.quadTo(q[0], q[1], q[2], q[3]);
                        break;
                    case PathIterator.SEG_CUBICTO:
                        out.curveTo(q[0], q[1], q[2], q[3], q[4], q[5]);
                        break;
                    default:
                        out.closePath();
                }
            }
            return kindAt[i + 1] - kindAt[i];
        }
    }

    /** What came in, from one moment on */
    private static final class Moment {

        double from;
        Marks marks;
        List<AlcCopies.Set> copies;
        Frozen whole, cut;
    }

    /** What was drawn a moment ago, again and again: a loop inside one node, made of shapes */
    static final class Orbit extends AlcGraphNodes.Many {

        /** never further from the true curve than this, px */
        private static final float FINE = 0.35f;
        private float[] x, y;
        private int[] ink;
        private float[] thin;
        private int n;

        @Override
        void fill(Path[] from) {
            long max = AlcGraphRun.MAX_POINTS * run.longest;
            float open = 1;
            int last = 0;
            for (int go = 0;; go++) {   // too many: rounder steps, all the same way
                long all = 0;
                for (Path a : from) {
                    last = a.n < 1 ? 0 : ride(a, open, null);
                    all += last;
                }
                if (all <= max || go == 6) {
                    break;
                }
                trimmed = (int) max;
                open *= 1.05f * all / max;
            }
            for (Path a : from) {
                if (a.n > 0) {
                    n = from.length == 1 ? last : ride(a, open, null);
                    x = new float[n];
                    y = new float[n];
                    ink = new int[n];
                    thin = new float[n];
                    ride(a, open, x);
                    if (!add(new Path(n, x, y, thin, ink, AlcGraphParts.mix(a.id, salt)))) {
                        return;
                    }
                }
            }
        }

        /** along a line (to: null to only count the points it takes) */
        private int ride(Path a, float open, float[] to) {
            float[] q = new float[2];
            At p = new At();
            boolean tap = !(a.len > 0.5f);
            int i = -1, c = 0;
            float r0 = 0, r1 = 0, t0 = 1, t1 = 1, m0 = 0, m1 = 0;
            double way = Math.toRadians(set("start").at(run.mid)), end = way + 2 * Math.PI;
            int gear = Math.round(set("gear").at(run.mid));
            for (float s = 0;;) {
                int was = i;
                i = Steps.place(a, s, Math.max(0, i), q);
                int j = Math.min(i + 1, a.n - 1);
                if (i != was) {
                    a.at(i, p);
                    r0 = set("radius").at(p);
                    t0 = set("turn").at(p);
                    m0 = set("arm").at(p) / 100;
                    a.at(j, p);
                    r1 = set("radius").at(p);
                    t1 = set("turn").at(p);
                    m1 = set("arm").at(p) / 100;
                }
                float from = a.u[i] * a.len, d = a.u[j] * a.len - from, f = d > 0 ? Math.max(0, Math.min(1, (s - from) / d)) : 0;
                float r = r0 + (r1 - r0) * f, turn = Math.max(1, t0 + (t1 - t0) * f), m = m0 + (m1 - m0) * f;
                if (to != null) {
                    to[c] = q[0] + r * (cos(way) + m * cos(way * gear));
                    y[c] = q[1] + r * (sin(way) - m * sin(way * gear));
                    ink[c] = a.ink[f < 0.5f ? i : j];
                    thin[c] = a.thin(f < 0.5f ? i : j);
                }
                c++;
                if (tap ? way >= end : s >= a.len) {
                    return c;
                }
                // the straight piece to the next point may miss the bend by so much
                double step = open * Math.sqrt(8 * FINE / Math.max(0.01, r * (1 + m * gear * gear)));
                step = Math.min(step, 0.8 * Math.max(1, open));
                if (tap) {
                    way = Math.min(end, way + step);
                    continue;
                }
                float on = (float) (step * turn / (2 * Math.PI)), left = from + d - s;
                on = open == 1 && left > 0.01f ? Math.min(on, left) : on;   // the line's own corners too
                on = Math.min(Math.max(on, 0.01f), a.len - s);
                way += 2 * Math.PI * on / turn;
                float next = s + on;
                s = next > s && a.len - next > 0.001f ? next : a.len;
            }
        }
    }

    static final class Feedback extends AlcGraphNodes.Op {

        /** how many moments are kept for each step between echoes, and how many points in all of them */
        private static final int MOMENTS = 12, KEPT = 240000;
        /** the last one is now */
        private final List<Moment> moments = new ArrayList<Moment>();
        /** the moment each echo showed last (the first: now) */
        private Moment[] shown = new Moment[0];

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            live = true;
        }

        /** how much later each echo is, ms */
        double every() {
            double ms = set("every").at(run.mid) * 1000;
            return set("step").index(run.mid) == 0 ? ms : onBeat(ms, run.music.tempo(), 4);
        }

        @Override
        void advance() {
            super.advance();
            if (moments.size() < 2 && !young) {
                return;   // every echo shows the same
            }
            double every = every();
            for (int k = 1; k < shown.length; k++) {
                if (shown[k] != then(run.now - k * every)) {   // an echo has something else to show
                    own = stamp = run.change();
                    run.grew = true;
                    return;
                }
            }
            if (young && then(run.now - shown.length * every) != null) {   // one more has something to show
                own = stamp = run.change();
                run.grew = true;
            }
            forget(every);
        }

        /** some echoes have nothing to show yet */
        private boolean young;

        /** what there was at a time (null: nothing yet) */
        private Moment then(double t) {
            for (int i = moments.size() - 1; i >= 0; i--) {
                if (moments.get(i).from <= t) {
                    return moments.get(i);
                }
            }
            return null;
        }

        /** let go of what no echo will show again */
        private void forget(double every) {
            double last = run.now - every * (set("echoes").s.max + 1);
            while (moments.size() > 1 && moments.get(1).from <= last) {
                moments.remove(0);
            }
        }

        @Override
        void make() {
            AlcGraphNodes.Plug a = in.get("a");
            marks = null;
            if (a == null || a.op.marks(a.out) == null) {
                moments.clear();
                shown = new Moment[0];
                return;
            }
            double every = every();
            Moment now = remember(a, every);
            At mid = run.mid;
            int most = Math.round(set("echoes").at(mid)), each = Math.max(1, now.whole.points());
            float zoom = 1 + set("zoom").at(mid) / 100, keep = 1 - set("fade").at(mid) / 100;
            int fit = now.marks.parts() > 0 ? Math.max(1, AlcGraphRun.SLOTS / layers(now.whole)) : Integer.MAX_VALUE;
            double left = AlcGraphRun.MAX_POINTS * (double) run.longest - each;
            List<Moment> l = new ArrayList<Moment>();
            l.add(now);
            young = false;
            for (int k = 1; k <= most; k++) {
                double z = Math.pow(zoom, k);
                if (z < 0.02 || z > 30 || Math.pow(keep, k) < 0.012) {
                    break;   // nothing left to see
                }
                Moment m = then(run.now - k * every);
                if (m == null) {
                    young = true;
                    break;
                }
                left -= m.whole.points();
                if (left < 0 || l.size() >= fit) {
                    trimmed = l.size();
                    break;
                }
                l.add(m);
            }
            shown = l.toArray(new Moment[0]);
            marks = new Echoes(this, shown, moves(zoom), keep, set("hue").at(mid) / 360, 0);
        }

        /** the shapes one echo of a drawing takes */
        private static int layers(Frozen f) {
            int c = 0;
            for (int i = 0; i < f.n; i++) {
                c += f.empty(i) ? 0 : 1;
            }
            return Math.max(1, c);
        }

        /** keep what comes in now */
        private Moment remember(AlcGraphNodes.Plug a, double every) {
            Moment last = moments.isEmpty() ? null : moments.get(moments.size() - 1);
            if (last != null && stampIn == a.op.stamp) {
                return last;
            }
            stampIn = a.op.stamp;
            if (last != null) {
                last.marks = null;   // only the newest is drawn from its marks: don't keep what they were made from
            }
            Moment m = new Moment();
            m.marks = a.op.marks(a.out);
            m.copies = new ArrayList<AlcCopies.Set>();
            for (AlcGraphNodes.Plug p = a; p != null && p.op instanceof AlcGraphLife.Repeat; p = p.op.in.get("a")) {
                AlcCopies.Set c = ((AlcGraphLife.Repeat) p.op).copies();
                if (c != null) {
                    m.copies.add(0, c);
                }
            }
            m.whole = m.marks.parts() > 0 ? Frozen.parts(m.marks, m.copies) : Frozen.marks(m.marks, m.copies);
            // a stroke that is finished already (a picture, a brush just changed) has been there for ever
            m.from = last == null && !run.ink.down ? Double.NEGATIVE_INFINITY : run.now;
            double span = every * Math.max(1, set("echoes").at(run.mid));
            double gap = Math.max(every / MOMENTS, span * Math.max(1, m.whole.points()) / (KEPT * (double) run.longest));
            if (last != null && run.now - last.from < Math.min(gap, every)) {
                m.from = last.from;   // too soon after the last: in its place
                moments.set(moments.size() - 1, m);
            } else {
                moments.add(m);
            }
            return m;
        }

        private long stampIn = -1;

        /** where each echo goes */
        private AffineTransform[] moves(float zoom) {
            At p = run.mid;
            double x = run.ink.cx, y = run.ink.cy;
            if (set("middle").index(p) == 1) {
                float x0 = Float.MAX_VALUE, y0 = x0, x1 = -x0, y1 = -x0;
                for (int i = 0; i < run.ink.n; i++) {
                    x0 = Math.min(x0, run.ink.xs[i]);
                    x1 = Math.max(x1, run.ink.xs[i]);
                    y0 = Math.min(y0, run.ink.ys[i]);
                    y1 = Math.max(y1, run.ink.ys[i]);
                }
                x = (x0 + x1) / 2.0;
                y = (y0 + y1) / 2.0;
            }
            AffineTransform step = AffineTransform.getTranslateInstance(x + set("driftx").at(p), y + set("drifty").at(p));
            step.rotate(Math.toRadians(set("turn").at(p)));
            step.scale(zoom, zoom);
            step.translate(-x, -y);
            AffineTransform[] t = new AffineTransform[shown.length];
            t[0] = new AffineTransform();
            for (int k = 1; k < t.length; k++) {
                t[k] = new AffineTransform(t[k - 1]);
                t[k].preConcatenate(step);
            }
            return t;
        }
    }

    /** The marks and their echoes, the oldest first so the newest is on top */
    static final class Echoes extends Marks {

        private final Feedback op;
        private final Moment[] shown;
        private final AffineTransform[] to;
        private final float keep, hue;
        /** strengths it may use (0: any): a layer has only so many shapes */
        private final int levels;
        private final Frozen[] of;
        private final int[] start;
        private final Marks now;

        Echoes(Feedback op, Moment[] shown, AffineTransform[] to, float keep, float hue, int steps) {
            this.op = op;
            this.shown = shown;
            this.to = to;
            this.keep = keep;
            this.hue = hue;
            now = shown[0].marks;
            levels = steps > 0 && steps * shown.length > AlcGraphRun.SLOTS ? Math.max(3, (AlcGraphRun.SLOTS - 4) / steps) : 0;
            of = new Frozen[shown.length];
            start = new int[shown.length + 1];
            for (int e = 0; e < of.length; e++) {
                Moment m = shown[of.length - 1 - e];
                of[e] = steps > 0 && m.cut != null ? m.cut : m.whole;
                start[e + 1] = start[e] + of[e].n;
            }
        }

        @Override
        int count() {
            return start[of.length];
        }

        /** which echo mark i is in, counted as they are drawn */
        private int in(int i) {
            int e = Arrays.binarySearch(start, i);
            e = e < 0 ? -e - 2 : e;
            while (start[e + 1] <= i) {
                e++;   // (one with no marks)
            }
            return e;
        }

        /** ...and how many steps ago that was */
        private int ago(int e) {
            return of.length - 1 - e;
        }

        private float strength(int ago) {
            double f = Math.pow(keep, ago);
            return (float) (levels > 0 && ago > 0 ? Math.max(1, Math.round(f * levels)) / (double) levels : f);
        }

        @Override
        void at(int i, At p) {
            int e = in(i);
            AlcGraphParts.copy(of[e].at[i - start[e]], p);
            AffineTransform t = to[ago(e)];
            float[] q = {p.x, p.y};
            t.transform(q, 0, q, 0, 1);
            p.x = q[0];
            p.y = q[1];
            p.angle += (float) Math.atan2(t.getShearY(), t.getScaleX());
        }

        @Override
        int row(int i) {
            int e = in(i);
            return i - start[e] + ago(e);
        }

        @Override
        Color tint(int i, Color c) {
            int ago = ago(in(i));
            if (hue == 0 || ago == 0) {
                return c;
            }
            float[] k = Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), null);
            return Color.getHSBColor(k[0] + hue * ago, k[1], k[2]);
        }

        @Override
        int draw(int i, GeneralPath out) {
            int e = in(i);
            return of[e].draw(i - start[e], to[ago(e)], out);
        }

        @Override
        Marks cut(int steps) {
            if (parts() > 0) {
                return this;
            }
            Moment m = shown[0];
            if (m.cut == null) {
                m.cut = Frozen.marks(now.cut(steps), m.copies);
            }
            return new Echoes(op, shown, to, keep, hue, steps);
        }

        @Override
        float width() {
            return now.width();
        }

        @Override
        float vary() {
            return now.vary();
        }

        @Override
        int shades() {
            return now.shades();
        }

        @Override
        boolean fades() {
            return true;
        }

        @Override
        float alpha(int i) {
            int e = in(i);
            return of[e].alpha[i - start[e]] * strength(ago(e));
        }

        @Override
        AlcGraphParts.Extra extra() {
            return now.extra();
        }

        // drawings in their own colours: every part of every set of an echo is one mark

        @Override
        int parts() {
            return now.parts();
        }

        @Override
        AlcDrawing.Part part(int j) {
            return now.part(j);
        }

        @Override
        int sets() {
            return of.length * now.sets();
        }

        @Override
        int set(int i) {
            int e = in(i);
            return e * now.sets() + (i - start[e]) / now.parts();
        }

        @Override
        float setAlpha(int set) {
            int e = set / now.sets();
            return strength(ago(e)) * of[e].alpha[set % now.sets() * now.parts()];
        }

        @Override
        int drawPart(int i, int j, GeneralPath out) {
            int e = in(i), k = i - start[e];
            return k % now.parts() == j ? of[e].draw(k, to[ago(e)], out) : 0;
        }
    }
}
