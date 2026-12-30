/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;
import java.awt.geom.GeneralPath;
import java.awt.geom.PathIterator;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import org.alchemy.core.AlcGraphParts.At;
import org.alchemy.core.AlcGraphParts.Marks;
import org.alchemy.core.AlcGraphParts.Path;

/**
 * Kinseam: the Topography brush as a node. A stroke is a ridge, and its marks are the contour lines of the land. All the
 * strokes on a canvas are one land (Ground): where hills overlap they add up, each cell is drawn once, by the highest,
 * and its colour is a mix of theirs. The land only changes under the Ground's lock, for strokes are laid out side by side.
 */
public final class AlcGraphLand extends AlcGraphLife.Living {

    /** The land that all the Topography strokes of a brush module share */
    public abstract static class Ground {

        /** and the Mycelium nodes on the same canvas, which find each other's threads */
        final List<WeakReference<AlcGraphThreads>> webs = new ArrayList<WeakReference<AlcGraphThreads>>();
        /** and the Tiles nodes, which share one grid; how many there have been */
        final List<WeakReference<AlcGraphTiles>> tilings = new ArrayList<WeakReference<AlcGraphTiles>>();
        long tiled;
        private final List<Entry> maps = new ArrayList<Entry>();
        private final List<Clock> clocks = new ArrayList<Clock>();
        /** x, y, x, y...: points on what other brushes drew */
        private float[] foreign = new float[0];
        private long last = -1, kicks = Long.MIN_VALUE;
        private float bassEnv, changeEnv, dt;
        private boolean kick;
        private int nextId;

        /** the shapes that lift the land: everything but its own lines */
        protected abstract Collection<AlcShape> others();

        private static final class Entry {

            final WeakReference<Map> weak;
            /** held while it is on the canvas; an undone one, only as long as somebody can bring it back */
            Map strong;

            Entry(Map m) {
                weak = new WeakReference<Map>(m);
                strong = m;
            }
        }

        /** a frame, once for all the strokes: the music, and which of them are on the canvas */
        private void tick(AlcGraphRun run) {
            long k = run.music.hits("Kick random");
            if (run.now == last) {
                return;
            }
            dt = last < 0 ? 0 : Math.max(0, Math.min(0.1f, (run.now - last) / 1000f));
            last = run.now;
            kick = kicks != Long.MIN_VALUE && k != kicks;
            kicks = k;
            bassEnv = Math.max(Math.min(1, run.music.bass()), bassEnv * (float) Math.exp(-dt * 5));
            changeEnv = Math.max(Math.min(1, run.music.now("Change")), changeEnv * (float) Math.exp(-dt * 3));
            for (Iterator<Entry> it = maps.iterator(); it.hasNext();) {
                Entry e = it.next();
                Map m = e.strong != null ? e.strong : e.weak.get();
                if (m == null) {
                    it.remove();
                    continue;
                }
                boolean here = m.here == null || m.here.here();
                if (here != m.present) {
                    m.present = here;
                    e.strong = here ? m : null;
                    m.dirtyAll = true;
                    changed(m.wx0(), m.wy0(), m.wx1(), m.wy1());   // the land it held goes to its neighbours, or comes back
                }
            }
            if (clocks.size() > 8) {
                for (Iterator<Clock> it = clocks.iterator(); it.hasNext();) {
                    if (last - it.next().stepped > 1000) {
                        it.remove();
                    }
                }
            }
        }

        /** strokes that roll and push alike share one clock, so their lines meet */
        private Clock clock(float roll, float push, Clock was) {
            Clock c = null;
            for (Clock o : clocks) {
                c = o.roll == roll && o.push == push ? o : c;
            }
            if (c == null) {
                c = new Clock(roll, push);
                if (was != null) {
                    c.phase = was.phase;
                    c.target = was.target;
                    c.stepped = was.stepped;
                }
                clocks.add(c);
            }
            if (c.stepped != last) {
                c.stepped = last;
                c.target += dt * roll * 0.8f + (kick ? push * 0.6f : 0);
                c.phase += (c.target - c.phase) * Math.min(1, dt * 9);
                if (c.phase > 1000) {   // a multiple of 5 keeps the index lines
                    c.phase -= 1000;
                    c.target -= 1000;
                }
            }
            return c;
        }

        private List<Map> present() {
            List<Map> l = new ArrayList<Map>();
            for (Entry e : maps) {
                if (e.strong != null && e.strong.own != null) {
                    l.add(e.strong);
                }
            }
            return l;
        }

