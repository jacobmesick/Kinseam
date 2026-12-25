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
import java.awt.geom.GeneralPath;
import java.awt.geom.PathIterator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.alchemy.core.AlcGraphParts.At;
import org.alchemy.core.AlcGraphParts.Marks;
import org.alchemy.core.AlcGraphParts.Path;
import org.alchemy.core.AlcGraphParts.Points;

/** Kinseam: what each node of a node brush does, by its type's id (AlcNodes) */
final class AlcGraphNodes {

    interface Maker {

        Op make();
    }

    static final Map<String, Maker> MAKERS = new HashMap<String, Maker>();

    private AlcGraphNodes() {
    }

    /** What a socket is connected to */
    static final class Plug {

        final Op op;
        /** which of its outputs */
        final String out;

        Plug(Op op, String out) {
            this.op = op;
            this.out = out;
        }
    }

    /** One node at work in one stroke. What it made stays until something it depends on changes */
    static class Op {

        AlcGraphRun run;
        String id;
        /** its own number, so two of the same node differ by chance */
        long salt;
        final Map<String, Plug> in = new LinkedHashMap<String, Plug>();
        final Map<String, Val> settings = new LinkedHashMap<String, Val>();
        private Plug[] plugs;
        private Val[] vals;
        /** does it move by itself after the pen lifts; does it hear live music, which Reaction scales? */
        boolean live, music;
        /** when it last changed by itself; the newest change that reaches it; the one it was last worked out for */
        long own, stamp, done = -1;
        // what it made
        Path[] paths = AlcGraphParts.NO_PATHS;
        Points points = AlcGraphParts.NO_POINTS;
        Marks marks;
        List<AlcGraphRun.Piece> pieces = new ArrayList<AlcGraphRun.Piece>();
        // how it went
        String failed;
        int cost, trimmed;
        long ns, drawn, times;

        void start(AlcGraphRun run, AlcGraph g, AlcGraph.Node n) {
            this.run = run;
            id = n.id;
            salt = n.id.hashCode() * 1000003L;
            plugs = in.values().toArray(new Plug[0]);
            vals = settings.values().toArray(new Val[0]);
            for (Plug p : plugs) {
                music |= p.op.music;
            }
            for (Val v : vals) {
                music |= v.op != null && v.op.music;
            }
            begin(g, n);
        }

        /** once, when the stroke starts */
        void begin(AlcGraph g, AlcGraph.Node n) {
        }

        /** a frame: has anything that reaches it changed? */
        void advance() {
            long s = own;
            for (Val v : vals) {
                v.advance();
                s = Math.max(s, v.stamp);
            }
            for (Plug p : plugs) {
                s = Math.max(s, p.op.stamp);
            }
            stamp = s;
        }

        /** work it out again, if something changed */
        final void refresh() {
            if (stamp <= done) {
                return;
            }
            done = stamp;
            long t0 = System.nanoTime();
            trimmed = 0;
            cost = 0;
            failed = null;
            try {
                make();
            } catch (RuntimeException ex) {
                fail(ex);
            }
            ns += System.nanoTime() - t0;
            times++;
        }

        final void fail(RuntimeException ex) {
            failed = "This node stopped working: " + (ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage());
            paths = AlcGraphParts.NO_PATHS;
            points = AlcGraphParts.NO_POINTS;
            marks = null;
            pieces = new ArrayList<AlcGraphRun.Piece>();
        }

        void make() {
        }

        final Val set(String key) {
            return settings.get(key);
        }

        final Path[] pathsIn() {
            Plug p = in.get("a");
            return p == null ? AlcGraphParts.NO_PATHS : p.op.paths;
        }

        final Points pointsIn() {
            Plug p = in.get("a");
            return p == null ? AlcGraphParts.NO_POINTS : p.op.points;
        }

        final Sig signalIn(String socket) {
            Plug p = in.get(socket);
            return p != null && p.op instanceof Sig ? (Sig) p.op : null;
        }

