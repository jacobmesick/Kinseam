/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - Brush Lab
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A Brush Lab recipe: up to four layers of vector marks along the stroke, path settings, and
 * wires that tie any setting to the pen, the music, time or chance.
 * <p>
 * Saved as a small text file, one setting per line:
 * <pre>
 * name = Neon Rain
 * path.wave = 12
 * layer = lines
 * L1.count = 5
 * wire = L1.width &lt;- Pressure, ease in, 0.2 .. 1.5, ink
 * wire = path.wave &lt;- Bass, straight, 0 .. 2, live, decay 200
 * </pre>
 * Reading never fails: unknown lines are skipped, numbers are clamped, extra layers and wires
 * are dropped.
 */
public final class AlcRecipe {

    public static final int MAX_LAYERS = 4, MAX_WIRES = 4;
    public static final String[] TYPES = {"ribbon", "lines", "dots", "stamps", "shape"};
    /** how a shape layer draws: filled, its outline, both, or the outline while drawing then filled */
    public static final String[] STYLES = {"fill", "outline", "both", "sketch"};
    /** a recipe's own Fill (overrides the toolbar); "" leaves it to the toolbar */
    public static final String[] FILLS = {"off", "loop", "tap"};
    public static final String[] COLOURS = {"mine", "second", "alt1", "alt2", "across", "along", "inward", "spectrum", "tint", "random"};
    public static final String[] STAMPS = {"star", "circle", "triangle", "diamond", "spark", "bar", "square"};
    public static final String[] SHAPES = {"straight", "ease in", "ease out", "smooth", "step", "invert"};
    static final String[] PATH_KEYS = {"smooth", "jitter", "wave", "wavelength", "taper"};

    /** A setting's limits and words */
    public static final class Range {

        public final float min, max, def;
        public final String label, tip;

        Range(float min, float max, float def, String label, String tip) {
            this.min = min;
            this.max = max;
            this.def = def;
            this.label = label;
            this.tip = tip;
        }

        float clamp(float v) {
            return Float.isNaN(v) ? def : Math.max(min, Math.min(max, v));
        }
    }

    private static final Map<String, Range> RANGES = new LinkedHashMap<String, Range>();

    static {
        r("smooth", 0, 100, 0, "Smooth", "Rounds off the wobbles in your hand");
        r("jitter", 0, 40, 0, "Jitter", "Shakes the path off its line, in pixels");
        r("wave", 0, 60, 0, "Wave", "A wave along the stroke: how far it swings, in pixels");
        r("wavelength", 10, 400, 80, "Wave length", "How long one wave is, in pixels");
        r("taper", 0, 100, 0, "Taper", "Thins the start and the end of the stroke");
        r("width", 0.5f, 80, 10, "Width", "How wide the ribbon or each line is");
        r("count", 1, 8, 3, "Lines", "How many lines side by side");
        r("gap", 1, 40, 6, "Gap", "Space between the lines");
        r("spacing", 2, 200, 14, "Spacing", "Space between marks along the stroke");
        r("size", 0.5f, 300, 6, "Size", "How big each mark is");
        r("stretch", 0.2f, 6, 1, "Stretch", "How long each mark is along the stroke, times its size (1: as long as wide)");
        r("rough", 0, 100, 0, "Rough", "A ragged edge on each mark, different every time");
        r("scatter", 0, 300, 0, "Scatter", "Throws marks off the line, in pixels");
        r("spin", 0, 360, 0, "Spin", "Turns each mark by up to this many degrees");
        r("tint", 0, 100, 0, "Tint", "Where the colour sits between your first colour (0) and second colour (100)");
        r("gradstart", 0, 100, 0, "Gradient start", "Where the gradient starts along the stroke, in percent: before it the first colour "
                + "holds, after it the colour blends to the last by the end. Wire it Live and the blend sweeps with the music");
        r("opacity", 0, 255, 255, "Opacity", "How solid the layer is");
        r("movex", -400, 400, 0, "Move X", "Moves the layer right (left if negative) of the stroke, in pixels. "
                + "Wire it Live (say Wave 1 bar, -1 .. 1) and it sways with the music");
        r("movey", -400, 400, 0, "Move Y", "Moves the layer down (up if negative) from the stroke, in pixels. "
                + "Wire it Live and it bounces with the music");
        r("grain", 10, 400, 100, "Grain size", "How big the texture's grain is, in percent (100: it repeats every 256 px)");
        r("grainx", -400, 400, 0, "Grain X", "Slides the texture right (left if negative) inside the layer, in pixels; "
                + "the layer stays put. Wire it Live to make the grain drift");
        r("grainy", -400, 400, 0, "Grain Y", "Slides the texture down (up if negative) inside the layer, in pixels; "
                + "the layer stays put. Wire it Live to make the grain drift");
        r("strength", 0, 100, 100, "Strength", "How much the grain shows: 0 none, 100 its dark parts fully clear");
    }