        private void changed(float x0, float y0, float x1, float y1) {
            for (Map o : present()) {
                if (o.wx0() <= x1 && x0 <= o.wx1() && o.wy0() <= y1 && y0 <= o.wy1()) {
                    o.dirty(x0, y0, x1, y1);
                }
            }
        }

        private void add(Map m) {
            m.id = nextId++;
            maps.add(new Entry(m));
        }

        /** what others drew, looked at when a stroke begins: every stroke takes the same, so their lines still meet */
        private void look() {
            float[] l = new float[1024], c = new float[6];
            int n = 0;
            for (AlcShape s : others()) {
                GeneralPath p = s.getPath();
                if (p == null || n > MAX_FOREIGN * 2) {
                    continue;
                }
                float lx = Float.NaN, ly = 0;
                for (PathIterator pi = p.getPathIterator(null, 1.0); !pi.isDone(); pi.next()) {
                    int t = pi.currentSegment(c);
                    if (t != PathIterator.SEG_CLOSE && (Float.isNaN(lx) || Math.hypot(c[0] - lx, c[1] - ly) >= 8)) {
                        if (n + 2 > l.length) {
                            l = Arrays.copyOf(l, n * 2);
                        }
                        l[n++] = lx = c[0];
                        l[n++] = ly = c[1];
                    }
                }
            }
            l = Arrays.copyOf(l, n);
            if (!Arrays.equals(l, foreign)) {
                foreign = l;
                for (Map m : present()) {
                    m.lift();
                    m.dirtyAll = true;
                }
            }
        }
    }

    /** Is a stroke on the canvas? */
    public interface Here {

        boolean here();
    }

    private static final class Clock {

        final float roll, push;
        float phase, target;
        long stepped = -1;

        Clock(float roll, float push) {
            this.roll = roll;
            this.push = push;
        }
    }

    /** colour steps where hills of other colours overlap (step 0: the stroke's own), and colours by height */
    private static final int STEPS = 8, BANDS = 8;
    /** px between ridge samples; how many sigmas a hill reaches; how wide another stroke's lift is */
    private static final float SAMPLE = 5, REACH = 4, LIFT = 22;
    /** land lower than this can never reach a line */
    private static final float MIN_BASE = 0.004f;
    private static final int MAX_GRID = 160000, MAX_FOREIGN = 30000, MAX_SAMPLES = 20000;
    /** no more often than this is the land shared out again because colours changed, ms */
    private static final long RECOLOUR = 250;
    private static final float[] EXP = new float[1025];   // exp(-u/2) for u = d^2/sigma^2 in [0,16]

    static {
        for (int i = 0; i < EXP.length; i++) {
            EXP[i] = (float) Math.exp(-(i * 16f / 1024f) / 2f);
        }
    }

    /** One stroke's piece of the map */
    private static final class Map {

        int id;
        final Ground ground;
        final Here here;
        boolean present = true;
        float sigma, cell, w, h;
        /** the ridge: x, y and weight */
        float[] pts = new float[0];
        int gx0, gy0, gw, gh;   // grid origin and size, in lattice cells
        float[] own, terr, noise, base, v;
        boolean[] mine;
        int[] mix, cells = new int[0], need = new int[0];
        byte[] step = new byte[0];
        int nCells, nNeed, steps = 1;
        /** what must be worked out again: all of it, or a rectangle (px) */
        boolean dirtyAll = true;
        float rx0 = Float.NaN, ry0, rx1, ry1;
        /** its lines' colours as its layers gave them: for each of the two outputs, by height */
        final int[][] rgb = new int[2][BANDS];
        int bands = 1;
        /** each colour step's hills and how much each counts */
        Map[][] who = new Map[STEPS][];
        float[][] much = new float[STEPS][];
        long recoloured;
        float terrain, blend;

        Map(Ground ground, Here here, int first) {
            this.ground = ground;
            this.here = here;
            Arrays.fill(rgb[0], first);
            Arrays.fill(rgb[1], first);
        }

        float wx0() { return gx0 * cell; }
        float wy0() { return gy0 * cell; }
        float wx1() { return (gx0 + gw - 1) * cell; }
        float wy1() { return (gy0 + gh - 1) * cell; }

        boolean isDirty() {
            return dirtyAll || !Float.isNaN(rx0);
        }

        void dirty(float x0, float y0, float x1, float y1) {
            if (Float.isNaN(rx0)) {
                rx0 = x0;
                ry0 = y0;
                rx1 = x1;
                ry1 = y1;
            } else {
                rx0 = Math.min(rx0, x0);
                ry0 = Math.min(ry0, y0);
                rx1 = Math.max(rx1, x1);
                ry1 = Math.max(ry1, y1);
            }
        }

