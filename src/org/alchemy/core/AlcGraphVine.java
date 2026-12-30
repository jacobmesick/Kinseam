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
import java.awt.geom.Ellipse2D;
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
 * Kinseam: the Vine brush as a node. It grows along each path that comes in, and gives its parts one by one (stem,
 * tendrils, leaves, flowers, hearts), so each can have its own Layer and colours, and the places of its flowers, for
 * something else to sit there. A drop shakes petals and leaves off, silence wilts it.
 */
final class AlcGraphVine extends AlcGraphLife.Living {

    private static final int MAX_NODES = 160, MAX_BITS = 240;
    private static final long UNFURL_MS = 700;

    /** A place on the stem with a leaf, and maybe a flower or a tendril */
    private static final class Bud {

        double s, jitter, phase, rot;
        int petals, left, side;
        boolean flower, tendril, leafGone;
        long born = -1, regrowAt, lastPetal, id;
        /** what falls gets the colour of what it fell off */
        final At at = new At();
    }

    private static final class Fall {

        final AlcVine.Bit bit;
        final Bud from;

        Fall(AlcVine.Bit bit, Bud from) {
            this.bit = bit;
            this.from = from;
        }
    }

    /** One line's vine */
    private static final class Vine {

        final Random plan, chance;
        final long id;
        final List<Bud> buds = new ArrayList<Bud>();
        final List<Fall> falls = new ArrayList<Fall>();
        double grown, next = -1;
        int side = 1;
        /** the line as it was drawn (how far along) and as it is now (where) */
        Path a, now;
        float[] arc = new float[0];

        Vine(long id, long seed) {
            this.id = id;
            plan = new Random(seed);
            chance = new Random(seed * 31 + 7);
        }

        double length() {
            return a == null ? 0 : a.len;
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

        int seg(double s) {
            int i = Arrays.binarySearch(arc, (float) s);
            i = i < 0 ? -i - 2 : i;
            return Math.max(0, Math.min(arc.length - 2, i));
        }

        /** x, y and the stem's angle at s */
        double[] at(double s) {
            if (now.n < 2) {
                return new double[]{now.xs[0], now.ys[0], 0};
            }
            int i = seg(s);
            double l = arc[i + 1] - arc[i], t = l <= 0 ? 0 : (s - arc[i]) / l;
            double dx = now.xs[i + 1] - now.xs[i], dy = now.ys[i + 1] - now.ys[i];
            return new double[]{now.xs[i] + dx * t, now.ys[i] + dy * t, Math.atan2(dy, dx)};
        }
    }

    private final List<Vine> vines = new ArrayList<Vine>();
    private double bloom = Double.NaN, vigor = 1, sway, quiet;
    private float kickEnv;
    private boolean dropping;
    private Part stem, tendrils, leaves, flowers, hearts;

    @Override
    boolean lives() {
        return true;
    }

    @Override
    Marks marks(String out) {
        return "tendrils".equals(out) ? tendrils : "leaves".equals(out) ? leaves : "flowers".equals(out) ? flowers : "hearts".equals(out) ? hearts : stem;
    }

    /** how big its parts are, where the pen was pressed: a vine doesn't swell while it is drawn */
    private double size() {
        At p = new At();
        p.x = run.ink.xs[0];
        p.y = run.ink.ys[0];
        return Math.max(0.5, set("size").at(p));
    }

    // ---------------------------------------------------------------- the music

    /** 0: neither, or which part of the song it is; and how open the flowers want to be */
    private double target() {
        float build = run.music.now("Build");
        if (run.music.now("Drop") > 0) {
            return AlcVine.bloomTarget(AlcAudioSections.DROP, 0, level, true);
        } else if (build > 0) {
            return AlcVine.bloomTarget(AlcAudioSections.BUILD, Math.round((build - 0.25f) / 0.125f), level, true);
        } else if (run.music.now("Breakdown") > 0) {
            return AlcVine.bloomTarget(AlcAudioSections.BREAKDOWN, 0, level, true);
        }
        return AlcVine.bloomTarget(AlcAudioSections.FULL, 0, level, true);
    }

