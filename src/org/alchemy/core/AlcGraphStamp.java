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
import java.awt.geom.Area;
import java.awt.geom.GeneralPath;
import java.awt.geom.PathIterator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.alchemy.core.AlcGraphParts.At;
import org.alchemy.core.AlcGraphParts.Marks;
import org.alchemy.core.AlcGraphParts.Path;
import org.alchemy.core.AlcGraphParts.Points;

/** Kinseam: the Transient Stamp brush as nodes: points where the drums hit, and shapes from the shapes folder to put on them */
final class AlcGraphStamp {

    static final String[] DRUMS = {"kick", "snare", "hat"};
    static final String[] HITS = {"Kick random", "Snare random", "Hat random"};

    private AlcGraphStamp() {
    }

    /** marks one to a point: as strong as the point is */
    abstract static class OnPoints extends Marks {

        private final float[] alpha;

        OnPoints(Points q) {
            alpha = q.alpha;
        }

        @Override
        boolean fades() {
            return alpha != null;
        }

        @Override
        float alpha(int i) {
            return alpha == null ? 1 : alpha[i];
        }
    }

    /** Points along the pen, one more on every drum hit as you draw, and more that step along the finished stroke as the music plays on */
    static final class Drums extends AlcGraphLife.Living {

        /** a hit after the pen lifted: which drum, how hard, how far along (px), the how manieth, and when */
        private static final class Hit {

            int drum, turn;
            float hard;
            double far, at;
        }

        /** the newest takes the oldest one's place, so no other changes its shape */
        private final List<Hit> hits = new ArrayList<Hit>();
        private int next, turns;
        private double far, clock;
        /** when each point the pen made was first there */
        private double[] seen = new double[0];
        private Points[] each = new Points[3];
        private boolean fading;

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            super.begin(g, n);
            AlcGraphTrail.count(run);
        }

        @Override
        boolean lives() {
            return true;
        }

        @Override
        Points pointsOn(String out) {
            for (int i = 0; i < 3; i++) {
                if (out.equals(DRUMS[i] + "s")) {
                    return each[i];
                }
            }
            return points;
        }

        @Override
        boolean step(float dt) {
            clock += dt;
            boolean some = false;
            if (!run.ink.down) {
                int walks = set("walks").index(run.mid);
                boolean on = walks == 1 || walks == 0 && AlcGraphTrail.back(run) == 0;
                boolean[] now = {kick, snare, hat};
                for (int d = 0; on && d < 3; d++) {
                    if (now[d] && now(DRUMS[d]) > 0) {
                        some = true;
                        int keeps = Math.max(1, Math.round(now("keeps")));
                        while (hits.size() > keeps) {
                            hits.remove(hits.size() - 1);
                        }
                        next = next >= keeps ? 0 : next;
                        if (next >= hits.size()) {
                            hits.add(new Hit());
                        }
                        Hit h = hits.get(next++);
                        h.drum = d;
                        h.turn = turns++;
                        h.hard = d == 0 ? 0.5f + 0.5f * bass : 0.4f + 0.6f * level;
                        h.far = far += Math.max(8, now("step") * run.ink.scale);
                        h.at = clock;
                    }
                }
            }
            return some || fading;
        }

