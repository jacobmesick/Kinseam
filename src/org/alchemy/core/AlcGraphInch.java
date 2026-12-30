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
import java.awt.geom.Rectangle2D;
import org.alchemy.core.AlcGraphParts.At;
import org.alchemy.core.AlcGraphParts.Marks;
import org.alchemy.core.AlcGraphParts.Path;

/**
 * Kinseam: what the Inchworm brush is made of, as a node. Rolling copies: copies of a line beside it, or of a shape around it or
 * inside it, which each beat rolls out from the stroke and lets back in.
 */
final class AlcGraphInch {

    private AlcGraphInch() {
    }

    /** px between the points it works with */
    private static final float STEP = 4;
    /** most copies a side, so both sides fit in a layer's pieces */
    static final int MOST = 24;

    /** 0 to 1 and back over a beat: quickly out, eased back */
    static float bump(float t) {
        if (t <= 0 || t >= 1) {
            return 0;
        }
        float u = t < 0.35f ? t / 0.35f : (t - 0.35f) / 0.65f, s = u * u * (3 - 2 * u);
        return t < 0.35f ? s : 1 - s;
    }

    /** A line at even steps, with what its copies need to know */
    private static final class Line {

        final Path path;
        final int n;
        float[] xs, ys;
        /** running sums of its directions: a smooth normal over any stretch is two lookups */
        final float[] tx, ty;
        final boolean closed;
        float cx, cy, least = Float.MAX_VALUE;

        Line(Path a, boolean mayClose) {
            path = a;
            boolean loop = mayClose && a.n > 2 && a.len > 60 && Math.hypot(a.xs[0] - a.xs[a.n - 1], a.ys[0] - a.ys[a.n - 1]) < Math.max(24, a.len * 0.12f);
            double shut = loop ? Math.hypot(a.xs[0] - a.xs[a.n - 1], a.ys[0] - a.ys[a.n - 1]) : 0, len = a.len + shut;
            int k = a.n < 1 ? 0 : Math.max(2, (int) Math.round(len / STEP) + (loop ? 0 : 1));
            xs = new float[k];
            ys = new float[k];
            for (int i = 0, j = 0; i < k; i++) {
                double d = len * i / (loop ? k : k - 1);
                while (j < a.n - 2 && a.u[j + 1] * a.len < d) {
                    j++;
                }
                boolean last = d > a.len || a.n < 2;   // on the way back to where it began
                int p = last ? a.n - 1 : j, q = last ? 0 : j + 1;
                double from = a.u[p] * a.len, far = last ? shut : a.u[q] * a.len - from, t = far > 1e-6 ? Math.max(0, Math.min(1, (d - (last ? a.len : from)) / far)) : 0;
                xs[i] = (float) (a.xs[p] + (a.xs[q] - a.xs[p]) * t);
                ys[i] = (float) (a.ys[p] + (a.ys[q] - a.ys[p]) * t);
            }
            n = k;
            closed = loop && n > 3;
            tx = new float[n + 1];
            ty = new float[n + 1];
            sums();
            if (closed) {
                for (int i = 0; i < n; i++) {
                    cx += xs[i] / n;
                    cy += ys[i] / n;
                }
                float[] to = new float[2];
                float out = 0;
                for (int i = 0; i < n; i++) {
                    normal(i, 1, to);
                    out += to[0] * (xs[i] - cx) + to[1] * (ys[i] - cy);
                    least = Math.min(least, (float) Math.hypot(xs[i] - cx, ys[i] - cy));
                }
                least = Math.max(4, least);
                if (out < 0) {   // round the other way, so that its left is outside
                    xs = turned(xs);
                    ys = turned(ys);
                    sums();
                }
            }
        }

        private static float[] turned(float[] a) {
            float[] b = new float[a.length];
            for (int i = 0; i < a.length; i++) {
                b[i] = a[a.length - 1 - i];
            }
            return b;
        }

        private void sums() {
            for (int i = 0; i < n; i++) {
                int a = closed ? (i - 1 + n) % n : Math.max(0, i - 1), b = closed ? (i + 1) % n : Math.min(n - 1, i + 1);
                float dx = xs[b] - xs[a], dy = ys[b] - ys[a], d = (float) Math.sqrt(dx * dx + dy * dy);
                tx[i + 1] = tx[i] + (d > 0 ? dx / d : 0);
                ty[i + 1] = ty[i] + (d > 0 ? dy / d : 0);
            }
        }

        /** which way is left at a point, over so many points each side */
        private void normal(int i, int w, float[] to) {
            float x, y;
            if (closed) {
                w = Math.min(w, n / 2 - 1);
                x = sum(tx, i - w, i + w);
                y = sum(ty, i - w, i + w);
            } else {
                int a = Math.max(0, i - w), b = Math.min(n - 1, i + w);
                x = tx[b + 1] - tx[a];
                y = ty[b + 1] - ty[a];
            }
            float d = (float) Math.sqrt(x * x + y * y);
            to[0] = d < 1e-6f ? 0 : y / d;
            to[1] = d < 1e-6f ? 0 : -x / d;
        }

