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
import java.util.List;
import org.alchemy.core.AlcGraphParts.At;
import org.alchemy.core.AlcGraphParts.Marks;
import org.alchemy.core.AlcGraphParts.Path;

/**
 * Kinseam: what the Ink Bleed brush is made of, as a node: a wash of watercolour or ink, many see-through glazes with ragged edges
 * that creep outwards with the bass until they dry.
 */
final class AlcGraphWash {

    private AlcGraphWash() {
    }

    static final class Wash extends AlcGraphLife.Living {

        /** px between the points of the line, at least, and how long until it counts as dry */
        private static final float STEP = 4, DRY = 0.02f;

        /** one glaze: its outline, which way is out at each point, and how far each point bleeds */
        private static final class Glaze {

            float[] x, y, nx, ny, f;
            /** its share of the bleed */
            float reach;
        }

        private List<Glaze[]> blots = new ArrayList<Glaze[]>();
        private Path[] was;
        private float spread, wet = 1, time, kicked, due;
        private boolean dry;
        private Marks edge;

        @Override
        boolean lives() {
            return true;
        }

        @Override
        boolean step(float dt) {
            float to = now("wetness");
            if (kick) {
                kicked = 1;
            }
            if (run.ink.down || dry) {
                kicked = 0;
                return false;
            }
            dt = Math.min(1, (float) run.dt / 1000);   // (it dries by the clock, however slow the frames are)
            time += dt;
            wet = (float) Math.exp(-time * (0.1f + now("dry") / 40));
            spread = Math.min(to, spread + to * wet * (dt * (0.25f + 1.6f * bass) + kicked * 0.12f));
            kicked = 0;
            dry = wet < DRY || spread >= to;
            due += dt;
            if (due < 0.03f && !dry) {   // (30 times a second is plenty for something this slow and this soft)
                return false;
            }
            due = 0;
            return true;
        }

        @Override
        Marks marks(String out) {
            return "edge".equals(out) ? edge : marks;
        }

        /** a polygon with a number for each point, so that chance does the same to it while the line grows */
        private static final class Ring {

            final float[] x, y;
            final long[] id;

            Ring(int n) {
                x = new float[n];
                y = new float[n];
                id = new long[n];
            }
        }

        /** the band along a line: up one side, round the end, back down the other and round the start; a dab is round */
        private static Ring ring(Path a, float width) {
            float r = width / 2, step = Math.max(STEP, width / 6);
            int n = 0;
            int[] at = new int[a.n];
            for (int i = 0; i < a.n; i++) {
                if (n == 0 || Math.hypot(a.xs[i] - a.xs[at[n - 1]], a.ys[i] - a.ys[at[n - 1]]) >= step || i == a.n - 1 && a.len > step) {
                    at[n++] = i;
                }
            }
            if (n < 2) {
                Ring o = new Ring(24);
                for (int i = 0; i < 24; i++) {
                    double e = i * Math.PI / 12;
                    o.x[i] = a.xs[0] + (float) Math.cos(e) * r;
                    o.y[i] = a.ys[0] + (float) Math.sin(e) * r;
                    o.id[i] = i;
                }
                return o;
            }
            Ring o = new Ring(2 * n + 10);
            for (int i = 0; i < n; i++) {
                int b = at[Math.max(0, i - 1)], c = at[Math.min(n - 1, i + 1)], p = at[i];
                float dx = a.xs[c] - a.xs[b], dy = a.ys[c] - a.ys[b], l = (float) Math.sqrt(dx * dx + dy * dy);
                float nx = l < 1e-3f ? 0 : -dy / l, ny = l < 1e-3f ? 1 : dx / l, w = r * (0.55f + 0.45f * (float) Math.sin(Math.PI * Math.min(1, i / (n - 1f) * 1.3f + 0.15f))) * a.thin(p);
                int q = 2 * n + 4 - i;
                o.x[i] = a.xs[p] + nx * w;
                o.y[i] = a.ys[p] + ny * w;
                o.id[i] = 100 + 2 * i;
                o.x[q] = a.xs[p] - nx * w;
                o.y[q] = a.ys[p] - ny * w;
                o.id[q] = 101 + 2 * i;
                if (i == 0 || i == n - 1) {
                    float s = i == 0 ? -1 : 1;
                    for (int k = 1; k < 6; k++) {
                        double e = Math.PI * k / 6;
                        float ca = (float) Math.cos(e) * s, sa = (float) Math.sin(e) * s;
                        int m = (i == 0 ? 2 * n + 4 : n - 1) + k;
                        o.x[m] = a.xs[p] + (nx * ca + ny * sa) * w;
                        o.y[m] = a.ys[p] + (-nx * sa + ny * ca) * w;
                        o.id[m] = (i == 0 ? 10 : 20) + k;
                    }
                }
            }
            return o;
        }

        /** Every side gets a new point in its middle, pushed in or out by chance; so many times over, less each time */
        private static Ring ragged(Ring o, int times, float by, long seed) {
            for (int t = 0; t < times; t++) {
                int n = o.x.length;
                Ring p = new Ring(n * 2);
                for (int i = 0; i < n; i++) {
                    int j = (i + 1) % n;
                    float ax = o.x[i], ay = o.y[i], bx = o.x[j], by2 = o.y[j];
                    long id = AlcGraphParts.mix(o.id[i], 7 + t);
                    float g = (AlcGraphParts.chance(seed, id) + AlcGraphParts.chance(seed + 1, id) + AlcGraphParts.chance(seed + 2, id) - 1.5f) * 2 * by;   // near enough a bell curve
                    p.x[2 * i] = ax;
                    p.y[2 * i] = ay;
                    p.id[2 * i] = o.id[i];
                    p.x[2 * i + 1] = (ax + bx) / 2 - (by2 - ay) * g;
                    p.y[2 * i + 1] = (ay + by2) / 2 + (bx - ax) * g;
                    p.id[2 * i + 1] = id;
                }
                o = p;
                by *= 0.6f;
            }
            return o;
        }

