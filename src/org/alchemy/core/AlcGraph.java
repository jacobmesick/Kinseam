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
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Kinseam: a brush made of nodes. The nodes, the wires between them (in the order they were
 * connected) and the order of the layers. Saved as text, one thing a line. Reading never fails:
 * what this version doesn't understand is kept and written back, and there is always a Pen path
 * and a Brush.
 */
public final class AlcGraph {

    /** What its pen fills: AlcNodes.TAP, LOOP, or null for a line. One pen that taps makes the whole brush a tap */
    public String fill() {
        String f = null;
        for (Node n : nodes) {
            if (AlcNodes.PEN.equals(n.type) && !AlcNodes.TAP.equals(f)) {
                String c = choice(n, "fill");
                f = AlcNodes.TAP.equals(c) || AlcNodes.LOOP.equals(c) ? c : f;
            }
        }
        return f;
    }

    /** ...and the gaps a tap may jump */
    public float gap() {
        for (Node n : nodes) {
            if (AlcNodes.PEN.equals(n.type) && AlcNodes.TAP.equals(choice(n, "fill"))) {
                return num(n, "gap");
            }
        }
        return 0;
    }

    public static final int MAX_NODES = 200, MAX_LAYERS = 16;
    static final String NEWER = "This node comes from a newer Kinseam.";

    public static final class Node {

        public final String id, type;
        public float x, y;
        /** a pin's name ("": named after what it feeds) and its place, 1 to 8 (0: not a pin, or no place left) */
        public String name = "";
        public int pin;
        /** is its preview open, in the Lab? */
        boolean preview;
        /** its foldaway sections that are open, in the Lab */
        final java.util.Set<String> open = new java.util.LinkedHashSet<String>();
        /** settings changed since "more settings" was last opened or folded, and whether they were in sight then; not saved */
        final Map<String, Boolean> touched = new java.util.HashMap<String, Boolean>();
        /** settings that aren't at their default, as written */
        final Map<String, String> set = new LinkedHashMap<String, String>();
        /** from Convert to Nodes: made just as a slider brush makes it, by the same chance. "2": its layer 2; "L2.size": what
         *  this node decides there ("": as nodes do) */
        String like = "";
        /** a type this version doesn't have: kept, drawn grey, does nothing */
        final boolean unknown;
        /** a My SVG node's drawing (null: none chosen yet, or another kind of node) */
        AlcDrawing drawing;

        Node(String id, String type, float x, float y) {
            this.id = id;
            this.type = type;
            this.x = x;
            this.y = y;
            unknown = AlcNodes.get(type) == null;
        }

        Node copy(String as) {
            Node n = new Node(as, type, x, y);
            n.name = name;
            n.pin = pin;
            n.set.putAll(set);
            n.drawing = drawing;
            n.preview = preview && as.equals(id);
            n.like = like;
            n.open.addAll(open);
            n.touched.putAll(touched);
            return n;
        }
    }

    public static final class Wire {

        public final String from, out, to, in;
        /** why it isn't used (null: it is) */
        public String broken;

        Wire(String from, String out, String to, String in) {
            this.from = from;
            this.out = out;
            this.to = to;
            this.in = in;
        }

        boolean goesTo(String node, String port) {
            return to.equals(node) && in.equals(port);
        }
    }

    /** Nodes folded into one box, in the Lab. Only how it looks: it draws as if there were none */
    static final class Group {

        final String id;
        String name = "";
        /** is it open, its nodes in sight? One at a time */
        boolean open;
        final java.util.Set<String> in = new java.util.LinkedHashSet<String>();
        /** what its box shows: "node.port" a socket or setting, ">node.port" an output */
        final List<String> front = new ArrayList<String>();

        Group(String id) {
            this.id = id;
        }

        Group copy() {
            Group q = new Group(id);
            q.name = name;
            q.open = open;
            q.in.addAll(in);
            q.front.addAll(front);
            return q;
        }
    }

    final List<Group> groups = new ArrayList<Group>();