    private static void r(String key, float min, float max, float def, String label, String tip) {
        RANGES.put(key, new Range(min, max, def, label, tip));
    }

    /** A setting's limits, by key (path.wave, L2.size) or bare name (wave, size) */
    public static Range range(String key) {
        return RANGES.get(base(key));
    }

    static String base(String key) {
        int dot = key.indexOf('.');
        return dot < 0 ? key : key.substring(dot + 1);
    }

    /** The settings a path or a layer type has, as bare names ("path" for the path) */
    public static String[] keysFor(String type) {
        if ("path".equals(type)) {
            return PATH_KEYS.clone();
        } else if ("lines".equals(type)) {
            return new String[]{"count", "gap", "width", "tint", "gradstart", "opacity", "movex", "movey", "grain", "strength", "grainx", "grainy"};
        } else if ("dots".equals(type)) {
            return new String[]{"spacing", "size", "stretch", "rough", "scatter", "tint", "gradstart", "opacity", "movex", "movey", "grain", "strength", "grainx", "grainy"};
        } else if ("stamps".equals(type)) {
            return new String[]{"spacing", "size", "stretch", "rough", "scatter", "spin", "tint", "gradstart", "opacity", "movex", "movey", "grain", "strength", "grainx", "grainy"};
        }
        // ribbon and shape (a shape's width is its outline's)
        return new String[]{"width", "tint", "gradstart", "opacity", "movex", "movey", "grain", "strength", "grainx", "grainy"};
    }

    /** One layer of marks */
    public static final class Layer {

        public String type = "ribbon", colour = "mine", shape = "star";
        /** the colours the colour rule runs through: "" = your two colours, else a palette's name */
        public String gradient = "";
        /** Colour alternate 1 and 2: the layer's own two colours, "#rrggbb,#rrggbb" ("" = your two) */
        public String alts = "";
        private String altsRead;
        private java.awt.Color[] altsCache;

        /** Colour alternate 1 (which 0) or 2 (which 1), or the fallback when the layer has none */
        public java.awt.Color alt(int which, java.awt.Color fallback) {
            String a = alts;
            if (!a.equals(altsRead)) {
                altsCache = altColours(a);
                altsRead = a;
            }
            java.awt.Color[] c = altsCache;
            return c == null ? fallback : c[which == 0 ? 0 : 1];
        }

        /** shape layers: one of STYLES */
        public String style = "fill";
        /** a grain picture ("" none): a file in textures/grain, or fill/file from textures/fill */
        public String texture = "";
        final Map<String, Float> values = new LinkedHashMap<String, Float>();

        Layer(String type) {
            this.type = indexOf(TYPES, type) >= 0 ? type : "ribbon";
            if ("lines".equals(this.type)) {
                values.put("width", 2f);
            } else if ("stamps".equals(this.type)) {
                values.put("spacing", 24f);
                values.put("size", 12f);
            } else if ("shape".equals(this.type)) {
                values.put("width", 3f);
            }
        }

        Layer copy() {
            Layer l = new Layer(type);
            l.colour = colour;
            l.shape = shape;
            l.gradient = gradient;
            l.alts = alts;
            l.style = style;
            l.texture = texture;
            l.values.clear();
            l.values.putAll(values);
            return l;
        }
    }

