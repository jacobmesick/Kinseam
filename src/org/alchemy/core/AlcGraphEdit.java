/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Locale;

/**
 * Kinseam: changing a node brush, with undo. No window: the node canvas, the browser and the menus all
 * come here, and AlcGraphRules decides what is allowed. The graph stays the same object throughout, so
 * the brush that holds it always has the latest.
 */
final class AlcGraphEdit {

    static final int STEPS = 80, NAME = 28;

    private final AlcGraph g;
    private final Runnable changed;
    private final Deque<AlcGraph> undo = new ArrayDeque<AlcGraph>(), redo = new ArrayDeque<AlcGraph>();
    /** as it was when a drag began, and how many begin()s are open */
    private AlcGraph before;
    private int open, version, looks;
    private String said = "";
    private boolean bad;
    private AlcGraphPins pins;
    private String fixed;

    AlcGraphEdit(AlcGraph g, Runnable changed) {
        this.g = g;
        this.changed = changed;
    }

    private void tell() {
        version++;
        looks++;
        changed.run();
    }

    /** Goes up with every change to what the brush draws: moving nodes about isn't one */
    int looks() {
        return looks;
    }

    /** Goes up with every change, so whoever draws the brush knows when to measure it again */
    int version() {
        return version;
    }

    /** The toolbar's pins, moved along with the brush's own */
    void pins(AlcGraphPins p) {
        pins = p;
    }

    AlcGraphPins pins() {
        return pins;
    }

    AlcGraph graph() {
        return g;
    }

    /** The last message, for the status line */
    String said() {
        return said;
    }

    /** Was it a refusal? */
    boolean refused() {
        return bad;
    }

    void say(String s) {
        said = s;
        bad = false;
    }

    void no(String why) {
        said = why;
        bad = true;
    }

    /** In a variation the nodes and wires are Base's: why they can't change here (null: they can) */
    void fixed(String why) {
        fixed = why;
    }

    /** True, and said(), when they can't */
    boolean isFixed() {
        if (fixed != null) {
            no(fixed);
        }
        return fixed != null;
    }

    private static String name(String type) {
        AlcNodes.Type t = AlcNodes.get(type);
        return t == null ? type : t.name;
    }

    // ---------------------------------------------------------------- undo

    /** A drag begins: everything until end() is one undo step */
    void begin() {
        if (open++ == 0) {
            before = g.copy();
        }
    }

    void end() {
        if (open == 1) {
            settle();
        }
        if (open > 0 && --open == 0) {
            AlcGraph was = before;
            before = null;
            if (!same(was)) {
                step(was);
            }
        }
    }

    /** The drag is given up: as it was when it began */
    void cancel() {
        if (open > 0) {
            open = 0;
            made.clear();
            AlcGraph was = before;
            before = null;
            if (!same(was)) {
                restore(was);
                tell();
            }
        }
    }

    /** nodes made since begin() */
    private final List<String> made = new ArrayList<String>();

    /** The groups follow: a new node between their nodes, or joined to one of the open one, is in it */
    private void settle() {
        for (String id : made) {
            AlcGraph.Group in = null;
            int ends = 0;
            boolean other = g.node(id) == null || g.groupOf(id) != null;
            for (AlcGraph.Wire w : g.wires) {
                if (w.from.equals(id) || w.to.equals(id)) {
                    AlcGraph.Group q = g.groupOf(w.from.equals(id) ? w.to : w.from);
                    other |= q == null || in != null && in != q;
                    in = q;
                    ends++;
                }
            }
            if (!other && in != null && (ends > 1 || in.open)) {
                in.in.add(id);
            }
        }
        made.clear();
        g.fronts();
    }

    private boolean same(AlcGraph was) {
        return was.write("").equals(g.write(""));
    }

    private void step(AlcGraph was) {
        undo.addLast(was);
        if (undo.size() > STEPS) {
            undo.removeFirst();
        }
        redo.clear();
    }

    private void done(boolean wiring) {
        if (wiring) {
            number();
            AlcGraphRules.check(g);
        }
        tell();
    }

    private void restore(AlcGraph was) {
        if (pins != null) {
            // only the pins this step moved: the toolbar may have moved the others since
            for (AlcGraph.Node n : was.nodes) {
                AlcGraph.Node now = g.node(n.id);
                if (AlcNodes.isPin(n.type) && now != null && now.type.equals(n.type)) {
                    if (g.num(now, "v") != was.num(n, "v")) {
                        pins.set(n.id, was.num(n, "v"));
                    }
                    if (AlcNodes.CPIN.equals(n.type) && !g.colour(now, "c").equals(was.colour(n, "c"))) {
                        pins.setColour(n.id, was.colour(n, "c"));
                    }
                }
            }
        }
        g.nodes.clear();
        g.nodes.addAll(was.nodes);
        g.wires.clear();
        g.wires.addAll(was.wires);
        g.order = was.order;
        g.groups.clear();
        g.groups.addAll(was.groups);
        AlcGraphRules.check(g);
    }