        private Glaze glaze(Ring base, long seed, boolean ink) {
            Ring o = ragged(base, 2, ink ? 0.22f : 0.32f, seed);
            Glaze g = new Glaze();
            int n = o.x.length;
            g.x = o.x;
            g.y = o.y;
            g.nx = new float[n];
            g.ny = new float[n];
            g.f = new float[n];
            double area = 0;
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                area += g.x[i] * g.y[j] - g.x[j] * g.y[i];
            }
            float s = area > 0 ? 1 : -1, a = AlcGraphParts.chance(seed, 11) * 6.283f;
            for (int i = 0; i < n; i++) {
                int b = (i - 2 + n) % n, c = (i + 2) % n;
                float dx = g.x[c] - g.x[b], dy = g.y[c] - g.y[b], l = Math.max(1e-3f, (float) Math.sqrt(dx * dx + dy * dy));
                g.nx[i] = s * dy / l;
                g.ny[i] = -s * dx / l;
                float v = 0.55f + 0.35f * (float) Math.sin(a + i * 0.05f) + 0.25f * AlcGraphParts.chance(seed + 3, o.id[i]);
                g.f[i] = ink ? (float) Math.pow(Math.max(0, v), 4) * 2.2f : v;
            }
            g.reach = 0.25f + 0.75f * AlcGraphParts.chance(seed, 12);
            return g;
        }

        @Override
        void make() {
            Path[] in = pathsIn();
            float width = Math.max(1, now("width"));
            int glazes = Math.max(1, Math.min(60, Math.round(now("glazes"))));
            final boolean ink = set("as").index(run.mid) == 1;
            if (!settled(width, glazes, ink ? 1 : 0) | !Arrays.equals(was, in)) {
                was = in.clone();
                blots = new ArrayList<Glaze[]>();
                for (Path a : in) {
                    if (a.n < 1) {
                        continue;
                    }
                    final long seed = seed(a.id);
                    final Ring base = ragged(ring(a, width), 1, 0.35f, seed);
                    final Glaze[] l = new Glaze[glazes];
                    java.util.function.IntConsumer one = new java.util.function.IntConsumer() {

                        @Override
                        public void accept(int i) {
                            l[i] = glaze(base, seed + 100 + 10L * i, ink);
                        }
                    };
                    if (a.n > 100) {
                        AlcParallel.forEach(glazes, one);   // each glaze on its own, side by side
                    } else {
                        for (int i = 0; i < glazes; i++) {
                            one.accept(i);
                        }
                    }
                    blots.add(l);
                }
            }
            int points = 0;
            for (Glaze[] l : blots) {
                points += l[0].x.length * glazes;
            }
            cost = points / 16 + 1;
            marks = blots.isEmpty() ? null : new Glazes(blots, glazes, spread);
            edge = blots.isEmpty() ? null : new Rim(blots, spread, dry, Math.max(1, width / 25));
        }

        private static void outline(Glaze g, float spread, GeneralPath out) {
            float s = spread * g.reach;
            for (int i = 0; i < g.x.length; i++) {
                float x = g.x[i] + g.nx[i] * s * g.f[i], y = g.y[i] + g.ny[i] * s * g.f[i];
                if (i == 0) {
                    out.moveTo(x, y);
                } else {
                    out.lineTo(x, y);
                }
            }
            out.closePath();
        }

        /** the glazes, one on top of the other */
        private final class Glazes extends Marks {

            private final List<Glaze[]> blots;
            private final int n;
            private final float spread;

            Glazes(List<Glaze[]> blots, int n, float spread) {
                this.blots = blots;
                this.n = n;
                this.spread = spread;
            }

            @Override
            int count() {
                return n;
            }

            @Override
            void at(int i, At p) {
                AlcGraphParts.copy(run.mid, p);
                p.k = p.m = p.slot = i;
                p.slots = n;
                p.u = n < 2 ? 0.5f : i / (n - 1f);
                p.id = AlcGraphParts.mix(seed(0), i);
            }

            @Override
            int sheet(int i) {
                return i;
            }

            @Override
            int draw(int i, GeneralPath out) {
                int k = 0;
                for (Glaze[] l : blots) {
                    outline(l[i], spread, out);
                    k += l[i].x.length;
                }
                return k;
            }
        }

        /** the rim the paint leaves: the outline of the glaze that bleeds the furthest, cleaned up once it is dry */
        private final class Rim extends Marks {

            private final List<Glaze[]> blots;
            private final float spread, width;
            private final boolean clean;

            Rim(List<Glaze[]> blots, float spread, boolean clean, float width) {
                this.blots = blots;
                this.spread = spread;
                this.clean = clean;
                this.width = width;
            }

            @Override
            int count() {
                return blots.size();
            }

            @Override
            void at(int i, At p) {
                AlcGraphParts.copy(run.mid, p);
                p.k = p.m = i;
            }

            @Override
            float width() {
                return width;
            }

            @Override
            int draw(int i, GeneralPath out) {
                Glaze best = null;
                for (Glaze g : blots.get(i)) {
                    best = best == null || g.reach > best.reach ? g : best;
                }
                GeneralPath one = new GeneralPath(GeneralPath.WIND_NON_ZERO);
                outline(best, spread, one);
                out.append(clean ? new java.awt.geom.Area(one) : one, false);
                return best.x.length;
            }
        }
    }
}