    /** A wire: source -> shape -> from..to, multiplying the setting */
    public static final class Wire {

        public String target, source, shape = "straight";
        public float from = 0, to = 1;
        public int decay;
        public boolean live;

        public Wire(String target, String source) {
            this.target = target;
            this.source = source;
        }

        Wire copy() {
            Wire w = new Wire(target, source);
            w.shape = shape;
            w.from = from;
            w.to = to;
            w.decay = decay;
            w.live = live;
            return w;
        }

        String write() {
            return target + " <- " + source + ", " + shape + ", " + num(from) + " .. " + num(to) + ", "
                    + (live ? "live" : "ink") + (decay > 0 ? ", decay " + decay : "");
        }
    }

    public String name = "Untitled";
    /** the recipe's own Fill: one of FILLS, or "" for the toolbar's */
    public String fill = "";
    public Layer[] layers = {new Layer("ribbon")};
    final Map<String, Float> path = new LinkedHashMap<String, Float>();
    public final List<Wire> wires = new ArrayList<Wire>();

    public AlcRecipe copy() {
        AlcRecipe r = new AlcRecipe();
        r.name = name;
        r.fill = fill;
        r.layers = new Layer[layers.length];
        for (int i = 0; i < layers.length; i++) {
            r.layers[i] = layers[i].copy();
        }
        r.path.putAll(path);
        for (Wire w : wires) {
            r.wires.add(w.copy());
        }
        return r;
    }

    /** The layer a key belongs to (L1 = 0), -1 for the path, -2 if neither */
    static int layerOf(String key) {
        if (key.startsWith("path.")) {
            return -1;
        }
        if (key.length() > 3 && key.charAt(0) == 'L' && key.charAt(2) == '.' && Character.isDigit(key.charAt(1))) {
            return key.charAt(1) - '1';
        }
        return -2;
    }

    /** Is this a setting of this recipe (path.x, or Ln.x with an existing layer)? */
    public boolean has(String key) {
        int l = layerOf(key);
        return range(key) != null && (l == -1 ? indexOf(PATH_KEYS, base(key)) >= 0 : l >= 0 && l < layers.length);
    }

    /** A setting's home value (its default when not set) */
    public float get(String key) {
        Range g = range(key);
        if (g == null) {
            return 0;
        }
        int l = layerOf(key);
        Float v = l == -1 ? path.get(base(key)) : l >= 0 && l < layers.length ? layers[l].values.get(base(key)) : null;
        return v == null ? g.def : v;
    }

    /** Set a home value, clamped to its range; unknown keys are ignored */
    public void set(String key, float v) {
        if (!has(key)) {
            return;
        }
        float c = range(key).clamp(v);
        int l = layerOf(key);
        if (l == -1) {
            path.put(base(key), c);
        } else {
            layers[l].values.put(base(key), c);
        }
    }

    public List<Wire> wiresFor(String key) {
        List<Wire> out = new ArrayList<Wire>(2);
        for (Wire w : wires) {
            if (w.target.equals(key)) {
                out.add(w);
            }
        }
        return out;
    }

    /** Add a wire if the setting has room (two at most); null if not */
    public Wire addWire(String key, String source) {
        if (!has(key) || wiresFor(key).size() >= MAX_WIRES) {
            return null;
        }
        Wire w = new Wire(key, source);
        wires.add(w);
        return w;
    }

    /** Add a layer (four at most); null if full */
    public Layer addLayer(String type) {
        if (layers.length >= MAX_LAYERS) {
            return null;
        }
        Layer[] l = java.util.Arrays.copyOf(layers, layers.length + 1);
        l[layers.length] = new Layer(type);
        layers = l;
        return l[layers.length - 1];
    }