    Group group(String id) {
        for (Group q : groups) {
            if (q.id.equals(id)) {
                return q;
            }
        }
        return null;
    }

    /** The group a node is in, or null */
    Group groupOf(String node) {
        for (Group q : groups) {
            if (q.in.contains(node)) {
                return q;
            }
        }
        return null;
    }

    /** An id no group and no node has yet */
    String freshGroup() {
        for (int k = 1;; k++) {
            if (group("g" + k) == null && node("g" + k) == null) {
                return "g" + k;
            }
        }
    }

    /** Can this stand on a group's front? */
    boolean fronts(Group q, String what) {
        boolean out = what.startsWith(">");
        int dot = what.indexOf('.');
        Node n = dot < 0 ? null : node(what.substring(out ? 1 : 0, dot));
        if (n == null || !q.in.contains(n.id)) {
            return false;
        }
        String port = what.substring(dot + 1);
        AlcNodes.Type t = AlcNodes.get(n.type);
        if (out || t == null || t.setting(port) != null) {
            return t == null || (out ? t.socket(port, true) != null : true);
        }
        Wire w = into(n.id, port);
        return t.socket(port, false) != null && (w == null || !q.in.contains(w.from));   // one that is wired inside is no way in
    }

    /** Every wire that crosses a group's edge has its socket there; what is gone is gone */
    void fronts() {
        for (int i = groups.size() - 1; i >= 0; i--) {
            Group q = groups.get(i);
            for (java.util.Iterator<String> k = q.in.iterator(); k.hasNext();) {
                if (node(k.next()) == null) {
                    k.remove();
                }
            }
            if (q.in.isEmpty()) {
                groups.remove(i);
                continue;
            }
            for (int k = q.front.size() - 1; k >= 0; k--) {
                if (!fronts(q, q.front.get(k)) || q.front.indexOf(q.front.get(k)) < k) {
                    q.front.remove(k);
                }
            }
            for (Wire w : wires) {
                boolean a = q.in.contains(w.from), b = q.in.contains(w.to);
                String s = a ? ">" + w.from + "." + w.out : w.to + "." + w.in;
                if (a != b && !q.front.contains(s)) {
                    q.front.add(s);
                }
            }
        }
    }

    public final List<Node> nodes = new ArrayList<Node>();
    public final List<Wire> wires = new ArrayList<Wire>();
    /** the layers: back (first connected at the back), front (in front) or hand (as arranged) */
    public String order = "back";
    static final String[] ORDERS = {"back", "front", "hand"};
    /** lines not understood, written back as they were */
    final List<String> kept = new ArrayList<String>();

    public Node node(String id) {
        for (Node n : nodes) {
            if (n.id.equals(id)) {
                return n;
            }
        }
        return null;
    }

    public boolean has(String type) {
        return count(type) > 0;
    }

    int count(String type) {
        int k = 0;
        for (Node n : nodes) {
            k += n.type.equals(type) ? 1 : 0;
        }
        return k;
    }

    /** The end node */
    public Node brush() {
        for (Node n : nodes) {
            if (n.type.equals(AlcNodes.BRUSH)) {
                return n;
            }
        }
        return null;
    }

    /** The wire into a socket or setting, or null */
    public Wire into(String id, String port) {
        for (Wire w : wires) {
            if (w.goesTo(id, port)) {
                return w;
            }
        }
        return null;
    }

    /** The wires into the Brush, the back layer first */
    public List<Wire> layers() {
        List<Wire> l = connected();
        if ("front".equals(order)) {
            Collections.reverse(l);
        }
        return l;
    }

    /** The wires into the Brush, in the order connected (or arranged): layer 1, 2, 3... */
    List<Wire> connected() {
        List<Wire> l = new ArrayList<Wire>();
        Node b = brush();
        for (Wire w : wires) {
            if (b != null && w.to.equals(b.id) && AlcNodes.isLayer(w.in)) {
                l.add(w);
            }
        }
        return l;
    }

    // ---------------------------------------------------------------- settings

