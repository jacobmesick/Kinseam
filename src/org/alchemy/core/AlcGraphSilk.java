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
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import org.alchemy.core.AlcGraphParts.At;
import org.alchemy.core.AlcGraphParts.Marks;
import org.alchemy.core.AlcGraphParts.Path;

/**
 * Kinseam: what the Silk Ribbon brush is made of, as a node: a ribbon of fine strands that sway along the line, with colour flowing down them.
 * Strands of nearly the same colour share a shape, cut into pieces that each blend into the next.
 */
final class AlcGraphSilk extends AlcGraphLife.Living {

    private static final float SPINE = 8, PIECE = 32, LINE = 1.3f, QUIET = 0.06f;
    /** rounds of the colours along a strand; the shapes one stroke may have, and all of them; the strands all of them may draw */
    private static final float ROUNDS = 1.6f;
    private static final int SHAPES = 60, PIECES = 12, ALL_SHAPES = 480, ALL_STRANDS = 180, COLOURS = 64;

    /** One line's strands */
    private static final class Ribbon {

        Path of;
        int m, n;
        float[] x, y, nx, ny, wide;
        int[] ink;
        double[] chance, stray, phase, rate;
        float[] spark;
        long id;
    }

    private List<Ribbon> ribbons = new ArrayList<Ribbon>();
    private float sway, flowed, kicked, bassEnv, change, quiet = 1, silent;
    private int strokes = 1, hatsDue;
    private float fade = 1;
    private long flares;

    @Override
    void begin(AlcGraph g, AlcGraph.Node n) {
        super.begin(g, n);
        AlcGraphTrail.count(run);
    }

    @Override
    boolean lives() {
        return true;
    }

    @Override
    boolean step(float dt) {
        kicked = kick ? 1 : kicked * (float) Math.exp(-dt * 5);
        bassEnv = Math.max(bass, bassEnv * (float) Math.exp(-dt * 5));
        change = Math.max(Math.min(1, run.music.now("Change")), change * (float) Math.exp(-dt * 4));
        silent = level >= 0.01f ? 0 : silent + dt;
        quiet += ((silent > 1 ? QUIET : 1) - quiet) * Math.min(1, dt * 2);
        sway += dt * quiet;
        flowed += dt * share("flow") * 0.6f * (1 + share("kick") * 2 * kicked) * quiet;
        fade *= (float) Math.exp(-dt / 0.15);
        hatsDue += hat ? 1 : 0;
        strokes = AlcGraphTrail.many(run);
        return true;
    }

    private Ribbon ribbon(Path a, int n) {
        Ribbon r = new Ribbon();
        r.of = a;
        r.n = n;
        r.id = seed(a.id);
        r.m = Math.max(2, Math.round(a.len / SPINE) + 1);
        r.x = new float[r.m];
        r.y = new float[r.m];
        r.nx = new float[r.m];
        r.ny = new float[r.m];
        r.wide = new float[r.m];
        r.ink = new int[r.m];
        AlcGraphSmoke.Spot q = new AlcGraphSmoke.Spot();
        Path[] one = {a};
        At p = new At();
        for (int i = 0; i < r.m; i++) {
            q.find(one, a.len * i / (r.m - 1));
            r.x[i] = q.x;
            r.y[i] = q.y;
            r.ink[i] = a.ink[q.i];
            a.at(q.i, p);
            r.wide[i] = set("width").at(p) / 2 * (float) Math.pow(Math.max(0, Math.sin(Math.PI * i / (r.m - 1))), 0.55);
        }
        for (int i = 0; i < r.m; i++) {
            int b = Math.max(0, i - 1), e = Math.min(r.m - 1, i + 1);
            float dx = r.x[e] - r.x[b], dy = r.y[e] - r.y[b], d = Math.max(1e-6f, (float) Math.sqrt(dx * dx + dy * dy));
            r.nx[i] = -dy / d;
            r.ny[i] = dx / d;
        }
        Random random = new Random(r.id);
        r.chance = new double[n];
        r.stray = new double[n];
        r.phase = new double[n];
        r.rate = new double[n];
        r.spark = new float[n];
        for (int k = 0; k < n; k++) {
            r.chance[k] = random.nextDouble();
            r.stray[k] = random.nextGaussian();
            r.phase[k] = random.nextDouble() * Math.PI * 2;
            r.rate[k] = 2 + random.nextDouble() * 4;
        }
        for (Ribbon o : ribbons) {
            if (o.of.id == a.id && o.n == n) {
                r.spark = o.spark;
            }
        }
        return r;
    }