        private float sum(float[] s, int a, int b) {
            int from = (a % n + n) % n, k = b - a + 1;
            return from + k <= n ? s[from + k] - s[from] : s[n] - s[from] + s[from + k - n];
        }

        /** the line so far to its left (below 0: its right), rounder the further out */
        One moved(float off) {
            float[] x = new float[n], y = new float[n], to = new float[2];
            float far = Math.abs(off), shrink = off < 0 && closed ? Math.max(0.03f, 1 - far / least) : -1;
            int w = Math.max(1, Math.min(n / 3, Math.round(far / (STEP * 1.5f)))), k = 0;
            for (int i = 0; i < n; i++) {
                if (shrink >= 0) {   // into a shape: towards its middle, so corners stay sharp and copies never cross
                    x[k] = cx + (xs[i] - cx) * shrink;
                    y[k++] = cy + (ys[i] - cy) * shrink;
                    continue;
                }
                float px = xs[i], py = ys[i];
                if (off != 0) {
                    normal(i, w, to);
                    px += to[0] * off;
                    py += to[1] * off;
                    // inside a bend tighter than this it would run backwards and loop: those points go
                    if (k > 0 && i < n - 1 && (px - x[k - 1]) * (tx[i + 1] - tx[i]) + (py - y[k - 1]) * (ty[i + 1] - ty[i]) <= 0) {
                        continue;
                    }
                }
                x[k] = px;
                y[k++] = py;
            }
            return new One(this, x, y, k);
        }
    }

    /** One copy (or the stroke itself) */
    private static final class One {

        final Line of;
        final float[] xs, ys;
        final int n;
        /** 0: the stroke, 1 the nearest copy... on its left (1) or right (-1) */
        int nth, side = 1;
        float alpha = 1;

        One(Line of, float[] xs, float[] ys, int n) {
            this.of = of;
            this.xs = xs;
            this.ys = ys;
            this.n = n;
        }

        Path path() {
            int k = n + (of.closed ? 1 : 0);
            float[] x = java.util.Arrays.copyOf(xs, k), y = java.util.Arrays.copyOf(ys, k);
            int[] ink = new int[k];
            for (int i = 0; i < k; i++) {
                x[i] = xs[i % n];
                y[i] = ys[i % n];
                ink[i] = of.path.ink[Math.round(i * (of.path.n - 1) / (float) Math.max(1, k - 1))];
            }
            return new Path(k, x, y, null, ink, AlcGraphParts.mix(of.path.id, nth * side));
        }
    }

    static final class Rolling extends AlcGraphLife.Living {

        private static final String[] HITS = {"Kick random", "Snare random", "Beat random", "Bar random"};
        private long hits = Long.MIN_VALUE;
        /** how long ago the last two beats came, and how long one lasts, seconds */
        private float age = 99, before = 99, lasts = 0.4f, loud;
        private boolean moving;
        private Line[] lines = new Line[0];
        private boolean closing;
        private Marks main, inside;

        @Override
        boolean lives() {
            return on("reach", "swell");
        }

        @Override
        Marks marks(String out) {
            return "main".equals(out) ? main : "in".equals(out) ? inside : marks;
        }

        @Override
        boolean step(float dt) {
            int on = set("on").index(run.mid);
            long h = run.music.hits(HITS[on]);
            age += dt;
            before += dt;
            if (hits != Long.MIN_VALUE && h != hits) {
                before = age;
                age = 0;
                float bpm = run.music.tempo(), beat = 60 / Math.max(40, bpm > 0 ? bpm : 120) * (on == 3 ? 4 : 1);
                lasts = Math.max(0.18f, Math.min(1.6f, beat * 0.9f));
            }
            hits = h;
            float was = loud;
            loud += (level - loud) * (1 - (float) Math.exp(-dt * 10.8));
            boolean now = age < lasts || before < lasts, rolls = (now || moving) && on("reach");
            moving = now;
            return rolls || on("swell") && Math.abs(loud - was) > 0.0005f;
        }

        /** how far out copy i of n is pushed now, 0..1 */
        private float pushed(int i, int n, int motion, float stagger) {
            float lag = stagger * 0.6f, order = n < 2 || motion == 2 ? 0 : (motion == 1 ? n - i : i - 1) / (n - 1f);
            return Math.max(bump((age / lasts - lag * order) / (1 - lag)), bump((before / lasts - lag * order) / (1 - lag)));
        }

