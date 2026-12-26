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
import org.alchemy.core.AlcGraphParts.At;
import org.alchemy.core.AlcGraphParts.Marks;
import org.alchemy.core.AlcGraphParts.Path;
import org.alchemy.core.AlcGraphParts.Points;

/** Kinseam: the Happy Accidents nodes: marks and lines that make something new of how you drew */
final class AlcGraphPlay {

    private AlcGraphPlay() {
    }

    /** which way a ray points where its line heads a, radians. Mirrored: over the diagonal, x for y */
    static float way(String way, float a) {
        return "along".equals(way) ? a : "mirrored".equals(way) ? (float) Math.PI / 2 - a : a + (float) Math.PI / 2;
    }

    /** Places along lines, spacing px apart. More than max would fit: they open up evenly, so the end isn't left bare */
    static Points steps(AlcGraphNodes.Op op, Path[] from, AlcGraphNodes.Val spacing, int max) {
        float open = 1;
        for (int go = 0;; go++) {
            AlcGraphNodes.Gather g = new AlcGraphNodes.Gather();
            long all = 0;
            for (Path a : from) {
                all += walk(op, a, spacing, open, max, g);
            }
            if (all <= max || go == 4) {
                Points p = g.done();
                p.rows = true;
                return p;
            }
            op.trimmed = max;
            open *= Math.max(1.001f, (float) all / max);
        }
    }

    /** one line's places; how many there are, kept or not */
    private static int walk(AlcGraphNodes.Op op, Path a, AlcGraphNodes.Val spacing, float open, int max, AlcGraphNodes.Gather g) {
        if (a.n < 1) {
            return 0;
        }
        At p = new At();
        int i = 0, k = 0;
        for (float s = 0; s <= a.len + 0.001f; k++) {
            float f = a.len > 0 ? Math.min(1, s / a.len) : 0;
            while (i < a.n - 2 && a.u[i + 1] <= f) {
                i++;
            }
            int j = Math.min(i + 1, a.n - 1);
            float d = a.u[j] - a.u[i], t = a.len > 0 && d > 0 ? Math.max(0, Math.min(1, (f - a.u[i]) / d)) : 0;
            p.x = a.xs[i] + (a.xs[j] - a.xs[i]) * t;
            p.y = a.ys[i] + (a.ys[j] - a.ys[i]) * t;
            p.angle = (float) Math.atan2(a.ys[j] - a.ys[i], a.xs[j] - a.xs[i]);
            p.u = a.len > 0 ? f : 0.5f;
            p.ink = a.ink[t < 0.5f ? i : j];
            p.k = p.m = k;
            p.id = AlcGraphParts.mix(a.id + op.salt, k);
            if (g.n < max) {
                g.add(p, a.thin == null ? 1 : a.thin[i] + (a.thin[j] - a.thin[i]) * t);
            }
            s += Math.max(0.5f, spacing.at(p)) * open;
        }
        return k;
    }

    // ---------------------------------------------------------------- rays

    /** A straight stroke at every step of a line */
    static final class Rays extends AlcGraphNodes.Op {

        @Override
        void make() {
            Points at = steps(this, flowed(), set("spacing"), (int) (AlcGraphRun.MAX_MARKS * run.longest));
            float[] dx = new float[at.n], dy = new float[at.n], half = new float[at.n];
            At p = new At();
            for (int i = 0; i < at.n; i++) {
                at.at(i, p);
                float a = way(set("way").choice(p), p.angle), l = set("length").at(p) / 2 * at.thin(i);
                dx[i] = (float) Math.cos(a) * l;
                dy[i] = (float) Math.sin(a) * l;
                half[i] = set("width").at(p) / 2;
            }
            marks = new Bars(at, dx, dy, half);
        }

        @Override
        float half() {
            return Math.max(super.half(), follow() ? set("length").at(run.mid) / 2 : 0);
        }

        private boolean follow() {
            return set("follow").at(run.mid) > 0;
        }
    }

    /** Thin straight bars, each round its own place */
    static final class Bars extends Marks {

        private final Points at;
        /** half of each one's length, as a step, and half its width */
        private final float[] dx, dy, half;

        Bars(Points at, float[] dx, float[] dy, float[] half) {
            this.at = at;
            this.dx = dx;
            this.dy = dy;
            this.half = half;
        }

        @Override
        int count() {
            return at.n;
        }

        @Override
        void at(int i, At p) {
            at.at(i, p);
        }

        @Override
        int draw(int i, GeneralPath out) {
            float l = (float) Math.hypot(dx[i], dy[i]);
            if (l < 0.05f || half[i] <= 0) {
                return 0;   // nothing to see
            }
            float x = at.xs[i], y = at.ys[i], a = -dy[i] / l * half[i], b = dx[i] / l * half[i];
            out.moveTo(x - dx[i] + a, y - dy[i] + b);
            out.lineTo(x + dx[i] + a, y + dy[i] + b);
            out.lineTo(x + dx[i] - a, y + dy[i] - b);
            out.lineTo(x - dx[i] - a, y - dy[i] - b);
            out.closePath();
            return 5;
        }
    }
}