        /** this hill's height at (x, y); gx, gy: that place on a lattice of size of */
        float at(int gx, int gy, float of) {
            if (of == cell) {
                int i = gx - gx0, j = gy - gy0;
                return i < 0 || j < 0 || i >= gw || j >= gh ? 0 : own[j * gw + i];
            }
            float x = gx * of / cell - gx0, y = gy * of / cell - gy0;
            int i = (int) Math.floor(x), j = (int) Math.floor(y);
            if (i < 0 || j < 0 || i >= gw - 1 || j >= gh - 1) {
                return 0;
            }
            int k = j * gw + i;
            float a = own[k] + (own[k + 1] - own[k]) * (x - i), b = own[k + gw] + (own[k + gw + 1] - own[k + gw]) * (x - i);
            return a + (b - a) * (y - j);
        }

        // ---------------------------------------------------------- the hill

        /** The ridge now. Only what is new is added while a line grows */
        void ridge(float[] now, float sigma, float cell, boolean growing, float w, float h) {
            boolean same = sigma == this.sigma && cell == this.cell && own != null;
            if (same && Arrays.equals(now, pts)) {
                return;
            }
            boolean more = same && now.length >= pts.length && pts.length > 0;
            for (int i = 0; more && i < pts.length; i++) {
                more = now[i] == pts[i];
            }
            int from = more ? pts.length : 0;
            if (!more && own != null) {
                ground.changed(wx0(), wy0(), wx1(), wy1());
            }
            pts = now;
            this.sigma = sigma;
            this.cell = cell;
            this.w = w;
            this.h = h;
            float r = REACH * sigma, x0 = Float.MAX_VALUE, y0 = x0, x1 = -x0, y1 = -x0;
            for (int i = from; i < now.length; i += 3) {
                x0 = Math.min(x0, now[i] - r);
                y0 = Math.min(y0, now[i + 1] - r);
                x1 = Math.max(x1, now[i] + r);
                y1 = Math.max(y1, now[i + 1] + r);
            }
            if (!same || !covers(x0, y0, x1, y1)) {
                grid(growing);
            } else {
                if (from == 0) {
                    Arrays.fill(own, 0);
                }
                for (int i = from; i < now.length; i += 3) {
                    splat(now[i], now[i + 1], now[i + 2], own, sigma);
                }
            }
            if (now.length > from) {
                ground.changed(x0, y0, x1, y1);
            }
        }

        private boolean covers(float x0, float y0, float x1, float y1) {
            int[] c = clip((int) Math.floor(x0 / cell), (int) Math.floor(y0 / cell), (int) Math.ceil(x1 / cell), (int) Math.ceil(y1 / cell));
            return c[0] >= gx0 && c[1] >= gy0 && c[2] < gx0 + gw && c[3] < gy0 + gh;
        }

        /** a lattice rectangle clipped to the canvas (plus a cell) */
        private int[] clip(int ax, int ay, int bx, int by) {
            int mx = (int) Math.ceil(w / cell) + 1, my = (int) Math.ceil(h / cell) + 1;
            return new int[]{Math.max(-1, ax), Math.max(-1, ay), Math.min(mx, bx), Math.min(my, by)};
        }

        /** a new grid round all its samples, with room to grow */
        private void grid(boolean growing) {
            float r = REACH * sigma, x0 = Float.MAX_VALUE, y0 = x0, x1 = -x0, y1 = -x0;
            for (int i = 0; i < pts.length; i += 3) {
                x0 = Math.min(x0, pts[i] - r);
                y0 = Math.min(y0, pts[i + 1] - r);
                x1 = Math.max(x1, pts[i] + r);
                y1 = Math.max(y1, pts[i + 1] + r);
            }
            for (int pad = growing ? 12 : 1;; pad = 0) {
                int[] c = clip((int) Math.floor(x0 / cell) - pad, (int) Math.floor(y0 / cell) - pad, (int) Math.ceil(x1 / cell) + pad, (int) Math.ceil(y1 / cell) + pad);
                gx0 = c[0];
                gy0 = c[1];
                gw = Math.max(2, c[2] - c[0] + 1);
                gh = Math.max(2, c[3] - c[1] + 1);
                if (pad == 0 || (long) gw * gh <= MAX_GRID) {
                    break;
                }
            }
            int n = gw * gh;
            own = new float[n];
            terr = new float[n];
            noise = new float[n];
            base = new float[n];
            v = new float[n];
            mine = new boolean[n];
            mix = new int[n];
            for (int i = 0; i < pts.length; i += 3) {
                splat(pts[i], pts[i + 1], pts[i + 2], own, sigma);
            }
            lift();
            float s = 1 / Math.max(30, sigma * 1.6f);
            for (int j = 0; j < gh; j++) {
                for (int i = 0; i < gw; i++) {
                    float x = (gx0 + i) * cell, y = (gy0 + j) * cell;
                    noise[j * gw + i] = 0.7f * valueNoise(x * s, y * s) + 0.3f * valueNoise(x * s * 2.7f + 31.7f, y * s * 2.7f - 12.1f);
                }
            }
            dirtyAll = true;
        }

