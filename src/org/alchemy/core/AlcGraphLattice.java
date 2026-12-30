/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.alchemy.core.AlcGraphParts.At;
import org.alchemy.core.AlcGraphParts.Marks;
import org.alchemy.core.AlcGraphParts.Path;
import org.alchemy.core.AlcGraphParts.Points;

/**
 * Kinseam: the Harmonic Lattice brush as a node. A band of lattice points along the path, joined by strings. Each string
 * swings in a standing wave: the note says in how many humps, a kick plucks those along the grid and a snare those across.
 * The strings, the points, their sparkles and the places of the points are outputs of their own.
 */
final class AlcGraphLattice extends AlcGraphLife.Living {

    private static final int MAX_NODES = 900, BANDS = 8;
    /** px between places looked at along the path; px of path for the colours to run there and back */
    private static final float SAMPLE = 3, BAND = 480;
    /** a pluck runs along at this speed, px/s, and dies away in this time, ms */
    private static final double SPEED = 1500, TAU = 380;
    /** how much the strings hum with no music; how fast things move in silence */
    private static final double IDLE = 0.08, QUIET = 0.06;
    /** a string that swings less than this is drawn straight, px */
    private static final double STILL = 0.3;
    private static final double R3 = Math.sqrt(3);
    private static final int[][] TRIANGLES = {{1, 0}, {0, 1}, {-1, 1}}, SQUARES = {{1, 0}, {0, 1}};

    private static final class Knot {

        final int i, j;
        float x, y, s, u, spark;
        /** how near the path is, squared, and does its width reach this far? */
        float near = Float.MAX_VALUE;
        boolean in;
        int ink, path, at;

        Knot(int i, int j) {
            this.i = i;
            this.j = j;
        }
    }

    private List<Knot> knots = new ArrayList<Knot>();
    /** the strings: which knots each joins, which way it runs, its place along the path, its own time, its colour */
    private int[] from = new int[0], to = from, way = from, band = from;
    private float[] along = new float[0], phase = along;
    private Path[] was = AlcGraphParts.NO_PATHS;
    private Random luck;
    private double hum, flow, harmonic = 1, calm = 1, quietFor, levelEnv, bassEnv;
    private long kickAt = -1, snareAt = -1, placed;
    private Strings strings;
    private One dots, sparks;

    @Override
    boolean lives() {
        return true;
    }

    @Override
    long stamp(String out) {
        return "places".equals(out) ? placed : stamp;
    }

    @Override
    Marks marks(String out) {
        return "dots".equals(out) ? dots : "sparks".equals(out) ? sparks : strings;
    }

    @Override
    boolean step(float dt) {
        if (stamp > own) {
            placed = stamp;   // something that reaches it changed
        }
        double fall = Math.exp(-dt * 4);
        levelEnv = Math.max(level, levelEnv * fall);
        bassEnv = Math.max(bass, bassEnv * fall);
        kickAt = kick ? run.now : kickAt;
        snareAt = snare ? run.now : snareAt;
        quietFor = level >= 0.01f ? 0 : quietFor + dt;
        calm += ((quietFor > 1 ? QUIET : 1) - calm) * Math.min(1, dt * 2);
        double top = Math.max(1, now("harmonics"));
        harmonic += (1 + Math.max(0, Math.min(1, run.music.note())) * (top - 1) - harmonic) * Math.min(1, dt * 4);
        hum += dt * (0.3 + 3 * share("hum")) * calm;
        flow += dt * share("drift") * 0.15 * calm;
        float fade = (float) Math.exp(-dt / 0.15);
        for (Knot k : knots) {
            k.spark *= fade;
        }
        if (hat && !knots.isEmpty()) {
            luck = luck == null ? new Random(seed(1)) : luck;
            for (int i = Math.max(1, Math.round(knots.size() * 0.04f)); i > 0; i--) {
                knots.get(luck.nextInt(knots.size())).spark = 1;
            }
        }
        return true;   // the strings always hum a little
    }

    // ---------------------------------------------------------------- the lattice