    public float num(Node n, String key) {
        AlcNodes.Setting s = AlcNodes.get(n.type).setting(key);
        String v = n.set.get(key);
        return v == null ? s.def : s.clamp(number(v));
    }

    public String choice(Node n, String key) {
        AlcNodes.Setting s = AlcNodes.get(n.type).setting(key);
        String v = n.set.get(key);
        return v == null ? s.choices[s.first] : v;
    }

    public Color colour(Node n, String key) {
        AlcNodes.Setting s = AlcNodes.get(n.type).setting(key);
        String v = n.set.get(key);
        return v == null ? s.colour : new Color(Integer.parseInt(v.substring(1), 16));
    }

    /** Set a setting from text; false (and nothing changes) if it isn't one or the value makes no sense */
    boolean put(Node n, String key, String value) {
        AlcNodes.Type t = AlcNodes.get(n.type);
        AlcNodes.Setting s = t == null ? null : t.setting(key);
        if (s == null || value == null) {
            return false;
        }
        value = value.trim();
        String def;
        if (s.colour != null) {
            if (!value.matches("#[0-9a-fA-F]{6}")) {
                return false;
            }
            value = value.toLowerCase(Locale.ROOT);
            def = hex(s.colour);
        } else if (s.choices != null) {
            if (AlcRecipe.indexOf(s.choices, value) < 0 && (!s.names || value.length() < 1 || value.length() > 200 || value.matches("(?s).*\\p{Cntrl}.*"))) {
                return false;
            }
            def = s.choices[s.first];
        } else {
            value = AlcRecipe.num(s.clamp(number(value)));
            def = AlcRecipe.num(s.def);
        }
        if (value.equals(def)) {
            n.set.remove(key);
        } else {
            n.set.put(key, value);
        }
        return true;
    }

    static float number(String v) {
        try {
            return Float.parseFloat(v.trim());
        } catch (NumberFormatException ex) {
            return Float.NaN;
        }
    }

    static String hex(Color c) {
        return String.format(Locale.ROOT, "#%06x", c.getRGB() & 0xffffff);
    }

    /** A name on one line, without control characters */
    static String clean(String name) {
        String s = name == null ? "" : name.replaceAll("\\p{Cntrl}", " ").trim();
        return s.length() > 40 ? s.substring(0, 40).trim() : s;
    }

    /** The lowest pin place not taken, or 0 when all are */
    int freePin() {
        for (int k = 1; k <= AlcRecipe.MAX_PINS; k++) {
            if (pin(k) == null) {
                return k;
            }
        }
        return 0;
    }

    /** The pin node at place 1 to 8, or null */
    public Node pin(int place) {
        for (Node n : nodes) {
            if (n.pin == place && AlcNodes.isPin(n.type)) {
                return n;
            }
        }
        return null;
    }

    /** What a pin is called: its own name, or the setting or node it feeds */
    public String pinName(Node p) {
        if (p.name.length() > 0) {
            return p.name;
        }
        for (Wire w : wires) {
            String s = w.from.equals(p.id) ? fed(w) : null;
            if (s != null) {
                return s;
            }
        }
        return "Pin " + p.pin;
    }

    /** What a wire goes into, in words: a pin on it is called that (null: nothing this version knows) */
    String fed(Wire w) {
        Node to = node(w.to);
        AlcNodes.Type t = to == null ? null : AlcNodes.get(to.type);
        if (t == null) {
            return null;
        }
        AlcNodes.Setting s = t.setting(w.in);
        AlcNodes.Socket k = t.socket(w.in, false);
        return AlcNodes.isPin(to.type) ? pinName(to) : t.name + (s != null ? " " + s.label.toLowerCase(Locale.ROOT)
                : k != null && t.in.size() > 1 ? " " + k.label.toLowerCase(Locale.ROOT) : "");
    }

    /** An id no node has yet */
    public String freshId(String type) {
        return freshId(type, null);
    }

    /** one that no moved pin has either */
    String freshId(String type, AlcGraphPins pins) {
        String base = type.replaceAll("[^A-Za-z0-9]", "");
        for (int k = 1;; k++) {
            if (node(base + k) == null && group(base + k) == null && (pins == null || !pins.knows(base + k))) {
                return base + k;
            }
        }
    }