        @Override
        void make() {
            Path[] in = flowed();
            float every = now("spacing") * run.ink.scale, punch = share("punch"), fade = now("fade");
            float[] much = {share("kick"), share("snare"), share("hat")};
            int most = (int) (AlcGraphRun.MAX_MARKS * run.longest);
            float[][] f = new float[6][64];
            int[][] w = new int[2][64];
            long[] id = new long[64];
            int n = 0, made = 0;
            fading = false;
            for (int pass = 0; pass < 2; pass++) {
                for (int k = 0; k < (pass == 0 ? in.length : hits.size()) && in.length > 0; k++) {
                    Hit h = pass == 0 ? null : hits.get(k);
                    Path a = in[pass == 0 ? k : h.turn % in.length];
                    if (a.n < 1) {
                        continue;
                    }
                    float since = every;   // (one where the pen touches down)
                    for (int i = 0, last = pass == 0 ? a.n : 1; i < last && n < most; i++) {
                        int drum, j = i;
                        float hard, t = 0;
                        if (pass == 0) {
                            since += i == 0 ? 0 : (float) Math.hypot(a.xs[i] - a.xs[i - 1], a.ys[i] - a.ys[i - 1]);
                            drum = struck(a, i, much);
                            hard = i == 0 ? 0.8f : 0.45f;
                            if (drum >= 0) {
                                hard = 0.8f;
                            } else if (i == 0 || every > 0 && since >= every) {
                                drum = 0;
                                since = 0;
                            } else {
                                continue;
                            }
                        } else {
                            drum = h.drum;
                            hard = h.hard;
                            float u = a.len > 0 ? (float) (h.far % a.len / a.len) : 0;
                            for (j = 0; j < a.n - 2 && a.u[j + 1] <= u;) {
                                j++;
                            }
                            float d = j + 1 < a.n ? a.u[j + 1] - a.u[j] : 0;
                            t = d > 0 ? Math.max(0, Math.min(1, (u - a.u[j]) / d)) : 0;
                        }
                        double at;
                        if (pass == 0) {
                            if (made >= seen.length) {
                                seen = java.util.Arrays.copyOf(seen, made + 64);
                            }
                            if (seen[made] == 0) {
                                seen[made] = clock + 1e-6;
                            }
                            at = seen[made];
                        } else {
                            at = h.at;
                        }
                        float strong = fade > 0 ? (float) Math.max(0, 1 - (clock - at) / fade) : 1;
                        made++;
                        if (strong <= 0) {
                            continue;
                        }
                        fading |= fade > 0;
                        if (n == id.length) {
                            for (int q = 0; q < f.length; q++) {
                                f[q] = java.util.Arrays.copyOf(f[q], n * 2);
                            }
                            w[0] = java.util.Arrays.copyOf(w[0], n * 2);
                            w[1] = java.util.Arrays.copyOf(w[1], n * 2);
                            id = java.util.Arrays.copyOf(id, n * 2);
                        }
                        int b = Math.min(j + 1, a.n - 1), c = b > j ? j : Math.max(0, j - 1);
                        f[0][n] = a.xs[j] + (a.xs[b] - a.xs[j]) * t;
                        f[1][n] = a.ys[j] + (a.ys[b] - a.ys[j]) * t;
                        f[2][n] = (float) Math.atan2(a.ys[b] - a.ys[c], a.xs[b] - a.xs[c]);
                        f[3][n] = a.u[j] + (a.u[b] - a.u[j]) * t;
                        f[4][n] = (1 - punch + punch * (0.4f + hard)) * (pass == 0 && i == 0 ? 1 : Math.max(0.05f, much[drum] > 0 ? much[drum] : 1));
                        f[5][n] = Math.max(1, Math.round(strong * 12)) / 12f;   // (so many strengths: each is a shape of its own)
                        w[0][n] = a.ink[t < 0.5f ? j : b];
                        w[1][n] = drum;
                        id[n++] = AlcGraphParts.mix(AlcGraphParts.mix(a.id + salt, pass), pass == 0 ? i : h.turn);
                    }
                }
            }
            if (n >= most) {
                trimmed = most;
            }
            points = some(-1, n, f, w, id, fade > 0);
            for (int d = 0; d < 3; d++) {
                each[d] = some(d, n, f, w, id, fade > 0);
            }
            cost = n / 4 + 1;
        }

        /** the drum that hit as the pen got to a point of the line (-1: none) */
        private int struck(Path a, int i, float[] much) {
            int k = a.ink[i], was = i == 0 ? k : a.ink[i - 1];
            for (int d = 0; d < 3; d++) {
                float[] h = run.ink.drawn.get(HITS[d]);
                if (h != null && much[d] > 0 && k > was && k < h.length && k < run.ink.n && h[k] != h[was]) {
                    return d;
                }
            }
            return -1;
        }

