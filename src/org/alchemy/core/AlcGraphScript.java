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
import org.alchemy.core.AlcGraphParts.At;
import org.alchemy.core.AlcGraphParts.Marks;
import org.alchemy.core.AlcGraphParts.Path;

/**
 * Kinseam: what the Waveform Calligraphy brush is made of, as a node. Calligraphy: a broad nib whose ink takes the sound playing
 * while you write into its edges, and stays wet: the music pulses it, swells it, turns the nib and flicks droplets off it.
 */
final class AlcGraphScript {

    private AlcGraphScript() {
    }

    /** the sound at each point as it was written, one for each edge, -1..1 (Ink.drawn) */
    static final String[] EDGES = {"Wave left", "Wave right"};
    /** droplets a stroke has at most, and how long one lasts, seconds */
    static final int MOST = 40;
    private static final float LASTS = 0.65f;
    /** px over which a stroke's ends taper, and px of ink for each sample of the live sound */
    private static final float RAMP = 18, LIVE = 2;

    /** The sound as it is written into ink: each new point takes the next few samples back from the newest */
    static final class Recorder {

        /** samples averaged into a point: a smooth edge, and a fast buzz averages out */
        private static final int EACH = 16;
        private final int[] taken = new int[2];
        private float peak = 0.05f;
        private long heard = Long.MIN_VALUE;

        /** null: silence */
        float next(int edge, float[] wave, long now) {
            if (now != heard) {
                peak = heard == Long.MIN_VALUE ? 0.05f : peak * (float) Math.exp(-(now - heard) / 1000.0 * 1.5);
                for (int i = 0; wave != null && i < wave.length; i++) {
                    peak = Math.max(peak, Math.abs(wave[i]));
                }
                heard = now;
                taken[0] = taken[1] = 0;
            }
            if (wave == null || wave.length < EACH * 2) {
                return 0;
            }
            int rows = (wave.length - EACH / 2) / EACH, end = wave.length - edge * EACH / 2 - taken[edge]++ % rows * EACH;
            float sum = 0;
            for (int i = end - EACH; i < end; i++) {
                sum += wave[i];
            }
            return Math.max(-1, Math.min(1, sum / EACH / Math.max(peak, 0.05f)));
        }
    }

    private static float smooth(float x) {
        x = Math.max(0, Math.min(1, x));
        return x * x * (3 - 2 * x);
    }

    /** One line and its two edges */
    private static final class Script {

        final Path a;
        /** the way it goes at each point, over two points each side */
        final float[] dx, dy, left, right;

        Script(Path a) {
            this.a = a;
            dx = new float[a.n];
            dy = new float[a.n];
            left = new float[a.n];
            right = new float[a.n];
            for (int i = 0; i < a.n; i++) {
                int p = Math.max(0, i - 2), q = Math.min(a.n - 1, i + 2);
                float x = a.xs[q] - a.xs[p], y = a.ys[q] - a.ys[p], l = (float) Math.sqrt(x * x + y * y);
                dx[i] = l > 1e-6f ? x / l : i > 0 ? dx[i - 1] : 1;
                dy[i] = l > 1e-6f ? y / l : i > 0 ? dy[i - 1] : 0;
            }
        }
    }

    private static final class Drop {

        float x, y, r, age, u;
        int line;
    }

    private static void dot(GeneralPath out, float x, float y, float r) {
        float k = 0.5523f * r;
        out.moveTo(x + r, y);
        out.curveTo(x + r, y + k, x + k, y + r, x, y + r);
        out.curveTo(x - k, y + r, x - r, y + k, x - r, y);
        out.curveTo(x - r, y - k, x - k, y - r, x, y - r);
        out.curveTo(x + k, y - r, x + r, y - k, x + r, y);
        out.closePath();
    }

    static final class Calligraphy extends AlcGraphLife.Living {

        private float peak = 0.05f, beat, low, note = 0.5f, clock, wet = 1;
        private long thrown;
        private final List<Drop> drops = new ArrayList<Drop>();
        private Script[] scripts = new Script[0];
        private Marks flicked;
        /** each edge's sound, eased from point to point, and how many points that is worked out for */
        private final float[][] edges = {new float[0], new float[0]};
        private int eased;

        @Override
        boolean lives() {
            return on("wave", "swell", "tilt", "sway", "splash");
        }