        /** a seed for chance in one line of this node */
        final long seed(long pathId) {
            return run.ink.seed * 31 + salt + pathId;
        }
    }

    /** A setting: its slider, and the signal or colour plugged into it */
    static final class Val {

        private final AlcGraphRun run;
        final AlcNodes.Setting s;
        final Op op;
        private final Sig sig;
        private final Col col;
        /** the slider (or where a list stands), and the swatch */
        float base;
        Color own;
        /** signals into colours are rounded to so many levels, so a layer has few pieces (0: not rounded) */
        private final int levels;
        /** the newest change that reaches it */
        long stamp;
        /** the same all over the stroke, and what it is now */
        final boolean uniform;
        private float held;
        private int index;
        private double away;

        Val(AlcGraphRun run, AlcGraph g, AlcGraph.Node n, AlcNodes.Type t, AlcNodes.Setting s, Op op) {
            this.run = run;
            this.s = s;
            this.op = op;
            sig = op instanceof Sig ? (Sig) op : null;
            col = op instanceof Col ? (Col) op : null;
            levels = "Colours".equals(t.group) || AlcNodes.LAYER.equals(t.id) ? Math.max(2, run.ink.steps) : 0;
            if (s.colour != null) {
                own = g.colour(n, s.key);
            } else if (s.choices != null) {
                index = Math.max(0, AlcRecipe.indexOf(s.choices, g.choice(n, s.key)));
            } else {
                base = g.num(n, s.key);
            }
            uniform = sig == null || sig.uniform || s.counts;
            held = sig == null ? of(1) : Float.NaN;
        }

        void advance() {
            if (op == null) {
                return;
            }
            long from = Math.max(op.stamp, op.music ? run.reactionStamp : 0);
            if (!s.counts) {
                if (from > stamp) {
                    stamp = from;
                    if (uniform && sig != null && s.choices == null) {
                        held = of(sig.at(run.mid));
                    }
                }
                return;
            }
            // a count steps on a kick, or once it has stayed a whole step away for a moment
            float v = of(sig.at(run.mid)), whole = s.clamp(Math.round(v));
            away = Math.abs(v - held) >= 1 ? away + run.dt : 0;
            if (whole != held && (Float.isNaN(held) || !sig.live() || run.kicked || away >= AlcGraphRun.SETTLE_MS)) {
                held = whole;
                away = 0;
                stamp = run.change();
            }
        }

        /** the setting's value for a signal */
        private float of(float f) {
            if (levels > 0 && sig != null) {
                f = Math.round(f * (levels - 1)) / (float) (levels - 1);
            }
            if (sig != null && sig.music) {
                f = 1 + (f - 1) * run.reaction / 100f;
            }
            float v = s.clamp(base * f);
            return s.length ? v * run.ink.scale : v;
        }

        float at(At p) {
            return uniform ? held : of(sig.at(p));
        }

        /** which of a list's choices */
        int index(At p) {
            if (sig == null) {
                return index;
            }
            float f = sig.at(p);
            return Math.max(0, Math.min(s.choices.length - 1, (int) (f * s.choices.length)));
        }

        String choice(At p) {
            return s.choices[index(p)];
        }

        Color colour(At p) {
            return col == null ? own : col.at(p);
        }

        /** is its colour the same all over the stroke? */
        boolean plain() {
            return col == null || col.plain;
        }

        /** a new slider place (a pin was moved) */
        void slide(float v) {
            base = v;
            held = of(sig == null ? 1 : sig.at(run.mid));
        }
    }

    // ---------------------------------------------------------------- signals

    abstract static class Sig extends Op implements AlcGraphParts.Signal {

        /** the same all over the stroke, and what it is now */
        boolean uniform;
        private float held = Float.NaN;

        /** its value at a place */
        abstract float calc(At p);

        /** the settings and sockets it needs are all the same over the stroke */
        final boolean plain() {
            boolean u = true;
            for (Val v : settings.values()) {
                u &= v.uniform;
            }
            for (Plug p : in.values()) {
                u &= !(p.op instanceof Sig) || ((Sig) p.op).uniform;
            }
            return u;
        }