    @Override
    void make() {
        int n = Math.max(2, Math.round(now("strands")));
        boolean settled = settled(n, now("width"));
        if (fresh() || !settled) {
            List<Ribbon> all = new ArrayList<Ribbon>();
            for (Path a : from()) {
                if (a.n > 1 && a.len >= 3) {
                    all.add(ribbon(a, n));
                }
            }
            ribbons = all;
        }
        float sparkle = share("sparkle");
        for (Ribbon r : ribbons) {
            for (int k = 0; k < n; k++) {
                r.spark[k] *= fade;
            }
            for (int i = hatsDue > 0 && sparkle > 0 ? Math.max(1, Math.round(n * sparkle * 0.12f)) : 0; i > 0; i--) {
                r.spark[(int) (AlcGraphParts.chance(r.id, flares++) * 0.9999f * n)] = 0.6f * sparkle;
            }
        }
        fade = 1;
        hatsDue = 0;
        int lines = Math.max(1, ribbons.size()), room = Math.max(3, SHAPES / lines);
        int groups = Math.max(1, Math.min(Math.min(n, room / 3), Math.max(3, Math.min(6, ALL_SHAPES / (Math.max(1, strokes) * PIECES)))));
        int drawn = Math.max(Math.min(10, n), Math.min(n, ALL_STRANDS / Math.max(1, strokes)));
        Silk[] all = new Silk[ribbons.size()];
        int each = groups;
        for (int i = 0; i < all.length; i++) {
            Ribbon r = ribbons.get(i);
            all[i] = new Silk(r, each, Math.max(1, Math.min(Math.min(PIECES, room / each), (int) Math.ceil(r.of.len / PIECE))), drawn);
        }
        cost = lines * drawn * 2 + 1;
        marks = new Ribbons(all);
    }

    /** One ribbon, worked out for a frame */
    private final class Silk {

        final Ribbon r;
        final int groups, pieces;
        final int[] order;
        final float[][] x, y;
        /** each group's place in the colours, and how solid it is */
        final double[] place;
        final float[] alpha;

        Silk(final Ribbon r, int groups, int pieces, int drawn) {
            this.r = r;
            this.groups = groups;
            this.pieces = pieces;
            int n = r.n, m = r.m;
            double phase = Math.min(1, share("phase") + 0.4 * change), weave = share("weave");
            double swell = (1 + 0.18 * share("kick") * kicked) * (1 + 0.25 * share("bass") * bassEnv);
            float[] half = new float[m];
            for (int i = 0; i < m; i++) {
                half[i] = (float) (r.wide[i] * (0.75 + 0.25 * Math.sin(i / (m - 1.0) * 7 + 1 + sway * 0.8)) * swell);
            }
            Integer[] by = new Integer[drawn];
            final double[] off = new double[n];
            float[] solid = new float[n];
            x = new float[n][];
            y = new float[n][];
            for (int q = 0; q < drawn; q++) {
                int k = by[q] = drawn == 1 ? 0 : (int) Math.round(q * (n - 1) / (double) (drawn - 1));
                double u = -1 + 2.0 * k / (n - 1), h = 0.5 + 0.5 * Math.cos(u * Math.PI * 1.3 - 0.6);
                off[k] = u * 0.35 * (1 - weave) + weave * r.chance[k] + (1 - weave) * 0.04 * r.stray[k];
                solid[k] = (float) (0.3 + 0.6 * h * h) + r.spark[k];   // a sheen a little off the middle
                x[k] = new float[m];
                y[k] = new float[m];
                double lead = u * 4 * (1 - phase) + phase * r.phase[k] * 3 + sway * 2.2 * (1 + phase * (r.rate[k] - 4) * 0.15), turns = 23 * (1 - phase) + phase * r.rate[k] * 4.5, far = 3.5 + phase * 6;
                for (int i = 0; i < m; i++) {
                    double s = i / (m - 1.0);
                    float o = (float) (u * half[i] + far * Math.sin(s * turns + lead) + phase * 0.25 * half[i] * Math.sin(s * 2.3 + r.phase[k] * 2 + sway * 0.9));
                    x[k][i] = r.x[i] + r.nx[i] * o;
                    y[k][i] = r.y[i] + r.ny[i] * o;
                }
            }
            Arrays.sort(by, new Comparator<Integer>() {

                public int compare(Integer a, Integer b) {
                    return Double.compare(off[a] - Math.floor(off[a]), off[b] - Math.floor(off[b]));
                }
            });
            order = new int[drawn];
            for (int q = 0; q < drawn; q++) {
                order[q] = by[q];
            }
            place = new double[groups];
            alpha = new float[groups];
            for (int g = 0; g < groups; g++) {
                double c = 0, s = 0;
                float a = 0;
                int from = g * drawn / groups, to = (g + 1) * drawn / groups;
                for (int q = from; q < to; q++) {
                    c += Math.cos(off[order[q]] * Math.PI * 2);
                    s += Math.sin(off[order[q]] * Math.PI * 2);
                    a += solid[order[q]];
                }
                place[g] = Math.atan2(s, c) / (Math.PI * 2);
                alpha[g] = Math.min(1, a / Math.max(1, to - from));
            }
        }

