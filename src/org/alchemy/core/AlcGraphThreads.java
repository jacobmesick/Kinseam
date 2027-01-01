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
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import org.alchemy.core.AlcGraphParts.At;
import org.alchemy.core.AlcGraphParts.Marks;
import org.alchemy.core.AlcGraphParts.Path;
import org.alchemy.core.AlcGraphParts.Points;

/**
 * Kinseam: what the Mycelium brush is made of, as a node: threads that grow off the line once the pen lifts, fork, and turn towards
 * the other strokes near them. Hats loosen spores, and a kick sends a pulse out along them.
 */
final class AlcGraphThreads extends AlcGraphLife.Living {

    private static final float STEP = 3, CELL = 40;
    private static final int MAX_TIPS = 48, MAX_SPORES = 240;
    /** the other strokes are looked up again this often while it grows, seconds */
    private static final float LOOK = 0.25f;

    /** One thread, from where it starts to its tip */
    private static final class Thread {

        float[] x = new float[16], y = new float[16];
        int n, ink, since = 99, life;
        /** how far from the line it starts, and which way it is heading */
        float from, a, tx = Float.NaN, ty;
        boolean done;
        final long id;

        Thread(float px, float py, long id) {
            this.id = id;
            add(px, py);
        }

        void add(float px, float py) {
            if (n == x.length) {
                x = Arrays.copyOf(x, n * 2);
                y = Arrays.copyOf(y, n * 2);
            }
            x[n] = px;
            y[n++] = py;
        }
    }

    /** The points of the other strokes, sorted into squares */
    private static final class Near {

        private float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE;
        private int w, h;
        private int[] first;
        private float[] xs, ys;

        Near(float[] px, float[] py, int n) {
            float x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
            for (int i = 0; i < n; i++) {
                x0 = Math.min(x0, px[i]);
                y0 = Math.min(y0, py[i]);
                x1 = Math.max(x1, px[i]);
                y1 = Math.max(y1, py[i]);
            }
            w = n == 0 ? 0 : Math.min(400, (int) ((x1 - x0) / CELL) + 1);
            h = n == 0 ? 0 : Math.min(400, (int) ((y1 - y0) / CELL) + 1);
            first = new int[w * h + 1];
            int[] at = new int[n];
            for (int i = 0; i < n; i++) {
                at[i] = Math.min(h - 1, (int) ((py[i] - y0) / CELL)) * w + Math.min(w - 1, (int) ((px[i] - x0) / CELL));
                first[at[i] + 1]++;
            }
            for (int c = 0; c < w * h; c++) {
                first[c + 1] += first[c];
            }
            int[] next = first.clone();
            xs = new float[n];
            ys = new float[n];
            for (int i = 0; i < n; i++) {
                int k = next[at[i]]++;
                xs[k] = px[i];
                ys[k] = py[i];
            }
        }

        /** the nearest point within reach (-1: none) */
        int find(float x, float y, float reach) {
            float best = reach * reach;
            int hit = -1;
            if (w == 0) {
                return hit;
            }
            int i0 = Math.max(0, (int) Math.floor((x - reach - x0) / CELL)), i1 = Math.min(w - 1, (int) Math.floor((x + reach - x0) / CELL));
            int j0 = Math.max(0, (int) Math.floor((y - reach - y0) / CELL)), j1 = Math.min(h - 1, (int) Math.floor((y + reach - y0) / CELL));
            for (int j = j0; j <= j1; j++) {
                for (int i = i0; i <= i1; i++) {
                    for (int k = first[j * w + i]; k < first[j * w + i + 1]; k++) {
                        float dx = xs[k] - x, dy = ys[k] - y, d = dx * dx + dy * dy;
                        if (d < best) {
                            best = d;
                            hit = k;
                        }
                    }
                }
            }
            return hit;
        }
    }

