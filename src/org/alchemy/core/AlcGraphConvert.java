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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Kinseam: Convert to Nodes: a slider brush written out as a node brush that draws the same. Every node
 * says which part of the slider brush it was ("set x.like = ..."), so chance falls the same way and
 * numbers are rounded the same way. A brush with a part no node can draw is refused, by that part's name.
 */
public final class AlcGraphConvert {

    /** the new brush, and the variations that couldn't come along (they change which nodes there are) */
    public static final class Result {

        public AlcRecipe recipe;
        public final List<String> left = new ArrayList<String>();
    }

    /** Said with why() when there is a part no node has */
    private static final class Cannot extends RuntimeException {

        Cannot(String part) {
            super(part);
        }
    }

    /** Why this brush can't be converted ("" : it can) */
    public static String why(AlcRecipe r) {
        try {
            convert(r, "x");
            return "";
        } catch (Cannot ex) {
            return ex.getMessage();
        }
    }

    /** What the copy is called: "Name nodes", or the first number after it that is free */
    static String nameFor(String name, List<String> taken) {
        String n = AlcRecipes.safe((name.length() > 50 ? name.substring(0, 50).trim() : name) + " nodes");
        for (int i = 2; ; i++) {
            String s = i == 2 ? n : n + " " + (i - 1);
            boolean free = true;
            for (String t : taken) {
                free &= !t.equalsIgnoreCase(s);   // (one file on Windows and the Mac)
            }
            if (free) {
                return s;
            }
        }
    }

    /** A copy of a slider brush made of nodes. Throws when why() has something to say */
    public static Result convert(AlcRecipe r, String name) {
        if (r.graph != null) {
            throw new Cannot("It is made of nodes already.");
        }
        List<AlcRecipe> all = new ArrayList<AlcRecipe>();
        all.add(r.resolve(null));
        for (AlcRecipe.Variation v : r.variations) {
            all.add(r.resolve(v.name));
        }
        Result out = new Result();
        out.recipe = AlcRecipe.ofGraph(name, new AlcGraphConvert(all.get(0), all).graph());
        out.recipe.toolbar.putAll(all.get(0).toolbar);
        AlcRecipe base = out.recipe.copy();
        for (int i = 1; i < all.size(); i++) {
            AlcRecipe v = all.get(i);
            String called = r.variations.get(i - 1).name;
            AlcRecipe n = null;
            try {
                n = AlcRecipe.ofGraph(name, new AlcGraphConvert(v, all).graph());
                n.toolbar.putAll(v.toolbar);
            } catch (Cannot ex) {
                // it stays behind
            }
            if (n == null || !AlcRecipe.sameLayers(base, n)) {
                out.left.add(called);
            } else {
                out.recipe.putVariation(called, AlcRecipe.diff(base, n));
            }
        }
        return out;
    }

    private final AlcRecipe r;
    /** the brush and its variations: a node any of them needs is there in all */
    private final List<AlcRecipe> all;
    private final AlcGraph g = new AlcGraph();
    /** "source live target" > node; setting > the node that decides it */
    private final Map<String, AlcGraph.Node> sources = new HashMap<String, AlcGraph.Node>(), decided = new HashMap<String, AlcGraph.Node>();
    private int pins;

    private AlcGraphConvert(AlcRecipe r, List<AlcRecipe> all) {
        this.r = r;
        this.all = all;
    }

    // ---------------------------------------------------------------- building

    private AlcGraph.Node add(String type, String like) {
        AlcGraph.Node n = new AlcGraph.Node(g.freshId(type), type, 0, 0);
        n.like = like;
        g.nodes.add(n);
        if (g.nodes.size() > AlcGraph.MAX_NODES) {
            throw new Cannot("It would take more than " + AlcGraph.MAX_NODES + " nodes.");
        }
        return n;
    }

    /** a node after another, in its way */
    private AlcGraph.Node after(AlcGraph.Node from, String type, String like) {
        AlcGraph.Node n = add(type, like);
        wire(from, "o", n, "a");
        return n;
    }