        /** where on the spine piece j starts */
        int at(int j) {
            return Math.round(j * (r.m - 1) / (float) pieces);
        }

        /** the colours run there and back: which one group g has at a place on the spine */
        int slot(int g, int i) {
            double f = place[g] + i / (r.m - 1.0) * ROUNDS - flowed;
            f -= Math.floor(f);
            f = 1 - Math.abs(2 * f - 1);
            return (int) Math.round(f * f * (3 - 2 * f) * (COLOURS - 1));
        }

        int draw(int g, int j, GeneralPath out) {
            int a = at(j), b = Math.max(Math.min(r.m - 1, a + 1), at(j + 1)), more = 0;
            float h = LINE / 2;
            for (int q = g * order.length / groups; q < (g + 1) * order.length / groups; q++) {
                float[] px = x[order[q]], py = y[order[q]];
                for (int i = a; i <= b; i++) {
                    if (i == a) {
                        out.moveTo(px[i] + r.nx[i] * h, py[i] + r.ny[i] * h);
                    } else {
                        out.lineTo(px[i] + r.nx[i] * h, py[i] + r.ny[i] * h);
                    }
                }
                for (int i = b; i >= a; i--) {
                    out.lineTo(px[i] - r.nx[i] * h, py[i] - r.ny[i] * h);
                }
                out.closePath();
                more += (b - a + 1) * 2;
            }
            return more;
        }
    }

    private static final class Ribbons extends Marks {

        private final Silk[] of;
        /** mark by mark: which ribbon, group and piece */
        private final int[] silk, group, piece;

        Ribbons(Silk[] of) {
            this.of = of;
            int n = 0;
            for (Silk s : of) {
                n += s.groups * s.pieces;
            }
            silk = new int[n];
            group = new int[n];
            piece = new int[n];
            n = 0;
            for (int i = 0; i < of.length; i++) {
                for (int g = 0; g < of[i].groups; g++) {
                    for (int j = 0; j < of[i].pieces; j++) {
                        silk[n] = i;
                        group[n] = g;
                        piece[n++] = j;
                    }
                }
            }
        }

        @Override
        int count() {
            return silk.length;
        }

        @Override
        boolean fades() {
            return true;
        }

        @Override
        float alpha(int i) {
            return of[silk[i]].alpha[group[i]];
        }

        @Override
        int sheet(int i) {
            return silk[i] * 64 + group[i] + 1;
        }

        @Override
        void at(int i, At p) {
            Silk s = of[silk[i]];
            int k = s.at(piece[i]);
            p.x = s.r.x[k];
            p.y = s.r.y[k];
            p.angle = (float) Math.atan2(-s.r.nx[k], s.r.ny[k]);
            p.ink = s.r.ink[k];
            p.k = p.m = group[i];
            p.id = AlcGraphParts.mix(s.r.id, group[i]);
            p.slot = s.slot(group[i], k);
            p.slots = COLOURS;
            p.u = p.slot / (COLOURS - 1f);
        }

        @Override
        float[] blend(int i) {
            Silk s = of[silk[i]];
            int a = s.at(piece[i]), b = Math.max(Math.min(s.r.m - 1, a + 1), s.at(piece[i] + 1));
            return new float[]{s.r.x[a], s.r.y[a], s.r.x[b] + (s.r.x[a] == s.r.x[b] && s.r.y[a] == s.r.y[b] ? 0.01f : 0), s.r.y[b], s.slot(group[i], b)};
        }

        @Override
        int draw(int i, GeneralPath out) {
            return of[silk[i]].draw(group[i], piece[i], out);
        }
    }
}
