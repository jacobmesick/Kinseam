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
import java.awt.geom.GeneralPath;
import org.alchemy.core.AlcGraphParts.At;
import org.alchemy.core.AlcGraphParts.Marks;
import org.alchemy.core.AlcGraphParts.Path;

/**
 * Kinseam: what the Light Painting brush is made of, as a node. Glow: a line as a lamp leaves it on a long exposure, a thin
 * white-hot core in halos that get wider and fainter.
 */
final class AlcGraphGlow {

    private AlcGraphGlow() {
    }

    /** the rings, the widest first: half as wide as this times Width, this solid, this far to white */
    private static final float[] WIDE = {0.5f, 0.33f, 0.2f, 0.09f, 0.025f}, SOLID = {0.06f, 0.10f, 0.18f, 0.5f, 1}, HOT = {0, 0, 0.125f, 0.375f, 1};
    private static final int RINGS = WIDE.length, HALOS = 3;
    /** px between the points it is drawn through, the shortest stretch in one colour, and the most of them */
    private static final float STEP = 6, SHORTEST = 16;
    private static final int MOST = 22;
    /** with more strokes than so many the faintest halo goes, and each has a share of so many stretches, but never fewer than the last */
    private static final int CROWD = 8, SHARED = 192, FEWEST = 6;

    static final class Glow extends AlcGraphLife.Living {

        private float kicked, deep, busy;
        private double breath;
        private long frame;
        private int strokes = 1;

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            super.begin(g, n);
            AlcGraphTrail.count(run);
        }

        @Override
        boolean lives() {
            return on("breathe", "bloom", "strobe", "flicker");
        }

        @Override
        boolean step(float dt) {
            kicked = kick ? 1 : kicked * (float) Math.exp(-dt * 6);
            deep = Math.max(bass, deep * (float) Math.exp(-dt * 5));
            busy = Math.max(Math.min(1, run.music.now("Change")), busy * (float) Math.exp(-dt * 4));
            breath += dt * 1.7 * (playing ? 1 : 0.06);
            frame++;
            strokes = AlcGraphTrail.many(run);
            return lives();
        }

        /** a line's points at least STEP apart, with how far each side of it goes at full width */
        private static final class Line {

            final float[] xs, ys, nx, ny, half;
            final int[] from;
            final int n;
            final Path path;

            Line(Path a, AlcGraphNodes.Val width) {
                path = a;
                int most = Math.max(2, a.n), k = 0;
                int[] keep = new int[most];
                float gone = 0;
                for (int i = 0; i < a.n; i++) {
                    gone += i == 0 ? STEP : (float) Math.hypot(a.xs[i] - a.xs[i - 1], a.ys[i] - a.ys[i - 1]);
                    if (gone >= STEP || i == a.n - 1) {
                        keep[k++] = i;
                        gone = 0;
                    }
                }
                boolean dot = k < 2 || !(a.len > 0);   // a tap: a small light
                n = dot ? 2 : k;
                from = dot ? new int[2] : keep;
                xs = new float[n];
                ys = new float[n];
                nx = new float[n];
                ny = new float[n];
                half = new float[n];
                At p = new At();
                for (int i = 0; i < n; i++) {
                    int f = from[i];
                    xs[i] = a.xs[f] + (dot ? i - 0.5f : 0);
                    ys[i] = a.ys[f];
                    a.at(f, p);
                    float d = a.u[f] * a.len, end = Math.min(d, a.len - d);
                    half[i] = width.at(p) * a.thin(f) * (a.len < 24 ? 1 : Math.min(1, end / 12 + 0.25f));
                }
                for (int i = 0; i < n; i++) {
                    int b = Math.max(0, i - 1), c = Math.min(n - 1, i + 1);
                    float dx = xs[c] - xs[b], dy = ys[c] - ys[b], d = (float) Math.sqrt(dx * dx + dy * dy);
                    nx[i] = d > 1e-6f ? -dy / d : 0;
                    ny[i] = d > 1e-6f ? dx / d : 1;
                }
            }

            int at(int j, int of) {
                return Math.round(j * (n - 1) / (float) of);
            }
        }