    private Random random;
    private final List<Thread> threads = new ArrayList<Thread>();
    private final List<Thread> tips = new ArrayList<Thread>();
    private Near near;
    /** spores and knots: x, y, radius, point of the ink */
    private final List<float[]> specks = new ArrayList<float[]>();
    private int spores, steps;
    private float bassEnv, due, looked, front = -1, farthest, busy;
    private boolean started, puff;
    /** the threads, or the specks, change in this frame; and when they last did */
    private boolean grows, speckled;
    private long grown, dotted;
    private Marks pulse;
    private Points dots = AlcGraphParts.NO_POINTS;

    @Override
    void begin(AlcGraph g, AlcGraph.Node n) {
        super.begin(g, n);
        random = new Random(seed(0));
        if (run.ink.ground != null) {
            run.ink.ground.webs.add(new WeakReference<AlcGraphThreads>(this));
        }
    }

    /** the lines of the other strokes, and the threads that others like this one have grown so far */
    private Near near() {
        float[][] lines = run.ink.others == null ? new float[2][0] : run.ink.others.points();
        float[] x = lines[0], y = lines[1];
        int n = x.length;
        float reach = now("seek") + 60, x0 = Float.MAX_VALUE, y0 = x0, x1 = -x0, y1 = -x0;
        for (Path a : pathsIn()) {
            for (int i = 0; i < a.n; i++) {
                x0 = Math.min(x0, a.xs[i] - reach);
                y0 = Math.min(y0, a.ys[i] - reach);
                x1 = Math.max(x1, a.xs[i] + reach);
                y1 = Math.max(y1, a.ys[i] + reach);
            }
        }
        for (Thread t : tips) {
            x0 = Math.min(x0, t.x[t.n - 1] - reach);
            y0 = Math.min(y0, t.y[t.n - 1] - reach);
            x1 = Math.max(x1, t.x[t.n - 1] + reach);
            y1 = Math.max(y1, t.y[t.n - 1] + reach);
        }
        for (Iterator<WeakReference<AlcGraphThreads>> it = run.ink.ground == null ? Collections.<WeakReference<AlcGraphThreads>>emptyIterator() : run.ink.ground.webs.iterator(); it.hasNext();) {
            AlcGraphThreads o = it.next().get();
            if (o == null) {
                it.remove();
            } else if (o != this && o.run.ink.here != null && o.run.ink.here.here()) {
                for (Thread t : o.threads) {
                    for (int i = 3; i < t.n; i += 3) {
                        if (t.x[i] < x0 || t.x[i] > x1 || t.y[i] < y0 || t.y[i] > y1) {
                            continue;
                        }
                        if (n == x.length) {
                            x = Arrays.copyOf(x, n * 2 + 64);
                            y = Arrays.copyOf(y, n * 2 + 64);
                        }
                        x[n] = t.x[i];
                        y[n++] = t.y[i];
                    }
                }
            }
        }
        return new Near(x, y, n);
    }

    @Override
    boolean lives() {
        return true;
    }

    @Override
    Marks marks(String out) {
        return "pulse".equals(out) ? pulse : marks;
    }

    @Override
    Points pointsOn(String out) {
        return dots;
    }

    @Override
    long stamp(String out) {
        if (grows) {
            grown = stamp;
            grows = false;
        }
        if (speckled) {
            dotted = stamp;
            speckled = false;
        }
        return "pulse".equals(out) ? stamp : "spores".equals(out) ? dotted : grown;
    }

    @Override
    boolean step(float dt) {
        bassEnv = Math.max(bass, bassEnv * (float) Math.exp(-dt * 4));
        busy = Math.min(1, run.music.now("Change"));
        grows |= stamp > own;
        if (run.ink.down) {
            return false;
        }
        boolean growing = !started || !tips.isEmpty(), was = front >= 0;
        due += dt;
        looked += dt;
        if (hat && now("spores") > 0 && spores < MAX_SPORES && !threads.isEmpty()) {
            puff = true;
        }
        if (kick && now("pulse") > 0 && farthest > 20) {
            front = 0;
        }
        if (front >= 0) {
            front += dt * (250 + now("pulse") * 6);
            front = front > farthest + 40 ? -1 : front;
        }
        if (near == null || growing && looked > LOOK) {   // (here, where strokes take turns: in make they grow side by side)
            near = near();
            looked = 0;
        }
        grows |= growing;
        speckled |= growing || puff;
        return growing || puff || was || front >= 0;   // (once more, to take the last of the pulse away)
    }