    private void plan(Path[] in, float size, boolean squares) {
        Map<Long, Knot> all = new HashMap<Long, Knot>();
        List<Knot> order = new ArrayList<Knot>();
        AlcGraphNodes.Val wide = set("width");
        float ox = 0, oy = 0;
        int max = (int) (MAX_NODES * run.longest);
        At p = new At();
        trimmed = 0;
        for (int l = 0; l < in.length; l++) {
            Path a = in[l];
            float next = 0, done = 0;
            for (int i = 0; i < a.n; i++) {
                float dx = i == 0 ? 0 : a.xs[i] - a.xs[i - 1], dy = i == 0 ? 0 : a.ys[i] - a.ys[i - 1], d = (float) Math.sqrt(dx * dx + dy * dy);
                if (l == 0 && i == 0) {
                    ox = a.xs[0];   // the first point drawn is on the lattice
                    oy = a.ys[0];
                }
                if (next > done + d) {
                    done += d;
                    continue;
                }
                a.at(i, p);
                float half = Math.max(0, wide.at(p)) / 2;
                for (; next <= done + d; next += SAMPLE) {
                    float t = d > 0 ? (next - done) / d : 1, x = i == 0 ? a.xs[0] : a.xs[i - 1] + dx * t, y = i == 0 ? a.ys[0] : a.ys[i - 1] + dy * t;
                    reach(all, order, size, squares, ox, oy, x, y, half, next, i, l);
                }
                done += d;
            }
        }
        Map<Long, Knot> had = new HashMap<Long, Knot>();
        for (Knot k : knots) {
            had.put(key(k.i, k.j), k);
        }
        knots = new ArrayList<Knot>();
        for (Knot k : order) {
            if (k.in && knots.size() < max) {
                k.at = knots.size();
                k.u = in[k.path].len > 0 ? Math.min(1, k.s / in[k.path].len) : 0.5f;
                Knot o = had.get(key(k.i, k.j));
                k.spark = o == null ? 0 : o.spark;
                knots.add(k);
            } else if (k.in) {
                trimmed = max;
                k.in = false;
            }
        }
        int[][] ways = squares ? SQUARES : TRIANGLES;
        int n = 0;
        from = new int[knots.size() * ways.length];
        to = new int[from.length];
        way = new int[from.length];
        band = new int[from.length];
        along = new float[from.length];
        phase = new float[from.length];
        long seed = seed(0);
        for (Knot k : knots) {
            for (int w = 0; w < ways.length; w++) {
                Knot o = all.get(key(k.i + ways[w][0], k.j + ways[w][1]));
                if (o != null && o.in) {
                    from[n] = k.at;
                    to[n] = o.at;
                    way[n] = w;
                    along[n] = (k.s + o.s) / 2;
                    float c = along[n] / (BAND * run.ink.scale);
                    band[n] = Math.min(BANDS - 1, (int) ((c - Math.floor(c)) * BANDS));
                    phase[n++] = AlcGraphParts.chance(seed, key(k.i, k.j) * 3 + w) * 6.2832f;
                }
            }
        }
        from = Arrays.copyOf(from, n);
        points = places();
        cost += n / 8;
    }

    /** the lattice points round one place on the path: each belongs to the place nearest to it */
    private static void reach(Map<Long, Knot> all, List<Knot> order, float size, boolean squares, float ox, float oy, float x, float y, float half, float s, int ink, int path) {
        double high = squares ? size : size * R3 / 2;
        float far = Math.max(half, size * 2);   // (further than it reaches: a wider place further on must not take what is nearest here)
        int j0 = (int) Math.ceil((y - far - oy) / high), j1 = (int) Math.floor((y + far - oy) / high);
        for (int j = j0; j <= j1; j++) {
            double shift = squares ? 0 : j * size / 2.0;
            int i0 = (int) Math.ceil((x - far - ox - shift) / size), i1 = (int) Math.floor((x + far - ox - shift) / size);
            for (int i = i0; i <= i1; i++) {
                float kx = (float) (ox + i * size + shift), ky = (float) (oy + j * high), dx = kx - x, dy = ky - y, d = dx * dx + dy * dy;
                if (d > far * far) {
                    continue;
                }
                Knot k = all.get(key(i, j));
                if (k == null) {
                    k = new Knot(i, j);
                    k.x = kx;
                    k.y = ky;
                    all.put(key(i, j), k);
                    order.add(k);
                }
                if (d < k.near) {
                    k.near = d;
                    k.in = d <= half * half;
                    k.s = s;
                    k.ink = ink;
                    k.path = path;
                }
            }
        }
    }

    private static long key(int i, int j) {
        return (long) i << 32 ^ j & 0xffffffffL;
    }

    private Points places() {
        int n = knots.size();
        float[] x = new float[n], y = new float[n], u = new float[n];
        int[] ink = new int[n];
        long[] id = new long[n];
        for (int i = 0; i < n; i++) {
            Knot k = knots.get(i);
            x[i] = k.x;
            y[i] = k.y;
            u[i] = k.u;
            ink[i] = was[k.path].ink[k.ink];
            id[i] = AlcGraphParts.mix(salt, key(k.i, k.j));
        }
        return new Points(n, x, y, new float[n], u, null, ink, id);
    }