        /** what others drew lifts the land: one hill width for all, so neighbours agree */
        void lift() {
            Arrays.fill(terr, 0);
            float tw = 8 / (LIFT * 2.5066f) * 0.8f, r = REACH * LIFT, x0 = wx0() - r, y0 = wy0() - r, x1 = wx1() + cell + r, y1 = wy1() + cell + r;
            float[] f = ground.foreign;
            for (int i = 0; i < f.length; i += 2) {
                if (f[i] > x0 && f[i] < x1 && f[i + 1] > y0 && f[i + 1] < y1) {
                    splat(f[i], f[i + 1], tw, terr, LIFT);
                }
            }
        }

        private void splat(float x, float y, float w, float[] into, float sigma) {
            float r = REACH * sigma, inv = 1 / (sigma * sigma);
            int ax = Math.max(0, (int) Math.floor((x - r) / cell) - gx0), bx = Math.min(gw - 1, (int) Math.ceil((x + r) / cell) - gx0);
            int ay = Math.max(0, (int) Math.floor((y - r) / cell) - gy0), by = Math.min(gh - 1, (int) Math.ceil((y + r) / cell) - gy0);
            for (int j = ay; j <= by; j++) {
                float dy = (gy0 + j) * cell - y;
                int row = j * gw;
                for (int i = ax; i <= bx; i++) {
                    float dx = (gx0 + i) * cell - x, u = (dx * dx + dy * dy) * inv;
                    if (u < 16) {
                        into[row + i] += w * EXP[(int) (u * 64)];
                    }
                }
            }
        }

        // ---------------------------------------------------------- shared with its neighbours

        /**
         * Height before the music: its own hill, the hills it overlaps and the lift; and who draws where (the highest;
         * ties go to the older). Only the dirty part is worked out again, then the list of cells to draw.
         */
        void share() {
            List<Map> l = new ArrayList<Map>();
            for (Map o : ground.present()) {
                if (o != this && o.wx0() <= wx1() && wx0() <= o.wx1() && o.wy0() <= wy1() && wy0() <= o.wy1()) {
                    l.add(o);
                }
            }
            Map[] near = l.toArray(new Map[0]);
            // Blend: heights to a power weigh the colours (1: a wide fade, higher: quicker)
            double pw = 1 + 12 * (1 - blend) * (1 - blend);
            int i0 = 0, j0 = 0, i1 = gw - 1, j1 = gh - 1, me = rgb[0][0];
            if (!dirtyAll) {
                i0 = Math.max(0, (int) Math.floor(rx0 / cell) - gx0);
                j0 = Math.max(0, (int) Math.floor(ry0 / cell) - gy0);
                i1 = Math.min(gw - 1, (int) Math.ceil(rx1 / cell) - gx0);
                j1 = Math.min(gh - 1, (int) Math.ceil(ry1 / cell) - gy0);
            }
            for (int j = j0; j <= j1; j++) {
                for (int i = i0; i <= i1; i++) {
                    int k = j * gw + i;
                    float o = own[k], sum = 0;
                    boolean my = o > 0;
                    double wt = 0, r = 0, g = 0, b = 0;
                    for (Map q : near) {
                        float t = q.at(gx0 + i, gy0 + j, cell);
                        sum += t;
                        my &= !(t > o || t == o && t > 0 && q.id < id);
                        if (blend > 0 && t > 0 && o > 0) {
                            double w = Math.pow(t, pw);
                            int c = q.rgb[0][0];
                            wt += w;
                            r += w * (c >> 16 & 255);
                            g += w * (c >> 8 & 255);
                            b += w * (c & 255);
                        }
                    }
                    mix[k] = me;
                    if (wt > 0) {
                        double w = Math.pow(o, pw);
                        wt += w;
                        mix[k] = (int) Math.round((r + w * (me >> 16 & 255)) / wt) << 16 | (int) Math.round((g + w * (me >> 8 & 255)) / wt) << 8 | (int) Math.round((b + w * (me & 255)) / wt);
                    }
                    float land = o + sum;
                    base[k] = land + terrain * terr[k] * Math.min(1, land * 3);
                    mine[k] = my;
                }
            }
            dirtyAll = false;
            rx0 = Float.NaN;
            int most = (gw - 1) * (gh - 1), nc = 0, nn = 0;
            if (cells.length < most) {
                cells = new int[most];
                step = new byte[most];
            }
            boolean[] needs = new boolean[gw * gh];
            for (int j = 0; j < gh - 1; j++) {
                for (int i = 0; i < gw - 1; i++) {
                    int k = j * gw + i;
                    if (mine[k] && Math.max(Math.max(base[k], base[k + 1]), Math.max(base[k + gw], base[k + gw + 1])) >= MIN_BASE) {
                        cells[nc++] = k;
                        needs[k] = needs[k + 1] = needs[k + gw] = needs[k + gw + 1] = true;
                    }
                }
            }
            nCells = nc;
            if (need.length < needs.length) {
                need = new int[needs.length];
            }
            for (int k = 0; k < needs.length; k++) {
                if (needs[k]) {
                    need[nn++] = k;
                }
            }
            nNeed = nn;
            pick(near, pw);
        }