        @Override
        void make() {
            Path[] in = pathsIn();
            boolean same = in.length == lines.length && closing == !run.ink.down;
            for (int i = 0; same && i < in.length; i++) {
                same = lines[i].path == in[i];
            }
            if (!same) {
                closing = !run.ink.down;
                lines = new Line[in.length];
                for (int i = 0; i < in.length; i++) {
                    lines[i] = new Line(in[i], closing);
                }
            }
            int n = Math.max(0, Math.min(MOST, Math.round(now("copies")))), way = set("way").index(run.mid), motion = set("motion").index(run.mid), as = set("as").index(run.mid);
            boolean fill = as == 2 || as == 0 && run.ink.filled;
            float gap = now("gap"), rest = fill ? 0 : share("rest"), reach = share("reach"), stagger = Math.min(1, share("stagger")), swell = share("swell") * loud, fade = share("fade");
            One[] all = new One[lines.length], left = new One[way == 1 ? 0 : n * lines.length], right = new One[way == 0 ? 0 : n * lines.length];
            Path[] made = new Path[left.length + right.length];
            int l = 0, r = 0, points = 0;
            for (int k = 0; k < lines.length; k++) {
                all[k] = lines[k].moved(0);
            }
            for (int i = 1; i <= n; i++) {
                float e = reach > 0 ? pushed(i, n, motion, stagger) : 0;
                // Inchworm: the whole body shifts, the far copy first. Else each goes further the further out it is
                float d = motion == 1 ? gap * (i * rest + reach * n * 0.6f * e + swell * i) : gap * i * (rest + reach * 1.5f * e + swell);
                float a = Math.max(0, 1 - fade * i / (n + 1));
                a = fill ? a * 0.55f * Math.min(1, d / (gap * 0.5f + 0.01f)) : a;   // filled ones lie on each other like a glow, and are gone once they are back in
                for (Line q : lines) {
                    points += q.n;
                    for (int side = 1; side >= -1; side -= 2) {
                        if (side > 0 ? way == 1 : way == 0) {
                            continue;
                        }
                        One o = q.moved(side * (side < 0 && q.closed ? Math.min(d, q.least * 0.85f * i / n) : d));
                        o.nth = i;
                        o.side = side;
                        o.alpha = a;
                        if (side > 0) {
                            left[left.length - 1 - l++] = o;   // the furthest at the back
                        } else {
                            right[r++] = o;
                        }
                        made[l + r - 1] = o.path();
                    }
                }
            }
            paths = made;
            cost = points / 8 + 1;
            float weight = Math.max(1, run.ink.weight);
            main = new Ones(all, n, fill ? Float.NaN : weight);
            marks = new Ones(left, n, fill ? Float.NaN : Math.max(1, weight * share("thin")));
            inside = new Ones(right, n, fill ? Float.NaN : Math.max(1, weight * share("thin")));
        }

        private final class Ones extends Marks {

            private final One[] all;
            private final int copies, colours;
            private final float width, angle = now("angle");

            Ones(One[] all, int copies, float width) {
                this.all = all;
                this.copies = copies;
                colours = Rolling.this.set("colours").index(run.mid);
                this.width = width;
            }

            @Override
            int count() {
                return all.length;
            }

            @Override
            float width() {
                return width;
            }

            @Override
            boolean fades() {
                return true;
            }

            @Override
            float alpha(int i) {
                return all[i].alpha;
            }

            @Override
            int row(int i) {
                return all[i].nth;
            }

            @Override
            void at(int i, At p) {
                One o = all[i];
                o.of.path.middle(p);
                p.slots = colours == 0 ? Math.max(2, copies + 1) : colours == 1 ? 2 : copies + 2;
                p.slot = colours == 1 ? 0 : o.nth;
                p.u = p.slot / (p.slots - 1f);
                p.id = AlcGraphParts.mix(o.of.path.id, o.nth * o.side);
            }

            @Override
            float[] blend(int i) {
                One o = all[i];
                if (colours == 0 || o.n < 1) {
                    return null;
                }
                int end = colours == 1 ? 1 : copies + 1 - o.nth;
                float x0 = o.xs[0], y0 = o.ys[0], x1 = o.xs[o.n - 1], y1 = o.ys[o.n - 1];
                if (!o.of.closed && Math.hypot(x1 - x0, y1 - y0) >= 8) {
                    return new float[]{x0, y0, x1, y1, end};
                }
                GeneralPath g = new GeneralPath();
                draw(i, g);
                Rectangle2D b = g.getBounds2D();
                double t = Math.toRadians(angle), c = Math.cos(t), s = Math.sin(t), h = Math.max(1, (Math.abs(c) * b.getWidth() + Math.abs(s) * b.getHeight()) / 2);
                return new float[]{(float) (b.getCenterX() - c * h), (float) (b.getCenterY() - s * h), (float) (b.getCenterX() + c * h), (float) (b.getCenterY() + s * h), end};
            }

            @Override
            int draw(int i, GeneralPath out) {
                One o = all[i];
                if (o.n < 1) {
                    return 0;
                }
                out.moveTo(o.xs[0], o.ys[0]);
                for (int k = 1; k < o.n; k++) {
                    out.lineTo(o.xs[k], o.ys[k]);
                }
                if (o.of.closed) {
                    out.closePath();
                }
                return o.n + 1;
            }
        }
    }
}
