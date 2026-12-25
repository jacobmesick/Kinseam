package org.alchemy.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Changing several nodes of a brush at once, without a window: move, delete, copy, paste, duplicate, previews */
public class GraphGroupCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static final String VINE = "nodebrush = 1\nnode pen pen 0 0\nnode k src-kick 0 200\nnode w wave 235 0\nset w.wave = 33\nnode g grow 470 0\nnode t taper 705 0\nnode r ribbon 940 0\nset r.width = 21\nset r.preview = on\n"
            + "node l layer 1175 0\nset l.c1 = #204060\nnode r2 ribbon 940 200\nnode l2 layer 1175 200\nset l2.c1 = #a0b0c0\nnode out brush 1410 0\n"
            + "wire pen.o -> w.a\nwire w.o -> g.a\nwire g.o -> t.a\nwire t.o -> r.a\nwire k.o -> r.width\nwire r.o -> l.a\nwire l.o -> out.1\nwire w.o -> r2.a\nwire r2.o -> l2.a\nwire l2.o -> out.2\n";
    static final String PLAIN = GraphEditCheck.START;

    static AlcGraphEdit edit(String t) {
        return GraphEditCheck.edit(t);
    }

    static String text(AlcGraphEdit e) {
        return e.graph().write("x");
    }

    static AlcGraph.Wire in(AlcGraphEdit e, String id, String port) {
        return e.graph().into(id, port);
    }

    static List<String> ids(String... s) {
        return Arrays.asList(s);
    }

    /** the new nodes of a type, in the order made */
    static List<String> of(AlcGraphEdit e, List<String> l, String type) {
        List<String> r = new ArrayList<String>();
        for (String id : l) {
            if (e.graph().node(id).type.equals(type)) {
                r.add(id);
            }
        }
        return r;
    }

    static void one(String what, AlcGraphEdit e, String was) {
        String now = text(e);
        need(!now.equals(was) && e.undo() && text(e).equals(was) && !e.canUndo() && e.redo() && text(e).equals(now), what + " is one undo step");
        e.undo();
    }

    static void changes() {
        AlcGraphEdit e = edit(VINE);
        String was = text(e);
        int looks = e.looks();
        Map<String, float[]> to = new HashMap<String, float[]>();
        to.put("g", new float[]{500, 10});
        to.put("t", new float[]{735, 10});
        to.put("nobody", new float[]{0, 0});
        e.move(to);
        need(e.graph().node("g").x == 500 && e.graph().node("t").x == 735 && e.graph().node("t").y == 10 && e.looks() == looks && GraphEditCheck.told == 1, "two move, and it draws the same");
        one("moving two", e, was);
        int told = GraphEditCheck.told;
        e.move(new HashMap<String, float[]>());
        need(GraphEditCheck.told == told, "moving none is no change");

        e = edit(VINE);
        need(e.delete(ids("g", "t")) && in(e, "r", "a") != null && in(e, "r", "a").from.equals("w") && e.graph().node("t") == null, "deleting two in a row joins the wire back up over both: " + e.said());
        need(GraphEditCheck.told == 1, "and says it changed once");
        one("deleting two", e, was);
        need(e.delete(ids("pen", "r", "l", "out")) && e.graph().node("pen") != null && e.graph().brush() != null && e.graph().node("r") == null && e.said().contains("The Pen path and the Brush stay."),
                "the ends stay, the rest goes: " + e.said());
        e.undo();
        need(!e.delete(ids("pen", "out")) && e.refused() && text(e).equals(was), "the ends alone: refused: " + e.said());

        e.preview(ids("g", "t", "r"), true);
        need(e.graph().node("g").preview && e.graph().node("t").preview && e.graph().node("r").preview, "three previews open");
        one("opening three previews", e, was);
    }

    static void copies() {
        AlcGraphEdit e = edit(VINE), p = edit(PLAIN);
        String was = text(e), there = text(p);
        String c = e.copy(ids("r", "g", "t"));
        need(AlcGraph.isGraph(c) && text(e).equals(was) && !e.canUndo() && e.said().equals("3 nodes copied."), "copying changes nothing: " + e.said());
        List<String> l = p.paste(c, 1000, 500);
        String g = of(p, l, "grow").get(0), t = of(p, l, "taper").get(0), r = of(p, l, "ribbon").get(0);
        need(l.size() == 3 && in(p, t, "a").from.equals(g) && in(p, r, "a").from.equals(t) && in(p, g, "a") == null && in(p, r, "width") == null, "wires among them come along, others don't");
        AlcGraph.Node n = p.graph().node(r);
        need(p.graph().node(g).x == 1000 && p.graph().node(g).y == 500 && n.x == 1470 && n.y == 500, "where they were put, in the same shape");
        need("21".equals(n.set.get("width")) && !n.preview, "with their settings, the preview closed");
        need(p.graph().connected().size() == 1, "no layer is added");
        one("pasting", p, there);

        c = e.copy(ids("pen", "w", "r2", "l2", "r", "l", "out", "g", "t"));
        l = p.paste(c, 0, 600);
        need(l.size() == 7, "the ends aren't pasted: " + l + " " + p.said());
        String w = of(p, l, "wave").get(0);
        need(in(p, w, "a") != null && in(p, w, "a").from.equals("pen") && "33".equals(p.graph().node(w).set.get("wave")), "fed by this brush's Pen path");
        List<AlcGraph.Wire> q = p.graph().connected();
        need(q.size() == 3 && q.get(0).from.equals("l") && "#204060".equalsIgnoreCase(p.graph().node(q.get(1).from).set.get("c1"))
                && "#a0b0c0".equalsIgnoreCase(p.graph().node(q.get(2).from).set.get("c1")) && q.get(2).in.equals("3"), "two new layers, after the one there, in their order");
        p.undo();
        need(text(p).equals(there), "one step too");

        e = edit(PLAIN);
        l = e.duplicate(ids("w", "r", "pen"));
        need(l.size() == 2 && e.graph().node(l.get(0)).x == e.graph().node(l.get(0).startsWith("wave") ? "w" : "r").x + 30, "duplicates stand 30 to the right");
        need(in(e, of(e, l, "ribbon").get(0), "a").from.equals(of(e, l, "wave").get(0)) && in(e, of(e, l, "wave").get(0), "a").from.equals("pen"), "wired as the originals: " + e.said());
        one("duplicating", e, there);

        // by hand: still after those there
        p = edit(PLAIN.replace("nodebrush = 1\n", "nodebrush = 1\norder = hand\n"));
        p.paste(edit(VINE).copy(ids("l", "out")), 0, 0);
        need(p.graph().connected().size() == 2 && p.graph().connected().get(0).from.equals("l"), "arranged by hand, a pasted layer comes last");

        // a whole brush file's text
        p = edit(PLAIN);
        l = p.paste(VINE, 0, 600);
        need(l.size() == 8 && p.graph().connected().size() == 3, "a brush file's text pastes whole: " + p.said());
    }

    static void parts() {
        AlcGraphEdit e = edit(PLAIN), p = edit(PLAIN);
        AlcGraph.Node a = e.addOnWire(AlcNodes.PIN, GraphEditCheck.wire(e, "k.o", "r.width"), 0, 0);
        e.rename(a.id, "Fatness");
        e.set(a.id, "v", "1.5");
        AlcGraph.Node s = e.add(AlcNodes.SVG, 0, 400);
        e.draw(s.id, AlcDrawing.read(Collections.singletonList("#d03020 255 M0 0L20 10L0 20Z"), new ArrayList<String>()));
        p.addOnWire(AlcNodes.PIN, GraphEditCheck.wire(p, "k.o", "r.width"), 0, 0);
        List<String> l = p.paste(e.copy(ids(a.id, s.id)), 0, 700);
        AlcGraph.Node b = p.graph().node(of(p, l, AlcNodes.PIN).get(0)), d = p.graph().node(of(p, l, AlcNodes.SVG).get(0));
        need(b.pin == 2 && b.name.equals("Fatness") && p.graph().num(b, "v") == 1.5f, "a pin takes the next free place, with its name and value");
        need(d.drawing != null && d.drawing.lines("s").equals(e.graph().node(s.id).drawing.lines("s")), "a drawing comes along");
    }

    static void limits() {
        StringBuilder b = new StringBuilder(PLAIN);
        for (int i = 0; i < 7; i++) {
            b.append("node p").append(i).append(" pin 0 ").append(600 + i * 100).append('\n');
        }
        AlcGraphEdit e = edit(b.toString());
        String was = text(e), two = edit(PLAIN + "node q1 pin 0 0\nnode q2 pin 0 0\nnode d dots 0 0\n").copy(ids("q1", "q2", "d"));
        need(e.paste(two, 0, 0).isEmpty() && e.refused() && e.said().equals(AlcGraphRules.PINS) && text(e).equals(was) && !e.canUndo(), "two pins into one free place: none of it, and why: " + e.said());

        b = new StringBuilder(PLAIN);
        for (int i = 0; i < 193; i++) {
            b.append("node d").append(i).append(" dots 0 ").append(i * 100).append('\n');
        }
        e = edit(b.toString());
        was = text(e);
        need(e.graph().nodes.size() == 199 && e.paste(edit(VINE).copy(ids("r", "l")), 0, 0).isEmpty() && e.said().equals(AlcGraphRules.NODES) && text(e).equals(was), "two nodes into one free place: none, and why");
        need(e.duplicate(ids("w", "r")).isEmpty() && e.said().equals(AlcGraphRules.NODES) && text(e).equals(was), "nor by duplicating");
        for (int i = 193; i < 400; i++) {
            b.append("node d").append(i).append(" dots 0 0\n");
        }
        e = edit(PLAIN);
        was = text(e);
        need(e.paste(b.toString(), 0, 0).isEmpty() && e.said().equals(AlcGraphRules.NODES) && text(e).equals(was), "a text with 400 nodes isn't pasted in part");

        b = new StringBuilder(PLAIN);
        for (int i = 2; i <= 15; i++) {
            b.append("node y").append(i).append(" layer 0 ").append(i * 100).append("\nwire y").append(i).append(".o -> out.").append(i).append('\n');
        }
        e = edit(b.toString());
        List<String> l = e.paste(edit(VINE).copy(ids("l", "l2", "out")), 0, 0);
        int broken = 0;
        for (AlcGraph.Wire w : e.graph().wires) {
            broken += w.broken != null ? 1 : 0;
        }
        need(l.size() == 2 && e.graph().connected().size() == 16 && broken == 0 && e.said().contains(AlcGraphRules.LAYERS), "of two layers one fits, the other is left unplugged: " + e.said());
    }

    static void strange() {
        AlcGraphEdit e = edit(PLAIN);
        String was = text(e);
        char[] big = new char[5 << 20];
        Arrays.fill(big, 'x');
        for (String t : new String[]{null, "", "hello", "C:\\brushes\\x.nodebrush", "name = List Vine\nlayer = grow\n", "nodebrush = 1\n" + new String(big), "nodebrush = 1\n", "nodebrush = 1\nnode pen pen 0 0\nnode out brush 0 0\n"}) {
            need(e.paste(t, 0, 0).isEmpty() && e.refused() && e.said().length() > 10 && text(e).equals(was) && !e.canUndo(), "not nodes: " + e.said());
        }
        List<String> l = e.paste("nodebrush = 1\nnode z sparkle 0 0\nnode a smooth 0 0\nnode b smooth 200 0\nset a.nonsense = 1\nrubbish\nwire a.o -> b.a\nwire b.o -> a.a\nwire z.o -> a.a\n", Float.NaN, 1e30f);
        need(l.size() == 2 && e.graph().node("z") == null && e.said().contains("newer"), "one from a newer Kinseam is left out, and it says so: " + e.said());
        int loop = 0;
        for (AlcGraph.Wire w : e.graph().wires) {
            loop += w.broken != null ? 1 : 0;
        }
        need(loop == 0 && e.graph().kept.isEmpty(), "no wire that can't be used, no line that can't be read");
        float x = e.graph().node(l.get(0)).x, y = e.graph().node(l.get(0)).y;
        need(Math.abs(x) <= 20000 && Math.abs(y) <= 20000, "and a place that exists");
        e.undo();
        need(text(e).equals(was), "undone whole");
        need(e.copy(ids("pen", "out")) == null && e.refused(), "the ends alone can't be copied: " + e.said());
        need(e.copy(ids("nobody")) == null && e.copy(new ArrayList<String>()) == null && e.duplicate(ids("nobody")).isEmpty() && !e.delete(ids("nobody")), "nor what isn't there");
        e = edit(PLAIN + "node zz sparkle 0 0\n");
        String c = e.copy(ids("zz", "r"));
        need(c != null && !c.contains("sparkle") && e.said().contains("newer"), "a newer node is left out of a copy: " + e.said());
    }

    /** a pin whose id was used before must not stand where the old one was moved to */
    static void pinsAgain() {
        AlcGraphPins pins = new AlcGraphPins();
        AlcGraphEdit from = edit("nodebrush = 1\nnode pen pen 0 0\nnode p pin 0 0\nset p.v = 0.5\npin p = 1\nnode q colourpin 0 200\nset q.c = #112233\npin q = 2\nnode out brush 900 0\n".replace("colourpin", AlcNodes.CPIN).replace("p pin ", "p " + AlcNodes.PIN + " "));
        String two = from.copy(ids("p", "q"));
        for (int how = 0; how < 3; how++) {
            AlcGraphEdit e = edit(PLAIN);
            e.pins(pins = new AlcGraphPins());
            String a = e.add(AlcNodes.PIN, 0, 0).id, b = e.add(AlcNodes.CPIN, 0, 300).id;
            pins.set(a, 1.8f);   // moved on the toolbar
            pins.setColour(b, java.awt.Color.RED);
            e.delete(ids(a, b));
            if (how == 0) {
                List<String> l = e.paste(two, 0, 0);
                AlcGraph g = e.graph();
                need(l.size() == 2 && pins.value(l.get(0), g.num(g.node(l.get(0)), "v")) == 0.5f, "a pasted pin stands where it was copied, not where a deleted one was");
                need(pins.colour(l.get(1), g.colour(g.node(l.get(1)), "c")).getRGB() == 0xff112233, "a pasted colour pin too");
                e.undo();
            } else if (how == 1) {
                AlcGraph.Node n = e.add(AlcNodes.PIN, 0, 0);
                need(pins.value(n.id, e.graph().num(n, "v")) == e.graph().num(n, "v"), "and a new pin where it was made");
                e.undo();
            }
            e.undo();
            need(e.graph().node(a) != null && pins.value(a, 0) == 1.8f && pins.colour(b, null).equals(java.awt.Color.RED), "undone, the deleted pins stand where they did");
        }
    }

    public static void main(String[] a) {
        changes();
        copies();
        parts();
        limits();
        strange();
        pinsAgain();
        System.exit(fails == 0 ? 0 : 1);
    }
}