    private void wire(AlcGraph.Node from, String out, AlcGraph.Node to, String in) {
        g.wires.add(new AlcGraph.Wire(from.id, out, to.id, in));
    }

    private void put(AlcGraph.Node n, String key, String value) {
        if (!g.put(n, key, value)) {
            throw new IllegalStateException(n.type + "." + key + " = " + value);
        }
    }

    /** does the brush, or a variation of it, use this setting? */
    private boolean used(String key) {
        for (AlcRecipe q : all) {
            if (q.get(key) != 0 || !q.wiresFor(key).isEmpty() || q.pins.contains(key)) {
                return true;
            }
        }
        return false;
    }

    /** a node's setting, from a slider: where it stands, what is wired to it, and its place in Properties */
    private void set(AlcGraph.Node n, String key, String from) {
        float home = r.get(from);
        boolean pinned = r.pins.contains(from), still = pinned && home == 0 && r.wiresFor(from).isEmpty();
        AlcNodes.Setting s = AlcNodes.get(n.type).setting(key);
        put(n, key, AlcRecipe.num(still ? s.max / 2 : home));   // at 0 a slider has nothing to turn up: it starts at none of half
        AlcGraph.Node v = decided.get(from);
        if (v == null) {
            for (AlcRecipe.Wire w : r.wiresFor(from)) {
                AlcGraph.Node c = curve(w);
                if (v != null) {
                    AlcGraph.Node both = after(v, "math", from);
                    wire(c, "o", both, "b");
                    c = both;
                }
                v = c;
            }
            if (pinned && pins < AlcRecipe.MAX_PINS) {
                AlcGraph.Node p = v == null ? add(AlcNodes.PIN, from) : after(v, AlcNodes.PIN, from);
                p.pin = ++pins;
                put(p, "v", still ? "0" : "1");
                v = p;
            }
            decided.put(from, v);
        }
        if (v != null) {
            wire(v, "o", n, key);
        }
    }

    /** a slider's wire: its source, how fast it falls, and its curve */
    private AlcGraph.Node curve(AlcRecipe.Wire w) {
        AlcNodes.Type t = AlcNodes.get(AlcNodes.sourceId(w.source));
        if (t == null) {
            throw new Cannot("A wire comes from " + w.source + ", which has no node.");
        }
        boolean chance = AlcRecipe.indexOf(AlcLab.CHANCE, w.source) >= 0 || AlcLab.isHit(w.source), pen = AlcLab.isPen(w.source);
        String key = w.source + (pen ? "" : " " + w.live) + (chance ? " " + w.target : "");
        AlcGraph.Node s = sources.get(key);
        if (s == null) {
            s = add(t.id, chance ? w.target : "1");
            if (!pen) {
                put(s, "when", w.live ? "live" : "drawn");
            }
            sources.put(key, s);
        }
        if (w.live && w.decay > 0 && !pen && !chance && AlcRecipe.indexOf(AlcLab.TIME, w.source) < 0) {
            AlcGraph.Node f = sources.get(key + " " + w.decay);
            if (f == null) {
                f = after(s, "fall", "1");
                put(f, "ms", String.valueOf(w.decay));
                sources.put(key + " " + w.decay, f);
            }
            s = f;
        }
        AlcGraph.Node c = after(s, "curve", w.target);
        put(c, "shape", w.shape);
        put(c, "lo", AlcRecipe.num(w.from));
        put(c, "hi", AlcRecipe.num(w.to));
        return c;
    }

    /** every number a node and a slider layer both have, by the same name */
    private void shared(AlcGraph.Node n, String type, String pre) {
        for (AlcNodes.Setting s : AlcNodes.get(n.type).settings) {
            if (s.choices == null && s.colour == null && AlcRecipe.indexOf(AlcRecipe.keysFor(type), s.key) >= 0) {
                set(n, s.key, pre + s.key);
            }
        }
    }

    // ---------------------------------------------------------------- the brush