    @Override
    boolean step(float dt) {
        kickEnv = kick ? 1 : kickEnv * (float) Math.exp(-dt * 5);
        double open = target();
        bloom = Double.isNaN(bloom) ? open : AlcVine.approach(bloom, open, dt, open > bloom ? 1.2 : 2.5);
        quiet = AlcVine.isQuiet(level) ? quiet + dt : 0;
        double alive = AlcVine.vigorTarget(level, quiet, run.music.now("Breakdown") > 0 ? AlcAudioSections.BREAKDOWN : AlcAudioSections.FULL);
        vigor = AlcVine.approach(vigor, alive, dt, alive > vigor ? 1 : 3);
        sway += dt * (0.3 + 0.7 * vigor);
        boolean drop = run.music.now("Drop") > 0, dropped = drop && !dropping;
        dropping = drop;
        int grow = Math.round(now("grow"));
        for (Vine v : vines) {
            v.grown = grow >= 100 ? v.length() : Math.min(v.length(), v.grown + dt * AlcVine.growSpeed(grow, level));
            for (Iterator<Fall> it = v.falls.iterator(); it.hasNext();) {
                AlcVine.Bit b = it.next().bit;
                b.step(dt);
                if (!b.alive()) {
                    it.remove();
                }
            }
            if (dropped && now("shed") > 0 && v.a != null) {
                shed(v, Math.round(now("shed")), size());
            }
        }
        return true;
    }

    /** A drop: petals come off, and with a high Shed some leaves */
    private void shed(Vine v, int shed, double sz) {
        for (Bud b : v.buds) {
            if (b.born < 0 || v.falls.size() >= MAX_BITS) {
                continue;
            }
            double[] p = v.at(b.s);
            if (b.flower) {
                int k = AlcVine.shedCount(b.left, shed);
                double[] c = centre(b, p, sz);
                for (int i = 0; i < k && v.falls.size() < MAX_BITS; i++) {
                    double a = b.rot + (b.left - 1 - i) * 2 * Math.PI / b.petals;
                    AlcVine.Bit f = new AlcVine.Bit(c[0] + Math.cos(a) * sz * 0.6, c[1] + Math.sin(a) * sz * 0.6, a, v.chance.nextLong());
                    f.size = sz * 0.9;
                    v.falls.add(new Fall(f, b));
                }
                b.left -= k;
                b.lastPetal = run.now + 1500;
            }
            if (!b.leafGone && AlcVine.leafFalls(v.chance.nextDouble(), shed)) {
                double a = AlcVine.leafAngle(p[2], b.side, 0, 0);
                AlcVine.Bit f = new AlcVine.Bit(p[0] + Math.cos(a) * sz * 0.8, p[1] + Math.sin(a) * sz * 0.8, a, v.chance.nextLong());
                f.leaf = true;
                f.size = sz * 1.5 * b.jitter;
                v.falls.add(new Fall(f, b));
                b.leafGone = true;
                b.regrowAt = run.now + 3000 + v.chance.nextInt(3000);
            }
        }
    }

    private static double[] centre(Bud b, double[] p, double sz) {
        double a = p[2] - b.side * 0.7;
        return new double[]{p[0] + Math.cos(a) * sz * 0.7, p[1] + Math.sin(a) * sz * 0.7};
    }

