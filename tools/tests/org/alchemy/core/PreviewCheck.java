package org.alchemy.core;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Previews above nodes: what each kind shows, when it is drawn again, and how little time it may take */
public class PreviewCheck {

    static int fails;
    static final Rectangle2D VIEW = new Rectangle2D.Double(0, 0, 640, 400);
    static final Color CANVAS = new Color(0x102030);

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static AlcGraphRun run(String nodes, AlcGraphParts.Ink k, String... also) {
        return new AlcGraphRun(AlcGraph.read("nodebrush = 1\nnode out brush 0 0\nnode pen pen 0 0\n" + nodes), k, new AlcGraphPins(), Arrays.asList(also));
    }

    static BufferedImage pic(AlcGraphRun r, String id) {
        return new AlcNodePreview(id).picture(r, VIEW, CANVAS, 320, 200, 0);
    }

    static boolean near(int rgb, Color c, int by) {
        Color k = new Color(rgb);
        return Math.abs(k.getRed() - c.getRed()) <= by && Math.abs(k.getGreen() - c.getGreen()) <= by && Math.abs(k.getBlue() - c.getBlue()) <= by;
    }

    static int count(BufferedImage b, Color c) {
        int n = 0;
        for (int y = 0; y < b.getHeight(); y++) {
            for (int x = 0; x < b.getWidth(); x++) {
                n += near(b.getRGB(x, y), c, 24) ? 1 : 0;
            }
        }
        return n;
    }

    /** the highest pixel of this colour in a column, 0 the bottom, 1 the top; -1 none */
    static double top(BufferedImage b, double at, Color c) {
        int x = (int) Math.round(at * (b.getWidth() - 1));
        for (int y = 0; y < b.getHeight(); y++) {
            if (near(b.getRGB(x, y), c, 60)) {
                return 1 - y / (b.getHeight() - 1.0);
            }
        }
        return -1;
    }

    static final String BRANCH = "node al along 0 0\nset al.spacing = 60\nnode d dots 0 0\nset d.size = 30\nnode l1 layer 0 0\nset l1.c1 = #ff0000\nset l1.opacity = 255\n"
            + "node ri ribbon 0 0\nset ri.width = 40\nnode l2 layer 0 0\nset l2.c1 = #00ff00\nset l2.opacity = 255\n"
            + "wire pen.o -> al.a\nwire al.o -> d.a\nwire d.o -> l1.a\nwire pen.o -> ri.a\nwire ri.o -> l2.a\nwire l1.o -> out.1\nwire l2.o -> out.2\n";

    static void kinds() {
        AlcGraphParts.Ink k = GraphRunCheck.ink(90, 7);
        AlcGraphRun r = run(BRANCH, k);
        GraphRunCheck.Fake m = new GraphRunCheck.Fake();
        List<AlcGraphRun.Piece> all = GraphRunCheck.frame(r, m, 100);
        BufferedImage p = pic(r, "pen");
        int i = 30, x = Math.round(k.xs[i] / 2), y = Math.round(k.ys[i] / 2);
        need(near(p.getRGB(x, y), AlcNodeSkin.PATH, 60), "a path is a line in the path colour, where the stroke is");
        need(near(p.getRGB(160, 5), AlcNodeSkin.WELL, 2) && near(p.getRGB(5, 195), AlcNodeSkin.WELL, 2), "and nowhere else");
        p = pic(r, "al");
        AlcGraphParts.Points q = r.op("al").points;
        int on = 0;
        for (int j = 0; j < q.n; j++) {
            on += near(p.getRGB((int) (q.xs[j] / 2), (int) (q.ys[j] / 2)), AlcNodeSkin.POINTS, 40) ? 1 : 0;
        }
        need(q.n > 5 && on == q.n, "a dot at every point: " + on + " of " + q.n);
        need(count(pic(r, "d"), AlcNodeSkin.MARKS) > 200 && count(pic(r, "ri"), AlcNodeSkin.MARKS) > 1000, "marks are in the marks colour, before a layer colours them");
        BufferedImage a = pic(r, "l1"), b = pic(r, "l2");
        need(count(a, Color.RED) > 200 && count(a, Color.GREEN) == 0 && near(a.getRGB(3, 3), CANVAS, 1), "a layer alone, in its own colour, on the canvas's colour");
        need(count(b, Color.GREEN) > 1000 && count(b, Color.RED) == 0, "and the other one");
        BufferedImage w = pic(r, "out");
        need(count(w, Color.GREEN) > 500 && all.size() == 2, "the Brush shows both layers");
        BufferedImage first = pic(r, "out");
        need(first.getRGB((int) (q.xs[3] / 2), (int) (q.ys[3] / 2)) == Color.GREEN.getRGB(), "in the order they are drawn");

        String svg = "node al along 0 0\nset al.spacing = 80\nnode s mysvg 0 0\nset s.size = 60\nnode l layer 0 0\nset l.c1 = #00ff00\n"
                + "wire pen.o -> al.a\nwire al.o -> s.a\nwire s.o -> l.a\nwire l.o -> out.1\n";
        AlcGraph g = AlcGraph.read("nodebrush = 1\nnode out brush 0 0\nnode pen pen 0 0\n" + svg);
        g.node("s").drawing = ladybug();
        AlcGraphRun s = new AlcGraphRun(g, k, new AlcGraphPins());
        GraphRunCheck.frame(s, m, 100);
        BufferedImage c = pic(s, "s");
        Color red = null;
        double most = 0;
        for (AlcDrawing.Part part : g.node("s").drawing.parts) {
            if (part.colour != null && (red == null || part.path.getBounds2D().getWidth() * part.colour.getRed() > most)) {
                most = part.path.getBounds2D().getWidth() * part.colour.getRed();
                red = part.colour;
            }
        }
        need(red != null && count(c, red) > 50, "My SVG in the file's own colours");
        need(g.put(g.node("s"), "colours", "layer"), "its Colours can be the layer's");
        s = new AlcGraphRun(g, k, new AlcGraphPins());
        GraphRunCheck.frame(s, m, 100);
        c = pic(s, "s");
        need(count(c, AlcNodeSkin.MARKS) > 200 && count(c, red) == 0, "then it is in the marks colour");
    }

