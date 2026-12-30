/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.geom.GeneralPath;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import org.alchemy.core.AlcGraphParts.At;
import org.alchemy.core.AlcGraphParts.Marks;
import org.alchemy.core.AlcGraphParts.Path;

/**
 * Kinseam: what the Gradient Trail and Line brushes are made of, as nodes. Strokes back: how many strokes ago this one was
 * drawn. Stretch: fast moves throw the line ahead of the pen. Line or shape: the line as the toolbar would draw it.
 */
public final class AlcGraphTrail {

    private AlcGraphTrail() {
    }

    /** The strokes of one Brush Lab that count each other, in the order they were drawn */
    public static final class Row {

        private final List<Entry> all = new ArrayList<Entry>();
        private long last = Long.MIN_VALUE;
        private int there;

        private static final class Entry {

            final WeakReference<AlcGraphRun> run;
            /** how many finished strokes on the canvas came after it */
            int after;

            Entry(AlcGraphRun run) {
                this.run = new WeakReference<AlcGraphRun>(run);
            }
        }

        private Entry enter(AlcGraphRun run) {
            for (int i = all.size() - 1; i >= 0; i--) {   // (a brush can have two of these nodes)
                if (all.get(i).run.get() == run) {
                    return all.get(i);
                }
            }
            Entry e = new Entry(run);
            all.add(e);
            return e;
        }

        /** once a frame for all of them */
        private void count(long now, boolean down) {
            if (now == last && !down) {
                return;
            }
            last = now;
            int n = 0, gone = 0;
            for (int i = all.size() - 1; i >= 0; i--) {
                Entry e = all.get(i);
                AlcGraphRun r = e.run.get();
                if (r == null) {
                    gone++;
                    continue;
                }
                e.after = n;
                if (!r.ink.down && (r.ink.here == null || r.ink.here.here())) {
                    n++;
                }
            }
            there = n + (down ? 1 : 0);
            if (gone > 0) {
                List<Entry> left = new ArrayList<Entry>(all.size() - gone);
                for (Entry e : all) {
                    if (e.run.get() != null) {
                        left.add(e);
                    }
                }
                all.clear();
                all.addAll(left);
            }
        }
    }

    /** be counted among the strokes */
    static void count(AlcGraphRun run) {
        if (run.ink.row != null) {
            run.ink.row.enter(run);
        }
    }

    /** how many strokes there are on the canvas, of those that are counted, with the one being drawn. From step(): not side by side */
    static int many(AlcGraphRun run) {
        if (run.ink.row == null) {
            return 1;
        }
        run.ink.row.count(run.now, run.ink.down);
        return Math.max(1, run.ink.row.there);
    }

    /** how many finished strokes were drawn after this one */
    static int back(AlcGraphRun run) {
        if (run.ink.row == null) {
            return 0;
        }
        run.ink.row.count(run.now, run.ink.down);
        return run.ink.row.enter(run).after;
    }

    /** How far back in the trail this stroke is, 0 (the newest) to 1, or how much of it is left, 1 to 0 */
    static final class Back extends AlcGraphNodes.Sig {

        private Row.Entry me;
        private AlcGraphNodes.Val length, fade, bpm, beats;
        private boolean left, frame;
        private float aged;
        private long beat = Long.MIN_VALUE;

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            length = set("length");
            fade = set("fade");
            bpm = set("bpm");
            beats = set("beats");
            left = "what is left".equals(g.choice(n, "gives"));
            me = run.ink.row == null ? null : run.ink.row.enter(run);
            live = uniform = true;
        }

        @Override
        void advance() {
            if (me != null) {
                run.ink.row.count(run.now, run.ink.down);
            }
            frame = true;
            super.advance();
        }