    public AlcGraph copy() {
        AlcGraph g = new AlcGraph();
        g.order = order;
        for (Node n : nodes) {
            g.nodes.add(n.copy(n.id));
        }
        for (Wire w : wires) {
            Wire c = new Wire(w.from, w.out, w.to, w.in);
            c.broken = w.broken;
            g.wires.add(c);
        }
        g.kept.addAll(kept);
        for (Group q : groups) {
            g.groups.add(q.copy());
        }
        return g;
    }

    // ---------------------------------------------------------------- variations

    /** Every setting as text, by id.setting, and the layers' order: what a variation can change */
    Map<String, String> settings() {
        Map<String, String> m = new LinkedHashMap<String, String>();
        m.put("order", order);
        for (Node n : nodes) {
            if (!n.unknown) {
                for (AlcNodes.Setting s : AlcNodes.get(n.type).settings) {
                    m.put(n.id + "." + s.key, text(n, s));
                }
            }
        }
        return m;
    }

    /** A setting's value as it is written, its default too */
    String text(Node n, AlcNodes.Setting s) {
        String v = n.set.get(s.key);
        return v != null ? v : s.colour != null ? hex(s.colour) : s.choices != null ? s.choices[s.first] : AlcRecipe.num(s.def);
    }

    /** One change of a variation; what makes no sense is passed over */
    void over(String key, String value) {
        int dot = key.indexOf('.');
        Node n = dot < 1 ? null : node(key.substring(0, dot));
        if ("order".equals(key)) {
            if (!"hand".equals(order) && !"hand".equals(value.trim()) && AlcRecipe.indexOf(ORDERS, value.trim()) >= 0) {
                order = value.trim();   // by hand is wires in another order: Base's
            }
        } else if (n != null && !n.unknown) {
            String k = key.substring(dot + 1);
            AlcNodes.Setting s = AlcNodes.get(n.type).setting(k);
            if (s != null && (s.colour != null || s.choices != null || !Float.isNaN(number(value)))) {
                put(n, k, value);
            }
        }
    }

    /** Is this a key over() could use? */
    boolean takes(String key) {
        int dot = key.indexOf('.');
        Node n = dot < 1 ? null : node(key.substring(0, dot));
        return "order".equals(key) || n != null && !n.unknown && AlcNodes.get(n.type).setting(key.substring(dot + 1)) != null;
    }

    /** Is it about a node that is here, even one, or a setting, only a newer Kinseam knows? */
    boolean about(String key) {
        int dot = key.indexOf('.');
        return "order".equals(key) || dot > 0 && node(key.substring(0, dot)) != null;
    }

    /** The same nodes, joined the same way? Where they stand, their previews and settings don't count */
    boolean sameNodes(AlcGraph o) {
        return bare().equals(o.bare());
    }

    private String bare() {
        AlcGraph g = copy();
        g.groups.clear();
        for (Node n : g.nodes) {
            n.x = n.y = 0;
            n.preview = false;
            n.like = "";
            n.open.clear();
            if (!n.unknown) {
                n.set.clear();
            }
        }
        g.order = "hand".equals(order) ? order : "back";
        return g.write("");
    }

    /** Stand the nodes, open the previews and group them as they are there */
    void placeLike(AlcGraph o) {
        groups.clear();
        for (Group q : o.groups) {
            groups.add(q.copy());
        }
        for (Node n : nodes) {
            Node q = o.node(n.id);
            if (q != null) {
                n.x = q.x;
                n.y = q.y;
                n.preview = q.preview;
                n.open.clear();
                n.open.addAll(q.open);
            }
        }
    }