        /** does anything that reaches it move by itself? */
        final boolean live() {
            boolean l = live;
            for (Plug p : in.values()) {
                l |= p.op instanceof Sig && ((Sig) p.op).live();
            }
            for (Val v : settings.values()) {
                l |= v.op instanceof Sig && ((Sig) v.op).live();
            }
            return l;
        }

        @Override
        void advance() {
            super.advance();
            if (uniform) {
                float v = calc(run.mid);
                if (!(Math.abs(v - held) <= AlcGraphRun.TOLERANCE)) {
                    held = v;
                    own = run.change();
                }
                stamp = own;   // only a value that moved is a change
            }
        }

        public final float at(At p) {
            return uniform ? held : calc(p);
        }
    }

    private static float unit(float v) {
        return v > 0 ? Math.min(1, v) : 0;
    }

    /** The pen, the music, the sections, time and chance */
    static final class Source extends Sig {

        private static final int PRESSURE = 0, SPEED = 1, TILT = 2, ALONG = 3, RANDOM = 4, NOISE = 5, AGE = 6, HIT = 7, MUSIC = 8;
        private String name;
        private int kind;
        private boolean drawnAt;
        private long count = Long.MIN_VALUE;

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            name = AlcNodes.source(n.type);
            int pen = AlcRecipe.indexOf(AlcLab.PEN, name);
            kind = pen >= 0 ? pen : "Random".equals(name) ? RANDOM : "Noise".equals(name) ? NOISE : "Age".equals(name) ? AGE : AlcLab.isHit(name) ? HIT : MUSIC;
            drawnAt = pen < 0 && "drawn".equals(g.choice(n, "when"));
            live = music = pen < 0 && !drawnAt;
            uniform = live && (kind == AGE || kind == MUSIC);
        }

        @Override
        void advance() {
            if (uniform) {
                super.advance();
                return;
            }
            if (live && kind == HIT) {
                long c = run.music.hits(name);
                if (c != count) {
                    count = c;
                    own = run.change();
                }
            } else if (live) {
                own = run.change();
            }
            stamp = Math.max(own, run.inkStamp);
        }