    static AlcDrawing ladybug() {
        for (AlcGraph.Node n : AlcGraph.read(AlcGraphBrushes.BUILT_IN.get("Ladybugs")).nodes) {
            if (n.drawing != null) {
                return n.drawing;
            }
        }
        return null;
    }

    static void signals() {
        AlcGraphParts.Ink k = GraphRunCheck.ink(90, 7);
        GraphRunCheck.Fake m = new GraphRunCheck.Fake();
        AlcGraphRun r = run("node pr src-pressure 0 0\nnode ki src-kick 0 0\nnode cu curve 0 0\nset cu.lo = 0\nset cu.hi = 2\nnode sp spectrum 0 0\nwire pr.o -> cu.a\n", k, "pr", "ki", "cu", "sp");
        GraphRunCheck.frame(r, m, 100);
        BufferedImage p = pic(r, "pr");
        double lo = top(p, 0.06, AlcNodeSkin.SIGNAL), hi = top(p, 0.94, AlcNodeSkin.SIGNAL);
        need(lo > 0.1 && hi > lo + 0.4, "Pressure is a line along the stroke, rising as it is pressed: " + lo + " " + hi);
        p = pic(r, "cu");
        hi = top(p, 0.94, AlcNodeSkin.SIGNAL);
        need(hi > 0.8 && hi <= 1 && top(p, 0.06, AlcNodeSkin.SIGNAL) < hi - 0.3, "a Curve that goes to 2 stays inside: " + hi);
        BufferedImage c = pic(r, "sp");
        need(!near(c.getRGB(20, 100), new Color(c.getRGB(160, 100)), 40) && c.getRGB(160, 5) == c.getRGB(160, 195), "colours are a strip along the stroke");

        AlcNodePreview ki = new AlcNodePreview("ki");
        long t = 0;
        for (int i = 0; i < 100; i++) {
            m.set("Kick", i == 60 ? 1 : 0);
            GraphRunCheck.frame(r, m, 100);
            ki.tick(r, t += 66);
        }
        p = ki.picture(r, VIEW, CANVAS, 320, 200, t);
        double peak = -1, at = 0;
        for (double x = 0.03; x < 0.98; x += 0.004) {
            double y = top(p, x, AlcNodeSkin.SIGNAL);
            if (y > peak) {
                peak = y;
                at = x;
            }
        }
        need(peak > 0.7 && at > 0.2 && at < 0.5, "Kick is its last 4 seconds, with the hit where it was: " + peak + " at " + at);
        for (int i = 0; i < 70; i++) {
            m.set("Kick", 0);
            GraphRunCheck.frame(r, m, 100);
            ki.tick(r, t += 66);
        }
        p = ki.picture(r, VIEW, CANVAS, 320, 200, t);
        peak = -1;
        for (double x = 0.03; x < 0.98; x += 0.004) {
            peak = Math.max(peak, top(p, x, AlcNodeSkin.SIGNAL));
        }
        need(peak >= 0 && peak < 0.3, "after 4 seconds the hit is gone: " + peak);
        ki.tick(r, t += 66);
        need(!ki.stale(r, VIEW, CANVAS, 320, 200), "a level that stays the same isn't drawn again");
    }