    private boolean go(Deque<AlcGraph> from, Deque<AlcGraph> to, String word) {
        if (open > 0 || from.isEmpty()) {
            return false;
        }
        to.addLast(g.copy());
        restore(from.removeLast());
        say(word);
        tell();
        return true;
    }

    boolean undo() {
        return go(undo, redo, "Undone.");
    }

    boolean redo() {
        return go(redo, undo, "Done again.");
    }

    boolean canUndo() {
        return !undo.isEmpty();
    }

    boolean canRedo() {
        return !redo.isEmpty();
    }

    // ---------------------------------------------------------------- nodes

    private AlcGraph.Node make(String type, float x, float y) {
        AlcGraph.Node n = new AlcGraph.Node(g.freshId(type, pins), type, Math.round(x), Math.round(y));
        if (AlcNodes.isPin(type)) {
            n.pin = g.freePin();
        }
        g.nodes.add(n);
        made.add(n.id);
        return n;
    }

    private boolean mayAdd(String type) {
        if (isFixed()) {
            return false;
        }
        String why = AlcNodes.get(type) == null ? AlcGraph.NEWER : AlcGraphRules.cannotAdd(g, type);
        if (why != null) {
            no(why);
        }
        return why == null;
    }

    /** null, and said(), when refused */
    AlcGraph.Node add(String type, float x, float y) {
        if (!mayAdd(type)) {
            return null;
        }
        begin();
        AlcGraph.Node n = make(type, x, y);
        say(name(type) + " added.");
        end();
        done(true);
        return n;
    }

    /** What a node of this type becomes on a wire: a pin on a colour wire is a colour pin. Null: it doesn't fit there */
    String onWire(String type, AlcGraph.Wire w) {
        AlcGraph.Node a = g.node(w.from);
        if (w.broken != null || a == null || a.unknown) {
            return null;
        }
        AlcNodes.Kind k = AlcNodes.get(a.type).socket(w.out, true).kind;
        String t = AlcNodes.PIN.equals(type) && k == AlcNodes.Kind.COLOUR ? AlcNodes.CPIN : type;
        AlcNodes.Type y = AlcNodes.get(t);
        return y != null && through(y) && y.in.get(0).kind == k ? t : null;
    }

    /** the first thing in and the first thing out are the same kind, so it can sit on a wire */
    private static boolean through(AlcNodes.Type t) {
        return !t.in.isEmpty() && !t.out.isEmpty() && t.in.get(0).kind == t.out.get(0).kind;
    }

    /** Slot a node into a wire */
    AlcGraph.Node addOnWire(String type, int wire, float x, float y) {
        return addOnWire(type, wire, x, y, 0, 0);
    }

    /** ...and make room for it: every node from this x on moves right by so much */
    AlcGraph.Node addOnWire(String type, int wire, float x, float y, float from, float by) {
        AlcGraph.Wire w = g.wires.get(wire);
        String t = onWire(type, w);
        if (t == null) {
            no(name(type) + " can't sit on that wire: it doesn't give out what it takes in.");
            return null;
        }
        if (!mayAdd(t)) {
            return null;
        }
        AlcNodes.Type k = AlcNodes.get(t);
        begin();
        AlcGraph.Group both = g.groupOf(w.from) == g.groupOf(w.to) ? g.groupOf(w.from) : null;
        Map<AlcGraph.Group, Float> lefts = new HashMap<AlcGraph.Group, Float>();
        for (AlcGraph.Node o : g.nodes) {
            AlcGraph.Group q = g.groupOf(o.id);
            lefts.put(q, Math.min(o.x, lefts.containsKey(q) ? lefts.get(q) : o.x));
        }
        for (AlcGraph.Node o : by > 0 ? g.nodes : new ArrayList<AlcGraph.Node>()) {
            AlcGraph.Group q = g.groupOf(o.id);   // seen from outside, a group moves as one
            o.x += (both == null || both == q) && (q == null || both != null ? o.x : lefts.get(q)) >= from ? by : 0;
        }
        AlcGraph.Node n = make(t, x, y);
        g.wires.set(wire, new AlcGraph.Wire(w.from, w.out, n.id, k.in.get(0).id));
        g.wires.add(wire + 1, new AlcGraph.Wire(n.id, k.out.get(0).id, w.to, w.in));
        say(AlcNodes.isPin(t) ? "Pinned. Its " + (AlcNodes.PIN.equals(t) ? "slider" : "swatch") + " is in Properties." : k.name + " added into that wire.");
        end();
        done(true);
        return n;
    }

