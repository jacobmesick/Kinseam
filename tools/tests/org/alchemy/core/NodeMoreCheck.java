package org.alchemy.core;

import java.awt.Point;
import java.util.List;
import javax.swing.SwingUtilities;

/** Settings folded away behind "N more settings": which, what is never folded, and that nothing jumps while one is changed */
public class NodeMoreCheck {

    static final String ONE = "node pen pen 0 0\nnode s stamps 300 0\nnode a points 150 0\nnode l layer 600 0\nnode k src-kick 0 200\nnode out brush 800 0\nnode u stamps 300 160\n"
            + "wire pen.o -> a.a\nwire a.o -> s.a\nwire s.o -> l.a\nwire l.o -> out.1\n";
    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        fails += ok ? 0 : 1;
    }

    static String rows(NodeCanvasCheck.Desk d, String id) {
        StringBuilder b = new StringBuilder();
        for (AlcNodeBox.Row r : d.c.box(id).rows) {
            if (r.setting != null || r.section != null) {
                b.append(r.label).append(", ");
            }
        }
        return b.toString();
    }

    static void click(NodeCanvasCheck.Desk d, Point p) {
        d.press(p);
        d.lift(p);
    }

    static void check() {
        // every type: three or fewer always in sight when anything is folded (but colours), and the names are real
        int hides = 0;
        for (AlcNodes.Type t : AlcNodes.all()) {
            int main = 0, more = 0;
            for (AlcNodes.Setting s : t.settings) {
                if (s.section == null) {
                    main += AlcNodes.main(t, s) && s.colour == null ? 1 : 0;
                    more += AlcNodes.main(t, s) ? 0 : 1;
                }
            }
            hides += more > 1 ? 1 : 0;
            need(more == 0 || main > 0 && main <= 3, t.id + ": " + main + " in sight, " + more + " more");
        }
        need(hides >= 18, hides + " types fold something");

        NodeCanvasCheck.Desk d = new NodeCanvasCheck.Desk(ONE);
        need(rows(d, "s").equals("Shape, Size, Turn, 3 more settings, "), "folded: " + rows(d, "s"));
        double under = d.c.box("u").y;
        int h = d.c.box("s").h;
        Point head = d.c.sectionAt("s", "more");
        need(d.c.hit(head).equals("section s"), "the header can be clicked: " + d.c.hit(head));
        click(d, head);
        need(rows(d, "s").equals("Shape, Size, Turn, More settings, Spin, Stretch, Rough, "), "open, the rest is under it: " + rows(d, "s"));
        need(d.c.sectionAt("s", "more").equals(head) && d.c.box("s").h == h + 3 * AlcNodeBox.ROW, "and the header stayed where it was");
        need(d.c.box("u").y >= d.c.box("s").y + d.c.box("s").h && d.e.graph().node("u").y == 160, "the node below makes way, and keeps its place");
        need(d.e.graph().write("").contains("set s.open = more") && AlcGraph.read(d.e.graph().write("")).node("s").open.contains("more"), "saved open");

        // changing one while it is open: it stays where it is
        double spin = d.c.box("s").row("spin", false).y;
        d.drag(d.c.controlAt("s", "spin", 0.2), d.c.controlAt("s", "spin", 0.6));
        need(d.num("s", "spin") != 0 && d.c.box("s").row("spin", false).y == spin, "a slider doesn't move while it is dragged: " + d.num("s", "spin"));
        d.e.fold("s", "more", false);
        need(rows(d, "s").equals("Shape, Size, Turn, Spin, 2 more settings, "), "folded, the changed one stays in sight: " + rows(d, "s"));
        d.e.set("s", "spin", "0");
        need(rows(d, "s").contains("Spin"), "put back it doesn't vanish under the pointer");
        d.e.fold("s", "more", true);
        d.e.fold("s", "more", false);
        need(rows(d, "s").equals("Shape, Size, Turn, 3 more settings, ") && !d.e.graph().write("").contains("spin"), "it does the next time: " + rows(d, "s"));

        // a wire
        d.e.connect("k", "o", "s", "rough");
        need(rows(d, "s").equals("Shape, Size, Turn, Rough, Spin, Stretch, ".replace("Rough, Spin, Stretch", "Rough, 2 more settings")), "a wired one is in sight: " + rows(d, "s"));
        d.e.set("s", "stretch", "2");
        need(rows(d, "s").equals("Shape, Size, Turn, Stretch, Rough, Spin, "), "one alone is just shown: " + rows(d, "s"));
        need(d.c.box("u").y >= d.c.box("s").y + d.c.box("s").h, "still clear of the node below");

        // a wire held over the header opens it
        d = new NodeCanvasCheck.Desk(ONE);
        d.press(d.c.socketAt("k", "o"));
        d.move(d.c.sectionAt("s", "more"));
        need(d.e.graph().node("s").open.contains("more"), "a wire held over the header opens it");
        d.move(d.c.socketAt("s", "spin"));
        d.lift(d.c.socketAt("s", "spin"));
        need(d.e.graph().into("s", "spin") != null, "and can be plugged in there");
        need(d.e.graph().node("s").open.contains("more"), "where it went in stays open");

        // one it only passed over folds away again, and it is all one Undo
        d = new NodeCanvasCheck.Desk(ONE);
        String was = d.text();
        d.press(d.c.socketAt("k", "o"));
        d.move(d.c.sectionAt("s", "more"));
        need(d.e.graph().node("s").open.contains("more"), "passing over it opens it");
        d.move(d.c.socketAt("s", "turn"));
        d.lift(d.c.socketAt("s", "turn"));
        need(d.e.graph().into("s", "turn") != null, "plugged in above it");
        need(!d.e.graph().node("s").open.contains("more"), "what it only passed over folds away again");
        d.e.undo();
        need(d.text().equals(was), "one Undo");

        // nothing a built-in brush uses is out of sight
        for (String name : AlcGraphBrushes.BUILT_IN.keySet()) {
            AlcGraph g = AlcGraph.read(AlcGraphBrushes.BUILT_IN.get(name));
            for (AlcGraph.Node n : g.nodes) {
                AlcNodeBox b = new AlcNodeBox(g, n);
                for (AlcNodes.Setting s : AlcNodes.get(n.type).settings) {
                    boolean used = s.section == null && (n.set.containsKey(s.key) || g.into(n.id, s.key) != null);
                    AlcNodeBox.Row r = !used || !AlcNodes.shown(g, n, s) || s.fixed || s.colour != null ? null : b.row(s.key, false);
                    if (r != null && r.section != null) {
                        need(false, name + ": " + n.id + "." + s.key + " is used but folded away");
                    }
                }
            }
        }
    }

    public static void main(String[] a) throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                try {
                    check();
                } catch (Throwable t) {
                    t.printStackTrace(System.out);
                    need(false, "no error");
                }
            }
        });
        System.out.println(fails == 0 ? "NODE MORE OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
