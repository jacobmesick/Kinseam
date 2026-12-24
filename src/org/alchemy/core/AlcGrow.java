/*
 * Kinseam - Grow: branches that grow out of a stroke (Brush Lab's grow layer).
 * When the stroke is drawn a tree of branches is planned from its points and a seed: each
 * branch a polyline with a width, a depth, its parent and the time it starts on a growth clock
 * (in px grown). The clock then reveals it. Six forms, each its own planning rule:
 * needles (a 60-degree lattice), roots (they wander, pulled one way), threads (fine, branching,
 * seeking other strokes), bolts (jagged forks), traces (runs at 0, 45 and 90 degrees with
 * doglegs and pads) and cracks (a jagged seam along the stroke, with side cracks).
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public final class AlcGrow {

    public static final String[] FORMS = {"needles", "roots", "threads", "bolts", "traces", "cracks"};
    public static final String[] TOWARDS = {"out", "down", "up", "along", "any"};
    /** most branches one layer of one stroke plans */
    public static final int CAP = 2000;
    /** px between a branch's points */
    public static final float STEP = 5;
    private static final double SIXTY = Math.PI / 3, FORTY_FIVE = Math.PI / 4;

    /** one branch, planned in full */
    public static final class Branch {

        public float[] xs, ys;
        /** points used, its length (px), base width, where it starts on the growth clock */
        public int n;
        public float len, width, start;
        public int depth, parent;
        /** 0..1, a branch's own place on the layer's gradient */
        public float shade;
        /** a round end: a trace's pad, or where a thread joined another stroke */
        public boolean node;

        void add(double x, double y) {
            if (n == xs.length) {
                xs = java.util.Arrays.copyOf(xs, n * 2);
                ys = java.util.Arrays.copyOf(ys, n * 2);
            }
            if (n > 0) {
                len += (float) Math.hypot(x - xs[n - 1], y - ys[n - 1]);
            }
            xs[n] = (float) x;
            ys[n] = (float) y;
            n++;
        }

        Branch(int depth, int parent, float width, float start, float shade) {
            xs = new float[16];
            ys = new float[16];
            this.depth = depth;
            this.parent = parent;
            this.width = width;
            this.start = start;
            this.shade = shade;
        }
    }

    /** what a layer asks for */
    public static final class Params {

        public String form = "roots", toward = "out";
        /** seeds per 100 px of stroke; the longest branch (px); levels of branching */
        public float seeds = 4, length = 120;
        public int branches = 2;
        /** degrees branches leave at; how much they meander (0..100); base width px; how fine the tips get (0..100) */
        public float spread = 40, wander = 30, width = 3, fine = 85;
        /** threads: how far a tip senses another stroke (px), and where the other strokes are */
        public float seek;
        public float[] targetX, targetY;
        public int targets;
        public long seed = 1;
    }

    private AlcGrow() {
    }

    /** Plan the branches for a stroke of n points */
    public static List<Branch> plan(float[] xs, float[] ys, int n, Params p) {
        List<Branch> out = new ArrayList<Branch>();
        if (n < 1) {
            return out;
        }
        Random r = new Random(p.seed * 0x9E3779B97F4A7C15L + 17);
        String form = indexOf(FORMS, p.form) >= 0 ? p.form : "roots";
        float[] arc = new float[n];
        for (int i = 1; i < n; i++) {
            arc[i] = arc[i - 1] + (float) Math.hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1]);
        }
        float total = arc[n - 1];
        Seeker seek = "threads".equals(form) && p.seek > 0 && p.targets > 0 ? new Seeker(p) : null;
        if ("cracks".equals(form)) {
            cracks(out, r, xs, ys, n, arc, p);
            return out;
        }
        int count = Math.max(1, Math.round(total / 100f * Math.max(0.1f, p.seeds)));
        for (int k = 0; k < count && out.size() < CAP; k++) {
            float at = count == 1 ? total / 2 : total * (k + 0.5f) / count + (r.nextFloat() - 0.5f) * total / count * 0.5f;
            at = Math.max(0, Math.min(total, at));
            int i = index(arc, n, at);
            double tx = n < 2 ? 1 : xs[Math.min(n - 1, i + 1)] - xs[Math.max(0, i - 1)];
            double ty = n < 2 ? 0 : ys[Math.min(n - 1, i + 1)] - ys[Math.max(0, i - 1)];
            double tangent = Math.atan2(ty, tx);
            int side = (k % 2 == 0) ? 1 : -1;
            double[] heads = heads(form, p.toward, tangent, side, r);
            float start = r.nextFloat() * p.length * 0.25f;
            for (double a : heads) {
                float len = p.length * (0.7f + r.nextFloat() * 0.3f);
                grow(out, r, form, xs[i], ys[i], a, len, p.width, 0, -1, start, p, seek);
            }
        }
        return out;
    }

    /** the directions a seed's first branches start in */
    private static double[] heads(String form, String toward, double tangent, int side, Random r) {
        double a;
        if ("down".equals(toward)) {
            a = Math.PI / 2;
        } else if ("up".equals(toward)) {
            a = -Math.PI / 2;
        } else if ("along".equals(toward)) {
            a = tangent;
        } else if ("any".equals(toward)) {
            a = r.nextDouble() * Math.PI * 2;
        } else {
            a = tangent + side * Math.PI / 2;
        }
        if ("needles".equals(form) && "out".equals(toward)) {
            return new double[]{tangent + Math.PI / 2, tangent - Math.PI / 2};   // frost: to either side
        }
        return new double[]{a};
    }

    private static void grow(List<Branch> out, Random r, String form, double x, double y, double angle, float len,
            float width, int depth, int parent, float start, Params p, Seeker seek) {
        if (out.size() >= CAP || len < STEP * 2 || width <= 0.05f) {
            return;
        }
        Branch b = new Branch(depth, parent, width, start, r.nextFloat());
        int me = out.size();
        out.add(b);
        double wander = Math.max(0, p.wander) / 100.0;
        double pull = 0;
        double home = angle;
        if (!"any".equals(p.toward) && !"out".equals(p.toward) && !"along".equals(p.toward)) {
            home = "down".equals(p.toward) ? Math.PI / 2 : -Math.PI / 2;
            pull = depth == 0 ? 0.07 : 0.035;   // side branches spread wider before they turn
        }
        double a = angle;
        b.add(x, y);
        float[] dirs = null;   // per point, for branching
        List<Float> ang = new ArrayList<Float>();
        ang.add((float) a);
        if ("needles".equals(form)) {
            a = Math.round(a / SIXTY) * SIXTY + (r.nextDouble() - 0.5) * 0.16 * wander;
            int steps = Math.max(2, Math.round(len / STEP));
            for (int i = 1; i <= steps; i++) {
                b.add(x + Math.cos(a) * len * i / steps, y + Math.sin(a) * len * i / steps);
                ang.add((float) a);
            }
        } else if ("bolts".equals(form)) {
            double px = x, py = y, gone = 0;
            while (gone < len) {
                double seg = Math.min(len - gone, 8 + r.nextDouble() * 18);
                double turn = (r.nextDouble() - 0.5) * (0.5 + wander * 1.6);
                double d = a + turn;
                px += Math.cos(d) * seg;
                py += Math.sin(d) * seg;
                gone += seg;
                a += (home - a) * pull * 4 + turn * 0.15;
                b.add(px, py);
                ang.add((float) a);
            }
        } else if ("traces".equals(form)) {
            a = Math.round(a / FORTY_FIVE) * FORTY_FIVE;
            double px = x, py = y, gone = 0;
            while (gone < len) {
                double run = Math.min(len - gone, 20 + r.nextDouble() * 40);
                int steps = Math.max(1, (int) Math.round(run / STEP));
                for (int i = 1; i <= steps; i++) {
                    px += Math.cos(a) * run / steps;
                    py += Math.sin(a) * run / steps;
                    b.add(px, py);
                    ang.add((float) a);
                }
                gone += run;
                if (r.nextDouble() < 0.2 + wander * 0.6) {
                    a += (r.nextBoolean() ? 1 : -1) * FORTY_FIVE;   // a dogleg
                }
            }
            b.node = true;   // a pad at the end
        } else {
            // roots and threads: they wander as they go, pulled towards Toward
            boolean threads = "threads".equals(form);
            int steps = Math.max(2, Math.round(len / STEP));
            double px = x, py = y;
            double jig = (threads ? 0.32 : 0.22) * (0.2 + wander * 1.6);
            for (int i = 1; i <= steps; i++) {
                a += r.nextGaussian() * jig;
                if (pull > 0) {
                    a += Math.atan2(Math.sin(home - a), Math.cos(home - a)) * pull;
                }
                if (seek != null) {
                    float[] t = seek.near(px, py, p.seek);
                    if (t != null) {
                        double want = Math.atan2(t[1] - py, t[0] - px);
                        a += Math.atan2(Math.sin(want - a), Math.cos(want - a)) * 0.35;
                        if (Math.hypot(t[0] - px, t[1] - py) < STEP * 1.2) {
                            b.add(t[0], t[1]);
                            ang.add((float) a);
                            b.node = true;   // joined the other stroke
                            break;
                        }
                    }
                }
                px += Math.cos(a) * STEP;
                py += Math.sin(a) * STEP;
                b.add(px, py);
                ang.add((float) a);
            }
        }
        if (depth >= p.branches || b.n < 4) {
            return;
        }
        // its branches: where along it, which side, how long, how thick
        boolean pairs = "needles".equals(form);
        int count;
        if (pairs) {
            count = depth == 0 ? 2 : 1;
        } else if ("threads".equals(form)) {
            count = depth == 0 ? 2 + r.nextInt(3) : 1 + r.nextInt(3);
        } else if ("bolts".equals(form)) {
            count = r.nextDouble() < 0.8 ? 1 + r.nextInt(2) : 0;
        } else {
            count = depth == 0 ? 1 + r.nextInt(3) : r.nextInt(3);
        }
        double spread = Math.toRadians(Math.max(5, Math.min(90, p.spread)));
        for (int k = 0; k < count && out.size() < CAP; k++) {
            float f = pairs ? (depth == 0 ? (k == 0 ? 0.3f : 0.6f) + r.nextFloat() * 0.1f : 0.4f + r.nextFloat() * 0.15f)
                    : 0.15f + r.nextFloat() * 0.65f;
            int i = Math.max(1, Math.min(b.n - 2, Math.round(f * (b.n - 1))));
            float along = b.len * i / (b.n - 1);
            double base = ang.get(Math.min(ang.size() - 1, i));
            float cw = width * (pairs ? 0.62f : (1 - 0.8f * f) * 0.7f);
            float cl = pairs ? len * (0.62f - 0.35f * f) * (0.75f + r.nextFloat() * 0.35f)
                    : (b.len - along) * (0.45f + r.nextFloat() * 0.3f);
            if ("bolts".equals(form)) {
                cl = len * (0.3f + r.nextFloat() * 0.3f);
                cw = width * 0.6f;
            }
            for (int side = -1; side <= 1; side += 2) {
                if (!pairs && side == -1 && r.nextBoolean()) {
                    continue;   // one side only, either
                }
                if (!pairs && side == 1 && k % 2 == 1 && r.nextBoolean()) {
                    continue;
                }
                double sa = base + side * spread * (pairs ? 1 : 0.6 + r.nextDouble() * 0.6);
                if ("traces".equals(form)) {
                    sa = base + side * (spread > FORTY_FIVE * 1.5 ? Math.PI / 2 : FORTY_FIVE);
                }
                grow(out, r, form, b.xs[i], b.ys[i], sa, cl, cw, depth + 1, me, start + along, p, seek);
                if (!pairs) {
                    break;
                }
            }
        }
    }

    /** cracks: a jagged seam along the stroke itself, and side cracks off it */
    private static void cracks(List<Branch> out, Random r, float[] xs, float[] ys, int n, float[] arc, Params p) {
        float total = arc[n - 1];
        double jag = 1 + Math.max(0, p.wander) / 100.0 * 14;
        Branch seam = new Branch(0, -1, p.width, 0, r.nextFloat());
        out.add(seam);
        List<Float> ang = new ArrayList<Float>();
        float step = 10;
        for (float at = 0; at <= total + 0.01f; at += step) {
            int i = index(arc, n, at);
            int j = Math.min(n - 1, i + 1);
            double t = arc[j] > arc[i] ? (at - arc[i]) / (arc[j] - arc[i]) : 0;
            double x = xs[i] + (xs[j] - xs[i]) * t, y = ys[i] + (ys[j] - ys[i]) * t;
            double tx = xs[j] - xs[Math.max(0, i - 1)], ty = ys[j] - ys[Math.max(0, i - 1)];
            double d = Math.max(1e-6, Math.hypot(tx, ty));
            double off = at <= 0 || at >= total ? 0 : (r.nextDouble() - 0.5) * 2 * jag;
            seam.add(x - ty / d * off, y + tx / d * off);
            ang.add((float) Math.atan2(ty, tx));
        }
        if (seam.n < 2 || p.branches <= 0) {
            return;
        }
        int count = Math.max(1, Math.round(total / 100f * Math.max(0.1f, p.seeds)));
        double spread = Math.toRadians(Math.max(5, Math.min(90, p.spread)));
        for (int k = 0; k < count && out.size() < CAP; k++) {
            int i = 1 + r.nextInt(Math.max(1, seam.n - 2));
            double base = ang.get(Math.min(ang.size() - 1, i));
            double a = base + (r.nextBoolean() ? 1 : -1) * spread * (0.6 + r.nextDouble() * 0.6);
            float len = p.length * (0.2f + r.nextFloat() * 0.4f);
            float along = seam.len * i / (seam.n - 1);
            Params q = new Params();
            q.toward = "any";
            q.wander = p.wander;
            q.branches = p.branches - 1;
            q.spread = p.spread;
            q.length = len;
            grow(out, r, "bolts", seam.xs[i], seam.ys[i], a, len, p.width * 0.55f, 1, 0, along, q, null);
        }
    }

    /** where on the growth clock the whole plan is grown */
    public static float total(List<Branch> plan) {
        float t = 0;
        for (Branch b : plan) {
            t = Math.max(t, b.start + b.len);
        }
        return t;
    }

    /** how much of the branch is grown when the clock reads clock px */
    public static float grown(Branch b, float clock) {
        return Math.max(0, Math.min(b.len, clock - b.start));
    }

    /** half its width at s px along: Fine 0 keeps its width, 100 ends in a point */
    public static float half(Branch b, float s, float fine) {
        float f = b.len <= 0 ? 0 : Math.max(0, Math.min(1, s / b.len));
        return b.width / 2 * (1 - Math.max(0, Math.min(100, fine)) / 100f * 0.9f * f);
    }

    /** Add the grown part of the branch, tapered, to the path (and its node once it is full grown). False if none */
    public static boolean outline(Branch b, float clock, float fine, GeneralPath into) {
        float g = grown(b, clock);
        if (g <= 0 || b.n < 2) {
            return false;
        }
        band(b, 0, g, fine, 1, into);
        if (b.node && g >= b.len - 0.01f) {
            float rad = Math.max(1, b.width * 0.9f);
            into.append(new Ellipse2D.Float(b.xs[b.n - 1] - rad, b.ys[b.n - 1] - rad, rad * 2, rad * 2), false);
        }
        return true;
    }

    /** Add the stretch from s0 to s1 px along it, scale x its width, to the path. False if empty */
    public static boolean band(Branch b, float s0, float s1, float fine, float scale, GeneralPath into) {
        s0 = Math.max(0, s0);
        s1 = Math.min(b.len, s1);
        if (s1 <= s0 || b.n < 2) {
            return false;
        }
        int k = Math.max(1, (int) Math.ceil((s1 - s0) / STEP));
        float[] x = new float[k + 1], y = new float[k + 1], nx = new float[k + 1], ny = new float[k + 1], w = new float[k + 1];
        for (int i = 0; i <= k; i++) {
            float s = s0 + (s1 - s0) * i / k;
            at(b, s, x, y, nx, ny, i);
            w[i] = half(b, s, fine) * scale;
        }
        into.moveTo(x[0] + nx[0] * w[0], y[0] + ny[0] * w[0]);
        for (int i = 1; i <= k; i++) {
            into.lineTo(x[i] + nx[i] * w[i], y[i] + ny[i] * w[i]);
        }
        for (int i = k; i >= 0; i--) {
            into.lineTo(x[i] - nx[i] * w[i], y[i] - ny[i] * w[i]);
        }
        into.closePath();
        return true;
    }

    /** the point s px along the branch, and its normal */
    private static void at(Branch b, float s, float[] x, float[] y, float[] nx, float[] ny, int o) {
        float gone = 0;
        int i = 0;
        for (; i < b.n - 2; i++) {
            float d = (float) Math.hypot(b.xs[i + 1] - b.xs[i], b.ys[i + 1] - b.ys[i]);
            if (gone + d >= s) {
                break;
            }
            gone += d;
        }
        float dx = b.xs[i + 1] - b.xs[i], dy = b.ys[i + 1] - b.ys[i];
        float d = (float) Math.max(1e-6, Math.hypot(dx, dy));
        float t = Math.max(0, Math.min(1, (s - gone) / d));
        x[o] = b.xs[i] + dx * t;
        y[o] = b.ys[i] + dy * t;
        nx[o] = -dy / d;
        ny[o] = dx / d;
    }

    private static int index(float[] arc, int n, float at) {
        int i = 0;
        while (i < n - 2 && arc[i + 1] < at) {
            i++;
        }
        return i;
    }

    static int indexOf(String[] a, String v) {
        for (int i = 0; i < a.length; i++) {
            if (a[i].equals(v)) {
                return i;
            }
        }
        return -1;
    }

    /** threads: the other strokes' points, in a grid, to find the nearest quickly */
    private static final class Seeker {

        final float cell;
        final java.util.HashMap<Long, List<float[]>> grid = new java.util.HashMap<Long, List<float[]>>();

        Seeker(Params p) {
            cell = Math.max(8, p.seek);
            for (int i = 0; i < p.targets; i++) {
                long key = key((int) Math.floor(p.targetX[i] / cell), (int) Math.floor(p.targetY[i] / cell));
                List<float[]> l = grid.get(key);
                if (l == null) {
                    grid.put(key, l = new ArrayList<float[]>());
                }
                l.add(new float[]{p.targetX[i], p.targetY[i]});
            }
        }

        static long key(int gx, int gy) {
            return ((long) gx << 32) ^ (gy & 0xffffffffL);
        }

        float[] near(double x, double y, float within) {
            int gx = (int) Math.floor(x / cell), gy = (int) Math.floor(y / cell);
            float[] best = null;
            double bd = within;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    List<float[]> l = grid.get(key(gx + dx, gy + dy));
                    if (l == null) {
                        continue;
                    }
                    for (float[] q : l) {
                        double d = Math.hypot(q[0] - x, q[1] - y);
                        if (d < bd) {
                            bd = d;
                            best = q;
                        }
                    }
                }
            }
            return best;
        }
    }
}