    static void slowly() {
        GraphRunCheck.Fake m = new GraphRunCheck.Fake();
        AlcGraphRun r = run("node ki src-kick 0 0\n", GraphRunCheck.ink(90, 7), "ki");
        AlcNodePreview ki = new AlcNodePreview("ki");
        double[] peak = new double[7];
        for (int s = 0; s < 7; s++) {   // drawing is slow: a tick a second
            m.set("Kick", s == 1 ? 1 : 0);
            GraphRunCheck.frame(r, m, 100);
            ki.tick(r, 5000 + s * 1000);
            BufferedImage p = ki.picture(r, VIEW, CANVAS, 320, 200, 0);
            for (double x = 0.03; x < 0.98; x += 0.004) {
                peak[s] = Math.max(peak[s], top(p, x, AlcNodeSkin.SIGNAL));
            }
        }
        need(peak[1] > 0.7 && peak[3] > 0.7 && peak[6] < 0.3, "4 seconds are 4 seconds when it is drawn once a second: " + peak[1] + " " + peak[3] + " " + peak[6]);
    }

    static void also() {
        AlcGraphParts.Ink k = GraphRunCheck.ink(90, 7);
        GraphRunCheck.Fake m = new GraphRunCheck.Fake();
        String loose = BRANCH + "node x along 0 0\nwire pen.o -> x.a\n";
        AlcGraphRun r = run(loose, k);
        GraphRunCheck.frame(r, m, 100);
        need(r.op("x") == null, "a node that leads nowhere isn't worked out for a stroke");
        r = run(loose, k, "x", "out", "nobody");
        need(GraphRunCheck.frame(r, m, 100).size() == 2 && r.op("x") != null && count(pic(r, "x"), AlcNodeSkin.POINTS) > 50, "with its preview open it is");
        for (String name : AlcGraphBrushes.BUILT_IN.keySet()) {
            AlcGraph g = AlcGraph.read(AlcGraphBrushes.BUILT_IN.get(name));
            g.nodes.add(new AlcGraph.Node("xx", "src-random", 0, 0));
            List<String> ids = new ArrayList<String>();
            for (AlcGraph.Node n : g.nodes) {
                ids.add(n.id);
            }
            AlcGraphRun one = new AlcGraphRun(g, GraphRunCheck.ink(90, 7), new AlcGraphPins()), two = new AlcGraphRun(g, GraphRunCheck.ink(90, 7), new AlcGraphPins(), ids);
            boolean same = true;
            for (int i = 0; i < 6; i++) {
                m.set("Kick", i % 3 / 2f).set("Bass", i / 6f);
                String a = GraphRunCheck.print(GraphRunCheck.frame(one, m, 100));
                GraphRunCheck.now -= 16;
                same &= a.equals(GraphRunCheck.print(GraphRunCheck.frame(two, m, 100)));
            }
            need(same, name + " draws the same with every preview open");
        }
    }

    static void again() {
        AlcGraphParts.Ink k = GraphRunCheck.ink(90, 7);
        GraphRunCheck.Fake m = new GraphRunCheck.Fake();
        AlcGraphRun r = run(BRANCH + "node ki src-kick 0 0\nwire ki.o -> d.size\n", k);
        GraphRunCheck.frame(r, m, 100);
        Map<String, AlcNodePreview> l = new LinkedHashMap<String, AlcNodePreview>();
        Map<String, BufferedImage> was = new LinkedHashMap<String, BufferedImage>();
        for (String id : new String[]{"pen", "al", "d", "l1", "ri", "l2", "out"}) {
            l.put(id, new AlcNodePreview(id));
            was.put(id, l.get(id).picture(r, VIEW, CANVAS, 160, 100, 0));
        }
        GraphRunCheck.frame(r, m, 100);
        boolean same = true;
        for (String id : l.keySet()) {
            same &= !l.get(id).stale(r, VIEW, CANVAS, 160, 100) && l.get(id).picture(r, VIEW, CANVAS, 160, 100, 0) == was.get(id);
        }
        need(same, "nothing changed: the same pictures");
        m.set("Kick", 1);
        GraphRunCheck.frame(r, m, 100);
        String s = "";
        for (String id : l.keySet()) {
            s += l.get(id).stale(r, VIEW, CANVAS, 160, 100) ? id + " " : "";
        }
        need(s.equals("d l1 out "), "Kick on the dots: only what follows is drawn again: " + s);
        need(l.get("pen").stale(r, VIEW, CANVAS, 200, 125), "another size is drawn again");
        need(l.get("l2").stale(r, VIEW, Color.WHITE, 160, 100) && !l.get("ri").stale(r, VIEW, Color.WHITE, 160, 100), "another canvas colour only where it is seen");
    }

