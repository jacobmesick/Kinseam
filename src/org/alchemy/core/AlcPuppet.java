/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Kinseam puppets: SVG parts that strokes are drawn on and travel with. A puppet is a set of nodes and wires, as in
 * the Brush Lab: signals (the music, tempo waves) run through nodes that change them into the settings of Parts and
 * Joints. A Joint hangs one or more parts on their parent, and is a node of its own, so the music can play the
 * relationship too. This is the puppet as it is made: AlcPuppetRig moves it, AlcPuppets puts it on the canvas.
 */
final class AlcPuppet {

    static final int VERSION = 1, MAX_NODES = 400;
    /** goes up when nodes get more rows: a puppet laid out before that has to move them apart */
    private static final int ROWS = 2;
    /** what runs along a wire */
    static final String SIGNAL = "signal", PART = "part", JOINT = "joint";

    /** One slider of a node */
    static final class Setting {

        final String key, label, unit, tip;
        final int lo, hi, def;
        /** what it becomes when a wire is plugged in while it stands at 0 */
        final int wired;
        /** how many of its steps make 1: a setting with decimals is kept in hundredths, so a MIDI knob can work it */
        int per = 1;
        /** the choices of a list (null: a number). Its value is which one */
        String[] choices;
        /** no wire goes into it */
        boolean fixed;

        Setting(String key, String label, int lo, int hi, int def, String unit, int wired, String tip) {
            this.key = key;
            this.label = label;
            this.lo = lo;
            this.hi = hi;
            this.def = def;
            this.unit = unit;
            this.wired = wired;
            this.tip = tip;
        }

        int clamp(int v) {
            return v < lo ? lo : v > hi ? hi : v;
        }

        /** A value in words */
        String say(int v) {
            return choices != null ? AlcNodeBox.cap(choices[clamp(v)]) : per == 1 ? v + unit : plain(v) + unit;
        }

        /** ...as it is typed */
        String plain(int v) {
            return per == 1 ? String.valueOf(v) : new java.math.BigDecimal(v).divide(new java.math.BigDecimal(per)).stripTrailingZeros().toPlainString();
        }

        /** What was typed, or null */
        Integer typed(String x) {
            float v = AlcGraph.number(x.replaceAll("[^0-9.,-]", "").replace(',', '.'));
            return Float.isNaN(v) ? null : Integer.valueOf(clamp(Math.round(Math.max(-1e6f, Math.min(1e6f, v)) * per)));
        }

        /** What one turn of the wheel or one arrow key does */
        int step() {
            return choices != null ? 1 : Math.max(1, (hi - lo) / 100);
        }

        /** Where a slider that stands this far along (0 to 1) puts it: a round number, and its rest is easy to find again */
        int at(double t, double catches) {
            int grain = per > 1 && hi - lo > 500 ? 10 : 1, v = clamp((int) Math.round((lo + Math.max(0, Math.min(1, t)) * (hi - lo)) / grain) * grain);
            return choices == null && Math.abs(v - def) < (hi - lo) * catches ? def : v;
        }
    }

    /** A kind of node: what goes in ({key, label, kind}), what comes out, and its sliders */
    static final class Type {

        final String id, name, out, tip;
        final String[][] ins;
        final Setting[] set;
        /** its sliders can be driven by a wire */
        final boolean wires;
        /** the Brush Lab has it too: made from its entry in AlcNodes, and worked out by AlcNodeChange */
        boolean shared;
        /** its heading in the lists of nodes to add ("": none) */
        String sub = "";

        Type(String id, String name, String out, boolean wires, String tip, String[][] ins, Setting... set) {
            this.id = id;
            this.name = name;
            this.out = out;
            this.wires = wires;
            this.tip = tip;
            this.ins = ins;
            this.set = set;
        }

        Setting setting(String key) {
            for (Setting s : set) {
                if (s.key.equals(key)) {
                    return s;
                }
            }
            return null;
        }
    }

    static final String[] OPS = {"multiply", "add", "subtract", "biggest", "smallest"};
    static final Map<String, Type> TYPES = new LinkedHashMap<String, Type>();

    private static void add(Type t) {
        TYPES.put(t.id, t);
    }

    /** All of them, those under one heading together, the ones without first and joints last */
    static List<Type> byGroup() {
        List<Type> l = new ArrayList<Type>();
        for (String sub : new String[]{"", "Maths", "Remap", "Logic", null}) {
            for (Type t : TYPES.values()) {
                if (sub == null ? t.id.equals(JOINT) : t.sub.equals(sub) && !t.id.equals(JOINT)) {
                    l.add(t);
                }
            }
        }
        return l;
    }

    private static Setting list(String key, String label, String tip, String[] choices, int first) {
        Setting s = new Setting(key, label, 0, choices.length - 1, first, "", 0, tip);
        s.choices = choices;
        return s;
    }

    /** A signal node of the Brush Lab, as it is here */
    private static Type shared(AlcNodes.Type b) {
        List<Setting> l = new ArrayList<Setting>();
        for (AlcNodes.Setting q : b.settings) {
            if (q.choices != null) {
                Setting s = list(q.key, q.label, q.tip.replace(", so a wave runs along the line with Along plugged in", ""), q.choices, q.first);
                s.fixed = q.fixed;
                l.add(s);
                continue;
            }
            int per = q.whole || q.max > 100 ? 1 : 100;
            Setting s = new Setting(q.key, q.label, Math.round(q.min * per), Math.round(q.max * per), Math.round(q.def * per), q.key.endsWith("ms") ? " ms" : "", per, q.tip);
            s.per = per;
            l.add(s);
        }
        String[][] in = new String[b.in.size()][];
        for (int i = 0; i < in.length; i++) {
            in[i] = new String[]{b.in.get(i).id, b.in.get(i).label, SIGNAL};
        }
        Type t = new Type(b.id, b.name, SIGNAL, true, b.tip.replace(" One value for the whole stroke", "").replace(" What the pen did goes straight through", ""), in, l.toArray(new Setting[0]));
        t.shared = true;
        t.sub = b.sub;
        return t;
    }

