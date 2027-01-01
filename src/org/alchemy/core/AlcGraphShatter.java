/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.geom.Area;
import java.awt.geom.GeneralPath;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.alchemy.core.AlcGraphParts.At;
import org.alchemy.core.AlcGraphParts.Marks;
import org.alchemy.core.AlcGraphParts.Path;
import org.alchemy.core.AlcGraphParts.Points;

/**
 * Kinseam: what Particle Burst, Voronoi Shatter and Voronoi Cellular Weave are made of, as nodes. Burst apart: throws points off
 * their places on a kick, and springs pull them back. Shards: an area cut into pieces that do the same. Living cells: a band of
 * cells whose walls wander with the music.
 */
final class AlcGraphShatter {

    private AlcGraphShatter() {
    }

    /** the longest step a spring is worked out in, seconds */
    private static final float SHORT = 0.02f;

    // ---------------------------------------------------------------- Burst apart

    static final class Burst extends AlcGraphLife.Living {

        /** how far each point is from its place, and how fast it goes */
        private float[] dx = new float[0], dy = dx, vx = dx, vy = dx;
        private float due, age, hit;
        private boolean moving, once, thrown, gone;
        private Random random;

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
            once = set("on").index(run.mid) == 0;
            if (run.ink.down || gone) {
                return false;
            }
            due += dt;
            if (once) {
                age += dt;
                hit = thrown ? 0 : 1.4f;
                thrown = true;
                return true;
            }
            if (kick) {
                hit = 0.6f * (0.7f + bass * 0.8f);
            }
            return moving || hit > 0;
        }

        @Override
        boolean spent() {
            return gone;
        }

        @Override
        void make() {
            Points q = pointsIn();
            int n = q.n;
            if (dx.length < n) {
                dx = Arrays.copyOf(dx, n);
                dy = Arrays.copyOf(dy, n);
                vx = Arrays.copyOf(vx, n);
                vy = Arrays.copyOf(vy, n);
            }
            float life = Math.max(0.1f, now("life")), t = once ? age / life : 0, left = Math.min(0.1f, due);
            due = 0;
            gone = once && t >= 1;
            if (gone) {
                points = AlcGraphParts.NO_POINTS;
                return;
            }
            if (hit > 0) {
                throwOut(q, (80 + now("force") * 12) * run.ink.scale * hit);
                hit = 0;
                moving = true;
            }
            float back = now("back"), damp = 6.5f * (float) Math.sqrt(back / 30);
            while (moving && left > 0) {
                float dt = Math.min(SHORT, left), most = 0, drag = (float) Math.exp(-dt * 2.2f);
                left -= dt;
                for (int i = 0; i < n; i++) {
                    if (once) {
                        vx[i] *= drag;
                        vy[i] = vy[i] * drag + 60 * dt;   // a little gravity
                    } else {
                        vx[i] -= (dx[i] * back + vx[i] * damp) * dt;
                        vy[i] -= (dy[i] * back + vy[i] * damp) * dt;
                    }
                    dx[i] += vx[i] * dt;
                    dy[i] += vy[i] * dt;
                    most = Math.max(most, Math.abs(dx[i]) + Math.abs(dy[i]) + (Math.abs(vx[i]) + Math.abs(vy[i])) * 0.02f);
                }
                if (!once && most < 0.2f) {
                    moving = false;
                    Arrays.fill(dx, 0);
                    Arrays.fill(dy, 0);
                    Arrays.fill(vx, 0);
                    Arrays.fill(vy, 0);
                }
            }
            if (!moving && !once) {
                points = q;
                return;
            }
            float[] x = new float[n], y = new float[n], alpha = q.alpha;
            for (int i = 0; i < n; i++) {
                x[i] = q.xs[i] + dx[i];
                y[i] = q.ys[i] + dy[i];
            }
            if (once) {
                alpha = new float[n];
                for (int i = 0; i < n; i++) {
                    alpha[i] = (1 - t) * (1 - t) * (q.alpha == null ? 1 : q.alpha[i]);
                }
            }
            cost = n / 4 + 1;
            points = new Points(n, x, y, q.angle, q.u, q.thin, q.ink, q.id);
            points.taper = q.taper;
            points.rows = q.rows;
            points.alpha = alpha;
        }

