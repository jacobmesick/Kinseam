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
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.alchemy.core.AlcGraphParts.At;
import org.alchemy.core.AlcGraphParts.Marks;
import org.alchemy.core.AlcGraphParts.Path;

/**
 * Kinseam: what the Storm Clouds brush is made of, as a node: billows heaped along the line that churn slowly, lit from inside by lightning on the drums.
 * All of a cloud's shades come from the one colour its layer has.
 */
final class AlcGraphCloud extends AlcGraphLife.Living {

    private static final int SHADOW = 0, HAZE = 1, BANDS = 3, CLOUD = 2 + BANDS * 3, OUTER = CLOUD, INNER = CLOUD + 1, ALL = CLOUD + 2;

    private static final class Billow {

        /** what its edges' noise is made of, kept while it holds */
        final Edge[] edges = new Edge[EDGES];
        float x, y, r, base, seed, depth;
        int puff;
        boolean sub;
    }

    /** The clouds along one line: they are heaped up as the pen moves on */
    private static final class Bank {

        final long id;
        final Random random;
        float next;

        Bank(long id, long seed) {
            this.id = id;
            random = new Random(seed);
        }
    }

    private final List<Bank> banks = new ArrayList<Bank>();
    private final List<Billow> billows = new ArrayList<Billow>();
    /** middle x, y, size, point of the ink */
    private final List<float[]> puffs = new ArrayList<float[]>();
    private Random random;
    private float clock, flashAge = 99, boltAge = 99, power;
    private int lit = -1;
    private boolean odd, bright, wasBright, flashes;
    private long flashed;
    private GeneralPath bolt = new GeneralPath();
    private Marks flash, strike;

    @Override
    void begin(AlcGraph g, AlcGraph.Node n) {
        super.begin(g, n);
        random = new Random(seed(0));
        odd = (seed(0) & 1) == 0;
    }

    @Override
    boolean lives() {
        return true;
    }

    @Override
    Marks marks(String out) {
        return "flash".equals(out) ? flash : "bolt".equals(out) ? strike : marks;
    }

    @Override
    long stamp(String out) {
        if (flashes) {
            flashed = stamp;
            flashes = false;
        }
        return "flash".equals(out) || "bolt".equals(out) ? flashed : stamp;
    }

    /** it churns so slowly that every other frame will do, but not while it flashes */
    @Override
    boolean step(float dt) {
        if (run.ink.down || puffs.isEmpty()) {
            flashes = true;
            return false;
        }
        flashAge += dt;
        boltAge += dt;
        float storm = share("storm");
        if (kick && random.nextFloat() < 0.25f + 0.75f * storm) {
            strike(1);
        } else if (snare && random.nextFloat() < 0.15f + 0.6f * storm) {
            strike(0.65f);
        } else if (level > 0.5f && random.nextFloat() < storm * 1.2f * dt) {
            strike(0.4f);
        }
        wasBright = bright;
        bright = flashAge < 0.6f || boltAge < 0.3f;
        flashes |= bright || wasBright;
        boolean boils = now("boil") > 0;
        clock += boils ? dt * (0.35f + (playing || kick || snare ? 0.4f + level * 1.5f : 0)) : 0;
        odd = !odd;
        return bright || wasBright || boils && odd;
    }

    private void strike(float hard) {
        flashAge = 0;
        power = hard;
        lit = random.nextInt(puffs.size());
        if (random.nextFloat() < share("bolts") * hard) {
            boltAge = 0;
            bolt = bolt(puffs.get(lit));
        }
    }

    /** a strike, a dip, a second smaller flash, then gone */
    private static float flicker(float t) {
        return t < 0 || t > 0.6f ? 0 : Math.min(1, (float) Math.exp(-t * 14) + (t > 0.09f ? 0.6f * (float) Math.exp(-(t - 0.09f) * 10) : 0));
    }

