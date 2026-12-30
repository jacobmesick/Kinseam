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
 * Kinseam: what Harmonic Stipple, Harmonic Smoke and Smoke Drift are made of, as nodes. Music stipple: shading that the music puts
 * down dot by dot. Smoke puffs: soft puffs that pour off a line and curl away. Smoke wisps: a bundle of fine lines that curls apart.
 */
final class AlcGraphSmoke {

    private AlcGraphSmoke() {
    }

    /** A place on some lines, so far along them all, and which way is across there (0, 0: a tap, there is none) */
    static final class Spot {

        Path on;
        int i;
        float x, y, nx, ny;

        boolean find(Path[] in, float d) {
            int k = 0;
            while (k < in.length - 1 && d > in[k].len) {
                d -= in[k++].len;
            }
            if (in.length == 0 || in[k].n == 0) {
                return false;
            }
            on = in[k];
            float u = on.len > 0 ? Math.max(0, Math.min(1, d / on.len)) : 0;
            int a = 0, b = on.n - 1;
            while (a < b) {
                int m = (a + b) >>> 1;
                if (on.u[m] < u) {
                    a = m + 1;
                } else {
                    b = m;
                }
            }
            i = a;
            int from = Math.max(0, i - 1);
            float w = on.u[i] - on.u[from], t = w > 0 ? (u - on.u[from]) / w : 1;
            x = on.xs[from] + (on.xs[i] - on.xs[from]) * t;
            y = on.ys[from] + (on.ys[i] - on.ys[from]) * t;
            int p = Math.max(0, i - 2), q = Math.min(on.n - 1, i + 1);
            float dx = on.xs[q] - on.xs[p], dy = on.ys[q] - on.ys[p], l = (float) Math.sqrt(dx * dx + dy * dy);
            nx = l < 1e-3f ? 0 : -dy / l;
            ny = l < 1e-3f ? 0 : dx / l;
            return true;
        }
    }

    private static float length(Path[] in) {
        float l = 0;
        for (Path a : in) {
            l += a.len;
        }
        return l;
    }

    // ---------------------------------------------------------------- Music stipple

    static final class Stipple extends AlcGraphLife.Living {

        private static final int MOST = 9000, GRAINS = 600;
        /** loud music shades it in so many seconds; the grain blinks this often, and longer after a hi-hat */
        private static final float FILLS = 8, BLINK = 1 / 30f, HAT = 0.12f;

        /** a dot: how far along, how far across (-1..1), a little along again, how big, and is it grain that twinkles */
        private static final class Dot {

            float d, off, along, r;
        }

        private final List<Dot> settled = new ArrayList<Dot>(), grain = new ArrayList<Dot>();
        private float carry = 3, laid, blink, since = 9;
        private int target, shown = -1;
        private long tick, changed, looked;
        private float bassy, mids, highs;
        private Marks grains;
        private Random random;
        private Path[] was;

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            super.begin(g, n);
            random = new Random(seed(0));
        }

        @Override
        boolean lives() {
            return true;
        }

        @Override
        boolean step(float dt) {
            bassy = bass + 0.05f;
            mids = run.music.range(400, 2500) + 0.05f;
            highs = Math.min(1, run.music.now("Highs"));
            since = hat ? 0 : since + dt;
            boolean go = false;
            if (settled.size() + grain.size() < target) {
                carry += dt * target / FILLS * (0.05f + 1.4f * level);
                go = carry >= Math.max(1, settled.size() / 60);   // (a big one is worked out again a few times a second, not for every dot)
            }
            blink += dt;
            if (blink >= BLINK && !grain.isEmpty()) {
                blink %= BLINK;
                tick++;
                return true;
            }
            return go;
        }

        /** the settled dots rest while only the grain twinkles */
        @Override
        long stamp(String out) {
            if (looked != stamp) {
                looked = stamp;
                if (stamp != own || carry >= 1 && settled.size() + grain.size() < target) {
                    changed = stamp;
                }
            }
            return "grain".equals(out) ? stamp : changed;
        }

        @Override
        Marks marks(String out) {
            return "grain".equals(out) ? grains : marks;
        }