    /** What is wrong with it, a line each: broken wires, nodes this version doesn't have, lines it couldn't read */
    public List<String> problems() {
        List<String> l = new ArrayList<String>();
        for (Node n : nodes) {
            if (n.unknown) {
                l.add(n.id + ": there is no node called " + n.type + " in this Kinseam. It is kept, and draws nothing.");
            }
        }
        for (Wire w : wires) {
            if (w.broken != null) {
                l.add(w.from + "." + w.out + " -> " + w.to + "." + w.in + ": " + w.broken);
            }
        }
        for (String k : kept) {
            Wire w = wire(k);
            if (w != null && node(w.from) != null && node(w.to) != null) {
                AlcNodes.Type a = AlcNodes.get(node(w.from).type), b = AlcNodes.get(node(w.to).type);
                boolean there = (a == null || a.socket(w.out, true) != null) && (b == null || b.takes(w.in) != null);
                l.add(w.from + "." + w.out + " -> " + w.to + "." + w.in + ": " + (there ? why(w)
                        : "there is no socket " + (a != null && a.socket(w.out, true) == null ? w.from + "." + w.out : w.to + "." + w.in) + "."));
                continue;
            }
            k = k.trim();
            l.add("Couldn't read (kept as it is): " + (k.length() > 100 ? k.substring(0, 100) + "..." : k));
        }
        return l;
    }

    // ---------------------------------------------------------------- text

    /** Is this text a node brush (not a list brush)? */
    public static boolean isGraph(String text) {
        return text != null && text.replaceFirst("^[\\s\\uFEFF]+", "").matches("(?s)nodebrush\\s*=.*");
    }

    /** The name in a node brush's text */
    static String nameIn(String text) {
        for (String line : text.split("\r?\n")) {
            if (line.matches("name\\s*=.*")) {
                return line.substring(line.indexOf('=') + 1).trim();
            }
        }
        return "";
    }

    public String write(String name) {
        StringBuilder b = new StringBuilder("nodebrush = 1\n");
        b.append("name = ").append(name).append('\n');
        if (!"back".equals(order)) {
            b.append("order = ").append(order).append('\n');
        }
        for (Node n : nodes) {
            b.append("node ").append(n.id).append(' ').append(n.type).append(' ').append(AlcRecipe.num(n.x)).append(' ').append(AlcRecipe.num(n.y)).append('\n');
            if (n.name.length() > 0) {
                b.append("set ").append(n.id).append(".name = ").append(n.name).append('\n');
            }
            if (n.pin > 0) {
                b.append("set ").append(n.id).append(".pin = ").append(n.pin).append('\n');
            }
            if (n.like.length() > 0) {
                b.append("set ").append(n.id).append(".like = ").append(n.like).append('\n');
            }
            if (n.preview) {
                b.append("set ").append(n.id).append(".preview = on\n");
            }
            if (!n.open.isEmpty()) {
                b.append("set ").append(n.id).append(".open = ").append(String.join(" ", n.open)).append('\n');
            }
            for (Map.Entry<String, String> e : n.set.entrySet()) {
                b.append("set ").append(n.id).append('.').append(e.getKey()).append(" = ").append(e.getValue()).append('\n');
            }
            if (n.drawing != null) {
                for (String l : n.drawing.lines(n.id)) {
                    b.append(l).append('\n');
                }
            }
        }
        Node end = brush();
        int k = 0;
        for (Wire w : wires) {
            boolean layer = end != null && w.to.equals(end.id) && AlcNodes.isLayer(w.in);
            b.append("wire ").append(w.from).append('.').append(w.out).append(" -> ").append(w.to).append('.').append(layer ? Integer.toString(++k) : w.in).append('\n');
        }
        for (Group q : groups) {
            b.append("group ").append(q.id).append(" = ").append(q.name).append('\n');
            b.append("group ").append(q.id).append(".nodes = ").append(String.join(" ", q.in)).append('\n');
            if (!q.front.isEmpty()) {
                b.append("group ").append(q.id).append(".front = ").append(String.join(" ", q.front)).append('\n');
            }
            if (q.open) {
                b.append("group ").append(q.id).append(".open = on\n");
            }
        }
        for (String l : kept) {
            b.append(l).append('\n');
        }
        return b.toString();
    }

