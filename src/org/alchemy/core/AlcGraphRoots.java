/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import org.alchemy.core.AlcGraphParts.At;
import org.alchemy.core.AlcGraphParts.Marks;
import org.alchemy.core.AlcGraphParts.Path;
import org.alchemy.core.AlcGraphParts.Points;

/**
 * Kinseam: the Roots brush as a node. Roots start along each path that comes in and wander off, pulled one way (down,
 * unless Direction says otherwise), and branch. A kick sends sap along them. The roots, the line they start from and the
 * sap are outputs of their own, and so are the tips, for something else to sit there.
 */
final class AlcGraphRoots extends AlcGraphLife.Living {

    private static final int MAX_ROOTS = 300, MAX_PULSES = 4;
    /** in silence they grow at a third of the speed, and the sap beats this often, ms */
    private static final float QUIET = 0.3f;
    private static final long HEARTBEAT_MS = 2500;

    /** A main root with its branches, planned as if it started at 0, 0 and down were down */
    private static final class Plant {

        double s;
        final List<AlcRoot.Root> roots = new ArrayList<AlcRoot.Root>();
        /** those that are full grown */
        GeneralPath[] full;
        final At at = new At();
    }

    /** One line's roots */
    private static final class Bed {

        final Random random;
        final long id;
        final List<Plant> plants = new ArrayList<Plant>();
        /** how far each kick's sap is, and how fast, px */
        final List<double[]> pulses = new ArrayList<double[]>();
        double next = Double.NaN, farthest;
        int count;
        Path a, now;
        float[] arc = new float[0];

        Bed(long id, long seed) {
            this.id = id;
            random = new Random(seed);
        }

        void take(Path p, Path moved) {
            if (p != a) {
                arc = new float[p.n];
                for (int i = 0; i < p.n; i++) {
                    arc[i] = p.u[i] * p.len;
                }
            }
            a = p;
            now = moved;
        }

        void at(double s, Path on, At into) {
            int i = Arrays.binarySearch(arc, (float) s);
            i = Math.max(0, Math.min(on.n - 2, i < 0 ? -i - 2 : i));
            int j = Math.min(on.n - 1, i + 1);
            double l = arc[j] - arc[i], t = l <= 0 ? 0 : Math.max(0, Math.min(1, (s - arc[i]) / l));
            into.x = (float) (on.xs[i] + (on.xs[j] - on.xs[i]) * t);
            into.y = (float) (on.ys[i] + (on.ys[j] - on.ys[i]) * t);
            into.ink = on.ink[i];
        }
    }

    private final List<Bed> beds = new ArrayList<Bed>();
    private double clock, bassEnv, changeEnv, calm = 1, silent, sincePulse;
    private boolean growing = true, sapped;
    /** the roots change in this frame; when they last did, and which change they were last made for */
    private boolean due;
    private long changed, made = -1;
    private Part roots, base, sap;

    @Override
    boolean lives() {
        return true;
    }

    @Override
    Marks marks(String out) {
        return "base".equals(out) ? base : "sap".equals(out) ? sap : roots;
    }

    /** once they are grown only the sap changes */
    @Override
    long stamp(String out) {
        if (due) {
            changed = stamp;
            due = false;
        }
        return "sap".equals(out) ? stamp : changed;
    }

    @Override
    boolean step(float dt) {
        due |= growing || stamp > own;   // (or something that reaches it changed)
        bassEnv = Math.max(bass, bassEnv * Math.exp(-dt * 5));
        changeEnv = Math.max(Math.min(1, run.music.now("Change")), changeEnv * Math.exp(-dt * 4));
        silent = level >= 0.01f ? 0 : silent + dt;
        calm += ((silent > 1 ? QUIET : 1) - calm) * Math.min(1, dt / 1.5 * 3);
        double spurt = share("bass"), much = now("sap"), speed = (8 + share("grow") * 60) * (1 + 1.5 * spurt * bassEnv + spurt * changeEnv) * calm;
        clock += speed * dt;
        sincePulse += dt * 1000;
        double pulse = much <= 0 ? 0 : kick ? 260 + 340 * changeEnv : calm < 0.6 && sincePulse > HEARTBEAT_MS ? 140 : 0;
        if (pulse > 0) {
            sincePulse = 0;
        }
        boolean moves = growing, runs = false;
        for (Bed b : beds) {
            for (Iterator<double[]> it = b.pulses.iterator(); it.hasNext();) {
                double[] p = it.next();
                p[0] += p[1] * dt;
                if (p[0] > b.farthest + 40) {
                    it.remove();
                }
            }
            if (pulse > 0 && !run.ink.down) {
                if (b.pulses.size() >= MAX_PULSES) {
                    b.pulses.remove(0);
                }
                b.pulses.add(new double[]{0, pulse});
            }
            runs |= !b.pulses.isEmpty();
        }
        moves |= runs || sapped;   // (once more, to take the last of it away)
        sapped = runs;
        return moves;
    }