    /** Threads start along the line, every 22 px or so, heading off to either side */
    private void start(Path[] in) {
        for (Path a : in) {
            if (a.n < 1) {
                continue;
            }
            int n = Math.max(2, Math.min(MAX_TIPS / 2, (int) (a.len / 22) + 3));
            AlcGraphSmoke.Spot q = new AlcGraphSmoke.Spot();
            Path[] one = {a};
            for (int i = 0; i < n && tips.size() < MAX_TIPS; i++) {
                q.find(one, (i + 0.5f) / n * a.len);
                double dir = q.nx == 0 && q.ny == 0 ? random.nextFloat() * 6.283 : Math.atan2(-q.nx, q.ny);
                Thread t = new Thread(q.x, q.y, AlcGraphParts.mix(seed(a.id), i));
                t.ink = a.ink[q.i];
                t.a = (float) dir + (random.nextBoolean() ? 1 : -1) * (1.2f + random.nextFloat() * 0.7f);
                t.life = 60 + random.nextInt(110);
                threads.add(t);
                tips.add(t);
            }
        }
        started = true;
    }

    /** every tip one step on */
    private void grow(float seek, float fork, float knot) {
        float w = run.ink.cx * 2, h = run.ink.cy * 2;
        List<Thread> on = new ArrayList<Thread>(tips), born = new ArrayList<Thread>();
        for (Thread t : on) {
            float x = t.x[t.n - 1], y = t.y[t.n - 1];
            if (++t.since > 6) {
                t.since = 0;
                int k = near.find(x, y, seek);
                t.tx = k < 0 ? Float.NaN : near.xs[k];
                t.ty = k < 0 ? 0 : near.ys[k];
            }
            float wander = (float) random.nextGaussian() * 0.22f;
            if (Float.isNaN(t.tx)) {
                t.a += wander;
            } else {
                double d = Math.atan2(t.ty - y, t.tx - x) - t.a;
                t.a += (float) Math.atan2(Math.sin(d), Math.cos(d)) * 0.1f + wander * 0.8f;   // drawn towards it, but still wandering
            }
            x += (float) Math.cos(t.a) * STEP;
            y += (float) Math.sin(t.a) * STEP;
            t.add(x, y);
            steps++;
            float far = t.from + (t.n - 1) * STEP;
            farthest = Math.max(farthest, far);
            if (!Float.isNaN(t.tx) && Math.hypot(t.tx - x, t.ty - y) < STEP * 1.5f) {
                specks.add(new float[]{x, y, knot, t.ink});
                tips.remove(t);
            } else if (x < -20 || y < -20 || x > w + 20 || y > h + 20 || --t.life <= 0) {
                tips.remove(t);
            } else if (random.nextFloat() < fork && tips.size() + born.size() < MAX_TIPS) {
                Thread f = new Thread(x, y, AlcGraphParts.mix(t.id, t.n));
                f.ink = t.ink;
                f.from = far;
                f.a = t.a + (random.nextBoolean() ? 1 : -1) * (0.4f + random.nextFloat() * 0.5f);
                f.life = 40 + random.nextInt(90);
                t.life += 10;
                born.add(f);
            }
        }
        tips.addAll(born);
        threads.addAll(born);
    }