    static void wrong() {
        GraphRunCheck.Fake m = new GraphRunCheck.Fake();
        String[] ids = {"pen", "al", "s", "l", "ki", "co", "out", "zz", "ri", "nobody"};
        String text = "node al along 0 0\nnode s mysvg 0 0\nnode l layer 0 0\nnode ki src-kick 0 0\nnode co colour 0 0\nnode zz sparkle 0 0\nnode ri ribbon 0 0\nwire pen.o -> ri.a\n";
        for (int n : new int[]{0, 1, 2}) {
            String bad = "";
            AlcGraphRun r = run(text, GraphRunCheck.ink(n, 7), ids);
            for (int i = 0; i < 3; i++) {
                GraphRunCheck.frame(r, m, 100);
                for (String id : ids) {
                    try {
                        AlcNodePreview p = new AlcNodePreview(id);
                        p.tick(r, i);
                        for (int[] d : new int[][]{{0, 0}, {-5, 3}, {5000, 3125}, {160, 100}}) {
                            BufferedImage b = p.picture(r, VIEW, CANVAS, d[0], d[1], i);
                            if (b == null || b.getWidth() > 640 || b.getHeight() > 400) {
                                bad += id + " size ";
                            }
                        }
                    } catch (RuntimeException ex) {
                        bad += id + " " + ex + " ";
                    }
                }
            }
            need(bad.length() == 0, "ink of " + n + " points: every node has a picture " + bad);
            need(words(r, "pen").equals(n == 0 ? "Draw a stroke" : ""), "and its words: " + words(r, "pen"));
            if (n > 0) {
                need(words(r, "al").equals("Nothing plugged in") && words(r, "l").equals("Nothing plugged in") && words(r, "out").equals("Nothing plugged in"), "nothing plugged in says so");
                need(words(r, "ki").equals("") && words(r, "co").equals("") && words(r, "ri").equals(""), "one with something to show has no words");
            }
        }
        AlcGraphRun r = run(BRANCH, GraphRunCheck.ink(90, 7));
        GraphRunCheck.frame(r, m, 100);
        r.op("d").fail(new IllegalStateException("test"));
        need(words(r, "d").equals("Stopped working") && pic(r, "d") != null, "a node that stopped says so");
        need(new AlcNodePreview("pen").picture(null, VIEW, CANVAS, 100, 60, 0) != null, "no stroke at all: an empty picture");
        r = run("node al along 0 0\nset al.spacing = 80\nnode s mysvg 0 0\nwire pen.o -> al.a\nwire al.o -> s.a\n", GraphRunCheck.ink(90, 7), "s");
        GraphRunCheck.frame(r, m, 100);
        need(words(r, "s").equals("No drawing yet"), "My SVG with no file says so: " + words(r, "s"));
    }

    static String words(AlcGraphRun r, String id) {
        AlcNodePreview p = new AlcNodePreview(id);
        p.picture(r, VIEW, CANVAS, 160, 100, 0);
        return p.words();
    }

    /** previews that take this long to draw, and count it */
    static class Slow extends AlcNodePreview.All {

        final long ms;
        final Map<String, Integer> drawn = new LinkedHashMap<String, Integer>();

        Slow(long ms) {
            this.ms = ms;
        }

        @Override
        AlcNodePreview make(final String id) {
            return new AlcNodePreview(id) {

                @Override
                boolean stale(AlcGraphRun run, Rectangle2D view, Color canvas, int wide, int high) {
                    return true;
                }

                @Override
                BufferedImage draw(AlcGraphRun run, Rectangle2D view, Color canvas, int wide, int high) {
                    try {
                        Thread.sleep(ms);
                    } catch (InterruptedException ex) {
                        throw new RuntimeException(ex);
                    }
                    drawn.put(id, (drawn.containsKey(id) ? drawn.get(id) : 0) + 1);
                    return new BufferedImage(8, 5, BufferedImage.TYPE_INT_RGB);
                }
            };
        }
    }

