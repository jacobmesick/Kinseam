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
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.List;
import org.alchemy.core.AlcGraphParts.At;
import org.alchemy.core.AlcGraphParts.Marks;
import org.alchemy.core.AlcGraphParts.Path;
import org.alchemy.core.AlcGraphParts.Points;

/**
 * Kinseam: what the Circuit Trace brush is made of, as a node: a loose line laid down as straight traces, with parts and pads, that pump and shake with the music.
 */
final class AlcGraphCircuit extends AlcGraphLife.Living {

    static final String[] CORNERS = {"sharp", "cut", "round"}, ENDS = {"plain", "dot", "square", "ring"};
    /** the points of the Route are this far apart, in pixels */
    private static final float DENSE = 6;
    /** parallel traces of all lines together */
    private static final int MOST = 400;

    /** One line's trace, before the music moves it */
    private static final class Trace {

        Path of;
        AlcCircuit.Built built;
        List<Point2D.Double> corners;
        int[] ink;
        double widest;
        long id;
    }

    private List<Trace> traces = new ArrayList<Trace>();
    private Points corners = AlcGraphParts.NO_POINTS;
    private float kickEnv, hatEnv, pump = 1, dx, dy, side, was;
    private long shakes;
    private boolean drew = true;
    private long still;

    @Override
    boolean lives() {
        return on("pulse", "shake");
    }

    @Override
    Points pointsOn(String out) {
        return corners;
    }

    /** only the traces themselves pump and shake */
    @Override
    long stamp(String out) {
        if (drew) {
            still = stamp;
            drew = false;
        }
        return "o".equals(out) ? stamp : still;
    }

    private float random(float by) {
        return (AlcGraphParts.chance(run.ink.seed, shakes++) * 2 - 1) * by;
    }

    @Override
    boolean step(float dt) {
        drew |= stamp > own;
        kickEnv = (kick ? 1 : kickEnv) * (float) Math.exp(-dt * 7);
        hatEnv = (hat ? 1 : hatEnv) * (float) Math.exp(-dt * 14);
        boolean down = run.ink.down;
        float mul = down ? 1 : 1 + share("pulse") * (0.9f * kickEnv + 0.7f * bass);
        float amp = down ? 0 : share("shake") * (14 * kickEnv + 6 * hatEnv + 3 * Math.min(1, run.music.now("Highs")));
        if (Math.abs(mul - pump) < 0.01f && amp < 0.3f && was < 0.3f) {
            return false;
        }
        pump = mul;
        was = amp;
        dx = random(amp);
        dy = random(amp);
        side = random(amp * 0.6f);
        return true;
    }

    /** how hard the pen was pressed at each point; with a mouse, how slowly it was drawn */
    private float[] press(boolean pen) {
        AlcGraphParts.Ink k = run.ink;
        float[] p = new float[k.n];
        float speed = 0;
        for (int i = 0, to; i < k.n; i = to) {
            for (to = i + 1; to < k.n && k.ts[to] == k.ts[i]; to++) {
                // the points one move of the hand was filled in with all have its time
            }
            float far = 0;
            for (int j = Math.max(1, i); j < to; j++) {
                far += (float) Math.hypot(k.xs[j] - k.xs[j - 1], k.ys[j] - k.ys[j - 1]);
            }
            speed = i == 0 ? 0 : speed * 0.8f + far / Math.max(1, k.ts[i] - k.ts[i - 1]) * 0.2f;
            for (int j = i; j < to; j++) {
                p[j] = pen ? Math.min(1, k.raw[j] * k.raw[j]) : i == 0 ? 0.6f : Math.max(0, Math.min(1, 1 - speed / 3));
            }
        }
        return p;
    }

    private Trace trace(Path a, float[] press, boolean pads, float scale) {
        AlcCircuit geo = new AlcCircuit();
        geo.snap = Math.max(1, now("snap"));
        geo.minRun = Math.max(6, geo.snap * 0.6);
        geo.grid = now("grid");
        float by = share("press");
        At p = new At();
        int[] at = new int[a.n + 2];
        int found = 1;
        at[0] = a.ink[0];
        for (int i = 0; i < a.n; i++) {
            a.at(i, p);
            float f = press.length == 0 ? 0.6f : press[Math.max(0, Math.min(press.length - 1, a.ink[i]))];
            double w = Math.max(1, set("width").at(p) * a.thin(i) * (1 + by * (0.35f + 0.9f * f - 1)));
            if (i == 0) {
                geo.start(a.xs[0], a.ys[0], w);
            } else if (geo.add(a.xs[i], a.ys[i], w, pads && f > 0.75f)) {
                at[found++] = a.ink[i];
            }
        }
        at[found] = a.ink[a.n - 1];
        Trace t = new Trace();
        t.of = a;
        t.id = seed(a.id);
        t.corners = geo.polyline();
        t.ink = at;
        int runs = Math.max(1, t.corners.size() - 1);
        double[] w = new double[runs];
        for (int i = 0; i < runs; i++) {
            w[i] = geo.widthOf(i);
            t.widest = Math.max(t.widest, w[i]);
        }
        boolean[] hard = new boolean[t.corners.size()];
        for (int i = 0; i < hard.length && i < geo.pressed.size(); i++) {
            hard[i] = geo.pressed.get(i);
        }
        t.built = AlcCircuit.jogs(t.corners, w, hard, t.id, share("jogs"), scale, now("jogsize") / 50);
        return t;
    }