    private static double ease(double t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    // ---------------------------------------------------------------- the shapes

    /** the vine of each line coming in; those there already go on growing */
    private void plan() {
        Path[] in = pathsIn(), moved = flowed();
        double gap = Math.max(4, now("gap"));
        float share = now("flowers");
        List<Vine> had = new ArrayList<Vine>(vines);
        vines.clear();
        for (int k = 0; k < in.length; k++) {
            if (in[k].n < 1) {
                continue;
            }
            Vine v = null;
            for (Vine o : had) {
                v = o.id == in[k].id ? o : v;
            }
            had.remove(v);
            v = v == null ? new Vine(in[k].id, seed(in[k].id)) : v;
            v.take(in[k], moved[k]);
            v.grown = Math.min(v.grown, v.length());
            v.next = v.next < 0 ? gap / 2 : v.next;
            for (; v.next <= v.length(); v.next += gap) {
                if (v.buds.size() >= MAX_NODES) {
                    trimmed = MAX_NODES;
                    break;
                }
                Bud b = new Bud();
                b.s = v.next;
                b.side = v.side;
                v.side = -v.side;
                b.jitter = 0.8 + 0.4 * v.plan.nextDouble();
                b.phase = v.plan.nextDouble() * 6.28;
                b.rot = v.plan.nextDouble() * 6.28;
                b.flower = v.plan.nextInt(100) < share;
                b.tendril = !b.flower && v.plan.nextInt(100) < 30;
                b.petals = b.left = 5 + v.plan.nextInt(2);
                b.id = AlcGraphParts.mix(AlcGraphParts.mix(v.id, salt), v.buds.size());
                v.buds.add(b);
            }
            vines.add(v);
        }
    }

    @Override
    void make() {
        plan();
        double sz = size(), wilt = share("wilt"), droop = (1 - vigor) * wilt;
        stem = new Part(wilt);
        leaves = new Part(wilt);
        tendrils = new Part(wilt);
        tendrils.line = (float) Math.max(1, sz / 9);
        flowers = new Part(wilt * 0.6);
        hearts = new Part(wilt * 0.6);
        List<double[]> places = new ArrayList<double[]>();
        List<Bud> of = new ArrayList<Bud>();
        Part fallen = new Part(0), petals = new Part(0);
        for (Vine v : vines) {
            At mid = new At();
            v.now.middle(mid);
            GeneralPath s = stem(v, Math.max(1.2, sz * 0.42) * (0.85 + 0.15 * vigor));
            if (s != null) {
                stem.add(s, mid);
            }
            for (Bud b : v.buds) {
                if (b.s > v.grown || b.s > v.length()) {
                    break;
                }
                if (b.born < 0) {
                    b.born = run.now;
                }
                if (b.leafGone && run.now >= b.regrowAt && vigor > 0.5) {
                    b.leafGone = false;
                    b.born = run.now;   // unfurls again
                }
                bud(v, b, sz, droop, places, of);
            }
            for (Fall f : v.falls) {
                AlcVine.Bit b = f.bit;
                double k = Math.min(1, b.life * 1.6);   // shrinks away at the end
                if (b.leaf) {
                    fallen.add(AlcVine.leaf(b.x, b.y, b.rot, b.size * k, b.size * k * 0.34), f.from.at);
                } else {
                    petals.add(AlcVine.petal(b.x, b.y, b.rot, b.size * k, b.size * k * 0.35), f.from.at);
                }
            }
        }
        // what falls is in front of what still hangs
        leaves.add(fallen);
        flowers.add(petals);
        marks = new Part(0).add(stem).add(leaves).add(flowers).add(hearts);   // (the whole of it, for the node's little picture)
        cost = marks.count() / 4 + 1;
        points = points(places, of);
    }

    /** one place on the stem, as open as it is now */
    private void bud(Vine v, Bud b, double sz, double droop, List<double[]> places, List<Bud> of) {
        double g = ease((run.now - b.born) / (double) UNFURL_MS);
        double[] p = v.at(b.s);
        At at = b.at;
        int i = v.now.n < 2 ? 0 : v.seg(b.s);
        at.x = (float) p[0];
        at.y = (float) p[1];
        at.angle = (float) p[2];
        at.u = v.length() > 0 ? (float) (b.s / v.length()) : 0.5f;
        at.ink = v.now.ink[i];
        at.id = b.id;
        double sw = 0.10 * Math.sin(sway * 2.2 + b.phase) * (0.4 + 0.6 * vigor) + 0.18 * kickEnv * b.side * vigor;
        if (!b.leafGone) {
            double len = sz * 2.1 * b.jitter * g * (0.8 + 0.2 * vigor);
            leaves.add(AlcVine.leaf(p[0], p[1], AlcVine.leafAngle(p[2], b.side, droop, sw), len, len * 0.34), at);
        }
        if (b.tendril) {
            tendrils.add(AlcVine.tendril(p[0], p[1], p[2] - b.side * 1.2 + sw * 0.5, -b.side, sz * 2.6, g * (0.7 + 0.3 * vigor)), at);
        }
        if (!b.flower) {
            return;
        }
        if (b.left < b.petals && vigor > 0.6 && run.now - b.lastPetal > 1200) {
            b.left++;   // they grow back one by one while it is lively
            b.lastPetal = run.now;
        }
        double fg = ease((run.now - b.born - UNFURL_MS * 0.5) / UNFURL_MS);
        if (fg > 0) {
            double[] c = centre(b, p, sz);
            double open = bloom * (0.35 + 0.65 * (1 - droop)), r = sz * 1.4 * b.jitter * fg, rot = b.rot + 0.15 * Math.sin(sway + b.phase);
            flowers.add(AlcVine.flower(c[0], c[1], r, b.petals, open, rot, b.left), at);
            double hr = r * (0.16 + 0.08 * open) * (1 + 0.4 * kickEnv * vigor);
            hearts.add(new GeneralPath(new Ellipse2D.Double(c[0] - hr, c[1] - hr, 2 * hr, 2 * hr)), at);
            places.add(new double[]{c[0], c[1], rot, fg});
            of.add(b);
        }
    }

    /** the stem: a ribbon up to the growing tip, thinner towards it (null: nothing yet) */
    private static GeneralPath stem(Vine v, double w) {
        Path a = v.now;
        if (a.n < 2 || v.grown <= 0.5) {
            return null;
        }
        int last = v.seg(v.grown), n = last + 2;
        double[] tip = v.at(v.grown);
        double[][] l = new double[n][];
        for (int i = 0; i < n; i++) {
            boolean end = i > last;
            int j = Math.min(i + 1, a.n - 1), k = Math.max(0, i - 1);
            double x = end ? tip[0] : a.xs[i], y = end ? tip[1] : a.ys[i], t = end ? tip[2] : Math.atan2(a.ys[j] - a.ys[k], a.xs[j] - a.xs[k]);
            double hw = AlcVine.width(end ? v.grown : v.arc[i], v.grown, w) / 2 * (end ? 1 : a.thin(i));
            l[i] = new double[]{x, y, Math.sin(t) * hw, Math.cos(t) * hw};
        }
        GeneralPath p = new GeneralPath(GeneralPath.WIND_NON_ZERO, n * 2 + 2);
        p.moveTo((float) (l[0][0] - l[0][2]), (float) (l[0][1] + l[0][3]));
        for (int i = 1; i < n; i++) {
            p.lineTo((float) (l[i][0] - l[i][2]), (float) (l[i][1] + l[i][3]));
        }
        for (int i = n - 1; i >= 0; i--) {
            p.lineTo((float) (l[i][0] + l[i][2]), (float) (l[i][1] - l[i][3]));
        }
        p.closePath();
        return p;
    }

    private static Points points(List<double[]> l, List<Bud> of) {
        int n = l.size();
        float[] x = new float[n], y = new float[n], a = new float[n], u = new float[n], thin = new float[n];
        int[] ink = new int[n];
        long[] id = new long[n];
        for (int i = 0; i < n; i++) {
            double[] p = l.get(i);
            At at = of.get(i).at;
            x[i] = (float) p[0];
            y[i] = (float) p[1];
            a[i] = (float) p[2];
            thin[i] = (float) p[3];
            u[i] = at.u;
            ink[i] = at.ink;
            id[i] = at.id;
        }
        return new Points(n, x, y, a, u, thin, ink, id);
    }

    /** One kind of thing on the vine: a mark each. Its colours go brown as it wilts */
    private final class Part extends Marks {

        private final List<GeneralPath> paths = new ArrayList<GeneralPath>();
        private final List<At> places = new ArrayList<At>();
        private final double wilt, vigor = AlcGraphVine.this.vigor;
        float line = Float.NaN;

        Part(double wilt) {
            this.wilt = wilt;
        }

        void add(GeneralPath p, At at) {
            At a = new At();
            AlcGraphParts.copy(at, a);
            a.k = a.m = paths.size();
            paths.add(p);
            places.add(a);
        }

        Part add(Part o) {
            for (int i = 0; i < o.paths.size(); i++) {
                add(o.paths.get(i), o.places.get(i));
            }
            return this;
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
            return 8;
        }

        @Override
        float width() {
            return line;
        }

        @Override
        Color tint(int i, Color c) {
            return AlcVine.tint(c, vigor, wilt);
        }
    }
}
