package org.alchemy.core;

import java.awt.Color;
import java.awt.Point;
import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Kinseam: three small things about nodes. One dropped on a wire makes room for itself, a preview shows
 * sparkle and glow, and weighing a heavy brush is done a little at a time.
 */
public class NodeLeftoverCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    /** the nodes a node covers, or is covered by */
    static String covers(AlcNodeCanvas c, String id) {
        AlcNodeBox a = c.box(id);
        String s = "";
        for (AlcGraph.Node o : c.edit().graph().nodes) {
            AlcNodeBox b = c.box(o.id);
            if (!o.id.equals(id) && a.n.x < b.n.x + b.w && b.n.x < a.n.x + a.w && a.top() < b.y + b.h && b.top() < a.y + a.h) {
                s += o.id + " ";
            }
        }
        return s;
    }

    /** every pair of nodes that overlap */
    static String all(AlcNodeCanvas c) {
        String s = "";
        for (AlcGraph.Node o : c.edit().graph().nodes) {
            String k = covers(c, o.id);
            s += k.length() == 0 ? "" : o.id + ":" + k;
        }
        return s;
    }

    static void room() {
        int drops = 0;
        for (Map.Entry<String, String> e : AlcGraphBrushes.BUILT_IN.entrySet()) {
            String bad = "", back = "";
            int wires = AlcGraph.read(e.getValue()).wires.size();
            for (int w = 0; w < wires; w++) {
                for (String type : new String[]{"smooth", "curve", AlcNodes.PIN}) {
                    NodeCanvasCheck.Desk d = new NodeCanvasCheck.Desk(e.getValue());
                    d.c.fit();
                    if (all(d.c).length() > 0 || d.e.onWire(type, d.e.graph().wires.get(w)) == null || d.e.graph().freePin() < 1 && type.equals(AlcNodes.PIN)) {
                        continue;
                    }
                    String was = d.text();
                    AlcGraph.Node n = d.c.dropped(type, d.c.wireAt(w));
                    if (n == null || d.e.graph().wires.size() == wires) {
                        continue;   // (another wire or none was nearer)
                    }
                    drops++;
                    String over = all(d.c);
                    bad += over.length() == 0 ? "" : type + " on wire " + w + " > " + over + "; ";
                    d.e.undo();
                    back += d.text().equals(was) ? "" : type + w + " ";
                }
            }
            need(bad.length() == 0, e.getKey() + ": a node dropped on any wire covers nothing " + bad);
            need(back.length() == 0, "and one undo puts all of it back " + back);
        }
        need(drops > 30, "drops tried: " + drops);

        String wide = "nodebrush = 1\nnode pen pen 0 0\nnode r ribbon 700 0\nnode l layer 1000 0\nnode out brush 1300 0\nwire pen.o -> r.a\nwire r.o -> l.a\nwire l.o -> out.1\n";
        NodeCanvasCheck.Desk d = new NodeCanvasCheck.Desk(wide);
        d.c.fit();
        d.c.dropped("smooth", d.c.wireAt(0));
        need(d.e.graph().node("r").x == 700 && d.e.graph().node("out").x == 1300, "where there is room already nothing moves");
        d = new NodeCanvasCheck.Desk(wide.replace("ribbon 700", "ribbon 230"));
        d.c.fit();
        d.c.dropped("smooth", d.c.wireAt(0));
        AlcGraph g = d.e.graph();
        need(g.node("pen").x == 0 && g.node("r").x > 230 && g.node("l").x - g.node("r").x == 770 && g.node("out").x - g.node("l").x == 300, "what comes after moves along together: " + g.node("r").x);
        d = new NodeCanvasCheck.Desk(wide.replace("ribbon 700", "ribbon -500"));
        d.c.fit();
        d.c.dropped("smooth", d.c.wireAt(0));
        need(d.e.graph().node("r").x == -500 && d.e.graph().node("l").x == 1000 && covers(d.c, d.e.graph().nodes.get(d.e.graph().nodes.size() - 1).id).length() == 0, "a wire that goes back moves nothing");
    }

    static int whiter(BufferedImage b, Color than) {
        int n = 0;
        for (int y = 0; y < b.getHeight(); y++) {
            for (int x = 0; x < b.getWidth(); x++) {
                Color k = new Color(b.getRGB(x, y));
                n += k.getRed() > than.getRed() - 6 && k.getGreen() > than.getGreen() + 25 && k.getBlue() > than.getBlue() + 25 ? 1 : 0;
            }
        }
        return n;
    }

    static int most(String node, String id, int frames) {
        AlcGraphRun r = PreviewCheck.run(node, GraphRunCheck.ink(90, 7));
        GraphRunCheck.Fake m = new GraphRunCheck.Fake();
        AlcNodePreview p = new AlcNodePreview(id);
        int most = 0;
        for (int i = 0; i < frames; i++) {
            for (String s : new String[]{"Kick", "Hat", "Snare", "Level"}) {
                m.is.put(s, i % 10 == 0 ? 1f : 0.2f);
                m.hits.put(s + " random", (long) (i / 10));
            }
            GraphRunCheck.frame(r, m, 100 + i * 16);
            most = Math.max(most, whiter(p.picture(r, PreviewCheck.VIEW, PreviewCheck.CANVAS, 320, 200, i * 1000), AlcNodeSkin.MARKS));
        }
        return most;
    }

    static void lights() {
        String cells = "node c cells 0 0\nset c.sparkle = %s\nnode l layer 0 0\nwire pen.o -> c.a\nwire c.o -> l.a\nwire l.o -> out.1\n";
        need(most(cells.replace("%s", "100"), "c", 40) > 40, "a preview of Cells shows the sparkle");
        need(most(cells.replace("%s", "0"), "c", 40) == 0, "and none without");
        String grow = "node c grow 0 0\nset c.speed = 200\nset c.glow = %s\nnode l layer 0 0\nwire pen.o -> c.a\nwire c.m -> l.a\nwire l.o -> out.1\n";
        need(most(grow.replace("%s", "100"), "c", 60) > 20, "and of Grow, the glow at its tips");
        need(most(grow.replace("%s", "0"), "c", 60) == 0, "none without");
    }

    static void weighing() throws Exception {
        final AlcGraph g = AlcGraph.read(AlcGraphBrushes.BUILT_IN.get("Night Vine"));
        AlcGraphCost.Weighing w = new AlcGraphCost.Weighing(g, new AlcGraphPins());
        int steps = 0;
        while (w.step()) {
            steps++;
        }
        AlcGraphCost.Cost c = w.cost(1);
        need(steps > 5 && Math.abs(GraphCostCheck.sum(c) - 1) < 0.01f && c.ms > 0, "weighed a frame at a time: " + steps + " steps, " + c.ms + " ms");
        final int[] beats = {0};
        final AlcGraphCost.Cost[] got = {null};
        javax.swing.SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                AlcGraphCost.weigh(g, new AlcGraphPins(), 1, 0, new AlcGraphCost.Weighed() {

                    public void done(AlcGraphCost.Cost c) {
                        got[0] = c;
                    }
                });
                need(got[0] == null, "asking for a weight doesn't wait for it");
            }
        });
        long until = System.currentTimeMillis() + 5000;
        while (got[0] == null && System.currentTimeMillis() < until) {
            javax.swing.SwingUtilities.invokeAndWait(new Runnable() {

                public void run() {
                    beats[0] += got[0] == null ? 1 : 0;
                }
            });
        }
        need(got[0] != null && beats[0] >= 5, "the window goes on in between: " + beats[0] + " times");
    }

    public static void main(String[] args) throws Exception {
        room();
        lights();
        weighing();
        System.out.println(fails == 0 ? "NODE LEFTOVER CHECK OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