    /** the straight runs as a line, with points along them for what is drawn on it */
    private static Path route(Trace t) {
        List<Point2D.Double> c = t.corners;
        int n = 1;
        for (int i = 1; i < c.size(); i++) {
            n += Math.max(1, (int) Math.ceil(c.get(i).distance(c.get(i - 1)) / DENSE));
        }
        float[] x = new float[n], y = new float[n];
        int[] ink = new int[n];
        x[0] = (float) c.get(0).x;
        y[0] = (float) c.get(0).y;
        ink[0] = t.ink[0];
        int k = 1;
        for (int i = 1; i < c.size(); i++) {
            Point2D.Double a = c.get(i - 1), b = c.get(i);
            int m = Math.max(1, (int) Math.ceil(b.distance(a) / DENSE));
            for (int j = 1; j <= m; j++, k++) {
                double f = j / (double) m;
                x[k] = (float) (a.x + (b.x - a.x) * f);
                y[k] = (float) (a.y + (b.y - a.y) * f);
                ink[k] = (int) Math.round(t.ink[i - 1] + (t.ink[i] - t.ink[i - 1]) * f);
            }
        }
        return new Path(n, x, y, null, ink, t.of.id);
    }

    private void spots() {
        int n = 0;
        for (Trace t : traces) {
            n += t.corners.size();
        }
        float[] x = new float[n], y = new float[n], angle = new float[n], u = new float[n];
        int[] ink = new int[n];
        long[] id = new long[n];
        int k = 0;
        for (Trace t : traces) {
            int m = t.corners.size();
            for (int i = 0; i < m; i++, k++) {
                Point2D.Double c = t.corners.get(i), a = t.corners.get(Math.max(0, i - 1)), b = t.corners.get(i == 0 ? Math.min(1, m - 1) : i);
                x[k] = (float) c.x;
                y[k] = (float) c.y;
                angle[k] = (float) Math.atan2(b.y - a.y, b.x - a.x);
                u[k] = m < 2 ? 0.5f : i / (m - 1f);
                ink[k] = t.ink[i];
                id[k] = AlcGraphParts.mix(t.id, i);
            }
        }
        corners = new Points(n, x, y, angle, u, null, ink, id);
    }

    @Override
    void make() {
        float scale = Math.max(3, now("width"));
        boolean settled = settled(now("width"), now("press"), now("pads"), now("snap"), now("grid"), now("jogs"), now("jogsize"));
        if (fresh() || !settled) {
            boolean pen = false;
            for (int i = 0; run.ink.raw != null && !pen && i < run.ink.n; i++) {
                pen = run.ink.raw[i] < 1;
            }
            float[] press = press(pen);
            boolean pads = pen && set("pads").index(run.mid) == 1;
            List<Trace> all = new ArrayList<Trace>();
            for (Path a : from()) {
                if (a.n > 0) {
                    all.add(trace(a, press, pads, scale));
                }
            }
            traces = all;
            paths = new Path[all.size()];
            for (int i = 0; i < paths.length; i++) {
                paths[i] = route(all.get(i));
            }
            spots();
        }
        int lines = Math.max(1, Math.min(Math.round(now("lines")), Math.max(1, MOST / Math.max(1, traces.size()))));
        marks = new Traces(traces, lines, scale);
        cost = marks.count() * 40 + 1;
    }

    private final class Traces extends Marks {

        private final List<Trace> of;
        private final int lines, corner = AlcGraphCircuit.this.set("corners").index(run.mid), pad = AlcGraphCircuit.this.set("ends").index(run.mid);
        private final float scale, gap = now("gap"), cuts = share("cuts"), parts = now("parts") / 20, mul = pump, x = dx, y = dy, off = side;

        Traces(List<Trace> of, int lines, float scale) {
            this.of = of;
            this.lines = lines;
            this.scale = scale;
        }

        @Override
        int count() {
            return of.size() * lines;
        }

        /** the traces of a bundle take turns */
        @Override
        int row(int i) {
            return i % lines;
        }

        @Override
        void at(int i, At p) {
            Trace t = of.get(i / lines);
            t.of.at(t.of.n / 2, p);
            p.u = lines < 2 ? 0 : i % lines / (lines - 1f);
            p.k = p.m = i;
            p.id = AlcGraphParts.mix(t.id, i % lines);
        }

        @Override
        int draw(int i, GeneralPath out) {
            Trace t = of.get(i / lines);
            int k = i % lines;
            double[] w = t.built.w.clone();
            for (int j = 0; j < w.length; j++) {
                w[j] *= mul;
            }
            // shaken sideways, so that every run keeps its direction
            List<Point2D.Double> line = AlcCircuit.offset(t.built.pts, (k - (lines - 1) / 2.0) * (t.widest + gap) + off * (k % 2 == 0 ? 1 : -0.6));
            if (x != 0 || y != 0) {
                List<Point2D.Double> to = new ArrayList<Point2D.Double>(line.size());
                for (Point2D.Double p : line) {
                    to.add(new Point2D.Double(p.x + x, p.y + y));
                }
                line = to;
            }
            GeneralPath g = AlcCircuit.outline(line, w, t.built.hard, corner, pad, 2.2, t.id + k * 131L, cuts, scale);
            AlcCircuit.bits(g, line, w, t.id + k * 977L, parts, scale);
            out.append(g, false);
            return line.size() * 12;
        }
    }
}