    /** Remove a layer (never the last one); its wires go, later layers' wires shift down */
    public void removeLayer(int i) {
        if (layers.length <= 1 || i < 0 || i >= layers.length) {
            return;
        }
        List<Layer> l = new ArrayList<Layer>(java.util.Arrays.asList(layers));
        l.remove(i);
        layers = l.toArray(new Layer[0]);
        for (java.util.Iterator<Wire> it = wires.iterator(); it.hasNext();) {
            Wire w = it.next();
            int k = layerOf(w.target);
            if (k == i) {
                it.remove();
            } else if (k > i) {
                w.target = "L" + k + "." + base(w.target);
            }
        }
    }

    /** Colour alternate 1 and 2 as saved: #rrggbb,#rrggbb */
    public static String altsOf(java.awt.Color a, java.awt.Color b) {
        return String.format(Locale.ROOT, "#%06x,#%06x", a.getRGB() & 0xffffff, b.getRGB() & 0xffffff);
    }

    /** The two colours of "#rrggbb,#rrggbb", or null */
    public static java.awt.Color[] altColours(String alts) {
        return alts == null ? null : twoColours("two:" + alts.trim());
    }

    /** A gradient of two colours of the brush's own, as saved: two:#rrggbb,#rrggbb */
    public static String twoGradient(java.awt.Color a, java.awt.Color b) {
        return String.format(Locale.ROOT, "two:#%06x,#%06x", a.getRGB() & 0xffffff, b.getRGB() & 0xffffff);
    }

    /** The two colours of a two:#rrggbb,#rrggbb gradient, or null if it is anything else */
    public static java.awt.Color[] twoColours(String gradient) {
        if (gradient == null || !gradient.startsWith("two:")) {
            return null;
        }
        String[] p = gradient.substring(4).split(",");
        if (p.length != 2) {
            return null;
        }
        java.awt.Color[] out = new java.awt.Color[2];
        for (int i = 0; i < 2; i++) {
            String h = p[i].trim();
            if (!h.matches("#[0-9a-fA-F]{6}")) {
                return null;
            }
            out[i] = new java.awt.Color(Integer.parseInt(h.substring(1), 16));
        }
        return out;
    }

    /** Copy a layer just below itself, with its own copies of its wires (four layers at most); null if full */
    public Layer duplicateLayer(int i) {
        if (layers.length >= MAX_LAYERS || i < 0 || i >= layers.length) {
            return null;
        }
        List<Layer> l = new ArrayList<Layer>(java.util.Arrays.asList(layers));
        Layer copy = layers[i].copy();
        l.add(i + 1, copy);
        layers = l.toArray(new Layer[0]);
        List<Wire> copies = new ArrayList<Wire>();
        for (Wire w : wires) {
            int k = layerOf(w.target);
            if (k == i) {
                Wire c = w.copy();
                c.target = "L" + (i + 2) + "." + base(w.target);
                copies.add(c);
            } else if (k > i) {
                w.target = "L" + (k + 2) + "." + base(w.target);
            }
        }
        wires.addAll(copies);
        return copy;
    }

    /** Move a layer one place up (by -1) or down (by +1), its wires going with it; false at the ends */
    public boolean moveLayer(int i, int by) {
        int j = i + by;
        if ((by != 1 && by != -1) || i < 0 || i >= layers.length || j < 0 || j >= layers.length) {
            return false;
        }
        Layer t = layers[i];
        layers[i] = layers[j];
        layers[j] = t;
        for (Wire w : wires) {
            int k = layerOf(w.target);
            if (k == i) {
                w.target = "L" + (j + 1) + "." + base(w.target);
            } else if (k == j) {
                w.target = "L" + (i + 1) + "." + base(w.target);
            }
        }
        return true;
    }

    /** Change a layer's type, keeping the values the new type shares */
    public void setType(int i, String type) {
        if (i < 0 || i >= layers.length || indexOf(TYPES, type) < 0) {
            return;
        }
        Layer old = layers[i], l = new Layer(type);
        l.colour = old.colour;
        l.shape = old.shape;
        l.gradient = old.gradient;
        l.alts = old.alts;
        l.style = old.style;
        l.texture = old.texture;
        for (Map.Entry<String, Float> e : old.values.entrySet()) {
            if (indexOf(keysFor(type), e.getKey()) >= 0) {
                l.values.put(e.getKey(), e.getValue());
            }
        }
        layers[i] = l;
    }

