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
import java.util.List;
import java.util.Random;
import org.alchemy.core.AlcGraphParts.At;
import org.alchemy.core.AlcGraphParts.Marks;
import org.alchemy.core.AlcGraphParts.Path;

/**
 * Kinseam: what the Frost brush is made of, as a node: ice needles that grow off the line at sixty degrees and branch, slower in the
 * quiet, faster with the bass. Hats and kicks make their tips glint.
 */
final class AlcGraphFrost extends AlcGraphLife.Living {

    private static final int MOST = 800, POOL = 24;
    private static final float GLINT = 0.35f, QUIET = 0.33f, SIXTY = (float) (Math.PI / 3);

    /** A thin triangle, planned in full; it grows from start (px on the clock) to its length */
    private static final class Needle {

        float x, y, c, s, len, half, start;
        int depth;
        final At at = new At();
    }

    /** One line's needles */
    private static final class Bed {

        final long id;
        final Random random;
        float next = Float.NaN;
        int seeds;

        Bed(long id, long seed) {
            this.id = id;
            random = new Random(seed);
        }
    }

    private final List<Bed> beds = new ArrayList<Bed>();
    private final List<Needle> needles = new ArrayList<Needle>();
    /** x, y, size, age in seconds */
    private final List<float[]> glints = new ArrayList<float[]>();
    private Random random;
    private float clock, bassEnv, busy, calm = 1, silent;
    private int wanted;
    private boolean growing = true, due;
    private long grown;
    private Marks sparks;

    @Override
    void begin(AlcGraph g, AlcGraph.Node n) {
        super.begin(g, n);
        random = new Random(seed(1));
    }

    @Override
    boolean lives() {
        return true;
    }

    @Override
    Marks marks(String out) {
        return "glints".equals(out) ? sparks : marks;
    }

    /** once they are grown only the glints change */
    @Override
    long stamp(String out) {
        if (due) {
            grown = stamp;
            due = false;
        }
        return "glints".equals(out) ? stamp : grown;
    }

    @Override
    boolean step(float dt) {
        due |= growing || stamp > own;
        bassEnv = Math.max(bass, bassEnv * (float) Math.exp(-dt * 5));
        busy = Math.max(Math.min(1, run.music.now("Change")), busy * (float) Math.exp(-dt * 4));
        silent = level >= 0.01f ? 0 : silent + dt;
        calm += ((silent > 1 ? QUIET : 1) - calm) * Math.min(1, dt * 2);
        clock += (2 + share("grow") * 16) * (1 + 1.5f * share("bass") * bassEnv + share("bass") * busy) * calm * dt;
        boolean shone = !glints.isEmpty();
        for (int i = glints.size() - 1; i >= 0; i--) {
            glints.get(i)[3] += dt;
            if (glints.get(i)[3] >= GLINT) {
                glints.remove(i);
            }
        }
        if (!run.ink.down) {
            wanted += (hat && now("glint") > 0 ? Math.max(1, Math.round(share("glint") * 4)) : 0) + (kick ? Math.round(share("shimmer") * 14) : 0);
        }
        return growing || shone || wanted > 0;
    }

    /** the nearest of the six ways ice grows, and a little off it */
    private static double snap(double a, double off) {
        return Math.round(a / SIXTY) * SIXTY + off;
    }

    private void add(Random r, At from, double x, double y, double angle, double len, double half, int depth, int deepest, double start) {
        if (needles.size() >= MOST) {
            trimmed = MOST;
            return;
        }
        Needle n = new Needle();
        n.x = (float) x;
        n.y = (float) y;
        n.c = (float) Math.cos(angle);
        n.s = (float) Math.sin(angle);
        n.len = (float) len;
        n.half = (float) half;
        n.start = (float) start;
        n.depth = depth;
        AlcGraphParts.copy(from, n.at);
        n.at.x = n.x;
        n.at.y = n.y;
        n.at.angle = (float) angle;
        n.at.k = n.at.m = needles.size();
        n.at.id = AlcGraphParts.mix(from.id, needles.size());
        double u = depth * 0.22 + r.nextDouble() * 0.15;
        n.at.u = (float) (u - Math.floor(u));
        needles.add(n);
        if (depth >= deepest) {
            return;
        }
        for (int k = 0; k < (depth == 0 ? 2 : 1); k++) {
            double f = depth > 0 ? 0.4 + r.nextDouble() * 0.15 : 0.3 + 0.3 * k + r.nextDouble() * 0.1;
            for (int side = -1; side <= 1; side += 2) {
                double a = angle + side * SIXTY + (r.nextDouble() - 0.5) * 0.16;
                add(r, from, x + n.c * len * f, y + n.s * len * f, a, len * (0.62 - 0.35 * f) * (0.75 + r.nextDouble() * 0.35), half * 0.62, depth + 1, deepest, start + len * f);
            }
        }
    }