    static {
        add(new Type("signal", "Signal", SIGNAL, false, "What the music is doing, 0 to 1", new String[0][]));
        add(new Type("number", "Number", SIGNAL, true, "Always the same signal", new String[0][],
                new Setting("v", "Amount", 0, 200, 100, "%", 0, "The signal it gives")));
        add(new Type("curve", "Curve", SIGNAL, true, "Where the signal starts and ends: use it to keep some movement when it is quiet",
                new String[][]{{"a", "In", SIGNAL}},
                new Setting("lo", "At rest", -200, 200, 0, "%", 100, "What it gives when nothing comes in"),
                new Setting("hi", "At full", -200, 200, 100, "%", 100, "What it gives when the signal is at its loudest"),
                list("shape", "Shape", "How it gets from one to the other", AlcRecipe.SHAPES, 0)));
        add(new Type("fall", "Fall", SIGNAL, true, "Rises at once and falls away slowly", new String[][]{{"a", "In", SIGNAL}},
                new Setting("ms", "Fall", 20, 3000, 400, " ms", 0, "How long it takes to fall away")));
        add(new Type("delay", "Delay", SIGNAL, true, "The same signal, later", new String[][]{{"a", "In", SIGNAL}},
                new Setting("ms", "Later", 0, 2000, 120, " ms", 0, "How much later")));
        add(new Type("math", "Math", SIGNAL, false, "Combines two signals", new String[][]{{"a", "A", SIGNAL}, {"b", "B", SIGNAL}}));
        for (AlcNodes.Type b : AlcNodes.all()) {
            if (b.shared) {
                add(shared(b));
            }
        }
        add(new Type(JOINT, "Joint", JOINT, true, "How parts hang on their parent. One joint can hold several parts. Plug music into it and the relationship itself moves",
                new String[][]{{"parent", "Parent", PART}},
                new Setting("follow", "Follow", -200, 200, 100, "%", 100, "How much of the parent's turn is passed on. Below 0 they turn against it"),
                new Setting("reach", "Reach", -400, 400, 0, "", 60, "Pushes the parts away from their parent, or pulls them in"),
                new Setting("swing", "Swing", 0, 100, 25, "%", 60, "How loosely they hang: stiff at 0, a rag doll at 100"),
                new Setting("flutter", "Flutter", 0, 120, 0, "\u00b0", 20, "How far the parts beat to and fro, left and right against each other, like wings"),
                new Setting("speed", "Flutter speed", 0, 900, 420, " /min", 420, "Beats a minute. Plug Intensity in and they beat faster as the music gets more intense")));
        add(new Type(PART, "Part", PART, true, "Strokes drawn on it stay with it and move with it", new String[][]{{"joint", "Joint", JOINT}},
                new Setting("turn", "Turn", -180, 180, 0, "\u00b0", 30, "Turns round its pivot"),
                new Setting("across", "Across", -600, 600, 0, "", 80, "Slides sideways"),
                new Setting("up", "Up", -600, 600, 0, "", 60, "Slides up"),
                new Setting("grow", "Grow", -100, 200, 0, "%", 40, "Grows, or shrinks below 0"),
                new Setting("ink", "Stroke size", 10, 400, 100, "%", 100, "Every stroke on it swells round its own middle"),
                new Setting("show", "Strokes show", 0, 100, 100, "%", 100, "How much of the strokes on it shows")));
    }

    /** One coloured shape of a part's picture, where it lies at rest */
    static final class Art {

        final GeneralPath path;
        final Color colour;
        final int alpha;

        Art(GeneralPath path, Color colour, int alpha) {
            this.path = path;
            this.colour = colour;
            this.alpha = alpha;
        }
    }

    static final class Node {

        int id;
        Type t;
        /** a signal's source; otherwise what the artist calls it. No two parts and joints have the same */
        String name = "";
        float x, y;
        final Map<String, Integer> s = new HashMap<String, Integer>();
        /** a Math node's sum */
        String op = OPS[0];
        /** all its settings are shown, not only the main ones */
        boolean open;
        /** settings changed since that was last switched, and whether they were in sight then; not saved */
        final Map<String, Boolean> touched = new HashMap<String, Boolean>();
        /** as last placed (place()): its rows, how high it is, and where it is shown: lower than y while an open one above needs the room */
        List<Row> rows;
        int high;
        float at;

        // ---- a part
        /** what its strokes remember it by: the same in every copy and file of this puppet */
        String uid;
        /** its picture (never changed: a new list is put in) */
        List<Art> art;
        /** the point it turns round, at rest */
        float px, py;
        /** the audience sees its picture */
        boolean seen;
        /** strokes drawn on it stay on it; otherwise they go to its parent */
        boolean hold = true;
        /** mirrored across its pivot, with all that hangs on it: left and right, up and down */
        boolean flipX, flipY;
        /** the part on the other side, for Symmetry: its uid, SELF, NONE, or null: found by itself (mate()) */
        String mate;
        private Mask mask;

        int get(String key) {
            Integer v = s.get(key);
            if (v != null) {
                return v.intValue();
            }
            Setting q = t.setting(key);
            return q == null ? 0 : q.def;
        }

        void set(String key, int v) {
            Setting q = t.setting(key);
            if (q != null) {
                s.put(key, Integer.valueOf(q.clamp(v)));
            }
        }

        boolean isPart() {
            return art != null;
        }

        String title() {
            return name.length() == 0 ? t.name : name;
        }

