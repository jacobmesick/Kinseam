// needs module: brushLab
package org.alchemy.core;

import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;

/** The Brush node's Flow and Over time sections: a node brush drifts, wears, ages and dissolves just as a slider brush does */
public class NodeLivingCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static final String LIST = "name = List\npath.smooth = 0\npath.jitter = 0\npath.wave = 0\npath.taper = 0\nlayer = ribbon\nL1.colour = mine\nL1.width = 20\nL1.opacity = 255\n";
    static final String NODES = "nodebrush = 1\nname = Nodes\nnode pen pen 0 0\nnode r ribbon 0 0\nset r.width = 20\nwire pen.o -> r.a\nnode m mine 0 0\nnode l layer 0 0\nwire r.o -> l.a\nwire m.o -> l.c\n"
            + "node out brush 0 0\nwire l.o -> out.1\n";

    static AlcRecipe nodes(String set) {
        StringBuilder b = new StringBuilder(NODES);
        for (String l : set.split("\n")) {
            if (l.trim().length() > 0) {
                b.append(l.matches("(node|wire|set) .*") ? l : "set out." + l).append('\n');
            }
        }
        return AlcRecipe.ofGraph("Nodes", AlcGraph.read(b.toString()));
    }

    static AlcRecipe list(String set) {
        return AlcRecipe.parse(LIST + set);
    }

    /** every shape with something in it: where it is, its colour and how solid it is */
    static List<String> shapes(AlcCanvas c) {
        List<String> l = new ArrayList<String>();
        for (AlcShape s : c.shapes) {
            Rectangle2D r = s.getPath().getBounds2D();
            if (s.getPath().getCurrentPoint() != null) {
                l.add(Math.round(r.getMinX()) + "," + Math.round(r.getMinY()) + " " + Math.round(r.getWidth()) + "x" + Math.round(r.getHeight()) + " " + AlcGraph.hex(s.getColor()) + " " + s.getAlpha());
            }
        }
        return l;
    }

    /** what a brush leaves on the canvas: as the pen lifts the last time, and after so many frames */
    static List<List<String>> draw(AlcModule lab, AlcRecipe r, int strokes, int frames) throws Exception {
        GraphStrokeCheck.Bench b = new GraphStrokeCheck.Bench(lab, "x", GraphStrokeCheck.STILL);
        try {
            AlcRecipes.sandboxRecipe = r;
            for (int i = 0; i < strokes; i++) {
                b.stroke();
            }
            List<List<String>> l = new ArrayList<List<String>>();
            l.add(shapes(b.box.canvas));
            b.frames(frames);
            l.add(shapes(b.box.canvas));
            return l;
        } finally {
            b.close();
        }
    }

    /** the slider brush and the node brush with the same settings leave the same thing, and it isn't what they drew */
    static void both(AlcModule lab, String what, String set, int strokes, int frames) throws Exception {
        List<List<String>> a = draw(lab, list(set), strokes, frames), b = draw(lab, nodes(set), strokes, frames);
        need(!a.get(0).equals(a.get(1)) && near(a.get(1), b.get(1)), what + ": " + a.get(0) + " > " + a.get(1) + (near(a.get(1), b.get(1)) ? "" : "; nodes: " + b));
    }

    /** the same shapes, to a pixel */
    static boolean near(List<String> a, List<String> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            String[] x = a.get(i).split("[ ,x]"), y = b.get(i).split("[ ,x]");
            for (int k = 0; k < x.length; k++) {
                if (!x[k].equals(y[k]) && (k == 4 || Math.abs(Integer.parseInt(x[k]) - Integer.parseInt(y[k])) > 1)) {
                    return false;
                }
            }
        }
        return true;
    }

    static double top(List<String> l) {
        return Double.parseDouble(l.get(0).split("[ ,x]")[1]);
    }

    static void files() {
        String text = NODES + "set out.flow.source = rise\nset out.flow.strength = 90\nset out.life.wear = 4\nset out.life.hold = on\nnode k src-kick 0 0\nwire k.o -> out.flow.strength\n";
        AlcGraph g = AlcGraph.read(text);
        AlcGraph.Node out = g.brush();
        need(g.kept.isEmpty() && g.problems().isEmpty(), "the Brush takes Flow and Over time settings, and wires into them " + g.kept + g.problems());
        need(g.num(out, "flow.strength") == 90 && "rise".equals(g.choice(out, "flow.source")) && "on".equals(g.choice(out, "life.hold")), "they read back");
        need(g.layers().size() == 1 && g.connected().size() == 1 && g.into("out", "flow.strength") != null, "a wire into a setting isn't a layer");
        String w = g.write("Nodes");
        need(w.contains("wire k.o -> out.flow.strength\n") && w.contains("wire l.o -> out.1\n") && AlcGraph.read(w).write("Nodes").equals(w), "written and read again the same");
        AlcGraph bad = AlcGraph.read(NODES + "set out.flow.strength = NaN\nset out.flow.size = 1e9\nset out.life.wear = -4\nset out.flow.source = lava\n");
        need(bad.num(bad.brush(), "flow.strength") == 60 && bad.num(bad.brush(), "flow.size") == 600 && bad.num(bad.brush(), "life.wear") == 0 && "off".equals(bad.choice(bad.brush(), "flow.source")),
                "numbers that make no sense are held to the limits");
        need(lines(AlcGraph.read(NODES).write("Nodes")).equals(lines(NODES)), "a brush from .47 is written with nothing new: " + AlcGraph.read(NODES).write("Nodes"));
    }

    static java.util.Set<String> lines(String s) {
        return new java.util.TreeSet<String>(java.util.Arrays.asList(s.trim().split("\n")));
    }

    /** -Dpictures=folder keeps what it looks like, to look at */
    static void picture(java.awt.Component c, String name) {
        if (System.getProperty("pictures") != null) {
            java.awt.image.BufferedImage i = new java.awt.image.BufferedImage(c.getWidth(), c.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
            java.awt.Graphics2D g = i.createGraphics();
            c.paint(g);
            g.dispose();
            try {
                javax.imageio.ImageIO.write(i, "png", new java.io.File(System.getProperty("pictures"), name + ".png"));
            } catch (java.io.IOException ex) {
                throw new IllegalStateException(ex);
            }
        }
    }

    static String labels(AlcNodeBox b) {
        StringBuilder s = new StringBuilder();
        for (AlcNodeBox.Row r : b.rows) {
            s.append(r.label).append(r.end.length() > 0 ? " (" + r.end + ")" : "").append(", ");
        }
        return s.toString();
    }

    /** the sections on the Brush node, by mouse */
    static void sections() {
        NodeCanvasCheck.Desk d = new NodeCanvasCheck.Desk(NODES.replace("node pen pen 0 0", "node pen pen 0 0\nnode k src-kick 0 300").replace("ribbon 0 0", "ribbon 220 0").replace("mine 0 0", "mine 220 200").replace("layer 0 0", "layer 440 0").replace("brush 0 0", "brush 700 0"));
        d.c.fit();
        need(labels(d.c.box("out")).equals("Order, 1 Ribbon, Next layer, Flow, Over time, "), "folded: " + labels(d.c.box("out")));
        need(d.c.hit(d.c.sectionAt("out", "flow")).equals("section out"), "the header is there: " + d.c.hit(d.c.sectionAt("out", "flow")));
        d.press(d.c.sectionAt("out", "flow"));
        d.lift(d.c.sectionAt("out", "flow"));
        need(labels(d.c.box("out")).equals("Order, 1 Ribbon, Next layer, Flow, Source, Over time, "), "a click opens it, with only what matters: " + labels(d.c.box("out")));
        d.e.set("out", "flow.source", "rise");
        String l = labels(d.c.box("out"));
        need(l.contains("Flow (Rise), Source, Walls") && l.contains("Strength") && !l.contains("Wind"), "Rise shows its own settings: " + l);
        d.e.set("out", "flow.source", "flag");
        l = labels(d.c.box("out"));
        need(l.contains("Wind") && !l.contains("Strength"), "Flag shows its own: " + l);
        d.e.set("out", "flow.source", "rise");
        need(labels(d.c.box("r")).contains("Follow") && !labels(new AlcNodeBox(AlcGraph.read(NODES), AlcGraph.read(NODES).node("r"))).contains("Follow"), "Follow is there when something flows");
        d.press(d.c.socketAt("k", "o"));
        d.move(d.c.socketAt("out", "flow.strength"));
        d.lift(d.c.socketAt("out", "flow.strength"));
        need(d.e.graph().into("out", "flow.strength") != null, "a wire dropped on Strength: " + d.e.said());
        java.awt.Point open = d.c.socketAt("out", "flow.strength");
        d.press(d.c.sectionAt("out", "flow"));
        d.lift(d.c.sectionAt("out", "flow"));
        java.awt.Point shut = d.c.socketAt("out", "flow.strength");
        need(!labels(d.c.box("out")).contains("Strength") && shut != null && shut.y < open.y && !d.e.graph().write("").contains(".open"), "folded again, the wire ends at the header");
        d.e.undo();
        need(labels(d.c.box("out")).contains("Strength"), "Undo opens it again");
        d.e.fold("out", "flow", false);
        d.press(d.c.socketAt("k", "o"));
        d.move(d.c.sectionAt("out", "life"));
        need(labels(d.c.box("out")).contains("Swell"), "a wire held over a folded section opens it");
        d.move(d.c.socketAt("out", "life.swell"));
        d.lift(d.c.socketAt("out", "life.swell"));
        need(d.e.graph().into("out", "life.swell") != null && labels(d.c.box("out")).contains("Over time (Breathe)") && labels(d.c.box("out")).contains("Stagger"), "and it goes in: " + labels(d.c.box("out")));
        need(AlcGraph.read(d.e.graph().write("")).brush().open.toString().equals("[life]"), "saved open");
        d.e.fold("out", "flow", true);
        d.c.fit();
        picture(d.c, "sections");
        String m = NodeCanvasCheck.words(d.c.menu(d.c.titleAt("out")));
        need(m.contains("Fold away Over time, ") && m.contains("Fold away Flow") && m.contains("Settings"), "in its menu too: " + m);
    }

    static void rules() {
        AlcGraph g = AlcGraph.read(NODES + "node k src-kick 0 0\nset k.when = live\n");
        need(AlcGraphRules.connect(g, "k", "o", "out", "flow.strength").ok, "Kick goes into the Brush's flow strength");
        need(!AlcGraphRules.connect(g, "l", "o", "out", "flow.strength").ok, "a layer doesn't: " + AlcGraphRules.connect(g, "l", "o", "out", "flow.strength").why);
        need(!AlcGraphRules.connect(g, "k", "o", "out", "1").ok, "nor a signal into a layer's place");
        AlcGraphEdit e = new AlcGraphEdit(g, new Runnable() {

            public void run() {
            }
        });
        need(e.connect("k", "o", "out", "flow.strength") && e.graph().connected().size() == 1 && e.graph().into("out", "flow.strength") != null, "the editor connects it: " + e.said());
        e.connect("l", "o", "out", "2");
        need(e.graph().connected().size() == 1 && e.graph().into("out", "flow.strength") != null, "and numbers only the layers");
        e.undo();
        e.undo();
        need(e.graph().into("out", "flow.strength") == null, "Undo takes it out again");
    }

    static void check(AlcModule lab) throws Exception {
        files();
        rules();
        sections();
        for (String src : new String[]{"turbulence", "whirlpool", "rise"}) {
            both(lab, src, "flow.source = " + src + "\nflow.strength = 120\nflow.time = 20\nflow.walls = off\n", 1, 20);
        }
        both(lab, "flag", "flow.source = flag\nflow.wind = 300\nflow.time = 20\n", 1, 20);
        both(lab, "fluid", "flow.source = fluid\nflow.strength = 200\nflow.time = 20\n", 2, 20);
        both(lab, "driftwood", "flow.source = driftwood\nflow.time = 20\n", 2, 20);
        both(lab, "Keep", "life.keep = 3\nlife.dissolve = 500\n", 5, 20);
        both(lab, "Wear", "life.wear = 2\nlife.crumble = 0\n", 1, 20);
        both(lab, "Age colour", "life.trail = 3\nlife.agefade = 50\n", 3, 3);
        both(lab, "Ghosts", "life.split = 60\n", 1, 5);
        for (int i = 0; i < 2; i++) {   // the music was loud, and now there is none
            GraphStrokeCheck.Bench b = new GraphStrokeCheck.Bench(lab, "x", GraphStrokeCheck.STILL);
            String hush = "life.grey = 100\nlife.dim = 50\nlife.ease = 1\n";
            AlcRecipes.sandboxRecipe = i == 0 ? list(hush) : nodes(hush);
            b.stroke();
            b.frame();
            for (Object h : ((java.util.Map<?, ?>) GraphStrokeCheck.field(b.box.module, "hushes").get(b.box.module)).values()) {
                Object meter = GraphStrokeCheck.field(h, "meter").get(h);
                java.lang.reflect.Field f = AlcHushMeter.class.getDeclaredField("ref");
                f.setAccessible(true);
                f.setFloat(meter, 1f);
            }
            b.frames(60);
            need(shapes(b.box.canvas).get(0).endsWith("#787878 128"), (i == 0 ? "list" : "nodes") + " hushed: grey and dim " + shapes(b.box.canvas));
            b.close();
        }

        // ---- Follow, and a wire into Flow
        String rise = "flow.source = rise\nflow.strength = 120\nflow.time = 20\nflow.walls = off\n";
        List<List<String>> free = draw(lab, nodes(rise), 1, 20), still = draw(lab, nodes(rise + "set r.follow = 0\n"), 1, 20), half = draw(lab, nodes(rise + "set r.follow = 50\n"), 1, 20);
        double a = top(free.get(0)) - top(free.get(1)), h = top(half.get(0)) - top(half.get(1));
        need(a > 20 && still.get(0).equals(still.get(1)) && h > a * 0.35 && h < a * 0.65, "Follow 0 stays put, 50 goes half as far (" + a + ", " + h + ")");
        String kick = rise + "node k src-kick 0 0\nset k.when = live\nwire k.o -> out.flow.strength\n";
        float[] up = new float[2];
        for (int i = 0; i < 2; i++) {
            GraphStrokeCheck.Bench b = new GraphStrokeCheck.Bench(lab, "x", GraphStrokeCheck.STILL);
            AlcRecipes.sandboxRecipe = nodes(kick);
            b.stroke();
            double was = top(shapes(b.box.canvas));
            b.music.set("Kick", i);
            b.frames(20);
            up[i] = (float) (was - top(shapes(b.box.canvas)));
            b.close();
        }
        need(Math.abs(up[0]) < 2 && up[1] > 20, "a kick wired into Strength lifts it while it plays (" + up[0] + ", " + up[1] + ")");
        // ---- several features at once, an unplugged end, and undo of a stroke that flows
        List<List<String>> all = draw(lab, nodes(rise + "life.wear = 8\nlife.split = 40\nlife.trail = 5\nlife.keep = 3\n"), 4, 40);
        need(all.get(1).size() >= 3, "Flow, Wear, Ghosts, Age and Keep at once: " + all.get(1));
    }

    public static void main(String[] args) throws Exception {
        final AlcModule lab = ListShapesCheck.lab();
        javax.swing.SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                AlcRecipes.sandboxSeed = 42L;
                try {
                    check(lab);
                } catch (Exception ex) {
                    ex.printStackTrace();
                    fails++;
                } finally {
                    AlcRecipes.sandboxSeed = null;
                }
            }
        });
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