        private void put(float from, float to, float scale, float share, float b, float m, float h) {
            Dot q = new Dot();
            q.d = from + random.nextFloat() * (to - from);
            q.off = Math.max(-1, Math.min(1, (float) random.nextGaussian() * 0.45f));
            q.along = (random.nextFloat() - 0.5f) * 3;
            float pick = random.nextFloat() * (b + m + h);
            boolean fine = pick >= b + m;
            q.r = scale * (pick < b ? 1.6f + random.nextFloat() * 1.4f : !fine ? 0.9f + random.nextFloat() * 0.7f : 0.4f + random.nextFloat() * 0.35f);
            (fine && grain.size() < GRAINS && random.nextFloat() < share ? grain : settled).add(q);
        }

        @Override
        void make() {
            final Path[] in = pathsIn();
            float width = now("width"), scale = (0.4f + now("dot") / 25) * run.ink.scale, len = length(in), share = share("grain");
            target = in.length == 0 ? 0 : Math.min(MOST, (int) ((Math.max(1, len) * width + width * width * 0.8f) * share("density") * 0.02f / (scale * scale) + 10));
            int had = settled.size() + grain.size(), more = target - had;
            boolean all = set("fills").index(run.mid) == 1;
            if (!all) {
                more = Math.min(more, (int) carry);
                carry -= Math.max(0, more);
            }
            for (int i = 0; i < more; i++) {
                if (all) {
                    put(had < target / 2 ? laid : 0, len, scale, share, 0.4f, 0.35f, 0.4f);   // under the pen: on what is new
                } else {
                    put(0, len, scale, share, bassy, mids, highs + 0.05f);
                }
            }
            carry = Math.min(carry, 1);
            laid = len;
            final float half = width / 2, show = 0.25f + 0.6f * highs + (since < HAT ? 0.4f : 0);
            grains = new Dots(in, grain, grain.size(), half, show, seed(1) + tick);
            if (settled.size() != shown || !Arrays.equals(was, in) || changed == stamp) {
                shown = settled.size();
                was = in.clone();
                marks = new Dots(in, settled, shown, half, 1, 0);
            }
            cost = more + grain.size() / 4 + 1;
        }

        private final class Dots extends Marks {

            private final Path[] in;
            private final List<Dot> dots;
            private final int n;
            private final float half, show;
            private final long seed;
            private final Spot q = new Spot();

            Dots(Path[] in, List<Dot> dots, int n, float half, float show, long seed) {
                this.in = in;
                this.dots = dots;
                this.n = n;
                this.half = half;
                this.show = show;
                this.seed = seed;
            }

            @Override
            int count() {
                return n;
            }

            @Override
            void at(int i, At p) {
                if (q.find(in, dots.get(i).d)) {
                    q.on.at(q.i, p);
                    p.k = p.m = i;
                }
            }