        /** Each drawn cell goes to one of the colour steps, picked farthest first from the colours the land needs */
        private void pick(Map[] near, double pw) {
            Arrays.fill(step, 0, nCells, (byte) 0);
            steps = 1;
            if (near.length == 0 || !(blend > 0)) {
                return;
            }
            int[] centre = new int[STEPS], best = new int[nCells];
            centre[0] = rgb[0][0];
            for (int t = 0; t < nCells; t++) {
                best[t] = dist(mix[cells[t]], centre[0]);
            }
            while (steps < STEPS) {
                int far = -1, fd = 6;   // closer than this isn't worth a shape
                for (int t = 0; t < nCells; t++) {
                    if (best[t] > fd) {
                        fd = best[t];
                        far = t;
                    }
                }
                if (far < 0) {
                    break;
                }
                int k = cells[far], n = 0;
                centre[steps] = mix[k];
                Map[] w = new Map[near.length];
                float[] m = new float[near.length + 1];
                double sum = m[0] = (float) Math.pow(own[k], pw);
                for (Map q : near) {
                    float h = q.at(gx0 + k % gw, gy0 + k / gw, cell);
                    if (h > 0) {
                        w[n] = q;
                        sum += m[++n] = (float) Math.pow(h, pw);
                    }
                }
                for (int i = 0; i <= n; i++) {
                    m[i] /= sum;
                }
                who[steps] = Arrays.copyOf(w, n);
                much[steps] = m;
                for (int t = 0; t < nCells; t++) {
                    int d = dist(mix[cells[t]], centre[steps]);
                    if (d < best[t]) {
                        best[t] = d;
                        step[t] = (byte) steps;
                    }
                }
                steps++;
            }
        }

        private static int dist(int a, int b) {
            return Math.max(Math.max(Math.abs((a >> 16 & 255) - (b >> 16 & 255)), Math.abs((a >> 8 & 255) - (b >> 8 & 255))), Math.abs((a & 255) - (b & 255)));
        }

        /** The colour of a step: its layer's own, mixed with those of the hills it overlaps there */
        Color tint(int out, int band, int bands, int s, Color c, long now) {
            int is = c.getRGB() & 0xFFFFFF;
            if (s == 0 && (rgb[out][band] != is || this.bands != bands)) {
                synchronized (ground) {
                    boolean far = dist(rgb[out][band], is) > 2;
                    if (this.bands != bands) {
                        this.bands = bands;
                        Arrays.fill(rgb[out], is);
                    }
                    rgb[out][band] = is;
                    if (far && out == 0 && band == 0 && now - recoloured >= RECOLOUR) {
                        recoloured = now;
                        ground.changed(wx0(), wy0(), wx1(), wy1());
                    }
                }
            }
            if (s == 0 || s >= steps || who[s] == null) {
                return c;
            }
            float[] m = much[s];
            float r = m[0] * c.getRed(), g = m[0] * c.getGreen(), b = m[0] * c.getBlue();
            for (int i = 0; i < who[s].length; i++) {
                Map q = who[s][i];
                int o = q.rgb[out][Math.min(q.bands - 1, band * q.bands / bands)];
                r += m[i + 1] * (o >> 16 & 255);
                g += m[i + 1] * (o >> 8 & 255);
                b += m[i + 1] * (o & 255);
            }
            return new Color(Math.min(255, Math.round(r)), Math.min(255, Math.round(g)), Math.min(255, Math.round(b)));
        }

