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
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.geom.GeneralPath;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Kinseam: a node brush at work on one stroke. The nodes that reach the Brush are put in order once.
 * Each frame, advance() works out the signals and notes which nodes something new reaches (a stamp:
 * the time, in changes, of the newest thing it depends on); layout() then works out only those nodes
 * again. Everything else keeps what it made.
 */
public final class AlcGraphRun {

    /** pieces a layer may have: marks of one colour and opacity are one piece */
    public static final int SLOTS = 64;
    static final int MAX_MARKS = 1500, MAX_PATHS = 2000, MAX_POINTS = 60000;
    /** a live value that moved less than this isn't worth a redraw (as BrushLab.SHOWN_TOLERANCE) */
    static final float TOLERANCE = 0.002f;
    /** how long a count must stay a whole step away before it follows, without a kick */
    static final double SETTLE_MS = 120;

    /** One shape of the finished stroke */
    public static final class Piece {

        /** which layer, 0 the back one */
        public int layer;
        public GeneralPath path;
        public Color colour;
        public int alpha;
        /** an outline this wide (NaN: filled) */
        public float width = Float.NaN;
        public GradientPaint gradient;
        /** does its gradient fade with its opacity? (a slider brush's doesn't, and looks that way) */
        boolean fades;

        /** its gradient as the canvas wants it: its colours as solid as it is */
        public GradientPaint paint() {
            if (gradient == null || !fades || alpha >= 255) {
                return gradient;
            }
            Color a = gradient.getColor1(), b = gradient.getColor2();
            return new GradientPaint(gradient.getPoint1(), new Color(a.getRed(), a.getGreen(), a.getBlue(), alpha), gradient.getPoint2(), new Color(b.getRed(), b.getGreen(), b.getBlue(), alpha * b.getAlpha() / 255));
        }
        /** where it goes among its layer's pieces */
        int order;
        /** its layer's shading and texture */
        public Look look = PLAIN_LOOK;
        /** the path before its layer was moved */
        GeneralPath base;

        /** would the same shape on the canvas do? */
        public boolean same(Piece o) {
            return o != null && path == o.path && alpha == o.alpha && gradient == o.gradient && Float.compare(width, o.width) == 0 && colour.equals(o.colour) && look.same(o.look);
        }

        /** Drawn small, without the graphics card's shading */
        void paint(Graphics2D g) {
            if (path == null || colour == null || alpha <= 0) {
                return;
            }
            Color c = new Color(colour.getRed(), colour.getGreen(), colour.getBlue(), Math.min(255, alpha));
            java.awt.Paint p = look.fill != null ? look.fill : look.texture == null ? null : AlcGrain.paint(look.texture, colour, alpha, look.strength, look.grain, look.grainX, look.grainY);
            g.setPaint(p != null ? p : gradient != null ? gradient : c);
            java.awt.Composite was = g.getComposite();
            if (p == null && gradient != null && alpha < 255) {
                g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, alpha / 255f));
            }
            if (Float.isNaN(width)) {
                g.fill(path);
            } else {
                g.setStroke(new java.awt.BasicStroke(width, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
                g.draw(path);
            }
            g.setComposite(was);
        }
    }

    static final Look PLAIN_LOOK = new Look();

    /** Freeze: a finished shape keeps the pictures it is painted with as they are now */
    public static void keep(AlcShape s) {
        AlcGraphFill.keep(s);
    }

    /** How a layer's shapes are shaded and textured (as AlcShape has them) */
    public static final class Look {

        public int shading = AlcShape.SHADE_FLAT;
        public float depth = 0.5f, travel, strength, grain = 100, grainX, grainY;
        /** null: none */
        public String texture;
        /** what a Two textures node paints it with, in place of its colour (null: none) */
        public java.awt.Paint fill;

        boolean same(Look o) {
            return this == o || fill == o.fill && shading == o.shading && depth == o.depth && travel == o.travel && strength == o.strength && grain == o.grain && grainX == o.grainX && grainY == o.grainY
                    && (texture == null ? o.texture == null : texture.equals(o.texture));
        }
    }

    final AlcGraphParts.Ink ink;
    final AlcGraphPins pins;
    final long longest = Math.max(1, AlcPerfGuard.get().getLongestStroke());
    private final List<AlcGraphNodes.Op> ops = new ArrayList<AlcGraphNodes.Op>();
    private final List<AlcGraphNodes.Op> layers = new ArrayList<AlcGraphNodes.Op>();
    private final Map<String, AlcGraphNodes.Op> byId = new HashMap<String, AlcGraphNodes.Op>();
    /** the Brush node's id: it has no Op */
    final String brush;
    /** the first so many of ops reach the Brush */
    private final int inBrush;
    /** counts changes; what a stamp is taken from */
    private long clock;
    private long laid = -1;
    private int inkN = -1, pinVersion = -1;
    private boolean lives;
    private List<Piece> shown = new ArrayList<Piece>();