    private GeneralPath bolt(float[] p) {
        GeneralPath g = new GeneralPath();
        float x = p[0] + (random.nextFloat() - 0.5f) * p[2] * 0.4f, y = p[1] + p[2] * 0.45f, len = p[2] * (1.5f + random.nextFloat() * 2.5f), drift = (random.nextFloat() - 0.5f) * 0.8f;
        g.moveTo(x, y);
        int n = 7 + random.nextInt(5);
        for (int i = 1; i <= n; i++) {
            x += (drift + (random.nextFloat() - 0.5f) * 1.6f) * len / n;
            y += len / n * (0.7f + random.nextFloat() * 0.6f);
            g.lineTo(x, y);
            if (random.nextFloat() < 0.25f) {
                float fx = x, fy = y;
                for (int j = 0; j < 3; j++) {
                    fx += (random.nextFloat() - 0.3f) * len / n * (random.nextBoolean() ? 1 : -1);
                    fy += len / n * 0.6f;
                    g.lineTo(fx, fy);
                }
                g.moveTo(x, y);
            }
        }
        return g;
    }

    /** billows heaped up from a base, some into a tower, with smaller ones on their tops */
    private void puff(Random r, float x, float y, float size, int ink, boolean flat, int tops) {
        int at = puffs.size();
        float s = size * (0.7f + r.nextFloat() * 0.6f), base = flat ? y + s * 0.3f : Float.MAX_VALUE, lift = 0;
        puffs.add(new float[]{x, y, s, ink});
        boolean tower = r.nextFloat() < 0.3f;
        int n = tower ? 5 + r.nextInt(3) : 3 + r.nextInt(3);
        List<Billow> main = new ArrayList<Billow>();
        for (int i = 0; i < n; i++) {
            Billow b = new Billow();
            float turn = (float) (Math.PI + r.nextFloat() * Math.PI), far = s * (0.15f + r.nextFloat() * 0.6f);
            lift += tower ? s * (0.12f + r.nextFloat() * 0.14f) : 0;
            b.x = x + (float) Math.cos(turn) * far * 1.3f * (tower ? 1 - 0.04f * i : 1);
            b.y = y + (float) Math.sin(turn) * far * 0.85f - lift;
            b.r = s * (0.34f + r.nextFloat() * 0.4f) * (tower ? 1.1f - 0.05f * i : 1);
            b.seed = r.nextFloat() * 500;
            b.base = flat ? Math.min(base, b.y + b.r * 0.55f) : base;
            b.puff = at;
            b.depth = tower ? Math.min(1, 0.25f + 0.12f * i + r.nextFloat() * 0.3f) : r.nextFloat();
            billows.add(b);
            main.add(b);
        }
        Billow belly = new Billow();
        belly.x = x + (r.nextFloat() - 0.5f) * s * 0.3f;
        belly.y = y + s * 0.1f;
        belly.r = s * 0.55f;
        belly.seed = r.nextFloat() * 500;
        belly.base = base;
        belly.puff = at;
        billows.add(belly);
        for (Billow m : main) {
            for (int k = 0; k < tops; k++) {
                Billow b = new Billow();
                float turn = (float) (Math.PI * (1.2 + r.nextFloat() * 0.6));
                b.r = m.r * (0.32f + r.nextFloat() * 0.22f);
                b.x = m.x + (float) Math.cos(turn) * (m.r - b.r * 0.6f);
                b.y = m.y + (float) Math.sin(turn) * (m.r - b.r * 0.6f);
                b.seed = r.nextFloat() * 500;
                b.base = Float.MAX_VALUE;   // these stay round
                b.puff = at;
                b.sub = true;
                b.depth = Math.min(1, m.depth + 0.2f + r.nextFloat() * 0.25f);
                billows.add(b);
            }
        }
    }

