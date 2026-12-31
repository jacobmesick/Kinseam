/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.alchemy.core.AlcGraphParts.At;
import org.alchemy.core.AlcGraphParts.Path;

/** Kinseam: the Flow Field brush as nodes: its lines, and the dance that the old brushes' Music button gave their strokes */
final class AlcGraphField {

    private AlcGraphField() {
    }

    /** the old brushes' Beat: bass and kicks together, 0..1 */
    private static float drive(float bass, float beat) {
        return (1.5f * bass + 1.2f * beat) / 2.7f;
    }

    /** how fast a kick's flash dies, s */
    private static final double FLASH = 0.14;

    /** Lines that start round the path and wander through an unseen field, side by side */
    static final class FieldLines extends AlcGraphLife.Living {

        /** px a step, and steps a point */
        private static final float STEP = 2;
        private static final int EVERY = 3, MAX_LINES = 4000;
        /** a step when the field moves all the time, px: a point each */
        private static final float LONG_STEP = 4;

        /** the lines that start at one place */
        private static final class Dab {

            float x, y, longer;
            Path[] lines;
        }

        private List<Dab> dabs = new ArrayList<Dab>();
        private float beat;
        private double stirred, was = -1;
        /** how far the kicks have swung the whole field round, and how fast it swings */
        private double swung, swinging;
        private int kicks;
        private boolean smooth;

        @Override
        boolean lives() {
            return on("stir", "swing", "breathe");
        }

        @Override
        boolean step(float dt) {
            beat = kick ? 1 : beat * (float) Math.exp(-dt / FLASH);
            float stir = share("stir"), swing = share("swing");
            boolean moved = share("breathe") > 0;
            if (kick && swing > 0) {
                swinging += (AlcGraphParts.chance(seed(0) + 9, kicks++) < 0.5f ? 6 : -6) * swing;
            }
            if (Math.abs(swung) + Math.abs(swinging) > 1e-3) {   // a spring brings it back
                swinging += (-8 * swung - 3 * swinging) * dt;
                swung += swinging * dt;
                moved = true;
            }
            if (stir > 0 && playing) {
                stirred += dt * stir * (0.02 + 0.25 * level + 0.35 * drive(bass, beat));
                moved = true;
            }
            return moved;
        }

        @Override
        void make() {
            Path[] in = pathsIn();
            float spacing = Math.max(1, now("spacing")), spread = now("spread"), scale = 1 / (Math.max(1, now("scale")) * 20 * run.ink.scale), twist = now("twist"), length = now("length");
            float breathe = share("breathe");
            length *= 1 + breathe * (1.6f * bass - 0.8f);   // (at 50: from 0.6 to 1.4 times)
            int all = Math.round(now("all"));
            smooth = set("kind").index(run.mid) == 1;
            if (all > 0) {
                few(in, all, spread, scale, twist, length);
                return;
            }
            int density = Math.max(1, Math.round(now("density")));
            boolean keep = settled(spacing, spread, scale, twist, length, density, now("field"), now("drift"), smooth ? 1 : 0) && was == stirred + swung;
            was = stirred + swung;
            int max = Math.max(1, (int) (MAX_LINES * run.longest) / density), had = dabs.size(), n = 0, made = 0;
            List<Path> out = new ArrayList<Path>();
            At p = new At();
            for (Path a : in) {
                double next = 0;
                for (int i = 0; i < a.n; i++) {
                    double s = a.u[i] * a.len;
                    if (i > 0 && s < next) {
                        continue;
                    }
                    if (n >= max) {
                        trimmed = max * density;
                        break;
                    }
                    next = s + spacing;
                    a.at(i, p);
                    Dab d = n < had ? dabs.get(n) : new Dab();
                    if (n >= had) {
                        dabs.add(d);
                        d.longer = drive(bass, beat);
                    }
                    if (!keep || d.lines == null || d.x != p.x || d.y != p.y) {
                        d.x = p.x;
                        d.y = p.y;
                        d.lines = lines(p, n, a.id, density, spread, scale, twist, length * (1 + 2.7f * d.longer * share("beat")));
                        made++;
                    }
                    for (Path l : d.lines) {
                        out.add(l);
                    }
                    n++;
                }
            }
            while (dabs.size() > n) {
                dabs.remove(dabs.size() - 1);
            }
            cost = made * density * (int) (length / STEP / EVERY) / 8 + 1;
            paths = out.toArray(new Path[0]);
        }

        /** so many lines, however long the paths are, each from a place of its own along them */
        private void few(Path[] in, int all, float spread, float scale, float twist, float length) {
            float total = 0;
            for (Path a : in) {
                total += a.len;
            }
            List<Path> out = new ArrayList<Path>();
            At p = new At();
            long seed = seed(0);
            for (int k = 0; k < all && in.length > 0; k++) {
                float d = AlcGraphParts.chance(seed + 5, k) * total;
                int j = 0;
                while (j < in.length - 1 && d > in[j].len) {
                    d -= in[j++].len;
                }
                Path a = in[j];
                float u = a.len > 0 ? Math.min(1, d / a.len) : 0;
                int i = 0, to = a.n - 1;
                while (i < to) {
                    int m = (i + to) >>> 1;
                    if (a.u[m] < u) {
                        i = m + 1;
                    } else {
                        to = m;
                    }
                }
                a.at(i, p);
                for (Path l : lines(p, k, a.id, 1, spread, scale, twist, length)) {
                    out.add(l);
                }
            }
            cost = all * (int) (length / LONG_STEP) / 8 + 1;
            paths = out.toArray(new Path[0]);
        }

