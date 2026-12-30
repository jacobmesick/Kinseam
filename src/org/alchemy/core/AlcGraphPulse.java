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
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import org.alchemy.core.AlcGraphParts.At;
import org.alchemy.core.AlcGraphParts.Marks;
import org.alchemy.core.AlcGraphParts.Path;
import org.alchemy.core.AlcGraphParts.Points;

/** Kinseam: the Pulse Shapes brush as nodes: points that march along a path to the music, and small shapes to put on them */
final class AlcGraphPulse {

    private AlcGraphPulse() {
    }

    /** Points spread evenly along each path, all moving on together. What runs off the end comes in at the start */
    static final class March extends AlcGraphLife.Living {

        private long beats = Long.MIN_VALUE;
        /** how far they have come, px */
        private double gone;

        @Override
        boolean lives() {
            return on("speed") && on("flow", "beat") || on("beat");
        }

        @Override
        boolean step(float dt) {
            long b = run.music.hits("Beat random");
            int n = beats == Long.MIN_VALUE ? 0 : (int) Math.max(0, Math.min(4, b - beats));
            beats = b;
            float speed = now("speed");
            double move = dt * speed * 4 * level * share("flow") + n * now("spacing") * (0.5f + speed / 100) * share("beat");
            gone += move * run.ink.scale;
            return move > 0;
        }

        @Override
        void make() {
            Path[] in = flowed();
            int max = (int) (AlcGraphRun.MAX_MARKS * run.longest), n = 0;
            float every = Math.max(1, now("spacing"));
            for (Path a : in) {
                n += count(a, every);
            }
            if (n > max) {
                trimmed = max;
                n = max;
            }
            float[] x = new float[n], y = new float[n], angle = new float[n], u = new float[n], thin = new float[n];
            int[] ink = new int[n];
            long[] id = new long[n];
            int k = 0;
            for (Path a : in) {
                int many = Math.min(count(a, every), n - k);
                if (many < 1) {
                    continue;
                }
                float gap = a.len / count(a, every);
                double off = a.len > 0 ? gone % a.len : 0;
                for (int i = 0, at = locate(a, off); i < many; i++, k++) {
                    double s = i * gap + off;
                    if (s >= a.len) {
                        s -= a.len;
                        at = s < gap ? 0 : at;
                    }
                    float f = a.len > 0 ? (float) (s / a.len) : 0;
                    while (at < a.n - 2 && a.u[at + 1] <= f) {
                        at++;
                    }
                    int j = Math.min(at + 1, a.n - 1);
                    float d = a.u[j] - a.u[at], t = d > 0 ? Math.max(0, Math.min(1, (f - a.u[at]) / d)) : 0;
                    x[k] = a.xs[at] + (a.xs[j] - a.xs[at]) * t;
                    y[k] = a.ys[at] + (a.ys[j] - a.ys[at]) * t;
                    angle[k] = (float) Math.atan2(a.ys[j] - a.ys[at], a.xs[j] - a.xs[at]);
                    u[k] = f;
                    thin[k] = a.thin == null ? 1 : a.thin[at] + (a.thin[j] - a.thin[at]) * t;
                    ink[k] = a.ink[t < 0.5f ? at : j];
                    id[k] = AlcGraphParts.mix(a.id + salt, i);   // (each keeps its own chance as it goes)
                }
            }
            points = new Points(n, x, y, angle, u, thin, ink, id);
            points.rows = true;
            cost = n / 8 + 1;
        }

        private static int count(Path a, float every) {
            return a.n < 1 ? 0 : Math.max(1, (int) (a.len / every));
        }

        private static int locate(Path a, double s) {
            int i = 0;
            while (i < a.n - 2 && a.u[i + 1] * a.len <= s) {
                i++;
            }
            return i;
        }
    }

    static final String[] SHAPES = {"dot", "dash", "triangle", "square", "rectangle", "rhombus", "pentagon",
        "hexagon", "octagon", "star 2", "star 3", "star 4", "star 5", "star 6", "vesica", "heart", "cross", "mixed"};
    private static final int MIXED = SHAPES.length - 1;

    /** One of seventeen small shapes on every point, filled or outlined as the toolbar says, turning with the music */
    static final class Small extends AlcGraphLife.Living {

        private double turned;

        @Override
        boolean lives() {
            return on("spin");
        }

        @Override
        boolean step(float dt) {
            float s = share("spin");
            turned += dt * s * (0.6 + 6 * level);
            return s > 0;
        }

        @Override
        void make() {
            final Points q = pointsIn();
            final AlcGraphNodes.Val shape = set("shape"), size = set("size"), turn = set("turn");
            final boolean follow = set("angle").index(run.mid) == 0, spins = share("spin") > 0;
            int as = set("as").index(run.mid);
            final boolean line = as == 2 || as == 0 && !run.ink.filled;
            final float width = line ? Math.max(0.1f, run.ink.weight * set("weight").at(run.mid) / 100) : Float.NaN;
            final double by = turned;
            cost = q.n / 8 + 1;
            marks = new AlcGraphStamp.OnPoints(q) {

                private final At p = new At();
                private final AffineTransform to = new AffineTransform();

                @Override
                int count() {
                    return q.n;
                }

                @Override
                float width() {
                    return width;
                }

                @Override
                void at(int i, At into) {
                    q.at(i, into);
                }

                @Override
                int draw(int i, GeneralPath out) {
                    q.at(i, p);
                    int k = shape.index(p);
                    k = k == MIXED ? Math.min(MIXED - 1, (int) (AlcGraphParts.chance(seed(1), p.id) * MIXED)) : k;
                    double d = size.at(p) * q.thin(i);
                    to.setToTranslation(p.x, p.y);
                    to.rotate((follow ? p.angle : -Math.PI / 2) + Math.toRadians(turn.at(p)) + (spins ? by + AlcGraphParts.chance(seed(2), p.id) * 6.283 : 0));
                    to.scale(d, d);
                    GeneralPath g = UNITS[k];
                    if (q.clip == null) {
                        out.append(g.getPathIterator(to), false);
                        return SEGMENTS[k];
                    }
                    GeneralPath one = new GeneralPath();
                    one.append(g.getPathIterator(to), false);
                    return q.cut(one, out, SEGMENTS[k]);
                }
            };
        }
    }