        // ---------------------------------------------------------- its lines

        /** out: for the lines and the index lines, a path for each height and colour step (null: none) */
        void trace(GeneralPath[][] out, int bands, int lines, float phase, float scale, float rough) {
            for (int t = 0; t < nNeed; t++) {
                int i = need[t];
                v[i] = base[i] * (1 + rough * noise[i]) * scale;
            }
            float sp = 1f / (lines + 1);
            Chains c1 = CHAINS.get();
            c1.n = 0;
            for (int t = 0; t < nCells; t++) {
                int k = cells[t];
                float a = v[k], b = v[k + 1], c = v[k + gw + 1], d = v[k + gw];
                float lo = Math.min(Math.min(a, b), Math.min(c, d)), hi = Math.max(Math.max(a, b), Math.max(c, d));
                if (hi < sp * 0.5f) {
                    continue;
                }
                // line number q sits at height (q - phase) * sp
                int q0 = (int) Math.ceil(lo / sp + phase), q1 = (int) Math.floor(hi / sp + phase);
                for (int q = q0; q <= q1; q++) {
                    float level = (q - phase) * sp;
                    if (level < sp * 0.5f || level <= lo || level >= hi) {
                        continue;
                    }
                    c1.cell((q % 5 == 0 ? bands : 0) * STEPS + AlcGraphLife.slot(level, bands) * STEPS + step[t], q, k, gw, level, a, b, c, d, (gx0 + k % gw) * cell, (gy0 + k / gw) * cell, cell);
                }
            }
            c1.join(out, bands * STEPS);
        }
    }

    /** Joins the piece of a line in each cell to the ones next door: whole lines are far quicker to draw than their pieces */
    private static final class Chains {

        /** a piece's two ends: where they are, which edge of the lattice (and line and colour) that is, and the end that meets it there */
        private float[] xs = new float[4096], ys = new float[4096];
        private long[] keys = new long[4096];
        private int[] meets = new int[4096], table = new int[8192];
        private int n;

        void cell(int slot, int line, int k, int gw, float l, float a, float b, float c, float d, float x, float y, float s) {
            int i = (a > l ? 1 : 0) | (b > l ? 2 : 0) | (c > l ? 4 : 0) | (d > l ? 8 : 0);
            boolean high = (a + b + c + d) * 0.25f > l;
            int two = i == 5 ? high ? 0x0123 : 0x3012 : i == 10 ? high ? 0x3012 : 0x0123 : -1, one = two < 0 ? ONE[i] : two >> 8;
            end(one >> 4, slot, line, k, gw, l, a, b, c, d, x, y, s);
            end(one & 15, slot, line, k, gw, l, a, b, c, d, x, y, s);
            if (two >= 0) {
                end(two >> 4 & 15, slot, line, k, gw, l, a, b, c, d, x, y, s);
                end(two & 15, slot, line, k, gw, l, a, b, c, d, x, y, s);
            }
        }

        /** the edges a line crosses, by which corners are above it (edges: 0 ab, 1 bc, 2 dc, 3 ad) */
        private static final int[] ONE = {-1, 0x30, 0x01, 0x31, 0x12, -1, 0x02, 0x23, 0x23, 0x02, -1, 0x12, 0x31, 0x01, 0x30, -1};

        private void end(int edge, int slot, int line, int k, int gw, float l, float a, float b, float c, float d, float x, float y, float s) {
            if (n == xs.length) {
                xs = Arrays.copyOf(xs, n * 2);
                ys = Arrays.copyOf(ys, n * 2);
                keys = Arrays.copyOf(keys, n * 2);
                meets = new int[n * 2];
            }
            long at;
            if (edge == 0 || edge == 2) {
                xs[n] = x + s * (edge == 0 ? t(l, a, b) : t(l, d, c));
                ys[n] = edge == 0 ? y : y + s;
                at = 2L * (edge == 0 ? k : k + gw);
            } else {
                xs[n] = edge == 3 ? x : x + s;
                ys[n] = y + s * (edge == 3 ? t(l, a, d) : t(l, b, c));
                at = 2L * (edge == 3 ? k : k + 1) + 1;
            }
            keys[n++] = (at << 16 | line & 0xffff) << 8 | slot;
        }

