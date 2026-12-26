package org.alchemy.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Kinseam check: nodes folded into a group: its sockets, its front, the file, undo, copies and My groups */
public class GraphFoldCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static final String START = GraphEditCheck.START;

    static AlcGraphEdit edit(String t) {
        return GraphEditCheck.edit(t);
    }

    static String text(AlcGraphEdit e) {
        return e.graph().write("x");
    }

    static List<String> ids(String... s) {
        return Arrays.asList(s);
    }

    static AlcGraph.Group only(AlcGraphEdit e) {
        return e.graph().groups.size() == 1 ? e.graph().groups.get(0) : null;
    }

    static void one(String what, AlcGraphEdit e, String was) {
        String now = text(e);
        need(!now.equals(was) && e.undo() && text(e).equals(was) && e.redo() && text(e).equals(now), what + " is one undo step");
    }

    static void making() {
        AlcGraphEdit e = edit(START);
        String was = text(e);
        String id = e.group(ids("pen", "w", "r", "out"));
        AlcGraph.Group q = only(e);
        need(q != null && q.id.equals(id) && q.in.equals(new java.util.LinkedHashSet<String>(ids("w", "r"))), "two nodes in a group, the ends left out");
        need(e.said().contains("stay") && !e.refused(), "and it says the ends stay: " + e.said());
        need(q.name.equals("Group") && !q.open, "it is folded, and called Group");
        need(q.front.equals(ids(">r.o", "w.a", "r.width")), "its sockets are the wires that cross the edge: " + q.front);
        one("grouping", e, was);
        need(e.graph().wires.size() == AlcGraph.read(START).wires.size(), "no wire changed");
        need(e.group(ids("w", "l")) == null && e.refused() && e.said().contains("inside another"), "a group can't go inside another: " + e.said());
        need(e.group(ids("l")) == null && e.refused(), "one node is no group: " + e.said());
        need(e.group(ids("pen", "out")) == null && e.refused(), "nor are the ends: " + e.said());
        need(!e.graph().freshGroup().equals(id) && e.graph().node(id) == null, "a group's id is nobody else's");
        e.nameGroup(id, "  Kick\u0007 line ");
        need(q(e, id).name.equals("Kick  line") || q(e, id).name.equals("Kick line"), "a name: " + q(e, id).name);
        e.open(id, true);
        need(q(e, id).open, "opened");
        String l = e.group(ids("k", "l"));
        need(l != null && !q(e, l).open && q(e, l).name.equals("Group"), "a second one");
        e.open(l, true);
        need(q(e, l).open && !q(e, id).open, "opening one folds the other");
        was = text(e);
        e.ungroup(id);
        need(e.graph().groups.size() == 1 && e.graph().nodes.size() == 6, "taken apart: the nodes stay");
        one("taking it apart", e, was);
    }

    static AlcGraph.Group q(AlcGraphEdit e, String id) {
        return e.graph().group(id);
    }

    static void fronts() {
        AlcGraphEdit e = edit(START);
        String id = e.group(ids("w", "r"));
        String was = text(e);
        e.front(id, "w.wave", true);
        need(q(e, id).front.contains("w.wave"), "a setting goes on the front");
        one("putting it there", e, was);
        e.front(id, "w.nothing", true);
        e.front(id, "l.opacity", true);
        need(q(e, id).front.size() == 4, "but not one that isn't there, or another node's");
        e.front(id, "w.wave", false);
        need(!q(e, id).front.contains("w.wave"), "and off again");
        e.front(id, "r.width", false);
        need(q(e, id).front.contains("r.width"), "a socket with a wire from outside stays");
        e.disconnect(GraphEditCheck.wire(e, "k.o", "r.width"));
        need(q(e, id).front.contains("r.width"), "unplugged, its socket is still there");
        e.front(id, "r.width", false);
        need(!q(e, id).front.contains("r.width"), "until it is taken off");
        e.connect("k", "o", "w", "wave");
        need(q(e, id).front.contains("w.wave"), "a new wire from outside makes a socket");
        // nothing plugged in: what it gives and what it needs still show
        e = edit("nodebrush = 1\nnode a wave 0 0\nnode b ribbon 200 0\nwire a.o -> b.a\n");
        id = e.group(ids("a", "b"));
        need(q(e, id).front.equals(ids(">b.o", "a.a")), "loose ends are sockets too: " + q(e, id).front);
    }

    static void changing() {
        AlcGraphEdit e = edit(START);
        String id = e.group(ids("w", "r"));
        AlcGraph.Node t = e.addOnWire("taper", GraphEditCheck.wire(e, "w.o", "r.a"), 300, 200);
        need(e.graph().groupOf(t.id) == q(e, id), "a node put on a wire inside belongs to it");
        AlcGraph.Node f = e.addOnWire("taper", GraphEditCheck.wire(e, "pen.o", "w.a"), 100, 200);
        need(e.graph().groupOf(f.id) == null, "one on a wire outside doesn't");
        need(!q(e, id).front.contains(t.id + ".a") && q(e, id).front.contains("w.a"), "the sockets are as they were: " + q(e, id).front);
        String was = text(e);
        e.leave(ids("r"));
        need(e.graph().groupOf("r") == null && q(e, id).front.contains(">" + t.id + ".o") && !q(e, id).front.contains("r.width"), "a node taken out: " + q(e, id).front);
        one("taking it out", e, was);
        e.join(id, ids("r"));
        need(e.graph().groupOf("r") == q(e, id), "and put back");
        e.join(id, ids("pen"));
        need(e.graph().groupOf("pen") == null && e.refused(), "but no end goes in");
        e.delete(ids("w", "r"));
        need(q(e, id).in.size() == 1, "deleting takes them out");
        was = text(e);
        e.delete(t.id);
        need(e.graph().groups.isEmpty(), "and an empty group is gone");
        one("deleting the last", e, was);
        // room for a node on a wire: a folded group moves as one
        e = edit(START);
        id = e.group(ids("w", "r"));
        e.addOnWire("repeat", GraphEditCheck.wire(e, "r.o", "l.a"), 300, 200, 300, 100);
        need(e.graph().node("w").x == 200 && e.graph().node("r").x == 400 && e.graph().node("l").x == 700, "a group makes room whole or not at all");
    }

    static void file() {
        AlcGraphEdit e = edit(START);
        String id = e.group(ids("w", "r"));
        e.nameGroup(id, "Kick = line");
        e.front(id, "w.wave", true);
        e.open(id, true);
        String t = text(e);
        AlcGraph g = AlcGraph.read(t);
        need(g.write("x").equals(t) && g.kept.isEmpty() && g.problems().isEmpty(), "written and read, it is the same");
        need(g.groups.get(0).name.equals("Kick = line") && g.groups.get(0).open && g.groups.get(0).front.contains("w.wave"), "its name, its front, and that it is open");
        need(g.copy().write("x").equals(t), "a copy has it");
        need(g.sameNodes(AlcGraph.read(START)) && AlcGraph.read(START).sameNodes(g), "with or without a group, they are the same nodes");
        AlcGraph p = AlcGraph.read(START);
        p.placeLike(g);
        need(p.write("x").equals(t), "a variation takes Base's groups along");
        // an older Kinseam keeps the lines at the end, and may have taken nodes away
        StringBuilder older = new StringBuilder(), groups = new StringBuilder();
        for (String l : t.split("\n")) {
            if (l.startsWith("group ")) {
                groups.append(l).append('\n');
            } else if (!l.startsWith("node w ") && !l.contains("w.")) {
                older.append(l).append('\n');
            }
        }
        g = AlcGraph.read(older.toString() + groups);
        need(g.groups.size() == 1 && g.groups.get(0).in.equals(new java.util.LinkedHashSet<String>(ids("r"))) && !g.groups.get(0).front.contains("w.wave"),
                "a node deleted in an older Kinseam is out of it");
        g = AlcGraph.read(START + "group g1 = A\ngroup g1.nodes = w r pen zz\ngroup g2 = B\ngroup g2.nodes = r l\ngroup g1.open = on\ngroup g2.open = on\ngroup g1.colour = red\ngroup g3 = Empty\ngroup w = C\ngroup w.nodes = k\n");
        need(g.groups.size() == 3 && g.group("g1").in.size() == 2 && g.group("g2").in.size() == 1 && g.group("g2").in.contains("l"), "no node is in two, no end in any, and an empty one is dropped");
        need(g.group("g1").open && !g.group("g2").open, "one is open at a time");
        need(g.kept.equals(ids("group g1.colour = red")), "a line from a newer Kinseam is kept: " + g.kept);
        need(g.groupOf("k") != null && g.node(g.groupOf("k").id) == null, "one with a node's id gets another");
        need(AlcGraph.read(g.write("x")).write("x").equals(g.write("x")), "and it settles");
    }

    static void copies() throws Exception {
        AlcGraphEdit e = edit(START);
        String id = e.group(ids("w", "r"));
        e.nameGroup(id, "Kick line");
        e.front(id, "w.wave", true);
        List<String> l = e.duplicate(ids("w", "r"));
        need(l.size() == 2 && e.graph().groups.size() == 2, "a group duplicated is another group");
        AlcGraph.Group b = e.graph().groupOf(l.get(0));
        need(b != q(e, id) && b.name.equals("Kick line") && b.front.size() == 4 && b.front.contains(l.get(0) + ".wave"), "with its name and its front: " + (b == null ? null : b.front));
        e.graph().put(e.graph().node(l.get(0)), "wave", "77");
        need(e.graph().num(e.graph().node("w"), "wave") != 77, "and settings of its own");
        AlcGraph.Node d = e.duplicate("w");
        need(e.graph().groupOf(d.id) == q(e, id), "one node of it duplicated is in it too");
        String t = e.copy(ids("w", d.id));
        need(!t.contains("group "), "some of its nodes copied are just nodes");
        // My groups
        t = e.copy(ids(l.get(0), l.get(1)));
        java.io.File dir = java.nio.file.Files.createTempDirectory("brushes").toFile();
        System.setProperty("kinseam.brushesDir", dir.getPath());
        need(AlcNodeGroups.names().isEmpty(), "no saved groups yet");
        AlcNodeGroups.save("Kick/line", t);
        need(AlcNodeGroups.names().equals(ids("Kick-line")) && AlcNodeGroups.has("Kick/line"), "saved: " + AlcNodeGroups.names());
        need(AlcRecipes.userNames().isEmpty(), "it isn't a brush");
        AlcGraphEdit o = edit("nodebrush = 1\nnode pen pen 0 0\nnode out brush 800 0\n");
        l = o.paste(AlcNodeGroups.text("Kick-line"), 100, 50);
        need(l.size() == 2 && only(o) != null && only(o).name.equals("Kick line") && only(o).front.contains(">" + l.get(1) + ".o"), "put in another brush: " + o.said());
        need(o.said().contains("Kick line"), "it says which: " + o.said());
        need(AlcNodeGroups.delete("Kick-line") && AlcNodeGroups.names().isEmpty() && AlcNodeGroups.text("Kick-line") == null, "deleted from My groups");
        need(o.graph().groups.size() == 1, "the brush keeps its copy");
        // it draws the same
        need(AlcGraph.read(START).wires.size() == 5, "the start is as it was");
        e = edit(START);
        e.fixed("Base only");
        need(e.group(ids("w", "r")) != null, "a variation can be grouped: it is only how it looks");
    }

    public static void main(String[] a) throws Exception {
        making();
        fronts();
        changing();
        file();
        copies();
        System.out.println(fails == 0 ? "OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