    private AlcGraph graph() {
        for (AlcRecipe q : all) {
            if (q.fill.length() > 0 && !"off".equals(q.fill)) {
                fills = true;
                if (tool(q, "outline") != 0) {
                    throw new Cannot("It keeps the line you drew on top of its Fill (Outline), and node brushes don't. (Two Pen paths, one that closes the loop, do much the same.)");
                }
            }
        }
        AlcGraph.Node pen = add(AlcNodes.PEN, fills ? "1" : ""), path = pen;
        if (fills) {
            put(pen, "fill", "tap".equals(r.fill) ? AlcNodes.TAP : "loop".equals(r.fill) ? AlcNodes.LOOP : "draw");
            put(pen, "gap", AlcRecipe.num(tool(r, "gap")));
        }
        for (String k : new String[]{"smooth", "jitter", "wave"}) {
            if (used("path." + k)) {
                path = after(path, k, "1");
                set(path, k, "path." + k);
                if ("wave".equals(k)) {
                    set(path, "wavelength", "path.wavelength");
                }
            }
        }
        boolean routed = used("path.grid"), copied = false;
        for (AlcRecipe q : all) {
            routed |= !"free".equals(q.route);
            copied |= AlcRecipe.copies(q) > 0;
        }
        if (routed) {
            path = after(path, "grid", "1");
            set(path, "grid", "path.grid");
            put(path, "route", r.route);
        }
        for (String k : new String[]{"scrawl", "crawl", "scope", "comb", "glitch"}) {
            if (used("path." + k)) {
                path = after(path, k, "1");
                set(path, k, "path." + k);
                if ("crawl".equals(k)) {
                    put(path, "mode", r.crawlMode);
                    set(path, "inch", "path.inch");
                } else if ("glitch".equals(k)) {
                    set(path, "slice", "path.slice");
                }
            }
        }
        AlcGraph.Node thin = null;
        List<AlcGraph.Node> layers = new ArrayList<AlcGraph.Node>();
        for (int i = 0; i < r.layers.length; i++) {
            AlcRecipe.Layer l = r.layers[i];
            String pre = "L" + (i + 1) + ".", like = String.valueOf(i + 1);
            if (AlcRecipe.indexOf(new String[]{"ribbon", "lines", "dots", "stamps"}, l.type) >= 0 && thin == null) {
                thin = path;
                if (used("path.taper")) {
                    thin = after(path, "taper", "1");
                    set(thin, "taper", "path.taper");
                }
            }
            AlcGraph.Node m = marks(l, pre, like, pen, path, thin);
            if (copied) {
                m = after(m, "repeat", "1");
                boolean on = AlcRecipe.copies(r) > 0;
                put(m, "kind", on ? r.copyKind : "kaleido");
                if (on) {
                    set(m, "copies", "path.copies");
                } else {
                    put(m, "copies", "0");
                }
                set(m, "speed", "path.turn");
                for (String k : new String[]{"kickturn", "rowstep", "rowangle", "rowscale"}) {
                    set(m, k, "path." + k);
                }
            }
            AlcGraph.Node y = after(m, AlcNodes.LAYER, like);
            colour(l, pre, like, m, y);
            shared(y, l.type, pre);
            put(y, "shading", l.shading);
            put(y, "texture", l.texture.length() == 0 ? "none" : l.texture);
            layers.add(y);
        }
        AlcGraph.Node b = add(AlcNodes.BRUSH, "1");
        for (int i = 0, k = 1; i < layers.size(); i++) {
            if (r.layers[i].on) {   // one that is switched off is there, but not plugged in
                wire(layers.get(i), "o", b, String.valueOf(k++));
            }
        }
        Map<String, String> as = r.canonical();
        for (AlcNodes.Setting s : AlcNodes.get(AlcNodes.BRUSH).settings) {
            if (s.choices != null) {
                put(b, s.key, as.get(s.key));
            } else {
                set(b, s.key, s.key);
            }
        }
        place();
        return g;
    }

    /** does it, or a variation of it, have its own Fill? */
    private boolean fills;

    /** a fill setting of a brush: its own, or what the toolbar starts with */
    private static float tool(AlcRecipe q, String key) {
        Float f = q.toolbar.get(key);
        return f == null ? AlcRecipe.toolbarRange(key)[2] : f;
    }