        void join(GeneralPath[][] out, int per) {
            int size = 1024;
            while (size < n * 2) {
                size *= 2;
            }
            if (table.length < size) {
                table = new int[size];
            }
            size = table.length;
            Arrays.fill(table, 0);
            for (int i = 0; i < n; i++) {
                meets[i] = -1;
                int h = (int) (keys[i] * 0x9E3779B97F4A7C15L >>> 40) & size - 1;
                while (table[h] != 0 && keys[table[h] - 1] != keys[i]) {
                    h = h + 1 & size - 1;
                }
                if (table[h] == 0) {
                    table[h] = i + 1;
                } else if (meets[table[h] - 1] < 0) {
                    meets[i] = table[h] - 1;
                    meets[table[h] - 1] = i;
                }
            }
            for (int i = 0; i < n; i++) {   // the open ones from an end, then the rings
                if (meets[i] == -1) {
                    walk(i, out, per);
                }
            }
            for (int i = 0; i < n; i += 2) {
                if (meets[i] >= 0) {
                    walk(i, out, per);
                }
            }
            n = 0;
        }

        private void walk(int i, GeneralPath[][] out, int per) {
            int slot = (int) (keys[i] & 255), first = i;
            GeneralPath p = out[slot / per][slot % per];
            if (p == null) {
                p = out[slot / per][slot % per] = new GeneralPath(GeneralPath.WIND_NON_ZERO, 256);
            }
            boolean ring = meets[i] >= 0;
            p.moveTo(xs[i], ys[i]);
            while (true) {
                int j = i ^ 1, on = meets[j];
                meets[i] = meets[j] = -2;
                if (ring && on == first) {
                    p.closePath();
                    return;
                }
                p.lineTo(xs[j], ys[j]);
                if (on < 0) {
                    return;
                }
                i = on;
            }
        }

        private static float t(float l, float p, float q) {
            float dd = q - p;
            return dd == 0 ? 0.5f : Math.max(0, Math.min(1, (l - p) / dd));
        }
    }

    private static final ThreadLocal<Chains> CHAINS = new ThreadLocal<Chains>() {

        @Override
        protected Chains initialValue() {
            return new Chains();
        }
    };

    // ---------------------------------------------------------------- the node

    private Ground ground;
    private Map map;
    private Clock clock;
    private float scale = 1, rough, phase;
    private float[] shown = new float[0];
    private Lines lines, index;

    @Override
    boolean lives() {
        return true;
    }

    @Override
    boolean step(float dt) {
        if (ground == null) {
            ground = run.ink.ground != null ? run.ink.ground : new Ground() {

                @Override
                protected Collection<AlcShape> others() {
                    return Collections.<AlcShape>emptyList();
                }
            };
        }
        synchronized (ground) {
            ground.tick(run);
            clock = ground.clock(share("roll"), share("push"), clock);
            scale = 1 + share("rise") * 1.3f * ground.bassEnv;
            rough = share("rough") * 0.45f * (1 + 2 * ground.changeEnv);
            phase = clock.phase;
            boolean moved = shown.length == 0 || Math.abs(scale - shown[0]) > 0.002f || Math.abs(rough - shown[1]) > 0.002f || Math.abs(phase - shown[2]) > 0.001f;
            return moved || map != null && map.isDirty();
        }
    }

    @Override
    void make() {
        if (ground == null) {
            return;
        }
        float[] ridge = ridge();
        if (ridge.length == 0) {
            lines = index = null;
            marks = null;
            return;
        }
        float cell = 4 + (10 - Math.max(1, Math.min(10, now("fine")))) * 1.3f, terrain = share("terrain"), blend = Math.min(1, share("blend"));
        synchronized (ground) {
            if (map == null) {
                map = new Map(ground, run.ink.here, run.ink.c1.getRGB() & 0xFFFFFF);
                if (terrain > 0 || ground.foreign.length > 0) {
                    ground.look();
                }
                ground.add(map);
            }
            if (map.terrain != terrain || map.blend != blend) {
                map.terrain = terrain;
                map.blend = blend;
                map.dirtyAll = true;
            }
            map.ridge(ridge, Math.max(4, now("spread")), cell, run.ink.down, run.ink.cx > 0 ? run.ink.cx * 2 : 8000, run.ink.cy > 0 ? run.ink.cy * 2 : 8000);
            if (map.isDirty()) {
                map.share();
            }
        }
        shown = new float[]{scale, rough, phase};
        cost = map.nCells / 60 + 1;
        Traced t = new Traced(map, Math.max(1, Math.round(now("lines"))), phase, scale, rough, run.now);
        float width = Math.max(0.25f, now("width"));
        marks = lines = new Lines(t, 0, 1, width);
        index = new Lines(t, 1, 1, width + run.ink.scale);
    }

    @Override
    Marks marks(String out) {
        return "index".equals(out) ? index : lines;
    }

