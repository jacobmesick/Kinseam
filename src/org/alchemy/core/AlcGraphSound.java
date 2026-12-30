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
import org.alchemy.core.AlcGraphParts.At;
import org.alchemy.core.AlcGraphParts.Marks;
import org.alchemy.core.AlcGraphParts.Path;

/**
 * Kinseam: what Frequency Comb and Oscilloscope Ribbon are made of, as nodes: the sound itself, drawn along a line. Spectrum teeth:
 * each place along it is a tone, and stands up as loud as that tone is. Sound wave: the sound as an oscilloscope shows it.
 */
final class AlcGraphSound {

    private AlcGraphSound() {
    }

    /** A line at even steps: its points, which way is up at each, and what each shows now */
    private static final class Row {

        final Path of;
        final int n;
        final float[] xs, ys, nx, ny, v;

        /** @param reach how many points each side its slant is taken over: more, and it fans out evenly round bends */
        Row(Path a, int n, float step, int reach, float[] had) {
            of = a;
            this.n = n;
            xs = new float[n];
            ys = new float[n];
            nx = new float[n];
            ny = new float[n];
            v = java.util.Arrays.copyOf(had == null ? new float[0] : had, n);   // a line that is being drawn goes on where it was
            for (int i = 0, j = 0; i < n; i++) {
                float d = Math.min(a.len, i * step);
                while (j < a.n - 2 && a.u[j + 1] * a.len < d) {
                    j++;
                }
                float far = (a.u[j + 1] - a.u[j]) * a.len, t = far > 0 ? Math.max(0, Math.min(1, (d - a.u[j] * a.len) / far)) : 0;
                xs[i] = a.xs[j] + (a.xs[j + 1] - a.xs[j]) * t;
                ys[i] = a.ys[j] + (a.ys[j + 1] - a.ys[j]) * t;
            }
            for (int i = 0; i < n; i++) {
                int p = Math.max(0, i - reach), q = Math.min(n - 1, i + reach);
                float dx = xs[q] - xs[p], dy = ys[q] - ys[p], l = (float) Math.sqrt(dx * dx + dy * dy);
                nx[i] = l < 1e-3f ? 0 : dy / l;
                ny[i] = l < 1e-3f ? -1 : -dx / l;
            }
        }
    }

    /** What both have in common: rows of points along the lines, that follow the music */
    private abstract static class Sound extends AlcGraphLife.Living {

        Row[] rows = new Row[0];
        /** how long since they were last worked out, seconds */
        float due;

        @Override
        boolean lives() {
            return true;
        }

        @Override
        boolean step(float dt) {
            due += dt;
            return true;
        }

        /** the lines as rows. step: px between points (even: so that the last one is at the end) */
        final void rows(Path[] in, float step, boolean even, int least, int reach) {
            Row[] l = new Row[in.length];
            int k = 0;
            for (Path a : in) {
                int n = a.n < 2 ? 0 : (int) (a.len / step) + 1;
                if (n >= least) {
                    Row was = k < rows.length ? rows[k] : null;
                    l[k++] = was != null && was.of == a && was.n == n ? was : new Row(a, n, even ? a.len / (n - 1) : step, reach, was == null ? null : was.v);
                }
            }
            rows = java.util.Arrays.copyOf(l, k);
        }

        /** the line it is drawn with */
        final float line() {
            float w = now("width");
            return w > 0 ? w : Math.max(0.1f, run.ink.weight);
        }
    }

    /** Two edges over a row (the same one twice: a line), whole or cut along it */
    private static final class Edges extends Marks {

        private final Row[] rows;
        /** how far out each edge is, for each point */
        private final float[][] up, down;
        private final float width;
        private final int steps;

        Edges(Row[] rows, float[][] up, float[][] down, float width, int steps) {
            this.rows = rows;
            this.up = up;
            this.down = down;
            this.width = width;
            this.steps = Math.max(1, steps);
        }

        @Override
        int count() {
            return rows.length * steps;
        }

        @Override
        Marks cut(int steps) {
            return new Edges(rows, up, down, width, steps);
        }

        @Override
        float width() {
            return width;
        }

        @Override
        int row(int i) {
            return i / steps;
        }

        @Override
        void at(int i, At p) {
            Row r = rows[i / steps];
            r.of.at((int) ((i % steps + 0.5f) / steps * (r.of.n - 1)), p);
        }

        @Override
        int draw(int i, GeneralPath out) {
            int k = i / steps, s = i % steps;
            Row r = rows[k];
            int from = (int) ((long) s * (r.n - 1) / steps), to = (int) ((long) (s + 1) * (r.n - 1) / steps);
            if (from == to) {
                return 0;
            }
            float[] u = up[k], d = down[k];
            for (int q = from; q <= to; q++) {
                float x = r.xs[q] + r.nx[q] * u[q], y = r.ys[q] + r.ny[q] * u[q];
                if (q == from) {
                    out.moveTo(x, y);
                } else {
                    out.lineTo(x, y);
                }
            }
            if (d == null) {
                return to - from + 1;
            }
            for (int q = to; q >= from; q--) {
                out.lineTo(r.xs[q] + r.nx[q] * d[q], r.ys[q] + r.ny[q] * d[q]);
            }
            out.closePath();
            return 2 * (to - from) + 3;
        }
    }

    // ---------------------------------------------------------------- the spectrum

    static final class Teeth extends Sound {