        /** every point flies out from the middle of them all, each a little differently */
        private void throwOut(Points q, float speed) {
            float cx = 0, cy = 0;
            for (int i = 0; i < q.n; i++) {
                cx += q.xs[i] / q.n;
                cy += q.ys[i] / q.n;
            }
            for (int i = 0; i < q.n; i++) {
                float ox = q.xs[i] + dx[i] - cx, oy = q.ys[i] + dy[i] - cy;
                double a = ox * ox + oy * oy < 1e-6f ? random.nextDouble() * Math.PI * 2 : Math.atan2(oy, ox) + random.nextGaussian() * 0.6;
                float v = speed * (0.4f + random.nextFloat() * 0.9f);
                vx[i] += (float) Math.cos(a) * v;
                vy[i] += (float) Math.sin(a) * v;
            }
        }
    }

    // ---------------------------------------------------------------- Shards

    static final class Shards extends AlcGraphLife.Living {

        private List<AlcCells.Cell> plan = new ArrayList<AlcCells.Cell>();
        /** how far out each is and how far round, and how fast */
        private float[] far = new float[0], turn = far, speed = far, spin = far;
        private float due;
        private boolean hit, moving;
        private Random random;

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
            int on = set("on").index(run.mid);
            hit |= on != 1 && kick || on != 0 && snare;
            due += dt;
            return hit || moving;
        }

        @Override
        void make() {
            AlcCells.Params q = new AlcCells.Params();
            q.count = Math.max(2, Math.round(now("cells")));
            q.gap = now("seam");
            q.focus = now("focus");
            float band = now("band");
            boolean settled = settled(q.count, q.gap, q.focus, band, set("fills").index(run.mid));
            if (fresh() || !settled) {
                plan = new ArrayList<AlcCells.Cell>();
                for (Path a : from()) {
                    Area r = a.n < 1 ? null : area(a, band);
                    if (r != null) {
                        q.seed = seed(a.id);
                        plan.addAll(AlcCells.plan(r, a.xs, a.ys, a.n, q));
                    }
                }
                int n = plan.size();
                far = Arrays.copyOf(far, n);
                turn = Arrays.copyOf(turn, n);
                speed = Arrays.copyOf(speed, n);
                spin = Arrays.copyOf(spin, n);
            }
            float left = Math.min(0.1f, due), stiff = 20 + now("back") * 2.2f, damp = 2 * (float) Math.sqrt(stiff) * 0.75f, burst = now("burst") * 16 * run.ink.scale, whirl = share("spin") * 9;
            due = 0;
            if (hit) {
                for (int i = 0; i < far.length; i++) {
                    AlcCells.Cell c = plan.get(i);
                    speed[i] += burst * c.weight * (0.7f + 0.6f * random.nextFloat());
                    spin[i] += c.spin * whirl * c.weight * (0.5f + random.nextFloat());
                }
                hit = false;
                moving = true;
            }
            boolean stay = set("then").index(run.mid) == 0;
            while (moving && left > 0) {
                float dt = Math.min(SHORT, left), slow = (float) Math.exp(-dt * 1.5), most = 0;
                left -= dt;
                for (int i = 0; i < far.length; i++) {
                    if (stay) {
                        speed[i] *= slow;
                        spin[i] *= slow;
                    } else {
                        speed[i] -= (stiff * far[i] + damp * speed[i]) * dt;
                        spin[i] -= (stiff * turn[i] + damp * spin[i]) * dt;
                    }
                    far[i] += speed[i] * dt;
                    turn[i] += spin[i] * dt;
                    most = Math.max(most, (stay ? 0 : Math.abs(far[i]) + Math.abs(turn[i]) * 20) + (Math.abs(speed[i]) + Math.abs(spin[i]) * 20) * 0.02f);
                }
                moving = most > 0.05f;
            }
            cost = far.length / 4 + 1;
            final List<AlcCells.Cell> cells = plan;
            final float vary = share("vary"), line = Math.max(0.1f, run.ink.weight);
            final boolean outline = set("draw").index(run.mid) == 1;
            final long seed = seed(0);
            marks = new Marks() {

                @Override
                int count() {
                    return cells.size();
                }

                @Override
                void at(int i, At p) {
                    AlcCells.Cell c = cells.get(i);
                    p.x = c.cx;
                    p.y = c.cy;
                    p.angle = turn[i];
                    p.u = c.along;
                    p.ink = Math.round(c.along * (run.ink.n - 1));
                    p.k = p.m = i;
                    p.id = AlcGraphParts.mix(seed, i);
                    p.shade = c.shade;
                }

                @Override
                float width() {
                    return outline ? line : Float.NaN;
                }

                @Override
                float vary() {
                    return vary;
                }

                @Override
                int shades() {
                    return Shards.this.shades();
                }

                @Override
                int draw(int i, GeneralPath out) {
                    AlcCells.Cell c = cells.get(i);
                    float[] p = c.poly;
                    float ox = c.cx + c.dx * far[i], oy = c.cy + c.dy * far[i], cs = (float) Math.cos(turn[i]), sn = (float) Math.sin(turn[i]);
                    for (int k = 0; k < p.length; k += 2) {
                        float x = p[k] - c.cx, y = p[k + 1] - c.cy, px = ox + x * cs - y * sn, py = oy + x * sn + y * cs;
                        if (k == 0) {
                            out.moveTo(px, py);
                        } else {
                            out.lineTo(px, py);
                        }
                    }
                    out.closePath();
                    return p.length / 2;
                }
            };
        }

        /** what the line goes round, or a band along it: as asked, or (by itself) a band where it goes round next to nothing */
        private Area area(Path a, float band) {
            int fills = set("fills").index(run.mid);
            if (fills != 1) {
                Area in = AlcGraphNodes.area(a);
                if (fills == 2 || in != null && AlcCells.size(in) >= a.len * 12) {
                    return in;
                }
            }
            return AlcCells.band(a.xs, a.ys, a.n, band);
        }
    }

    // ---------------------------------------------------------------- Living cells

    static final class Tissue extends AlcGraphLife.Living {

        private static final int MOST = 260;

        /** the cells along one line: the seeds they grow round (the first so many: cells; the others only hold the edges) */
        private static final class Sheet {

            Path of;
            int cells;
            float cell;
            float[] bx, by, phase, rate, u;
            float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
            float[][] now;
        }

        private Sheet[] sheets = new Sheet[0];
        private float clock, jolt, loud;
        private Path[] was;

        @Override
        boolean lives() {
            return on("wobble", "pulse");
        }

        @Override
        boolean step(float dt) {
            jolt = kick ? 1 : jolt * (float) Math.exp(-dt * 6);
            clock += dt * (0.6f + 2.5f * level);
            loud = 0.35f + 0.9f * bass + 0.4f * level;
            return now("wobble") > 0 || now("pulse") > 0 && jolt > 0.005f;
        }

        private static void put(List<float[]> l, float x, float y, long id) {
            l.add(new float[]{x, y, AlcGraphParts.chance(id, 1) * 6.283f, 0.6f + 0.9f * AlcGraphParts.chance(id, 2)});
        }

        private Sheet sheet(Path a, float width, float size) {
            Sheet s = new Sheet();
            s.of = a;
            float half = width / 2, cell = s.cell = Math.max(size, (float) Math.sqrt((a.len + width) * width / MOST));
            int along = Math.max(1, (int) Math.ceil(a.len / cell)), across = Math.max(1, Math.round(width / cell));
            long seed = seed(a.id);
            List<float[]> in = new ArrayList<float[]>(), edge = new ArrayList<float[]>();
            AlcGraphSmoke.Spot q = new AlcGraphSmoke.Spot();
            Path[] one = {a};
            float[] u = new float[(along + 1) * across];
            for (int i = 0; i <= along; i++) {
                float d = Math.min(a.len, i * cell);
                q.find(one, d);
                if (q.nx == 0 && q.ny == 0) {
                    q.ny = 1;
                }
                for (int c = 0; c < across; c++) {
                    long id = AlcGraphParts.mix(seed, i * 1000L + c);
                    float jx = (AlcGraphParts.chance(id, 3) - 0.5f) * cell * 0.8f, jy = (AlcGraphParts.chance(id, 4) - 0.5f) * cell * 0.48f;
                    float off = Math.max(-half + 2, Math.min(half - 2, -half + (c + 0.5f) * (width / across) + jy));
                    u[in.size()] = a.len > 0 ? d / a.len : 0.5f;
                    put(in, q.x + q.nx * off + q.ny * jx, q.y + q.ny * off - q.nx * jx, id);
                }
                float g = half + cell * 0.5f;
                put(edge, q.x + q.nx * g, q.y + q.ny * g, 0);
                put(edge, q.x - q.nx * g, q.y - q.ny * g, 0);
                if (i == 0 || i == along) {   // round the ends
                    float tx = i == 0 ? -q.ny : q.ny, ty = i == 0 ? q.nx : -q.nx;
                    int steps = Math.max(4, (int) (Math.PI * g / cell));
                    for (int k = 1; k < steps; k++) {
                        double e = Math.PI * k / steps - Math.PI / 2;
                        float ca = (float) Math.cos(e), sa = (float) Math.sin(e);
                        put(edge, q.x + (tx * ca - ty * sa) * g, q.y + (tx * sa + ty * ca) * g, 0);
                    }
                }
            }
            s.cells = in.size();
            s.u = u;
            in.addAll(edge);
            int n = in.size();
            s.bx = new float[n];
            s.by = new float[n];
            s.phase = new float[n];
            s.rate = new float[n];
            for (int i = 0; i < n; i++) {
                float[] p = in.get(i);
                s.bx[i] = p[0];
                s.by[i] = p[1];
                s.phase[i] = p[2];
                s.rate[i] = p[3];
                s.x0 = Math.min(s.x0, p[0] - cell);
                s.y0 = Math.min(s.y0, p[1] - cell);
                s.x1 = Math.max(s.x1, p[0] + cell);
                s.y1 = Math.max(s.y1, p[1] + cell);
            }
            return s;
        }

        @Override
        void make() {
            Path[] in = pathsIn();
            float width = Math.max(4, now("width")), size = Math.max(4, now("size"));
            if (!settled(width, size) | !Arrays.equals(was, in)) {
                was = in.clone();
                sheets = new Sheet[in.length];
                for (int i = 0; i < in.length; i++) {
                    sheets[i] = sheet(in[i], width, size);
                }
            }
            int all = 0;
            for (Sheet s : sheets) {
                float[] x = s.bx.clone(), y = s.by.clone();
                float amp = s.cell * 0.45f * share("wobble") * loud, kicked = s.cell * 0.35f * share("pulse") * jolt;
                for (int i = 0; i < s.cells; i++) {
                    float h = s.phase[i], r = s.rate[i];
                    x[i] += (float) Math.sin(clock * r + h) * amp + (float) Math.sin(h * 3.1f) * kicked;
                    y[i] += (float) Math.cos(clock * r * 0.83f + h * 1.7f) * amp + (float) Math.cos(h * 2.3f) * kicked;
                }
                s.now = AlcVoronoi.cells(x, y, x.length, s.cells, s.x0, s.y0, s.x1, s.y1);
                all += s.cells;
            }
            hearts(all);
            cost = all * 2 + 1;
            final float gap = now("seam") / 2, vary = share("vary"), line = Math.max(0.1f, run.ink.weight);
            final boolean web = set("draw").index(run.mid) == 1;
            final int count = all;
            final Points q = points;
            final float[][] cells = new float[all][];
            int k = 0;
            for (Sheet s : sheets) {
                for (float[] c : s.now) {
                    cells[k++] = c;
                }
            }
            marks = new Marks() {

                @Override
                int count() {
                    return count;
                }

                @Override
                void at(int i, At p) {
                    q.at(i, p);
                    p.shade = AlcGraphParts.chance(p.id, 5);
                }

                @Override
                float width() {
                    return web ? line : Float.NaN;
                }

                @Override
                float vary() {
                    return web ? 0 : vary;
                }

                @Override
                int shades() {
                    return Tissue.this.shades();
                }

                @Override
                int draw(int i, GeneralPath out) {
                    float[] c = cells[i];
                    if (c == null || c.length < 6) {
                        return 0;
                    }
                    AlcVoronoi.addTo(out, web ? c : AlcVoronoi.inset(c, gap));
                    return c.length / 2;
                }
            };
        }

        /** the middle of each cell, as points */
        private void hearts(int all) {
            float[] x = new float[all], y = new float[all], u = new float[all];
            int[] ink = new int[all];
            long[] id = new long[all];
            int k = 0;
            for (Sheet s : sheets) {
                for (int i = 0; i < s.cells; i++, k++) {
                    float[] c = s.now[i];
                    x[k] = s.bx[i];
                    y[k] = s.by[i];
                    if (c != null && c.length >= 6) {
                        x[k] = y[k] = 0;
                        for (int q = 0; q < c.length; q += 2) {
                            x[k] += c[q] / (c.length / 2);
                            y[k] += c[q + 1] / (c.length / 2);
                        }
                    }
                    u[k] = s.u[i];
                    ink[k] = s.of.ink[Math.round(u[k] * (s.of.n - 1))];
                    id[k] = AlcGraphParts.mix(s.of.id + salt, i);
                }
            }
            points = new Points(all, x, y, new float[all], u, null, ink, id);
        }
    }
}
