package org.alchemy.core;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

/**
 * Tidy in both windows: nothing lies on anything, next to no wire runs behind a node, all of it on the grid, the same each time, one Undo,
 * and only the places change. With a folder it leaves pictures there.
 */
public class TidyCheck {

    static int fails, before, after;
    static String out;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        fails += ok ? 0 : 1;
    }

    static String bare(String text) {
        return text.replaceAll("(?m)^(node \\S+ \\S+) \\S+ \\S+", "$1").replaceAll("(?m)^(node=\\d+\\|[^|]*\\|[^|]*)\\|.*", "$1");
    }

    static void picture(java.awt.Component c, String name) throws Exception {
        if (out != null) {
            BufferedImage im = new BufferedImage(c.getWidth(), c.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = im.createGraphics();
            c.paint(g);
            ImageIO.write(im, "png", new File(out, name.replace(' ', '-') + ".png"));
        }
    }

    static void brush(String name, String text) throws Exception {
        NodeCanvasCheck.Desk d = new NodeCanvasCheck.Desk(text);
        d.c.setSize(1500, 900);
        int[] a = d.c.untidy();
        need(a[0] == 0 && a[1] == 0, name + ": it comes with nothing hidden: " + a[0] + " behind, " + a[1] + " meeting");
        int i = 0;
        for (AlcGraph.Node n : d.e.graph().nodes) {   // thrown about
            d.e.move(n.id, 97 * (i * 5 % 11), 61 * (i * 7 % 13));
            i++;
        }
        String was = d.text();
        a = d.c.untidy();
        long t = System.nanoTime();
        d.c.tidy();
        long ms = (System.nanoTime() - t) / 1000000;
        int[] b = d.c.untidy();
        before += a[0];
        after += b[0];
        String now = d.text();
        boolean grid = true;
        for (AlcGraph.Node n : d.e.graph().nodes) {
            grid &= n.x % 20 == 0 && n.y % 20 == 0 || d.e.graph().groupOf(n.id) != null;
        }
        need(b[1] == 0 && b[0] <= a[0] && grid && bare(now).equals(bare(was)) && ms < 4000, name + ": " + a[0] + " > " + b[0] + " behind, " + a[1] + " > " + b[1] + " meeting, " + d.e.graph().nodes.size() + " nodes, " + ms + " ms");
        picture(d.c, name);
        d.c.tidy();
        need(d.text().equals(now), name + ": again changes nothing");
        d.c.undo();
        need(d.text().equals(was), name + ": one Undo");
    }

    static void puppet(String name) throws Exception {
        AlcPuppets u = AlcPuppets.get();
        u.replace("Test", AlcPuppetMaker.sample(name, 1920, 1080));
        AlcPuppet p = u.puppet();
        String was = p.write();
        long t = System.nanoTime();
        p.tidy();
        long ms = (System.nanoTime() - t) / 1000000;
        int[] b = p.untidy();
        need(b[1] == 0 && b[0] <= 2 && ms < 4000 && bare(p.write()).equals(bare(was)), name + ": " + b[0] + " behind, " + b[1] + " meeting, " + p.nodes.size() + " nodes, " + ms + " ms");
        String now = p.write();
        p.tidy();
        need(p.write().equals(now), name + ": again changes nothing");
        if (name.equals("Moth")) {
            java.util.Set<Float> x = new java.util.HashSet<Float>();
            for (AlcPuppet.Node n : p.nodes) {
                if (n.title().endsWith("wing")) {
                    x.add(n.x);
                }
            }
            need(x.size() == 1, "the wings stand in one column");
        }
        AlcPuppetNodes v = new AlcPuppetNodes();
        v.setSize(1500, 900);
        picture(v, name);
    }

    static void check() throws Exception {
        for (Map.Entry<String, String> e : AlcGraphBrushes.BUILT_IN.entrySet()) {
            brush(e.getKey(), e.getValue());
        }
        need(after * 5 <= before, "all brushes: " + before + " > " + after + " behind a node");
        for (String s : AlcPuppetMaker.SAMPLES) {
            puppet(s);
        }
        // a group at the top edge opens with its title in sight, and Tidy then lays out its own nodes only
        NodeCanvasCheck.Desk d = new NodeCanvasCheck.Desk(AlcGraphBrushes.BUILT_IN.get("Meadow"));
        d.c.fit();
        for (AlcGraph.Group g : d.e.graph().groups) {
            d.c.open(g.id, true);
            java.awt.Point p = d.c.frameAt();
            need(p.x > 0 && p.y > 0 && p.x < d.c.getWidth() && p.y < d.c.getHeight(), g.name + "'s title is in sight: " + p);
            java.util.Map<String, String> was = new java.util.HashMap<String, String>();
            for (AlcGraph.Node n : d.e.graph().nodes) {
                was.put(n.id, n.x + " " + n.y);
            }
            d.c.tidy();
            boolean others = true;
            for (AlcGraph.Node n : d.e.graph().nodes) {
                others &= g.in.contains(n.id) || was.get(n.id).equals(n.x + " " + n.y);
            }
            need(others && d.c.untidy()[1] == 0 && d.c.untidy()[0] == 0, "Tidy inside " + g.name + " leaves the others");
            d.c.open(g.id, false);
        }
        // nothing to do, and odd ones: no wires, a loop, two islands
        List<AlcNodeTidy.Box> l = new ArrayList<AlcNodeTidy.Box>();
        List<AlcNodeTidy.Wire> w = new ArrayList<AlcNodeTidy.Wire>();
        AlcNodeTidy.lay(l, w, false, 0, 0);
        for (int i = 0; i < 9; i++) {
            l.add(new AlcNodeTidy.Box(i, 184, 60 + 30 * i, i == 3 ? 100 : 0));
        }
        AlcNodeTidy.lay(l, w, false, 7, 7);
        need(AlcNodeTidy.meeting(l) == 0, "nine without a wire");
        for (int i = 0; i < 3; i++) {
            w.add(new AlcNodeTidy.Wire(l.get(i), 12, l.get((i + 1) % 3), 12, true));
            w.add(new AlcNodeTidy.Wire(l.get(i), 12, l.get(i), 40, false));
        }
        w.add(new AlcNodeTidy.Wire(l.get(4), 12, l.get(5), 12, false));
        AlcNodeTidy.lay(l, w, false, 7, 7);
        need(AlcNodeTidy.meeting(l) == 0, "a loop, a pair, and four alone");
        AlcNodeTidy.lay(l, w, true, 7, 7);
        need(AlcNodeTidy.meeting(l) == 0, "the same the other way round");
        // a big one stays quick
        l.clear();
        w.clear();
        for (int i = 0; i < 60; i++) {
            l.add(new AlcNodeTidy.Box(i, 184, 60 + 17 * (i % 7), 0));
            if (i > 0) {
                w.add(new AlcNodeTidy.Wire(l.get(i), 12, l.get(i / 3), 12, i % 2 == 0));
            }
            if (i > 20) {
                w.add(new AlcNodeTidy.Wire(l.get(i), 12, l.get(i / 5), 35, false));
            }
        }
        long t = System.nanoTime();
        AlcNodeTidy.lay(l, w, false, 0, 0);
        long ms = (System.nanoTime() - t) / 1000000;
        need(ms < 6000 && AlcNodeTidy.meeting(l) == 0, "sixty nodes in " + ms + " ms, " + AlcNodeTidy.hidden(l, w) + " behind");
    }

    public static void main(String[] a) throws Exception {
        out = a.length > 0 ? a[0] : null;
        System.setProperty("kinseam.puppetsDir", java.nio.file.Files.createTempDirectory("puppets").toString());
        Alchemy.preferences = new AlcPreferences();
        Alchemy.canvas = new AlcCanvas(true);
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                try {
                    check();
                } catch (Throwable t) {
                    t.printStackTrace(System.out);
                    need(false, "it runs through");
                }
            }
        });
        System.out.println(fails == 0 ? "TIDY OK" : "TIDY FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