    // this frame's
    long now, inkStamp, reactionStamp, flowStamp;
    private long moved;
    private java.awt.geom.Area region;
    private AlcGraphParts.Path[] line;
    double dt;
    int reaction = -1;
    boolean kicked, pinned;
    /** did a node with a life of its own move on this frame? */
    boolean grew;
    private long kicks = Long.MIN_VALUE;
    AlcGraphParts.Music music;
    /** the middle of the stroke */
    final AlcGraphParts.At mid = new AlcGraphParts.At();
    /** the Brush node's own settings (null: it has none) */
    private AlcGraphNodes.Op end;
    private final AlcGraphParts.At at = new AlcGraphParts.At();

    public AlcGraphRun(AlcGraph g, AlcGraphParts.Ink ink, AlcGraphPins pins) {
        this(g, ink, pins, Collections.<String>emptyList());
    }

    /** also: nodes to work out even if they don't reach the Brush, for their previews */
    AlcGraphRun(AlcGraph g, AlcGraphParts.Ink ink, AlcGraphPins pins, Collection<String> also) {
        this.ink = ink;
        this.pins = pins;
        // the wire into each socket, looked up once
        Map<String, AlcGraph.Wire> into = new HashMap<String, AlcGraph.Wire>();
        for (AlcGraph.Wire w : g.wires) {
            if (w.broken == null) {
                into.put(w.to + "." + w.in, w);
            }
        }
        for (AlcGraph.Wire w : g.layers()) {
            if (w.broken == null) {
                layers.add(add(g, g.node(w.from), into));
            }
        }
        if (g.brush() != null) {
            end = add(g, g.brush(), into);
            byId.remove(g.brush().id);
            ops.remove(end);
        }
        inBrush = ops.size();
        brush = g.brush() == null ? null : g.brush().id;
        for (String id : also) {
            AlcGraph.Node n = g.node(id);
            if (n != null && AlcNodes.get(n.type) != null && !AlcNodes.BRUSH.equals(n.type)) {
                add(g, n, into);
            }
        }
        for (AlcGraphNodes.Op o : layers) {
            lives |= o.moves;
        }
        for (AlcGraphNodes.Op o : ops.subList(inBrush, ops.size())) {   // a preview's
            lives |= o.moves;
        }
        lives |= end != null && end.moves;
    }

    /** One of the Brush's own settings at a point of the ink, with what is plugged into it */
    public float value(String key, int i) {
        AlcGraphNodes.Val v = end.set(key);
        if (inkN < 1 || v.op == null) {
            return v.s.length ? v.base * ink.scale : v.base;
        }
        i = Math.max(0, Math.min(ink.n - 1, i));
        at.x = ink.xs[i];
        at.y = ink.ys[i];
        at.ink = i;
        at.u = ink.n < 2 ? 0.5f : i / (ink.n - 1f);
        float f = v.at(at);
        return Float.isNaN(f) ? 0 : f;
    }

    /** Is it part of the land that Topography strokes share? */
    public boolean lands() {
        for (AlcGraphNodes.Op o : ops) {
            if (o instanceof AlcGraphLand) {
                return true;
            }
        }
        return false;
    }

    /** Does a layer breathe the canvas fluid? */
    public boolean pulses() {
        for (AlcGraphNodes.Op o : layers) {
            AlcGraphNodes.Val v = o.set("pulse");
            if (v != null && (v.op != null || v.base != 0)) {
                return true;
            }
        }
        return false;
    }

    /** A layer's Pulse (or its Reach) now */
    public float pulse(int layer, boolean reach) {
        AlcGraphNodes.Val v = inkN < 1 || layer >= layers.size() ? null : layers.get(layer).set(reach ? "reach" : "pulse");
        float f = v == null ? 0 : v.at(mid);
        return Float.isNaN(f) ? 0 : f;
    }

    /** Half of the widest marks a Flow moves, px: how far their edge is from the line */
    public float inkHalf() {
        float h = 0;
        for (int i = 0; i < inBrush; i++) {
            AlcGraphNodes.Op o = ops.get(i);
            h = Math.max(h, o.failed != null ? 0 : o.half());
        }
        return h;
    }