    /** the rows of a node that fills */
    private void rows(AlcGraph.Node n) {
        put(n, "angle", AlcRecipe.num(tool(r, "angle")));
        put(n, "rows", AlcRecipe.num(tool(r, "rows")));
    }

    /** a layer's marks, on the path they are made from */
    private AlcGraph.Node marks(AlcRecipe.Layer l, String pre, String like, AlcGraph.Node pen, AlcGraph.Node path, AlcGraph.Node thin) {
        String t = l.type, c = l.colour;
        AlcGraph.Node n;
        if ("dots".equals(t) || "stamps".equals(t)) {
            if ("dots".equals(t) && l.nib.length() > 0) {
                throw new Cannot("Layer " + like + " has a nib you drew, and nodes have no nib.");
            } else if ("stamps".equals(t) && AlcRecipe.indexOf(AlcRecipe.STAMPS, l.shape) < 0) {
                throw new Cannot("Layer " + like + " stamps a file of yours. (The My SVG node can hold it, but colours it another way.)");
            }
            n = after(thin, fills ? "area" : "along", like);
            if (fills) {
                set(n, "spacing", pre + "spacing");
                set(n, "follow", pre + "follow");
                rows(n);
                put(n, "trim", "trimmed");
            } else {
                shared(n, t, pre);
            }
            if (used(pre + "scatter")) {
                n = after(n, "scatter", like);
                shared(n, t, pre);
            }
            n = after(n, t, like);
            if ("stamps".equals(t)) {
                put(n, "shape", l.shape);
            }
        } else if (fills && "lines".equals(t)) {
            if (used(pre + "fray")) {
                throw new Cannot("Layer " + like + "'s Lines have Fray, and Fill lines don't.");
            }
            n = after(thin, "hatch", like);
            rows(n);
        } else if (fills && "ribbon".equals(t)) {
            n = after(thin, "shape", like);
            put(n, "under", "a line");
            put(n, "angle", AlcRecipe.num(tool(r, "angle")));
        } else if ("ribbon".equals(t) || "lines".equals(t)) {
            n = after(thin, t, like);
        } else if ("shape".equals(t)) {
            if (!"fill".equals(l.style)) {
                throw new Cannot("Layer " + like + "'s Shape is not simply filled (" + l.style + "), and a Shape node draws its outline another way.");
            }
            n = after(path, t, like);
            if (fills) {
                put(n, "angle", AlcRecipe.num(tool(r, "angle")));
            }
        } else if ("emit".equals(t)) {
            n = after(pen, "particles", like);
            put(n, "on", l.emitOn);
            put(n, "particle", l.particle);
            put(n, "aim", l.aim);
            if ("stamps".equals(l.particle)) {
                if (AlcRecipe.indexOf(AlcRecipe.STAMPS, l.shape) < 0) {
                    throw new Cannot("Layer " + like + " throws a file of yours, and Particles throws its own shapes.");
                }
                put(n, "shape", l.shape);
            }
            put(n, "by", used(pre + "fade") || "inward".equals(c) ? "age" : "place");
        } else {
            n = after(path, t, like);
            if ("grow".equals(t)) {
                put(n, "form", l.form);
                put(n, "toward", l.toward);
                put(n, "by", "along".equals(c) || "inward".equals(c) || "spectrum".equals(c) ? "along" : "branch");
            } else if (fills) {
                put(n, "fills", "inside");
            }
            if ("grow".equals(t)) {
                // (above)
            } else if ("cells".equals(t)) {
                put(n, "pattern", l.pattern);
                put(n, "style", l.cellStyle);
            } else {
                put(n, "field", l.field);
                put(n, "by", "along".equals(c) || "spectrum".equals(c) ? "along" : "inward".equals(c) ? "inward" : "random".equals(c) ? "by chance" : "line by line");
            }
        }
        shared(n, t, pre);
        return n;
    }