    /** the first socket of a new node of this type that takes (or gives) what this one gives (or takes); null: none */
    private String socketFor(AlcNodes.Type t, String id, String port, boolean fromOutput) {
        AlcGraph.Node n = g.node(id);
        if (n == null || n.unknown || AlcGraphRules.cannotAdd(g, t.id) != null) {
            return null;
        }
        if (fromOutput) {
            AlcNodes.Socket s = AlcNodes.get(n.type).socket(port, true);
            for (AlcNodes.Socket i : t.in) {
                if (s != null && AlcGraphRules.direct(s.kind, t.id, i.id)) {
                    return i.id;
                }
            }
            for (AlcNodes.Setting i : t.settings) {
                if (s != null && AlcGraphRules.direct(s.kind, t.id, i.key)) {
                    return i.key;
                }
            }
        } else {
            for (AlcNodes.Socket o : t.out) {
                if (AlcGraphRules.direct(o.kind, n.type, port)) {
                    return o.id;
                }
            }
        }
        return null;
    }

    /** The nodes that go straight onto a socket */
    List<AlcNodes.Type> fits(String id, String port, boolean fromOutput) {
        List<AlcNodes.Type> l = new ArrayList<AlcNodes.Type>();
        for (AlcNodes.Type t : AlcNodes.all()) {
            if (socketFor(t, id, port, fromOutput) != null) {
                l.add(t);
            }
        }
        return l;
    }

    /** A node, joined to a socket already here */
    AlcGraph.Node addFrom(String type, String id, String port, boolean fromOutput, float x, float y) {
        AlcNodes.Type t = AlcNodes.get(type);
        String s = t == null ? null : socketFor(t, id, port, fromOutput);
        if (s == null) {
            if (mayAdd(type)) {
                no(name(type) + " doesn't fit there.");
            }
            return null;
        }
        begin();
        AlcGraph.Node n = make(type, x, y);
        boolean ok = fromOutput ? connect(id, port, n.id, s) : connect(n.id, s, id, port);
        if (!ok) {
            String why = said;
            cancel();
            no(why);
            return null;
        }
        end();
        done(true);
        return n;
    }

    /** False, and said(), if it must stay. A wire through it is joined back up */
    boolean delete(String id) {
        if (isFixed()) {
            return false;
        }
        String why = AlcGraphRules.cannotDelete(g, id);
        if (why != null) {
            no(why);
            return false;
        }
        begin();
        AlcGraph.Node n = g.node(id);
        boolean healed = remove(n);
        say((AlcNodes.isPin(n.type) ? "Pin" : name(n.type)) + (healed ? " deleted, and its wire joined back up." : " deleted.") + " Undo brings it back.");
        end();
        done(true);
        return true;
    }

    /** Take a node out. True if a wire through it was joined back up */
    private boolean remove(AlcGraph.Node n) {
        String id = n.id;
        AlcNodes.Type t = AlcNodes.get(n.type);
        AlcGraph.Wire in = t != null && through(t) ? g.into(id, t.in.get(0).id) : null;
        boolean healed = false;
        for (int i = g.wires.size() - 1; i >= 0; i--) {
            AlcGraph.Wire w = g.wires.get(i);
            if (w.to.equals(id)) {
                g.wires.remove(i);
            } else if (w.from.equals(id)) {
                if (in != null && in.broken == null && w.out.equals(t.out.get(0).id)) {
                    g.wires.set(i, new AlcGraph.Wire(in.from, in.out, w.to, w.in));
                    healed = true;
                } else {
                    g.wires.remove(i);
                }
            }
        }
        g.nodes.remove(n);
        return healed;
    }

    AlcGraph.Node duplicate(String id) {
        AlcGraph.Node n = g.node(id);
        if (n == null || !mayAdd(n.type)) {
            return null;
        }
        begin();
        AlcGraph.Node c = n.copy(g.freshId(n.type, pins));
        c.x += 30;
        c.y += 40;
        c.pin = AlcNodes.isPin(n.type) ? g.freePin() : 0;
        g.nodes.add(c);
        if (g.groupOf(id) != null) {
            g.groupOf(id).in.add(c.id);
        }
        say(name(n.type) + " duplicated.");
        end();
        done(true);
        return c;
    }

    /** Another drawing for a My SVG node */
    void draw(String id, AlcDrawing d) {
        if (isFixed()) {
            return;
        }
        AlcGraph.Node n = g.node(id);
        if (n != null) {
            begin();
            n.drawing = d;
            end();
            drew(d);
            done(false);
        }
    }

