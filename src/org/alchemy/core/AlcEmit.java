/*
 * Kinseam - Emit: particles thrown off a stroke (Brush Lab's emit layer).
 * A stroke's swarm: particles born along the stroke (or at the pen) on the hits, while drawing or
 * steadily, flying by simple rules - speed in an aim, a fan around it, gravity, drag, a turbulent
 * swirl - growing or shrinking over their life, and at its end fading out or settling where they
 * stopped, as marks of the stroke. Drawn as dots, sparks (streaks along their flight), stamps or
 * soft puffs.
 *
 * Alchemy is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.geom.GeneralPath;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public final class AlcEmit {

    public static final String[] TRIGGERS = {"kick", "snare", "hats", "beat", "drawing", "steady"};
    public static final String[] PARTICLES = {"dots", "sparks", "stamps", "puffs"};
    public static final String[] AIMS = {"out", "up", "down", "along", "any"};
    /** most particles flying, and settled, in one layer of one stroke */
    public static final int LIVE_CAP = 1500, KEPT_CAP = 4000;

    /** a flying particle */
    public static final class P {

        public float x, y, vx, vy, age, life, size, angle, spin, along, hash;
    }

    /** what a layer asks for (speed px/s, fan and spin degrees, life ms, the rest 0..100 but gravity -100..100) */
    public static final class Params {

        public String aim = "out";
        public float speed = 200, fan = 40, gravity, drag = 20, life = 1200, size = 6, sizeVary = 50, spin, growth, swirl, settle;
    }

    /** a stroke's particles in one layer */
    public static final class Swarm {

        public final List<P> live = new ArrayList<P>();
        /** settled marks: x, y, size, angle, along, hash per mark */
        public float[] kept = new float[0];
        public int keptN;
        final Random rnd;
        /** steady and drawing: the part of a particle owed so far */
        public float owed;
        public float time;

        public Swarm(long seed) {
            rnd = new Random(seed * 0x9E3779B97F4A7C15L + 17);
        }
    }

    private AlcEmit() {
    }

    /** Throw count particles from random places along the stroke (xs, ys, n points), or from its last point (atPen) */
    public static void emit(Swarm sw, float[] xs, float[] ys, int n, int count, boolean atPen, Params p) {
        if (n < 1) {
            return;
        }
        float[] arc = n > 1 ? AlcLab.arc(xs, ys, n) : new float[]{0};
        float total = arc[n - 1];
        for (int c = 0; c < count && sw.live.size() < LIVE_CAP; c++) {
            Random r = sw.rnd;
            float s = atPen ? total : r.nextFloat() * total;
            int i = 0;
            while (i < n - 2 && arc[i + 1] < s) {
                i++;
            }
            int j = Math.min(n - 1, i + 1);
            float seg = arc[j] - arc[i];
            float t = seg > 1e-6f ? (s - arc[i]) / seg : 0;
            float x = xs[i] + (xs[j] - xs[i]) * t, y = ys[i] + (ys[j] - ys[i]) * t;
            float tx = xs[j] - xs[i], ty = ys[j] - ys[i];
            float tl = (float) Math.hypot(tx, ty);
            if (tl < 1e-6f) {
                tx = 1;
                ty = 0;
            } else {
                tx /= tl;
                ty /= tl;
            }
            double base;
            String a = p.aim;
            if ("up".equals(a)) {
                base = -Math.PI / 2;
            } else if ("down".equals(a)) {
                base = Math.PI / 2;
            } else if ("along".equals(a)) {
                base = Math.atan2(ty, tx);
            } else if ("any".equals(a)) {
                base = r.nextFloat() * Math.PI * 2;
            } else {
                // out: either side of the stroke
                base = Math.atan2(tx, -ty) + (r.nextBoolean() ? 0 : Math.PI);
            }
            double ang = base + Math.toRadians(p.fan) * (r.nextFloat() - 0.5);
            float sp = p.speed * (0.5f + r.nextFloat());
            P q = new P();
            q.x = x;
            q.y = y;
            q.vx = (float) Math.cos(ang) * sp;
            q.vy = (float) Math.sin(ang) * sp;
            q.life = Math.max(0.05f, p.life / 1000f * (0.7f + 0.6f * r.nextFloat()));
            float v = Math.max(0, Math.min(100, p.sizeVary)) / 100f;
            q.size = Math.max(0.3f, p.size * (1 - v + 2 * v * r.nextFloat()));
            q.angle = r.nextFloat() * 360;
            q.spin = p.spin * (r.nextFloat() * 2 - 1);
            q.along = total > 0 ? s / total : 0;
            q.hash = r.nextFloat();
            sw.live.add(q);
        }
    }

    /** Steady or drawing: rate particles a second for dt seconds (the fraction carried over). How many now */
    public static int owed(Swarm sw, float rate, float dt) {
        sw.owed += Math.max(0, rate) * dt;
        int k = (int) sw.owed;
        sw.owed -= k;
        return k;
    }

    /** A frame: move the particles dt seconds; those at the end of their life go, or settle (Settle %) */
    public static void step(Swarm sw, float dt, Params p) {
        sw.time += dt;
        float g = p.gravity * 6;   // px/s/s at 100: 600
        float drag = (float) Math.exp(-dt * Math.max(0, p.drag) / 20f);
        float swirl = p.swirl * 3;
        float settle = Math.max(0, Math.min(100, p.settle)) / 100f;
        List<P> live = sw.live;
        int w = 0;
        for (int i = 0; i < live.size(); i++) {
            P q = live.get(i);
            q.age += dt;
            if (q.age >= q.life) {
                if (q.hash < settle || settle >= 1) {
                    keep(sw, q, p);
                }
                continue;
            }
            if (swirl > 0) {
                // a smooth turbulent push, different for each particle
                float t = sw.time;
                q.vx += swirl * dt * (float) Math.sin(q.y * 0.021 + t * 1.3 + q.hash * 6.28);
                q.vy += swirl * dt * (float) Math.cos(q.x * 0.019 + t * 1.1 + q.hash * 6.28);
            }
            q.vy += g * dt;
            q.vx *= drag;
            q.vy *= drag;
            q.x += q.vx * dt;
            q.y += q.vy * dt;
            q.angle += q.spin * dt;
            live.set(w++, q);
        }
        while (live.size() > w) {
            live.remove(live.size() - 1);
        }
    }

    private static void keep(Swarm sw, P q, Params p) {
        if (sw.keptN >= KEPT_CAP) {
            return;
        }
        if (sw.kept.length < (sw.keptN + 1) * 6) {
            sw.kept = java.util.Arrays.copyOf(sw.kept, Math.max(60, sw.kept.length * 2));
        }
        int k = sw.keptN * 6;
        sw.kept[k] = q.x;
        sw.kept[k + 1] = q.y;
        sw.kept[k + 2] = size(q, p, 1);
        sw.kept[k + 3] = q.angle;
        sw.kept[k + 4] = q.along;
        sw.kept[k + 5] = q.hash;
        sw.keptN++;
    }

    /** a particle's size at a point of its life (0..1): Grow changes it, and without Fade it shrinks away at the end */
    public static float size(P q, Params p, float f) {
        return Math.max(0, q.size * (1 + p.growth / 100f * f));
    }

    /**
     * Add one mark to the path: a dot, a spark along (vx, vy), a stamp (unit) or a puff, at (x, y)
     * size s px across, turned angle degrees.
     */
    public static void mark(GeneralPath into, String particle, GeneralPath unit, float x, float y, float s, float angle,
            float vx, float vy, float stretch) {
        if (s <= 0.05f) {
            return;
        }
        if ("sparks".equals(particle)) {
            float v = (float) Math.hypot(vx, vy);
            float ux = v > 1e-3f ? vx / v : (float) Math.cos(Math.toRadians(angle)), uy = v > 1e-3f ? vy / v : (float) Math.sin(Math.toRadians(angle));
            float len = Math.max(s, (s + v * 0.04f) * Math.max(0.2f, stretch));
            float hw = s * 0.25f;
            // a thin diamond, its point ahead
            into.moveTo(x + ux * s * 0.5f, y + uy * s * 0.5f);
            into.lineTo(x - ux * len * 0.3f - uy * hw, y - uy * len * 0.3f + ux * hw);
            into.lineTo(x - ux * len, y - uy * len);
            into.lineTo(x - ux * len * 0.3f + uy * hw, y - uy * len * 0.3f - ux * hw);
            into.closePath();
        } else if ("stamps".equals(particle) && unit != null) {
            AlcLab.stamp(into, unit, x, y, s, (float) Math.toRadians(angle));
        } else {
            AlcLab.dot(into, x, y, s / 2);
        }
    }

    public static int indexOf(String[] a, String s) {
        for (int i = 0; i < a.length; i++) {
            if (a[i].equals(s)) {
                return i;
            }
        }
        return -1;
    }
}