    static void pace() {
        AlcGraphRun r = run(BRANCH, GraphRunCheck.ink(90, 7));
        GraphRunCheck.frame(r, new GraphRunCheck.Fake(), 100);
        Slow one = new Slow(20);
        Map<String, Dimension> want = new LinkedHashMap<String, Dimension>();
        want.put("pen", new Dimension(100, 60));
        for (long t = 0; t < 1000; t += 66) {
            one.tick(r, want, VIEW, CANVAS, t);
        }
        need(one.drawn.get("pen") >= 2 && one.drawn.get("pen") <= 5, "one that takes 20 ms is drawn " + one.drawn.get("pen") + " times a second");
        one = new Slow(20);
        for (int i = 0; i < 8; i++) {
            want.put("n" + i, new Dimension(100, 60));
        }
        int all = 0;
        for (long t = 0; t < 2000; t += 66) {
            all += one.tick(r, want, VIEW, CANVAS, t).size();
        }
        need(all >= 5 && all <= 10 && one.drawn.size() >= 5, "nine of them share the same little time: " + all + " pictures in 2 seconds, " + one.drawn);
        Slow many = new Slow(2);
        want.clear();
        for (int i = 0; i < 8; i++) {
            want.put("n" + i, new Dimension(100, 60));
        }
        int most = 0;
        boolean fair = true;
        for (long t = 0; t < 40 * 66 && many.drawn.size() < 8; t += 66) {
            most = Math.max(most, many.tick(r, want, VIEW, CANVAS, t).size());
            fair &= many.drawn.size() == 8 || !many.drawn.values().contains(2);
        }
        need(many.drawn.size() == 8 && fair && most <= 3, "eight of 2 ms take turns: " + many.drawn + ", at most " + most + " a tick");
        want.remove("n0");
        many.tick(r, want, VIEW, CANVAS, 500);
        need(many.get("n0") == null && many.get("n1") != null, "a closed one is forgotten");

        AlcNodePreview.All l = new AlcNodePreview.All();
        want.clear();
        want.put("pen", new Dimension(100, 63));
        l.tick(r, want, VIEW, CANVAS, 0);
        BufferedImage first = l.get("pen").image();
        for (int i = 1; i <= 5; i++) {
            want.put("pen", new Dimension(100 + i * 10, 63 + i * 6));
            l.tick(r, want, VIEW, CANVAS, i * 1000);
            need(l.get("pen").image() == first, "while the zoom turns, the picture it has: " + i);
        }
        Set<String> s = l.tick(r, want, VIEW, CANVAS, 9000);
        need(s.equals(Collections.singleton("pen")) && l.get("pen").image().getWidth() == 150, "and once at the size it stops at");
        need(l.tick(r, want, VIEW, CANVAS, 10000).isEmpty(), "then not again");
    }

    /** how long the pictures of the heaviest strokes take */
    static void heavy() {
        String text = "node mi mirror 0 0\nset mi.mirror = 8\nwire pen.o -> mi.a\nnode al along 0 0\nset al.spacing = 1\nnode s stamps 0 0\nset s.size = 40\nset s.rough = 100\nnode l layer 0 0\nwire mi.o -> al.a\nwire al.o -> s.a\nwire s.o -> l.a\nwire l.o -> out.1\n";
        AlcGraphRun r = run(text, GraphRunCheck.ink(400, 7));
        GraphRunCheck.frame(r, new GraphRunCheck.Fake(), 100);
        for (String id : new String[]{"al", "s", "l", "out"}) {
            long best = Long.MAX_VALUE;
            for (int i = 0; i < 12; i++) {
                long t0 = System.nanoTime();
                new AlcNodePreview(id).picture(r, VIEW, CANVAS, 184, 115, 0);
                best = Math.min(best, System.nanoTime() - t0);
            }
            need(best < 60e6, id + " of " + r.op("al").points.n + " points: " + best / 100000 / 10.0 + " ms");
        }
    }

    public static void main(String[] a) {
        kinds();
        signals();
        slowly();
        also();
        again();
        wrong();
        pace();
        heavy();
        System.out.println(fails == 0 ? "PREVIEW CHECK OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