    @Override
    void make() {
        final Path[] in = pathsIn();
        final float width = now("width");
        float knot = 1.5f + width * 0.8f, dt = due;
        due = 0;
        if (!run.ink.down) {
            if (!started) {
                start(in);
            }
            float go = (4 + now("grow") * 0.5f) * (1 + 2.5f * bassEnv) * dt / STEP, fork = share("branching") * 0.09f * (1 + 3 * busy);
            int n = (int) go + (random.nextFloat() < go - (int) go ? 1 : 0), most = 60 + Math.round(now("spread")) * 30;
            for (int i = 0; i < n && !tips.isEmpty(); i++) {
                grow(now("seek"), fork, knot);
                if (steps >= most) {
                    tips.clear();
                }
            }
            if (puff) {
                puff(width);
            }
        }
        puff = false;
        marks = new Threads(in, width, -1, 0);
        pulse = front < 0 ? null : new Threads(null, width + 2.5f, front, 18 + now("pulse") * 0.3f);
        cost = steps / 8 + 1;
        dots(knot);
    }

    /** a hat: a few specks drift off the newest growth */
    private void puff(float width) {
        int n = 1 + Math.round(now("spores")) / 25;
        for (int i = 0; i < n && spores < MAX_SPORES; i++) {
            Thread t = tips.isEmpty() ? threads.get(random.nextInt(threads.size())) : tips.get(random.nextInt(tips.size()));
            int k = Math.max(0, t.n - 1 - random.nextInt(12));
            float a = random.nextFloat() * 6.283f, d = 4 + random.nextFloat() * 14;
            specks.add(new float[]{t.x[k] + (float) Math.cos(a) * d, t.y[k] + (float) Math.sin(a) * d, 0.6f + random.nextFloat() * (0.5f + width * 0.4f), t.ink});
            spores++;
        }
    }

    /** the specks as points: a knot is as big as what is put on it, a spore smaller */
    private void dots(float knot) {
        int n = specks.size();
        if (n == dots.n) {
            return;
        }
        float[] x = new float[n], y = new float[n], u = new float[n], thin = new float[n];
        int[] ink = new int[n];
        long[] id = new long[n];
        for (int i = 0; i < n; i++) {
            float[] s = specks.get(i);
            x[i] = s[0];
            y[i] = s[1];
            u[i] = i / (float) n;
            thin[i] = Math.min(1, s[2] / knot);
            ink[i] = (int) s[3];
            id[i] = AlcGraphParts.mix(seed(3), i);
        }
        dots = new Points(n, x, y, new float[n], u, thin, ink, id);
    }

    /** The line they grow from and the threads; or only the stretch that a pulse is in */
    private final class Threads extends Marks {

        private final Path[] lines;
        private final float width, front, band;
        private final int many;

        Threads(Path[] lines, float width, float front, float band) {
            this.lines = lines == null ? AlcGraphParts.NO_PATHS : lines;
            this.width = width;
            this.front = front;
            this.band = band;
            many = threads.size();
        }

        @Override
        int count() {
            return lines.length + many;
        }

        @Override
        float width() {
            return width;
        }

        @Override
        void at(int i, At p) {
            if (i < lines.length) {
                lines[i].middle(p);
                p.u = 0;
            } else {
                Thread t = threads.get(i - lines.length);
                int k = t.n / 2;
                p.x = t.x[k];
                p.y = t.y[k];
                p.angle = t.a;
                p.u = Math.min(1, (t.from + k * STEP) / Math.max(150, farthest));
                p.ink = t.ink;
                p.id = t.id;
            }
            p.k = p.m = i;
        }

        @Override
        int draw(int i, GeneralPath out) {
            if (i < lines.length) {
                Path a = lines[i];
                for (int k = 0; k < a.n; k++) {
                    if (k == 0) {
                        out.moveTo(a.xs[0], a.ys[0]);
                    }
                    out.lineTo(a.xs[k], a.ys[k]);
                }
                return a.n;
            }
            Thread t = threads.get(i - lines.length);
            int from = 0, to = t.n - 1;
            if (front >= 0) {
                from = Math.max(0, (int) Math.ceil((front - band - t.from) / STEP));
                to = Math.min(to, (int) ((front + band - t.from) / STEP));
            }
            for (int k = from; k <= to && to > from; k++) {
                if (k == from) {
                    out.moveTo(t.x[k], t.y[k]);
                } else {
                    out.lineTo(t.x[k], t.y[k]);
                }
            }
            return Math.max(0, to - from);
        }
    }
}
