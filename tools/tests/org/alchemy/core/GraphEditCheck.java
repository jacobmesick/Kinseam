package org.alchemy.core;

import java.util.List;

/** Editing a node brush, without a window: adding, wiring, deleting, layer order and undo */
public class GraphEditCheck {

    static int fails, told;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static final String START = "nodebrush = 1\nnode k src-kick 0 0\nnode pen pen 0 200\nnode w wave 200 200\nnode r ribbon 400 200\nnode l layer 600 200\nnode out brush 800 200\n"
            + "wire pen.o -> w.a\nwire w.o -> r.a\nwire k.o -> r.width\nwire r.o -> l.a\nwire l.o -> out.1\n";

    static AlcGraphEdit edit(String text) {
        told = 0;
        return new AlcGraphEdit(AlcGraph.read(text), new Runnable() {

            public void run() {
                told++;
            }
        });
    }

    static String text(AlcGraphEdit e) {
        return e.graph().write("x");
    }

    static int wire(AlcGraphEdit e, String from, String to) {
        for (int i = 0; i < e.graph().wires.size(); i++) {
            AlcGraph.Wire w = e.graph().wires.get(i);
            if ((w.from + "." + w.out).equals(from) && (w.to + "." + w.in).equals(to)) {
                return i;
            }
        }
        return -1;
    }

    /** the layers' nodes, as numbered */
    static String layers(AlcGraphEdit e) {
        StringBuilder b = new StringBuilder();
        for (AlcGraph.Wire w : e.graph().connected()) {
            b.append(w.in).append(w.from).append(' ');
        }
        return b.toString().trim();
    }

    static boolean has(List<AlcNodes.Type> l, String id) {
        for (AlcNodes.Type t : l) {
            if (t.id.equals(id)) {
                return true;
            }
        }
        return false;
    }

    static void previews() {
        AlcGraphEdit e = edit(START + "node zz sparkle 0 0\n");
        String start = text(e);
        int looks = e.looks(), version = e.version();
        e.preview("r", true);
        need(e.graph().node("r").preview && told == 1 && e.version() > version && e.looks() == looks, "a preview opens: the brush changed, and draws the same");
        String open = text(e);
        need(open.equals(start.replace("node r ribbon 400 200\n", "node r ribbon 400 200\nset r.preview = on\n")), "it is saved with the brush, and nothing else is");
        e.preview("r", true);
        need(told == 1 && e.undo() && text(e).equals(start) && !e.canUndo(), "opening an open one is no step; undo closes it");
        need(e.redo() && text(e).equals(open), "redo opens it");
        AlcGraph.Node c = e.duplicate("r");
        need(c != null && !c.preview && e.graph().node("r").preview, "a duplicate's is closed");
        e.undo();
        e.previews(true);
        int n = 0;
        for (AlcGraph.Node q : e.graph().nodes) {
            n += q.preview ? 1 : 0;
        }
        need(n == 6 && !e.graph().node("zz").preview && e.anyPreview(), "all open, but for a node this version doesn't have: " + n);
        need(e.undo() && text(e).equals(open), "as one step");
        e.previews(false);
        need(text(e).equals(start) && !e.anyPreview(), "all closed");
        e.preview("nobody", true);
        e.preview("zz", true);
        need(text(e).equals(start), "no node, or a newer one: nothing happens");
    }

