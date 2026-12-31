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
import java.util.Arrays;
import org.alchemy.core.AlcGraphParts.At;
import org.alchemy.core.AlcGraphParts.Marks;
import org.alchemy.core.AlcGraphParts.Points;

/**
 * Kinseam: what the Frequency Bloom brush is made of, as a node. Flowers: up to three rings of petals on every point, the outer
 * ring open to the bass and the kick, the middle one to the mids and the snare, the inner one to the highs and the hats.
 */
final class AlcGraphBloom {

    private AlcGraphBloom() {
    }

    private static final int BASS = 0, MID = 1, HIGH = 2;
    /** each ring's petals beside the outer one's, how fast a hit dies away in each band (s), and the golden angle */
    private static final double[] LONG = {1, 0.72, 0.46}, DIES = {0.26, 0.2, 0.12};
    private static final double GOLDEN = Math.PI * (3 - Math.sqrt(5));
    /** a new flower opens in this long, and a hit reaches the next one this much later, seconds */
    private static final float GROWS = 0.45f, RIPPLE = 0.03f, FURTHEST = 1.5f;
    /** edges double the drawing: with more petals than this on the canvas only the outer ring keeps its own, with twice as many none */
    private static final int EDGED = 1200;

    static final class Flowers extends AlcGraphLife.Living {

        private final float[] loud = new float[3], since = {99, 99, 99};
        private float kicked, turned, sway, clock;
        /** when each flower came */
        private float[] born = new float[16];
        private int known;
        private boolean seen;
        private int strokes = 1;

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
            float calm = playing ? 1 : 0.06f, fall = (float) Math.exp(-dt * 4), mids = 0;
            float[] b = run.music.bands();
            for (int i = 2; b != null && i < 5 && i < b.length; i++) {
                mids += b[i] / 3;
            }
            loud[BASS] = Math.max(bass, loud[BASS] * fall);
            loud[MID] = Math.max(Math.min(1, mids), loud[MID] * fall);
            loud[HIGH] = Math.max(Math.min(1, run.music.now("Highs")), loud[HIGH] * fall);
            boolean[] hits = {kick, snare, hat};
            for (int i = 0; i < 3; i++) {
                since[i] = hits[i] ? 0 : since[i] + dt;
            }
            kicked = kick ? 1 : kicked * (float) Math.exp(-dt * 5);
            clock += dt;
            strokes = AlcGraphTrail.many(run);
            sway += dt * calm;
            turned += dt * share("spin") * (0.8f + 2.5f * kicked) * calm;
            return true;
        }

        /** how open a ring of flower k is, 0 (a bud) to 1 */
        private double open(int ring, int rings, int k, double rest, double react, double phase) {
            int band = ring == 0 ? BASS : ring == rings - 1 ? HIGH : MID;
            double o = Math.max(0, Math.min(1, rest * 0.6 + react * (0.7 * loud[band] + 0.6 * hit(band, k))));
            return Math.max(0, Math.min(1, o + 0.03 * Math.sin(sway * 2 + phase + ring)));
        }

        /** a hit runs down the stroke: how hard flower k feels it now */
        private double hit(int band, int k) {
            double t = since[band] - Math.min(FURTHEST, k * RIPPLE);
            return t < 0 ? 0 : Math.exp(-t / DIES[band]);
        }

        /** a new flower opens and overshoots a little */
        private static double grown(double t) {
            double u = t - 1;
            return t <= 0 ? 0 : t >= 1 ? 1 : 1 + u * u * (2.2 * u + 1.2);
        }

