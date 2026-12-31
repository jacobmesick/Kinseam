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
 * Kinseam: what the Lightning brush is made of, as a node: a new bolt strikes along the line on every hit, flickers and is gone.
 */
final class AlcGraphBolt extends AlcGraphLife.Living {

    static final String[] ON = {"kicks", "snares", "hats", "kicks and snares", "every drum"};
    private static final float STEP = 5;
    /** how thick the main bolt, its forks and their forks are */
    private static final float[] THICK = {1, 0.55f, 0.32f};

    /** One jagged line, the main one or a fork */
    private static final class Fork {

        float[] x, y;
        /** where it leaves the main bolt, 0..1 */
        float at;
        int depth, ink;
        long id;
        Path of;
    }

    private List<Fork> bolt = new ArrayList<Fork>();
    private float age, power = 1;
    private boolean due, struck, dark = true;
    private long strikes;
    private Marks glow;

    @Override
    boolean lives() {
        return true;
    }

    @Override
    Marks marks(String out) {
        return "glow".equals(out) ? glow : marks;
    }

    @Override
    boolean step(float dt) {
        if (run.ink.down) {
            return false;
        }
        int on = set("on").index(run.mid);
        boolean k = kick && (on == 0 || on >= 3), s = snare && (on == 1 || on >= 3), h = hat && (on == 2 || on == 4);
        age += dt;
        if (!struck || k || s || h) {
            due = true;
            power = struck && !k && !s ? 0.6f : 1;
            dark = false;
            return true;
        }
        if (dark || set("stays").index(run.mid) == 1) {
            return false;
        }
        dark = age >= Math.max(0.02f, now("fade"));
        return true;
    }

    /** jagged by halves: big bends first, then smaller ones; the ends stay put */
    private static void jag(float[] x, float[] y, float wild, Random random) {
        int n = x.length;
        if (n < 3) {
            return;
        }
        float all = 0;
        for (int i = 1; i < n; i++) {
            all += (float) Math.hypot(x[i] - x[i - 1], y[i] - y[i - 1]);
        }
        float[] off = new float[n], ox = x.clone(), oy = y.clone();
        halve(off, 0, n - 1, all * wild * 0.3f, random);
        for (int i = 1; i < n - 1; i++) {
            float o = off[i] + (random.nextFloat() - 0.5f) * wild * 12, dx = ox[i + 1] - ox[i - 1], dy = oy[i + 1] - oy[i - 1], l = (float) Math.sqrt(dx * dx + dy * dy);
            if (l > 1e-3f) {
                x[i] = ox[i] - dy / l * o;
                y[i] = oy[i] + dx / l * o;
            }
        }
    }

    private static void halve(float[] off, int a, int b, float by, Random random) {
        if (b - a < 2) {
            return;
        }
        int m = (a + b) / 2;
        off[m] = (off[a] + off[b]) / 2 + (random.nextFloat() * 2 - 1) * by;
        halve(off, a, m, by * 0.62f, random);
        halve(off, m, b, by * 0.62f, random);
    }

    private void fork(List<Fork> all, Fork from, float wild, float forks, Random random) {
        if (from.depth > 1 || forks <= 0) {
            return;
        }
        int n = from.x.length;
        float chance = forks * (from.depth == 0 ? 0.09f : 0.05f);
        for (int i = 2; i < n - 3 && all.size() < 600; i++) {
            if (random.nextFloat() >= chance) {
                continue;
            }
            int j = Math.min(n - 1, i + 6);
            double dir = Math.atan2(from.y[j] - from.y[i], from.x[j] - from.x[i]) + (random.nextBoolean() ? 1 : -1) * Math.toRadians(20 + random.nextFloat() * 40);
            int m = Math.max(3, (int) (Math.max(15, (n - i) * STEP * (0.15f + random.nextFloat() * 0.3f) / (from.depth + 1)) / STEP));
            Fork f = new Fork();
            f.x = new float[m];
            f.y = new float[m];
            for (int k = 0; k < m; k++) {
                f.x[k] = from.x[i] + (float) Math.cos(dir) * k * STEP;
                f.y[k] = from.y[i] + (float) Math.sin(dir) * k * STEP;
            }
            jag(f.x, f.y, Math.min(1, wild + 0.2f), random);
            f.depth = from.depth + 1;
            f.at = from.depth == 0 ? i / (n - 1f) : from.at;
            f.of = from.of;
            f.ink = from.of.ink[Math.round(f.at * (from.of.n - 1))];
            f.id = AlcGraphParts.mix(from.id, i);
            all.add(f);
            fork(all, f, wild, forks, random);
        }
    }

    /** the line it strikes along, with a point every few pixels; a tap is struck from above */
    private Fork line(Path a, Random random) {
        Fork f = new Fork();
        f.of = a;
        f.id = seed(a.id);
        if (a.len < 15) {
            float x = a.xs[0] + (random.nextFloat() - 0.5f) * 200, y = Math.min(0, a.ys[0] - 100);
            int n = Math.max(3, (int) (Math.hypot(a.xs[0] - x, a.ys[0] - y) / STEP) + 1);
            f.x = new float[n];
            f.y = new float[n];
            for (int i = 0; i < n; i++) {
                f.x[i] = x + (a.xs[0] - x) * i / (n - 1);
                f.y[i] = y + (a.ys[0] - y) * i / (n - 1);
            }
            return f;
        }
        int n = (int) (a.len / STEP) + 2;
        f.x = new float[n];
        f.y = new float[n];
        AlcGraphSmoke.Spot q = new AlcGraphSmoke.Spot();
        Path[] one = {a};
        for (int i = 0; i < n; i++) {
            q.find(one, i == n - 1 ? a.len : i * STEP);
            f.x[i] = q.x;
            f.y[i] = q.y;
        }
        return f;
    }