        private static Points some(int drum, int n, float[][] f, int[][] w, long[] id, boolean fades) {
            int m = 0;
            for (int i = 0; i < n; i++) {
                m += drum < 0 || w[1][i] == drum ? 1 : 0;
            }
            float[][] to = new float[6][m];
            int[] ink = new int[m];
            long[] ids = new long[m];
            for (int i = 0, k = 0; i < n; i++) {
                if (drum < 0 || w[1][i] == drum) {
                    for (int q = 0; q < 6; q++) {
                        to[q][k] = f[q][i];
                    }
                    ink[k] = w[0][i];
                    ids[k++] = id[i];
                }
            }
            Points p = new Points(m, to[0], to[1], to[2], to[3], to[4], ink, ids);
            p.alpha = fades ? to[5] : null;
            return p;
        }
    }

    /** the shapes of each file as they are drawn, and the list they were made from */
    private static final Map<String, Object[]> READY = new HashMap<String, Object[]>();

    /**
     * The shapes of a file, for marks up to so many pixels big: without what is too small to see at that size, as a drawing can have thousands
     * of points. Filled ones are all wound one way, holes the other, or two that overlap would cut each other out
     */
    @SuppressWarnings("unchecked")
    static synchronized List<GeneralPath> shapes(String file, boolean line, float size) {
        List<GeneralPath> l = AlcStamps.get("all".equals(file) ? "" : file);
        int big = 32;
        while (big < size && big < 4096) {
            big *= 2;
        }
        String key = (line ? "line " : "fill ") + big + " " + file;
        Object[] had = READY.get(key);
        if (had != null && had[0] == l) {
            return (List<GeneralPath>) had[1];
        }
        List<GeneralPath> r = new ArrayList<GeneralPath>();
        for (GeneralPath p : l) {
            GeneralPath s = plainer(p, 0.7f / big);
            r.add(line ? s : new GeneralPath(new Area(s)));
        }
        r = Collections.unmodifiableList(r);
        READY.put(key, new Object[]{l, r});
        return r;
    }

    /** in straight lines, without points nearer together than d */
    private static GeneralPath plainer(GeneralPath p, float d) {
        GeneralPath out = new GeneralPath(p.getWindingRule());
        float[] c = new float[6];
        float lx = 0, ly = 0, sx = 0, sy = 0;
        boolean open = false;   // is a last point left out?
        for (PathIterator it = p.getPathIterator(null, d / 2); !it.isDone(); it.next()) {
            int t = it.currentSegment(c);
            if (t != PathIterator.SEG_LINETO && open && t == PathIterator.SEG_MOVETO) {
                out.lineTo(sx, sy);
            }
            if (t == PathIterator.SEG_MOVETO) {
                out.moveTo(c[0], c[1]);
                lx = c[0];
                ly = c[1];
                open = false;
            } else if (t == PathIterator.SEG_CLOSE) {
                out.closePath();
                open = false;
            } else if (Math.abs(c[0] - lx) + Math.abs(c[1] - ly) >= d) {
                out.lineTo(c[0], c[1]);
                lx = c[0];
                ly = c[1];
                open = false;
            } else {
                open = true;
                sx = c[0];
                sy = c[1];
            }
        }
        if (open) {
            out.lineTo(sx, sy);
        }
        return out;
    }

    /** A shape from the shapes folder on every point */
    static final class Shapes extends AlcGraphNodes.Op {

        private String file = "all";

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            file = g.choice(n, "file");
        }

        @Override
        void make() {
            final Points q = pointsIn();
            final AlcGraphNodes.Val size = set("size"), turn = set("turn"), spin = set("spin");
            int as = set("as").index(run.mid);
            final boolean line = as == 2 || as == 0 && !run.ink.filled;
            final float width = line ? Math.max(0.1f, run.ink.weight * set("weight").at(run.mid) / 100) : Float.NaN;
            float big = 0;
            At p = new At();
            for (int i = 0; i < q.n; i++) {
                q.at(i, p);
                big = Math.max(big, size.at(p) * q.thin(i));
            }
            final List<GeneralPath> units = shapes(file, line, big);
            if (units.isEmpty()) {
                marks = null;
                return;
            }
            final boolean follow = set("angle").index(run.mid) == 0, chance = set("pick").index(run.mid) == 0;
            final int[] points = new int[units.size()];
            marks = new OnPoints(q) {

                @Override
                float width() {
                    return width;
                }

                private final At p = new At();
                private final AffineTransform to = new AffineTransform();

                @Override
                int count() {
                    return q.n;
                }

                @Override
                void at(int i, At into) {
                    q.at(i, into);
                }

                @Override
                int draw(int i, GeneralPath out) {
                    q.at(i, p);
                    int k = chance ? Math.min(points.length - 1, (int) (AlcGraphParts.chance(seed(1), p.id) * points.length)) : i % points.length;
                    GeneralPath g = units.get(k);
                    if (points[k] == 0) {
                        for (PathIterator it = g.getPathIterator(null); !it.isDone(); it.next()) {
                            points[k]++;
                        }
                    }
                    double s = size.at(p) * q.thin(i);
                    to.setToTranslation(p.x, p.y);
                    to.rotate((follow ? p.angle : 0) + Math.toRadians(turn.at(p) + (AlcGraphParts.chance(seed(2), p.id) * 2 - 1) * spin.at(p)));
                    to.scale(s, s);
                    if (q.clip == null) {
                        out.append(g.getPathIterator(to), false);
                        return points[k];
                    }
                    GeneralPath one = new GeneralPath();
                    one.append(g.getPathIterator(to), false);
                    return q.cut(one, out, points[k]);
                }
            };
        }
    }
}