    // ---------------------------------------------------------------- text

    public String write() {
        StringBuilder b = new StringBuilder();
        b.append("# Kinseam Brush Lab recipe\n");
        b.append("name = ").append(name).append('\n');
        if (fill.length() > 0) {
            b.append("fill = ").append(fill).append('\n');
        }
        for (String k : PATH_KEYS) {
            b.append("path.").append(k).append(" = ").append(num(get("path." + k))).append('\n');
        }
        for (int i = 0; i < layers.length; i++) {
            Layer l = layers[i];
            String p = "L" + (i + 1) + ".";
            b.append("layer = ").append(l.type).append('\n');
            b.append(p).append("colour = ").append(l.colour).append('\n');
            if ("stamps".equals(l.type)) {
                b.append(p).append("shape = ").append(l.shape).append('\n');
            }
            if ("shape".equals(l.type)) {
                b.append(p).append("style = ").append(l.style).append('\n');
            }
            if (l.gradient.length() > 0) {
                b.append(p).append("gradient = ").append(l.gradient).append('\n');
            }
            if (l.alts.length() > 0) {
                b.append(p).append("alts = ").append(l.alts).append('\n');
            }
            if (l.texture.length() > 0) {
                b.append(p).append("texture = ").append(l.texture).append('\n');
            }
            for (String k : keysFor(l.type)) {
                float v = get(p + k);
                // newer settings at their default are left out, so older recipes read the same
                if (("stretch".equals(k) && v == 1) || (("rough".equals(k) || "movex".equals(k) || "movey".equals(k) || "grainx".equals(k) || "grainy".equals(k) || "gradstart".equals(k)) && v == 0)
                        || (("grain".equals(k) || "strength".equals(k)) && v == 100)) {
                    continue;
                }
                b.append(p).append(k).append(" = ").append(num(v)).append('\n');
            }
        }
        for (Wire w : wires) {
            b.append("wire = ").append(w.write()).append('\n');
        }
        return b.toString();
    }

