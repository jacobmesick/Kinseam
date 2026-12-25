// needs module: brushLab
package org.alchemy.core;

import java.awt.geom.Rectangle2D;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/** The Layer node's shading, texture, moves and Pulse: a node brush's shapes carry just what a slider brush's do */
public class NodeLookCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static Object get(AlcShape s, String name) throws Exception {
        Field f = AlcShape.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(s);
    }

    /** everything about how a stroke's shapes look */
    static String look(AlcCanvas c) throws Exception {
        List<String> l = new ArrayList<String>();
        for (AlcShape s : c.shapes) {
            if (s.getPath().getCurrentPoint() != null) {
                Rectangle2D r = s.getPath().getBounds2D();
                l.add(Math.round(r.getMinX()) + "," + Math.round(r.getMinY()) + " " + Math.round(r.getWidth()) + "x" + Math.round(r.getHeight()) + " " + AlcGraph.hex(s.getColor()) + " " + s.getAlpha()
                        + " shade " + s.getShading() + "/" + s.getShadeDepth() + "/" + s.getTravel() + " grain " + s.getGrain() + "/" + get(s, "grainStrength") + "/" + get(s, "grainSize") + "/"
                        + get(s, "grainX") + "/" + get(s, "grainY"));
            }
        }
        return l.toString();
    }

    static String draw(AlcModule lab, AlcRecipe r, float kick) throws Exception {
        GraphStrokeCheck.Bench b = new GraphStrokeCheck.Bench(lab, "x", GraphStrokeCheck.STILL);
        try {
            AlcRecipes.sandboxRecipe = r;
            b.stroke();
            b.music.set("Kick", kick);
            b.frames(2);
            return look(b.box.canvas);
        } finally {
            b.close();
        }
    }

    static AlcRecipe nodes(String set) {
        StringBuilder s = new StringBuilder();
        for (String l : set.split("\n")) {
            s.append(l.matches("(node|wire|set) .*") ? l : "set l." + l).append('\n');
        }
        return NodeLivingCheck.nodes(s.toString());
    }

    static void both(AlcModule lab, String what, String set) throws Exception {
        String a = draw(lab, NodeLivingCheck.list(set.replaceAll("(?m)^", "L1.").replaceAll("L1.$", "")), 0), b = draw(lab, nodes(set), 0), none = draw(lab, nodes("opacity = 255"), 0);
        need(a.equals(b) && !b.equals(none), what + ": " + a + (a.equals(b) ? "" : "\n      nodes: " + b));
    }

    static void check(AlcModule lab) throws Exception {
        String grain = AlcGrain.names().get(0);
        for (String s : new String[]{"metal", "glass", "oil"}) {
            both(lab, s, "shading = " + s + "\ndepth = 80\ntravel = 30\n");
        }
        both(lab, "texture", "texture = " + grain + "\nstrength = 60\ngrain = 150\ngrainx = 12\ngrainy = -7\n");
        both(lab, "moved", "movex = 40\nmovey = -25\n");
        String kick = "node k src-kick 0 0\nset k.when = live\nset l.movex = 100\nwire k.o -> l.movex\n";
        String still = draw(lab, nodes(kick), 0), hit = draw(lab, nodes(kick), 1);
        need(still.startsWith("[88,") && hit.startsWith("[188,"), "Move X on the Kick jumps and comes back: " + still + hit);
        kick = "shading = metal\nnode k src-kick 0 0\nset k.when = live\nset l.depth = 100\nwire k.o -> l.depth\n";
        need(draw(lab, nodes(kick), 0).contains("1/0.0/0.0") && draw(lab, nodes(kick), 1).contains("1/1.0/0.0"), "Depth on the Kick " + draw(lab, nodes(kick), 1));

        // ---- several colours at once, all of them moved and shaded
        String many = draw(lab, nodes("shading = metal\nmovex = 40\nnode a src-along 0 0\nwire a.o -> l.c\n"), 0);
        need(many.split("shade 1/").length > 5 && !many.contains("shade 0/"), "every piece of a layer in many colours");

        // ---- files
        AlcGraph g = nodes("texture = " + grain + "\nshading = oil\n").graph;
        need(g.kept.isEmpty() && g.write("").contains("set l.texture = " + grain + "\n") && AlcGraph.read(g.write("")).write("").equals(g.write("")), "saved and read again");
        g = nodes("texture = gone.png\nshading = brass\ndepth = NaN\nmovex = 9e9\n").graph;
        need("flat".equals(g.choice(g.node("l"), "shading")) && g.num(g.node("l"), "depth") == 50 && g.num(g.node("l"), "movex") == 400 && "gone.png".equals(g.choice(g.node("l"), "texture")),
                "what makes no sense is held to the limits; a picture that is missing is remembered");
        need(draw(lab, nodes("texture = gone.png\n"), 0).equals(draw(lab, nodes("opacity = 255\n"), 0)), "and draws as none");

        // ---- Pulse
        GraphStrokeCheck.Bench b = new GraphStrokeCheck.Bench(lab, "x", GraphStrokeCheck.STILL);
        AlcRecipes.sandboxRecipe = Boolean.getBoolean("list") ? NodeLivingCheck.list("L1.pulse = 60\nL1.reach = 200\n") : nodes("pulse = 60\nreach = 200\n");
        b.stroke();
        java.lang.reflect.Method m = null;
        for (java.lang.reflect.Method q : b.box.module.getClass().getDeclaredMethods()) {
            if (q.getName().equals("pulseSource")) {
                m = q;
                m.setAccessible(true);
            }
        }
        float[] src = (float[]) m.invoke(b.box.module, new AlcFluid(640, 400, 64), false, AlcTime.ms());
        float most = 0;
        for (int i = 0; src != null && i < src.length; i++) {
            most = Math.max(most, Math.abs(src[i]));
        }
        need(most > 0, "Pulse breathes the fluid (" + most + ")");
        for (String to : new String[]{"l.pulse", "out.life.swell", "l.movex"}) {
            AlcGraph g2 = nodes("node k src-kick 0 0\nset k.when = live\nset l.pulse = 50\nwire k.o -> " + to + "\n").graph;
            boolean lives = new AlcGraphRun(g2, GraphRunCheck.ink(20, 1L), new AlcGraphPins()).lives();
            need(lives == to.equals("l.movex"), "a live wire into " + to + (lives ? " redraws it" : " leaves its marks alone"));
        }
        b.close();

        // ---- on the canvas
        NodeCanvasCheck.Desk d = new NodeCanvasCheck.Desk(NodeLivingCheck.NODES);
        String l = NodeLivingCheck.labels(d.c.box("l"));
        need(l.endsWith("Look, Move, "), "a Layer's sections are folded away: " + l);
        d.e.fold("l", "look", true);
        d.e.fold("l", "move", true);
        l = NodeLivingCheck.labels(d.c.box("l"));
        need(l.contains("Shading, Travel, Texture, Move") && !l.contains("Grain") && !l.contains("Reach"), "opened: " + l);
        d.e.set("l", "shading", "metal");
        d.e.set("l", "texture", grain);
        d.e.set("l", "pulse", "20");
        l = NodeLivingCheck.labels(d.c.box("l"));
        need(l.contains("Depth") && l.contains("Grain size") && l.contains("Reach") && l.contains("Look (Metal, texture)"), "and more when it matters: " + l);
        d.c.fit();
        NodeLivingCheck.picture(d.c, "look");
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