    /** A node, after the ones it needs */
    private AlcGraphNodes.Op add(AlcGraph g, AlcGraph.Node n, Map<String, AlcGraph.Wire> into) {
        AlcGraphNodes.Op o = byId.get(n.id);
        if (o != null) {
            return o;
        }
        AlcNodes.Type t = AlcNodes.get(n.type);
        AlcGraphNodes.Maker m = AlcGraphNodes.MAKERS.get(n.type);
        o = m == null ? new AlcGraphNodes.Op() : m.make();
        for (AlcNodes.Socket s : t.in) {
            AlcGraph.Wire w = into.get(n.id + "." + s.id);
            if (w != null) {
                AlcGraphNodes.Op f = add(g, g.node(w.from), into);
                f.bent |= "Paths".equals(t.group);
                o.in.put(s.id, new AlcGraphNodes.Plug(f, w.out));
            }
        }
        for (AlcNodes.Setting s : t.settings) {
            AlcGraph.Wire w = into.get(n.id + "." + s.key);
            o.settings.put(s.key, new AlcGraphNodes.Val(this, g, n, t, s, w == null ? null : add(g, g.node(w.from), into)));
        }
        try {
            o.start(this, g, n);
        } catch (RuntimeException ex) {
            o.fail(ex);   // one node that can't start never stops the pen
        }
        ops.add(o);
        byId.put(n.id, o);
        return o;
    }

    /** The sources a brush needs kept as each point is drawn (Ink.drawn) */
    public static Set<String> drawnSources(AlcGraph g) {
        Set<String> l = new TreeSet<String>();
        for (AlcGraph.Node n : g.nodes) {
            String s = AlcNodes.source(n.type);
            if (s != null && !AlcLab.isPen(s) && AlcRecipe.indexOf(AlcLab.CHANCE, s) < 0 && AlcRecipe.indexOf(AlcLab.TIME, s) < 0
                    && "drawn".equals(g.choice(n, "when"))) {
                l.add(s);
            }
            for (int d = 0; "drumhits".equals(n.type) && d < 3; d++) {
                l.add(AlcGraphStamp.HITS[d]);
            }
            for (String e : "calligraphy".equals(n.type) ? AlcGraphScript.EDGES : new String[0]) {
                l.add(e);
            }
        }
        return l;
    }

    /** before a pin's id: where its slider stood, in Ink.drawn */
    static final String PIN = "pin ";

    /** The pins a brush needs kept as each point is drawn, by their place in Ink.drawn, and where the brush has them */
    public static Map<String, Float> drawnPins(AlcGraph g) {
        Map<String, Float> l = new java.util.TreeMap<String, Float>();
        for (AlcGraph.Node n : g.nodes) {
            if (AlcNodes.PIN.equals(n.type) && "drawn".equals(g.choice(n, "affects"))) {
                l.put(PIN + n.id, g.num(n, "v"));
            }
        }
        return l;
    }

    /** Where one of them stands now. was: the point before's (NaN: none). It gets there over a few points, so the line has no step in it */
    public static float drawnPin(AlcGraphPins pins, Map<String, Float> l, String pin, float was) {
        String id = pin.substring(PIN.length());
        float to = AlcLiving.turned(id, pins.value(id, l.get(pin)));
        return Float.isNaN(was) || Math.abs(to - was) < 0.002f ? to : was + (to - was) * 0.15f;
    }

    long change() {
        return ++clock;
    }

    /** how much of its lines the stroke keeps while frames come late (AlcLabPace.Ease), 1: all */
    private float ease = 1;
    long easeStamp;

    public float ease() {
        return ease;
    }

    public void ease(float e) {
        if (e != ease) {
            ease = e;
            easeStamp = change();
        }
    }

    /** does it have nodes that can do with fewer lines? */
    public boolean canEase() {
        for (int i = 0; i < inBrush; i++) {
            if (ops.get(i).detail != null) {
                return true;
            }
        }
        return false;
    }

