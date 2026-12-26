// needs module: brushLab
package org.alchemy.core;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

/** Swap on for slider brushes: a finished stroke's colours change places on a hit, on every kind of layer, and as nodes too */
public class SliderSwapCheck {

    static int fails;
    static final Color SECOND = new Color(0xF0A040);

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    public static void main(String[] args) throws Exception {
        System.setProperty("kinseam.brushesDir", java.nio.file.Files.createTempDirectory("brushes").toFile().getPath());
        NodeFillCheck.lab = ListShapesCheck.lab();
        javax.swing.SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                AlcRecipes.sandboxSeed = 42L;
                try {
                    check();
                } catch (Exception ex) {
                    ex.printStackTrace(System.out);
                    fails++;
                }
            }
        });
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }

    /** the box drawn, then looked at after 0, 1 and 2 hits: colours [when][shape], and where the shapes are */
    static List<List<String>> looks(AlcRecipe r, String source, boolean places) throws Exception {
        GraphStrokeCheck.Bench b = NodeFillCheck.bench(GraphStrokeCheck.STILL);
        List<List<String>> out = new ArrayList<List<String>>();
        try {
            AlcRecipes.sandboxRecipe = r;
            NodeFillCheck.box(b, true);
            b.frames(r.write().contains("steady") ? 15 : 3);   // (time to throw some)
            for (long hit = 0; hit < 3; hit++) {
                b.music.hits.put(source, hit);
                b.frames(1);
                List<String> l = new ArrayList<String>();
                for (AlcShape s : NodeFillCheck.all(b)) {
                    java.awt.GradientPaint g = s.getGradientPaint();
                    l.add(hex(s.getColor()) + (g == null ? "" : ">" + hex(g.getColor1()) + ">" + hex(g.getColor2()))
                            + (places ? " " + NodeFillCheck.show(s.getPath().getBounds2D()) : ""));
                }
                out.add(l);
            }
        } finally {
            b.close();
        }
        return out;
    }

    /** the colours frame by frame (100 ms each) with a hit before the frames in hits */
    static List<String> film(AlcRecipe r, int frames, int... hits) throws Exception {
        GraphStrokeCheck.Bench b = NodeFillCheck.bench(GraphStrokeCheck.STILL);
        List<String> out = new ArrayList<String>();
        try {
            AlcRecipes.sandboxRecipe = r;
            NodeFillCheck.box(b, true);
            b.frames(3);
            long n = 0;
            for (int i = 0; i < frames; i++) {
                for (int h : hits) {
                    n += h == i ? 1 : 0;
                }
                b.music.hits.put("Beat random", n);
                b.frames(1);
                StringBuilder s = new StringBuilder();
                for (AlcShape a : NodeFillCheck.all(b)) {
                    s.append(s.length() == 0 ? "" : ",").append(hex(a.getColor()));
                }
                out.add(s.toString());
            }
        } finally {
            b.close();
        }
        return out;
    }

    static AlcRecipe nodes(AlcRecipe r) throws Exception {
        return AlcRecipe.parse(AlcGraphConvert.convert(r, "S nodes").recipe.write());
    }

    static void fades() throws Exception {
        String head = "name = S\nlayer = ribbon\nL1.width = 12\nL1.colour = alt1\nL1.alts = #000000,#c8c8c8\nL1.swap = beat\n";
        AlcRecipe r = AlcRecipe.parse(head + "L1.swapfade = 400\n");
        List<String> l = film(r, 7, 1);
        need(l.toString().equals("[0, 323232, 646464, 969696, c8c8c8, c8c8c8, c8c8c8]"), "a fade of 400 ms takes four frames of 100 to get there: " + l);
        need(film(nodes(r), 7, 1).equals(l), "and as nodes: " + film(nodes(r), 7, 1));
        l = film(r, 7, 1, 3);
        need(l.toString().equals("[0, 323232, 646464, 323232, 0, 0, 0]"), "a hit before it is there turns it round where it is, without a jump: " + l);
        need(film(nodes(r), 7, 1, 3).equals(l), "and as nodes: " + film(nodes(r), 7, 1, 3));
        need(film(AlcRecipe.parse(head), 3, 1).toString().equals("[0, c8c8c8, c8c8c8]"), "without a fade it swaps at once");
        String two = "L1.gradient = two:#ff0000,#0000ff\nL1.swap = beat\nL1.swapfade = 300\n";
        for (String type : new String[]{"ribbon", "lines", "shape", "dots", "cells", "contours"}) {
            for (String c : new String[]{"along", "across", "inward", "tint", "random"}) {
                r = AlcRecipe.parse("name = S\ntoolbar.steps = 6\nlayer = " + type + "\nL1.colour = " + c + "\n" + two);
                l = film(r, 6, 1);
                need(new java.util.HashSet<String>(l.subList(0, 4)).size() == 4 && l.get(3).equals(l.get(5)), type + " " + c + " fades over, then rests");
                need("contours".equals(type) || film(nodes(r), 6, 1).equals(l), type + " " + c + " fades the same as nodes");
            }
        }
        r = AlcRecipe.parse("name = S\nlayer = ribbon\nL1.colour = along\nL1.pingpong = twice\n" + two);
        need(film(nodes(r), 6, 1).equals(film(r, 6, 1)), "with ping pong too");
        r = AlcRecipe.parse(head + "L1.swapfade = 250\n");
        need(r.write().contains("L1.swapfade = 250") && !AlcRecipe.parse(head).write().contains("swapfade") && "ms".equals(AlcRecipe.unit("L1.swapfade")), "saved with the brush, only when there is one, in ms");
    }

    static String hex(Color c) {
        return Integer.toHexString(c.getRGB() & 0xffffff);
    }

    static void check() throws Exception {
        String mine = hex(GraphStrokeCheck.MINE), second = hex(SECOND);
        String[][] on = {{"beat", "Beat random"}, {"bar", "Bar random"}, {"kick", "Kick random"}, {"snare", "Snare random"}};
        for (String[] k : on) {
            List<List<String>> l = looks(AlcRecipe.parse("name = S\nlayer = ribbon\nL1.width = 12\nL1.colour = mine\nL1.swap = " + k[0] + "\n"), k[1], false);
            need(l.get(0).toString().equals("[" + mine + "]") && l.get(1).toString().equals("[" + second + "]") && l.get(2).equals(l.get(0)),
                    "a finished ribbon goes from Primary to Secondary on a " + k[0] + ", and back on the next: " + l);
        }
        List<List<String>> l = looks(AlcRecipe.parse("name = S\nlayer = ribbon\nL1.width = 12\nL1.colour = alt2\nL1.alts = #ff0000,#0000ff\nL1.swap = beat\n"), "Beat random", false);
        need(l.toString().equals("[[ff], [ff0000], [ff]]"), "Colour alternate 2 goes to 1 and back: " + l);

        String two = "L1.gradient = two:#ff0000,#0000ff\nL1.alts = #ff0000,#0000ff\n";
        for (String type : new String[]{"ribbon", "lines", "shape", "dots", "stamps", "cells", "contours", "grow", "emit"}) {
            for (String fill : new String[]{"", "fill = loop\n"}) {
                for (String c : new String[]{"mine", "alt1", "along", "across", "inward", "tint", "random"}) {
                    String text = "name = S\n" + fill + "toolbar.steps = 6\nlayer = " + type + "\nL1.colour = " + c + "\n" + two + ("emit".equals(type) ? "L1.emiton = steady\nL1.amount = 60\n" : ""), what = type + " " + c + (fill.length() > 0 ? ", filled" : "");
                    AlcRecipe r = AlcRecipe.parse(text + "L1.swap = beat\n");
                    boolean still = !"emit".equals(type) && !"grow".equals(type);
                    l = looks(r, "Beat random", still);
                    List<List<String>> off = looks(AlcRecipe.parse(text), "Beat random", still);
                    need(!l.get(0).isEmpty(), what + ": there is something to see");
                    need(off.get(0).equals(l.get(0)), what + ": before a hit it is as it was without Swap on");
                    need(!still || off.get(0).equals(off.get(1)), what + ": without it nothing changes");
                    if (still) {
                        need(!l.get(0).equals(l.get(1)) && l.get(0).equals(l.get(2)), what + ": swaps, and swaps back");
                    } else {
                        need(!l.get(0).equals(l.get(1)), what + ": swaps");
                    }
                    AlcRecipe n = AlcRecipe.parse(AlcGraphConvert.convert(r, "S nodes").recipe.write());
                    List<List<String>> as = looks(n, "Beat random", still);
                    boolean same = "contours".equals(type) ? merged(as).equals(merged(l)) : !"emit".equals(type) ? as.equals(l)
                            : !as.get(0).equals(as.get(1)) && NodeConvertCheck.differ(NodeFillCheck.lab, r, n).length() == 0;   // (nodes put a colour's lines in one shape)
                    need(same, "as nodes it does the same: " + what + (same ? "" : "\n     " + cut(l) + "\n     " + cut(as)));
                }
            }
        }
        need(looks(AlcRecipe.parse("name = S\nlayer = dots\nL1.colour = spectrum\nL1.swap = beat\n"), "Beat random", true).get(1).equals(
                looks(AlcRecipe.parse("name = S\nlayer = dots\nL1.colour = spectrum\n"), "Beat random", true).get(1)), "the rainbow has no two ends: nothing swaps");

        fades();

        // only what changed is drawn again
        GraphStrokeCheck.Bench b = NodeFillCheck.bench(GraphStrokeCheck.STILL);
        AlcRecipes.sandboxRecipe = AlcRecipe.parse("name = S\nlayer = ribbon\nL1.swap = beat\n");
        NodeFillCheck.box(b, true);
        b.frames(3);
        java.awt.geom.GeneralPath was = NodeFillCheck.all(b).get(0).getPath();
        b.frames(20);
        need(NodeFillCheck.all(b).get(0).getPath() == was, "between beats the stroke rests");
        b.close();

        // the file, a variation, the Lab, the cost
        AlcRecipe r = AlcRecipe.parse("name = S\nlayer = ribbon\nL1.swap = snare\nvariation = V\n[V] L1.swap = bar\n");
        need(r.write().contains("L1.swap = snare") && AlcRecipe.parse(r.write()).layers[0].swap.equals("snare") && r.resolve("V").layers[0].swap.equals("bar")
                && !AlcRecipe.parse("name = S\nlayer = ribbon\n").write().contains("swap"), "saved with the brush, only when it is on, and a variation can have its own");
        need(AlcRecipe.parse("name = S\nlayer = ribbon\nL1.swap = sometimes\n").layers[0].swap.equals("off"), "a word it doesn't know is off");
        AlcRecipes.save(AlcRecipe.parse("name = Swapper\nlayer = ribbon\n"));
        AlcBrushLabWindow w = AlcBrushLabWindow.forTest();
        w.load("Swapper");
        w.selectItem("Layer 1");
        w.choose("Swap on", "kick");
        need(w.working().layers[0].swap.equals("kick"), "the Lab has it under Colour");
        need(w.hasSlider("L1.swapfade"), "and Swap fade, once Swap on is on");
        w.choose("Swap on", "off");
        need(!w.hasSlider("L1.swapfade"), "which goes when it is off");
        w.dispose();
        AlcRecipes.delete("Swapper");
    }

    /** each colour once, with where all of its shapes are together */
    static List<java.util.Map<String, java.awt.geom.Rectangle2D>> merged(List<List<String>> looks) {
        List<java.util.Map<String, java.awt.geom.Rectangle2D>> out = new ArrayList<java.util.Map<String, java.awt.geom.Rectangle2D>>();
        for (List<String> l : looks) {
            java.util.Map<String, java.awt.geom.Rectangle2D> m = new java.util.TreeMap<String, java.awt.geom.Rectangle2D>();
            for (String s : l) {
                String[] p = s.split("[ ,x]");
                java.awt.geom.Rectangle2D r = new java.awt.geom.Rectangle2D.Float(Float.parseFloat(p[1]), Float.parseFloat(p[2]), Float.parseFloat(p[3]), Float.parseFloat(p[4]));
                m.put(p[0], m.containsKey(p[0]) ? m.get(p[0]).createUnion(r) : r);
            }
            out.add(m);
        }
        return out;
    }

    static String cut(List<List<String>> l) {
        String s = l.toString();
        return s.length() > 330 ? s.substring(0, 330) + "..." : s;
    }
}
