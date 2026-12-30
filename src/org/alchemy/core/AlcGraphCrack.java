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
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.alchemy.core.AlcGraphParts.At;
import org.alchemy.core.AlcGraphParts.Marks;
import org.alchemy.core.AlcGraphParts.Path;

/**
 * Kinseam: what the Kintsugi brush is made of, as a node: a jagged crack along the line, with side cracks, filled as if with gold.
 * It spreads once the pen lifts, faster on the drums, and light runs over it.
 */
final class AlcGraphCrack extends AlcGraphLife.Living {

    private static final float STEP = 6;
    /** how many shades the light has: seams in the same one share a shape */
    private static final int LIGHTS = 12;

    /** One crack: its middle line and half widths; where on its parent it starts */
    private static final class Piece {

        float[] x, y, w, far;
        int[] ink;
        int parent = -1;
        float startAt, begun, phase;
        long id;

        float len() {
            return far[far.length - 1];
        }
    }

    private List<Piece> pieces = new ArrayList<Piece>();
    private float[] shown = new float[0];
    private float due, time, jump, longest;
    private boolean started, spreads;
    private long spread;
    private Marks shadow;

    @Override
    boolean lives() {
        return true;
    }

    @Override
    Marks marks(String out) {
        return "shadow".equals(out) ? shadow : marks;
    }

    /** once it is there only its light changes */
    @Override
    long stamp(String out) {
        if (spreads) {
            spread = stamp;
            spreads = false;
        }
        return "shadow".equals(out) ? spread : stamp;
    }

    @Override
    boolean step(float dt) {
        time += dt;
        spreads |= stamp > own;
        if (run.ink.down) {
            return false;
        }
        boolean busy = !started;
        for (int i = 0; i < shown.length && !busy; i++) {
            busy = shown[i] < pieces.get(i).len();
        }
        if (busy) {
            due += dt;
            jump = Math.min(2, jump + (kick || snare ? 1 : 0));
            spreads = true;
        }
        return busy || now("shine") > 0;
    }

    /** A jagged seam along a line, whose width swells and thins */
    private static Piece piece(float[] lx, float[] ly, int n, float most, float jag, Random random) {
        Piece p = new Piece();
        p.x = new float[n];
        p.y = new float[n];
        p.w = new float[n];
        p.far = new float[n];
        float off = 0, swell = random.nextFloat() * 6.283f;
        for (int i = 0; i < n; i++) {
            int a = Math.max(0, i - 1), b = Math.min(n - 1, i + 1);
            float dx = lx[b] - lx[a], dy = ly[b] - ly[a], l = Math.max(1e-3f, (float) Math.sqrt(dx * dx + dy * dy));
            if (random.nextFloat() < 0.45f) {
                off += (random.nextFloat() * 2 - 1) * jag;
            }
            off *= 0.7f;
            float o = i == 0 || i == n - 1 ? 0 : off, ends = (float) Math.pow(Math.max(0, Math.sin(Math.PI * i / Math.max(1f, n - 1f))), 0.6);
            p.x[i] = lx[i] - dy / l * o;
            p.y[i] = ly[i] + dx / l * o;
            p.w[i] = Math.max(0.3f, most * 0.5f * ends * (0.65f + 0.35f * (float) Math.sin(swell + i * 0.35f) + (random.nextFloat() - 0.5f) * 0.3f));
            if (i > 0) {
                p.far[i] = p.far[i - 1] + (float) Math.hypot(p.x[i] - p.x[i - 1], p.y[i] - p.y[i - 1]);
            }
        }
        p.phase = random.nextFloat();
        return p;
    }

    private void plan(Path[] in, float width, float jag, float side) {
        pieces = new ArrayList<Piece>();
        longest = 0;
        for (Path a : in) {
            int n = (int) (a.len / STEP) + 2;
            if (a.n < 2 || a.len < STEP) {
                continue;
            }
            float[] x = new float[n], y = new float[n];
            int[] ink = new int[n];
            AlcGraphSmoke.Spot q = new AlcGraphSmoke.Spot();
            Path[] one = {a};
            for (int i = 0; i < n; i++) {
                q.find(one, i == n - 1 ? a.len : i * STEP);
                x[i] = q.x;
                y[i] = q.y;
                ink[i] = a.ink[q.i];
            }
            long seed = seed(a.id);
            Random random = new Random(seed);
            Piece p = piece(x, y, n, width, jag, random);
            p.ink = ink;
            p.id = seed;
            pieces.add(p);
            branch(pieces.size() - 1, 1, jag, side, random);
        }
        for (Piece p : pieces) {
            longest = Math.max(longest, p.begun + p.len());
        }
    }

    private void branch(int from, int depth, float jag, float side, Random random) {
        Piece p = pieces.get(from);
        float chance = side * (depth == 1 ? 0.06f : 0.035f);
        for (int i = 2; i < p.x.length - 2 && pieces.size() < 400; i++) {
            if (random.nextFloat() >= chance) {
                continue;
            }
            double dir = Math.atan2(p.y[i + 1] - p.y[i - 1], p.x[i + 1] - p.x[i - 1]) + (random.nextBoolean() ? 1 : -1) * Math.toRadians(25 + random.nextFloat() * 45);
            float len = Math.min(220, p.len() * (0.07f + random.nextFloat() * 0.18f)) / depth;
            if (len < 12) {
                continue;
            }
            int n = (int) (len / STEP) + 1;
            float[] x = new float[n], y = new float[n];
            double bend = (random.nextFloat() * 2 - 1) * 0.04;
            for (int k = 0; k < n; k++) {
                x[k] = k == 0 ? p.x[i] : x[k - 1] + (float) Math.cos(dir) * STEP;
                y[k] = k == 0 ? p.y[i] : y[k - 1] + (float) Math.sin(dir) * STEP;
                dir += k == 0 ? 0 : bend;
            }
            Piece b = piece(x, y, n, 1, jag * 0.6f, random);
            for (int k = 0; k < n; k++) {
                b.w[k] = p.w[i] * 0.8f * (1 - k / Math.max(1f, n - 1f)) + 0.25f;
            }
            b.parent = from;
            b.startAt = p.far[i];
            b.begun = p.begun + b.startAt;
            b.id = AlcGraphParts.mix(p.id, i);
            b.ink = new int[n];
            Arrays.fill(b.ink, p.ink[i]);
            pieces.add(b);
            if (depth < 2) {
                branch(pieces.size() - 1, depth + 1, jag, side, random);
            }
        }
    }