    /** A new My SVG node with its drawing. Null, and said(), when there is no room for one */
    AlcGraph.Node addDrawing(AlcDrawing d, float x, float y) {
        begin();
        AlcGraph.Node n = add(AlcNodes.SVG, x, y);
        if (n != null) {
            n.drawing = d;
            drew(d);
        }
        end();
        return n;
    }

    private void drew(AlcDrawing d) {
        say(d.name + ": " + d.size() + "." + (d.note.length() > 0 ? " " + d.note : ""));
    }

    void move(String id, float x, float y) {
        AlcGraph.Node n = g.node(id);
        if (n != null && (n.x != Math.round(x) || n.y != Math.round(y))) {
            begin();
            n.x = Math.round(x);
            n.y = Math.round(y);
            end();
            version++;
            changed.run();   // it draws as it did
        }
    }

    /** Open or close a node's preview. A node this version doesn't have has none */
    void preview(String id, boolean on) {
        previews(g.node(id) == null ? new ArrayList<AlcGraph.Node>() : Collections.singletonList(g.node(id)), on);
    }

    /** Open or close them all */
    void previews(boolean on) {
        previews(g.nodes, on);
    }

    private void previews(List<AlcGraph.Node> l, boolean on) {
        begin();
        boolean any = false;
        for (AlcGraph.Node n : l) {
            if (!n.unknown && n.preview != on) {
                n.preview = on;
                any = true;
            }
        }
        end();
        if (any) {
            version++;
            changed.run();   // it draws as it did
        }
    }

    /** Open or fold away a node's section */
    void fold(String id, String section, boolean open) {
        AlcGraph.Node n = g.node(id);
        if (n != null && !n.unknown && open != n.open.contains(section)) {
            begin();
            if (open) {
                n.open.add(section);
            } else {
                n.open.remove(section);
            }
            if (AlcNodes.MORE.equals(section)) {
                n.touched.clear();
            }
            end();
            version++;
            changed.run();   // it draws as it did
        }
    }

    boolean anyPreview() {
        for (AlcGraph.Node n : g.nodes) {
            if (n.preview) {
                return true;
            }
        }
        return false;
    }

    /** A setting, as text */
    void set(String id, String key, String value) {
        AlcGraph.Node n = g.node(id);
        if (n == null) {
            return;
        }
        begin();
        String was = n.set.get(key);
        AlcNodes.Setting touch = n.unknown ? null : AlcNodes.get(n.type).setting(key);
        if (touch != null && !n.touched.containsKey(key)) {
            n.touched.put(key, AlcNodes.above(g, n, touch));
        }
        boolean ok = g.put(n, key, value);
        if (ok && AlcNodes.isPin(n.type)) {
            if (AlcNodes.CPIN.equals(n.type) && "c".equals(key) && g.into(id, "a") != null && takeOver(n) == 0) {
                g.put(n, "v", "1");   // a colour was picked: show it
            }
            if (pins != null && !"affects".equals(key)) {
                pins.set(id, g.num(n, "v"));
                if (AlcNodes.CPIN.equals(n.type) && "c".equals(key)) {
                    pins.setColour(id, g.colour(n, "c"));
                }
            }
        }
        String now = n.set.get(key);
        boolean same = was == null ? now == null : was.equals(now);
        end();
        if (ok && !same) {
            AlcNodes.Setting s = AlcNodes.get(n.type).setting(key);
            say(name(n.type) + ", " + s.label + ": " + (now == null ? s.choices != null ? s.choices[s.first] : s.colour != null ? AlcGraph.hex(s.colour) : AlcRecipe.num(s.def) : now));
            done(false);
        }
    }

    private float takeOver(AlcGraph.Node n) {
        return pins == null ? g.num(n, "v") : pins.value(n.id, g.num(n, "v"));
    }

    /** A pin's name ("": after what it feeds) */
    void rename(String id, String name) {
        if (isFixed()) {
            return;
        }
        AlcGraph.Node n = g.node(id);
        String s = AlcGraph.clean(name);
        s = s.length() > NAME ? s.substring(0, NAME).trim() : s;
        if (n != null && AlcNodes.isPin(n.type) && !s.equals(n.name)) {
            begin();
            n.name = s;
            end();
            say("Named " + g.pinName(n) + ".");
            done(false);
        }
    }

    // ---------------------------------------------------------------- several at once

    /** the longest text that is read as nodes */
    static final int MOST_TEXT = 4 << 20;
    static final String ENDS_STAY = "The Pen path and the Brush stay.";
    static final String NO_NODES = "There are no copied nodes to paste.";