        @Override
        Marks marks(String out) {
            return "drops".equals(out) ? flicked : marks;
        }

        @Override
        boolean step(float dt) {
            float dry = set("dry").at(run.mid), was = wet;
            wet = run.ink.down || !(dry > 0) ? 1 : Math.max(0, Math.min(1, 1 + dry - (run.now - run.ink.born) / 1000f));
            clock += dt;
            peak *= (float) Math.exp(-dt * 1.5);
            float[] w = run.music.wave();
            for (int i = 0; w != null && i < w.length; i++) {
                peak = Math.max(peak, Math.abs(w[i]));
            }
            beat = kick ? 1 : beat * (float) Math.exp(-dt * 6);
            low = Math.max(bass, low * (float) Math.exp(-dt * 4));
            note += (run.music.note() - note) * Math.min(1, dt * 3);
            for (int i = drops.size() - 1; i >= 0; i--) {
                Drop d = drops.get(i);
                d.age += dt / LASTS;
                if (d.age >= 1 || wet <= 0) {
                    drops.remove(i);
                }
            }
            if (hat && wet > 0 && on("splash")) {
                flick();
            }
            return wet > 0 || was > 0;
        }

        private float chance() {
            return AlcGraphParts.chance(run.ink.seed, ++thrown);
        }

        /** a hat: a few droplets off the wet ink */
        private void flick() {
            float splash = share("splash"), wide = now("width");
            for (int q = splash > 0 && scripts.length > 0 ? 1 + Math.round(splash * 3) : 0; q > 0; q--) {
                Drop d = new Drop();
                d.line = Math.min(scripts.length - 1, (int) (chance() * scripts.length));
                Script s = scripts[d.line];
                if (s.a.n < 3) {
                    continue;
                }
                if (drops.size() >= MOST) {
                    drops.remove(0);
                }
                int i = 1 + Math.min(s.a.n - 3, (int) (chance() * (s.a.n - 2)));
                float off = (wide / 2 + 2 + chance() * 14 * splash) * (chance() < 0.5f ? -1 : 1);
                d.x = s.a.xs[i] - s.dy[i] * off + (chance() - 0.5f) * 4;
                d.y = s.a.ys[i] + s.dx[i] * off + (chance() - 0.5f) * 4;
                d.r = (1.5f + chance() * 3) * (float) Math.sqrt(wide / 18);
                d.u = i;
                drops.add(d);
            }
        }

        /** the sound written into each edge, for the points there are now */
        private void ease() {
            AlcGraphParts.Ink k = run.ink;
            if (k.n < eased) {
                eased = 0;
            }
            for (int e = 0; e < 2; e++) {
                float[] raw = k.drawn.get(EDGES[e]);
                if (edges[e].length < k.n) {
                    edges[e] = java.util.Arrays.copyOf(edges[e], Math.max(64, k.n * 2));
                }
                for (int i = eased; i < k.n; i++) {
                    float was = i > 0 ? edges[e][i - 1] : 0, far = i > 0 ? (float) Math.hypot(k.xs[i] - k.xs[i - 1], k.ys[i] - k.ys[i - 1]) : 0;
                    edges[e][i] = raw == null || i >= raw.length ? 0 : was + (raw[i] - was) * (1 - (float) Math.pow(0.7, far / 3));
                }
            }
            eased = k.n;
        }

