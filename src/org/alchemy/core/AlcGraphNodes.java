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

    /** the smallest area a path can go round and have an inside, px */
    static final double LEAST = 400;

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
        /** it is made just as a slider brush makes it, by the same chance; which of its layers it is, and which setting it decides */
        boolean like;
        int layer;
        String target = "";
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
            like = n.like.length() > 0;
            target = n.like;
            layer = like && Character.isDigit(n.like.charAt(n.like.charAt(0) == 'L' ? 1 : 0)) ? n.like.charAt(n.like.charAt(0) == 'L' ? 1 : 0) - '1' : 0;
            plugs = in.values().toArray(new Plug[0]);
            vals = settings.values().toArray(new Val[0]);
            detail = settings.get("detail");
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
        /** does another path node take its lines? That one may need every point of them */
        boolean bent;
        /** its Detail (null: it has none) */
        Val detail;

        void advance() {
            long s = own;
            for (Val v : vals) {
                v.advance();
                s = v.s.aside ? s : Math.max(s, v.stamp);
            }
            for (Plug p : plugs) {
                s = Math.max(s, p.op.stamp(p.out));
            }
            s = detail == null ? s : Math.max(s, run.easeStamp);
            stamp = follow == null ? s : Math.max(s, run.flowStamp);
        }

        /** when one of its outputs last changed. A node whose parts change apart says so here, and the layers of the others rest */
        long stamp(String out) {
            return stamp;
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

        /** has all it draws faded away for good? */
        boolean spent() {
            return false;
        }

        /** the marks on one of its outputs (most nodes have one) */
        Marks marks(String out) {
            return marks;
        }

        /** and the points */
        Points pointsOn(String out) {
            return points;
        }

        final Val set(String key) {
            return settings.get(key);
        }

        final Path[] pathsIn() {
            return pathsIn("a");
        }

        final Path[] pathsIn(String socket) {
            Plug p = in.get(socket);
            if (like && p != null && run.ink.region != null) {
                return run.line();   // a slider brush fills from the line as it was drawn
            }
            Path[] l = p == null ? AlcGraphParts.NO_PATHS : p.op.paths;
            for (int i = 0; !like && i < l.length; i++) {
                if (l[i].plain() != l[i]) {   // a node added to a converted brush
                    Path[] q = new Path[l.length];
                    for (int k = 0; k < q.length; k++) {
                        q[k] = l[k].plain();
                    }
                    return q;
                }
            }
            return l;
        }

        /** the lines coming in, moved by a Flow as far as Follow says */
        final Path[] flowed() {
            return flowed("a");
        }

        final Path[] flowed(String socket) {
            Path[] from = pathsIn(socket);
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
                to[k] = new Path(a.n, x, y, a.thin, a.ink, a.id).as(a);
            }
            return to;
        }

        /** half of how wide its marks are, for a Flow's walls (0: it makes none that flow) */
        float half() {
            Val f = follow, w = set("width"), size = set("size"), count = set("count"), gap = set("gap");
            if (f != null && !(f.at(run.mid) > 0) || f == null && size == null) {
                return 0;
            }
            float h = w != null ? w.at(run.mid) / 2 : size != null ? size.at(run.mid) / 2 : 0;
            return count != null && gap != null ? h + (Math.max(1, count.at(run.mid)) - 1) * gap.at(run.mid) / 2 : h;
        }

        final Points pointsIn() {
            Plug p = in.get("a");
            return p == null ? AlcGraphParts.NO_POINTS : p.op.pointsOn(p.out);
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
            return like ? run.ink.seed : run.ink.seed * 31 + salt + pathId;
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
        /** as a slider brush: never held to its limits, and each wire has had its own Reaction */
        private final boolean like, counts;

        Val(AlcGraphRun run, AlcGraph g, AlcGraph.Node n, AlcNodes.Type t, AlcNodes.Setting s, Op op) {
            this.run = run;
            this.s = s;
            this.op = op;
            sig = op instanceof Sig ? (Sig) op : null;
            col = op instanceof Col ? (Col) op : null;
            like = n.like.length() > 0;
            counts = s.counts && !like;
            levels = like || op instanceof AlcGraphTrail.Back ? 0 : "Colours".equals(t.group) || AlcNodes.LAYER.equals(t.id) && (s.colour != null || "opacity".equals(s.key)) ? Math.max(2, run.ink.steps) : 0;
            if (s.colour != null) {
                own = g.colour(n, s.key);
            } else if (s.choices != null) {
                index = Math.max(0, AlcRecipe.indexOf(s.choices, g.choice(n, s.key)));
            } else {
                base = g.num(n, s.key);
            }
            uniform = sig != null ? sig.uniform || counts : col == null || col.plain;
            held = op == null && s.colour == null && s.choices == null ? of(1) : Float.NaN;
        }

        void advance() {
            if (op == null) {
                return;
            }
            long from = Math.max(op.stamp, op.music ? run.reactionStamp : 0);
            if (!counts) {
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
            if (sig != null && sig.music && !(like && sig.like)) {
                f = 1 + (f - 1) * run.reaction / 100f;
            }
            float v = like ? base * f : s.clamp(base * f);
            return s.length ? v * run.ink.scale : v;
        }

        float ease() {
            return run.ease();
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

        /** a frame: its settings and what is plugged in are up to date, its own value isn't yet */
        void tick() {
        }

        @Override
        void advance() {
            super.advance();
            tick();
            if (uniform) {
                float v = calc(run.mid);
                if (!(Math.abs(v - held) <= (like ? 0 : AlcGraphRun.TOLERANCE))) {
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
            if (like && (kind == RANDOM || kind == NOISE || kind == HIT)) {   // the slider brush's own chance for the setting it feeds
                long s = k.seed * 31 + target.hashCode();
                if (kind == RANDOM) {
                    return live ? 0.5f + 0.5f * AlcLab.noise(s + p.m * 7919L, run.now / 400.0) : AlcGraphParts.chance(s, p.m);
                } else if (kind == NOISE) {
                    return 0.5f + 0.5f * AlcLab.noise(k.seed + target.hashCode(), p.u * 6 + (live ? run.now / 1500.0 : 0));
                }
                float[] d = drawnAt ? k.drawn.get(name) : null;
                return AlcGraphParts.chance(s + name.hashCode() + p.m * 7919L, !drawnAt ? count : d == null || i >= d.length ? 0 : (long) d[i]);
            }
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
            f = l + (hi.at(p) - l) * f;
            return like && music ? 1 + (f - 1) * run.reaction / 100f : f;
        }
    }

    /** Pin to properties: lets its signal through, turned up or down by the slider in Properties */
    static final class Pin extends Sig {

        private Sig a;
        private Val v;
        private float saved;
        private boolean all;
        /** where the slider stood as each point was drawn (null: one place for the whole stroke) */
        private boolean drawnAt;

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            a = signalIn("a");
            v = set("v");
            saved = g.num(n, "v");
            all = "all".equals(g.choice(n, "affects"));
            drawnAt = v.op == null && run.ink.drawn.containsKey(AlcGraphRun.PIN + id);
            uniform = !drawnAt && plain();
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
            float[] d = drawnAt ? run.ink.drawn.get(AlcGraphRun.PIN + id) : null;
            int i = Math.max(0, Math.min(run.ink.n - 1, p.ink));
            return (d == null || i >= d.length ? v.at(p) : v.s.clamp(d[i])) * (a == null ? 1 : a.at(p));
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

    /** A node Puppet Layers has too, or one worked out in the same way: AlcNodeChange */
    static final class Changed extends Sig implements AlcNodeChange.Reads {

        /** What one remembers, and the frame it was worked out for */
        private static final class Memory {

            final AlcNodeChange c;
            long at = Long.MIN_VALUE;

            Memory(AlcNodeChange c) {
                this.c = c;
            }
        }

        /** the ones strokes share, for each music they hear (a brush's little pictures hear their own) */
        private static final Map<AlcGraphParts.Music, Map<String, Memory>> TOGETHER = new java.util.WeakHashMap<AlcGraphParts.Music, Map<String, Memory>>();
        private static final int MOST = 200;
        private Memory m;
        private String key;
        private boolean through, clock;
        private At at;

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            m = new Memory(AlcNodeChange.make(n.type));
            Sig a = signalIn("a");
            through = m.c.passes() && a != null && !a.moves;
            at = run.mid;
            clock = live = set("runs") != null && (!has("a") || "always".equals(g.choice(n, "runs")));
            uniform = m.c.keeps() && !through || plain();
            if (m.c.together() && plain()) {   // strokes of the same brush change on the same hit, whenever they were drawn
                StringBuilder b = new StringBuilder(id);
                for (AlcGraph.Node q : g.nodes) {
                    b.append(' ').append(q.id).append(q.type).append(new java.util.TreeMap<String, Object>(q.set));
                }
                for (AlcGraph.Wire w : g.wires) {
                    b.append(' ').append(w.from).append('.').append(w.out).append('>').append(w.to).append('.').append(w.in);
                }
                key = b.toString();
            }
        }

        private static Memory together(AlcGraphParts.Music music, String key, Memory mine) {
            synchronized (TOGETHER) {
                Map<String, Memory> l = TOGETHER.get(music);
                if (l == null) {
                    TOGETHER.put(music, l = new LinkedHashMap<String, Memory>(16, 0.75f, true) {

                        @Override
                        protected boolean removeEldestEntry(Map.Entry<String, Memory> e) {
                            return size() > MOST;
                        }
                    });
                }
                Memory was = l.get(key);
                if (was == null) {
                    l.put(key, was = mine);
                }
                return was;
            }
        }

        @Override
        void tick() {
            at = run.mid;
            if (key != null) {
                m = together(run.music, key, m);
                key = null;
            }
            if (!through && (clock || m.c.keeps()) && m.at != run.now) {
                m.at = run.now;
                m.c.step(this, run.dt, run.now);
            }
            if (clock && !uniform) {
                own = stamp = run.change();
            }
        }

        @Override
        float calc(At p) {
            if (through) {
                return signalIn("a").at(p);
            }
            at = p;
            return m.c.give(this);
        }

        public boolean has(String socket) {
            return in.containsKey(socket);
        }

        public float in(String socket, float none) {
            Sig s = signalIn(socket);
            return s == null ? none : s.at(at);
        }

        public float num(String setting) {
            return set(setting).at(at);
        }

        public int pick(String setting) {
            return set(setting).index(at);
        }

        public long salt() {
            return salt;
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

    /** the Swap on of a colour node: how far its colours have swapped, the same for all strokes, which count the same hits */
    static final class Swap {

        private final String on;
        private boolean begun;
        /** 0 as they were, 1 swapped */
        float at;

        Swap(String choice) {
            on = AlcLab.swapSource(choice);
        }

        boolean on() {
            return on != null;
        }

        /** a frame on: has it moved? */
        boolean moved(AlcGraphRun run, float fade) {
            float was = at;
            if (on != null) {
                at = AlcLab.swap(at, run.music.hits(on), run.dt, begun ? fade : 0);
                begun = true;
            }
            return at != was;
        }
    }

    static final class Alternate extends Col {

        private Swap swap;

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            swap = new Swap(g.choice(n, "swap"));
            live = swap.on();
            plain = g.into(n.id, "every") == null && Math.round(g.num(n, "every")) < 1 && plain();
        }

        @Override
        void advance() {
            if (swap.moved(run, set("fade").at(run.mid))) {
                own = run.change();
            }
            super.advance();
        }

        @Override
        Color calc(At p) {
            int e = Math.round(set("every").at(p));
            boolean first = (e < 1 ? 0 : p.k / e) % 2 == 0;
            if (swap.at <= 0 || swap.at >= 1) {
                return set(first == swap.at <= 0 ? "c1" : "c2").colour(p);
            }
            return AlcLab.mix(set(first ? "c1" : "c2").colour(p), set(first ? "c2" : "c1").colour(p), swap.at);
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

        /** does it fill: close its loop, or tap? */
        private boolean fills;

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            fills = !"draw".equals(g.choice(n, "fill"));
        }

        @Override
        void make() {
            AlcGraphParts.Ink k = run.ink;
            Path a = run.line()[0];
            if (fills && !like && k.region != null) {
                if (k.tapped) {
                    float[][] o = AlcAreaFill.outline(k.region, 5);
                    a = new Path(o[0].length, o[0], o[1], null, new int[o[0].length], 0);
                    a.area = k.region;
                } else {
                    int n = a.n;
                    float[] x = Arrays.copyOf(a.xs, n + 1), y = Arrays.copyOf(a.ys, n + 1);
                    int[] from = Arrays.copyOf(a.ink, n + 1);
                    x[n] = x[0];
                    y[n] = y[0];
                    a = new Path(n + 1, x, y, null, from, 0);
                }
            }
            paths = new Path[]{a};
        }
    }

    /** what a line goes round (null: hardly anything) */
    static java.awt.geom.Area area(Path a) {
        return a.area != null ? a.area : AlcAreaFill.loop(a.xs, a.ys, a.n, LEAST);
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
                p.u = like ? a.n < 2 ? 0.5f : i / (a.n - 1f) : p.u;
                f[i] = v.at(p);
            }
            return f;
        }

        static Path moved(Path a, float[][] to) {
            return new Path(a.n, to[0], to[1], a.thin, a.ink, a.id).as(a);
        }
    }

    static final class Wave extends Bend {

        @Override
        Path bend(Path a) {
            if (like && a.off != null && in.get("a").op instanceof Jitter) {   // a slider brush shakes and swings the same line
                return moved(a, AlcLab.modifyPath(a.base.xs, a.base.ys, a.n, 0, a.off, along(set("wave"), a), set("wavelength").at(mid), seed(a.id)));
            }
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
            float[] off = along(set("jitter"), a);
            float bumps = set("bumps").at(mid), loops = set("loops").at(mid) / 100;
            Path to = moved(a, bumps == 24 * run.ink.scale && loops == 0 ? AlcLab.modifyPath(a.xs, a.ys, a.n, 0, off, new float[a.n], 80, seed(a.id)) : shaken(a, off, bumps, loops, seed(a.id)));
            to.base = like ? a : null;
            to.off = like ? off : null;
            return to;
        }
    }

    /** a line shaken sideways, and by a share of that along itself, every so many px */
    private static float[][] shaken(Path a, float[] off, float bumps, float loops, long seed) {
        float[] x = a.xs.clone(), y = a.ys.clone();
        for (int i = 0; i < a.n; i++) {
            int j = Math.min(i + 1, a.n - 1), k = Math.max(0, i - 1);
            float dx = a.xs[j] - a.xs[k], dy = a.ys[j] - a.ys[k], d = (float) Math.sqrt(dx * dx + dy * dy);
            if (off[i] == 0 || d == 0) {
                continue;
            }
            double at = a.u[i] * a.len / Math.max(1, bumps), side = off[i] * round(seed, at), on = loops > 0 ? off[i] * loops * round(seed + 7919, at) : 0;
            x[i] += (float) ((dx * on - dy * side) / d);
            y[i] += (float) ((dy * on + dx * side) / d);
        }
        return new float[][]{x, y};
    }

    /** -1..1, by chance, in round bends: what a curve through a random place at every whole number does */
    private static double round(long seed, double x) {
        long k = (long) Math.floor(x);
        double t = x - k;
        return 0.5 * (1 - t) * (1 - t) * AlcLab.hash(seed, k) + (0.5 + t * (1 - t)) * AlcLab.hash(seed, k + 1) + 0.5 * t * t * AlcLab.hash(seed, k + 2);
    }

    static final class Taper extends Bend {

        @Override
        Path bend(Path a) {
            if (like) {
                Path to = moved(a, new float[][]{a.xs, a.ys});
                to.taper = set("taper").at(mid);
                return to;
            }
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
            Path b = a;
            float[] off;
            if (like && a.off != null && in.get("a").op instanceof Push) {   // a slider brush adds its pushes up, across the same line
                b = a.base;
                off = off(b);
                for (int i = 0; i < a.n; i++) {
                    off[i] += a.off[i];
                }
            } else {
                off = off(a);
            }
            float[] x = b.xs.clone(), y = b.ys.clone();
            AlcPathShape.across(x, y, a.n, off);
            Path to = moved(a, new float[][]{x, y});
            to.base = like ? b : null;
            to.off = like ? off : null;
            return to;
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
            float amp = set(comb ? "comb" : "scope").at(mid) * (like ? 1 : run.reaction / 100f);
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

    static class Along extends Op {

        @Override
        void make() {
            int max = (int) (AlcGraphRun.MAX_MARKS * run.longest);
            Val spacing = set("spacing");
            Gather g = new Gather();
            At p = new At();
            if (like) {
                likeSliders(flowed(), max, g, p);
                return;
            }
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

        /** as a slider brush places its marks along its one line */
        private void likeSliders(Path[] from, int max, Gather g, At p) {
            for (Path a : from) {
                if (a.n < 1) {
                    continue;
                }
                a.middle(p);
                float[] arc = AlcLab.arc(a.xs, a.ys, a.n), where = new float[Math.max(1, max - g.n)];
                int c = AlcLab.marks(a.xs, a.ys, a.n, set("spacing").at(p), where, max - g.n);
                for (int j = 0; j < c; j++) {
                    float[] q = AlcLab.at(a.xs, a.ys, arc, a.n, where[j]);
                    p.x = q[0];
                    p.y = q[1];
                    p.angle = q[2];
                    p.u = a.len <= 0 ? 0.5f : where[j] / a.len;
                    p.ink = a.ink[Math.round(p.u * (a.n - 1))];
                    p.id = AlcGraphParts.mix(a.id + salt, j);
                    g.add(p, a.thin == null ? 1 : a.thin[Math.round(p.u * (a.n - 1))]);
                }
                trimmed = g.n >= max ? max : 0;
            }
            points = g.done();
            points.rows = true;
            points.taper = from.length == 0 ? 0 : from[0].taper;
        }
    }

    /** Points in an area: rows across it, on a grid fixed to the canvas so areas side by side line up */
    static final class InArea extends Along {

        @Override
        void make() {
            if (like) {
                if (run.ink.region == null) {
                    super.make();   // still a line: a slider brush fills when the pen lifts
                } else {
                    likeSliders(run.ink.region);
                }
                return;
            }
            boolean trim = "trimmed".equals(set("trim").choice(run.mid));
            java.awt.geom.Area all = trim ? new java.awt.geom.Area() : null;
            int max = (int) (AlcGraphRun.MAX_MARKS * run.longest);
            Gather g = new Gather();
            At p = new At();
            points = AlcGraphParts.NO_POINTS;
            for (Path a : flowed()) {
                java.awt.geom.Area region = area(a);
                if (region == null) {
                    continue;
                }
                if (trim) {
                    all.add(region);
                }
                a.middle(p);
                float apart = set("rows").at(p);
                double th = Math.toRadians(set("angle").at(p));
                float spacing = Math.max(1, set("spacing").at(p)), cos = (float) Math.cos(th), sin = (float) Math.sin(th);
                apart = apart > 0 ? Math.max(1, apart) : spacing;
                float[] ext = AlcAreaFill.extent(region, Math.toDegrees(th));
                float across = Math.max(1e-3f, ext[1] - ext[0]);
                long seed = seed(a.id);
                for (float[][] row : AlcAreaFill.rows(region, Math.toDegrees(th), apart, 1e6f)) {
                    int e = row[0].length - 1;
                    float x0 = row[0][0], y0 = row[1][0], u0 = x0 * cos + y0 * sin, u1 = row[0][e] * cos + row[1][e] * sin, v = -x0 * sin + y0 * cos;
                    long line = Math.round((v / apart) - 0.5);
                    float shift = Math.floorMod(line, 2L) * spacing / 2;
                    for (long k = (long) Math.ceil((u0 - shift) / spacing); k * spacing + shift <= u1; k++) {
                        if (g.n >= max) {
                            trimmed = max;
                            points = g.done();
                            points.clip = trim ? new AlcAreaFill.Region(all) : null;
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
            points.clip = trim && !all.isEmpty() ? new AlcAreaFill.Region(all) : null;
        }

        /** as a slider brush lays its marks over a loop or a tap */
        private void likeSliders(java.awt.geom.Area region) {
            int max = 6000;
            Gather g = new Gather();
            At p = new At();
            pathsIn()[0].middle(p);
            p.u = 0.5f;
            float angle = set("angle").at(p), spacing = Math.max(0.5f, set("spacing").at(p)), apart = Math.max(4, set("rows").at(p) / run.ink.scale);
            double th = Math.toRadians(angle), estimate = AlcAreaFill.size(region) / (spacing * apart);
            if (estimate > max) {   // spread out evenly, not only part of it filled
                float k = (float) Math.sqrt(estimate / max);
                spacing *= k;
                apart *= k;
            }
            float cos = (float) Math.cos(th), sin = (float) Math.sin(th);
            float[] ext = AlcAreaFill.extent(region, angle);
            float len = Math.max(1e-3f, ext[1] - ext[0]);
            p.angle = (float) th;
            for (float[][] row : AlcAreaFill.rows(region, angle, apart, 1e6f)) {
                int e = row[0].length - 1;
                float x0 = row[0][0], y0 = row[1][0], x1 = row[0][e], y1 = row[1][e];
                float u0 = x0 * cos + y0 * sin, u1 = x1 * cos + y1 * sin, v = -x0 * sin + y0 * cos;
                float shift = Math.floorMod(Math.round(v / apart), 2) * spacing / 2;
                for (float u = (float) Math.ceil((u0 - shift) / spacing) * spacing + shift; u <= u1 && g.n < max; u += spacing) {
                    float t = u1 > u0 ? (u - u0) / (u1 - u0) : 0;
                    p.x = x0 + (x1 - x0) * t;
                    p.y = y0 + (y1 - y0) * t;
                    p.u = Math.max(0, Math.min(1, (u - ext[0]) / len));
                    p.id = AlcGraphParts.mix(salt, g.n);
                    g.add(p, 1);
                }
            }
            trimmed = g.n >= max ? max : 0;
            points = g.done();
            points.clip = new AlcAreaFill.Region(region);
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
            int way = set("throw").index(run.mid);   // any way, along, across
            for (int i = 0; i < a.n; i++) {
                a.at(i, p);
                float r = set("scatter").at(p);
                if (!like) {
                    if (way == 0) {
                        thrown(p, r, seed(0));
                    } else {
                        float f = (float) AlcLab.hash(seed(0) + way, p.id) * r, dx = (float) Math.cos(p.angle), dy = (float) Math.sin(p.angle);
                        p.x += way == 1 ? dx * Math.abs(f) : -dy * f;
                        p.y += way == 1 ? dy * Math.abs(f) : dx * f;
                    }
                } else if (r > 0) {
                    p.x += (float) AlcLab.hash(run.ink.seed, p.m * 3 + 1) * r;
                    p.y += (float) AlcLab.hash(run.ink.seed, p.m * 3 + 2) * r;
                }
                x[i] = p.x;
                y[i] = p.y;
            }
            points = new Points(a.n, x, y, a.angle, a.u, a.thin, a.ink, a.id);
            points.clip = a.clip;
            points.taper = a.taper;
            points.alpha = a.alpha;
            points.rows = a.rows;
        }
    }

    // ---------------------------------------------------------------- marks

    static class Lines extends Op {

        /** Fray: how far the swaying has got, seconds of music */
        private float sway;

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            live = set("fray").op != null || set("fray").base > 0;
        }

        @Override
        void advance() {
            super.advance();
            float level = run.music.level();
            if (live && level > 0.02f) {
                sway += Math.min(0.1f, (float) run.dt / 1000) * (0.3f + 2 * level);
                own = stamp = run.change();
            }
        }

        @Override
        void make() {
            Path[] from = flowed();
            List<Path> out = new ArrayList<Path>();
            List<float[]> half = new ArrayList<float[]>();
            Val width = set("width"), gap = set("gap");
            At p = new At();
            int side = 0;
            for (Path a : from) {
                a.middle(p);
                int c = Math.round(set("count").at(p));
                c = like ? Math.max(1, Math.min(8, c)) : c;
                side = Math.max(side, c);
                float fray = set("fray") == null ? 0 : set("fray").at(p), apart = gap.at(p);
                float[] h = new float[a.n], g = new float[a.n];
                for (int i = 0; i < a.n; i++) {
                    a.at(i, p);
                    float thin = a.thin(i);
                    h[i] = width.at(p) / 2 * thin;
                    g[i] = gap.at(p) * thin;
                }
                for (int k = 0; k < c; k++) {
                    if (out.size() >= AlcGraphRun.MAX_PATHS) {
                        trimmed = out.size();
                        break;
                    }
                    float[] x = a.xs.clone(), y = a.ys.clone(), off = new float[a.n];
                    float mid = k - (c - 1) / 2f;
                    if (fray > 0 && c > 1) {   // the strands drift apart and sway, the outer ones most
                        float[][] q = AlcCopies.strand(x, y, a.n, mid * apart, fray, Math.abs(mid) / ((c - 1) / 2f), seed(a.id), k, sway);
                        x = q[0];
                        y = q[1];
                    } else if (like) {
                        float[][] q = AlcLab.offset(x, y, a.n, mid * apart);
                        x = q[0];
                        y = q[1];
                    } else {
                        for (int i = 0; i < a.n; i++) {
                            off[i] = g[i] * mid;
                        }
                        AlcPathShape.across(x, y, a.n, off);
                    }
                    out.add(new Path(a.n, x, y, null, a.ink, AlcGraphParts.mix(a.id + salt, k)));
                    half.add(h);
                }
            }
            Bands b = new Bands(out.toArray(new Path[0]), half.toArray(new float[0][]), null, null, null);
            b.of = side;
            b.spine = from.length == 1 ? from[0] : null;
            marks = b;
        }
    }

    /** Lines across what each path goes round */
    static final class FillLines extends Lines {

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            // (nothing in it sways by itself)
        }

        @Override
        void make() {
            At p = new At();
            if (like) {
                if (run.ink.region == null) {
                    super.make();   // still a line: a slider brush fills when the pen lifts
                    return;
                }
                pathsIn()[0].middle(p);
                p.u = 0.5f;
                int count = Math.max(1, Math.min(8, Math.round(set("count").at(p))));
                float gap = set("gap").at(p), half = Math.max(0.25f, set("width").at(p) / 2), angle = set("angle").at(p);
                float apart = Math.max(Math.max(4, set("rows").at(p) / run.ink.scale), count * Math.abs(gap) + 1);
                GeneralPath[] l = new GeneralPath[count];
                for (int k = 0; k < count; k++) {
                    l[k] = AlcAreaFill.lines(run.ink.region, angle, apart, (k - (count - 1) / 2f) * gap, half);
                }
                Hatch h = new Hatch(l);
                h.region = run.ink.region;
                h.angle = angle;
                h.apart = apart;
                h.gap = gap;
                h.half = half;
                marks = h;
                return;
            }
            List<AlcAreaFill.Line> l = new ArrayList<AlcAreaFill.Line>();
            List<Path> of = new ArrayList<Path>();
            for (Path a : flowed()) {
                java.awt.geom.Area region = area(a);
                if (region == null) {
                    continue;
                }
                a.middle(p);
                int count = Math.max(1, Math.round(set("count").at(p)));
                float half = Math.max(0.1f, set("width").at(p) / 2), gap = set("gap").at(p);
                List<AlcAreaFill.Line> more = AlcAreaFill.wavy(region, set("angle").at(p), Math.max(1, set("rows").at(p)), half, count, gap, set("wave").at(p), Math.max(4, set("wavelength").at(p)));
                for (AlcAreaFill.Line q : more) {
                    if (l.size() >= AlcGraphRun.MAX_PATHS) {
                        trimmed = l.size();
                        break;
                    }
                    l.add(q);
                    of.add(a);
                }
            }
            marks = new Rows(l, of, salt);
        }
    }

    /** Lines across an area as a slider brush has them: a mark is one line of each row */
    static final class Hatch extends Marks {

        private final GeneralPath[] lines;
        java.awt.geom.Area region;
        float angle, apart, gap, half;

        /** stretch k of so many of all its lines */
        GeneralPath stretch(int k, int steps, boolean grain) {
            return AlcAreaFill.stretch(region, angle, apart, lines.length, gap, half, k, steps, grain);
        }

        Hatch(GeneralPath[] lines) {
            this.lines = lines;
        }

        @Override
        int count() {
            return lines.length;
        }

        @Override
        void at(int i, At p) {
            p.u = 0.5f;
            p.line = i;
            p.of = lines.length;
        }

        @Override
        int draw(int i, GeneralPath out) {
            out.append(lines[i], false);
            return points(lines[i]);
        }
    }

    /** Lines across an area: a mark is a row */
    static final class Rows extends Marks {

        private final List<AlcAreaFill.Line> l;
        private final List<Path> of;
        private final long salt;

        Rows(List<AlcAreaFill.Line> l, List<Path> of, long salt) {
            this.l = l;
            this.of = of;
            this.salt = salt;
        }

        @Override
        int count() {
            return l.size();
        }

        @Override
        void at(int i, At p) {
            of.get(i).middle(p);
            AlcAreaFill.Line q = l.get(i);
            p.x = q.x;
            p.y = q.y;
            p.u = q.at;
            p.k = p.m = i;
            p.id = AlcGraphParts.mix(of.get(i).id + salt, q.row);
        }

        @Override
        int draw(int i, GeneralPath out) {
            out.append(l.get(i).path, false);
            return points(l.get(i).path);
        }
    }

    /** Areas filled whole, their colours laid across them; then their outlines */
    static final class Areas extends Marks {

        final List<java.awt.geom.Area> areas = new ArrayList<java.awt.geom.Area>();
        final List<Path> of = new ArrayList<Path>();
        Marks edge;
        float angle;
        /** how many steps the colours take (0: the toolbar's) */
        int steps;

        @Override
        int count() {
            return areas.size() + (edge == null ? 0 : edge.count());
        }

        @Override
        void at(int i, At p) {
            if (i < areas.size()) {
                of.get(i).middle(p);
                p.of = areas.size();
                p.line = i;
            } else {
                edge.at(i - areas.size(), p);
            }
        }

        @Override
        int draw(int i, GeneralPath out) {
            if (i >= areas.size()) {
                return edge.draw(i - areas.size(), out);
            }
            GeneralPath g = new GeneralPath(areas.get(i));
            out.append(g, false);
            return points(g);
        }
    }

    /** Shape: what each line goes round, filled, outlined or both */
    static final class Closed extends Op {

        private boolean line, down;

        @Override
        void begin(AlcGraph g, AlcGraph.Node n) {
            line = "a line".equals(g.choice(n, "under"));
        }

        @Override
        void advance() {
            super.advance();
            if (line && down != run.ink.down) {
                own = stamp = run.change();   // the line fills when the pen lifts
            }
            down = run.ink.down;
        }

        @Override
        void make() {
            boolean blend = "across it".equals(set("blend").choice(run.mid));
            if (like && run.ink.region != null || line && run.ink.down || line && like || blend) {
                Areas l = new Areas();
                l.angle = set("angle").at(run.mid);
                l.steps = like ? 0 : Math.round(set("steps").at(run.mid));
                Path[] from = flowed();
                if (like && run.ink.region != null) {
                    l.areas.add(run.ink.region);
                    l.of.add(from[0]);
                    marks = l;
                    return;
                }
                if (line && (run.ink.down || like)) {
                    marks = ribbons(from, set("width"));
                    return;
                }
                int style = set("style").index(run.mid);
                for (int i = 0; style != 1 && i < from.length; i++) {
                    java.awt.geom.Area a = area(from[i]);
                    if (a != null) {
                        l.areas.add(a);
                        l.of.add(from[i]);
                    }
                }
                closed(from, new ArrayList<Path>(), style == 0);
                l.edge = ((Filled) marks).edge;
                marks = l;
                return;
            }
            closed(flowed(), new ArrayList<Path>(), false);
        }

        private void closed(Path[] from, List<Path> fill, boolean bare) {
            List<Path> edge = new ArrayList<Path>();
            List<float[]> half = new ArrayList<float[]>();
            At p = new At();
            for (Path a : from) {
                if (a.n < 3 || bare) {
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
                        h[i] = set("width").at(p) / 2 * a.thin(i);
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

        final List<Path> fill;
        final Marks edge;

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
                p.of = fill.size();
                p.line = i;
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
            if (a.area != null) {
                GeneralPath g = new GeneralPath(a.area);   // it may have holes
                out.append(g, false);
                return points(g);
            }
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
            marks = new AlcGraphStamp.OnPoints(q) {

                private final At p = new At();

                @Override
                int count() {
                    return q.n;
                }

                @Override
                void at(int i, At into) {
                    q.at(i, into);
                }

                private final GeneralPath one = new GeneralPath();

                @Override
                int draw(int i, GeneralPath out) {
                    if (q.clip == null) {
                        return whole(i, out);
                    }
                    one.reset();
                    return q.cut(one, out, whole(i, one));
                }

                private int whole(int i, GeneralPath out) {
                    q.at(i, p);
                    float s = size.at(p) * q.thin(i), l = stretch.at(p), r = rough.at(p);
                    if (l == 1 && !(r > 0)) {
                        AlcLab.dot(out, p.x, p.y, s / 2);
                    } else {
                        AlcLab.mark(out, AlcLab.circleUnit(), p.x, p.y, s, l, p.angle, r, like ? seed * 31 + layer * 1000003L + p.m : seed + p.id);
                    }
                    return 6;
                }
            };
        }
    }

    static final class Ribbon extends Op {

        @Override
        void make() {
            marks = ribbons(flowed(), set("width"));
        }
    }

    static Bands ribbons(Path[] from, Val width) {
        float[][] half = new float[from.length][];
        At p = new At();
        for (int k = 0; k < from.length; k++) {
            Path a = from[k];
            float[] h = half[k] = new float[a.n];
            for (int i = 0; i < a.n; i++) {
                if (!width.uniform) {
                    a.at(i, p);
                }
                h[i] = width.at(p) / 2 * a.thin(i);
            }
        }
        Bands b = new Bands(from, half, null, null, null);
        b.ribbon = true;
        b.spine = from.length == 1 ? from[0] : null;
        return b;
    }

    /** Filled bands along lines, whole or cut into stretches that overlap by a point */
    static final class Bands extends Marks {

        final Path[] lines;
        final float[][] half;
        /** so many side by side (0: each its own); the one line they all follow (null: more than one); a Ribbon's */
        int of;
        Path spine;
        boolean ribbon;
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
            int l = line == null ? i : line[i];
            Path a = lines[l];
            p.of = Math.max(1, of > 0 ? of : lines.length);
            p.line = l % p.of;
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
            Bands b = new Bands(lines, half, li, fi, la);
            b.of = of;
            return b;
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
            marks = new AlcGraphStamp.OnPoints(q) {

                private final At p = new At();

                @Override
                int count() {
                    return q.n;
                }

                @Override
                void at(int i, At into) {
                    q.at(i, into);
                }

                private final GeneralPath one = new GeneralPath();

                @Override
                int draw(int i, GeneralPath out) {
                    if (q.clip == null) {
                        return whole(i, out);
                    }
                    one.reset();
                    return q.cut(one, out, whole(i, one));
                }

                private int whole(int i, GeneralPath out) {
                    q.at(i, p);
                    float sp = spin.at(p);
                    float a = p.angle + (float) Math.toRadians(turn.at(p) + (sp == 0 ? 0 : sp * AlcLab.hash(seed, like ? p.m * 3 + 3 : p.id)));
                    int u = Math.min(units.size() - 1, shape.index(p));
                    AlcLab.mark(out, units.get(u), p.x, p.y, size.at(p) * q.thin(i), stretch.at(p), a, rough.at(p), like ? seed * 31 + layer * 1000003L + p.m : seed + p.id);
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
            marks = new AlcGraphStamp.OnPoints(q) {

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
                    if (q.clip != null) {
                        one.reset();
                        whole(i, shape, one);
                        q.cut(one, out, 0);
                    } else {
                        whole(i, shape, out);
                    }
                }

                private final GeneralPath one = new GeneralPath();

                private void whole(int i, GeneralPath shape, GeneralPath out) {
                    q.at(i, p);
                    float a = (angle.index(p) == 0 ? p.angle : 0) + (float) Math.toRadians(turn.at(p));
                    AlcLab.mark(out, shape, p.x, p.y, size.at(p) * q.thin(i), 1, a, 0, 0);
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
            if (in.get("c") != null && in.get("c").op instanceof AlcGraphFill && !pieces.isEmpty()) {
                if (look == AlcGraphRun.PLAIN_LOOK) {
                    look = new AlcGraphRun.Look();
                }
                look.texture = null;
                look.fill = ((AlcGraphFill) in.get("c").op).paint(pieces.get(0).alpha, dx, dy);
            }
            for (AlcGraphRun.Piece q : pieces) {
                q.look = look;
                q.fades = !like;
                q.base = q.path;
                if (by != null) {
                    q.path = new GeneralPath(q.path);
                    q.path.transform(by);
                    q.gradient = AlcGraphRamp.moved(q.gradient, dx, dy);
                }
            }
            for (Plug a = in.get("a"); a != null && a.op instanceof AlcGraphLife.Repeat; a = a.op.in.get("a")) {
                AlcCopies.Set copies = ((AlcGraphLife.Repeat) a.op).copies();
                for (AlcGraphRun.Piece q : pieces) {
                    q.path = copies == null ? q.path : AlcCopies.apply(q.path, copies);
                    drawn += copies == null ? 0 : copies.copies * 6L;
                }
            }
        }

        private static final int[] SHADES = {AlcShape.SHADE_FLAT, AlcShape.SHADE_METAL, AlcShape.SHADE_GLASS, AlcShape.SHADE_OIL};

        private void fill() {
            Plug a = in.get("a"), c = in.get("c");
            Marks m = a == null ? null : a.op.marks(a.out);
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
            final Val c1 = set("c1"), opacity = set("opacity");
            Val c2 = set("c2");
            int steps = Math.max(2, run.ink.steps);
            if (m.parts() > 0) {
                At p = run.mid;
                parts(a.op, m, m == was ? had : null, col != null ? col.at(p) : sig != null ? AlcLab.mix(c1.colour(p), c2.colour(p), unit(sig.at(p))) : c1.colour(p), opacity.at(p));
                shown = m;
                return;
            }
            At mid = run.mid;
            AlcGraphRamp ramp = col instanceof AlcGraphRamp ? (AlcGraphRamp) col : null;
            if (ramp != null && ramp.whole(m, like, texture != null && AlcGrain.grey(texture) != null, Math.round(Math.max(0, Math.min(255, opacity.at(mid)))), pieces)) {
                cost = pieces.size();
                return;
            }
            boolean plain = (like || opacity.uniform) && (col != null ? col.plain : sig != null ? sig.uniform && c1.uniform && c2.uniform : c1.uniform);
            int shades = plain && m.vary() > 0 ? m.shades() : 1;   // one colour, varied: shades of it
            if (!plain) {
                m = like && ramp != null && m instanceof Bands ? m : m.cut(steps);
            } else if (shades < 2 && !m.fades() && (m.count() == 0 || m.sheet(m.count() - 1) == 0)) {
                shown = m;
            } else {
                plain = false;
            }
            plain &= !like || !(m instanceof Bands || m instanceof Hatch) || m.count() < 2;   // (lines that overlap show it, each being a shape)
            float width = m.width();
            int n = m.count(), last = -1;
            At p = new At();
            long[] keys = new long[AlcGraphRun.SLOTS];
            for (int i = 0; i < n; i++) {
                int slot = last;
                if (slot < 0 || !plain) {
                    p.of = 0;
                    p.slot = -1;
                    p.m = i;
                    m.at(i, p);
                    p.k = m.row(i);
                    Color k = m.tint(i, colour(col, sig, steps, p));
                    if (shades > 1) {
                        k = shade(k, AlcGraphLife.slot(p.shade, shades) / (shades - 1f), m.vary());
                    }
                    float[] to = like ? null : m.blend(i);
                    int alpha = Math.round(like ? Math.round(Math.max(0, Math.min(255, opacity.at(mid)))) * m.alpha(i) : opacity.at(p) * m.alpha(i));
                    slot = slot(keys, k, alpha, last, like ? p.of > 0 ? p.line + 1 : ramp != null ? ramp.last + 1 : shades > 1 ? AlcGraphLife.slot(p.shade, shades) + 1 : 0 : to != null ? i + 1 : m.sheet(i));
                    if (to != null && !plain) {
                        p.slot = to.length > 4 ? (int) to[4] : p.slot + 1;
                        p.u = p.slots > 1 ? p.slot / (p.slots - 1f) : p.u;
                        Color e = m.tintTo(i, colour(col, sig, steps, p));
                        if (!e.equals(k)) {
                            pieces.get(slot).gradient = new java.awt.GradientPaint(to[0], to[1], k, to[2], to[3], e);
                        }
                    }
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
            if (like && pieces.size() > 1) {   // a slider brush draws its colours in this order, not the one they came up in
                java.util.Collections.sort(pieces, new java.util.Comparator<AlcGraphRun.Piece>() {

                    public int compare(AlcGraphRun.Piece x, AlcGraphRun.Piece y) {
                        return x.order - y.order;
                    }
                });
            }
            for (AlcGraphRun.Piece q : pieces) {
                q.width = like ? width : m.width(q.order);
            }
            AlcGraphParts.Extra x = m.extra();
            if (x != null && pieces.size() < AlcGraphRun.SLOTS) {
                AlcGraphParts.copy(run.mid, p);
                p.u = p.shade = p.k = 0;
                Color k = ramp != null ? ramp.first() : colour(col, sig, steps, p);
                k = shades > 1 ? shade(k, 0, m.vary()) : k;
                AlcGraphRun.Piece q = new AlcGraphRun.Piece();
                q.path = x.path;
                q.colour = AlcLab.mix(k, Color.WHITE, x.white);
                q.alpha = Math.round(Math.round(255 * x.alpha) * opacity.at(run.mid) / 255);
                q.width = x.width;
                pieces.add(q);
            }
        }

        private Color colour(Col col, Sig sig, int steps, At p) {
            return col != null ? col.at(p) : sig == null ? set("c1").colour(p)
                    : AlcLab.mix(set("c1").colour(p), set("c2").colour(p), Math.round(unit(sig.at(p)) * (steps - 1)) / (float) (steps - 1));
        }

        /** a shade of a colour, f 0..1: a little darker or lighter, and a little round the colour wheel (as a slider brush's cells) */
        private static Color shade(Color c, float f, float vary) {
            float[] k = Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), null);
            f = f * 2 - 1;
            return Color.getHSBColor(k[0] + f * vary * 0.04f, Math.max(0, Math.min(1, k[1] - Math.abs(f) * vary * 0.2f)), Math.max(0, Math.min(1, k[2] + f * vary * 0.35f)));
        }

        /** Marks in their own colours: a piece for each part of each set. had: the same marks' pieces, to colour again. The layer's own colour and opacity are the stroke's middle's */
        private void parts(Op from, Marks m, List<AlcGraphRun.Piece> had, Color layer, float opacity) {
            int n = m.count(), k = m.parts();
            for (int s = 0; s < m.sets(); s++) {
                for (int j = 0; j < k; j++) {
                    AlcDrawing.Part part = m.part(j);
                    AlcGraphRun.Piece q = new AlcGraphRun.Piece();
                    q.colour = part.colour == null ? layer : part.colour;
                    q.alpha = Math.round(part.alpha * opacity * m.setAlpha(s) / 255);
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
        private int slot(long[] keys, Color c, int alpha, int last, int order) {
            long key = (long) order << 40 | (long) alpha << 32 | c.getRGB() & 0xffffffffL;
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
                q.order = order;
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
        put("pencurve", AlcGraphPen.PressureCurve.class);
        put("penattack", AlcGraphPen.Attack.class);
        put("dwell", AlcGraphPen.Dwell.class);
        put("strokedirection", AlcGraphPen.StrokeDirection.class);
        put("leandirection", AlcGraphPen.LeanDirection.class);
        put("curve", Curve.class);
        put(AlcNodes.PIN, Pin.class);
        put(AlcNodes.PEN, Pen.class);
        put("number", Number.class);
        put("math", Maths.class);
        put("fall", Fall.class);
        for (String k : AlcNodeChange.all()) {
            put(k, Changed.class);
        }
        put("readcolour", ReadColour.class);
        put("colour", Swatch.class);
        put("mine", Mine.class);
        put("palette", Palette.class);
        put("alternate", Alternate.class);
        put("gradient", Gradient.class);
        put("spectrum", Spectrum.class);
        put("mix", Mix.class);
        put("ramp", AlcGraphRamp.class);
        put("crawl", AlcGraphLife.Crawl.class);
        put("repeat", AlcGraphLife.Repeat.class);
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
        put("hatch", FillLines.class);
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
        put("grow", AlcGraphLife.Grow.class);
        put("vine", AlcGraphVine.class);
        put("roots", AlcGraphRoots.class);
        put("fieldlines", AlcGraphField.FieldLines.class);
        put("dance", AlcGraphField.Dance.class);
        put("topography", AlcGraphLand.class);
        put("lattice", AlcGraphLattice.class);
        put("strokesback", AlcGraphTrail.Back.class);
        put("stretch", AlcGraphTrail.Stretch.class);
        put("march", AlcGraphPulse.March.class);
        put("smallshapes", AlcGraphPulse.Small.class);
        put("turntable", AlcGraphSpin.Turntable.class);
        put("runs", AlcGraphSpin.Runs.class);
        put("cutter", AlcGraphSpin.Cutter.class);
        put("drumhits", AlcGraphStamp.Drums.class);
        put("filestamps", AlcGraphStamp.Shapes.class);
        put("glow", AlcGraphGlow.Glow.class);
        put("calligraphy", AlcGraphScript.Calligraphy.class);
        put("teeth", AlcGraphSound.Teeth.class);
        put("soundwave", AlcGraphSound.Wave.class);
        put("glitter", AlcGraphGlitter.Glitter.class);
        put("stipple", AlcGraphSmoke.Stipple.class);
        put("puffs", AlcGraphSmoke.Puffs.class);
        put("wisps", AlcGraphSmoke.Wisps.class);
        put("burstapart", AlcGraphShatter.Burst.class);
        put("shards", AlcGraphShatter.Shards.class);
        put("livingcells", AlcGraphShatter.Tissue.class);
        put("wash", AlcGraphWash.Wash.class);
        put("mycelium", AlcGraphThreads.class);
        put("crack", AlcGraphCrack.class);
        put("fairylights", AlcGraphLights.class);
        put("moire", AlcGraphMoire.class);
        put("frost", AlcGraphFrost.class);
        put("tiles", AlcGraphTiles.class);
        put("lightning", AlcGraphBolt.class);
        put("silk", AlcGraphSilk.class);
        put("cloud", AlcGraphCloud.class);
        put("circuit", AlcGraphCircuit.class);
        put("twotextures", AlcGraphFill.class);
        put("rolling", AlcGraphInch.Rolling.class);
        put("flowers", AlcGraphBloom.Flowers.class);
        put("drawnline", AlcGraphTrail.Drawn.class);
        put("cells", AlcGraphLife.Cells.class);
        put("contours", AlcGraphLife.Contours.class);
        put("particles", AlcGraphLife.Particles.class);
        put("along", Along.class);
        put("ribbon", Ribbon.class);
        put("rays", AlcGraphPlay.Rays.class);
        put("overshoot", AlcGraphPlay.Overshoot.class);
        put("weave", AlcGraphPlay.Weave.class);
        put("nib", AlcGraphPaint.Nib.class);
        put("orbit", AlcGraphPlay.Orbit.class);
        put("drips", AlcGraphPaint.Drips.class);
        put("spray", AlcGraphPaint.Spray.class);
        put("travel", AlcGraphAlong.Travel.class);
        put("spectrumalong", AlcGraphAlong.Spectrum.class);
        put("feedback", AlcGraphPlay.Feedback.class);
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