        @Override
        float calc(At p) {
            if (frame) {   // (here, not in advance: its settings are this frame's by now)
                frame = false;
                long b = run.music.hits("Beat random");
                if (!run.ink.down) {
                    aged += run.dt / 60000f * bpm.at(p) + (beat != Long.MIN_VALUE && b != beat ? beats.at(p) : 0);
                }
                beat = b;
            }
            float age = aged + (me == null ? 0 : me.after), n = Math.max(1, length.at(p)), f = fade.at(p);
            return Math.max(0, Math.min(1, left ? age >= n ? 0 : f > 0 ? (n - age) / f : 1 : n > 1 ? age / (n - 1) : 1));
        }
    }

    /**
     * Fast moves throw each point ahead of the pen. The old brush threw each place the tablet reported by how far the pen had come
     * since the one before, so it looked different on a slow computer: here it is the pen's speed over so many ms, always the same.
     */
    static final class Stretch extends AlcGraphNodes.Bend {

        private static final float EVERY = 8, LEAST = 3, WINDOW = 30;

        @Override
        Path bend(Path a) {
            float[] by = along(set("amount"), a), x = new float[a.n], y = new float[a.n], thin = a.thin == null ? null : new float[a.n];
            int[] ink = new int[a.n];
            int n = 0;
            float gone = 0;
            for (int i = 0, was = 0; i < a.n; i++) {
                int k = a.ink[i];
                float far = Math.max(LEAST, k < 0 || k >= run.ink.n ? 0 : speed(k) * EVERY);
                gone += i == 0 ? 0 : (float) Math.hypot(a.xs[i] - a.xs[i - 1], a.ys[i] - a.ys[i - 1]);
                if (i > 0 && i < a.n - 1 && gone < far) {
                    continue;
                }
                gone = 0;
                float dx = a.xs[i] - a.xs[was], dy = a.ys[i] - a.ys[was], l = (float) Math.sqrt(dx * dx + dy * dy), d = l > 0 ? (Math.abs(dx) + Math.abs(dy)) / 2 * by[i] / l : 0;
                x[n] = a.xs[i] + dx * d;
                y[n] = a.ys[i] + dy * d;
                if (thin != null) {
                    thin[n] = a.thin[i];
                }
                ink[n++] = k;
                was = i;
            }
            return new Path(n, x, y, thin, ink, a.id);
        }

        /** the pen's speed round point k, px/ms, over a little time: a tablet reports its places in bursts */
        private float speed(int k) {
            AlcGraphParts.Ink q = run.ink;
            int i = k, j = k;
            float far = 0;
            while (i > 0 && q.ts[k] - q.ts[i] < WINDOW) {
                far += Math.hypot(q.xs[i] - q.xs[i - 1], q.ys[i] - q.ys[i - 1]);
                i--;
            }
            while (j < q.n - 1 && q.ts[j] - q.ts[k] < WINDOW) {
                j++;
                far += Math.hypot(q.xs[j] - q.xs[j - 1], q.ys[j] - q.ys[j - 1]);
            }
            return far / Math.max(WINDOW, q.ts[j] - q.ts[i]);
        }
    }

    /** The path as the toolbar draws a stroke: a line of its weight, or filled */
    static final class Drawn extends AlcGraphNodes.Op {

        @Override
        void make() {
            final Path[] in = pathsIn();
            int as = set("as").index(run.mid);
            boolean fill = as == 2 || as == 0 && run.ink.filled;
            AlcGraphNodes.Val size = set("size");
            float px = size.uniform ? size.at(run.mid) : 0;
            boolean each = as == 3;
            marks = each ? new Lines(in, px > 0 ? px : Math.max(0.1f, run.ink.weight * set("weight").at(run.mid) / 100), set("corners").index(run.mid) == 0, 1, true)
                    : !fill && !size.uniform ? AlcGraphPaint.round(in, size, 3 * run.ink.scale)
                    : new Lines(in, fill ? Float.NaN : px > 0 ? px : Math.max(0.1f, run.ink.weight * set("weight").at(run.mid) / 100), set("corners").index(run.mid) == 0, 1, false);
            int n = 0;
            for (Path a : in) {
                n += a.n;
            }
            cost = n / 16 + 1;
        }

        private final class Lines extends Marks {

            private final Path[] in;
            private final float width;
            private final boolean smooth;
            private final int parts;

            /** the lines that go round something, which are filled (null: each as width says) */
            private final boolean[] closed;

            Lines(Path[] in, float width, boolean smooth, int parts, boolean each) {
                this.in = in;
                this.smooth = smooth;
                this.parts = parts;
                int filled = 0;
                boolean[] is = new boolean[in.length];
                for (int i = 0; each && i < in.length; i++) {
                    is[i] = round(in[i]);
                    filled += is[i] ? 1 : 0;
                }
                closed = filled > 0 && filled < in.length ? is : null;
                this.width = filled > 0 && closed == null ? Float.NaN : width;
            }

            /** does a line go round something, and not only there and back? */
            private boolean round(Path a) {
                double area = 0;
                for (int i = 0; i < a.n; i++) {
                    int j = (i + 1) % a.n;
                    area += a.xs[i] * a.ys[j] - a.xs[j] * a.ys[i];
                }
                return Math.abs(area) / 2 > Math.max(12, a.len * 0.6);
            }

            @Override
            int sheet(int i) {
                return closed != null && closed[i / parts] ? 1 : 0;
            }

            @Override
            float width(int sheet) {
                return sheet == 1 ? Float.NaN : width;
            }

            @Override
            int count() {
                return in.length * parts;
            }

            @Override
            float width() {
                return width;
            }

            @Override
            Marks cut(int steps) {
                return Float.isNaN(width) ? this : closed != null ? this : new Lines(in, width, smooth, Math.max(1, steps), false);
            }

            @Override
            void at(int i, At p) {
                Path a = in[i / parts];
                if (a.n > 0) {
                    a.at(Math.min(a.n - 1, Math.round((i % parts + 0.5f) / parts * (a.n - 1))), p);
                }
                p.u = parts < 2 ? 0.5f : (i % parts + 0.5f) / parts;
                p.id = AlcGraphParts.mix(AlcGraphParts.mix(salt, a.id), i % parts);
            }

            @Override
            int draw(int i, GeneralPath out) {
                Path a = in[i / parts];
                int k = i % parts, from = k * (a.n - 1) / parts, to = (k + 1) * (a.n - 1) / parts;
                if (a.n < 1 || parts > 1 && to <= from) {
                    return 0;
                }
                float[] x = a.xs, y = a.ys;
                if (!smooth || from == 0) {
                    out.moveTo(x[from], y[from]);
                } else {
                    out.moveTo((x[from - 1] + x[from]) / 2, (y[from - 1] + y[from]) / 2);
                }
                if (to == from) {   // a tap: too short to see, so its round ends make a dot
                    out.lineTo(x[from] + 0.1f, y[from]);
                    return 2;
                }
                for (int q = from + 1; q <= to; q++) {
                    if (smooth && q > 1) {
                        out.quadTo(x[q - 1], y[q - 1], (x[q - 1] + x[q]) / 2, (y[q - 1] + y[q]) / 2);
                    } else if (smooth && a.n > 2) {
                        out.lineTo((x[0] + x[1]) / 2, (y[0] + y[1]) / 2);
                    } else {
                        out.lineTo(x[q], y[q]);
                    }
                }
                if (to == a.n - 1) {
                    out.lineTo(x[to], y[to]);
                }
                return (to - from) * 2 + 2;
            }
        }
    }
}