    private static String nodes(int n) {
        return n == 1 ? "1 node" : n + " nodes";
    }

    private static boolean end(AlcGraph.Node n) {
        return AlcNodes.PEN.equals(n.type) || AlcNodes.BRUSH.equals(n.type);
    }

    private List<AlcGraph.Node> these(Collection<String> ids) {
        List<AlcGraph.Node> l = new ArrayList<AlcGraph.Node>();
        for (AlcGraph.Node n : g.nodes) {
            if (ids.contains(n.id)) {
                l.add(n);
            }
        }
        return l;
    }

    /** Move them: each id, and where it goes */
    void move(Map<String, float[]> to) {
        boolean any = false;
        begin();
        for (Map.Entry<String, float[]> e : to.entrySet()) {
            AlcGraph.Node n = g.node(e.getKey());
            float x = Math.round(e.getValue()[0]), y = Math.round(e.getValue()[1]);
            if (n != null && (n.x != x || n.y != y)) {
                n.x = x;
                n.y = y;
                any = true;
            }
        }
        end();
        if (any) {
            version++;
            changed.run();   // it draws as it did
        }
    }

    void preview(Collection<String> ids, boolean on) {
        previews(these(ids), on);
    }

    /** Delete them, all but the ends. False, and said(), when nothing can go */
    boolean delete(Collection<String> ids) {
        if (isFixed()) {
            return false;
        }
        List<AlcGraph.Node> l = these(ids);
        String stays = "";
        int gone = 0;
        begin();
        for (AlcGraph.Node n : l) {
            if (AlcGraphRules.cannotDelete(g, n.id) != null) {
                stays = " " + ENDS_STAY;
            } else {
                remove(n);
                gone++;
            }
        }
        if (gone > 0) {
            say(nodes(gone) + " deleted." + stays + " Undo brings " + (gone == 1 ? "it" : "them") + " back.");
        }
        end();
        if (gone == 0) {
            no(l.isEmpty() ? "Select a node first." : ENDS_STAY);
            return false;
        }
        done(true);
        return true;
    }

    /** These nodes as a brush's text, with the wires between them. The ends only say where wires go. Null, and said(): nothing to copy */
    String copy(Collection<String> ids) {
        return copy(ids, true);
    }

    /** the same, without a word when it goes well */
    String copy(Collection<String> ids, boolean aloud) {
        AlcGraph c = new AlcGraph();
        int newer = 0, n = 0;
        for (AlcGraph.Node a : these(ids)) {
            if (a.unknown) {
                newer++;
            } else {
                AlcGraph.Node b = a.copy(a.id);
                b.preview = false;
                c.nodes.add(b);
                n += end(a) ? 0 : 1;
            }
        }
        if (n == 0) {
            no(newer > 0 ? AlcGraph.NEWER : c.nodes.isEmpty() ? "Select a node first." : ENDS_STAY + " Select other nodes to copy.");
            return null;
        }
        for (AlcGraph.Wire w : g.wires) {
            if (w.broken == null && c.node(w.from) != null && c.node(w.to) != null) {
                c.wires.add(new AlcGraph.Wire(w.from, w.out, w.to, w.in));
            }
        }
        for (AlcGraph.Group q : g.groups) {
            boolean all = true;
            for (String id : q.in) {
                all &= c.node(id) != null;
            }
            if (all) {
                AlcGraph.Group k = q.copy();
                k.open = false;
                c.groups.add(k);
            }
        }
        if (pins != null) {
            pins.keepIn(c);   // as they stand now
        }
        if (aloud) {
            say(nodes(n) + " copied." + left(newer));
        }
        return c.write("Copied nodes");
    }

    private static String left(int newer) {
        return newer == 0 ? "" : " " + nodes(newer) + " from a newer Kinseam left out.";
    }

    /** Put copied nodes in, their top left at x, y. Gives the new ids; none, and said(), when they can't all be */
    List<String> paste(String text, float x, float y) {
        if (isFixed()) {
            return new ArrayList<String>();
        }
        return put(text, x, y, false, " pasted.");
    }

    /** The same nodes again, a little to the right and down */
    List<String> duplicate(Collection<String> ids) {
        if (isFixed()) {
            return new ArrayList<String>();
        }
        String c = copy(ids);
        return c == null ? new ArrayList<String>() : put(c, 30, 40, true, " duplicated.");
    }