    private static final GeneralPath[] UNITS = new GeneralPath[MIXED];
    private static final int[] SEGMENTS = new int[MIXED];

    static {
        for (int i = 0; i < MIXED; i++) {
            UNITS[i] = unit(SHAPES[i]);
            for (java.awt.geom.PathIterator it = UNITS[i].getPathIterator(null); !it.isDone(); it.next()) {
                SEGMENTS[i]++;
            }
        }
    }

    /** Each shape about 1 across, centred on 0,0, pointing right (+x) */
    private static GeneralPath unit(String name) {
        GeneralPath p = new GeneralPath(GeneralPath.WIND_NON_ZERO);
        if (name.equals("dash")) {
            p.append(new RoundRectangle2D.Float(-1.1f, -0.3f, 2.2f, 0.6f, 0.6f, 0.6f), false);
        } else if (name.equals("triangle")) {
            polygon(p, 3, 0.62f, 0);
        } else if (name.equals("square")) {
            p.append(new Rectangle2D.Float(-0.45f, -0.45f, 0.9f, 0.9f), false);
        } else if (name.equals("rectangle")) {
            p.append(new Rectangle2D.Float(-0.65f, -0.38f, 1.3f, 0.76f), false);
        } else if (name.equals("rhombus")) {
            corners(p, 0.7f, 0, 0, 0.42f, -0.7f, 0, 0, -0.42f);
        } else if (name.equals("pentagon")) {
            polygon(p, 5, 0.55f, 0);
        } else if (name.equals("hexagon")) {
            polygon(p, 6, 0.55f, 0);
        } else if (name.equals("octagon")) {
            polygon(p, 8, 0.55f, (float) (Math.PI / 8));
        } else if (name.startsWith("star")) {
            int n = Integer.parseInt(name.substring(5));
            // fewer points need a thinner waist to still read as a star
            float inner = n == 2 ? 0.12f : n == 3 ? 0.2f : n == 4 ? 0.22f : 0.26f, outer = n == 2 ? 0.75f : 0.62f;
            float[] c = new float[n * 4];
            for (int k = 0; k < n * 2; k++) {
                double a = Math.PI * k / n;
                float r = k % 2 == 0 ? outer : inner;
                c[k * 2] = (float) (Math.cos(a) * r);
                c[k * 2 + 1] = (float) (Math.sin(a) * r);
            }
            corners(p, c);
        } else if (name.equals("vesica")) {
            // the lens where two equal circles overlap, its points along the stroke
            float a = 0.7f, b = 0.4f, r = (a * a + b * b) / (2 * b), cy = b - r;
            double half = Math.asin(a / r);
            float[] c = new float[68];
            for (int k = 0; k <= 16; k++) {
                double t = -half + 2 * half * k / 16;
                c[k * 2] = (float) (r * Math.sin(t));
                c[k * 2 + 1] = (float) (cy + r * Math.cos(t));
                c[34 + k * 2] = -c[k * 2];
                c[35 + k * 2] = -c[k * 2 + 1];
            }
            corners(p, c);
        } else if (name.equals("heart")) {
            float[] c = new float[80];
            for (int k = 0; k < 40; k++) {   // the tip points right, along the stroke
                double t = 2 * Math.PI * k / 40;
                c[k * 2] = (float) -(13 * Math.cos(t) - 5 * Math.cos(2 * t) - 2 * Math.cos(3 * t) - Math.cos(4 * t)) / 32f;
                c[k * 2 + 1] = (float) (16 * Math.pow(Math.sin(t), 3)) / 32f;
            }
            corners(p, c);
        } else if (name.equals("cross")) {
            float w = 0.17f, l = 0.5f;
            corners(p, -w, -l, w, -l, w, -w, l, -w, l, w, w, w, w, l, -w, l, -w, w, -l, w, -l, -w, -w, -w);
        } else {
            p.append(new Ellipse2D.Float(-0.5f, -0.5f, 1, 1), false);
        }
        return p;
    }

    private static void corners(GeneralPath p, float... c) {
        p.moveTo(c[0], c[1]);
        for (int i = 2; i < c.length; i += 2) {
            p.lineTo(c[i], c[i + 1]);
        }
        p.closePath();
    }

    /** A regular polygon with a corner pointing right (turned by rot) */
    private static void polygon(GeneralPath p, int n, float r, float rot) {
        float[] c = new float[n * 2];
        for (int k = 0; k < n; k++) {
            double a = rot + 2 * Math.PI * k / n;
            c[k * 2] = (float) (Math.cos(a) * r);
            c[k * 2 + 1] = (float) (Math.sin(a) * r);
        }
        corners(p, c);
    }
}
