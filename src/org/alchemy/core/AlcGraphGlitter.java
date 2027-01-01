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
import org.alchemy.core.AlcGraphParts.Path;

/**
 * Kinseam: what the Glitter brush is made of, as a node: four-point stars and specks strewn along a line, each twinkling at a pace
 * of its own, that flash with the hi-hats and the high notes.
 */
final class AlcGraphGlitter {

    private AlcGraphGlitter() {
    }

    private static final int TONES = 3, MOST = 20000;

    static final class Glitter extends AlcGraphLife.Living {

        /** the sparkles: the place on the line each belongs to, which way is across there, and how far along it is */
        private float[] x = new float[64], y = new float[64], nx = new float[64], ny = new float[64];
        private int[] path = new int[64], at = new int[64];
        private int n;
        private Path[] of;
        private float every, time, flash, high;

        @Override
        boolean lives() {
            return on("twinkle", "flash");
        }

        @Override
        boolean step(float dt) {
            time += dt * share("twinkle") * 4;
            flash = hat ? 1 : flash * (float) Math.exp(-dt * 9);
            high = playing ? run.music.now("Highs") : 0;
            return share("twinkle") > 0 || share("flash") * (flash + high) > 0.01f;
        }

        private void strew(Path[] in, float step) {
            if (every == step && Arrays.equals(of, in)) {
                return;
            }
            of = in.clone();
            every = step;
            n = 0;
            for (int k = 0; k < in.length; k++) {
                Path a = in[k];
                float left = 0;   // to the next one
                for (int i = 1; i < a.n && n < MOST; i++) {
                    float dx = a.xs[i] - a.xs[i - 1], dy = a.ys[i] - a.ys[i - 1], d = (float) Math.sqrt(dx * dx + dy * dy);
                    for (; left < d && n < MOST; left += step) {
                        add(a.xs[i - 1] + dx * left / d, a.ys[i - 1] + dy * left / d, -dy / d, dx / d, k, i);
                    }
                    left -= d;
                }
                if (a.n == 1) {
                    add(a.xs[0], a.ys[0], 0, 1, k, 0);
                }
            }
        }

        private void add(float px, float py, float ax, float ay, int k, int i) {
            if (n == x.length) {
                x = Arrays.copyOf(x, n * 2);
                y = Arrays.copyOf(y, n * 2);
                nx = Arrays.copyOf(nx, n * 2);
                ny = Arrays.copyOf(ny, n * 2);
                path = Arrays.copyOf(path, n * 2);
                at = Arrays.copyOf(at, n * 2);
            }
            x[n] = px;
            y[n] = py;
            nx[n] = ax;
            ny[n] = ay;
            path[n] = k;
            at[n++] = i;
        }

        /** from the middle, as often as a bell curve has it, about -2..2 */
        private static float bell(long seed, int k) {
            return (AlcGraphParts.chance(seed, k) + AlcGraphParts.chance(seed + 1, k) + AlcGraphParts.chance(seed + 2, k) - 1.5f) * 2;
        }

        @Override
        void make() {
            strew(pathsIn(), 20 / Math.max(0.1f, now("density")));
            cost = n / 2 + 1;
            marks = new Strewn(1);
        }

        /** The sparkles in three sheets, one for each tone, whole or cut along the line */
        private final class Strewn extends Marks {

            private final int steps;
            private final long seed = seed(0);
            private final float size = now("size"), width = now("width"), stars = share("stars"), pale = share("pale"), boost = share("flash") * (flash * 0.9f + high * 0.6f);

            Strewn(int steps) {
                this.steps = steps;
            }

            @Override
            int count() {
                return n == 0 ? 0 : TONES * steps;
            }

            @Override
            Marks cut(int steps) {
                return new Strewn(Math.max(1, Math.min(steps, 60 / TONES)));
            }

            @Override
            int sheet(int i) {
                return i / steps;
            }

            @Override
            int row(int i) {
                return i % steps;
            }

            @Override
            void at(int i, At p) {
                int k = Math.min(n - 1, (int) ((i % steps + 0.5f) / steps * n));
                of[path[k]].at(at[k], p);
            }

            /** the colour itself, a pale tint of it, and white */
            @Override
            Color tint(int i, Color c) {
                int tone = sheet(i);
                if (tone != 1) {
                    return tone == 0 ? c : Color.WHITE;
                }
                float[] hsb = Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), null);
                return Color.getHSBColor(hsb[0], hsb[1] * 0.4f, Math.min(1, hsb[2] * 0.35f + 0.65f));
            }

            @Override
            int draw(int i, GeneralPath out) {
                int tone = sheet(i), s = i % steps, to = (int) ((long) (s + 1) * n / steps), had = 0;
                for (int k = (int) ((long) s * n / steps); k < to; k++) {
                    float t = AlcGraphParts.chance(seed + 5, k);
                    if ((t >= pale ? 0 : t < pale * 0.45f ? 1 : 2) != tone) {
                        continue;
                    }
                    float w = (float) Math.sin(AlcGraphParts.chance(seed + 6, k) * 6.283f + time * (0.6f + 1.8f * AlcGraphParts.chance(seed + 7, k)) * 3);
                    w = w > 0 ? w * w * w : 0;
                    boolean star = AlcGraphParts.chance(seed + 8, k) < stars;
                    float c = AlcGraphParts.chance(seed + 9, k);
                    float r = size * (star ? 0.4f + 0.6f * c * c : 0.15f + 0.25f * c) * Math.min(1.8f, 0.4f + 0.75f * w + boost * (0.4f + 0.6f * w));
                    if (r < 0.3f) {
                        continue;
                    }
                    float off = bell(seed + 10, k) * width * 0.4f;
                    AlcDotSprites.outline(out, star ? AlcDotSprites.STAR : AlcDotSprites.SPECK, x[k] + nx[k] * off + (AlcGraphParts.chance(seed + 13, k) - 0.5f) * width * 0.3f,
                            y[k] + ny[k] * off + (AlcGraphParts.chance(seed + 14, k) - 0.5f) * width * 0.3f, r);
                    had += 8;
                }
                return had;
            }
        }
    }
}