    /** by: x and y are how far from where the text has them */
    private List<String> put(String text, float x, float y, boolean by, String done) {
        List<String> made = new ArrayList<String>();
        if (text == null || text.length() > MOST_TEXT || !AlcGraph.isGraph(text)) {
            no(text != null && text.length() > MOST_TEXT ? "That is too much text to be copied nodes." : NO_NODES);
            return made;
        }
        int lines = 0;
        for (String l : text.split("\n")) {
            lines += l.trim().startsWith("node ") ? 1 : 0;
        }
        AlcGraph c = AlcGraph.read(text);
        List<AlcGraph.Node> l = new ArrayList<AlcGraph.Node>();
        int newer = 0, pinned = 0;
        float left = Float.MAX_VALUE, top = Float.MAX_VALUE;
        for (AlcGraph.Node n : c.nodes) {
            if (n.unknown) {
                newer++;
            } else if (!end(n)) {
                l.add(n);
                pinned += AlcNodes.isPin(n.type) ? 1 : 0;
                left = Math.min(left, n.x);
                top = Math.min(top, n.y);
            }
        }
        String why = l.isEmpty() ? newer > 0 ? AlcGraph.NEWER : NO_NODES : lines > AlcGraph.MAX_NODES || g.nodes.size() + l.size() > AlcGraph.MAX_NODES ? AlcGraphRules.NODES
                : pinned > 0 && g.count(AlcNodes.PIN) + g.count(AlcNodes.CPIN) + pinned > AlcRecipe.MAX_PINS ? AlcGraphRules.PINS : null;
        if (why != null) {
            no(why);
            return made;
        }
        float dx = by ? x : AlcGraph.place(x) - left, dy = by ? y : AlcGraph.place(y) - top;
        Map<String, String> as = new HashMap<String, String>();
        begin();
        for (AlcGraph.Node n : l) {
            AlcGraph.Node q = n.copy(g.freshId(n.type, pins));
            q.preview = false;
            q.x = AlcGraph.place(n.x + dx);
            q.y = AlcGraph.place(n.y + dy);
            q.pin = AlcNodes.isPin(n.type) ? g.freePin() : 0;
            g.nodes.add(q);
            as.put(n.id, q.id);
            made.add(q.id);
        }
        String pen = null;
        for (AlcGraph.Node n : g.nodes) {
            pen = pen == null && AlcNodes.PEN.equals(n.type) ? n.id : pen;
        }
        for (AlcGraph.Node n : c.nodes) {
            if (end(n)) {
                as.put(n.id, AlcNodes.PEN.equals(n.type) ? pen : g.brush().id);
            }
        }
        int layers = g.connected().size(), over = 0;
        for (AlcGraph.Wire w : c.wires) {
            if (w.broken != null || !as.containsKey(w.from) || !as.containsKey(w.to)) {
                continue;
            }
            boolean layer = w.to.equals(c.brush().id) && AlcNodes.isLayer(w.in);
            if (w.to.equals(c.brush().id) && !layer && g.into(g.brush().id, w.in) != null) {
                continue;   // that setting has a wire here already
            }
            if (layer && ++layers > AlcGraph.MAX_LAYERS) {
                over++;
                continue;
            }
            g.wires.add(new AlcGraph.Wire(as.get(w.from), w.out, as.get(w.to), w.in));
        }
        for (AlcGraph.Group q : c.groups) {
            AlcGraph.Group k = new AlcGraph.Group(g.freshGroup());
            k.name = q.name;
            for (String id : q.in) {
                if (as.containsKey(id)) {
                    k.in.add(as.get(id));
                }
            }
            for (String s : q.front) {
                int out = s.startsWith(">") ? 1 : 0, dot = s.indexOf('.');
                if (as.containsKey(s.substring(out, dot))) {
                    k.front.add(s.substring(0, out) + as.get(s.substring(out, dot)) + s.substring(dot));
                }
            }
            g.groups.add(k);
        }
        number();
        say((c.groups.size() == 1 && c.groups.get(0).in.size() == made.size() ? c.groups.get(0).name : nodes(made.size())) + done + left(newer) + (over > 0 ? " " + AlcGraphRules.LAYERS + " " + (over == 1 ? "One is" : over + " are") + " left unplugged." : ""));
        end();
        done(true);
        return made;
    }

    // ---------------------------------------------------------------- groups

    /** only how it looks changed: it draws as it did */
    private void looked(String s) {
        say(s);
        end();
        version++;
        changed.run();
    }

    private static final String NESTED = "A group can't go inside another yet. Take that group apart first (Ctrl+Shift+G).";

