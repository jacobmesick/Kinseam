// needs module: brushLab
package org.alchemy.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;

/** Slide: a ping pong gradient that travels along finished strokes with time or the music, for slider brushes and as nodes */
public class SlideCheck {

    static int fails;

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
                    moves();
                    music();
                    kinds();
                    rest();
                    step();
                    lab();
                } catch (Exception ex) {
                    ex.printStackTrace(System.out);
                    fails++;
                }
            }
        });
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }

    static final String HEAD = "name = S\ntoolbar.steps = 6\nlayer = ribbon\nL1.width = 12\nL1.colour = along\nL1.gradient = two:#000000,#ffffff\nL1.pingpong = once\n";

    /** the colours after each frame of 100 ms; a beat before the frames in beats; Bass and Kick at a level */
    static List<List<String>> film(AlcRecipe r, int frames, float level, int... beats) throws Exception {
        GraphStrokeCheck.Bench b = NodeFillCheck.bench(GraphStrokeCheck.STILL);
        List<List<String>> out = new ArrayList<List<String>>();
        try {
            AlcRecipes.sandboxRecipe = r;
            b.music.hits.put("Beat random", 7L);   // the music has been going for a while
            NodeFillCheck.box(b, true);
            b.frames(3);
            b.music.set("Bass", level).set("Kick", level);
            long n = 7;
            for (int i = 0; i < frames; i++) {
                for (int h : beats) {
                    n += h == i ? 1 : 0;
                }
                b.music.hits.put("Beat random", n);
                b.frames(1);
                List<String> l = new ArrayList<String>();
                for (AlcShape a : NodeFillCheck.all(b)) {
                    l.add(SliderSwapCheck.hex(a.getColor()));
                }
                out.add(l);
            }
        } finally {
            b.close();
        }
        return out;
    }

    static int grey(String hex) {
        return Integer.parseInt(hex, 16) & 255;
    }

    /** b is a, moved this many of its five steps on */
    static boolean on(List<String> a, List<String> b, int by) {
        boolean ok = a.size() == 6 && b.size() == 6;
        for (int k = 0; k < 6 && ok; k++) {
            ok = Math.abs(grey(b.get(k)) - grey(a.get(((k - by) % 5 + 5) % 5))) <= 3;
        }
        return ok;
    }

    static AlcRecipe nodes(AlcRecipe r) throws Exception {
        return AlcRecipe.parse(AlcGraphConvert.convert(r, "S nodes").recipe.write());
    }

    static void both(AlcRecipe r, List<List<String>> l, String what, float level, int... beats) throws Exception {
        List<List<String>> n = film(nodes(r), l.size(), level, beats);
        need(n.equals(l), what + ", the same as nodes" + (n.equals(l) ? "" : ": " + l + " " + n));
    }

    static void moves() throws Exception {
        AlcRecipe r = AlcRecipe.parse(HEAD + "L1.slide = time\nL1.slidespeed = 100\n");
        List<List<String>> l = film(r, 20, 0), still = film(AlcRecipe.parse(HEAD), 3, 0);
        need(still.get(0).equals(still.get(2)) && still.get(0).toString().equals("[0, 666666, cccccc, cccccc, 666666, 0]"), "without Slide a ping pong stays: " + still.get(0));
        boolean all = true;
        for (int i = 0; i + 2 < l.size(); i++) {
            all &= on(l.get(i), l.get(i + 2), 1);
        }
        need(all, "with time it travels towards the end, a fifth in 200 ms at 100%: " + l.subList(0, 5));
        all = true;
        for (List<String> a : l) {
            all &= Math.abs(grey(a.get(0)) - grey(a.get(5))) <= 3;
        }
        need(all, "and its ends always meet: no seam");
        both(r, l, "time", 0);
        r = AlcRecipe.parse(HEAD + "L1.slide = time\nL1.slidespeed = -100\n");
        l = film(r, 8, 0);
        need(on(l.get(0), l.get(2), -1) && on(l.get(2), l.get(4), -1), "below 0 it travels towards the start");
        both(r, l, "backwards", 0);
        r = AlcRecipe.parse(HEAD + "L1.slide = time\nL1.slidespeed = 100\nL1.slideway = back and forth\n");
        l = film(r, 40, 0);
        int there = 0, back = 0;
        for (int i = 0; i + 2 < l.size(); i++) {
            there += on(l.get(i), l.get(i + 2), 1) ? 1 : 0;
            back += on(l.get(i), l.get(i + 2), -1) ? 1 : 0;
        }
        need(there >= 12 && back >= 12, "back and forth: there " + there + ", back " + back);
        both(r, l, "back and forth", 0);
        // never faster than two a second, whatever is wired into it
        l = film(AlcRecipe.parse(HEAD + "L1.slide = time\nL1.slidespeed = 200\n"), 11, 0);
        need(on(l.get(0), l.get(5), 0) && on(l.get(5), l.get(10), 0), "at most two there-and-backs a second");
    }

    static void music() throws Exception {
        AlcRecipe r = AlcRecipe.parse(HEAD + "L1.slide = beat\nL1.slidespeed = 20\n");
        List<List<String>> l = film(r, 16, 0, 2, 8);
        need(l.get(0).equals(l.get(1)) && l.get(0).equals(film(AlcRecipe.parse(HEAD), 1, 0).get(0)), "Beat: it waits for one, however many there were before the stroke");
        need(!l.get(2).equals(l.get(0)) && on(l.get(0), l.get(5), 1) && l.get(5).equals(l.get(7)), "then glides a step of 20% and rests: " + l.subList(1, 7));
        need(on(l.get(0), l.get(14), 2), "the next beat takes it one more: " + l.get(14));
        both(r, l, "beat", 0, 2, 8);
        for (String by : new String[]{"bass", "kick"}) {
            r = AlcRecipe.parse(HEAD + "L1.slide = " + by + "\nL1.slidespeed = 20\n");
            l = film(r, 12, 0);
            need(new HashSet<List<String>>(l).size() == 1, by + ": in silence it rests");
            List<List<String>> soft = film(r, 11, 0.5f), loud = film(r, 11, 1);
            need(on(soft.get(0), soft.get(5), 1) && on(loud.get(0), loud.get(5), 2), by + " pushes it, harder the louder it is");
            l = film(r, 11, 5);
            need(on(l.get(0), l.get(5), 0), by + " far too loud: still at most two a second");
            both(r, loud, by, 1);
        }
        r = AlcRecipe.parse(HEAD + "L1.slide = beat\nL1.slidespeed = 200\n");
        l = film(r, 30, 0, 1, 2, 3, 4, 5, 6, 7, 8);
        need(l.get(28).equals(l.get(29)), "a roll of beats doesn't leave it running long after: it is at rest two seconds on");
    }

    static void kinds() throws Exception {
        String by = "L1.gradient = two:#ff0000,#0000ff\nL1.pingpong = twice\n", slide = "L1.slide = time\nL1.slidespeed = 60\n";
        for (String type : new String[]{"ribbon", "lines", "shape", "dots", "stamps", "cells", "contours", "grow"}) {
            for (String c : new String[]{"along", "across", "inward"}) {
                for (String fill : new String[]{"", "fill = loop\n"}) {
                    String text = "name = S\n" + fill + "toolbar.steps = 6\nlayer = " + type + "\nL1.colour = " + c + "\n" + by, what = type + " " + c + (fill.length() > 0 ? ", filled" : "");
                    AlcRecipe r = AlcRecipe.parse(text + slide);
                    List<List<String>> l = film(r, 4, 0), off = film(AlcRecipe.parse(text), 4, 0);
                    if (r.layers[0].pongs() == 0) {
                        need(l.equals(off), what + " has no run of colours to slide: as it was");
                        continue;
                    }
                    need(new HashSet<List<String>>(l).size() == 4, what + " slides");
                    List<List<String>> n = film(nodes(r), 4, 0);
                    boolean same = true;
                    for (int i = 0; i < 4; i++) {
                        same &= "contours".equals(type) ? new HashSet<String>(n.get(i)).equals(new HashSet<String>(l.get(i))) : n.get(i).equals(l.get(i));
                    }
                    need(same, what + ", the same as nodes" + (same ? "" : "\n     " + l.get(2) + "\n     " + n.get(2)));
                }
            }
        }
        AlcRecipe r = AlcRecipe.parse(HEAD + "L1.slide = time\nL1.slidespeed = 50\nL1.swap = beat\nL1.swapfade = 300\nL1.gradstart = 30\n");
        List<List<String>> l = film(r, 10, 0, 3);
        need(new HashSet<List<String>>(l).size() == 10, "with Swap on, a fade and a Gradient start together");
        both(r, l, "all of them", 0, 3);
        r = AlcRecipe.parse(HEAD.replace("once", "off") + "L1.slide = time\n");
        l = film(r, 4, 0);
        need(l.get(0).equals(l.get(3)), "without Ping pong nothing slides: it would show a seam");
        r = AlcRecipe.parse("nodebrush = 1\nname = S\nnode pen pen 0 0\nnode m ribbon 200 0\nnode c ramp 200 200\nset c.from = rainbow\nset c.pingpong = once\nset c.slide = time\nset c.slidespeed = 100\n"
                + "node l layer 400 0\nnode out brush 600 0\nwire pen.o -> m.a\nwire m.o -> l.a\nwire c.o -> l.c\nwire l.o -> out.1\n");
        l = film(r, 11, 0);
        need(!l.get(0).equals(l.get(3)) && l.get(0).equals(l.get(10)), "a node's rainbow slides too, and comes round in a second: " + l.get(0) + " " + l.get(10));
    }

    static void rest() throws Exception {
        // only what changed is drawn again
        GraphStrokeCheck.Bench b = NodeFillCheck.bench(GraphStrokeCheck.STILL);
        AlcRecipes.sandboxRecipe = AlcRecipe.parse(HEAD + "L1.slide = beat\n");
        NodeFillCheck.box(b, true);
        b.frames(3);
        java.awt.geom.GeneralPath was = NodeFillCheck.all(b).get(0).getPath();
        b.frames(20);
        need(NodeFillCheck.all(b).get(0).getPath() == was, "between beats the stroke rests");
        b.close();
        AlcRecipe r = AlcRecipe.parse(HEAD + "L1.slide = bass\nL1.slideway = back and forth\nL1.slidespeed = 40\nvariation = V\n[V] L1.slide = kick\n");
        String t = r.write();
        need(t.contains("L1.slide = bass") && t.contains("L1.slideway = back and forth") && t.contains("L1.slidespeed = 40") && AlcRecipe.parse(t).write().equals(t)
                && r.resolve("V").layers[0].slide.equals("kick") && r.resolve("V").layers[0].slideWay.equals("back and forth"), "saved with the brush, and a variation can have its own");
        need(!AlcRecipe.parse(HEAD).write().contains("slide"), "a brush without it is written as before");
        need(AlcRecipe.parse(HEAD + "L1.slide = maybe\nL1.slideway = up\n").write().equals(AlcRecipe.parse(HEAD).write()), "words it doesn't know are off, and one way");
        need("%".equals(AlcRecipe.unit("L1.slidespeed")) && AlcRecipe.range("L1.slidespeed").def == 25, "the speed is in percent, 25 as it comes");
    }

    /** two strokes, the second drawn half a dozen frames after the first: the colours of each, frame by frame */
    static List<List<List<String>>> two(AlcRecipe a, AlcRecipe c, int... beats) throws Exception {
        GraphStrokeCheck.Bench b = NodeFillCheck.bench(GraphStrokeCheck.STILL);
        List<List<List<String>>> out = new ArrayList<List<List<String>>>();
        try {
            b.music.hits.put("Beat random", 7L);
            b.music.set("Bass", 0.6f);
            AlcRecipes.sandboxRecipe = a;
            NodeFillCheck.box(b, true);
            b.frames(6);
            int first = NodeFillCheck.all(b).size();
            AlcRecipes.sandboxRecipe = c;
            NodeFillCheck.box(b, true);
            long n = 7;
            for (int i = 0; i < 9; i++) {
                if (i > 0) {
                    for (int h : beats) {
                        n += h == i ? 1 : 0;
                    }
                    b.music.hits.put("Beat random", n);
                    b.frames(1);
                }
                List<String> l = new ArrayList<String>();
                for (AlcShape s : NodeFillCheck.all(b)) {
                    l.add(SliderSwapCheck.hex(s.getColor()));
                }
                out.add(Arrays.asList(new ArrayList<String>(l.subList(0, first)), new ArrayList<String>(l.subList(first, l.size()))));
            }
        } finally {
            b.close();
        }
        return out;
    }

    /** frames in which both strokes show the same, leaving out the first (the second stroke was only just drawn) */
    static int same(List<List<List<String>>> l) {
        int k = 0;
        for (List<List<String>> f : l.subList(1, l.size())) {
            boolean ok = f.get(0).size() == f.get(1).size();
            for (int i = 0; ok && i < f.get(0).size(); i++) {
                ok = Math.abs(grey(f.get(0).get(i)) - grey(f.get(1).get(i))) <= 3;
            }
            k += ok ? 1 : 0;
        }
        return k;
    }

    static void step() throws Exception {
        String sync = "L1.slidesync = in step\n";
        for (String how : new String[]{"L1.slide = time\nL1.slidespeed = 70\n", "L1.slide = time\nL1.slidespeed = -70\nL1.slideway = back and forth\n", "L1.slide = bass\nL1.slidespeed = 30\n"}) {
            AlcRecipe own = AlcRecipe.parse(HEAD + how), in = AlcRecipe.parse(HEAD + how + sync);
            String what = how.replace("L1.", "").replace("\n", " ");
            need(same(two(own, own)) == 0, what + "on their own: two strokes show different places");
            List<List<List<String>>> l = two(in, in);
            need(same(l) == 8, what + "in step: the same on both, all the way: " + same(l) + " of 8 " + l.get(1));
            need(new HashSet<Object>(l.subList(1, 9)).size() == 8, "and they still travel");
            need(same(two(nodes(in), nodes(in))) == 8, "as nodes too");
            need(same(two(in, nodes(in))) == 8, "a slider brush and its nodes keep step with each other");
        }
        AlcRecipe in = AlcRecipe.parse(HEAD + "L1.slide = beat\nL1.slidespeed = 30\n" + sync);
        List<List<List<String>>> l = two(in, in, 2, 6);
        need(same(l) == 8 && !l.get(1).equals(l.get(5)) && l.get(4).equals(l.get(5)), "beat: they step together and rest together");
        AlcRecipe other = AlcRecipe.parse(HEAD + "L1.slide = time\nL1.slidespeed = 40\n" + sync), fast = AlcRecipe.parse(HEAD + "L1.slide = time\nL1.slidespeed = 90\n" + sync);
        need(same(two(other, fast)) < 3, "another speed is another step");
        String t = in.write();
        need(t.contains("L1.slidesync = in step") && AlcRecipe.parse(t).write().equals(t), "saved with the brush");
        need(!AlcRecipe.parse(HEAD + "L1.slide = time\n").write().contains("slidesync") && AlcRecipe.parse(HEAD + "L1.slidesync = what\n").write().equals(AlcRecipe.parse(HEAD).write()),
                "each stroke on its own unless it is asked for");
    }

    static boolean shown(AlcGraph g, AlcGraph.Node n, String key) {
        return AlcNodes.shown(g, n, AlcNodes.get(n.type).setting(key));
    }

    static void lab() throws Exception {
        AlcRecipes.save(AlcRecipe.parse(HEAD.replace("name = S", "name = Slider").replace("once", "off")));
        AlcBrushLabWindow w = AlcBrushLabWindow.forTest();
        w.load("Slider");
        w.selectItem("Layer 1");
        need(!w.hasSlider("L1.slidespeed"), "the Lab: no Slide without Ping pong");
        w.choose("Ping pong", "twice");
        w.choose("Slide", "beat");
        need(w.working().layers[0].slide.equals("beat") && w.hasSlider("L1.slidespeed"), "Slide is under Ping pong, its speed under it");
        w.choose("Slide way", "back and forth");
        need(w.working().layers[0].slideWay.equals("back and forth"), "and its way");
        w.choose("Slide sync", "in step");
        need(w.working().layers[0].slideSync.equals("in step"), "and whether strokes keep step");
        w.choose("Slide", "off");
        need(!w.hasSlider("L1.slidespeed"), "off: they go");
        w.dispose();
        AlcRecipes.delete("Slider");
        AlcGraph g = AlcGraph.read("nodebrush = 1\nnode c ramp 0 0\nset c.pingpong = once\n");
        AlcGraph.Node n = g.node("c");
        need(shown(g, n, "slide") && !shown(g, n, "slidespeed"), "the Ramp node shows Slide once Ping pong is on");
        n.set.put("slide", "time");
        need(shown(g, n, "slidespeed") && shown(g, n, "slideway") && shown(g, n, "slidesync"), "and its speed and way once it slides");
        n.set.put("pingpong", "off");
        need(!shown(g, n, "slide") && !shown(g, n, "slidespeed"), "without Ping pong, none of them");
    }
}