    /** seeds along the line, as far as it is drawn */
    private void plan() {
        float spacing = 75 - Math.max(0, Math.min(100, now("density"))) * 0.55f;
        int deep = Math.round(now("branches"));
        for (Path a : pathsIn()) {
            if (a.n < 1) {
                continue;
            }
            Bed b = null;
            for (Bed o : beds) {
                b = o.id == a.id ? o : b;
            }
            if (b == null) {
                beds.add(b = new Bed(a.id, seed(a.id)));
                b.next = spacing * 0.5f;
            }
            Random r = b.random;
            AlcGraphSmoke.Spot q = new AlcGraphSmoke.Spot();
            Path[] one = {a};
            At p = new At();
            while (b.next <= a.len && needles.size() < MOST) {
                q.find(one, b.next);
                a.at(q.i, p);
                p.id = AlcGraphParts.mix(b.id, b.seeds++);
                float reach = Math.max(1, set("long").at(p));
                double dir = Math.atan2(-q.nx, q.ny);
                add(r, p, q.x, q.y, snap(dir, 0), spacing * 1.15, 1 + reach * 0.006, 0, Math.min(1, deep), clock - 2);
                for (int side = -1; side <= 1; side += 2) {
                    double way = snap(dir + side * Math.PI / 2 + (r.nextDouble() - 0.5) * 0.9, (r.nextDouble() - 0.5) * 0.08);
                    add(r, p, q.x, q.y, way, reach * (0.55 + r.nextDouble() * 0.45), 1.2 + reach * 0.008, 0, deep, clock - 2);
                }
                b.next += spacing * (0.8f + r.nextFloat() * 0.4f);
            }
            if (b.seeds == 0 && !run.ink.down) {   // a tap: one snowflake
                b.seeds = 1;
                a.at(0, p);
                float reach = Math.max(1, set("long").at(p));
                double turn = r.nextDouble() * 0.12 - 0.06;
                for (int k = 0; k < 6; k++) {
                    add(r, p, p.x, p.y, k * SIXTY + turn, reach * 0.85, 1.2 + reach * 0.008, 0, deep, clock - 2);
                }
            }
        }
    }

    @Override
    void make() {
        plan();
        for (int left = Math.min(wanted, POOL); left > 0 && !needles.isEmpty(); left--) {
            for (int tries = 0; tries < 6; tries++) {
                Needle n = needles.get(random.nextInt(needles.size()));
                float l = Math.min(n.len, clock - n.start);
                if (l > 3) {
                    if (glints.size() >= POOL) {
                        glints.remove(0);
                    }
                    glints.add(new float[]{n.x + n.c * l, n.y + n.s * l, 3 + random.nextFloat() * 5, 0});
                    break;
                }
            }
        }
        wanted = 0;
        if (stamp("o") == stamp || marks == null) {
            growing = run.ink.down;
            for (Needle n : needles) {
                growing |= clock - n.start < n.len;
            }
            marks = new Needles(needles.size());
            cost = needles.size() / 8 + 1;
        } else {
            cost = glints.size() / 4 + 1;
        }
        final List<float[]> now = new ArrayList<float[]>();
        for (float[] g : glints) {
            now.add(g.clone());
        }
        sparks = new Marks() {

            @Override
            int count() {
                return now.size();
            }

            @Override
            void at(int i, At p) {
                AlcGraphParts.copy(run.mid, p);
                p.x = now.get(i)[0];
                p.y = now.get(i)[1];
                p.k = p.m = i;
                p.id = AlcGraphParts.mix(seed(2), i);
            }

            @Override
            boolean fades() {
                return true;
            }

            @Override
            float alpha(int i) {
                return Math.max(0, 1 - now.get(i)[3] / GLINT);
            }

            @Override
            int draw(int i, GeneralPath out) {
                float[] g = now.get(i);
                float r = g[2] * (float) Math.sin(Math.PI * Math.min(1, g[3] / GLINT * 1.4f));
                for (int q = 0; q < 8; q++) {
                    double a = q * Math.PI / 4;
                    float l = q % 2 == 0 ? r : r * 0.22f, x = g[0] + (float) Math.cos(a) * l, y = g[1] + (float) Math.sin(a) * l;
                    if (q == 0) {
                        out.moveTo(x, y);
                    } else {
                        out.lineTo(x, y);
                    }
                }
                out.closePath();
                return 8;
            }
        };
    }

    private final class Needles extends Marks {

        private final int n;
        private final float at = clock;

        Needles(int n) {
            this.n = n;
        }

        @Override
        int count() {
            return n;
        }

        @Override
        void at(int i, At p) {
            AlcGraphParts.copy(needles.get(i).at, p);
        }

        @Override
        boolean fades() {
            return true;
        }

        @Override
        float alpha(int i) {
            return Math.max(110, 240 - needles.get(i).depth * 40) / 240f;
        }

        @Override
        int draw(int i, GeneralPath out) {
            Needle q = needles.get(i);
            float l = Math.min(q.len, at - q.start), w = q.half * Math.min(1, 0.4f + l / Math.max(1, q.len));
            if (!(l > 0)) {
                return 0;
            }
            out.moveTo(q.x - q.s * w, q.y + q.c * w);
            out.lineTo(q.x + q.s * w, q.y - q.c * w);
            out.lineTo(q.x + q.c * l, q.y + q.s * l);
            out.closePath();
            return 3;
        }
    }
}