        Mask mask() {
            if (mask == null || mask.of != art) {
                mask = new Mask(art);
            }
            return mask;
        }

        Rectangle2D box() {
            return mask().box;
        }

        Node copy() {
            Node n = new Node();
            n.id = id;
            n.t = t;
            n.name = name;
            n.x = x;
            n.y = y;
            n.s.putAll(s);
            n.op = op;
            n.open = open;
            n.touched.putAll(touched);
            n.uid = uid;
            n.art = art;
            n.px = px;
            n.py = py;
            n.seen = seen;
            n.hold = hold;
            n.flipX = flipX;
            n.flipY = flipY;
            n.mate = mate;
            n.mask = mask;
            return n;
        }
    }

    /** A part's picture as a small stencil: is there something here? */
    static final class Mask {

        final List<Art> of;
        final Rectangle2D box;
        /** all its shapes in one, for its outline */
        final GeneralPath whole = new GeneralPath(GeneralPath.WIND_NON_ZERO);
        private int w, h;
        private double k;
        private byte[] on;

        Mask(List<Art> art) {
            of = art;
            Rectangle2D b = null;
            for (Art a : art) {
                Rectangle2D r = a.path.getBounds2D();
                b = b == null ? r : b.createUnion(r);
                whole.append(a.path, false);
            }
            b = b == null ? new Rectangle2D.Double(0, 0, 1, 1) : b;
            box = new Rectangle2D.Double(b.getX(), b.getY(), Math.max(1, b.getWidth()), Math.max(1, b.getHeight()));
        }

        private void draw() {
            k = Math.min(1, 480 / Math.max(box.getWidth(), box.getHeight()));
            w = Math.max(2, (int) Math.ceil(box.getWidth() * k));
            h = Math.max(2, (int) Math.ceil(box.getHeight() * k));
            BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_GRAY);
            Graphics2D g = im.createGraphics();
            g.scale(k, k);
            g.translate(-box.getX(), -box.getY());
            g.setColor(Color.WHITE);
            g.setStroke(new BasicStroke((float) (1 / k)));
            for (Art a : of) {
                g.fill(a.path);
                g.draw(a.path);
            }
            g.dispose();
            on = ((DataBufferByte) im.getRaster().getDataBuffer()).getData().clone();
        }

        private boolean at(double x, double y) {
            int i = (int) Math.floor((x - box.getX()) * k), j = (int) Math.floor((y - box.getY()) * k);
            return i >= 0 && j >= 0 && i < w && j < h && on[j * w + i] != 0;
        }