    @Override
    void make() {
        Path[] in = flowed();
        cost = 1;
        float size = Math.max(4, now("size"));
        boolean squares = "squares".equals(set("grid").choice(run.mid)), same = in.length == was.length & settled(size, squares ? 1 : 0, now("width"));
        for (int i = 0; same && i < in.length; i++) {
            same = in[i] == was[i];
        }
        if (!same) {
            was = in;
            plan(in, size, squares);
        }
        double react = share("react"), pluck = share("pluck"), rate = 2 * Math.PI * hum * (1 + 0.35 * (harmonic - 1));
        int k = Math.min(20, 3 * (int) Math.ceil(harmonic) + 3);
        float[] shape = new float[k + 1], swing = new float[from.length];
        for (int q = 0; q <= k; q++) {
            shape[q] = (float) mode(q / (double) k, harmonic);
        }
        for (int e = 0; e < from.length; e++) {
            double p = pluck(run.now, way[e] == 0 ? kickAt : snareAt, along[e]);
            swing[e] = (float) (size * 0.3 * Math.min(1.2, IDLE + react * (0.45 * levelEnv + 0.9 * pluck * p)) * Math.cos(rate + phase[e]));
        }
        strings = new Strings(shape, swing, Math.max(0.1f, now("thickness")) / 2, (float) (flow - Math.floor(flow)), 1);
        double r = share("points") * size * 0.14 * (1 + 0.6 * bassEnv * react);
        GeneralPath d = new GeneralPath(GeneralPath.WIND_NON_ZERO), s = new GeneralPath(GeneralPath.WIND_NON_ZERO);
        if (r > 0.2) {
            for (Knot n : knots) {
                d.append(new Ellipse2D.Double(n.x - r, n.y - r, 2 * r, 2 * r), false);
                if (n.spark > 0.05f) {
                    double b = r * (1 + 0.7 * n.spark);
                    s.append(new Ellipse2D.Double(n.x - b, n.y - b, 2 * b, 2 * b), false);
                }
            }
        }
        dots = new One(d, strings.place(BANDS / 2));
        sparks = new One(s, strings.place(0));
        marks = strings;
        cost += from.length / 8;
    }

    /** a string's standing wave at t, 0..1 along it. Between two whole harmonics the waves blend */
    static double mode(double t, double n) {
        int n0 = (int) Math.floor(n);
        double f = n - n0, a = Math.sin(n0 * Math.PI * t);
        return f < 1e-9 ? a : (1 - f) * a + f * Math.sin((n0 + 1) * Math.PI * t);
    }

    private static double pluck(long now, long at, float s) {
        double t = now - at - s / SPEED * 1000;
        return at < 0 || t < 0 ? 0 : Math.exp(-t / TAU);
    }

    /** The strings, all as one mark, or (for a colour that runs along) in bands of colour, there and back along the path */
    private final class Strings extends Marks {

        private final float[] shape, swing;
        private final float half, flow;
        private final int bands;

        Strings(float[] shape, float[] swing, float half, float flow, int bands) {
            this.shape = shape;
            this.swing = swing;
            this.half = half;
            this.flow = flow;
            this.bands = bands;
        }

        /** a band's place in the colours: there and back again, and drifting */
        float place(int b) {
            float f = b / (float) BANDS - flow;
            f = 1 - Math.abs(2 * (f - (float) Math.floor(f)) - 1);
            return f * f * (3 - 2 * f);
        }

        @Override
        int count() {
            return bands;
        }

        @Override
        void at(int i, At p) {
            AlcGraphParts.copy(run.mid, p);
            p.u = bands < 2 ? 0.5f : place(i);
            p.shade = (i + 0.5f) / bands;
            p.id = AlcGraphParts.mix(salt, i);
            p.m = i;
        }

        @Override
        Marks cut(int steps) {
            return bands > 1 ? this : new Strings(shape, swing, half, flow, BANDS);
        }

        @Override
        int draw(int i, GeneralPath out) {
            int points = 0;
            for (int e = 0; e < from.length; e++) {
                if (bands < 2 || band[e] == i) {
                    points += string(out, knots.get(from[e]), knots.get(to[e]), swing[e]);
                }
            }
            return points;
        }

        private int string(GeneralPath g, Knot a, Knot b, float amp) {
            float dx = b.x - a.x, dy = b.y - a.y, len = (float) Math.sqrt(dx * dx + dy * dy), nx = -dy / len, ny = dx / len;
            if (Math.abs(amp) < STILL) {
                g.moveTo(a.x + nx * half, a.y + ny * half);
                g.lineTo(b.x + nx * half, b.y + ny * half);
                g.lineTo(b.x - nx * half, b.y - ny * half);
                g.lineTo(a.x - nx * half, a.y - ny * half);
                g.closePath();
                return 5;
            }
            int k = shape.length - 1;
            g.moveTo(a.x + nx * half, a.y + ny * half);
            for (int q = 1; q <= k; q++) {
                float t = q / (float) k, o = amp * shape[q] + half;
                g.lineTo(a.x + dx * t + nx * o, a.y + dy * t + ny * o);
            }
            for (int q = k; q >= 0; q--) {
                float t = q / (float) k, o = amp * shape[q] - half;
                g.lineTo(a.x + dx * t + nx * o, a.y + dy * t + ny * o);
            }
            g.closePath();
            return 2 * k + 3;
        }
    }

    /** All the points, or all the sparkles, as one mark */
    private final class One extends Marks {

        private final GeneralPath path;
        private final float u;

        One(GeneralPath path, float u) {
            this.path = path;
            this.u = u;
        }

        @Override
        int count() {
            return path.getCurrentPoint() == null ? 0 : 1;
        }

        @Override
        void at(int i, At p) {
            AlcGraphParts.copy(run.mid, p);
            p.u = u;
            p.id = salt;
        }

        @Override
        int draw(int i, GeneralPath out) {
            out.append(path, false);
            return knots.size() * 13;
        }
    }
}