    // ---------------------------------------------------------------- the shapes

    private void plan() {
        Path[] in = pathsIn(), moved = flowed();
        double spacing = 90 - Math.max(0, Math.min(100, now("density"))) * 0.6;
        List<Bed> had = new ArrayList<Bed>(beds);
        beds.clear();
        for (int k = 0; k < in.length; k++) {
            if (in[k].n < 1) {
                continue;
            }
            Bed b = null;
            for (Bed o : had) {
                b = o.id == in[k].id ? o : b;
            }
            had.remove(b);
            b = b == null ? new Bed(in[k].id, seed(in[k].id)) : b;
            b.take(in[k], moved[k]);
            b.next = Double.isNaN(b.next) ? spacing * 0.4 : b.next;
            while (b.next <= b.a.len && b.count < MAX_ROOTS) {
                double s = b.next;
                b.next += spacing * (0.7 + b.random.nextDouble() * 0.6);
                plant(b, s, b.random.nextGaussian() * 0.25, 0.75 + b.random.nextDouble() * 0.35);
            }
            if (b.count >= MAX_ROOTS) {
                trimmed = MAX_ROOTS;
            }
            if (b.plants.isEmpty() && !run.ink.down) {   // a tap: a little tuft
                for (int i = -1; i <= 1; i++) {
                    plant(b, 0, i * 0.55 + b.random.nextGaussian() * 0.1, i == 0 ? 1 : 0.7);
                }
            }
            beds.add(b);
        }
    }

    private void plant(Bed b, double s, double lean, double share) {
        Plant p = new Plant();
        p.s = s;
        b.at(s, b.a, p.at);
        AlcRoot.plan(p.roots, b.random, 0, 0, Math.PI / 2 + lean, Math.max(1, set("depth").at(p.at)) * share, Math.max(1.2, set("thickness").at(p.at)),
                Math.round(now("branches")), now("wiggle") / 50, clock, MAX_ROOTS - b.count);
        for (AlcRoot.Root r : p.roots) {
            b.farthest = Math.max(b.farthest, r.start - clock + r.len);
        }
        p.full = new GeneralPath[p.roots.size()];
        b.count += p.roots.size();
        b.plants.add(p);
    }

    @Override
    void make() {
        plan();
        double turn = Math.toRadians(now("direction")), much = now("sap"), half = 14 + much * 0.22;
        float glow = (float) (Math.min(255, 70 + much * 1.2 + 60 * changeEnv) / 255);
        boolean all = stamp("o") > made || roots == null;
        made = changed;
        List<At> tips = new ArrayList<At>();
        sap = new Part();
        if (all) {
            roots = new Part();
            base = new Part();
            growing = run.ink.down;
        }
        for (Bed b : beds) {
            if (all) {
                line(b);
            }
            for (Plant p : b.plants) {
                b.at(p.s, b.now, p.at);
                AffineTransform to = AffineTransform.getTranslateInstance(p.at.x, p.at.y);
                to.rotate(turn);
                double begun = p.roots.isEmpty() ? 0 : p.roots.get(0).start;
                for (int i = 0; i < p.roots.size(); i++) {
                    AlcRoot.Root r = p.roots.get(i);
                    double grown = clock - r.start;
                    if (grown <= 0) {
                        growing = true;
                        continue;
                    }
                    GeneralPath g = p.full[i];
                    if (g == null) {
                        g = new GeneralPath(GeneralPath.WIND_NON_ZERO, 64);
                        AlcRoot.outline(r, grown, g);
                        if (grown >= r.len) {
                            p.full[i] = g;   // full grown: never worked out again
                        } else {
                            growing = true;
                        }
                    }
                    At at = new At();
                    AlcGraphParts.copy(p.at, at);
                    at.u = (float) Math.min(1, r.depth * 0.25 + r.shade * 0.2);
                    at.id = AlcGraphParts.mix(AlcGraphParts.mix(b.id, salt), Double.doubleToLongBits(p.s) + i);
                    if (all) {
                        roots.add((GeneralPath) g.createTransformedShape(to), at, Math.max(150, 245 - r.depth * 30) / 245f);
                        tips.add(tip(r, Math.min(grown, r.len), to, turn, at));
                    }
                    if (r.depth <= 1 && !b.pulses.isEmpty()) {
                        GeneralPath glows = new GeneralPath(GeneralPath.WIND_NON_ZERO, 32);
                        boolean any = false;
                        for (double[] pu : b.pulses) {
                            double s = pu[0] - (r.start - begun);
                            any |= AlcRoot.stretch(r, s - half, Math.min(Math.min(r.len, grown), s + half), 0.75, glows);
                        }
                        if (any) {
                            glows.transform(to);
                            sap.add(glows, at, glow);
                        }
                    }
                }
            }
        }
        marks = roots;
        cost = ((all ? roots.count() : 0) + sap.count()) / 4 + 1;
        points = all ? points(tips) : points;
    }