        @Override
        float calc(At p) {
            AlcGraphParts.Ink k = run.ink;
            int i = Math.max(0, Math.min(k.n - 1, p.ink));
            switch (kind) {
                case PRESSURE:
                    return unit(k.ps[i]);
                case SPEED:
                    return unit(k.sp[i]);
                case TILT:
                    return unit(k.tilt[i]);
                case ALONG:
                    return p.u;
                case RANDOM:
                    return live ? 0.5f + 0.5f * AlcLab.noise(seed(0) + p.id * 7919L, run.now / 400.0) : AlcGraphParts.chance(seed(0), p.id);
                case NOISE:
                    return 0.5f + 0.5f * AlcLab.noise(seed(0), p.u * 6 + (live ? run.now / 1500.0 : 0));
                case AGE:
                    return unit((live ? run.now - k.born : k.ts[i]) / 8000f);
                default:
                    float[] a = drawnAt ? k.drawn.get(name) : null;
                    float was = a == null || i >= a.length ? 0 : a[i];
                    return kind == HIT ? AlcGraphParts.chance(seed(0) + p.id * 7919L, drawnAt ? (long) was : count) : unit(drawnAt ? was : run.music.now(name));
            }
        }
    }

    static final class Curve extends Sig {

        private Sig a;
        private Val shape, lo, hi;

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            a = signalIn("a");
            shape = set("shape");
            lo = set("lo");
            hi = set("hi");
            uniform = plain();
        }

        @Override
        float calc(At p) {
            float f = AlcLab.shape(shape.choice(p), a == null ? 1 : a.at(p)), l = lo.at(p);
            return l + (hi.at(p) - l) * f;
        }
    }

    /** Pin to properties: lets its signal through, turned up or down by the slider in Properties */
    static final class Pin extends Sig {

        private Sig a;
        private Val v;
        private float saved;
        private boolean all;

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            a = signalIn("a");
            v = set("v");
            saved = g.num(n, "v");
            all = "all".equals(g.choice(n, "affects"));
            uniform = plain();
            v.slide(run.pins.value(id, saved));
        }

        @Override
        void advance() {
            if (all && run.pinned) {
                float to = v.s.clamp(run.pins.value(id, saved));
                if (to != v.base) {
                    v.slide(to);
                    own = run.change();
                }
            }
            super.advance();
        }

        @Override
        float calc(At p) {
            return v.at(p) * (a == null ? 1 : a.at(p));
        }
    }

    // ---------------------------------------------------------------- colours

    abstract static class Col extends Op implements AlcGraphParts.Colour {

        /** the same all over the stroke */
        boolean plain;
    }

    // ---------------------------------------------------------------- paths

    static final class Pen extends Op {

        @Override
        void advance() {
            stamp = run.inkStamp;
        }

        @Override
        void make() {
            AlcGraphParts.Ink k = run.ink;
            int[] from = new int[k.n];
            for (int i = 0; i < k.n; i++) {
                from[i] = i;
            }
            paths = new Path[]{new Path(k.n, Arrays.copyOf(k.xs, k.n), Arrays.copyOf(k.ys, k.n), null, from, 0)};
        }
    }

    /** A node that turns each line into another */
    abstract static class Bend extends Op {

        final At p = new At(), mid = new At();

        @Override
        void make() {
            Path[] from = pathsIn();
            Path[] to = new Path[from.length];
            for (int k = 0; k < from.length; k++) {
                from[k].middle(mid);
                to[k] = bend(from[k]);
            }
            paths = to;
        }

        abstract Path bend(Path a);

        /** a setting at every point of a line */
        final float[] along(Val v, Path a) {
            float[] f = new float[a.n];
            if (v.uniform) {
                Arrays.fill(f, v.at(mid));
                return f;
            }
            for (int i = 0; i < a.n; i++) {
                a.at(i, p);
                f[i] = v.at(p);
            }
            return f;
        }

        static Path moved(Path a, float[][] to) {
            return new Path(a.n, to[0], to[1], a.thin, a.ink, a.id);
        }
    }

    static final class Wave extends Bend {

        @Override
        Path bend(Path a) {
            return moved(a, AlcLab.modifyPath(a.xs, a.ys, a.n, 0, new float[a.n], along(set("wave"), a), set("wavelength").at(mid), seed(a.id)));
        }
    }

    static final class Grow extends Op {

        private final At mid = new At();

        @Override
        void make() {
            List<Path> out = new ArrayList<Path>();
            AlcGrow.Params q = new AlcGrow.Params();
            int total = 0;
            all:
            for (Path a : pathsIn()) {
                a.middle(mid);
                q.form = set("form").choice(mid);
                q.toward = set("toward").choice(mid);
                q.seeds = set("seeds").at(mid);
                q.length = set("length").at(mid);
                q.branches = Math.round(set("branches").at(mid));
                q.spread = set("spread").at(mid);
                q.wander = set("wander").at(mid);
                q.seed = seed(a.id);
                List<AlcGrow.Branch> plan = AlcGrow.plan(a.xs, a.ys, a.n, q);
                int[] from = new int[plan.size()];
                for (int k = 0; k < plan.size(); k++) {
                    AlcGrow.Branch b = plan.get(k);
                    // the point of the line it grows from: its root's
                    int i = b.parent >= 0 && !"cracks".equals(q.form) ? from[b.parent] : nearest(a, b.xs[0], b.ys[0]);
                    from[k] = i;
                    if (b.n < 2) {
                        continue;
                    }
                    if (out.size() >= AlcGraphRun.MAX_PATHS || total + b.n > AlcGraphRun.MAX_POINTS * run.longest) {
                        trimmed = out.size();
                        break all;
                    }
                    total += b.n;
                    float thick = (a.thin == null ? 1 : a.thin[i]) * 2 / q.width, gone = 0;
                    float[] thin = new float[b.n];
                    int[] ink = new int[b.n];
                    for (int j = 0; j < b.n; j++) {
                        gone += j == 0 ? 0 : (float) Math.hypot(b.xs[j] - b.xs[j - 1], b.ys[j] - b.ys[j - 1]);
                        thin[j] = AlcGrow.half(b, gone, q.fine) * thick;
                        ink[j] = a.ink[i];
                    }
                    out.add(new Path(b.n, b.xs, b.ys, thin, ink, AlcGraphParts.mix(a.id + salt, k)));
                }
            }
            paths = out.toArray(new Path[0]);
            // every branch ends in a tip
            int n = paths.length;
            float[] x = new float[n], y = new float[n], ang = new float[n], u = new float[n];
            int[] ink = new int[n];
            long[] ids = new long[n];
            for (int k = 0; k < n; k++) {
                Path b = paths[k];
                int e = b.n - 1;
                x[k] = b.xs[e];
                y[k] = b.ys[e];
                ang[k] = (float) Math.atan2(b.ys[e] - b.ys[e - 1], b.xs[e] - b.xs[e - 1]);
                ink[k] = b.ink[e];
                u[k] = run.ink.n < 2 ? 0.5f : ink[k] / (run.ink.n - 1f);
                ids[k] = AlcGraphParts.mix(b.id, -1);
            }
            points = new Points(n, x, y, ang, u, null, ink, ids);
        }

        private static int nearest(Path a, float x, float y) {
            int best = 0;
            float d = Float.MAX_VALUE;
            for (int i = 0; i < a.n && d > 0; i++) {
                float dx = a.xs[i] - x, dy = a.ys[i] - y, e = dx * dx + dy * dy;
                if (e < d) {
                    d = e;
                    best = i;
                }
            }
            return best;
        }
    }

    // ---------------------------------------------------------------- points

    /** Gathers points, up to the limit */
    static final class Gather {

        float[] x = new float[64], y = new float[64], angle = new float[64], u = new float[64], thin = new float[64];
        int[] ink = new int[64];
        long[] id = new long[64];
        int n;

        void add(At p, float th) {
            if (n == x.length) {
                int m = n * 2;
                x = Arrays.copyOf(x, m);
                y = Arrays.copyOf(y, m);
                angle = Arrays.copyOf(angle, m);
                u = Arrays.copyOf(u, m);
                thin = Arrays.copyOf(thin, m);
                ink = Arrays.copyOf(ink, m);
                id = Arrays.copyOf(id, m);
            }
            x[n] = p.x;
            y[n] = p.y;
            angle[n] = p.angle;
            u[n] = p.u;
            thin[n] = th;
            ink[n] = p.ink;
            id[n++] = p.id;
        }

        Points done() {
            return new Points(n, x, y, angle, u, thin, ink, id);
        }
    }

    static final class Along extends Op {

        @Override
        void make() {
            int max = (int) (AlcGraphRun.MAX_MARKS * run.longest);
            Val spacing = set("spacing");
            Gather g = new Gather();
            At p = new At();
            for (Path a : pathsIn()) {
                if (a.n < 1) {
                    continue;
                }
                int i = 0, k = 0;
                for (float s = 0; s <= a.len + 0.001f;) {
                    if (g.n >= max) {
                        trimmed = max;
                        points = g.done();
                        return;
                    }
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
                    p.id = AlcGraphParts.mix(a.id + salt, k++);
                    g.add(p, a.thin == null ? 1 : a.thin[i] + (a.thin[j] - a.thin[i]) * t);
                    s += Math.max(0.5f, spacing.at(p));
                }
            }
            points = g.done();
        }
    }

    // ---------------------------------------------------------------- marks

    static final class Ribbon extends Op {

        @Override
        void make() {
            Path[] from = pathsIn();
            float[][] half = new float[from.length][];
            Val width = set("width");
            At p = new At();
            for (int k = 0; k < from.length; k++) {
                Path a = from[k];
                float[] h = half[k] = new float[a.n];
                for (int i = 0; i < a.n; i++) {
                    if (!width.uniform) {
                        a.at(i, p);
                    }
                    h[i] = width.at(p) / 2 * (a.thin == null ? 1 : a.thin[i]);
                }
            }
            marks = new Bands(from, half, null, null, null);
        }
    }

    /** Filled bands along lines, whole or cut into stretches that overlap by a point */
    static final class Bands extends Marks {

        private final Path[] lines;
        private final float[][] half;
        /** cut: each stretch's line, first and last point */
        private final int[] line, first, last;

        Bands(Path[] lines, float[][] half, int[] line, int[] first, int[] last) {
            this.lines = lines;
            this.half = half;
            this.line = line;
            this.first = first;
            this.last = last;
        }

        @Override
        int count() {
            return line == null ? lines.length : line.length;
        }

        @Override
        void at(int i, At p) {
            Path a = lines[line == null ? i : line[i]];
            if (line == null) {
                a.middle(p);
                return;
            }
            a.at((first[i] + last[i]) / 2, p);
            p.id = a.id;   // by chance: one colour a line
        }

        @Override
        int draw(int i, GeneralPath out) {
            int l = line == null ? i : line[i];
            Path a = lines[l];
            if (line == null) {
                AlcLab.ribbon(out, a.xs, a.ys, a.n, half[l]);
                return a.n * 2 + 1;
            }
            int f = first[i], t = last[i] + 1;
            AlcLab.ribbon(out, Arrays.copyOfRange(a.xs, f, t), Arrays.copyOfRange(a.ys, f, t), t - f, Arrays.copyOfRange(half[l], f, t));
            return (t - f) * 2 + 1;
        }

        @Override
        Marks cut(int steps) {
            int c = 0;
            for (Path a : lines) {
                c += Math.max(1, Math.min(steps, a.n - 1));
            }
            int[] li = new int[c], fi = new int[c], la = new int[c];
            c = 0;
            for (int l = 0; l < lines.length; l++) {
                int n = lines[l].n, k = Math.max(1, Math.min(steps, n - 1));
                for (int j = 0; j < k; j++, c++) {
                    li[c] = l;
                    fi[c] = Math.round(j * (n - 1) / (float) k);
                    la[c] = Math.min(n - 1, Math.round((j + 1) * (n - 1) / (float) k) + 1);
                }
            }
            return new Bands(lines, half, li, fi, la);
        }
    }

    private static int points(GeneralPath p) {
        int k = 0;
        for (PathIterator it = p.getPathIterator(null); !it.isDone(); it.next()) {
            k++;
        }
        return k;
    }

    static final class Stamps extends Op {

        @Override
        void make() {
            final Points q = pointsIn();
            final Val shape = set("shape"), size = set("size"), turn = set("turn"), spin = set("spin"), stretch = set("stretch"), rough = set("rough");
            final List<GeneralPath> units = AlcStamps.labShapes();
            final int[] segments = new int[units.size()];
            for (int i = 0; i < segments.length; i++) {
                segments[i] = points(units.get(i));
            }
            final long seed = seed(0);
            marks = new Marks() {

                private final At p = new At();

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
                    float sp = spin.at(p);
                    float a = p.angle + (float) Math.toRadians(turn.at(p) + (sp == 0 ? 0 : sp * AlcLab.hash(seed, p.id)));
                    int u = Math.min(units.size() - 1, shape.index(p));
                    AlcLab.mark(out, units.get(u), p.x, p.y, size.at(p) * (q.thin == null ? 1 : q.thin[i]), stretch.at(p), a, rough.at(p), seed + p.id);
                    return segments[u];
                }
            };
        }
    }

    // ---------------------------------------------------------------- the layer

    static final class Layer extends Op {

        @Override
        void make() {
            Plug a = in.get("a"), c = in.get("c");
            Marks m = a == null ? null : a.op.marks;
            pieces = new ArrayList<AlcGraphRun.Piece>();
            if (m == null) {
                return;
            }
            Col col = c != null && c.op instanceof Col ? (Col) c.op : null;
            Sig sig = c != null && c.op instanceof Sig ? (Sig) c.op : null;
            Val c1 = set("c1"), c2 = set("c2"), opacity = set("opacity");
            int steps = Math.max(2, run.ink.steps);
            boolean plain = opacity.uniform && (col != null ? col.plain : sig != null ? sig.uniform && c1.plain() && c2.plain() : c1.plain());
            if (!plain) {
                m = m.cut(steps);
            }
            int n = m.count(), last = -1;
            At p = new At();
            long[] keys = new long[AlcGraphRun.SLOTS];
            for (int i = 0; i < n; i++) {
                int slot = last;
                if (slot < 0 || !plain) {
                    m.at(i, p);
                    Color k;
                    if (col != null) {
                        k = col.at(p);
                    } else if (sig != null) {
                        k = AlcLab.mix(c1.colour(p), c2.colour(p), Math.round(unit(sig.at(p)) * (steps - 1)) / (float) (steps - 1));
                    } else {
                        k = c1.colour(p);
                    }
                    slot = slot(keys, k, Math.round(opacity.at(p)), last);
                }
                long more = m.draw(i, pieces.get(slot).path);
                drawn += more;
                a.op.drawn += more;
                last = slot;
            }
            cost = n;
        }

        /** the piece for a colour and opacity: there already, new, or (all taken) the nearest */
        private int slot(long[] keys, Color c, int alpha, int last) {
            long key = (long) alpha << 32 | c.getRGB() & 0xffffffffL;
            if (last >= 0 && keys[last] == key) {
                return last;
            }
            int n = pieces.size(), best = 0;
            for (int i = 0; i < n; i++) {
                if (keys[i] == key) {
                    return i;
                }
            }
            if (n < AlcGraphRun.SLOTS) {
                AlcGraphRun.Piece q = new AlcGraphRun.Piece();
                q.path = new GeneralPath(GeneralPath.WIND_NON_ZERO);
                q.colour = c;
                q.alpha = alpha;
                pieces.add(q);
                keys[n] = key;
                return n;
            }
            int d = Integer.MAX_VALUE;
            for (int i = 0; i < n; i++) {
                AlcGraphRun.Piece q = pieces.get(i);
                int r = q.colour.getRed() - c.getRed(), g = q.colour.getGreen() - c.getGreen(), b = q.colour.getBlue() - c.getBlue(), a = q.alpha - alpha;
                int e = r * r + g * g + b * b + a * a;
                if (e < d) {
                    d = e;
                    best = i;
                }
            }
            trimmed = AlcGraphRun.SLOTS;
            return best;
        }
    }

    // ---------------------------------------------------------------- the list

    static {
        Maker source = new Maker() {

            public Op make() {
                return new Source();
            }
        };
        for (AlcNodes.Type t : AlcNodes.all()) {
            if (AlcNodes.source(t.id) != null) {
                MAKERS.put(t.id, source);
            }
        }
        put("curve", Curve.class);
        put(AlcNodes.PIN, Pin.class);
        put(AlcNodes.PEN, Pen.class);
        put("wave", Wave.class);
        put("grow", Grow.class);
        put("along", Along.class);
        put("ribbon", Ribbon.class);
        put("stamps", Stamps.class);
        put(AlcNodes.LAYER, Layer.class);
    }

    private static void put(String id, final Class<? extends Op> c) {
        MAKERS.put(id, new Maker() {

            public Op make() {
                try {
                    return c.getDeclaredConstructor().newInstance();
                } catch (Exception ex) {
                    throw new IllegalStateException(ex);
                }
            }
        });
    }
}