    private void heap() {
        boolean flat = set("base").index(run.mid) == 0;
        int tops = Math.round(share("puffy") * 3);
        for (Path a : pathsIn()) {
            if (a.n < 1) {
                continue;
            }
            Bank b = null;
            for (Bank o : banks) {
                b = o.id == a.id ? o : b;
            }
            if (b == null) {
                banks.add(b = new Bank(a.id, seed(a.id)));
            }
            AlcGraphSmoke.Spot q = new AlcGraphSmoke.Spot();
            Path[] one = {a};
            At p = new At();
            while (b.next <= a.len) {
                q.find(one, b.next);
                a.at(q.i, p);
                float size = Math.max(4, set("size").at(p));
                puff(b.random, q.x, q.y, size, p.ink, flat, tops);
                b.next += Math.max(4, size * 0.55f);
            }
        }
    }

    @Override
    void make() {
        heap();
        final float bright = share("flash"), env = flicker(flashAge) * power, depth = share("depth"), strong = boltAge < 0.3f ? flicker(boltAge) : 0;
        final Blobs[] p = new Blobs[ALL];
        for (int k = 0; k < ALL; k++) {
            p[k] = new Blobs();
        }
        float[] span = billows(p, env);
        final float top = span[0], tall = Math.max(1, span[1] - span[0]);
        cost = billows.size() + 1;
        final int ink = puffs.isEmpty() ? 0 : (int) puffs.get(puffs.size() / 2)[3];
        marks = new Marks() {

            @Override
            int count() {
                return puffs.isEmpty() ? 0 : CLOUD;
            }

            /** how far to the front: 0 shadow, 1 the nearest billows */
            @Override
            void at(int i, At at) {
                place(at, ink);
                at.slot = i < 2 ? 0 : (i - 2) / 3;
                at.slots = BANDS;
                at.u = at.slot / (BANDS - 1f);
            }

            @Override
            int sheet(int i) {
                return i + 1;
            }

            @Override
            boolean fades() {
                return true;
            }

            /** the backs of billows, their bodies, and the light on them, a row at a time */
            @Override
            float alpha(int i) {
                int band = (i - 2) / 3, part = (i - 2) % 3;
                return i == SHADOW ? 0.6f : i == HAZE ? 0.12f : part == 0 ? depth * (band == 0 ? 0.25f : 0.5f) : part == 1 ? 0.96f
                        : Math.min(1, (0.3f + 0.6f * depth) * (1 + depth * (band - 1) * 0.2f) * (1 + 2.5f * env * bright));
            }

            private Color of(int i, Color c, boolean end) {
                float[] h = Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), null);
                int part = (i - 2) % 3;
                float f = 1 + depth * ((i - 2) / 3 - 1) * 0.2f;
                if (i < 2) {
                    return hsb(h[0], h[1], h[2] * (i == SHADOW ? 0.35f : 0.8f));
                }
                if (part == 0) {
                    return hsb(h[0], h[1], h[2] * f * 0.35f);
                }
                if (part == 1) {
                    return end ? hsb(h[0], h[1], h[2] * f * (1 - depth * 0.75f)) : hsb(h[0], h[1] * 0.6f, h[2] * f * 1.15f + 0.08f);
                }
                Color k = hsb(h[0], h[1] * 0.25f, h[2] * 0.4f + 0.62f);
                return end ? new Color(k.getRed(), k.getGreen(), k.getBlue(), 0) : k;
            }

            @Override
            Color tint(int i, Color c) {
                return c == null ? c : of(i, c, false);
            }

            @Override
            Color tintTo(int i, Color c) {
                return c == null ? c : of(i, c, true);
            }

            /** bodies darken downwards, and the light on them fades */
            @Override
            float[] blend(int i) {
                int part = (i - 2) % 3;
                return i < 2 || part == 0 ? null : new float[]{0, part == 1 ? top + tall * 0.25f : top, 0, part == 1 ? top + tall : top + tall * 0.75f, (i - 2) / 3};
            }