    /** the line they start from, thinner towards the pen */
    private void line(Bed b) {
        Path a = b.now;
        if (a.n < 2 || a.len < AlcRoot.STEP) {
            return;
        }
        AlcRoot.Root r = new AlcRoot.Root();
        int n = Math.max(1, (int) (b.a.len / AlcRoot.STEP));
        At at = new At();
        r.path = new float[n + 1][];
        for (int i = 0; i <= n; i++) {
            b.at(b.a.len * i / n, a, at);
            r.path[i] = new float[]{at.x, at.y};
        }
        a.middle(at);
        r.len = n * AlcRoot.STEP;
        r.width = Math.max(1.2, now("line"));
        GeneralPath p = new GeneralPath(GeneralPath.WIND_NON_ZERO, n * 2 + 2);
        if (AlcRoot.outline(r, r.len, p)) {
            base.add(p, at, 1);
        }
    }

    private static At tip(AlcRoot.Root r, double grown, AffineTransform to, double turn, At of) {
        int n = r.path.length - 1;
        double f = Math.max(0, Math.min(n, grown / r.len * n));
        int i = Math.min(n - 1, (int) f);
        float[] a = r.path[i], b = r.path[i + 1], q = {(float) (a[0] + (b[0] - a[0]) * (f - i)), (float) (a[1] + (b[1] - a[1]) * (f - i))};
        to.transform(q, 0, q, 0, 1);
        At t = new At();
        AlcGraphParts.copy(of, t);
        t.x = q[0];
        t.y = q[1];
        t.angle = (float) (Math.atan2(b[1] - a[1], b[0] - a[0]) + turn);
        t.shade = (float) (grown / r.len);
        return t;
    }

    private static Points points(List<At> l) {
        int n = l.size();
        float[] x = new float[n], y = new float[n], a = new float[n], u = new float[n], thin = new float[n];
        int[] ink = new int[n];
        long[] id = new long[n];
        for (int i = 0; i < n; i++) {
            At t = l.get(i);
            x[i] = t.x;
            y[i] = t.y;
            a[i] = t.angle;
            u[i] = t.u;
            thin[i] = t.shade;   // what sits there grows with its root
            ink[i] = t.ink;
            id[i] = t.id;
        }
        return new Points(n, x, y, a, u, thin, ink, id);
    }

    private static final class Part extends Marks {

        private final List<GeneralPath> paths = new ArrayList<GeneralPath>();
        private final List<At> places = new ArrayList<At>();
        private final List<Float> alphas = new ArrayList<Float>();

        void add(GeneralPath p, At of, float alpha) {
            At at = new At();
            AlcGraphParts.copy(of, at);
            at.k = at.m = paths.size();
            paths.add(p);
            places.add(at);
            alphas.add(alpha);
        }

        @Override
        int count() {
            return paths.size();
        }

        @Override
        void at(int i, At into) {
            AlcGraphParts.copy(places.get(i), into);
        }

        @Override
        int draw(int i, GeneralPath out) {
            out.append(paths.get(i), false);
            return 24;
        }

        @Override
        boolean fades() {
            return true;
        }

        @Override
        float alpha(int i) {
            return alphas.get(i);
        }
    }
}
