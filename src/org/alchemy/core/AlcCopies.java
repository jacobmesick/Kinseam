/*
 * Kinseam - Strands and copies: Brush Lab options for copies of the whole stroke (mirrored across the
 * canvas, turned about its centre like a kaleidoscope, spun round the stroke's own centre, or stepping
 * on in a row), Crawl (only a window of the stroke shows, inching along it on the kicks like an
 * inchworm) and Fray (a lines layer's strands drifting apart and swaying like silk).
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;

public final class AlcCopies {

    public static final String[] KINDS = {"off", "mirror", "kaleido", "spin", "row"};
    public static final int MAX = 12;
    /** how Crawl moves: inch on the kicks, glide on steadily, bounce to the end and back, or a comet (a glide with a thin tail) */
    public static final String[] CRAWL_MODES = {"inch", "glide", "bounce", "comet"};

    private AlcCopies() {
    }

    /** Where the copies go, for one frame */
    public static final class Set {

        final String kind;
        final int copies;
        final double cx, cy, sx, sy, turn, step, angle, scale;

        /**
         * kind and how many copies; the canvas centre (cx, cy) and the stroke's own (sx, sy); turn (degrees, spin);
         * a row's step (px), angle (degrees, 0 right, 90 down) and scale (percent bigger each)
         */
        public Set(String kind, int copies, double cx, double cy, double sx, double sy, double turn, double step, double angle, double scale) {
            this.kind = kind;
            this.copies = Math.max(0, Math.min(MAX, copies));
            this.cx = cx;
            this.cy = cy;
            this.sx = sx;
            this.sy = sy;
            this.turn = turn;
            this.step = step;
            this.angle = angle;
            this.scale = scale;
        }

        /** the transforms, the first for the stroke itself */
        AffineTransform[] transforms() {
            int c = "mirror".equals(kind) ? Math.min(3, copies) : copies;
            AffineTransform[] out = new AffineTransform[c + 1];
            for (int k = 0; k <= c; k++) {
                AffineTransform t = new AffineTransform();
                if ("mirror".equals(kind)) {
                    // 1: left-right, 2: up-down, 3: both
                    t.translate(cx, cy);
                    t.scale(k == 1 || k == 3 ? -1 : 1, k == 2 || k == 3 ? -1 : 1);
                    t.translate(-cx, -cy);
                } else if ("kaleido".equals(kind)) {
                    t.rotate(Math.PI * 2 * k / (c + 1), cx, cy);
                } else if ("spin".equals(kind)) {
                    t.rotate(Math.toRadians(turn) + Math.PI * 2 * k / (c + 1), sx, sy);
                } else if ("row".equals(kind)) {
                    double a = Math.toRadians(angle), f = Math.pow(1 + scale / 100.0, k);
                    t.translate(sx + Math.cos(a) * step * k, sy + Math.sin(a) * step * k);
                    t.scale(f, f);
                    t.translate(-sx, -sy);
                }
                out[k] = t;
            }
            return out;
        }

        public boolean on() {
            return copies > 0 && indexOf(kind) > 0;
        }
    }

    static int indexOf(String kind) {
        for (int i = 0; i < KINDS.length; i++) {
            if (KINDS[i].equals(kind)) {
                return i;
            }
        }
        return -1;
    }

    /** The shape and its copies, as one path (the shape itself when there are none) */
    public static GeneralPath apply(GeneralPath g, Set set) {
        if (g == null || set == null || !set.on()) {
            return g;
        }
        AffineTransform[] ts = set.transforms();
        GeneralPath out = new GeneralPath(g.getWindingRule());
        for (AffineTransform t : ts) {
            out.append(g.getPathIterator(t), false);
        }
        return out;
    }

    /** n points spread along the part of the path from a to b (fractions of its length; outside 0..1 held at the ends) */
    public static float[][] window(float[] x, float[] y, int n, float a, float b) {
        float[] ox = new float[n], oy = new float[n];
        if (n < 2) {
            System.arraycopy(x, 0, ox, 0, n);
            System.arraycopy(y, 0, oy, 0, n);
            return new float[][]{ox, oy};
        }
        float[] arc = AlcLab.arc(x, y, n);
        float total = arc[n - 1];
        float from = Math.max(0, Math.min(1, a)) * total, to = Math.max(0, Math.min(1, b)) * total;
        int seg = 0;
        for (int i = 0; i < n; i++) {
            float s = from + (to - from) * i / (n - 1);
            while (seg < n - 2 && arc[seg + 1] < s) {
                seg++;
            }
            float len = arc[seg + 1] - arc[seg];
            float t = len > 1e-6f ? Math.max(0, Math.min(1, (s - arc[seg]) / len)) : 0;
            ox[i] = x[seg] + (x[seg + 1] - x[seg]) * t;
            oy[i] = y[seg] + (y[seg + 1] - y[seg]) * t;
        }
        return new float[][]{ox, oy};
    }

    /** An inchworm: the window of the stroke that shows. On a kick the head goes on an Inch, and the tail follows */
    public static final class Worm {

        public float head, tail, headTo, tailTo;
        /** bounce: which way it is going */
        int dir = 1;

        public void reset(float len) {
            tail = tailTo = 0;
            head = headTo = len;
            dir = 1;
        }

        /** glide on speed (of the stroke a second), len long; off the end it comes in again from before the start */
        public void glide(float dt, float len, float speed) {
            head += speed * dt;
            tail = head - len;
            if (tail >= 1) {
                head -= 1 + len;
                tail = head - len;
            }
            headTo = head;
            tailTo = tail;
        }

        /** glide to the end and back again, never off the stroke */
        public void bounce(float dt, float len, float speed) {
            tail += dir * speed * dt;
            if (tail + len >= 1) {
                tail = 1 - len;
                dir = -1;
            } else if (tail <= 0) {
                tail = 0;
                dir = 1;
            }
            head = tail + len;
            headTo = head;
            tailTo = tail;
        }

        /** a frame dt s long; kick: a kick this frame; len and inch: fractions of the stroke */
        public void step(float dt, boolean kick, float len, float inch) {
            if (kick) {
                headTo += inch;
            }
            tailTo = headTo - len;
            head += (headTo - head) * (1 - (float) Math.exp(-dt * 10));
            tail += (tailTo - tail) * (1 - (float) Math.exp(-dt * 3));
            if (tail >= 1) {
                // off the end: in again from before the start
                float back = 1 + len;
                head -= back;
                tail -= back;
                headTo -= back;
                tailTo -= back;
            }
        }
    }

    /** Comet: the width at a place along the crawl's window (0 the tail, 1 the head), thin at the tail */
    public static float comet(float along) {
        return 0.12f + 0.88f * (float) Math.pow(Math.max(0, Math.min(1, along)), 0.8);
    }

    /** how fast a glide goes (of the stroke a second): Inch (percent of the stroke) a beat, at bpm (120 without one) */
    public static float travel(float inch, float bpm) {
        return inch / 100f * (bpm > 1 ? bpm : 120) / 60f;
    }

    /**
     * Fray: a line offset px from the path, wandering up to fray * out px more (out 0 the middle strand .. 1 the outermost),
     * swaying with t (s of music); strand k of the stroke seeded seed. The strands start together at the start
     */
    public static float[][] strand(float[] x, float[] y, int n, float offset, float fray, float out, long seed, int k, float t) {
        float[] d = new float[n];
        float[] a = fray > 0 && out > 0 ? AlcLab.arc(x, y, n) : null;
        double ph = (seed % 997) * 0.37;
        for (int i = 0; i < n; i++) {
            d[i] = offset;
            if (a != null) {
                double sway = 0.6 * Math.sin(a[i] / 70.0 + t * 1.3 + k * 1.7 + ph) + 0.4 * Math.sin(a[i] / 31.0 - t * 0.9 + k * 2.9 + ph * 2);
                d[i] += (float) (fray * out * sway * Math.min(1, a[i] / 80.0));
            }
        }
        float[] ox = new float[n], oy = new float[n];
        for (int i = 0; i < n; i++) {
            int j = Math.min(i + 1, n - 1), q = Math.max(0, i - 1);
            double ang = n < 2 ? 0 : Math.atan2(y[j] - y[q], x[j] - x[q]);
            ox[i] = (float) (x[i] - Math.sin(ang) * d[i]);
            oy[i] = (float) (y[i] + Math.cos(ang) * d[i]);
        }
        return new float[][]{ox, oy};
    }
}