        @Override
        void make() {
            final Path[] in = pathsIn();
            final Line[] lines = new Line[in.length];
            float len = 0;
            int points = 0;
            for (int i = 0; i < in.length; i++) {
                lines[i] = new Line(in[i], set("width"));
                len = Math.max(len, in[i].len);
                points += lines[i].n;
            }
            final int skip = strokes > CROWD ? 1 : 0;
            int k = Math.max(1, Math.min(MOST, (int) Math.ceil(len / SHORTEST)));
            final int core = in.length == 0 ? 0 : run.ink.down ? k : Math.min(k, Math.max(FEWEST, SHARED / Math.max(1, strokes))), halo = (core + 2) / 3;
            final float bloom = share("bloom") * deep, white = share("white"), out = 1 + 0.6f * bloom, wave = share("breathe"), dark = Math.min(1, share("strobe") * kicked);
            final float glow = share("glow") * 1.4f * (1 + 0.5f * bloom) * (1 - wave + wave * (float) Math.sin(breath)), flick = Math.min(1, 0.6f * share("flicker") * busy);
            final long seed = seed(0) * 31 + frame;
            final int halos = halo * (HALOS - skip), all = halos + core * (RINGS - HALOS);
            cost = points * (RINGS - skip) / 8 + 1;
            marks = new Marks() {

                /** ring, stretch and how many stretches that ring has */
                private int ring(int i) {
                    return i < halos ? skip + i / halo : HALOS + (i - halos) / core;
                }

                private int stretch(int i) {
                    return i < halos ? i % halo : (i - halos) % core;
                }

                @Override
                int count() {
                    return all;
                }

                @Override
                void at(int i, At p) {
                    int of = i < halos ? halo : core, j = stretch(i);
                    Line l = lines[0];
                    l.path.at(l.from[(l.at(j, of) + l.at(j + 1, of)) / 2], p);
                    p.slot = j;
                    p.slots = of + 1;
                    p.u = j / (float) of;
                    p.k = j;
                    p.id = l.path.id * 31 + i;
                }

                @Override
                int row(int i) {
                    return stretch(i);
                }

                @Override
                boolean fades() {
                    return true;
                }

                @Override
                float alpha(int i) {
                    int r = ring(i), j = stretch(i);
                    float a = r == RINGS - 1 ? 1 : Math.max(0, Math.min(1, SOLID[r] * glow * (1 - flick * AlcGraphParts.chance(seed, i < halos ? 0 : 1 + j))));
                    return i >= halos && j % 2 == 1 ? a * (1 - dark) : a;   // the strobe: every other stretch goes dark, the wide glow lingers
                }

                @Override
                Color tint(int i, Color c) {
                    return AlcLab.mix(c, Color.WHITE, HOT[ring(i)] * white);
                }

                @Override
                float[] blend(int i) {
                    if (lines.length > 1) {
                        return null;
                    }
                    Line l = lines[0];
                    int of = i < halos ? halo : core, a = l.at(stretch(i), of), b = Math.max(a + 1, l.at(stretch(i) + 1, of));
                    return b >= l.n ? null : new float[]{l.xs[a], l.ys[a], l.xs[b], l.ys[b]};
                }

                @Override
                int draw(int i, GeneralPath to) {
                    int r = ring(i), of = i < halos ? halo : core, j = stretch(i), n = 0;
                    float w = WIDE[r] * (r == RINGS - 1 ? 1 : out);
                    for (Line l : lines) {
                        int a = l.at(j, of), b = Math.min(l.n - 1, Math.max(a + 1, l.at(j + 1, of)));
                        if (a >= b) {
                            continue;
                        }
                        for (int q = a; q <= b; q++) {
                            side(to, l, q, w, q == a);
                        }
                        for (int q = b; q >= a; q--) {
                            side(to, l, q, -w, false);
                        }
                        to.closePath();
                        n += (b - a + 1) * 2;
                    }
                    return n;
                }

                private void side(GeneralPath to, Line l, int q, float w, boolean first) {
                    float h = Math.max(0.6f, Math.abs(w) * l.half[q]) * Math.signum(w), x = l.xs[q] + l.nx[q] * h, y = l.ys[q] + l.ny[q] * h;
                    if (first) {
                        to.moveTo(x, y);
                    } else {
                        to.lineTo(x, y);
                    }
                }
            };
        }
    }
}