        @Override
        void make() {
            final Points q = pointsIn();
            if (q.n > born.length) {
                born = Arrays.copyOf(born, Math.max(q.n, born.length * 2));
            }
            for (int i = known; i < q.n; i++) {
                born[i] = seen || run.ink.down ? clock : -GROWS;   // (a stroke that comes back is in bloom already)
            }
            known = q.n;
            seen = true;
            final int rings = Math.max(1, Math.min(3, Math.round(now("rings")))), petals = Math.max(3, Math.min(16, Math.round(now("petals"))));
            final AlcGraphNodes.Val size = set("size");
            final float edge = now("edge") / 100, vary = share("vary");
            long all = (long) strokes * q.n * petals * rings;
            final int edged = !(edge > 0) ? 0 : all <= EDGED ? rings : all <= 2 * EDGED ? 1 : 0;
            final double rest = share("rest"), react = share("react"), spiral = Math.min(1, share("spiral"));
            final Color gold = set("edgecolour").colour(run.mid);
            final boolean each = set("colours").index(run.mid) == 1;
            final int sheets = 2 * rings + 1;
            final long seed = seed(0);
            cost = q.n * petals * rings / 2 + 1;
            marks = new Marks() {

                @Override
                int count() {
                    return q.n == 0 ? 0 : each ? sheets * q.n : sheets;
                }

                /** the edge of each ring under its petals, the outer ring first, and the hearts on top */
                @Override
                int sheet(int i) {
                    return each ? i / q.n : i;
                }

                private boolean gold(int s) {
                    return edge > 0 && (s == sheets - 1 || s % 2 == 0);
                }

                @Override
                void at(int i, At p) {
                    int s = sheet(i), r = Math.min(rings - 1, s / 2);
                    q.at(each ? i % q.n : 0, p);
                    if (!each) {
                        p.slot = r;
                        p.slots = rings;
                        p.u = rings < 2 ? 0 : r / (rings - 1f);
                        p.k = r;
                        p.id = AlcGraphParts.mix(seed, r);
                    }
                }

                @Override
                int row(int i) {
                    return each ? i % q.n : Math.min(rings - 1, i / 2);
                }

                @Override
                Color tint(int i, Color c) {
                    return gold(sheet(i)) ? gold : c;
                }

                @Override
                int draw(int i, GeneralPath out) {
                    int n = 0;
                    if (each) {
                        return flower(i % q.n, sheet(i), out);
                    }
                    for (int k = 0; k < q.n; k++) {
                        n += flower(k, i, out);
                    }
                    return n;
                }

                private final At p = new At();

                private int flower(int k, int s, GeneralPath out) {
                    int ring = s / 2;
                    if (s < sheets - 1 && s % 2 == 0 && ring >= edged) {
                        return 0;
                    }
                    q.at(k, p);
                    double g = grown((clock - born[k]) / GROWS), full = size.at(p) * q.thin(k) * (1 + vary * (2 * AlcGraphParts.chance(seed + 1, p.id) - 1));
                    if (!(g > 0) || !(full > 0)) {
                        return 0;
                    }
                    if (s == sheets - 1) {   // the heart beats with the hats
                        AlcLab.dot(out, p.x, p.y, (float) (full * 0.07 * g * (1 + 0.5 * hit(HIGH, k) * react)));
                        return 6;
                    }
                    double o = open(ring, rings, k, rest, react, AlcGraphParts.chance(seed + 2, p.id) * Math.PI * 2);
                    double len = full * LONG[ring] * (0.3 + 0.7 * o) * g, half = len * (0.14 + 0.3 * o) * Math.min(1.2, 7.0 / petals), in = full * 0.05 * g;
                    if (s % 2 == 0) {   // the edge: slightly bigger petals underneath, three times as quick as drawing lines round them
                        double rim = Math.max(1, full / 40) * edge * g;
                        len += 1.6 * rim;
                        half += rim;
                    }
                    double turn = AlcGraphParts.chance(seed + 3, p.id) * Math.PI * 2 + (AlcGraphParts.chance(seed + 4, p.id) < 0.5f ? -1 : 1) * turned * (1 + 0.9 * spiral * ring);
                    for (int i = 0; i < petals; i++) {
                        double even = 2 * Math.PI * i / petals + ring * Math.PI / petals, a = turn + even + ((ring * petals + i) * GOLDEN - even) * spiral;
                        double c = Math.cos(a), d = Math.sin(a);
                        out.moveTo(x(c, d, in, 0), y(c, d, in, 0));
                        out.curveTo(x(c, d, in + 0.2 * len, -half), y(c, d, in + 0.2 * len, -half), x(c, d, in + 1.05 * len, -0.8 * half), y(c, d, in + 1.05 * len, -0.8 * half), x(c, d, in + len, 0), y(c, d, in + len, 0));
                        out.curveTo(x(c, d, in + 1.05 * len, 0.8 * half), y(c, d, in + 1.05 * len, 0.8 * half), x(c, d, in + 0.2 * len, half), y(c, d, in + 0.2 * len, half), x(c, d, in, 0), y(c, d, in, 0));
                        out.closePath();
                    }
                    return petals * 4;
                }

                private float x(double c, double s, double along, double side) {
                    return (float) (p.x + c * along - s * side);
                }

                private float y(double c, double s, double along, double side) {
                    return (float) (p.y + s * along + c * side);
                }
            };
        }
    }
}