        /** Is this place (at rest) on the picture, or within pad of it? */
        boolean near(double x, double y, double pad) {
            if (x < box.getX() - pad || y < box.getY() - pad || x > box.getMaxX() + pad || y > box.getMaxY() + pad) {
                return false;
            }
            if (on == null) {
                draw();
            }
            if (at(x, y)) {
                return true;
            }
            for (int i = 0; pad > 0 && i < 16; i++) {
                double a = i * Math.PI / 8, c = Math.cos(a), s = Math.sin(a);
                for (int r = 1; r <= 3; r++) {
                    if (at(x + c * pad * r / 3, y + s * pad * r / 3)) {
                        return true;
                    }
                }
            }
            return false;
        }
    }

    static final class Wire {

        final int from, to;
        final String in;

        Wire(int from, int to, String in) {
            this.from = from;
            this.to = to;
            this.in = in;
        }
    }

    /** in the order they are drawn: the last part is in front */
    final List<Node> nodes = new ArrayList<Node>();
    final List<Wire> wires = new ArrayList<Wire>();
    /** how much of all the movement there is: 0 stands still at rest, 200 is twice as wild */
    int movement = 100;
    /** strokes on no part lie over this many parts: 0 is at the very back */
    int ground;
    private int next = 1;

    // ---------------------------------------------------------------- reading it

    Node node(int id) {
        for (Node n : nodes) {
            if (n.id == id) {
                return n;
            }
        }
        return null;
    }

    Node named(String name) {
        for (Node n : nodes) {
            if (n.title().equalsIgnoreCase(name)) {
                return n;
            }
        }
        return null;
    }

    List<Node> parts() {
        List<Node> l = new ArrayList<Node>();
        for (Node n : nodes) {
            if (n.isPart()) {
                l.add(n);
            }
        }
        return l;
    }

    boolean hasParts() {
        for (Node n : nodes) {
            if (n.isPart()) {
                return true;
            }
        }
        return false;
    }

    Node part(String uid) {
        for (Node n : nodes) {
            if (n.isPart() && n.uid.equals(uid)) {
                return n;
            }
        }
        return null;
    }

    Wire into(int id, String in) {
        for (Wire w : wires) {
            if (w.to == id && w.in.equals(in)) {
                return w;
            }
        }
        return null;
    }

    Node source(Node n, String in) {
        Wire w = into(n.id, in);
        return w == null ? null : node(w.from);
    }

    Node joint(Node part) {
        return source(part, JOINT);
    }

    Node parent(Node part) {
        Node j = joint(part);
        return j == null ? null : source(j, "parent");
    }

    /** The part a stroke drawn on this one belongs to */
    Node holder(Node p) {
        while (p != null && !p.hold) {
            p = parent(p);
        }
        return p;
    }

    // ---------------------------------------------------------------- what lies over what

    /** the strokes on no part, among the layers */
    static final String BACKGROUND = "";

    /** The layers from the back to the front: the parts' uids, and BACKGROUND */
    List<String> layers() {
        List<String> l = new ArrayList<String>();
        for (Node n : nodes) {
            if (n.isPart()) {
                l.add(n.uid);
            }
        }
        l.add(Math.max(0, Math.min(l.size(), ground)), BACKGROUND);
        return l;
    }

    /** Put a layer at this place (0: at the back; past the end: in front). Who hangs on whom stays as it is */
    void stack(String layer, int at) {
        List<String> l = layers();
        if (!l.remove(layer)) {
            return;
        }
        l.add(Math.max(0, Math.min(l.size(), at)), layer);
        order(l);
    }

    private void order(List<String> l) {
        ground = l.indexOf(BACKGROUND);
        List<Node> in = new ArrayList<Node>();
        for (String s : l) {
            if (s.length() > 0) {
                in.add(part(s));
            }
        }
        for (int i = 0, k = 0; i < nodes.size(); i++) {
            if (nodes.get(i).isPart()) {
                nodes.set(i, in.get(k++));
            }
        }
    }

    // ---------------------------------------------------------------- the other side

    /** Node.mate: the part itself (across its own pivot), or nothing */
    static final String SELF = "=", NONE = "-";

    /** "Left wing" for "Right wing"; null: the name says no side */
    static String otherName(String s) {
        String[][] sides = {{"left", "right"}, {"l", "r"}, {"links", "rechts"}};
        for (String[] q : sides) {
            for (int i = 0; i < 2; i++) {
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?i)(?<![a-z])" + q[i] + "(?![a-z])").matcher(s);
                if (m.find()) {
                    String was = m.group(), to = q[1 - i];
                    to = Character.isUpperCase(was.charAt(0)) ? Character.toUpperCase(to.charAt(0)) + to.substring(1) : to;
                    return s.substring(0, m.start()) + to + s.substring(m.end());
                }
            }
        }
        return null;
    }

    /** The part on the other side of this one; itself: it has two sides of its own; null: none, by the artist's wish */
    Node mate(Node n) {
        if (NONE.equals(n.mate)) {
            return null;
        }
        Node q = SELF.equals(n.mate) ? n : n.mate == null ? null : part(n.mate);
        if (q != null) {
            return q;
        }
        for (Node o : nodes) {   // whoever was given this one
            if (o.isPart() && o != n && n.uid.equals(o.mate)) {
                return o;
            }
        }
        String name = otherName(n.title());
        q = name == null ? null : named(name);
        if (q != null && q.isPart()) {
            return q;
        }
        // its mirror image, hanging on the same part
        Node parent = parent(n);
        Rectangle2D b = n.box(), all = parent == null ? box() : null;
        double axis = parent == null ? all.getCenterX() : parent.px, best = 0.3 * Math.hypot(b.getWidth(), b.getHeight());
        for (Node o : nodes) {
            if (o != n && o.isPart() && parent(o) == parent) {
                Rectangle2D r = o.box();
                double far = Math.hypot(2 * axis - b.getCenterX() - r.getCenterX(), b.getCenterY() - r.getCenterY())
                        + Math.abs(b.getWidth() - r.getWidth()) + Math.abs(b.getHeight() - r.getHeight());
                if (far < best && Math.abs(b.getCenterX() - axis) > b.getWidth() * 0.2) {
                    best = far;
                    q = o;
                }
            }
        }
        return q == null ? n : q;
    }

    /** From a place on this part, at rest, to the same place on the other side: pivot on pivot, seen in a mirror */
    static AffineTransform across(Node a, Node b) {
        double dx = Math.abs(a.box().getCenterX() - b.box().getCenterX()), dy = Math.abs(a.box().getCenterY() - b.box().getCenterY());
        boolean over = a != b && dy > dx * 1.2;   // one above the other
        double x = (over ? 1 : -1) * (a.flipX == b.flipX ? 1 : -1), y = (over ? -1 : 1) * (a.flipY == b.flipY ? 1 : -1);
        return new AffineTransform(x, 0, 0, y, b.px - x * a.px, b.py - y * a.py);
    }

    /** Make the part on the other side of this one: its mirror image across what it hangs on, on the same joint, moved by the same music */
    Node otherSide(Node n) {
        Node parent = parent(n);
        double axis = parent == null ? n.px : parent.px;
        AffineTransform m = new AffineTransform(-1, 0, 0, 1, 2 * axis, 0);
        List<Art> l = new ArrayList<Art>();
        for (Art a : n.art) {
            GeneralPath g = new GeneralPath(a.path);
            g.transform(m);
            l.add(new Art(g, a.colour, a.alpha));
        }
        String name = otherName(n.title());
        Node q = addPart(name != null ? name : n.title(), l, (float) (2 * axis - n.px), n.py);
        q.s.putAll(n.s);
        for (String k : new String[]{"turn", "across"}) {
            q.set(k, -n.get(k));
        }
        q.seen = n.seen;
        q.hold = n.hold;
        q.flipX = n.flipX;
        q.flipY = n.flipY;
        for (Wire w : new ArrayList<Wire>(wires)) {
            if (w.to == n.id) {
                wires.add(new Wire(w.from, q.id, w.in));
            }
        }
        n.mate = q.uid;
        q.mate = n.uid;
        List<String> o = layers();
        o.remove(q.uid);
        o.add(o.indexOf(n.uid) + 1, q.uid);
        order(o);
        q.x = n.x + WIDE + 40;
        q.y = n.y;
        free(q);
        return q;
    }

    /** The kind of wire a node takes there, or null */
    static String kind(Node to, String in) {
        for (String[] i : to.t.ins) {
            if (i[0].equals(in)) {
                return i[2];
            }
        }
        Setting s = to.t.setting(in);
        return to.t.wires && s != null && !s.fixed ? SIGNAL : null;
    }

    /** Would this node come round to itself? */
    private boolean reaches(int from, int to, HashSet<Integer> seen) {
        if (from == to) {
            return true;
        }
        if (!seen.add(Integer.valueOf(from))) {
            return false;
        }
        for (Wire w : wires) {
            if (w.to == from && reaches(w.from, to, seen)) {
                return true;
            }
        }
        return false;
    }

    /** Why this wire can't be, in words for the artist; null: it can */
    String why(Node from, Node to, String in) {
        String b = kind(to, in), a = from.t.out;
        if (!a.equals(b)) {
            return a.equals(PART) ? "A part plugs into a Joint. The Joint then plugs into the part that hangs on it."
                    : a.equals(JOINT) ? "A Joint plugs into the Joint socket at the top of a part."
                    : PART.equals(b) ? "Only a part can be a parent." : JOINT.equals(b) ? "Put a Joint between the two parts." : "Those two don't fit.";
        }
        return reaches(from.id, to.id, new HashSet<Integer>()) ? "That would make a loop: a part can't hang on itself." : null;
    }

    // ---------------------------------------------------------------- changing it

    Node add(String type, String name, float x, float y) {
        Type t = TYPES.get(type);
        if (t == null || nodes.size() >= MAX_NODES) {
            throw new IllegalArgumentException(t == null ? "There is no node called " + type : "A puppet can have " + MAX_NODES + " nodes");
        }
        Node n = new Node();
        n.id = next++;
        n.t = t;
        n.name = type.equals("signal") ? name : unique(name.length() == 0 ? t.name : name, null);
        n.x = x;
        n.y = y;
        nodes.add(n);
        return n;
    }

    Node addPart(String name, List<Art> art, float px, float py) {
        Node n = add(PART, name, 0, 0);
        n.art = art;
        n.px = px;
        n.py = py;
        n.uid = uid();
        return n;
    }

    /** A name no other node has: MIDI knobs find a control by it */
    String unique(String name, Node but) {
        String s = name.replaceAll("[\\p{Cntrl}|=/:]+", " ").trim().replaceAll(" +", " ");
        s = s.length() == 0 ? "Part" : s.length() > 32 ? s.substring(0, 32).trim() : s;
        String base = s;
        for (int i = 2;; i++) {
            Node o = named(s);
            if (o == null || o == but) {
                return s;
            }
            s = base + " " + i;
        }
    }

    /** Plug one node into another; what was there comes out */
    void wire(Node from, Node to, String in) {
        String no = why(from, to, in);
        if (no != null) {
            throw new IllegalArgumentException(no);
        }
        unwire(to, in);
        wires.add(new Wire(from.id, to.id, in));
        Setting s = to.t.setting(in);
        if (s != null && to.get(in) == 0) {
            to.set(in, s.wired);
        }
    }

    void unwire(Node to, String in) {
        wires.remove(into(to.id, in));
    }

    void remove(Node n) {
        if (n.isPart() && layers().indexOf(n.uid) < ground) {
            ground--;
        }
        nodes.remove(n);
        for (int i = wires.size() - 1; i >= 0; i--) {
            if (wires.get(i).from == n.id || wires.get(i).to == n.id) {
                wires.remove(i);
            }
        }
    }

    /** Hang a part on another by a joint of its own */
    Node join(Node part, Node parent, int swing) {
        Node j = add(JOINT, "Joint", 0, 0);
        j.set("swing", swing);
        wire(parent, j, "parent");
        wire(j, part, JOINT);
        return j;
    }

    /** This joint's parts beat this far, faster as the music gets more intense (if nothing else sets their speed) */
    void flutter(Node j, int far) {
        j.set("flutter", far);
        if (source(j, "speed") == null) {
            Node s = null, c = add("curve", "Flutter speed", 0, 0);
            for (Node n : nodes) {
                s = n.t.id.equals("signal") && n.name.equals(AlcPuppetRig.INTENSITY) ? n : s;
            }
            if (s == null) {
                s = add("signal", AlcPuppetRig.INTENSITY, 0, 0);
                s.x = j.x - 2 * (WIDE + 60);
                s.y = j.y;
                free(s);
            }
            c.set("lo", 12);
            c.x = j.x - WIDE - 40;
            c.y = j.y;
            free(c);
            wire(s, c, "a");
            wire(c, j, "speed");
        }
    }

    AlcPuppet copy() {
        AlcPuppet p = new AlcPuppet();
        for (Node n : nodes) {
            p.nodes.add(n.copy());
        }
        p.wires.addAll(wires);
        p.movement = movement;
        p.ground = ground;
        p.next = next;
        return p;
    }

    /** These nodes alone, with the wires between them: to put into a puppet beside what it has. Its parts are new ones */
    AlcPuppet some(java.util.Collection<Integer> ids) {
        AlcPuppet q = copy();
        Map<String, String> now = new HashMap<String, String>();
        for (Node n : new ArrayList<Node>(q.nodes)) {
            if (!ids.contains(Integer.valueOf(n.id))) {
                q.remove(n);
            } else if (n.isPart()) {
                now.put(n.uid, uid());
            }
        }
        for (Node n : q.nodes) {
            if (n.isPart()) {
                n.uid = now.get(n.uid);
                n.mate = n.mate == null || n.mate.equals(SELF) || n.mate.equals(NONE) ? n.mate : now.get(n.mate);
            }
            n.touched.clear();
        }
        return q;
    }

    private static String uid() {
        return Long.toString(java.util.concurrent.ThreadLocalRandom.current().nextLong(1L << 50), 36);
    }

    /** Bring in another puppet beside this one. Parts this one has already stay as they are */
    void merge(AlcPuppet o) {
        Map<Integer, Node> now = new HashMap<Integer, Node>();
        HashSet<Integer> had = new HashSet<Integer>();
        for (Node n : o.nodes) {
            Node mine = n.isPart() ? part(n.uid) : null;
            if (mine != null) {
                had.add(Integer.valueOf(n.id));
            } else {
                mine = n.copy();
                mine.id = next++;
                if (!n.t.id.equals("signal")) {
                    mine.name = unique(n.title(), null);
                }
                nodes.add(mine);
            }
            now.put(Integer.valueOf(n.id), mine);
        }
        for (Wire w : o.wires) {
            if (!had.contains(Integer.valueOf(w.to))) {
                wires.add(new Wire(now.get(Integer.valueOf(w.from)).id, now.get(Integer.valueOf(w.to)).id, w.in));
            }
        }
    }

    /** Lay the whole puppet out elsewhere on the canvas (never stretched) */
    void fit(AffineTransform a) {
        if (a.isIdentity()) {
            return;
        }
        double k = Math.sqrt(Math.abs(a.getDeterminant()));
        for (Node n : nodes) {
            if (n.isPart()) {
                List<Art> l = new ArrayList<Art>();
                for (Art q : n.art) {
                    GeneralPath g = new GeneralPath(q.path);
                    g.transform(a);
                    l.add(new Art(g, q.colour, q.alpha));
                }
                n.art = l;
                Point2D p = a.transform(new Point2D.Float(n.px, n.py), null);
                n.px = (float) p.getX();
                n.py = (float) p.getY();
            }
            for (String d : new String[]{"across", "up", "reach"}) {
                if (n.s.containsKey(d)) {
                    n.set(d, (int) Math.round(n.get(d) * k));
                }
            }
        }
    }

    Rectangle2D box() {
        Rectangle2D b = null;
        for (Node n : nodes) {
            if (n.isPart()) {
                b = b == null ? n.box() : b.createUnion(n.box());
            }
        }
        return b;
    }

    // ---------------------------------------------------------------- the nodes laid out

    static final int WIDE = 196, HEAD = 28, ROW = 23;

    /** The input on its title line, across from what it gives: the only one it has. Null: it has none, or two (Math) */
    static String main(Node n) {
        return n.t.ins.length == 1 ? n.t.ins[0][0] : null;
    }

    /** the switches at the bottom of a part */
    static final String[] FLAGS = {"seen", "hold", "flipX", "flipY"};

    /** One line of a node under its title */
    static final class Row {

        /** "top" (Paint on, or the meter), "in", "slider", "op", one of FLAGS, or "more": opens and folds away the rest */
        final String what;
        final String key;
        /** of "more": how many there are */
        int n;

        Row(String what, String key) {
            this.what = what;
            this.key = key;
        }
    }

    /** What is always in sight; a type that isn't here shows all it has */
    private static boolean always(Node n, String key) {
        return n.isPart() ? key.equals("turn") : !n.t.id.equals(JOINT) || key.equals("follow") || key.equals("swing");
    }

    private boolean changed(Node n, String key) {
        Setting s = n.t.setting(key);
        if (s != null) {
            return n.get(key) != s.def || into(n.id, key) != null || AlcPuppets.driven(AlcPuppets.keyOf(n, s));
        }
        return key.equals("seen") ? n.seen : key.equals("hold") ? !n.hold : key.equals("flipX") ? n.flipX : n.flipY;
    }

    /** Is it in sight with the rest folded away: always, or because it was changed, has a wire or a knob? While it is worked on it stays where it is */
    boolean above(Node n, String key) {
        Boolean was = n.touched.get(key);
        return always(n, key) || (was != null && (was || n.open) ? was : changed(n, key));
    }

    /** It is about to be changed */
    void touch(Node n, String key) {
        if (!n.touched.containsKey(key)) {
            n.touched.put(key, above(n, key));
        }
    }

    /** Does it matter now? Not one that stands in for a wire that is there. One with a wire or a knob always does */
    boolean shown(final Node n, String key) {
        return !n.t.shared || into(n.id, key) != null || AlcPuppets.driven(AlcPuppets.keyOf(n, n.t.setting(key)))
                || AlcNodeChange.shown(n.t.id, key, q -> into(n.id, q) != null, n.t.setting("runs") != null && n.get("runs") == 1);
    }

    List<Row> rows(Node n) {
        List<Row> l = new ArrayList<Row>(), rest = new ArrayList<Row>();
        l.add(new Row("top", null));
        for (int i = 0; main(n) == null && i < n.t.ins.length; i++) {
            l.add(new Row("in", n.t.ins[i][0]));
        }
        for (Setting s : n.t.set) {
            if (!shown(n, s.key)) {
                continue;
            }
            (above(n, s.key) ? l : rest).add(new Row("slider", s.key));
        }
        for (int i = 0; n.isPart() && i < FLAGS.length; i++) {
            (above(n, FLAGS[i]) ? l : rest).add(new Row(FLAGS[i], null));
        }
        if (n.t.id.equals("math")) {
            l.add(new Row("op", null));
        }
        if (rest.size() > 1 || n.open && rest.size() > 0) {   // one alone takes no more room than the line that hides it
            Row r = new Row("more", null);
            r.n = rest.size();
            l.add(r);
        }
        if (n.open || rest.size() == 1) {
            l.addAll(rest);
        }
        return l;
    }

    private static int high(int rows) {
        return HEAD + ROW * rows + 8;
    }

    /** How high a node stands */
    int high(Node n) {
        return high(rows(n).size());
    }

    /** Where each node is shown: the ones below an open one make way, and are back when it is folded */
    void place() {
        List<Node> l = new ArrayList<Node>(nodes);
        java.util.Collections.sort(l, new java.util.Comparator<Node>() {

            public int compare(Node a, Node b) {
                return Float.compare(a.y, b.y);
            }
        });
        int[] bare = new int[l.size()];
        for (int i = 0; i < l.size(); i++) {
            Node n = l.get(i);
            n.rows = rows(n);
            n.high = high(n.rows.size());
            n.at = n.y;
            int more = 0;
            for (Row r : n.rows) {
                String k = r.key != null ? r.key : r.what;
                more += (r.what.equals("slider") || java.util.Arrays.asList(FLAGS).contains(r.what)) && !always(n, k) ? 1 : 0;
            }
            bare[i] = high(n.rows.size() - more);
            for (int k = 0; k < i; k++) {
                Node a = l.get(k);
                float gap = n.y - a.y - bare[k];
                if (Math.abs(a.x - n.x) < WIDE) {
                    n.at = Math.max(n.at, gap >= 0 ? a.at + a.high + Math.min(gap, 10) : a.at + n.y - a.y);
                }
            }
        }
    }

    /** Move a node down until it lies on no other */
    void free(Node q) {
        for (int k = 0; k < 80; k++) {
            Node hit = null;
            for (Node o : nodes) {
                if (o != q && Math.abs(o.x - q.x) < WIDE + 14 && q.y < o.y + high(o) + 12 && o.y < q.y + high(q) + 12) {
                    hit = o;
                }
            }
            if (hit == null) {
                return;
            }
            q.y = (float) Math.ceil((hit.y + high(hit) + 14) / AlcNodeSkin.GRID) * AlcNodeSkin.GRID;
        }
    }

    /** Nodes that have come to lie on each other (one has more rows than when it was laid out) move apart */
    void apart() {
        List<Node> l = new ArrayList<Node>(nodes);
        java.util.Collections.sort(l, new java.util.Comparator<Node>() {

            public int compare(Node a, Node b) {
                return Float.compare(a.y, b.y);
            }
        });
        for (int i = 1; i < l.size(); i++) {
            Node q = l.get(i);
            for (int k = 0; k < i; k++) {
                Node o = l.get(k);
                if (Math.abs(o.x - q.x) < WIDE && q.y < o.y + high(o) && o.y <= q.y) {
                    q.y = o.y + high(o) + 14;
                    k = -1;
                }
            }
        }
    }

    /** The middle of the socket that takes this, down from the node's top; key null: of the one it gives. The main ones stand on the title line */
    static double socket(Node n, String key) {
        if (key != null && !key.equals(main(n))) {
            for (int i = 0; i < n.rows.size(); i++) {
                if (key.equals(n.rows.get(i).key) || n.rows.get(i).what.equals("more") && !n.open) {   // folded away: the line that opens it
                    return HEAD + ROW * i + ROW / 2.0;
                }
            }
        }
        return HEAD / 2.0;
    }

    private Map<Node, AlcNodeTidy.Box> boxes(List<AlcNodeTidy.Wire> to) {
        place();
        Map<Node, AlcNodeTidy.Box> l = new java.util.LinkedHashMap<Node, AlcNodeTidy.Box>();
        for (Node n : nodes) {
            AlcNodeTidy.Box b = new AlcNodeTidy.Box(n, WIDE, n.high, 0);
            b.x = n.x;
            b.y = n.at;
            l.put(n, b);
        }
        for (Wire w : wires) {
            Node a = node(w.from), b = node(w.to);
            if (a != null && b != null) {
                to.add(new AlcNodeTidy.Wire(l.get(a), socket(a, null), l.get(b), socket(b, w.in), !a.t.out.equals(SIGNAL)));
            }
        }
        return l;
    }

    /** Lay the nodes out from left to right, in the order things happen */
    void tidy() {
        List<AlcNodeTidy.Wire> l = new ArrayList<AlcNodeTidy.Wire>();
        Map<Node, AlcNodeTidy.Box> b = boxes(l);
        AlcNodeTidy.lay(new ArrayList<AlcNodeTidy.Box>(b.values()), l, true, 20, 20);
        for (Map.Entry<Node, AlcNodeTidy.Box> e : b.entrySet()) {
            e.getKey().x = (float) e.getValue().x;
            e.getKey().y = (float) e.getValue().y;
        }
    }

    /** Wires that run behind a node, and nodes that lie on another (for checks) */
    int[] untidy() {
        List<AlcNodeTidy.Wire> w = new ArrayList<AlcNodeTidy.Wire>();
        List<AlcNodeTidy.Box> l = new ArrayList<AlcNodeTidy.Box>(boxes(w).values());
        return new int[]{AlcNodeTidy.hidden(l, w), AlcNodeTidy.meeting(l)};
    }

    // ---------------------------------------------------------------- text

    String write() {
        StringBuilder b = new StringBuilder("puppet=" + VERSION + "|" + ROWS + "\nmovement=" + movement + "\n" + (ground == 0 ? "" : "ground=" + ground + "\n"));
        for (Node n : nodes) {
            b.append("node=").append(n.id).append('|').append(n.t.id).append('|').append(AlcClip.esc(n.name)).append('|')
                    .append(Math.round(n.x)).append('|').append(Math.round(n.y)).append('\n');
            for (Setting s : n.t.set) {
                if (n.s.containsKey(s.key)) {
                    b.append("set=").append(s.key).append('|').append(s.choices == null ? String.valueOf(n.get(s.key)) : s.choices[n.get(s.key)]).append('\n');
                }
            }
            if (n.t.id.equals("math")) {
                b.append("op=").append(n.op).append('\n');
            }
            if (n.open) {
                b.append("open=true\n");
            }
            if (n.isPart()) {
                b.append("part=").append(n.uid).append('|').append(n.px).append('|').append(n.py).append('|').append(n.seen).append('|')
                        .append(n.hold).append('\n');
                if (n.flipX || n.flipY || n.mate != null) {
                    b.append("sides=").append(n.flipX).append('|').append(n.flipY).append('|').append(n.mate == null ? "" : n.mate).append('\n');
                }
                for (Art a : n.art) {
                    b.append("art=").append(Integer.toHexString(a.colour.getRGB() & 0xffffff)).append('|').append(a.alpha).append('|')
                            .append(a.path.getWindingRule()).append('|').append(AlcClip.pathText(a.path)).append('\n');
                }
            }
        }
        for (Wire w : wires) {
            b.append("wire=").append(w.from).append('|').append(w.to).append('|').append(w.in).append('\n');
        }
        return b.toString();
    }

    /** A puppet can come from anyone: only what this Kinseam knows is kept, and damaged lines are passed over */
    static AlcPuppet read(String text) throws IOException {
        AlcPuppet p = new AlcPuppet();
        BufferedReader r = new BufferedReader(new StringReader(text));
        Node n = null;
        boolean known = false;
        int rows = ROWS;
        int shapes = 0;
        for (String line; (line = r.readLine()) != null;) {
            int eq = line.indexOf('=');
            if (eq < 0) {
                continue;
            }
            String k = line.substring(0, eq);
            String[] v = line.substring(eq + 1).split("\\|", -1);
            try {
                if (k.equals("puppet")) {
                    if (Integer.parseInt(v[0].trim()) > VERSION) {
                        throw new IOException("made by a newer Kinseam");
                    }
                    known = true;
                    rows = v.length > 1 ? Integer.parseInt(v[1].trim()) : 1;
                } else if (k.equals("movement")) {
                    p.movement = Math.max(0, Math.min(200, Integer.parseInt(v[0])));
                } else if (k.equals("ground")) {
                    p.ground = Math.max(0, Math.min(MAX_NODES, Integer.parseInt(v[0])));
                } else if (k.equals("node")) {
                    n = null;
                    Type t = TYPES.get(v[1]);
                    int id = Integer.parseInt(v[0]);
                    if (t != null && id > 0 && id < 1 << 30 && p.node(id) == null && p.nodes.size() < MAX_NODES) {
                        String name = AlcClip.unesc(v[2]);
                        boolean signal = t.id.equals("signal");
                        if (signal && !java.util.Arrays.asList(AlcPuppetRig.SIGNALS).contains(name)) {
                            name = "Kick";
                        }
                        n = new Node();
                        n.id = id;
                        n.t = t;
                        n.name = signal ? name : p.unique(name, null);
                        n.x = finite(v[3]);
                        n.y = finite(v[4]);
                        p.nodes.add(n);
                        p.next = Math.max(p.next, id + 1);
                    }
                } else if (k.equals("wire")) {
                    Node a = p.node(Integer.parseInt(v[0])), b = p.node(Integer.parseInt(v[1]));
                    if (a != null && b != null && p.why(a, b, v[2]) == null) {
                        p.unwire(b, v[2]);
                        p.wires.add(new Wire(a.id, b.id, v[2]));
                    }
                } else if (n == null) {
                    // nothing it could belong to
                } else if (k.equals("set")) {
                    Setting q = n.t.setting(v[0]);
                    int i = q == null || q.choices == null ? -1 : AlcRecipe.indexOf(q.choices, v[1]);
                    if (q != null && (q.choices == null || i >= 0)) {
                        n.set(v[0], i >= 0 ? i : Integer.parseInt(v[1]));
                    }
                } else if (k.equals("op")) {
                    n.op = java.util.Arrays.asList(OPS).contains(v[0]) ? v[0] : OPS[0];
                } else if (k.equals("open")) {
                    n.open = Boolean.parseBoolean(v[0]);
                } else if (k.equals("part") && n.t.id.equals(PART)) {
                    float px = finite(v[1]), py = finite(v[2]);
                    n.uid = v[0].replaceAll("[^a-z0-9]", "");
                    n.px = px;
                    n.py = py;
                    n.seen = Boolean.parseBoolean(v[3]);
                    n.hold = Boolean.parseBoolean(v[4]);
                    n.art = new ArrayList<Art>();
                } else if (k.equals("sides") && n.isPart()) {
                    n.flipX = Boolean.parseBoolean(v[0]);
                    n.flipY = Boolean.parseBoolean(v[1]);
                    n.mate = v[2].equals(SELF) || v[2].equals(NONE) ? v[2] : v[2].matches("[a-z0-9]+") ? v[2] : null;
                } else if (k.equals("art") && n.isPart() && ++shapes <= 20 * AlcSvg.MAX_SHAPES) {
                    GeneralPath g = AlcClip.parsePath(v[3]);
                    g.setWindingRule("0".equals(v[2]) ? GeneralPath.WIND_EVEN_ODD : GeneralPath.WIND_NON_ZERO);
                    Rectangle2D b = g.getBounds2D();
                    if (g.getCurrentPoint() != null && b.getWidth() < 1e5 && b.getHeight() < 1e5 && Math.abs(b.getX()) < 1e6 && Math.abs(b.getY()) < 1e6) {
                        n.art.add(new Art(g, new Color((int) Long.parseLong(v[0], 16) & 0xffffff), Math.max(1, Math.min(255, Integer.parseInt(v[1])))));
                    }
                }
            } catch (RuntimeException bad) {
                // a damaged line: the rest is kept
            }
        }
        if (!known) {
            throw new IOException("not a puppet");
        }
        for (Node q : new ArrayList<Node>(p.nodes)) {
            if (q.t.id.equals(PART) && (q.art == null || q.art.isEmpty() || q.uid.length() == 0)) {
                p.remove(q);   // a part without a picture
            }
        }
        if (rows < ROWS) {
            p.apart();
        }
        return p;
    }

    private static float finite(String s) {
        float f = Float.parseFloat(s);
        if (!(Math.abs(f) < 1e6f)) {
            throw new NumberFormatException("not a place");
        }
        return f;
    }
}
