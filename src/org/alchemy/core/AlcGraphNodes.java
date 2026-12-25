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
        /** how much of a Flow it takes (null: none) */
        private Val follow;
        /** does it move by itself after the pen lifts; does it hear live music, which Reaction scales? */
        boolean live, music;
        /** does anything that reaches it move by itself? */
        boolean moves;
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
            follow = settings.get("follow");
            for (Plug p : plugs) {
                music |= p.op.music;
            }
            for (Val v : vals) {
                music |= v.op != null && v.op.music;
            }
            begin(g, n);
            moves = live;
            for (Plug p : plugs) {
                moves |= p.op.moves;
            }
            for (Val v : vals) {
                moves |= v.op != null && v.op.moves && !v.s.aside;
            }
        }

        /** once, when the stroke starts */
        void begin(AlcGraph g, AlcGraph.Node n) {
        }

        /** a frame: has anything that reaches it changed? */
        void advance() {
            long s = own;
            for (Val v : vals) {
                v.advance();
                s = v.s.aside ? s : Math.max(s, v.stamp);
            }
            for (Plug p : plugs) {
                s = Math.max(s, p.op.stamp);
            }
            stamp = follow == null ? s : Math.max(s, run.flowStamp);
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

        /** the lines coming in, moved by a Flow as far as Follow says */
        final Path[] flowed() {
            Path[] from = pathsIn();
            AlcGraphParts.Mover m = run.ink.mover;
            if (m == null) {
                return from;
            }
            Path[] to = new Path[from.length];
            float[] q = new float[2];
            At p = new At();
            for (int k = 0; k < to.length; k++) {
                Path a = from[k];
                a.middle(p);
                float f = follow.at(p) / 100;
                if (!(f > 0)) {
                    to[k] = a;
                    continue;
                }
                float[] x = new float[a.n], y = new float[a.n];
                for (int i = 0; i < a.n; i++) {
                    m.move(a.ink[i], a.xs[i], a.ys[i], q);
                    x[i] = a.xs[i] + (q[0] - a.xs[i]) * f;
                    y[i] = a.ys[i] + (q[1] - a.ys[i]) * f;
                }
                to[k] = new Path(a.n, x, y, a.thin, a.ink, a.id);
            }
            return to;
        }

        /** half of how wide its marks are, for a Flow's walls (0: it makes none that flow) */
        final float half() {
            Val f = follow, w = set("width"), size = set("size"), count = set("count"), gap = set("gap");
            if (f != null && !(f.at(run.mid) > 0) || f == null && size == null) {
                return 0;
            }
            float h = w != null ? w.at(run.mid) / 2 : size != null ? size.at(run.mid) / 2 : 0;
            return count != null && gap != null ? h + (Math.max(1, count.at(run.mid)) - 1) * gap.at(run.mid) / 2 : h;
        }

        final Points pointsIn() {
            Plug p = in.get("a");
            return p == null ? AlcGraphParts.NO_POINTS : p.op.points;
        }

        final Sig signalIn(String socket) {
            Plug p = in.get(socket);
            return p != null && p.op instanceof Sig ? (Sig) p.op : null;
        }

        /** are the signals and colours it uses all the same over the stroke? */
        final boolean plain() {
            boolean u = true;
            for (Val v : vals) {
                u &= v.uniform;
            }
            for (Plug p : plugs) {
                u &= p.op instanceof Sig ? ((Sig) p.op).uniform : !(p.op instanceof Col) || ((Col) p.op).plain;
            }
            return u;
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
            levels = "Colours".equals(t.group) || AlcNodes.LAYER.equals(t.id) && (s.colour != null || "opacity".equals(s.key)) ? Math.max(2, run.ink.steps) : 0;
            if (s.colour != null) {
                own = g.colour(n, s.key);
            } else if (s.choices != null) {
                index = Math.max(0, AlcRecipe.indexOf(s.choices, g.choice(n, s.key)));
            } else {
                base = g.num(n, s.key);
            }
            uniform = sig != null ? sig.uniform || s.counts : col == null || col.plain;
            held = op == null && s.colour == null && s.choices == null ? of(1) : Float.NaN;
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
            if (whole != held && (Float.isNaN(held) || !sig.moves || run.kicked || away >= AlcGraphRun.SETTLE_MS)) {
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

        /** the slider's place as the stroke starts: what is plugged in has nothing to say before the first frame */
        void start(float v) {
            base = v;
            held = op == null ? of(1) : Float.NaN;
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
            v.start(v.s.clamp(run.pins.value(id, saved)));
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

    static final class Number extends Sig {

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            uniform = plain();
        }

        @Override
        float calc(At p) {
            return set("v").at(p);
        }
    }

    static final class Maths extends Sig {

        private Sig a, b;

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            a = signalIn("a");
            b = signalIn("b");
            uniform = plain();
        }

        @Override
        float calc(At p) {
            if (a == null || b == null) {
                return a != null ? a.at(p) : b != null ? b.at(p) : 1;   // one alone goes straight through
            }
            float x = a.at(p), y = b.at(p);
            switch (set("op").index(p)) {
                case 1:
                    return x + y;
                case 2:
                    return x - y;
                case 3:
                    return Math.max(x, y);
                case 4:
                    return Math.min(x, y);
                default:
                    return x * y;
            }
        }
    }

    /** Up at once, down slowly: one value for the stroke */
    static final class Fall extends Sig {

        private Sig a;
        private float level;

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            a = signalIn("a");
            uniform = true;
        }

        @Override
        void advance() {
            level = AlcLab.envelope(level, a == null ? 1 : a.at(run.mid), run.dt, Math.round(set("ms").at(run.mid)));
            super.advance();
        }

        @Override
        float calc(At p) {
            return level;
        }
    }

    static final class ReadColour extends Sig {

        private Col a;

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            Plug p = in.get("a");
            a = p != null && p.op instanceof Col ? (Col) p.op : null;
            uniform = plain();
        }

        @Override
        float calc(At p) {
            if (a == null) {
                return 1;
            }
            Color c = a.at(p);
            int what = set("read").index(p);
            return what == 0 ? (0.2126f * c.getRed() + 0.7152f * c.getGreen() + 0.0722f * c.getBlue()) / 255 : hsl(c)[what == 1 ? 1 : 0];
        }
    }

    // ---------------------------------------------------------------- colours

    abstract static class Col extends Op implements AlcGraphParts.Colour {

        /** the same all over the stroke, and what it is now */
        boolean plain;
        private Color held;
        private long seen = -1;

        /** its colour at a place */
        abstract Color calc(At p);

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            plain = plain();
        }

        @Override
        void advance() {
            super.advance();
            if (plain) {
                if (stamp > seen) {
                    seen = stamp;
                    Color c = calc(run.mid);
                    if (!c.equals(held)) {
                        held = c;
                        own = seen = run.change();
                    }
                }
                stamp = own;   // only a colour that turned out different is a change
            }
        }

        public final Color at(At p) {
            return plain ? held : calc(p);
        }

        /** a signal 0..1, rounded so a layer needs few pieces */
        final float round(float f) {
            int k = Math.max(2, run.ink.steps) - 1;
            return Math.round(unit(f) * k) / (float) k;
        }

        final Color colourIn(At p) {
            Plug a = in.get("a");
            return a != null && a.op instanceof Col ? ((Col) a.op).at(p) : null;
        }
    }

    /** hue 0..1 (round and round), strength and lightness 0..1 */
    static Color hsl(float h, float s, float l) {
        h = (h - (float) Math.floor(h)) * 6;
        s = unit(s);
        l = unit(l);
        float c = (1 - Math.abs(2 * l - 1)) * s, x = c * (1 - Math.abs(h % 2 - 1)), m = l - c / 2;
        float r = h < 1 || h >= 5 ? c : h < 2 || h >= 4 ? x : 0, g = h < 1 ? x : h < 3 ? c : h < 4 ? x : 0, b = h < 2 ? 0 : h < 3 ? x : h < 5 ? c : x;
        return new Color(unit(r + m), unit(g + m), unit(b + m));
    }

    /** {hue, strength, lightness}, each 0..1 */
    static float[] hsl(Color k) {
        float r = k.getRed() / 255f, g = k.getGreen() / 255f, b = k.getBlue() / 255f;
        float hi = Math.max(r, Math.max(g, b)), lo = Math.min(r, Math.min(g, b)), d = hi - lo, l = (hi + lo) / 2;
        float h = d <= 0 ? 0 : hi == r ? (g - b) / d : hi == g ? 2 + (b - r) / d : 4 + (r - g) / d;
        return new float[]{(h < 0 ? h + 6 : h) / 6, d <= 0 ? 0 : d / (1 - Math.abs(2 * l - 1)), l};
    }

    static final class Swatch extends Col {

        @Override
        Color calc(At p) {
            return set("c").colour(p);
        }
    }

    static final class Mine extends Col {

        @Override
        Color calc(At p) {
            return set("which").index(p) == 0 ? run.ink.c1 : run.ink.c2;
        }
    }

    static final class Palette extends Col {

        private Sig a;

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            a = signalIn("a");
            plain = a != null && plain();
        }

        @Override
        Color calc(At p) {
            boolean strip = set("from").index(p) == 1 && !run.ink.strip.isEmpty();
            int k = strip ? run.ink.strip.size() : 5;
            float f = a == null ? AlcGraphParts.chance(seed(0), p.id) : unit(a.at(p));
            int i = Math.min(k - 1, (int) (f * k));
            return strip ? run.ink.strip.get(i) : set("c" + (i + 1)).colour(p);
        }
    }

    static final class Alternate extends Col {

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
        }

        @Override
        Color calc(At p) {
            return set(p.k / Math.max(1, Math.round(set("every").at(p))) % 2 == 0 ? "c1" : "c2").colour(p);
        }
    }

    /** Colours by a Position: where along the line, if nothing says */
    abstract static class Placed extends Col {

        private Sig a;

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            a = signalIn("a");
            plain = a != null && plain();
        }

        final float place(At p) {
            return round(a == null ? p.u : a.at(p));
        }
    }

    static final class Gradient extends Placed {

        @Override
        Color calc(At p) {
            float f = place(p) * 2;
            return f <= 1 ? AlcLab.mix(set("c1").colour(p), set("c2").colour(p), f) : AlcLab.mix(set("c2").colour(p), set("c3").colour(p), f - 1);
        }
    }

    static final class Spectrum extends Placed {

        @Override
        Color calc(At p) {
            return hsl((set("start").at(p) + set("spread").at(p) * place(p)) / 360, set("strength").at(p) / 100, set("light").at(p) / 100);
        }
    }

    static final class Mix extends Col {

        @Override
        Color calc(At p) {
            return AlcLab.mix(set("c1").colour(p), set("c2").colour(p), set("m").at(p) / 100);
        }
    }

    static final class Adjust extends Col {

        @Override
        Color calc(At p) {
            Color c = colourIn(p);
            if (c == null) {
                c = Color.WHITE;
            }
            float h = set("hue").at(p), s = set("strength").at(p), l = set("light").at(p);
            if (h == 0 && s == 100 && l == 100) {
                return c;
            }
            float[] k = hsl(c);
            return hsl(k[0] + h / 360, k[1] * s / 100, k[2] * l / 100);
        }
    }

    /** Pin a colour: the swatch in Properties takes over from the colour coming in */
    static final class ColourPin extends Col {

        private Val c, v;
        private float saved;
        private Color swatch;
        private boolean all;

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            c = set("c");
            v = set("v");
            saved = g.num(n, "v");
            swatch = g.colour(n, "c");
            all = "all".equals(g.choice(n, "affects"));
            plain = plain();
            v.start(v.s.clamp(run.pins.value(id, saved)));
            c.own = run.pins.colour(id, swatch);
        }

        @Override
        void advance() {
            if (all && run.pinned) {
                float to = v.s.clamp(run.pins.value(id, saved));
                Color k = run.pins.colour(id, swatch);
                if (to != v.base || !k.equals(c.own)) {
                    v.slide(to);
                    c.own = k;
                    own = run.change();
                }
            }
            super.advance();
        }

        @Override
        Color calc(At p) {
            Color a = colourIn(p), b = c.colour(p);
            float f = a == null ? 1 : v.at(p);
            return f <= 0 ? a : f >= 1 ? b : AlcLab.mix(a, b, f);
        }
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

    static final class Smooth extends Bend {

        @Override
        Path bend(Path a) {
            return moved(a, AlcLab.modifyPath(a.xs, a.ys, a.n, set("smooth").at(mid), new float[a.n], new float[a.n], 80, 0));
        }
    }

    static final class Jitter extends Bend {

        @Override
        Path bend(Path a) {
            return moved(a, AlcLab.modifyPath(a.xs, a.ys, a.n, 0, along(set("jitter"), a), new float[a.n], 80, seed(a.id)));
        }
    }

    static final class Taper extends Bend {

        @Override
        Path bend(Path a) {
            float[] thin = new float[a.n];
            float t = set("taper").at(mid);
            for (int i = 0; i < a.n; i++) {
                thin[i] = AlcLab.taper(a.u[i], t) * (a.thin == null ? 1 : a.thin[i]);
            }
            return new Path(a.n, a.xs, a.ys, thin, a.ink, a.id);
        }
    }

    static final class Grid extends Bend {

        @Override
        Path bend(Path a) {
            float[] x = a.xs.clone(), y = a.ys.clone();
            float grid = set("grid").at(mid);
            AlcPathShape.snap(x, y, a.n, grid);
            return moved(a, AlcPathShape.route(x, y, a.n, set("route").choice(mid), grid > 0 ? grid : 16 * run.ink.scale));
        }
    }

    static final class Scrawl extends Bend {

        @Override
        Path bend(Path a) {
            float[] x = a.xs.clone(), y = a.ys.clone();
            AlcPathShape.scrawl(x, y, a.n, set("scrawl").at(mid), seed(a.id));
            return moved(a, new float[][]{x, y});
        }
    }

    /** Pushes the line sideways with the music */
    abstract static class Push extends Bend {

        abstract float[] off(Path a);

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            live = music = true;
        }

        @Override
        Path bend(Path a) {
            float[] x = a.xs.clone(), y = a.ys.clone();
            AlcPathShape.across(x, y, a.n, off(a));
            return moved(a, new float[][]{x, y});
        }
    }

    /** Scope (the waveform) and Comb (the spectrum): they move while there is sound */
    static final class Sound extends Push {

        private final boolean comb;
        private float[] heard;

        Sound(boolean comb) {
            this.comb = comb;
        }

        @Override
        void advance() {
            float[] h = comb ? run.music.bands() : run.music.wave();
            if (h != null || heard != null) {
                own = run.change();
            }
            heard = h;
            super.advance();
        }

        @Override
        float[] off(Path a) {
            float amp = set(comb ? "comb" : "scope").at(mid) * run.reaction / 100f;
            return comb ? AlcPathShape.comb(a.xs, a.ys, a.n, heard, amp) : AlcPathShape.scope(a.n, heard, amp);
        }
    }

    static final class Glitch extends Push {

        private long kicks;

        @Override
        void advance() {
            long k = run.music.hits("Kick random");
            if (k != kicks) {
                kicks = k;
                own = run.change();
            }
            super.advance();
        }

        @Override
        float[] off(Path a) {
            return AlcPathShape.glitch(a.xs, a.ys, a.n, set("glitch").at(mid), set("slice").at(mid), seed(a.id), (int) kicks);
        }
    }

    /** Gathers lines, up to the limits */
    abstract static class Many extends Op {

        final At mid = new At();
        private final List<Path> out = new ArrayList<Path>();
        private long total;

        /** false: no room */
        final boolean add(Path p) {
            if (out.size() >= AlcGraphRun.MAX_PATHS || total + p.n > AlcGraphRun.MAX_POINTS * run.longest) {
                trimmed = Math.max(1, out.size());
                return false;
            }
            total += p.n;
            out.add(p);
            return true;
        }

        @Override
        void make() {
            out.clear();
            total = 0;
            fill(pathsIn());
            paths = out.toArray(new Path[0]);
        }

        abstract void fill(Path[] from);
    }

    /** Mirror copies, Rows and Turn */
    static final class Copies extends Many {

        private final String kind;

        Copies(String kind) {
            this.kind = kind;
        }

        @Override
        void fill(Path[] from) {
            if (from.length == 0) {
                return;
            }
            // the middle of everything that came in
            float x0 = Float.MAX_VALUE, y0 = x0, x1 = -x0, y1 = -x0;
            for (Path a : from) {
                for (int i = 0; i < a.n; i++) {
                    x0 = Math.min(x0, a.xs[i]);
                    x1 = Math.max(x1, a.xs[i]);
                    y0 = Math.min(y0, a.ys[i]);
                    y1 = Math.max(y1, a.ys[i]);
                }
            }
            from[from.length / 2].middle(mid);
            String k = kind.equals("mirror") ? set("kind").choice(mid) : kind;
            boolean row = kind.equals("row"), spin = kind.equals("spin");
            float turn = spin ? set("turn").at(mid) * set("by").at(mid) : 0;
            java.awt.geom.AffineTransform[] ts = new AlcCopies.Set(k, Math.round(set("copies").at(mid)), run.ink.cx, run.ink.cy, (x0 + x1) / 2.0, (y0 + y1) / 2.0, turn,
                    row ? set("rowstep").at(mid) : 0, row ? set("rowangle").at(mid) : 0, row ? set("rowscale").at(mid) : 0).transforms();
            float[] q = new float[2];
            for (int c = 0; c < ts.length; c++) {
                float big = (float) Math.sqrt(Math.abs(ts[c].getDeterminant()));
                for (Path a : from) {
                    if (ts[c].isIdentity()) {
                        if (!add(a)) {
                            return;
                        }
                        continue;
                    }
                    float[] x = new float[a.n], y = new float[a.n], thin = a.thin;
                    for (int i = 0; i < a.n; i++) {
                        q[0] = a.xs[i];
                        q[1] = a.ys[i];
                        ts[c].transform(q, 0, q, 0, 1);
                        x[i] = q[0];
                        y[i] = q[1];
                    }
                    if (Math.abs(big - 1) > 1e-4) {
                        thin = new float[a.n];
                        for (int i = 0; i < a.n; i++) {
                            thin[i] = big * (a.thin == null ? 1 : a.thin[i]);
                        }
                    }
                    if (!add(new Path(a.n, x, y, thin, a.ink, c == 0 ? a.id : AlcGraphParts.mix(a.id + salt, c)))) {
                        return;
                    }
                }
            }
        }
    }

    static final class Slice extends Many {

        @Override
        void fill(Path[] from) {
            for (Path a : from) {
                if (a.n < 1) {
                    continue;
                }
                a.middle(mid);
                float len = Math.max(1, set("slice").at(mid)), gap = Math.max(0, set("gap").at(mid));
                if (a.len <= len) {
                    if (!add(a)) {
                        return;
                    }
                    continue;
                }
                int k = 0;
                for (float s = 0; s < a.len; s += len + gap) {
                    if (!add(part(a, s, Math.min(a.len, s + len), AlcGraphParts.mix(a.id + salt, k++)))) {
                        return;
                    }
                }
            }
        }

        /** the stretch of a line from s0 to s1 px along it */
        private static Path part(Path a, float s0, float s1, long id) {
            float u0 = s0 / a.len, u1 = s1 / a.len;
            int i = 0;
            while (i < a.n - 1 && a.u[i] <= u0) {
                i++;
            }
            int j = i;
            while (j < a.n && a.u[j] < u1) {
                j++;
            }
            int n = j - i + 2;
            float[] x = new float[n], y = new float[n], thin = a.thin == null ? null : new float[n];
            int[] ink = new int[n];
            cut(a, u0, x, y, thin, ink, 0);
            for (int k = i; k < j; k++) {
                x[k - i + 1] = a.xs[k];
                y[k - i + 1] = a.ys[k];
                ink[k - i + 1] = a.ink[k];
                if (thin != null) {
                    thin[k - i + 1] = a.thin[k];
                }
            }
            cut(a, u1, x, y, thin, ink, n - 1);
            return new Path(n, x, y, thin, ink, id);
        }

        private static void cut(Path a, float u, float[] x, float[] y, float[] thin, int[] ink, int o) {
            int i = 0;
            while (i < a.n - 2 && a.u[i + 1] < u) {
                i++;
            }
            float d = a.u[i + 1] - a.u[i], t = d > 0 ? Math.max(0, Math.min(1, (u - a.u[i]) / d)) : 0;
            x[o] = a.xs[i] + (a.xs[i + 1] - a.xs[i]) * t;
            y[o] = a.ys[i] + (a.ys[i + 1] - a.ys[i]) * t;
            ink[o] = a.ink[t < 0.5f ? i : i + 1];
            if (thin != null) {
                thin[o] = a.thin[i] + (a.thin[i + 1] - a.thin[i]) * t;
            }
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
            for (Path a : flowed()) {
                if (a.n < 1) {
                    continue;
                }
                int i = 0, k = 0;
                for (float s = 0; s <= a.len + 0.001f;) {
                    if (g.n >= max) {
                        trimmed = max;
                        points = g.done();
                        points.rows = true;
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
            points.rows = true;
        }
    }

    /** Points in an area: rows across it, on a grid fixed to the canvas so areas side by side line up */
    static final class InArea extends Op {

        /** less inside than this is a line, not an area (px^2) */
        private static final double LEAST = 400;

        @Override
        void make() {
            int max = (int) (AlcGraphRun.MAX_MARKS * run.longest);
            Gather g = new Gather();
            At p = new At();
            points = AlcGraphParts.NO_POINTS;
            for (Path a : flowed()) {
                java.awt.geom.Area region = AlcAreaFill.loop(a.xs, a.ys, a.n, LEAST);
                if (region == null) {
                    continue;
                }
                a.middle(p);
                double th = Math.toRadians(set("angle").at(p));
                float spacing = Math.max(1, set("spacing").at(p)), cos = (float) Math.cos(th), sin = (float) Math.sin(th);
                float[] ext = AlcAreaFill.extent(region, Math.toDegrees(th));
                float across = Math.max(1e-3f, ext[1] - ext[0]);
                long seed = seed(a.id);
                for (float[][] row : AlcAreaFill.rows(region, Math.toDegrees(th), spacing, 1e6f)) {
                    int e = row[0].length - 1;
                    float x0 = row[0][0], y0 = row[1][0], u0 = x0 * cos + y0 * sin, u1 = row[0][e] * cos + row[1][e] * sin, v = -x0 * sin + y0 * cos;
                    long line = Math.round((v / spacing) - 0.5);
                    float shift = Math.floorMod(line, 2L) * spacing / 2;
                    for (long k = (long) Math.ceil((u0 - shift) / spacing); k * spacing + shift <= u1; k++) {
                        if (g.n >= max) {
                            trimmed = max;
                            points = g.done();
                            return;
                        }
                        float u = k * spacing + shift;
                        p.x = u * cos - v * sin;
                        p.y = u * sin + v * cos;
                        p.angle = (float) th;
                        p.u = (u - ext[0]) / across;
                        p.id = AlcGraphParts.mix(AlcGraphParts.mix(seed, line), k);
                        thrown(p, set("scatter").at(p), seed);
                        g.add(p, 1);
                    }
                }
            }
            points = g.done();
        }
    }

    /** move a place by up to r px, by chance */
    private static void thrown(At p, float r, long seed) {
        if (r != 0) {
            p.x += AlcLab.hash(seed + 1, p.id) * r;
            p.y += AlcLab.hash(seed + 2, p.id) * r;
        }
    }

    static final class Scatter extends Op {

        @Override
        void make() {
            Points a = pointsIn();
            float[] x = new float[a.n], y = new float[a.n];
            At p = new At();
            for (int i = 0; i < a.n; i++) {
                a.at(i, p);
                thrown(p, set("scatter").at(p), seed(0));
                x[i] = p.x;
                y[i] = p.y;
            }
            points = new Points(a.n, x, y, a.angle, a.u, a.thin, a.ink, a.id);
            points.rows = a.rows;
        }
    }

    // ---------------------------------------------------------------- marks

    static final class Lines extends Op {

        @Override
        void make() {
            Path[] from = flowed();
            List<Path> out = new ArrayList<Path>();
            List<float[]> half = new ArrayList<float[]>();
            Val width = set("width"), gap = set("gap");
            At p = new At();
            for (Path a : from) {
                a.middle(p);
                int c = Math.round(set("count").at(p));
                float[] h = new float[a.n], g = new float[a.n];
                for (int i = 0; i < a.n; i++) {
                    a.at(i, p);
                    float thin = a.thin == null ? 1 : a.thin[i];
                    h[i] = width.at(p) / 2 * thin;
                    g[i] = gap.at(p) * thin;
                }
                for (int k = 0; k < c; k++) {
                    if (out.size() >= AlcGraphRun.MAX_PATHS) {
                        trimmed = out.size();
                        break;
                    }
                    float[] x = a.xs.clone(), y = a.ys.clone(), off = new float[a.n];
                    for (int i = 0; i < a.n; i++) {
                        off[i] = g[i] * (k - (c - 1) / 2f);
                    }
                    AlcPathShape.across(x, y, a.n, off);
                    out.add(new Path(a.n, x, y, null, a.ink, AlcGraphParts.mix(a.id + salt, k)));
                    half.add(h);
                }
            }
            marks = new Bands(out.toArray(new Path[0]), half.toArray(new float[0][]), null, null, null);
        }
    }

    /** Shape: what each line goes round, filled, outlined or both */
    static final class Closed extends Op {

        @Override
        void make() {
            List<Path> fill = new ArrayList<Path>(), edge = new ArrayList<Path>();
            List<float[]> half = new ArrayList<float[]>();
            At p = new At();
            for (Path a : flowed()) {
                if (a.n < 3) {
                    continue;
                }
                a.middle(p);
                int style = set("style").index(p);
                if (style != 1) {
                    fill.add(a);
                }
                if (style != 0) {
                    float[] x = Arrays.copyOf(a.xs, a.n + 1), y = Arrays.copyOf(a.ys, a.n + 1), h = new float[a.n + 1];
                    int[] ink = Arrays.copyOf(a.ink, a.n + 1);
                    x[a.n] = a.xs[0];
                    y[a.n] = a.ys[0];
                    ink[a.n] = a.ink[0];
                    for (int i = 0; i < a.n; i++) {
                        a.at(i, p);
                        h[i] = set("width").at(p) / 2 * (a.thin == null ? 1 : a.thin[i]);
                    }
                    h[a.n] = h[0];
                    edge.add(new Path(a.n + 1, x, y, null, ink, a.id));
                    half.add(h);
                }
            }
            marks = new Filled(fill, new Bands(edge.toArray(new Path[0]), half.toArray(new float[0][]), null, null, null));
        }
    }

    /** Lines closed and filled, then their outlines */
    static final class Filled extends Marks {

        private final List<Path> fill;
        private final Marks edge;

        Filled(List<Path> fill, Marks edge) {
            this.fill = fill;
            this.edge = edge;
        }

        @Override
        int count() {
            return fill.size() + edge.count();
        }

        @Override
        void at(int i, At p) {
            if (i < fill.size()) {
                fill.get(i).middle(p);
            } else {
                edge.at(i - fill.size(), p);
            }
        }

        @Override
        int draw(int i, GeneralPath out) {
            if (i >= fill.size()) {
                return edge.draw(i - fill.size(), out);
            }
            Path a = fill.get(i);
            out.moveTo(a.xs[0], a.ys[0]);
            for (int k = 1; k < a.n; k++) {
                out.lineTo(a.xs[k], a.ys[k]);
            }
            out.closePath();
            return a.n + 1;
        }

        @Override
        Marks cut(int steps) {
            return new Filled(fill, edge.cut(steps));
        }
    }

    static final class Dots extends Op {

        @Override
        void make() {
            final Points q = pointsIn();
            final Val size = set("size"), stretch = set("stretch"), rough = set("rough");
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
                    float s = size.at(p) * (q.thin == null ? 1 : q.thin[i]), l = stretch.at(p), r = rough.at(p);
                    if (l == 1 && !(r > 0)) {
                        AlcLab.dot(out, p.x, p.y, s / 2);
                    } else {
                        AlcLab.mark(out, AlcLab.circleUnit(), p.x, p.y, s, l, p.angle, r, seed + p.id);
                    }
                    return 6;
                }
            };
        }
    }

    static final class Ribbon extends Op {

        @Override
        void make() {
            Path[] from = flowed();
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

    /** An artist's drawing on every point */
    static final class Drawn extends Op {

        /** shapes and points a stroke may have of it, times Longest stroke */
        static final int MAX_SHAPES = 3000, MAX_POINTS = 200000;
        private AlcDrawing d;

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            d = n.drawing;
        }

        /** has a file been chosen? */
        boolean has() {
            return d != null;
        }

        @Override
        void make() {
            final Points q = pointsIn();
            if (d == null) {
                marks = null;
                return;
            }
            final long most = Math.max(1, Math.min(MAX_SHAPES * run.longest / d.shapes, MAX_POINTS * run.longest / Math.max(1, d.points)));
            final int n = (int) Math.min(q.n, most);
            if (n < q.n) {
                trimmed = n;
            }
            final Val size = set("size"), turn = set("turn"), angle = set("angle");
            final AlcDrawing d = this.d;
            final boolean own = set("colours").index(run.mid) == 0;
            final byte[] sets = new byte[n];
            if (own && d.parts.size() * 3 <= AlcGraphRun.SLOTS) {
                for (int i = 0, k = 0; i < n; i++) {
                    k = i == 0 || q.u[i] <= q.u[i - 1] ? 0 : k + 1;   // each line starts again, so a growing copy doesn't move the next one's
                    sets[i] = (byte) (q.rows ? k % 3 : Math.floorMod(q.id[i], 3L));
                }
            }
            marks = new Marks() {

                private final At p = new At();

                @Override
                int count() {
                    return n;
                }

                @Override
                void at(int i, At into) {
                    q.at(i, into);
                }

                private void draw(int i, GeneralPath shape, GeneralPath out) {
                    q.at(i, p);
                    float a = (angle.index(p) == 0 ? p.angle : 0) + (float) Math.toRadians(turn.at(p));
                    AlcLab.mark(out, shape, p.x, p.y, size.at(p) * (q.thin == null ? 1 : q.thin[i]), 1, a, 0, 0);
                }

                @Override
                int draw(int i, GeneralPath out) {
                    draw(i, d.whole, out);
                    return d.points;
                }

                @Override
                int parts() {
                    return own ? d.parts.size() : 0;
                }

                @Override
                AlcDrawing.Part part(int j) {
                    return d.parts.get(j);
                }

                @Override
                int set(int i) {
                    return sets[i];
                }

                @Override
                int drawPart(int i, int j, GeneralPath out) {
                    draw(i, d.parts.get(j).path, out);
                    return d.parts.get(j).points;
                }
            };
        }
    }

    // ---------------------------------------------------------------- the layer

    static final class Layer extends Op {

        /** the marks its one shape was made of (null: more than one shape) */
        private Marks shown;
        private String texture;
        private int shading;

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            shading = AlcRecipe.indexOf(AlcRecipe.SHADINGS, g.choice(n, "shading"));
            texture = "none".equals(g.choice(n, "texture")) ? null : g.choice(n, "texture");
        }

        @Override
        void make() {
            fill();
            At p = run.mid;
            AlcGraphRun.Look look = AlcGraphRun.PLAIN_LOOK;
            float travel = set("travel").at(p) / 100;
            if (shading > 0 || texture != null || travel > 0) {
                look = new AlcGraphRun.Look();
                look.shading = SHADES[Math.max(0, shading)];
                look.depth = shading > 0 ? set("depth").at(p) / 100 : 0.5f;
                look.travel = travel;
                if (texture != null) {
                    look.texture = texture;
                    look.strength = set("strength").at(p) / 100;
                    look.grain = set("grain").at(p);
                    look.grainX = set("grainx").at(p);
                    look.grainY = set("grainy").at(p);
                }
            }
            float dx = set("movex").at(p), dy = set("movey").at(p);
            java.awt.geom.AffineTransform by = dx != 0 || dy != 0 ? java.awt.geom.AffineTransform.getTranslateInstance(dx, dy) : null;
            for (AlcGraphRun.Piece q : pieces) {
                q.look = look;
                q.base = q.path;
                if (by != null) {
                    q.path = new GeneralPath(q.path);
                    q.path.transform(by);
                }
            }
        }

        private static final int[] SHADES = {AlcShape.SHADE_FLAT, AlcShape.SHADE_METAL, AlcShape.SHADE_GLASS, AlcShape.SHADE_OIL};

        private void fill() {
            Plug a = in.get("a"), c = in.get("c");
            Marks m = a == null ? null : a.op.marks;
            Marks was = shown;
            List<AlcGraphRun.Piece> had = pieces;
            GeneralPath kept = pieces.size() == 1 ? pieces.get(0).base : null;
            shown = null;
            pieces = new ArrayList<AlcGraphRun.Piece>();
            if (m == null) {
                return;
            }
            Col col = c != null && c.op instanceof Col ? (Col) c.op : null;
            Sig sig = c != null && c.op instanceof Sig ? (Sig) c.op : null;
            Val c1 = set("c1"), c2 = set("c2"), opacity = set("opacity");
            int steps = Math.max(2, run.ink.steps);
            if (m.parts() > 0) {
                At p = run.mid;
                parts(a.op, m, m == was ? had : null, col != null ? col.at(p) : sig != null ? AlcLab.mix(c1.colour(p), c2.colour(p), unit(sig.at(p))) : c1.colour(p), opacity.at(p));
                shown = m;
                return;
            }
            boolean plain = opacity.uniform && (col != null ? col.plain : sig != null ? sig.uniform && c1.uniform && c2.uniform : c1.uniform);
            if (!plain) {
                m = m.cut(steps);
            } else {
                shown = m;
            }
            int n = m.count(), last = -1;
            At p = new At();
            long[] keys = new long[AlcGraphRun.SLOTS];
            for (int i = 0; i < n; i++) {
                int slot = last;
                if (slot < 0 || !plain) {
                    m.at(i, p);
                    p.k = i;
                    Color k;
                    if (col != null) {
                        k = col.at(p);
                    } else if (sig != null) {
                        k = AlcLab.mix(c1.colour(p), c2.colour(p), Math.round(unit(sig.at(p)) * (steps - 1)) / (float) (steps - 1));
                    } else {
                        k = c1.colour(p);
                    }
                    slot = slot(keys, k, Math.round(opacity.at(p)), last);
                    if (plain && was == m && kept != null) {
                        pieces.get(slot).path = kept;   // the same shape in another colour
                        break;
                    }
                }
                long more = m.draw(i, pieces.get(slot).path);
                drawn += more;
                a.op.drawn += more;
                last = slot;
            }
            cost = n;
        }

        /** Marks in their own colours: a piece for each part of each set. had: the same marks' pieces, to colour again. The layer's own colour and opacity are the stroke's middle's */
        private void parts(Op from, Marks m, List<AlcGraphRun.Piece> had, Color layer, float opacity) {
            int n = m.count(), k = m.parts();
            for (int s = 0; s < 3; s++) {
                for (int j = 0; j < k; j++) {
                    AlcDrawing.Part part = m.part(j);
                    AlcGraphRun.Piece q = new AlcGraphRun.Piece();
                    q.colour = part.colour == null ? layer : part.colour;
                    q.alpha = Math.round(part.alpha * opacity / 255);
                    if (had != null) {
                        if (pieces.size() == had.size()) {
                            return;
                        }
                        q.path = had.get(pieces.size()).base;
                        pieces.add(q);
                        continue;
                    }
                    for (int i = 0; i < n; i++) {
                        if (m.set(i) == s) {
                            if (q.path == null) {
                                q.path = new GeneralPath(GeneralPath.WIND_NON_ZERO);
                                pieces.add(q);
                            }
                            int more = m.drawPart(i, j, q.path);
                            drawn += more;
                            from.drawn += more;
                            cost++;
                        }
                    }
                }
            }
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
        put("number", Number.class);
        put("math", Maths.class);
        put("fall", Fall.class);
        put("readcolour", ReadColour.class);
        put("colour", Swatch.class);
        put("mine", Mine.class);
        put("palette", Palette.class);
        put("alternate", Alternate.class);
        put("gradient", Gradient.class);
        put("spectrum", Spectrum.class);
        put("mix", Mix.class);
        put("adjust", Adjust.class);
        put(AlcNodes.CPIN, ColourPin.class);
        put("smooth", Smooth.class);
        put("jitter", Jitter.class);
        put("taper", Taper.class);
        put("grid", Grid.class);
        put("scrawl", Scrawl.class);
        put("glitch", Glitch.class);
        put("slice", Slice.class);
        put("area", InArea.class);
        put("scatter", Scatter.class);
        put("lines", Lines.class);
        put("dots", Dots.class);
        put("shape", Closed.class);
        put(AlcNodes.SVG, Drawn.class);
        for (final String[] k : new String[][]{{"mirror", "mirror"}, {"rows", "row"}, {"turn", "spin"}}) {
            MAKERS.put(k[0], new Maker() {

                public Op make() {
                    return new Copies(k[1]);
                }
            });
        }
        for (final String k : new String[]{"scope", "comb"}) {
            MAKERS.put(k, new Maker() {

                public Op make() {
                    return new Sound(k.equals("comb"));
                }
            });
        }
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