    /** what a layer is coloured with */
    private void colour(AlcRecipe.Layer l, String pre, String like, AlcGraph.Node marks, AlcGraph.Node y) {
        // (from Grow the marks are its other output)
        for (int i = 0; i < g.wires.size(); i++) {
            AlcGraph.Wire w = g.wires.get(i);
            AlcGraph.Node f = g.node(w.from);
            if ("grow".equals(f.type) && "o".equals(w.out)) {
                g.wires.set(i, new AlcGraph.Wire(w.from, "m", w.to, w.in));
            }
        }
        String c = l.colour, t = l.type;
        boolean second = "second".equals(c) || "alt2".equals(c), alt = c.startsWith("alt") && l.alt(0, null) != null;
        List<Color> own = null;
        if (c.startsWith("palette:")) {
            try {
                own = AlcPalettes.colours(c.substring(8));
            } catch (RuntimeException ex) {
                // a name no palette can have: your own colour
            }
            c = own == null || own.isEmpty() ? "mine" : "palette";
        }
        if (l.swapSource() != null && AlcRecipe.indexOf(new String[]{"mine", "second", "alt1", "alt2"}, c) >= 0) {
            AlcGraph.Node n = add("alternate", like);   // the whole layer goes from one to the other
            put(n, "every", "0");
            put(n, "swap", l.swap);
            set(n, "fade", pre + "swapfade");
            wire(n, "o", y, "c");
            for (int i = 0; i < 2; i++) {
                boolean other = second == (i == 0);
                if (alt) {
                    put(n, "c" + (i + 1), AlcGraph.hex(l.alt(other ? 1 : 0, null)));
                } else {
                    wire(yours(other), "o", n, "c" + (i + 1));
                }
            }
            return;
        }
        if (alt) {
            put(y, "c1", AlcGraph.hex(l.alt(second ? 1 : 0, null)));
            return;
        } else if (AlcRecipe.indexOf(new String[]{"mine", "second", "alt1", "alt2"}, c) >= 0) {
            wire(yours(second), "o", y, "c");
            return;
        }
        AlcGraph.Node n = add("ramp", like);
        wire(n, "o", y, "c");
        boolean points = "dots".equals(t) || "stamps".equals(t), line = "ribbon".equals(t) || "lines".equals(t) || "shape".equals(t), lines = "contours".equals(t), flies = "emit".equals(t);
        String by = "random".equals(c) ? "by chance" : "tint".equals(c) ? "by place" : c, from = "own";
        boolean hold = "along".equals(c) || "across".equals(c) || "inward".equals(c) || "spectrum".equals(c);
        if ("palette".equals(c)) {
            if ("random".equals(l.pick) && (lines || flies) || flies) {
                throw new Cannot("Layer " + like + " takes a palette's colours for its " + (flies ? "particles" : "lines") + " in a way no node does.");
            }
            by = "random".equals(l.pick) ? "one by chance" : "in turn";
            from = own == null ? "strip" : "own";
            if (own != null && own.size() == 2) {   // (two colours of a gradient take turns another way)
                own = Arrays.asList(own.get(0), own.get(1), own.get(0), own.get(1));
            }
        } else {
            Color a = new Color(1, 2, 3), b = new Color(1, 2, 4);
            own = AlcLab.stops(l.gradient, a, b);
            if (own.size() == 2 && own.get(0) == a) {
                own = null;
                from = "my two";
            }
            if ("spectrum".equals(c) && (line || points)) {
                from = "rainbow";
                own = null;
                by = points ? "along" : "across";
            } else if ("spectrum".equals(c) || "inward".equals(c) && !line) {
                by = "along";
            }
            if (flies && used(pre + "fade") || lines && !"across".equals(c)) {
                by = "along";
                hold = flies || !"random".equals(c);
            } else if (flies && "tint".equals(c)) {
                by = "by chance";
                hold = true;
            } else if (!line && "across".equals(c) || points && "inward".equals(c)) {
                by = "in turn";   // the first and the last
                hold = false;
                own = own == null ? null : Arrays.asList(own.get(0), own.get(own.size() - 1));
            }
        }
        if (own != null && own.size() > 8) {
            throw new Cannot("Layer " + like + " runs through " + own.size() + " colours, and a Ramp has eight at most.");
        }
        put(n, "from", from);
        put(n, "by", by);
        if (own != null) {
            put(n, "colours", String.valueOf(Math.max(2, own.size())));
            for (int i = 0; i < Math.max(2, own.size()); i++) {
                put(n, "c" + (i + 1), AlcGraph.hex(own.get(Math.min(i, own.size() - 1))));
            }
        }
        if (AlcRecipe.indexOf(new String[]{"along", "across", "inward"}, by) >= 0 && !"spectrum".equals(l.colour)) {
            put(n, "pingpong", l.pingpong);
            if (l.slides()) {
                put(n, "slide", l.slide);
                put(n, "slideway", l.slideWay);
                put(n, "slidesync", l.slideSync);
                set(n, "slidespeed", pre + "slidespeed");
            }
        }
        if (l.swapSource() != null) {
            put(n, "swap", l.swap);
            set(n, "fade", pre + "swapfade");
        }
        if (hold) {
            set(n, "hold", pre + "gradstart");
        }
        if ("by place".equals(by)) {
            set(n, "place", pre + "tint");
        }
    }