    /** places every few px along the lines that come in, and how high the ridge is there: a long one comes out about 1 high */
    private float[] ridge() {
        Path[] in = flowed();
        float w = SAMPLE / (Math.max(4, now("spread")) * 2.5066f);
        AlcGraphNodes.Val high = set("height");
        float[] l = new float[300];
        int n = 0;
        At p = new At();
        for (Path a : in) {
            int first = n;
            float left = 0;
            for (int i = 0; i < a.n && n < MAX_SAMPLES * 3; i++) {
                a.at(i, p);
                float h = Math.max(0, high.at(p)) / 100, dx = i == 0 ? 0 : a.xs[i] - a.xs[i - 1], dy = i == 0 ? 0 : a.ys[i] - a.ys[i - 1], d = (float) Math.sqrt(dx * dx + dy * dy);
                for (float s = i == 0 ? 0 : SAMPLE - left; s <= d; s += SAMPLE) {
                    if (n + 3 > l.length) {
                        l = Arrays.copyOf(l, l.length * 2);
                    }
                    l[n++] = d > 0 ? a.xs[i - 1] + dx * s / d : a.xs[i];
                    l[n++] = d > 0 ? a.ys[i - 1] + dy * s / d : a.ys[i];
                    l[n++] = w * h;
                    if (d == 0) {
                        break;
                    }
                }
                left = i == 0 ? 0 : (left + d) % SAMPLE;
            }
            if (n == first + 3) {
                l[first + 2] /= w;   // a tap is a summit
            }
        }
        if (n >= MAX_SAMPLES * 3) {
            trimmed = MAX_SAMPLES;
        }
        return Arrays.copyOf(l, n);
    }

    /** One look at the land, for both outputs; traced when a layer asks, in as many colours by height as it wants */
    private static final class Traced {

        final Map map;
        final int count;
        final float phase, scale, rough;
        final long now;
        private int bands;
        private GeneralPath[][] paths;

        Traced(Map map, int count, float phase, float scale, float rough, long now) {
            this.map = map;
            this.count = count;
            this.phase = phase;
            this.scale = scale;
            this.rough = rough;
            this.now = now;
        }

        GeneralPath[] get(int out, int bands) {
            if (this.bands != bands) {
                paths = new GeneralPath[2][bands * STEPS];
                map.trace(paths, bands, count, phase, scale, rough);
                this.bands = bands;
            }
            return paths[out];
        }
    }

    private final class Lines extends Marks {

        private final Traced t;
        private final int out, bands;
        private final float width;

        Lines(Traced t, int out, int bands, float width) {
            this.t = t;
            this.out = out;
            this.bands = bands;
            this.width = width;
        }

        @Override
        int count() {
            return bands * STEPS;
        }

        @Override
        void at(int i, At p) {
            AlcGraphParts.copy(run.mid, p);
            int b = i / STEPS;
            p.u = bands < 2 ? 0.5f : b / (bands - 1f);
            p.shade = (b + 0.5f) / bands;
            p.id = AlcGraphParts.mix(salt, b);
            p.m = b;
            if (bands > 1) {
                p.slot = b;
                p.slots = bands;
            }
        }

        @Override
        int row(int i) {
            return i / STEPS;
        }

        @Override
        int draw(int i, GeneralPath to) {
            GeneralPath p = t.get(out, bands)[i];
            if (p != null) {
                to.append(p, false);
            }
            return p == null ? 0 : 1;
        }

        /** a colour that changes along what it colours: here, with the height */
        @Override
        Marks cut(int steps) {
            return bands > 1 ? this : new Lines(t, out, Math.min(steps, BANDS), width);
        }

        @Override
        float width() {
            return width;
        }

        /** (where colours mix, each step is a shape of its own) */
        @Override
        boolean fades() {
            return t.map.steps > 1;
        }

        @Override
        Color tint(int i, Color c) {
            return t.map.tint(out, i / STEPS, bands, i % STEPS, c, t.now);
        }
    }

    // ---------------------------------------------------------------- noise

    /** smooth value noise in -1..1, the same everywhere for every stroke */
    private static float valueNoise(float x, float y) {
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y);
        float fx = x - xi, fy = y - yi;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        float a = hash(xi, yi), b = hash(xi + 1, yi), c = hash(xi, yi + 1), d = hash(xi + 1, yi + 1);
        return (a + (b - a) * fx) + ((c + (d - c) * fx) - (a + (b - a) * fx)) * fy;
    }

    private static float hash(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xffff) / 32767.5f - 1f;
    }
}