    private static final String ID = "[A-Za-z0-9_-]{1,40}";
    /** wire a.o -> b.i; the Brush's own settings are two words, as out.flow.strength */
    private static final java.util.regex.Pattern WIRE = java.util.regex.Pattern.compile("\\s*wire\\s+(" + ID + ")\\.(" + ID + ")\\s*->\\s*(" + ID + ")\\.(" + ID + "(?:\\." + ID + ")?)\\s*");

    /** a line as the wire it is, or null */
    private static Wire wire(String line) {
        java.util.regex.Matcher m = WIRE.matcher(line);
        return m.matches() ? new Wire(m.group(1), m.group(2), m.group(3), m.group(4)) : null;
    }

    public static AlcGraph read(String text) {
        AlcGraph g = new AlcGraph();
        Map<String, Wire> wired = new LinkedHashMap<String, Wire>();   // by its line
        List<String> grouped = new ArrayList<String>();
        List<String> sets = new ArrayList<String>();   // after the nodes, whichever came first in the text
        Map<String, List<String>> svg = new LinkedHashMap<String, List<String>>();   // a node's drawing, a shape a line
        for (String line : (text == null ? "" : text.replace("\uFEFF", "")).split("\r?\n")) {
            String l = line.trim();
            if (l.length() == 0 || l.matches("(nodebrush|name)\\s*=.*")) {
                continue;
            }
            if (l.matches("order\\s*=.*") && AlcRecipe.indexOf(ORDERS, l.substring(l.indexOf('=') + 1).trim()) >= 0) {
                g.order = l.substring(l.indexOf('=') + 1).trim();
            } else if (l.startsWith("set ")) {
                sets.add(line);
            } else if (GROUP.matcher(l).matches()) {
                grouped.add(l);
            } else if (l.startsWith("svg ") && l.split("\\s+", 3).length == 3) {
                String id = l.split("\\s+", 3)[1];
                if (!svg.containsKey(id)) {
                    svg.put(id, new ArrayList<String>());
                }
                svg.get(id).add(line);
            } else if (!(l.startsWith("node ") && g.readNode(l.split("\\s+")))) {
                Wire w = wire(l);
                if (w != null) {
                    wired.remove(line);
                    wired.put(line, w);
                } else {
                    g.kept.add(line);
                }
            }
        }
        for (String line : sets) {
            if (!g.readSet(line.trim().substring(4))) {
                g.kept.add(line);
            }
        }
        for (Map.Entry<String, List<String>> e : svg.entrySet()) {
            Node n = g.node(e.getKey());
            if (n == null || !AlcNodes.SVG.equals(n.type)) {
                g.kept.addAll(e.getValue());
                continue;
            }
            List<String> bare = new ArrayList<String>(), bad = new ArrayList<String>();
            for (String line : e.getValue()) {
                bare.add(line.trim().split("\\s+", 3)[2]);
            }
            n.drawing = AlcDrawing.read(bare, bad);
            for (String b : bad) {
                g.kept.add("svg " + n.id + " " + b);
            }
        }
        if (!g.has(AlcNodes.PEN)) {
            g.nodes.add(0, new Node(g.freshId(AlcNodes.PEN), AlcNodes.PEN, 0, 0));
        }
        if (g.brush() == null) {
            g.nodes.add(new Node(g.freshId(AlcNodes.BRUSH), AlcNodes.BRUSH, 600, 0));
        }
        for (Node n : g.nodes) {
            if (AlcNodes.isPin(n.type) && (n.pin < 1 || n.pin > AlcRecipe.MAX_PINS || g.pin(n.pin) != n)) {
                n.pin = 0;
                n.pin = g.freePin();
            }
        }
        for (Map.Entry<String, Wire> w : wired.entrySet()) {
            if (!g.readWire(w.getValue())) {
                g.kept.add(w.getKey());
            }
        }
        AlcGraphRules.check(g);
        g.readGroups(grouped);
        return g;
    }

    /** group g1 = its name; group g1.nodes = a b c; group g1.front = a.size >c.o; group g1.open = on */
    private static final java.util.regex.Pattern GROUP = java.util.regex.Pattern.compile("group\\s+(" + ID + ")(?:\\.(nodes|front|open))?\\s*=(.*)");