        private Path[] lines(At from, int dab, long path, int density, float spread, float scale, float twist, float length) {
            Random r = new Random(AlcGraphParts.mix(seed(path), dab));
            float z = now("field") + dab * share("drift") * 0.02f + (float) stirred, w = run.ink.cx > 0 ? run.ink.cx * 2 + 50 : 1e6f, h = run.ink.cy > 0 ? run.ink.cy * 2 + 50 : 1e6f;
            boolean quick = lives();
            float step = quick ? LONG_STEP : STEP;
            int steps = Math.min(2000, Math.round(length / step)), every = quick ? 1 : EVERY;
            List<Path> out = new ArrayList<Path>();
            for (int k = 0; k < density; k++) {
                double a0 = r.nextDouble() * Math.PI * 2;
                float d = r.nextFloat() * spread, x = from.x + (float) Math.cos(a0) * d, y = from.y + (float) Math.sin(a0) * d;
                float[] xs = new float[steps / every + 1], ys = new float[steps / every + 1];
                xs[0] = x;
                ys[0] = y;
                int n = 1;
                for (int s = 0; s < steps && x > -50 && y > -50 && x < w && y < h; s++) {
                    double angle = (smooth ? AlcNoise.fbm(x * scale, y * scale, z, 2) : AlcFieldNoise.at(x * scale, y * scale, z)) * Math.PI * 2 * twist + swung;
                    x += Math.cos(angle) * step;
                    y += Math.sin(angle) * step;
                    if (s % every == every - 1) {
                        xs[n] = x;
                        ys[n++] = y;
                    }
                }
                if (n > 2) {
                    int[] ink = new int[n];
                    java.util.Arrays.fill(ink, from.ink);
                    out.add(new Path(n, xs, ys, null, ink, AlcGraphParts.mix(path + salt, dab * 64L + k)));
                }
            }
            return out.toArray(new Path[0]);
        }
    }

    /** What Music does to an old brush's strokes: the beat swells each line about its middle, and the sound wave ripples along it */
    static final class Dance extends AlcGraphLife.Living {

        private float beat, phase, grow = 1, ripple;
        private boolean moved;

        @Override
        boolean lives() {
            return on("swell", "ripple");
        }

        @Override
        boolean step(float dt) {
            beat = kick ? 1 : beat * (float) Math.exp(-dt / FLASH);
            grow = 1 + 0.8f * drive(bass, beat) * share("swell");
            ripple = (26 * level + 18 * beat) * share("ripple") * run.ink.scale;
            phase += (0.25f + 1.5f * level) * dt * 30;
            boolean had = moved;
            moved = !run.ink.down && (grow > 1.0005f || ripple > 0.01f);   // (it waits for the pen to lift)
            return moved || had;
        }

        @Override
        void make() {
            Path[] in = pathsIn();
            if (!moved) {
                paths = in;
                return;
            }
            float[] wave = run.music.wave();
            int len = wave == null ? 0 : wave.length;
            float peak = 0.0001f;
            for (int i = 0; i < len; i++) {
                peak = Math.max(peak, Math.abs(wave[i]));
            }
            Path[] out = new Path[in.length];
            int points = 0;
            for (int k = 0; k < in.length; k++) {
                Path a = in[k];
                float x0 = Float.MAX_VALUE, y0 = x0, x1 = -x0, y1 = -x0, own = AlcGraphParts.chance(seed(a.id), 7) * 6.283f;
                for (int i = 0; i < a.n; i++) {
                    x0 = Math.min(x0, a.xs[i]);
                    x1 = Math.max(x1, a.xs[i]);
                    y0 = Math.min(y0, a.ys[i]);
                    y1 = Math.max(y1, a.ys[i]);
                }
                float cx = (x0 + x1) / 2, cy = (y0 + y1) / 2;
                float[] xs = new float[a.n], ys = new float[a.n];
                for (int i = 0; i < a.n; i++) {
                    float nx = 0, ny = 0;
                    if (i > 0) {
                        float dx = a.xs[i] - a.xs[i - 1], dy = a.ys[i] - a.ys[i - 1], l = (float) Math.sqrt(dx * dx + dy * dy);
                        if (l > 0.001f) {
                            nx = -dy / l;
                            ny = dx / l;
                        }
                    }
                    float off = ripple * (0.6f * (len > 0 ? wave[i * 7 % len] / peak : 0) + 0.4f * (float) Math.sin(i * 0.35f + phase + own));
                    xs[i] = cx + (a.xs[i] - cx) * grow + nx * off;
                    ys[i] = cy + (a.ys[i] - cy) * grow + ny * off;
                }
                out[k] = new Path(a.n, xs, ys, a.thin, a.ink, a.id).as(a);
                points += a.n;
            }
            cost = points / 16 + 1;
            paths = out;
        }
    }
}