    /** the node with your Primary or Secondary colour: one of each serves the whole brush */
    private AlcGraph.Node yours(boolean second) {
        AlcGraph.Node m = sources.get("colour " + second);
        if (m == null) {
            m = add("mine", "");
            put(m, "which", second ? "Secondary" : "Primary");
            sources.put("colour " + second, m);
        }
        return m;
    }

    // ---------------------------------------------------------------- where they stand

    /** Columns from the pen to the Brush, each node a little before the first one it feeds */
    private void place() {
        Map<String, Integer> column = new HashMap<String, Integer>();
        int most = 0;
        for (AlcGraph.Node n : g.nodes) {
            most = Math.max(most, depth(n, column));
        }
        List<List<AlcGraph.Node>> columns = new ArrayList<List<AlcGraph.Node>>();
        for (int i = 0; i <= most; i++) {
            columns.add(new ArrayList<AlcGraph.Node>());
        }
        for (AlcGraph.Node n : g.nodes) {
            columns.get(column.get(n.id)).add(n);
        }
        for (int i = 0; i <= most; i++) {
            float y = 0;
            final Map<AlcGraph.Node, Float> to = new HashMap<AlcGraph.Node, Float>();
            for (AlcGraph.Node n : columns.get(i)) {
                float sum = 0;
                int k = 0;
                for (AlcGraph.Wire w : g.wires) {
                    if (w.from.equals(n.id)) {
                        sum += g.node(w.to).y;
                        k++;
                    }
                }
                to.put(n, k == 0 ? 0 : sum / k);
            }
            java.util.Collections.sort(columns.get(i), new java.util.Comparator<AlcGraph.Node>() {

                public int compare(AlcGraph.Node a, AlcGraph.Node b) {
                    return Float.compare(to.get(a), to.get(b));
                }
            });
            y = Float.NEGATIVE_INFINITY;
            for (AlcGraph.Node n : columns.get(i)) {
                n.x = (most - i) * 236;
                n.y = Math.round(Math.max(y, to.get(n)));
                y = n.y + height(n) + 24;
            }
        }
    }

    /** how many wires it is from the end, the long way */
    private int depth(AlcGraph.Node n, Map<String, Integer> known) {
        Integer d = known.get(n.id);
        if (d == null) {
            d = 0;
            for (AlcGraph.Wire w : g.wires) {
                if (w.from.equals(n.id)) {
                    d = Math.max(d, 1 + depth(g.node(w.to), known));
                }
            }
            known.put(n.id, d);
        }
        return d;
    }

    /** about how tall its box is */
    private float height(AlcGraph.Node n) {
        AlcNodes.Type t = AlcNodes.get(n.type);
        int rows = Math.max(t.in.size(), t.out.size());
        List<String> folded = new ArrayList<String>();
        for (AlcNodes.Setting s : t.settings) {
            if (s.section != null) {
                rows += folded.contains(s.section) ? 0 : 1;
                folded.add(s.section);
                rows += g.into(n.id, s.key) != null ? 1 : 0;
            } else {
                rows += AlcNodes.shown(g, n, s) ? 1 : 0;
            }
        }
        return AlcNodeBox.TITLE + rows * AlcNodeBox.ROW + 16;
    }
}