    private void readGroups(List<String> lines) {
        Map<String, Group> as = new LinkedHashMap<String, Group>();
        boolean open = false;
        for (String l : lines) {
            java.util.regex.Matcher m = GROUP.matcher(l);
            m.matches();
            String id = m.group(1), what = m.group(2), v = m.group(3).trim();
            Group q = as.get(id);
            if (q == null) {
                q = new Group(node(id) == null && group(id) == null ? id : freshGroup());
                as.put(id, q);
                groups.add(q);
            }
            if (what == null) {
                q.name = clean(v);
            } else if ("open".equals(what)) {
                q.open = !open && "on".equals(v);
                open |= q.open;
            } else {
                for (String s : v.split("\\s+")) {
                    Node n = "nodes".equals(what) ? node(s) : null;
                    if ("front".equals(what) && s.length() > 0) {
                        q.front.add(s);
                    } else if (n != null && !AlcNodes.PEN.equals(n.type) && !AlcNodes.BRUSH.equals(n.type) && groupOf(s) == null) {
                        q.in.add(s);
                    }
                }
            }
        }
        fronts();
    }

    private boolean readNode(String[] w) {
        if (w.length != 5 || !w[1].matches(ID) || !w[2].matches(ID) || node(w[1]) != null || nodes.size() >= MAX_NODES
                || w[2].equals(AlcNodes.BRUSH) && brush() != null) {
            return false;
        }
        float x = number(w[3]), y = number(w[4]);
        nodes.add(new Node(w[1], w[2], place(x), place(y)));
        return true;
    }

    static float place(float v) {
        return Float.isNaN(v) ? 0 : Math.round(Math.max(-20000, Math.min(20000, v)));
    }

    private boolean readSet(String l) {
        int eq = l.indexOf('='), dot = l.indexOf('.');
        if (dot < 1 || eq < dot) {
            return false;
        }
        Node n = node(l.substring(0, dot).trim());
        String key = l.substring(dot + 1, eq).trim(), v = l.substring(eq + 1).trim();
        if (n == null) {
            return false;
        } else if (n.unknown) {
            n.set.put(key, v);
            return true;
        } else if (key.equals("name")) {
            n.name = clean(v);
            return true;
        } else if (key.equals("like")) {
            n.like = v.matches("[1-9]|(L[1-9]|path|flow|life)\\.[a-z]+") ? v : "";
            return true;
        } else if (key.equals("preview")) {
            n.preview = "on".equals(v);
            return true;
        } else if (key.equals("open")) {
            boolean all = true;
            for (String s : v.split("\\s+")) {
                all &= AlcNodes.sectionName(s) != null && n.open.add(s);
            }
            return all;
        } else if (key.equals("pin")) {
            float p = number(v);
            n.pin = AlcNodes.isPin(n.type) && p >= 1 && p <= AlcRecipe.MAX_PINS ? (int) p : 0;
            return true;
        }
        return put(n, key, v);
    }

    /** Why this wire by itself can't be used (null: it can) */
    private String why(Wire w) {
        AlcGraph g = new AlcGraph();
        g.nodes.addAll(nodes);
        Wire one = new Wire(w.from, w.out, w.to, w.in);
        g.wires.add(one);
        AlcGraphRules.check(g);
        return one.broken;
    }

    private boolean readWire(Wire w) {
        Node from = node(w.from), to = node(w.to);
        if (from == null || to == null || !from.unknown && AlcNodes.get(from.type).socket(w.out, true) == null
                || !to.unknown && AlcNodes.get(to.type).takes(w.in) == null) {
            return false;
        }
        if (to != brush() || !AlcNodes.isLayer(w.in)) {
            Wire has = into(w.to, w.in);
            if (has != null && why(has) == null && why(w) != null) {
                return false;   // one that can't be used doesn't push out one that can
            }
            wires.remove(has);   // a socket has one wire: the last
        }
        wires.add(w);
        return true;
    }
}