    public static void main(String[] args) {
        previews();
        AlcGraphEdit e = edit(START);
        String start = text(e);

        // ---- slotting in, and healing
        AlcGraph.Node s = e.addOnWire("smooth", wire(e, "pen.o", "w.a"), 90, 180);
        need(s != null && wire(e, "pen.o", s.id + ".a") >= 0 && wire(e, s.id + ".o", "w.a") >= 0 && wire(e, "pen.o", "w.a") < 0, "a node dropped on a wire slots in: " + e.said());
        need(told == 1, "and says it changed, once (" + told + ")");
        need(e.delete(s.id) && wire(e, "pen.o", "w.a") >= 0 && e.said().contains("joined back up"), "deleting it joins the wire back up: " + e.said());
        need(e.undo() && e.graph().node(s.id) != null && e.undo() && text(e).equals(start), "two undos: as it began");
        need(!e.undo(), "and no further");
        need(e.redo() && e.redo() && !e.redo() && text(e).equals(start), "two redos");
        need(e.delete("r") && wire(e, "w.o", "l.a") < 0 && e.graph().into("l", "a") == null, "a Ribbon turns a path into marks, so nothing joins up: " + e.said());
        e.undo();
        need(e.addOnWire("dots", wire(e, "w.o", "r.a"), 0, 0) == null && e.said().length() > 10 && text(e).equals(start), "marks can't slot into a path: " + e.said());
        AlcGraph.Node p = e.addOnWire(AlcNodes.PIN, wire(e, "k.o", "r.width"), 0, 0);
        need(p != null && p.pin == 1 && e.graph().pinName(p).equals("Ribbon width"), "a pin on a signal wire");

        // ---- connecting
        e = edit(START);
        int steps = told;
        need(!e.connect("l", "o", "w", "a") && e.said().equals(AlcGraphRules.ONLY_BRUSH) && text(e).equals(start) && told == steps, "a refused wire changes nothing: " + e.said());
        need(!e.connect("w", "o", "w", "a") && e.said().equals(AlcGraphRules.LOOP) && wire(e, "pen.o", "w.a") >= 0, "and the old wire stays: " + e.said());
        need(!e.undo(), "a refusal is no undo step");
        need(e.connect("pen", "o", "r", "a") && wire(e, "w.o", "r.a") < 0 && wire(e, "pen.o", "r.a") >= 0, "a new wire takes the old one's place");
        e.undo();
        need(text(e).equals(start), "and undo brings it back");
        need(e.connect("pen", "o", "w", "a") && !e.undo(), "the wire that is there already is no change");
        // between
        AlcGraph.Node d = e.add("stamps", 400, 400);
        e.connect("pen", "o", d.id, "a");
        AlcGraph.Wire in = e.graph().into(d.id, "a");
        AlcGraph.Node al = e.graph().node(in.from);
        need(al.type.equals("along") && al.x > 150 && al.x < 250 && al.y >= 290 && e.said().contains("Points along added in between"), "a path into Stamps gets Points along halfway: " + al.x + ", " + al.y + "; " + e.said());
        e.undo();
        need(e.graph().into(d.id, "a") == null && e.graph().nodes.size() == 7, "undone together");
        need(e.connect("pen", "o", "out", "2") && layers(e).split(" ").length == 2 && e.graph().nodes.size() == 9, "a path into the Brush gets a Ribbon and a Layer: " + e.said());

        // ---- layers number themselves
        e = edit(START);
        AlcGraph.Node l2 = e.add(AlcNodes.LAYER, 600, 300), l3 = e.add(AlcNodes.LAYER, 600, 400);
        e.connect(l2.id, "o", "out", "1");
        e.connect(l3.id, "o", "out", "1");
        String all = "1l 2" + l2.id + " 3" + l3.id;
        need(layers(e).equals(all) && e.said().contains("layer 3"), "a new layer never knocks one out: " + layers(e) + "; " + e.said());
        e.disconnect(wire(e, l2.id + ".o", "out.2"));
        need(layers(e).equals("1l 2" + l3.id), "a gap closes: " + layers(e));
        e.connect(l2.id, "o", "out", "1");
        need(layers(e).equals("1l 2" + l3.id + " 3" + l2.id), "plugged in again, it is the last");
        e.connect("l", "o", "out", "1");
        need(layers(e).equals("1" + l3.id + " 2" + l2.id + " 3l"), "one already in moves to the end: " + layers(e));
        need(e.graph().layers().get(0).from.equals(l3.id), "first at the back");
        e.order("front");
        need(e.graph().layers().get(0).from.equals("l"), "or first in front");
        e.order("hand");
        need(e.graph().layers().get(0).from.equals("l") && layers(e).startsWith("1l"), "By hand starts as they look now: " + layers(e));
        e.connect(l3.id, "o", "out", "1");
        need(layers(e).equals("1" + l3.id + " 2l 3" + l2.id), "By hand, a wire dropped on a place goes there: " + layers(e));
        e.moveLayer(0, 1);
        need(layers(e).equals("1l 2" + l3.id + " 3" + l2.id), "and arrows move it: " + layers(e));
        steps = told;
        e.moveLayer(0, -1);
        need(told == steps && layers(e).startsWith("1l"), "the first goes no further");
        e.undo();
        need(layers(e).startsWith("1" + l3.id), "undone");

        // ---- one drag, one step
        e = edit(START);
        e.begin();
        for (int k = 1; k < 30; k++) {
            e.set("r", "width", "" + k);
        }
        e.end();
        need(e.graph().num(e.graph().node("r"), "width") == 29 && e.undo() && text(e).equals(start) && !e.undo(), "a slider drag is one undo step");
        e.begin();
        e.end();
        need(!e.undo() && e.redo(), "a drag that went nowhere is none, and Redo is still there");
        e.undo();
        e.begin();
        e.move("r", 500, 500);
        e.cancel();
        need(text(e).equals(start) && !e.undo(), "a drag given up leaves nothing");
        e.set("r", "width", "7");
        e.undo();
        e.set("r", "width", "8");
        need(!e.redo(), "a new edit ends Redo");
        for (int k = 0; k < 100; k++) {
            e.set("r", "width", "" + (10 + k % 2));
        }
        int back = 0;
        while (e.undo()) {
            back++;
        }
        need(back == 80, "80 steps (" + back + ")");

        // ---- what stays
        e = edit(START);
        need(!e.delete("out") && e.said().equals(AlcGraphRules.BRUSH_STAYS) && !e.delete("pen") && e.said().equals(AlcGraphRules.PEN_STAYS), "the Brush and the last Pen path stay");
        need(e.add(AlcNodes.BRUSH, 0, 0) == null && e.duplicate("out") == null, "one Brush");
        AlcGraph.Node pen2 = e.duplicate("pen");
        need(pen2 != null && pen2.x == 30 && pen2.y == 240 && e.delete("pen"), "with a second Pen path, the first may go");

        // ---- pins
        e = edit(START);
        for (int k = 0; k < 8; k++) {
            e.add(k % 2 == 0 ? AlcNodes.PIN : AlcNodes.CPIN, 0, 0);
        }
        need(e.add(AlcNodes.PIN, 0, 0) == null && e.said().equals(AlcGraphRules.PINS), "eight pins: " + e.said());
        e.delete(e.graph().pin(3).id);
        need(e.graph().pin(4) != null && e.duplicate(e.graph().pin(8).id).pin == 3, "a new one takes the free place");
        e = edit(START + "node m mine 0 0\nwire m.o -> l.c\n");
        AlcGraph.Node cp = e.addOnWire(AlcNodes.PIN, wire(e, "m.o", "l.c"), 0, 0);
        need(cp != null && cp.type.equals(AlcNodes.CPIN) && wire(e, "m.o", cp.id + ".a") >= 0, "a pin on a colour wire is a colour pin");
        e.set(cp.id, "c", "#112233");
        need(e.graph().num(cp, "v") == 1 || e.graph().num(e.graph().node(cp.id), "v") == 1, "picking its colour shows it");
        e.undo();
        need(e.graph().num(e.graph().node(cp.id), "v") == 0, "in one step");
        e.rename(cp.id, "  A very long name for a pin that goes on and on  ");
        need(e.graph().node(cp.id).name.length() <= 28 && e.graph().node(cp.id).name.startsWith("A very"), "a name: " + e.graph().node(cp.id).name);
        AlcGraphPins pins = new AlcGraphPins();
        e = edit(START + "node a pin 0 0\n");
        e.pins(pins);
        e.set("a", "v", "1.5");
        need(pins.value("a", 9) == 1.5f, "a pin moved here moves the toolbar's");
        e.undo();
        need(pins.value("a", 9) == 1, "and so does undo");
        pins.set("a", 0.3f);
        e.set("r", "width", "33");
        e.undo();
        need(pins.value("a", 9) == 0.3f, "undoing something else leaves it where the toolbar put it");

        // ---- what fits
        e = edit(START);
        for (AlcNodes.Type t : AlcNodes.all()) {
            for (String[] from : new String[][]{{"k", "o", "out"}, {"pen", "o", "out"}, {"r", "o", "out"}, {"l", "o", "out"}, {"r", "a", "in"}, {"r", "width", "in"}, {"l", "a", "in"}, {"l", "c", "in"}, {"out", "2", "in"}}) {
                boolean out = from[2].equals("out"), offered = has(e.fits(from[0], from[1], out), t.id);
                if (offered) {
                    String was = text(e);
                    AlcGraph.Node n = e.addFrom(t.id, from[0], from[1], out, 300, 300);
                    boolean joined = false;
                    for (AlcGraph.Wire w : e.graph().wires) {
                        joined |= n != null && w.broken == null && (out ? w.to.equals(n.id) && w.from.equals(from[0]) : w.from.equals(n.id) && w.to.equals(from[0]) && w.in.equals(from[1]));
                    }
                    if (!joined || e.graph().nodes.size() != 7 || !e.undo() || !text(e).equals(was)) {
                        need(false, t.id + " was offered for " + from[0] + "." + from[1] + ": " + e.said());
                    }
                }
            }
        }
        need(e.fits("l", "o", true).isEmpty(), "nothing new takes a layer");
        need(has(e.fits("out", "2", false), AlcNodes.LAYER) && e.fits("out", "2", false).size() == 1, "only a Layer fits the Brush");
        need(has(e.fits("k", "o", true), "ribbon") && has(e.fits("pen", "o", true), "grow") && !has(e.fits("pen", "o", true), "mine"), "a signal fits any node with a setting");

        // ---- broken wires mend
        e = edit(START + "node s smooth 0 0\nwire w.o -> s.a\nwire s.o -> w.a\n");
        boolean broken = false;
        for (AlcGraph.Wire w : e.graph().wires) {
            broken |= w.broken != null;
        }
        e.disconnect(wire(e, "w.o", "s.a"));
        need(broken && e.graph().into("w", "a").broken == null, "a loop from a file mends when its other wire goes");
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