    /** Fold nodes into a group. Its id; null, and said(), when they can't be */
    String group(Collection<String> ids) {
        List<AlcGraph.Node> l = these(ids);
        boolean ends = false;
        for (AlcGraph.Node n : these(ids)) {
            if (g.groupOf(n.id) != null) {
                no(NESTED);
                return null;
            } else if (end(n)) {
                l.remove(n);
                ends = true;
            }
        }
        if (l.size() < 2) {
            no("Select two nodes or more to group them." + (ends ? " " + ENDS_STAY : ""));
            return null;
        }
        begin();
        AlcGraph.Group q = new AlcGraph.Group(g.freshGroup());
        q.name = "Group";
        for (AlcGraph.Node n : l) {
            q.in.add(n.id);
        }
        g.groups.add(q);
        for (int out = 1; out >= 0; out--) {   // the ways out first; loose ends too
            for (AlcGraph.Node n : l) {
                AlcNodes.Type t = AlcNodes.get(n.type);
                for (AlcNodes.Socket s : t == null ? new ArrayList<AlcNodes.Socket>() : out == 1 ? t.out : t.in) {
                    boolean used = false, crosses = false;
                    for (AlcGraph.Wire w : g.wires) {
                        if (out == 1 ? w.from.equals(n.id) : w.goesTo(n.id, s.id)) {
                            used = true;
                            crosses |= (out == 0 || w.out.equals(s.id)) && !q.in.contains(out == 1 ? w.to : w.from);
                        }
                    }
                    if (crosses || !used && (out == 1 ? s == t.out.get(0) : s.kind != AlcNodes.Kind.SIGNAL && s.kind != AlcNodes.Kind.COLOUR)) {
                        q.front.add((out == 1 ? ">" : "") + n.id + "." + s.id);
                    }
                }
            }
        }
        looked(nodes(l.size()) + " in a group. Double-click it to open it." + (ends ? " " + ENDS_STAY : ""));
        return q.id;
    }

    /** Take a group apart: its nodes stay where they are */
    void ungroup(String id) {
        AlcGraph.Group q = g.group(id);
        if (q != null) {
            begin();
            g.groups.remove(q);
            looked(q.name + " taken apart.");
        }
    }

    void nameGroup(String id, String name) {
        AlcGraph.Group q = g.group(id);
        String s = AlcGraph.clean(name);
        if (q != null && s.length() > 0 && !s.equals(q.name)) {
            begin();
            q.name = s;
            looked("Named " + s + ".");
        }
    }

    /** Open a group, or fold it. One is open at a time */
    void open(String id, boolean open) {
        AlcGraph.Group q = g.group(id);
        if (q != null && q.open != open) {
            begin();
            for (AlcGraph.Group o : g.groups) {
                o.open = open && o == q;
            }
            looked(open ? q.name + " is open. Double-click its title to fold it." : q.name + " folded.");
        }
    }

    /** Show a setting or a socket ("node.port") on the group's box, or no longer. One with a wire from outside stays */
    void front(String id, String what, boolean on) {
        AlcGraph.Group q = g.group(id);
        if (q != null && q.front.contains(what) != on && g.fronts(q, what)) {
            begin();
            if (on) {
                q.front.add(what);
            } else {
                q.front.remove(what);
            }
            looked(on ? "On the front of " + q.name + "." : "Off the front of " + q.name + ".");
        }
    }

    /** Put nodes into a group */
    void join(String id, Collection<String> ids) {
        AlcGraph.Group q = g.group(id);
        for (AlcGraph.Node n : these(ids)) {
            if (end(n) || g.groupOf(n.id) != null) {
                no(end(n) ? ENDS_STAY : NESTED);
                return;
            }
        }
        begin();
        for (AlcGraph.Node n : these(ids)) {
            q.in.add(n.id);
        }
        looked(nodes(ids.size()) + " put in " + q.name + ".");
    }

    /** Take nodes out of their group */
    void leave(Collection<String> ids) {
        begin();
        for (String id : ids) {
            if (g.groupOf(id) != null) {
                g.groupOf(id).in.remove(id);
            }
        }
        looked(nodes(ids.size()) + " taken out of the group.");
    }

    // ---------------------------------------------------------------- wires