        @Override
        void make() {
            rows(pathsIn(), Math.max(1, now("spacing")), false, 3, 2);
            float lo = Math.max(10, now("low")), hi = Math.max(lo + 10, now("high")), tilt = share("tilt") * 2.5f, high = now("height");
            int side = set("side").index(run.mid);
            boolean skyline = set("as").index(run.mid) == 1;
            // slow: they hang in the air. 0: they drop at once
            float fall = (float) Math.exp(-due * (2 + (100 - now("release")) * 0.3f));
            due = 0;
            float[][] up = new float[rows.length][], down = new float[rows.length][];
            int points = 0;
            for (int k = 0; k < rows.length; k++) {
                Row r = rows[k];
                points += r.n;
                up[k] = new float[r.n];
                down[k] = new float[r.n];
                double ratio = Math.pow(hi / lo, 1.0 / r.n), f = lo;
                for (int i = 0; i < r.n; i++, f *= ratio) {
                    float v = Math.min(1, run.music.range((float) f, (float) (f * ratio * 1.2)) * (1 + tilt * i / (r.n - 1)));
                    r.v[i] = v > r.v[i] ? v : r.v[i] * fall + v * (1 - fall);
                    float l = high * (float) Math.pow(r.v[i], 0.8);
                    l = skyline ? l : Math.max(0.5f, l);
                    up[k][i] = side == 1 ? 0 : l;
                    down[k][i] = side == 0 ? 0 : -l;
                }
            }
            cost = points / 4 + 1;
            marks = skyline ? new Edges(rows, up, down, Float.NaN, 1) : new Comb(rows, up, down, line());
        }
    }

    /** A line up from each point of a row */
    private static final class Comb extends Marks {

        private final Row[] rows;
        private final float[][] up, down;
        private final float width;
        private final int[] first;

        Comb(Row[] rows, float[][] up, float[][] down, float width) {
            this.rows = rows;
            this.up = up;
            this.down = down;
            this.width = width;
            first = new int[rows.length + 1];
            for (int k = 0; k < rows.length; k++) {
                first[k + 1] = first[k] + rows[k].n;
            }
        }

        private int row0(int i) {
            int k = 0;
            while (i >= first[k + 1]) {
                k++;
            }
            return k;
        }

        @Override
        int count() {
            return first[rows.length];
        }

        @Override
        float width() {
            return width;
        }

        @Override
        void at(int i, At p) {
            int k = row0(i), q = i - first[k];
            Row r = rows[k];
            r.of.at((int) (q / (float) Math.max(1, r.n - 1) * (r.of.n - 1)), p);
            p.x = r.xs[q];
            p.y = r.ys[q];
            p.u = q / (float) Math.max(1, r.n - 1);
            p.k = q;
            p.id = AlcGraphParts.mix(r.of.id, q);
        }

        @Override
        int draw(int i, GeneralPath out) {
            int k = row0(i), q = i - first[k];
            Row r = rows[k];
            out.moveTo(r.xs[q] + r.nx[q] * down[k][q], r.ys[q] + r.ny[q] * down[k][q]);
            out.lineTo(r.xs[q] + r.nx[q] * up[k][q], r.ys[q] + r.ny[q] * up[k][q]);
            return 2;
        }
    }

    // ---------------------------------------------------------------- the wave

    /** where in the sound the wave begins: at the newest place it rises through nothing with so many samples after it, so it stands still */
    static int begins(float[] w, int window, boolean still) {
        for (int i = w.length - window - 1; still && i > Math.max(1, w.length - 2 * window); i--) {
            if (w[i - 1] < 0 && w[i] >= 0) {
                return i;
            }
        }
        return Math.max(0, w.length - window - 1);
    }

    static final class Wave extends Sound {

        @Override
        void make() {
            rows(pathsIn(), 3 * run.ink.scale, true, 4, 3);
            float[] w = run.music.wave();
            int size = w == null ? 0 : w.length, window = Math.min(Math.round(now("window")), Math.max(16, size / 2));
            int start = size == 0 ? 0 : begins(w, window, set("still").index(run.mid) == 0);
            float high = now("height"), keep = (float) Math.pow(Math.min(0.95f, share("smooth")), due / 0.033);
            due = 0;
            boolean band = set("as").index(run.mid) == 1;
            float[][] up = new float[rows.length][], down = new float[rows.length][];
            Path[] made = new Path[rows.length];
            int points = 0;
            for (int k = 0; k < rows.length; k++) {
                Row r = rows[k];
                points += r.n;
                up[k] = new float[r.n];
                down[k] = band ? new float[r.n] : null;
                float[] x = new float[r.n], y = new float[r.n];
                int[] ink = new int[r.n];
                for (int i = 0; i < r.n; i++) {
                    float t = i / (float) (r.n - 1), v = 0;
                    if (size > 0) {
                        float f = start + window * t;
                        int a = Math.min(size - 1, (int) f), b = Math.min(size - 1, a + 1);
                        v = (w[a] + (w[b] - w[a]) * (f - a)) * Math.min(1, Math.min(t, 1 - t) * 12);   // it meets the line at both ends
                    }
                    r.v[i] = r.v[i] * keep + v * (1 - keep);
                    float o = r.v[i] * high;
                    up[k][i] = band ? Math.abs(o) + 0.5f : o;
                    if (band) {
                        down[k][i] = -up[k][i];
                    }
                    x[i] = r.xs[i] + r.nx[i] * o;
                    y[i] = r.ys[i] + r.ny[i] * o;
                    ink[i] = r.of.ink[Math.round(t * (r.of.n - 1))];
                }
                made[k] = new Path(r.n, x, y, null, ink, r.of.id);
            }
            paths = made;
            cost = points / 4 + 1;
            marks = new Edges(rows, up, down, band ? Float.NaN : line(), 1);
        }
    }
}