            @Override
            int draw(int i, GeneralPath out) {
                Dot d = dots.get(i);
                if (show < 1 && AlcGraphParts.chance(seed, i) >= show || !q.find(in, d.d)) {
                    return 0;
                }
                float off = d.off * half, x = q.x + q.nx * off + q.ny * d.along, y = q.y + q.ny * off - q.nx * d.along;
                if (q.nx == 0 && q.ny == 0) {   // a tap: a round patch
                    double a = d.along / 3 * Math.PI * 2;
                    x = q.x + (float) Math.cos(a) * Math.abs(off);
                    y = q.y + (float) Math.sin(a) * Math.abs(off);
                }
                AlcLab.dot(out, x, y, d.r);
                return 4;
            }
        }
    }

    // ---------------------------------------------------------------- Smoke puffs

    static final class Puffs extends AlcGraphLife.Living {

        /** the puffs a few strokes share, the least each of many has, and in how many steps of note and of strength they are drawn */
        private static final int ALL = 1400, EACH = ALL / 8, NOTES = 8, SOLID = 6;

        private static final class Puff {

            float x, y, vx, vy, age, life, r, note;
        }

        private final List<Puff> puffs = new ArrayList<Puff>();
        private float carry, due, time, note = 0.5f;
        private int more = 6, strokes = 1;
        private Random random;

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            super.begin(g, n);
            random = new Random(seed(0));
            AlcGraphTrail.count(run);
        }

        @Override
        boolean lives() {
            return true;
        }

        @Override
        boolean step(float dt) {
            strokes = AlcGraphTrail.many(run);
            due += dt;
            time += dt;
            note = Math.max(0, Math.min(1, run.music.note()));
            carry += now("amount") * 1.2f * (0.1f + 1.4f * level) * dt;
            more += (int) carry;
            carry -= (int) carry;
            if (kick && now("bursts") > 0) {
                more += Math.round((4 + now("amount") / 8) * now("bursts") / 50);
            }
            return true;
        }

        private void puff(Path[] in, float len, Spot q) {
            if (!q.find(in, random.nextFloat() * len)) {
                return;
            }
            Puff p = new Puff();
            p.x = q.x + (random.nextFloat() - 0.5f) * 4;
            p.y = q.y + (random.nextFloat() - 0.5f) * 4;
            double a = random.nextFloat() * Math.PI * 2;
            float speed = 10 + random.nextFloat() * 30;
            p.vx = (float) Math.cos(a) * speed;
            p.vy = (float) Math.sin(a) * speed - now("rise") * 0.6f;
            p.life = Math.max(0.1f, now("life") * (0.6f + 0.8f * random.nextFloat()));
            p.r = now("size") * (0.6f + 0.7f * random.nextFloat()) * (1.2f - 0.5f * note);
            p.note = Math.max(0, Math.min(0.999f, note + (random.nextFloat() - 0.5f) * 0.15f));
            puffs.add(p);
        }

        @Override
        void make() {
            Path[] in = pathsIn();
            float dt = Math.min(0.1f, due), len = length(in), rise = now("rise"), push = (30 + now("swirl") * 2.2f) * dt, slow = (float) Math.exp(-dt * 0.9);
            due = 0;
            Spot q = new Spot();
            int most = Math.max(EACH, ALL / Math.max(1, strokes));
            for (; more > 0 && puffs.size() < most; more--) {
                puff(in, len, q);
            }
            more = 0;
            final GeneralPath[] paths = new GeneralPath[NOTES * SOLID];
            int n = 0;
            for (Puff p : puffs) {
                p.age += dt;
                float t = p.age / p.life;
                if (t >= 1) {
                    continue;
                }
                double a = AlcNoise.noise(p.x * 0.006, p.y * 0.006, time * 0.35) * Math.PI * 2;
                p.vx = (p.vx + (float) Math.cos(a) * push) * slow;
                p.vy = (p.vy + (float) Math.sin(a) * push - rise * 0.9f * dt) * slow;
                p.x += p.vx * dt;
                p.y += p.vy * dt;
                float solid = t < 0.1f ? t / 0.1f : (1 - t) / 0.9f;
                int k = (int) (p.note * NOTES) * SOLID + Math.min(SOLID - 1, (int) (solid * SOLID));
                if (paths[k] == null) {
                    paths[k] = new GeneralPath(GeneralPath.WIND_NON_ZERO);
                }
                AlcLab.dot(paths[k], p.x, p.y, p.r * (0.5f + 2.2f * t));
                puffs.set(n++, p);
            }
            puffs.subList(n, puffs.size()).clear();
            cost = n / 2 + 1;
            final float turn = share("notes") / 3;
            marks = new Marks() {

                @Override
                int count() {
                    return paths.length;
                }

                @Override
                void at(int i, At p) {
                    AlcGraphParts.copy(run.mid, p);
                    p.k = row(i);
                    p.u = p.k / (NOTES - 1f);
                    p.slot = p.k;
                    p.slots = NOTES;
                }

                @Override
                int row(int i) {
                    return i / SOLID;
                }

                @Override
                int sheet(int i) {
                    return i;
                }

                @Override
                boolean fades() {
                    return true;
                }

                @Override
                float alpha(int i) {
                    return (i % SOLID + 1f) / SOLID;
                }

                /** low notes to one side of its colour, high ones to the other */
                @Override
                Color tint(int i, Color c) {
                    if (!(turn > 0)) {
                        return c;
                    }
                    float[] h = Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), null);
                    return Color.getHSBColor(h[0] + (row(i) / (NOTES - 1f) - 0.5f) * turn, Math.max(0.45f, h[1]), Math.max(0.65f, h[2]));
                }

                @Override
                int draw(int i, GeneralPath out) {
                    if (paths[i] == null) {
                        return 0;
                    }
                    out.append(paths[i], false);
                    return 4;
                }
            };
        }
    }

    // ---------------------------------------------------------------- Smoke wisps

    static final class Wisps extends AlcGraphLife.Living {

        private static final float STEP = 3;

        private static final class Wisp {

            float off, wobble, dark, solid, width;
            /** how far each of its points has drifted */
            float[] dx = new float[0], dy = dx;
            /** where they are now */
            float[] xs, ys;
            int n;
        }

        private Wisp[] wisps = new Wisp[0];
        private float due, time, gust, age, loud;
        private Random random;
        private boolean gone;

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            super.begin(g, n);
            random = new Random(seed(0));
        }

        @Override
        boolean lives() {
            return true;
        }

        @Override
        boolean step(float dt) {
            time += dt;
            gust = kick ? 1 : gust * (float) Math.exp(-dt * 4);
            loud = bass;
            if (run.ink.down || gone) {
                return false;
            }
            due += dt;
            age += dt;
            return true;
        }

        @Override
        boolean spent() {
            return gone;
        }

        private Wisp[] wisps(int n) {
            Wisp[] l = Arrays.copyOf(wisps, n);
            for (int i = 0; i < n; i++) {
                Wisp w = l[i] == null ? new Wisp() : l[i];
                if (l[i] == null || n != wisps.length) {
                    w.off = (n == 1 ? 0 : i / (n - 1f) - 0.5f) + (random.nextFloat() - 0.5f) * 0.3f;
                    w.wobble = random.nextFloat() * 100;
                    w.dark = 0.8f + random.nextFloat() * 0.4f;
                    w.solid = 0.12f + random.nextFloat() * 0.25f;
                    w.width = 0.5f + random.nextFloat() * 1.1f;
                }
                l[i] = w;
            }
            return l;
        }

        @Override
        void make() {
            Path[] in = pathsIn();
            int many = Math.max(1, Math.round(now("wisps")));
            if (wisps.length != many) {
                wisps = wisps(many);
            }
            float life = now("life"), t = life > 0 ? age / life : 0, dt = Math.min(0.1f, due), fray = (4 + 30 * t) * dt;
            due = 0;
            gone = t >= 1;
            if (gone || in.length == 0) {
                marks = null;
                return;
            }
            // the lines' points at least STEP apart: which line each is on, and which point of it (the first of a line: ~ that)
            int n = 0, all = 0;
            for (Path a : in) {
                all += a.n;
            }
            int[] keep = new int[all];
            final Path[] on = new Path[all];
            for (Path a : in) {
                for (int i = 0, last = -1; i < a.n; i++) {
                    if (last < 0 || Math.hypot(a.xs[i] - a.xs[last], a.ys[i] - a.ys[last]) >= STEP) {
                        keep[n] = last < 0 ? ~i : i;
                        on[n++] = a;
                        last = i;
                    }
                }
            }
            float width = now("width"), ramp = Math.min(1, age * 1.5f), g = share("gust"), speed = (6 + now("drift") * 0.9f) * (1 + g * (1.6f * gust + 0.8f * loud)) * dt * ramp;
            float up = now("rise") * 0.6f * (0.4f + t) * dt * ramp, back = life > 0 ? 1 : (float) Math.exp(-0.35 * dt);
            long seed = seed(0);
            double z = time * 0.15 + AlcGraphParts.chance(seed, 1) * 1000;
            for (int k = 0; k < many; k++) {
                Wisp w = wisps[k];
                if (w.dx.length != n) {
                    w.dx = Arrays.copyOf(w.dx, n);
                    w.dy = Arrays.copyOf(w.dy, n);
                }
                w.n = n;
                w.xs = new float[n];
                w.ys = new float[n];
                double breeze = z + w.wobble * 0.07;   // every wisp curls on its own
                for (int i = 0; i < n; i++) {
                    Path a = on[i];
                    int j = Math.max(keep[i], ~keep[i]), b = keep[i] < 0 ? j : Math.max(keep[i - 1], ~keep[i - 1]);
                    float ax = a.xs[j] - a.xs[b], ay = a.ys[j] - a.ys[b], l = (float) Math.sqrt(ax * ax + ay * ay);
                    float off = width * (w.off + AlcNoise.noise(a.u[j] * a.len * 0.03, w.wobble, 0) * 0.15f);
                    float x = a.xs[j] + (l > 0 ? -ay / l : 0) * off + (AlcGraphParts.chance(seed + k, 2 * i) - 0.5f) * 0.8f;
                    float y = a.ys[j] + (l > 0 ? ax / l : 1) * off + (AlcGraphParts.chance(seed + k, 2 * i + 1) - 0.5f) * 0.8f;
                    if (dt > 0) {
                        double px = (x + w.dx[i]) * 0.006, py = (y + w.dy[i]) * 0.006;
                        float cx = AlcNoise.noise(px, py + 0.5, breeze) - AlcNoise.noise(px, py - 0.5, breeze), cy = AlcNoise.noise(px - 0.5, py, breeze) - AlcNoise.noise(px + 0.5, py, breeze);
                        w.dx[i] = (w.dx[i] + cx * speed + (random.nextFloat() - 0.5f) * fray * ramp) * back;
                        w.dy[i] = (w.dy[i] + cy * speed - up + (random.nextFloat() - 0.5f) * fray * ramp) * back;
                    }
                    w.xs[i] = x + w.dx[i];
                    w.ys[i] = y + w.dy[i];
                }
            }
            cost = many * n / 4 + 1;
            marks = new Lines(wisps, keep, in[0], (float) Math.pow(1 - t, 1.3), 1 + 6 * t);
        }

        /** the wisps, each a line with a weight, a strength and a shade of its own */
        private static final class Lines extends Marks {

            private final Wisp[] wisps;
            private final int[] keep;
            private final Path of;
            private final float left, wide;

            Lines(Wisp[] wisps, int[] keep, Path of, float left, float wide) {
                this.wisps = wisps;
                this.keep = keep;
                this.of = of;
                this.left = left;
                this.wide = wide;
            }

            @Override
            int count() {
                return wisps.length;
            }

            @Override
            void at(int i, At p) {
                of.middle(p);
                p.k = p.m = i;
                p.u = wisps.length < 2 ? 0.5f : i / (wisps.length - 1f);
                p.line = i;
                p.of = 0;
            }

            @Override
            int sheet(int i) {
                return i;
            }

            @Override
            boolean fades() {
                return true;
            }

            @Override
            float alpha(int i) {
                return wisps[i].solid * left;
            }

            @Override
            Color tint(int i, Color c) {
                float k = wisps[i].dark;
                return new Color(Math.min(255, Math.round(c.getRed() * k)), Math.min(255, Math.round(c.getGreen() * k)), Math.min(255, Math.round(c.getBlue() * k)));
            }

            @Override
            float width() {
                return 1;
            }

            @Override
            float width(int sheet) {
                return sheet < wisps.length ? wisps[sheet].width * wide : 1;
            }

            @Override
            int draw(int i, GeneralPath out) {
                Wisp w = wisps[i];
                if (w.n < 1) {
                    return 0;
                }
                for (int k = 0; k < w.n; k++) {
                    boolean last = k + 1 == w.n || keep[k + 1] < 0;
                    if (keep[k] < 0) {
                        out.moveTo(w.xs[k], w.ys[k]);
                    }
                    if (last) {
                        out.lineTo(w.xs[k], w.ys[k]);
                    } else if (keep[k] >= 0) {
                        out.quadTo(w.xs[k], w.ys[k], (w.xs[k] + w.xs[k + 1]) / 2, (w.ys[k] + w.ys[k + 1]) / 2);
                    }
                }
                return w.n * 2;
            }
        }
    }
}