    /** Join an output to a socket or setting, adding the nodes that must stand between. False, and said(), if it can't be */
    boolean connect(String from, String out, String to, String in) {
        if (isFixed()) {
            return false;
        }
        AlcGraphRules.Answer a = AlcGraphRules.connect(g, from, out, to, in);
        if (!a.ok) {
            no(a.why);
            return false;
        }
        boolean end = AlcNodes.BRUSH.equals(g.node(to).type) && AlcNodes.isLayer(in);
        AlcGraph.Wire now = end ? null : g.into(to, in);
        if (now != null && now.broken == null && now.from.equals(from) && now.out.equals(out)) {
            say("Connected.");
            return true;
        }
        begin();
        AlcGraph.Node first = g.node(from), last = g.node(to);
        List<String> added = new ArrayList<String>();
        for (int k = 0; k < a.between.size(); k++) {
            float f = (k + 1f) / (a.between.size() + 1);
            AlcNodes.Type t = AlcNodes.get(a.between.get(k));
            float[] p = room(first.x + (last.x - first.x) * f, first.y + (last.y - first.y) * f);
            AlcGraph.Node n = make(t.id, p[0], p[1]);
            g.wires.add(new AlcGraph.Wire(from, out, n.id, t.in.get(0).id));
            from = n.id;
            out = t.out.get(0).id;
            added.add(t.name);
        }
        AlcGraph.Wire w = new AlcGraph.Wire(from, out, to, in);
        if (end) {
            layer(w);
        } else {
            g.wires.remove(now);
            g.wires.add(w);
        }
        number();
        say(!added.isEmpty() ? "Connected, with " + join(added) + " added in between." : end && !"hand".equals(g.order) ? "Connected as layer " + g.connected().size() + "." : "Connected.");
        end();
        done(true);
        return true;
    }

    private static String join(List<String> l) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < l.size(); i++) {
            b.append(i == 0 ? "" : i == l.size() - 1 ? " and " : ", ").append(l.get(i));
        }
        return b.toString();
    }

    /** a place near here with no node on it */
    private float[] room(float x, float y) {
        for (int k = 0; k < g.nodes.size(); k++) {
            AlcGraph.Node n = g.nodes.get(k);
            if (Math.abs(n.x - x) < 206 && Math.abs(n.y - y) < 100) {
                y = n.y + 120;
                k = -1;
            }
        }
        return new float[]{x, y};
    }

    /** A wire into the Brush: the last layer, or by hand the place it was dropped on. One already in moves */
    private void layer(AlcGraph.Wire w) {
        for (AlcGraph.Wire q : g.connected()) {
            if (q.from.equals(w.from)) {
                g.wires.remove(q);
            }
        }
        List<AlcGraph.Wire> l = g.connected();
        int place = Math.round(AlcGraph.number(w.in)) - 1;
        if ("hand".equals(g.order) && place >= 0 && place < l.size()) {
            g.wires.add(g.wires.indexOf(l.get(place)), w);
        } else {
            g.wires.add(w);
        }
    }

    /** Layers are numbered 1, 2, 3 in the order they stand */
    private void number() {
        int k = 0;
        AlcGraph.Node b = g.brush();
        for (int i = 0; i < g.wires.size(); i++) {
            AlcGraph.Wire w = g.wires.get(i);
            if (w.to.equals(b.id) && AlcNodes.isLayer(w.in)) {
                String in = String.valueOf(++k);
                if (!w.in.equals(in)) {
                    AlcGraph.Wire n = new AlcGraph.Wire(w.from, w.out, w.to, in);
                    n.broken = w.broken;
                    g.wires.set(i, n);
                }
            }
        }
    }

    boolean disconnect(int wire) {
        if (isFixed()) {
            return false;
        }
        if (wire < 0 || wire >= g.wires.size()) {
            return false;
        }
        begin();
        g.wires.remove(wire);
        number();
        say("Unplugged.");
        end();
        done(true);
        return true;
    }

    /** back, front or hand. By hand starts as the layers look now */
    void order(String mode) {
        if (mode.equals(g.order) || AlcRecipe.indexOf(AlcGraph.ORDERS, mode) < 0) {
            return;
        }
        if (("hand".equals(mode) || "hand".equals(g.order)) && isFixed()) {
            return;   // arranging them is moving wires
        }
        begin();
        if ("hand".equals(mode) && "front".equals(g.order)) {
            List<AlcGraph.Wire> l = g.connected();
            g.wires.removeAll(l);
            Collections.reverse(l);
            g.wires.addAll(l);
        }
        g.order = mode;
        number();
        say("hand".equals(mode) ? "Use the arrows to arrange the layers, or drop a wire on the place you want." : "Layers are numbered in the order you connect them.");
        end();
        done(true);
    }

    /** By hand: a layer (0 the first) goes up or down */
    void moveLayer(int layer, int by) {
        if (isFixed()) {
            return;
        }
        List<AlcGraph.Wire> l = g.connected();
        int to = layer + by;
        if (layer < 0 || layer >= l.size() || to < 0 || to >= l.size()) {
            return;
        }
        begin();
        Collections.swap(g.wires, g.wires.indexOf(l.get(layer)), g.wires.indexOf(l.get(to)));
        number();
        say(String.format(Locale.ROOT, "Layer %d is now layer %d.", layer + 1, to + 1));
        end();
        done(true);
    }
}