            @Override
            int draw(int i, GeneralPath out) {
                return p[i].addTo(out);
            }
        };
        flash = new Marks() {

            @Override
            int count() {
                return env * bright > 0.004f ? 2 : 0;
            }

            @Override
            void at(int i, At at) {
                place(at, ink);
            }

            @Override
            int sheet(int i) {
                return i + 1;
            }

            @Override
            boolean fades() {
                return true;
            }

            @Override
            float alpha(int i) {
                return bright * env * (i == 0 ? 0.35f : 0.8f);
            }

            /** further out it takes on more colour */
            @Override
            Color tint(int i, Color c) {
                if (i == 1 || c == null) {
                    return c;
                }
                float[] h = Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), null);
                return hsb(h[0], h[1] == 0 ? 0 : h[1] + 0.2f, h[2]);
            }

            @Override
            int draw(int i, GeneralPath out) {
                return p[OUTER + i].addTo(out);
            }
        };
        final GeneralPath line = bolt;
        final float wide = 2.2f * run.ink.scale;
        strike = new Marks() {

            @Override
            int count() {
                return strong > 0.004f ? 1 : 0;
            }

            @Override
            void at(int i, At at) {
                place(at, ink);
            }

            @Override
            float width() {
                return wide;
            }

            @Override
            boolean fades() {
                return true;
            }

            @Override
            float alpha(int i) {
                return strong;
            }

            @Override
            int draw(int i, GeneralPath out) {
                out.append(line, false);
                return 30;
            }
        };
    }

    private void place(At p, int ink) {
        float[] q = puffs.get(puffs.size() / 2);
        p.x = q[0];
        p.y = q[1];
        p.angle = 0;
        p.u = 0;
        p.ink = ink;
        p.id = seed(0);
    }

    private static Color hsb(float h, float s, float b) {
        return Color.getHSBColor(h, Math.max(0, Math.min(1, s)), Math.max(0, Math.min(1, b)));
    }

    /** One layer's outlines: x, y pairs, and how many corners each has */
    private static final class Blobs {

        private float[] xy = new float[256];
        private int[] sides = new int[64];
        private int n, count;

        void room(int corners) {
            if (n + corners * 2 > xy.length) {
                xy = java.util.Arrays.copyOf(xy, Math.max(xy.length * 2, n + corners * 2));
            }
            if (count == sides.length) {
                sides = java.util.Arrays.copyOf(sides, count * 2);
            }
        }

        int addTo(GeneralPath out) {
            for (int s = 0, at = 0; s < count; s++) {
                out.moveTo(xy[at], xy[at + 1]);
                at += 2;
                for (int k = 1; k < sides[s]; k++, at += 2) {
                    out.lineTo(xy[at], xy[at + 1]);
                }
                out.closePath();
            }
            return n / 2;
        }
    }

    /** work out every billow for now; how high and how low they reach */
    private float[] billows(Blobs[] p, float env) {
        float boil = share("boil"), rg = share("rough") * 0.22f, t = clock, top = Float.MAX_VALUE, bottom = -Float.MAX_VALUE, z = t * 0.22f;
        float[] fp = lit >= 0 && lit < puffs.size() ? puffs.get(lit) : null;
        for (Billow b : billows) {
            float r = b.r * (1 + boil * 0.16f * noise(t * 0.35f, b.seed, 1.7f));
            float bx = b.x + boil * 5 * noise(t * 0.3f, b.seed + 40, 3.1f), by = b.y + boil * 3 * noise(t * 0.3f, b.seed + 80, 4.3f), sd = b.seed;
            top = Math.min(top, by - r);
            bottom = Math.max(bottom, Math.min(b.base, by + r));
            int band = 2 + Math.min(BANDS - 1, (int) (b.depth * BANDS)) * 3;
            if (!b.sub) {
                blob(edge(b, 0), p[SHADOW], bx + r * 0.06f, by + r * 0.3f, r * 0.9f, rg, sd, b.base + r * 0.12f, z);
                blob(edge(b, 1), p[HAZE], bx, by, r * 1.2f, rg * 1.3f, sd + 7, b.base + r * 0.08f, z);
            }
            blob(edge(b, 2), p[band], bx + r * 0.06f, by + r * 0.03f, r * 1.06f, rg, sd + 3, b.base, z);
            blob(edge(b, 2), p[band + 1], bx, by, r, rg, sd + 3, b.base, z);
            blob(edge(b, 3), p[band + 2], bx - r * 0.16f, by - r * 0.2f, r * (b.sub ? 0.7f : 0.62f), rg, sd + 19, b.base - r * 0.25f, z);
            if (env > 0.01f && fp != null) {
                float d = (float) Math.hypot(bx - fp[0], by - fp[1]), reach = fp[2] * (1.6f + 1.2f * power), k = 1 - d / reach;
                if (k > 0) {
                    blob(edge(b, 2), p[OUTER], bx, by, r * (0.8f + 0.4f * k), rg, sd + 3, b.base, z);
                    if (k > 0.35f) {
                        blob(edge(b, 4), p[INNER], bx, by - r * 0.1f, r * (0.3f + 0.5f * k), rg, sd + 5, b.base, z);
                    }
                }
            }
        }
        return top > bottom ? new float[]{0, 1} : new float[]{top, bottom};
    }

    /** a billow's edges: shadow, haze, body (its rim and glow too), sunlit side, inner glow */
    private static final int EDGES = 5;

    /**
     * Kinseam: one edge's noise. It slides so slowly through time that each point stays between the same two layers
     * of the noise for seconds, and between them the noise is a short sum. The sum's parts are kept and only the
     * sum is worked out each frame: the same edges, for a fraction of the work.
     */
    private static final class Edge {

        int sides, cell1, cell2;
        final float[] k = new float[22 * 8], out = new float[22];
        float z = Float.NaN;

        float[] at(int sides, float seed, float z) {
            if (sides == this.sides && z == this.z) {
                return out;
            }
            float z1 = 0.5f + z, z2 = 2.5f + z * 1.6f;
            int f1 = ffloor(z1), f2 = ffloor(z2);
            float[] cs = COS[sides], sn = SIN[sides];
            if (sides != this.sides || f1 != cell1) {
                for (int i = 0; i < sides; i++) {
                    parts(cs[i] * 1.7f + seed, sn[i] * 1.7f + seed * 0.37f, f1, k, i * 8);
                }
                cell1 = f1;
            }
            if (sides != this.sides || f2 != cell2) {
                for (int i = 0; i < sides; i++) {
                    parts(cs[i] * 4f + seed, sn[i] * 4f, f2, k, i * 8 + 4);
                }
                cell2 = f2;
            }
            this.sides = sides;
            this.z = z;
            float d1 = z1 - f1, d2 = z2 - f2, w1 = fade(d1), w2 = fade(d2);
            for (int i = 0, o = 0; i < sides; i++, o += 8) {
                float a = k[o] + k[o + 1] * d1, b = k[o + 2] + k[o + 3] * (d1 - 1);
                float c = k[o + 4] + k[o + 5] * d2, d = k[o + 6] + k[o + 7] * (d2 - 1);
                out[i] = a + w1 * (b - a) + 0.5f * (c + w2 * (d - c));
            }
            return out;
        }
    }

    private static Edge edge(Billow b, int which) {
        Edge e = b.edges[which];
        return e != null ? e : (b.edges[which] = new Edge());
    }

    /**
     * A lumpy billow: a circle whose edge is pushed in and out by noise, flattened
     * underneath at the cloud's base. All wound the same way so overlaps merge.
     */
    private static void blob(Edge edge, Blobs p, float x, float y, float r, float rough, float seed, float base, float z) {
        if (y - r > base) {
            return;
        }
        int sides = r < 8 ? 10 : r < 30 ? 16 : 22;
        float[] cs = COS[sides], sn = SIN[sides];
        float[] nz = edge.at(sides, seed, z);
        p.room(sides);
        for (int k = 0; k < sides; k++) {
            float ca = cs[k], sa = sn[k];
            float rr = r * (1 + rough * nz[k]);
            float px = x + rr * ca, py = Math.min(base, y + rr * sa);
            p.xy[p.n++] = px;
            p.xy[p.n++] = py;
        }
        p.sides[p.count++] = sides;
    }

    // Kinseam: the angles are always the same few, so their cos/sin are worked out once
    private static final float[][] COS = new float[23][], SIN = new float[23][];

    static {
        for (int sides : new int[]{10, 16, 22}) {
            COS[sides] = new float[sides];
            SIN[sides] = new float[sides];
            for (int k = 0; k < sides; k++) {
                double a = k * Math.PI * 2 / sides;
                COS[sides][k] = (float) Math.cos(a);
                SIN[sides][k] = (float) Math.sin(a);
            }
        }
    }

    private static final int[] P = new int[512];

    static {
        Random r = new Random(1234);
        int[] p = new int[256];
        for (int i = 0; i < 256; i++) {
            p[i] = i;
        }
        for (int i = 255; i > 0; i--) {
            int j = r.nextInt(i + 1), t = p[i];
            p[i] = p[j];
            p[j] = t;
        }
        for (int i = 0; i < 512; i++) {
            P[i] = p[i & 255];
        }
    }

    private static float fade(float t) {
        return t * t * t * (t * (t * 6 - 15) + 10);
    }

    private static float lerp(float t, float a, float b) {
        return a + t * (b - a);
    }

    private static float grad(int h, float x, float y, float z) {
        h &= 15;
        float u = h < 8 ? x : y, v = h < 4 ? y : (h == 12 || h == 14 ? x : z);
        return ((h & 1) == 0 ? u : -u) + ((h & 2) == 0 ? v : -v);
    }

    /** floor for floats, without the trip through double (same results) */
    private static int ffloor(float v) {
        int i = (int) v;
        return v < i ? i - 1 : i;
    }

    /** The noise at x, y between layers fz and fz + 1, as parts: k0 + k1 dz on the lower, k2 + k3 (dz - 1) on the upper */
    private static void parts(float x, float y, int fz, float[] k, int o) {
        int fx = ffloor(x), fy = ffloor(y);
        int X = fx & 255, Y = fy & 255, Z = fz & 255;
        x -= fx;
        y -= fy;
        float u = fade(x), v = fade(y);
        int A = P[X] + Y, AA = P[A] + Z, AB = P[A + 1] + Z, B = P[X + 1] + Y, BA = P[B] + Z, BB = P[B + 1] + Z;
        for (int up = 0; up < 2; up++) {
            int a = P[AA + up], b = P[BA + up], c = P[AB + up], d = P[BB + up];
            k[o + up * 2] = lerp(v, lerp(u, grad(a, x, y, 0), grad(b, x - 1, y, 0)), lerp(u, grad(c, x, y - 1, 0), grad(d, x - 1, y - 1, 0)));
            k[o + up * 2 + 1] = lerp(v, lerp(u, grad(a, 0, 0, 1), grad(b, 0, 0, 1)), lerp(u, grad(c, 0, 0, 1), grad(d, 0, 0, 1)));
        }
    }

    static float noise(float x, float y, float z) {
        int fx = ffloor(x), fy = ffloor(y), fz = ffloor(z);
        int X = fx & 255, Y = fy & 255, Z = fz & 255;
        x -= fx;
        y -= fy;
        z -= fz;
        float u = fade(x), v = fade(y), w = fade(z);
        int A = P[X] + Y, AA = P[A] + Z, AB = P[A + 1] + Z, B = P[X + 1] + Y, BA = P[B] + Z, BB = P[B + 1] + Z;
        return lerp(w, lerp(v, lerp(u, grad(P[AA], x, y, z), grad(P[BA], x - 1, y, z)),
                lerp(u, grad(P[AB], x, y - 1, z), grad(P[BB], x - 1, y - 1, z))),
                lerp(v, lerp(u, grad(P[AA + 1], x, y, z - 1), grad(P[BA + 1], x - 1, y, z - 1)),
                lerp(u, grad(P[AB + 1], x, y - 1, z - 1), grad(P[BB + 1], x - 1, y - 1, z - 1))));
    }
}