    @Override
    void make() {
        if (run.ink.down) {   // the way it will strike
            List<Fork> way = new ArrayList<Fork>();
            for (Path a : pathsIn()) {
                if (a.len >= 15) {
                    way.add(line(a, null));
                }
            }
            marks = new Lines(way, 1, 0.27f, false, 1, 0);
            glow = null;
            return;
        }
        if (due) {
            due = false;
            struck = true;
            age = 0;
            strikes++;
            bolt = new ArrayList<Fork>();
            float wild = share("wild"), forks = share("forks");
            for (Path a : pathsIn()) {
                if (a.n < 1) {
                    continue;
                }
                Random random = new Random(AlcGraphParts.mix(seed(a.id), strikes));
                Fork f = line(a, random);
                jag(f.x, f.y, wild, random);
                bolt.add(f);
                fork(bolt, f, wild, forks, random);
            }
        }
        float strong = 1;
        if (set("stays").index(run.mid) == 0) {
            float t = age / Math.max(0.02f, now("fade"));
            strong = t >= 1 ? 0 : (float) Math.exp(-3.2f * t);
            if (set("flicker").index(run.mid) == 1 && t < 0.6f) {
                strong *= Math.sin(t * 40) > 0.3 ? 1 : 0.35f;
            }
        }
        float wide = Math.max(0.3f, now("width")) * (0.7f + 0.5f * power), turn = now("cycle") * ((run.music.hits("Kick random") + run.music.hits("Snare random")) % 360);
        List<Fork> show = strong <= 0 ? new ArrayList<Fork>() : bolt;
        cost = show.size() * 3 + 1;
        marks = new Lines(show, wide, strong * (0.6f + 0.4f * power), false, 1, turn);
        glow = new Lines(show, wide, strong, true, 1, turn);
    }

    /** the bolt, or the light round it: a wide line and a narrower one under each; the finest forks lowest */
    private static final class Lines extends Marks {

        private final List<Fork> of;
        private final float wide, strong, turn;
        private final boolean light;
        /** mark by mark: which line, and which stretch of it */
        private final int[] which;
        private final int cuts;

        Lines(List<Fork> of, float wide, float strong, boolean light, int cuts, float turn) {
            this.of = of;
            this.wide = wide;
            this.strong = strong;
            this.light = light;
            this.cuts = cuts;
            this.turn = turn;
            int[] w = new int[of.size() * (light ? 2 : 1) * cuts];
            int n = 0;
            for (int s = 0; s < (light ? 6 : 3); s++) {
                int depth = 2 - (light ? s / 2 : s);
                for (int i = 0; i < of.size(); i++) {
                    if (of.get(i).depth == depth) {
                        for (int c = 0; c < (depth == 0 ? cuts : 1); c++) {
                            w[n++] = i << 9 | s << 6 | c;
                        }
                    }
                }
            }
            which = java.util.Arrays.copyOf(w, n);
        }

        @Override
        Marks cut(int steps) {
            return new Lines(of, wide, strong, light, Math.max(1, Math.min(63, steps)), turn);
        }

        @Override
        int count() {
            return which.length;
        }

        private Fork fork(int i) {
            return of.get(which[i] >> 9);
        }

        private int from(int i, int more) {
            Fork f = fork(i);
            return f.depth > 0 ? more * (f.x.length - 1) : ((which[i] & 63) + more) * (f.x.length - 1) / cuts;
        }

        @Override
        int sheet(int i) {
            return which[i] >> 6 & 7;
        }

        @Override
        float width() {
            return wide;
        }

        @Override
        float width(int s) {
            return Math.max(0.5f, wide * (light ? THICK[2 - s / 2] * (s % 2 == 0 ? 5 : 2.4f) : THICK[2 - s]));
        }

        @Override
        boolean fades() {
            return true;
        }

        @Override
        float alpha(int i) {
            return strong * (!light ? 1 : sheet(i) % 2 == 0 ? 40 / 255f : 90 / 255f);
        }

        @Override
        void at(int i, At p) {
            Fork f = fork(i);
            int m = (from(i, 0) + from(i, 1)) / 2;
            p.x = f.x[m];
            p.y = f.y[m];
            p.angle = (float) Math.atan2(f.y[f.y.length - 1] - f.y[0], f.x[f.x.length - 1] - f.x[0]);
            p.u = f.depth > 0 ? f.at : m / (f.x.length - 1f);
            p.ink = f.depth > 0 ? f.ink : f.of.ink[Math.round(p.u * (f.of.n - 1))];
            p.k = p.m = which[i] >> 9;
            p.id = f.id;
        }

        /** a little further round the colour wheel on every hit */
        @Override
        Color tint(int i, Color c) {
            if (turn == 0 || c == null) {
                return c;
            }
            float[] h = Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), null);
            return Color.getHSBColor(h[0] + turn / 360, h[1], h[2]);
        }

        @Override
        int draw(int i, GeneralPath out) {
            Fork f = fork(i);
            int a = from(i, 0), b = from(i, 1);
            out.moveTo(f.x[a], f.y[a]);
            for (int k = a + 1; k <= b; k++) {
                out.lineTo(f.x[k], f.y[k]);
            }
            return b - a + 1;
        }
    }
}