    @Override
    void make() {
        float width = now("width"), jag = now("jag"), side = share("branches"), speed = now("speed");
        boolean settled = settled(width, jag, side);
        if (fresh() || !settled) {
            plan(from(), width, jag, side);
            shown = Arrays.copyOf(shown, pieces.size());
        }
        boolean at = set("grows").index(run.mid) == 1;
        if (!run.ink.down) {
            started = true;
            float on = due * (10 + speed * 4) + jump * share("hits") * (8 + speed * 0.8f);
            for (int i = 0; i < shown.length; i++) {
                Piece p = pieces.get(i);
                if (at) {
                    shown[i] = p.len();
                } else if (p.parent < 0 || shown[p.parent] >= p.startAt) {
                    shown[i] = Math.min(p.len(), shown[i] + on);
                }
            }
        }
        due = jump = 0;
        boolean down = run.ink.down;
        float high = Math.min(1, run.music.now("Highs"));
        cost = pieces.size() + 1;
        marks = new Seams(pieces, down, down ? 0 : share("shine"), high, 1, 0, 0);
        shadow = down ? null : new Seams(pieces, false, 0, 0, 1.6f, 1.2f, 1.6f);
    }

    private final class Seams extends Marks {

        private final List<Piece> of;
        private final boolean hair;
        private final float shine, high, wide, ox, oy, end = Math.max(1, longest);

        Seams(List<Piece> of, boolean hair, float shine, float high, float wide, float ox, float oy) {
            this.of = of;
            this.hair = hair;
            this.shine = shine;
            this.high = high;
            this.wide = wide;
            this.ox = ox;
            this.oy = oy;
        }

        @Override
        int count() {
            return of.size();
        }

        @Override
        void at(int i, At p) {
            Piece c = of.get(i);
            int m = c.x.length / 2;
            p.x = c.x[m];
            p.y = c.y[m];
            p.angle = (float) Math.atan2(c.y[c.y.length - 1] - c.y[0], c.x[c.x.length - 1] - c.x[0]);
            p.u = (c.begun + c.far[m]) / end;
            p.ink = c.ink[m];
            p.k = p.m = i;
            p.id = c.id;
        }

        /** light runs over each seam in its own time, and the highs brighten them all */
        @Override
        Color tint(int i, Color c) {
            if (!(shine > 0) || c == null) {
                return c;
            }
            float wave = (float) Math.sin(time * 2.5f - of.get(i).phase * 6.283f);
            float lift = Math.round(shine * (0.25f * wave + 0.6f * high) * LIGHTS) / (float) LIGHTS;
            float[] h = Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), null);
            return Color.getHSBColor(h[0], Math.max(0, Math.min(1, h[1] - Math.max(0, lift) * 0.35f)), Math.max(0, Math.min(1, h[2] + lift * 0.5f)));
        }

        @Override
        int draw(int i, GeneralPath out) {
            Piece p = of.get(i);
            int n = p.x.length;
            float shows = hair ? p.parent < 0 ? p.len() : 0 : i < shown.length ? shown[i] : 0;
            if (!(shows > 0)) {
                return 0;
            }
            int last = 0;
            while (last < n - 1 && p.far[last + 1] <= shows) {
                last++;
            }
            float tx = p.x[last], ty = p.y[last];
            if (last < n - 1) {
                float l = p.far[last + 1] - p.far[last], t = l > 0 ? (shows - p.far[last]) / l : 0;
                tx += (p.x[last + 1] - tx) * t;
                ty += (p.y[last + 1] - ty) * t;
            }
            boolean growing = shows < p.len();
            float[] rx = new float[last + 1], ry = new float[last + 1];
            for (int k = 0; k <= last; k++) {
                int a = Math.max(0, k - 1), b = Math.min(n - 1, k + 1);
                float dx = p.x[b] - p.x[a], dy = p.y[b] - p.y[a], l = Math.max(1e-3f, (float) Math.sqrt(dx * dx + dy * dy));
                float w = hair ? 0.5f : p.w[k] * wide * (growing ? Math.min(1, (last - k + 1) / 4f) : 1), nx = -dy / l * w, ny = dx / l * w;
                rx[k] = p.x[k] - nx + ox;
                ry[k] = p.y[k] - ny + oy;
                if (k == 0) {
                    out.moveTo(p.x[k] + nx + ox, p.y[k] + ny + oy);
                } else {
                    out.lineTo(p.x[k] + nx + ox, p.y[k] + ny + oy);
                }
            }
            out.lineTo(tx + ox, ty + oy);
            for (int k = last; k >= 0; k--) {
                out.lineTo(rx[k], ry[k]);
            }
            out.closePath();
            return last * 2 + 3;
        }
    }
}