        @Override
        void make() {
            Path[] in = pathsIn();
            boolean same = in.length == scripts.length;
            for (int i = 0; same && i < in.length; i++) {
                same = scripts[i].a == in[i];
            }
            if (!same) {
                scripts = new Script[in.length];
                for (int i = 0; i < in.length; i++) {
                    scripts[i] = new Script(in[i]);
                }
            }
            ease();
            float hair = share("hair"), ink = share("ink") * 0.5f, wave = wet * share("wave") * 0.6f, tilt = share("tilt"), sway = share("sway");
            float swell = 1 + wet * share("swell") * (0.5f * beat + 0.25f * low), ramp = RAMP * run.ink.scale;
            // the note turns the nib; wet ink sways a little too, so it breathes in silence
            double turn = wet * (tilt * (note - 0.5) * 1.4 + sway * 0.2 * Math.sin(clock * 0.9));
            float[] live = wave > 0 ? run.music.wave() : null;
            AlcGraphNodes.Val width = set("width"), angle = set("angle");
            boolean turns = angle.op != null;
            double way = Math.toRadians(angle.at(run.mid)) + turn;
            float c = (float) Math.cos(way), s = (float) Math.sin(way), most = Math.max(peak, 0.05f);
            At p = new At();
            int points = 0;
            for (Script l : scripts) {
                Path a = l.a;
                points += a.n;
                for (int i = 0; i < a.n; i++) {
                    a.at(i, p);
                    if (turns) {
                        way = Math.toRadians(angle.at(p)) + turn;
                        c = (float) Math.cos(way);
                        s = (float) Math.sin(way);
                    }
                    float at = a.u[i] * a.len, half = width.at(p) / 2 * a.thin(i) * swell;
                    if (a.n < 2) {
                        l.left[i] = l.right[i] = Math.max(0.5f, half * Math.max(hair, 0.35f));
                        break;
                    }
                    half *= (hair + (1 - hair) * Math.abs(l.dy[i] * c - l.dx[i] * s)) * smooth(at / ramp) * smooth((a.len - at) / ramp);
                    if (live != null && live.length > 0) {
                        half *= Math.max(0.15f, 1 + wave * Math.max(-1, Math.min(1, live[live.length - 1 - (int) (at / LIVE) % live.length] / most)));
                    }
                    int k = Math.max(0, Math.min(eased - 1, a.ink[i]));
                    l.left[i] = Math.max(0.3f, half * (1 + ink * edges[0][k]));
                    l.right[i] = Math.max(0.3f, half * (1 + ink * edges[1][k]));
                }
            }
            cost = points / 8 + 1;
            marks = new Written(scripts, 1);
            flicked = new Flicked(scripts, drops.toArray(new Drop[drops.size()]));
        }
    }

    /** The ink, in one piece a line or cut along it */
    private static final class Written extends Marks {

        private final Script[] all;
        private final int steps;

        Written(Script[] all, int steps) {
            this.all = all;
            this.steps = Math.max(1, steps);
        }

        @Override
        int count() {
            return all.length * steps;
        }

        @Override
        Marks cut(int steps) {
            return new Written(all, steps);
        }

        @Override
        int row(int i) {
            return i / steps;
        }

        @Override
        void at(int i, At p) {
            Script s = all[i / steps];
            if (s.a.n > 0) {
                s.a.at((int) ((i % steps + 0.5f) / steps * (s.a.n - 1)), p);
            }
        }

        @Override
        int draw(int i, GeneralPath out) {
            Script s = all[i / steps];
            Path a = s.a;
            if (a.n < 2) {
                if (a.n == 1 && i % steps == 0) {
                    dot(out, a.xs[0], a.ys[0], s.left[0]);
                }
                return a.n * 4;
            }
            int from = (int) ((long) (i % steps) * (a.n - 1) / steps), to = (int) ((long) (i % steps + 1) * (a.n - 1) / steps);
            if (from == to) {
                return 0;
            }
            to = Math.min(a.n - 1, to + (steps > 1 ? 1 : 0));   // a little under the next one, so no hair shows between them
            out.moveTo(a.xs[from] - s.dy[from] * s.left[from], a.ys[from] + s.dx[from] * s.left[from]);
            for (int k = from + 1; k <= to; k++) {
                out.lineTo(a.xs[k] - s.dy[k] * s.left[k], a.ys[k] + s.dx[k] * s.left[k]);
            }
            for (int k = to; k >= from; k--) {
                out.lineTo(a.xs[k] + s.dy[k] * s.right[k], a.ys[k] - s.dx[k] * s.right[k]);
            }
            out.closePath();
            return 2 * (to - from) + 3;
        }
    }

    private static final class Flicked extends Marks {

        private final Script[] of;
        private final Drop[] all;

        Flicked(Script[] of, Drop[] all) {
            this.of = of;
            this.all = all;
        }

        @Override
        int count() {
            return all.length;
        }

        @Override
        void at(int i, At p) {
            Drop d = all[i];
            Path a = d.line < of.length ? of[d.line].a : null;
            if (a != null && a.n > 0) {
                a.at(Math.min(a.n - 1, (int) d.u), p);
            }
            p.x = d.x;
            p.y = d.y;
        }

        @Override
        int draw(int i, GeneralPath out) {
            Drop d = all[i];
            dot(out, d.x, d.y, d.r * (1 - d.age * d.age));
            return 4;
        }
    }
}