    public static AlcRecipe parse(String text) {
        AlcRecipe r = new AlcRecipe();
        List<Layer> layers = new ArrayList<Layer>();
        List<String> wireLines = new ArrayList<String>();
        List<String[]> values = new ArrayList<String[]>();
        for (String line : (text == null ? "" : text).split("\r?\n")) {
            int hash = line.indexOf('#');
            String head = line.indexOf('=') >= 0 ? line.substring(0, line.indexOf('=')).trim() : "";
            // a name, a gradient or a palette colour rule may hold '#' (palette names can)
            if (hash >= 0 && !line.trim().startsWith("name") && !head.endsWith(".gradient") && !head.endsWith(".colour") && !head.endsWith(".alts")
                    && !head.endsWith(".texture")) {
                line = line.substring(0, hash);
            }
            int eq = line.indexOf('=');
            if (eq < 0) {
                continue;
            }
            String key = line.substring(0, eq).trim(), value = line.substring(eq + 1).trim();
            if (key.equals("name")) {
                if (value.length() > 0) {
                    r.name = value;
                }
            } else if (key.equals("fill")) {
                String f = value.toLowerCase(Locale.ROOT);
                r.fill = indexOf(FILLS, f) >= 0 ? f : "";
            } else if (key.equals("layer")) {
                if (layers.size() < MAX_LAYERS) {
                    layers.add(new Layer(value.toLowerCase(Locale.ROOT)));
                }
            } else if (key.equals("wire")) {
                wireLines.add(value);
            } else {
                values.add(new String[]{key, value});
            }
        }
        if (!layers.isEmpty()) {
            r.layers = layers.toArray(new Layer[0]);
        }
        for (String[] kv : values) {
            String key = kv[0], value = kv[1];
            int l = layerOf(key);
            if (l >= 0 && l < r.layers.length && key.endsWith(".colour")) {
                // the Lab shows mine / second as Primary / Secondary: either word reads (files keep mine / second)
                String lc = value.toLowerCase(Locale.ROOT);
                if ("primary".equals(lc)) {
                    value = "mine";
                } else if ("secondary".equals(lc)) {
                    value = "second";
                }
                if (indexOf(COLOURS, value) >= 0 || value.startsWith("palette:")) {
                    r.layers[l].colour = value;
                }
            } else if (l >= 0 && l < r.layers.length && key.endsWith(".gradient")) {
                r.layers[l].gradient = value;
            } else if (l >= 0 && l < r.layers.length && key.endsWith(".alts")) {
                r.layers[l].alts = altColours(value) != null ? value.toLowerCase(Locale.ROOT).replace(" ", "") : "";
            } else if (l >= 0 && l < r.layers.length && key.endsWith(".style")) {
                String st = value.toLowerCase(Locale.ROOT);
                r.layers[l].style = indexOf(STYLES, st) >= 0 ? st : "fill";
            } else if (l >= 0 && l < r.layers.length && key.endsWith(".texture")) {
                r.layers[l].texture = value.length() > 200 || value.indexOf('\0') >= 0 ? "" : value;
            } else if (l >= 0 && l < r.layers.length && key.endsWith(".shape")) {
                if (indexOf(STAMPS, value) >= 0 || value.startsWith("file:")) {
                    r.layers[l].shape = value;
                }
            } else if (r.has(key)) {
                try {
                    r.set(key, Float.parseFloat(value));
                } catch (NumberFormatException ex) {
                    // keep the default
                }
            }
        }
        for (String w : wireLines) {
            Wire wire = parseWire(w);
            if (wire != null && r.has(wire.target) && r.wiresFor(wire.target).size() < MAX_WIRES) {
                r.wires.add(wire);
            }
        }
        // brushes saved before the alternates: a Two colours gradient's squares are the alternates
        for (Layer l : r.layers) {
            if (l.alts.length() == 0 && twoColours(l.gradient) != null) {
                l.alts = l.gradient.substring(4).toLowerCase(Locale.ROOT);
            }
        }
        return r;
    }

    /** "L1.width <- Pressure, ease in, 0.2 .. 1.5, ink[, decay 200]" */
    static Wire parseWire(String s) {
        int arrow = s.indexOf("<-");
        if (arrow < 0) {
            return null;
        }
        String[] parts = s.substring(arrow + 2).split(",");
        if (parts.length < 1 || parts[0].trim().length() == 0) {
            return null;
        }
        Wire w = new Wire(s.substring(0, arrow).trim(), parts[0].trim());
        for (int i = 1; i < parts.length; i++) {
            String p = parts[i].trim().toLowerCase(Locale.ROOT);
            try {
                if (indexOf(SHAPES, p) >= 0) {
                    w.shape = p;
                } else if (p.equals("live")) {
                    w.live = true;
                } else if (p.equals("ink")) {
                    w.live = false;
                } else if (p.startsWith("decay")) {
                    w.decay = Math.max(0, Math.min(2000, Integer.parseInt(p.substring(5).trim())));
                } else if (p.contains("..")) {
                    String[] ft = p.split("\\.\\.");
                    w.from = clampMult(Float.parseFloat(ft[0].trim()));
                    w.to = clampMult(Float.parseFloat(ft[1].trim()));
                }
            } catch (RuntimeException ex) {
                // skip that part
            }
        }
        return w;
    }

    static float clampMult(float v) {
        return Float.isNaN(v) ? 1 : Math.max(-4, Math.min(8, v));
    }

    static String num(float v) {
        if (v == Math.rint(v) && Math.abs(v) < 1e7) {
            return Integer.toString((int) v);
        }
        String s = String.format(Locale.ROOT, "%.3f", v);
        while (s.endsWith("0")) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }

    public static int indexOf(String[] a, String s) {
        for (int i = 0; i < a.length; i++) {
            if (a[i].equals(s)) {
                return i;
            }
        }
        return -1;
    }
}