    /** A frame: take in the music, the pen and the pins. dtMs since the last; reaction 0..200 (the toolbar's) */
    public void advance(double dtMs, AlcGraphParts.Music m, long now, int reaction) {
        music = m;
        grew = false;
        this.now = now;
        dt = Math.max(0, dtMs);
        long k = m.hits("Kick random");
        kicked = kicks != Long.MIN_VALUE && k != kicks;
        kicks = k;
        if (reaction != this.reaction) {
            this.reaction = reaction;
            reactionStamp = change();
        }
        if (ink.n != inkN || ink.region != region) {
            inkN = ink.n;
            region = ink.region;
            line = null;
            inkStamp = change();
            if (inkN > 0) {
                int i = inkN / 2;
                mid.x = ink.xs[i];
                mid.y = ink.ys[i];
                mid.ink = i;
                mid.u = 0.5f;
            }
        }
        if (ink.down) {
            ink.held = now - ink.born;
        }
        if (ink.moved != moved) {
            moved = ink.moved;
            flowStamp = change();
        }
        int v = pins.version();
        pinned = v != pinVersion;
        pinVersion = v;
        if (inkN < 1) {
            return;
        }
        for (AlcGraphNodes.Op o : ops) {
            try {
                o.advance();
            } catch (RuntimeException ex) {
                o.fail(ex);
            }
        }
        if (end != null) {
            end.advance();
        }
    }

    /** The line as it was drawn, before any node */
    AlcGraphParts.Path[] line() {
        if (line == null) {
            int[] from = new int[ink.n];
            for (int i = 0; i < ink.n; i++) {
                from[i] = i;
            }
            line = new AlcGraphParts.Path[]{new AlcGraphParts.Path(ink.n, java.util.Arrays.copyOf(ink.xs, ink.n), java.util.Arrays.copyOf(ink.ys, ink.n), null, from, 0)};
        }
        return line;
    }

    /** the newest change that reaches the Brush */
    long brushStamp() {
        long s = inkStamp;
        for (AlcGraphNodes.Op o : layers) {
            s = Math.max(s, o.stamp);
        }
        return s;
    }

    private long newest() {
        long s = brushStamp();
        for (int i = inBrush; i < ops.size(); i++) {
            s = Math.max(s, ops.get(i).stamp);
        }
        return s;
    }

    /** How many layers reach the Brush */
    int layers() {
        return layers.size();
    }

    /** The shapes layout() gave last */
    List<Piece> shown() {
        return shown;
    }

    /** Would layout() draw anything new? */
    public boolean changed() {
        return newest() > laid;
    }

    /** Did something grow, fly or flash this frame? Then it is worth drawing again even under the pen */
    public boolean grew() {
        return grew;
    }

    /** Has the stroke faded away for good, so that it can leave the canvas? */
    public boolean spent() {
        boolean any = false;
        for (int i = 0; i < inBrush; i++) {
            any |= ops.get(i).spent();
        }
        if (!any) {
            return false;
        }
        for (Piece p : shown) {
            if (p.alpha > 0 && p.path != null && p.path.getCurrentPoint() != null) {
                return false;
            }
        }
        return true;
    }

    /** Does anything in it move by itself after the pen lifts? */
    public boolean lives() {
        return lives;
    }

    /** The stroke's shapes, back to front. Shapes that didn't change are the very ones given last time */
    public List<Piece> layout(long now) {
        if (ink.n < 1) {
            return shown = new ArrayList<Piece>();
        }
        long s = newest();
        if (s <= laid) {
            return shown;
        }
        laid = s;
        for (AlcGraphNodes.Op o : ops) {
            o.refresh();
        }
        List<Piece> l = new ArrayList<Piece>();
        for (int i = 0; i < layers.size(); i++) {
            for (Piece p : layers.get(i).pieces) {
                p.layer = i;
                l.add(p);
            }
        }
        return shown = l;
    }

    /** Marks made for the last layout, to share out the frame's time */
    public int cost() {
        int c = 0;
        for (AlcGraphNodes.Op o : ops) {
            c += o.cost;
        }
        return c;
    }

    /** Nodes that hit a limit > the limit */
    public Map<String, Integer> trimmed() {
        Map<String, Integer> m = new LinkedHashMap<String, Integer>();
        for (AlcGraphNodes.Op o : ops) {
            if (o.trimmed > 0) {
                m.put(o.id, o.trimmed);
            }
        }
        return m;
    }

    /** Each node > {nanoseconds it has taken, points it has drawn, times it was worked out} */
    public Map<String, long[]> work() {
        Map<String, long[]> m = new LinkedHashMap<String, long[]>();
        for (AlcGraphNodes.Op o : ops) {
            m.put(o.id, new long[]{o.ns, o.drawn, o.times});
        }
        return m;
    }

    /** A node at work, for the checks and the Lab's little pictures (null: it doesn't reach the Brush) */
    AlcGraphNodes.Op op(String node) {
        return byId.get(node);
    }

    /** Why a node gave nothing, or null */
    public String failed(String node) {
        AlcGraphNodes.Op o = byId.get(node);
        return o == null ? null : o.failed;
    }
}
