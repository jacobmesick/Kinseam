package org.alchemy.core;

import java.awt.Color;
import java.awt.Point;
import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.Map;
import javax.swing.SwingUtilities;

/** How nodes look: the brush's route stands out, main sockets on the title line, wired settings in words */
public class NodeRouteCheck {

    private static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        fails += ok ? 0 : 1;
    }

    static double y(NodeCanvasCheck.Desk d, String id, String port, boolean out) {
        AlcNodeBox b = d.c.box(id);
        Point2D.Double p = b.socket(b.row(id, port, out));
        return p.y - b.y;
    }

    /** how light a colour is, as the contrast rules count it */
    static double light(Color c) {
        double[] v = new double[3];
        int[] in = {c.getRed(), c.getGreen(), c.getBlue()};
        for (int i = 0; i < 3; i++) {
            double s = in[i] / 255.0;
            v[i] = s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
        }
        return 0.2126 * v[0] + 0.7152 * v[1] + 0.0722 * v[2];
    }

    static double contrast(Color a, Color b) {
        double x = light(a), y = light(b);
        return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
    }

    static void check() throws Exception {
        NodeCanvasCheck.Desk d = new NodeCanvasCheck.Desk(GraphEditCheck.START);
        double mid = AlcNodeBox.TITLE / 2.0;

        // ---- the route is on the title line
        need(y(d, "pen", "o", true) == mid && y(d, "w", "a", false) == mid && y(d, "w", "o", true) == mid && y(d, "r", "a", false) == mid && y(d, "l", "a", false) == mid && y(d, "l", "o", true) == mid,
                "main in and out sit on the title line");
        need(y(d, "l", "c", false) > AlcNodeBox.TITLE && y(d, "r", "width", false) > AlcNodeBox.TITLE && y(d, "out", "1", false) > AlcNodeBox.TITLE, "colour, settings and the Brush's layers stay rows");
        d = new NodeCanvasCheck.Desk("nodebrush = 1\nnode m math 0 0\nnode p palette 300 0\nnode s src-kick 0 300\nnode sm smooth 300 300\nnode out brush 800 200\n");
        need(y(d, "m", "a", false) > AlcNodeBox.TITLE && y(d, "m", "b", false) > AlcNodeBox.TITLE, "Math's A and B are both rows");
        need(y(d, "p", "a", false) > AlcNodeBox.TITLE && y(d, "sm", "a", false) == mid, "a palette's Pick is a row; a signal straight through is not");
        for (AlcNodes.Type t : AlcNodes.all()) {
            AlcNodeBox b = new AlcNodeBox(AlcGraph.read("nodebrush = 1\nnode x " + t.id + " 0 0\n"), AlcGraph.read("nodebrush = 1\nnode x " + t.id + " 0 0\n").node("x"));
            int ins = 0, outs = 0;
            for (AlcNodeBox.Row r : b.rows) {
                ins += r.main && r.part == AlcNodeBox.Part.IN ? 1 : 0;
                outs += r.main && r.part == AlcNodeBox.Part.OUT ? 1 : 0;
            }
            boolean bare = b.rows.size() == ins + outs;
            if (bare != (b.h == AlcNodeBox.TITLE)) {
                need(false, t.name + " is " + b.h + " high");   // nothing under the title: just the title
            }
            if (ins > 1 || outs > 1 || t.out.size() == 1 && outs != 1) {
                need(false, t.name + " has " + ins + " main in and " + outs + " main out");
            }
        }

        // ---- a wired number, in words
        d = new NodeCanvasCheck.Desk(GraphEditCheck.START);
        AlcNodeBox r = d.c.box("r");
        AlcGraph.Wire w = d.e.graph().into("r", "width");
        need("10 \u00d7 Kick".equals(r.fed(d.c, r.row("width", false), w)), "a wired setting says what it is fed by: " + r.fed(d.c, r.row("width", false), w));
        need(r.fed(d.c, r.row("follow", false) == null ? r.row("a", false) : r.row("follow", false), null) == null, "one that isn't has its slider");
        Point p = d.c.controlAt("r", "width", 0.8);
        d.press(p);
        d.lift(p);
        need(d.num("r", "width") == 10, "a click on it changes nothing: " + d.num("r", "width"));
        d.drag(d.c.controlAt("r", "width", 0.5), d.c.controlAt("r", "width", 0.7));
        float now = d.num("r", "width");
        need(now > 20 && now < 30 && d.e.undo() && !d.e.canUndo(), "a drag moves it by as far as the pointer goes, one undo step: " + now);
        d.e.graph().into("r", "width").broken = "not that";
        need(d.c.box("r").fed(d.c, d.c.box("r").row("width", false), d.e.graph().into("r", "width")) == null, "a broken wire feeds nothing");

        // ---- weights and colours
        need(AlcNodeSkin.wide(AlcNodes.Kind.PATH) >= 2 * AlcNodeSkin.wide(AlcNodes.Kind.SIGNAL) && AlcNodeSkin.wide(AlcNodes.Kind.LAYER) == AlcNodeSkin.wide(AlcNodes.Kind.MARKS)
                && AlcNodeSkin.wide(AlcNodes.Kind.COLOUR) == AlcNodeSkin.wide(AlcNodes.Kind.SIGNAL), "the route's wires are twice as thick as what feeds it");
        for (AlcNodes.Type t : AlcNodes.all()) {
            Color full = AlcNodeSkin.of(t), deep = AlcNodeSkin.title(t, false);
            if (!AlcNodeSkin.title(t, true).equals(full) || light(deep) >= light(full) || contrast(deep, AlcNodeSkin.ON_TITLE) < 4.5) {
                need(false, t.name + "'s title: " + deep + " " + contrast(deep, AlcNodeSkin.ON_TITLE));
            }
        }
        need(true, "titles are a shade deeper, full when selected, and their words can be read");

        // ---- sockets
        d = new NodeCanvasCheck.Desk(GraphEditCheck.START);
        d.c.setSize(2000, 1200);
        d.c.zoom(1 / d.c.zoom(), 0, 0);
        AlcNodeBox l = d.c.box("l");
        need(d.c.small(l, l.row("c", false)) && !d.c.small(l, l.row("a", false)), "an unwired socket is small, a wired one is not");
        Point c = d.c.socketAt("l", "c"), near = new Point(c.x - 9, c.y);
        need(d.c.hit(near).equals("in l.c"), "it is as easy to hit as before: " + d.c.hit(near));
        BufferedImage before = NodeCanvasCheck.picture(d.c);
        d.mouse(MouseEvent.MOUSE_MOVED, near, 0, 0);
        need(!d.c.small(d.c.box("l"), d.c.box("l").row("c", false)) && d.c.small(d.c.box("r"), d.c.box("r").rows.get(0)) == false, "it grows when the pointer is near");
        BufferedImage after = NodeCanvasCheck.picture(d.c);
        need(before.getRGB(c.x, c.y) != after.getRGB(c.x, c.y), "from an outline to full");
        d.mouse(MouseEvent.MOUSE_EXITED, new Point(-5, -5), 0, 0);
        need(d.c.small(d.c.box("l"), d.c.box("l").row("c", false)), "and shrinks when it leaves");
        d.press(d.c.socketAt("k", "o"));
        d.move(new Point(700, 900));
        need(!d.c.small(d.c.box("l"), d.c.box("l").row("c", false)), "all grow while a wire is pulled");
        d.lift(new Point(-60, 900));

        // ---- the brushes that come with it: nothing lands on anything
        for (Map.Entry<String, String> en : AlcGraphBrushes.BUILT_IN.entrySet()) {
            d = new NodeCanvasCheck.Desk(en.getValue());
            java.util.List<AlcNodeBox> all = d.c.boxes();
            for (int i = 0; i < all.size(); i++) {
                for (int k = i + 1; k < all.size(); k++) {
                    AlcNodeBox a = all.get(i), b = all.get(k);
                    if (a.tier == b.tier && a.n.x < b.n.x + b.w && b.n.x < a.n.x + a.w && a.y < b.y + b.h && b.y < a.y + a.h) {
                        need(false, en.getKey() + ": " + a.title + " and " + b.title + " overlap");
                    }
                }
            }
        }
    }

    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                try {
                    check();
                } catch (Throwable t) {
                    t.printStackTrace(System.out);
                    fails++;
                }
            }
        });
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
