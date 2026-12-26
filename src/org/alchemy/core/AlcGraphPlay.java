/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;
import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.awt.geom.PathIterator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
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

    // ---------------------------------------------------------------- feedback

    /** Shapes as they were at one moment, one after another: later changes to their settings can't reach them */
    private static final class Frozen {

        private byte[] kinds = new byte[64];
        private float[] xy = new float[256];
        private int k, c;
        /** where each shape starts in them */
        private int[] kindAt, xyAt;
        At[] at;
        float[] alpha;
        int n;

        /** its marks, each a shape */
        static Frozen marks(Marks m, List<AlcCopies.Set> copies) {
            Frozen f = new Frozen();
            f.room(m.count());
            for (int i = 0; i < f.n; i++) {
                GeneralPath g = new GeneralPath(GeneralPath.WIND_NON_ZERO);
                m.draw(i, g);
                At p = f.at[i] = new At();
                p.slot = -1;
                p.m = p.k = i;
                m.at(i, p);
                f.alpha[i] = m.alpha(i);
                f.add(i, g, copies);
            }
            return f;
        }

        /** marks in colours of their own: a shape for each part of each set */
        static Frozen parts(Marks m, List<AlcCopies.Set> copies) {
            Frozen f = new Frozen();
            int parts = m.parts(), sets = m.sets();
            f.room(parts * sets);
            for (int s = 0; s < sets; s++) {
                for (int j = 0; j < parts; j++) {
                    GeneralPath g = new GeneralPath(GeneralPath.WIND_NON_ZERO);
                    for (int i = 0; i < m.count(); i++) {
                        if (m.set(i) == s) {
                            m.drawPart(i, j, g);
                        }
                    }
                    f.alpha[s * parts + j] = m.setAlpha(s);
                    f.add(s * parts + j, g, copies);
                }
            }
            return f;
        }

        private void room(int n) {
            this.n = n;
            kindAt = new int[n + 1];
            xyAt = new int[n + 1];
            at = new At[n];
            alpha = new float[n];
        }

        private void add(int i, GeneralPath g, List<AlcCopies.Set> copies) {
            for (AlcCopies.Set s : copies) {
                g = AlcCopies.apply(g, s);
            }
            float[] q = new float[6];
            for (PathIterator it = g.getPathIterator(null); !it.isDone(); it.next()) {
                int t = it.currentSegment(q), many = numbers(t);
                if (k == kinds.length) {
                    kinds = Arrays.copyOf(kinds, k * 2);
                }
                if (c + many > xy.length) {
                    xy = Arrays.copyOf(xy, xy.length * 2);
                }
                kinds[k++] = (byte) t;
                System.arraycopy(q, 0, xy, c, many);
                c += many;
            }
            kindAt[i + 1] = k;
            xyAt[i + 1] = c;
        }

        private static int numbers(int kind) {
            return kind == PathIterator.SEG_CLOSE ? 0 : kind == PathIterator.SEG_CUBICTO ? 6 : kind == PathIterator.SEG_QUADTO ? 4 : 2;
        }

        int points() {
            return k;
        }

        boolean empty(int i) {
            return kindAt[i] == kindAt[i + 1];
        }

        /** add shape i to a shape, moved */
        int draw(int i, AffineTransform t, GeneralPath out) {
            float[] q = new float[6];
            for (int j = kindAt[i], x = xyAt[i]; j < kindAt[i + 1]; j++) {
                int many = numbers(kinds[j]);
                t.transform(xy, x, q, 0, many / 2);
                x += many;
                switch (kinds[j]) {
                    case PathIterator.SEG_MOVETO:
                        out.moveTo(q[0], q[1]);
                        break;
                    case PathIterator.SEG_LINETO:
                        out.lineTo(q[0], q[1]);
                        break;
                    case PathIterator.SEG_QUADTO:
                        out.quadTo(q[0], q[1], q[2], q[3]);
                        break;
                    case PathIterator.SEG_CUBICTO:
                        out.curveTo(q[0], q[1], q[2], q[3], q[4], q[5]);
                        break;
                    default:
                        out.closePath();
                }
            }
            return kindAt[i + 1] - kindAt[i];
        }
    }

    /** What came in, from one moment on */
    private static final class Moment {

        double from;
        Marks marks;
        List<AlcCopies.Set> copies;
        Frozen whole, cut;
    }

    /** What was drawn a moment ago, again and again: a loop inside one node, made of shapes */
    static final class Feedback extends AlcGraphNodes.Op {

        /** how many moments are kept for each step between echoes, and how many points in all of them */
        private static final int MOMENTS = 12, KEPT = 240000;
        /** the steps on the beat, in beats */
        private static final double[] BEATS = {1 / 16.0, 1 / 8.0, 1 / 4.0, 1 / 2.0, 1, 2, 4};
        /** the last one is now */
        private final List<Moment> moments = new ArrayList<Moment>();
        /** the moment each echo showed last (the first: now) */
        private Moment[] shown = new Moment[0];

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            live = true;
        }

        /** how much later each echo is, ms */
        double every() {
            double ms = set("every").at(run.mid) * 1000, bpm = run.music.tempo();
            if (set("step").index(run.mid) == 0 || !(bpm > 0)) {
                return ms;
            }
            double best = ms, off = Double.MAX_VALUE;
            for (double b : BEATS) {
                double d = Math.abs(Math.log(b * 60000 / bpm / ms));
                if (d < off) {
                    off = d;
                    best = b * 60000 / bpm;
                }
            }
            return best;
        }

        @Override
        void advance() {
            super.advance();
            if (moments.size() < 2 && !young) {
                return;   // every echo shows the same
            }
            double every = every();
            for (int k = 1; k < shown.length; k++) {
                if (shown[k] != then(run.now - k * every)) {   // an echo has something else to show
                    own = stamp = run.change();
                    run.grew = true;
                    return;
                }
            }
            if (young && then(run.now - shown.length * every) != null) {   // one more has something to show
                own = stamp = run.change();
                run.grew = true;
            }
            forget(every);
        }

        /** some echoes have nothing to show yet */
        private boolean young;

        /** what there was at a time (null: nothing yet) */
        private Moment then(double t) {
            for (int i = moments.size() - 1; i >= 0; i--) {
                if (moments.get(i).from <= t) {
                    return moments.get(i);
                }
            }
            return null;
        }

        /** let go of what no echo will show again */
        private void forget(double every) {
            double last = run.now - every * (set("echoes").s.max + 1);
            while (moments.size() > 1 && moments.get(1).from <= last) {
                moments.remove(0);
            }
        }

        @Override
        void make() {
            AlcGraphNodes.Plug a = in.get("a");
            marks = null;
            if (a == null || a.op.marks == null) {
                moments.clear();
                shown = new Moment[0];
                return;
            }
            double every = every();
            Moment now = remember(a, every);
            At mid = run.mid;
            int most = Math.round(set("echoes").at(mid)), each = Math.max(1, now.whole.points());
            float zoom = 1 + set("zoom").at(mid) / 100, keep = 1 - set("fade").at(mid) / 100;
            int fit = now.marks.parts() > 0 ? Math.max(1, AlcGraphRun.SLOTS / layers(now.whole)) : Integer.MAX_VALUE;
            double left = AlcGraphRun.MAX_POINTS * (double) run.longest - each;
            List<Moment> l = new ArrayList<Moment>();
            l.add(now);
            young = false;
            for (int k = 1; k <= most; k++) {
                double z = Math.pow(zoom, k);
                if (z < 0.02 || z > 30 || Math.pow(keep, k) < 0.012) {
                    break;   // nothing left to see
                }
                Moment m = then(run.now - k * every);
                if (m == null) {
                    young = true;
                    break;
                }
                left -= m.whole.points();
                if (left < 0 || l.size() >= fit) {
                    trimmed = l.size();
                    break;
                }
                l.add(m);
            }
            shown = l.toArray(new Moment[0]);
            marks = new Echoes(this, shown, moves(zoom), keep, set("hue").at(mid) / 360, 0);
        }

        /** the shapes one echo of a drawing takes */
        private static int layers(Frozen f) {
            int c = 0;
            for (int i = 0; i < f.n; i++) {
                c += f.empty(i) ? 0 : 1;
            }
            return Math.max(1, c);
        }

        /** keep what comes in now */
        private Moment remember(AlcGraphNodes.Plug a, double every) {
            Moment last = moments.isEmpty() ? null : moments.get(moments.size() - 1);
            if (last != null && stampIn == a.op.stamp) {
                return last;
            }
            stampIn = a.op.stamp;
            Moment m = new Moment();
            m.marks = a.op.marks;
            m.copies = new ArrayList<AlcCopies.Set>();
            for (AlcGraphNodes.Plug p = a; p != null && p.op instanceof AlcGraphLife.Repeat; p = p.op.in.get("a")) {
                AlcCopies.Set c = ((AlcGraphLife.Repeat) p.op).copies();
                if (c != null) {
                    m.copies.add(0, c);
                }
            }
            m.whole = m.marks.parts() > 0 ? Frozen.parts(m.marks, m.copies) : Frozen.marks(m.marks, m.copies);
            // a stroke that is finished already (a picture, a brush just changed) has been there for ever
            m.from = last == null && !run.ink.down ? Double.NEGATIVE_INFINITY : run.now;
            double span = every * Math.max(1, set("echoes").at(run.mid));
            double gap = Math.max(every / MOMENTS, span * Math.max(1, m.whole.points()) / (KEPT * (double) run.longest));
            if (last != null && run.now - last.from < Math.min(gap, every)) {
                m.from = last.from;   // too soon after the last: in its place
                moments.set(moments.size() - 1, m);
            } else {
                moments.add(m);
            }
            return m;
        }

        private long stampIn = -1;

        /** where each echo goes */
        private AffineTransform[] moves(float zoom) {
            At p = run.mid;
            double x = run.ink.cx, y = run.ink.cy;
            if (set("middle").index(p) == 1) {
                float x0 = Float.MAX_VALUE, y0 = x0, x1 = -x0, y1 = -x0;
                for (int i = 0; i < run.ink.n; i++) {
                    x0 = Math.min(x0, run.ink.xs[i]);
                    x1 = Math.max(x1, run.ink.xs[i]);
                    y0 = Math.min(y0, run.ink.ys[i]);
                    y1 = Math.max(y1, run.ink.ys[i]);
                }
                x = (x0 + x1) / 2.0;
                y = (y0 + y1) / 2.0;
            }
            AffineTransform step = AffineTransform.getTranslateInstance(x + set("driftx").at(p), y + set("drifty").at(p));
            step.rotate(Math.toRadians(set("turn").at(p)));
            step.scale(zoom, zoom);
            step.translate(-x, -y);
            AffineTransform[] t = new AffineTransform[shown.length];
            t[0] = new AffineTransform();
            for (int k = 1; k < t.length; k++) {
                t[k] = new AffineTransform(t[k - 1]);
                t[k].preConcatenate(step);
            }
            return t;
        }
    }

    /** The marks and their echoes, the oldest first so the newest is on top */
    static final class Echoes extends Marks {

        private final Feedback op;
        private final Moment[] shown;
        private final AffineTransform[] to;
        private final float keep, hue;
        /** strengths it may use (0: any): a layer has only so many shapes */
        private final int levels;
        private final Frozen[] of;
        private final int[] start;
        private final Marks now;

        Echoes(Feedback op, Moment[] shown, AffineTransform[] to, float keep, float hue, int steps) {
            this.op = op;
            this.shown = shown;
            this.to = to;
            this.keep = keep;
            this.hue = hue;
            now = shown[0].marks;
            levels = steps > 0 && steps * shown.length > AlcGraphRun.SLOTS ? Math.max(3, (AlcGraphRun.SLOTS - 4) / steps) : 0;
            of = new Frozen[shown.length];
            start = new int[shown.length + 1];
            for (int e = 0; e < of.length; e++) {
                Moment m = shown[of.length - 1 - e];
                of[e] = steps > 0 && m.cut != null ? m.cut : m.whole;
                start[e + 1] = start[e] + of[e].n;
            }
        }

        @Override
        int count() {
            return start[of.length];
        }

        /** which echo mark i is in, counted as they are drawn */
        private int in(int i) {
            int e = Arrays.binarySearch(start, i);
            e = e < 0 ? -e - 2 : e;
            while (start[e + 1] <= i) {
                e++;   // (one with no marks)
            }
            return e;
        }

        /** ...and how many steps ago that was */
        private int ago(int e) {
            return of.length - 1 - e;
        }

        private float strength(int ago) {
            double f = Math.pow(keep, ago);
            return (float) (levels > 0 && ago > 0 ? Math.max(1, Math.round(f * levels)) / (double) levels : f);
        }

        @Override
        void at(int i, At p) {
            int e = in(i);
            AlcGraphParts.copy(of[e].at[i - start[e]], p);
            AffineTransform t = to[ago(e)];
            float[] q = {p.x, p.y};
            t.transform(q, 0, q, 0, 1);
            p.x = q[0];
            p.y = q[1];
            p.angle += (float) Math.atan2(t.getShearY(), t.getScaleX());
        }

        @Override
        int row(int i) {
            int e = in(i);
            return i - start[e] + ago(e);
        }

        @Override
        Color tint(int i, Color c) {
            int ago = ago(in(i));
            if (hue == 0 || ago == 0) {
                return c;
            }
            float[] k = Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), null);
            return Color.getHSBColor(k[0] + hue * ago, k[1], k[2]);
        }

        @Override
        int draw(int i, GeneralPath out) {
            int e = in(i);
            return of[e].draw(i - start[e], to[ago(e)], out);
        }

        @Override
        Marks cut(int steps) {
            if (parts() > 0) {
                return this;
            }
            Moment m = shown[0];
            if (m.cut == null) {
                m.cut = Frozen.marks(now.cut(steps), m.copies);
            }
            return new Echoes(op, shown, to, keep, hue, steps);
        }

        @Override
        float width() {
            return now.width();
        }

        @Override
        float vary() {
            return now.vary();
        }

        @Override
        int shades() {
            return now.shades();
        }

        @Override
        boolean fades() {
            return true;
        }

        @Override
        float alpha(int i) {
            int e = in(i);
            return of[e].alpha[i - start[e]] * strength(ago(e));
        }

        @Override
        AlcGraphParts.Extra extra() {
            return now.extra();
        }

        // drawings in their own colours: every part of every set of an echo is one mark

        @Override
        int parts() {
            return now.parts();
        }

        @Override
        AlcDrawing.Part part(int j) {
            return now.part(j);
        }

        @Override
        int sets() {
            return of.length * now.sets();
        }

        @Override
        int set(int i) {
            int e = in(i);
            return e * now.sets() + (i - start[e]) / now.parts();
        }

        @Override
        float setAlpha(int set) {
            int e = set / now.sets();
            return strength(ago(e)) * of[e].alpha[set % now.sets() * now.parts()];
        }

        @Override
        int drawPart(int i, int j, GeneralPath out) {
            int e = in(i), k = i - start[e];
            return k % now.parts() == j ? of[e].draw(k, to[ago(e)], out) : 0;
        }
    }
}
