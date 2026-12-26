package org.alchemy.core;

import java.awt.Color;
import java.awt.Point;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.List;
import javax.swing.JMenu;
import javax.swing.JMenuItem;

/** Small things put right in .50: groups of the same name, keys under a tray, previews that don't start the stroke again, long drawings for Claude */
public class NodeTidyCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static JMenuItem save(NodeCanvasCheck.Desk d, String text) {
        AlcGraph.Group q = NodeFoldCheck.q(d);
        JMenuItem m = NodeCanvasCheck.find(d.c.menu(d.c.titleAt(q.id)).getComponents(), "Save group");
        return text == null || !(m instanceof JMenu) ? m : NodeCanvasCheck.find(((JMenu) m).getMenuComponents(), text);
    }

    static void groups() throws Exception {
        System.setProperty("kinseam.brushesDir", java.nio.file.Files.createTempDirectory("brushes").toFile().getPath());
        NodeCanvasCheck.Desk a = NodeFoldCheck.grouped(), b = NodeFoldCheck.grouped();
        need(!(save(a, null) instanceof JMenu), "the first of a name is saved with one click");
        save(a, null).doClick();
        String first = AlcNodeGroups.text("Kick line");
        save(a, null).doClick();
        need(!(save(a, null) instanceof JMenu) && a.e.said().contains("already") && first.equals(AlcNodeGroups.text("Kick line")), "the same one again: it says it is there already: " + a.e.said());
        b.e.set("r", "width", "77");
        need(save(b, null) instanceof JMenu, "another one of that name asks first");
        if (!(save(b, null) instanceof JMenu)) {
            return;
        }
        save(b, "Keep both").doClick();
        need(AlcNodeGroups.names().equals(Arrays.asList("Kick line", "Kick line 2")) && first.equals(AlcNodeGroups.text("Kick line")), "Keep both leaves the first as it was: " + AlcNodeGroups.names());
        need(NodeFoldCheck.q(b).name.equals("Kick line 2") && AlcNodeGroups.text("Kick line 2").contains("Kick line 2") && b.e.said().contains("Kick line 2"), "and this one is Kick line 2 from now on: " + b.e.said());
        need(b.e.undo() && NodeFoldCheck.q(b).name.equals("Kick line"), "its new name is one undo step");
        save(b, "Replace Kick line").doClick();
        need(!first.equals(AlcNodeGroups.text("Kick line")) && AlcNodeGroups.text("Kick line").contains("77"), "Replace does, when asked for");
        b.e.set("r", "width", "78");
        save(b, "Keep both").doClick();
        need(AlcNodeGroups.names().size() == 3 && AlcNodeGroups.has("Kick line 3"), "the next free number: " + AlcNodeGroups.names());
    }

    static boolean under(NodeCanvasCheck.Desk d, String id) {
        AlcNodeBox b = d.c.box(id);
        return d.c.frame().intersects(new Rectangle2D.Double(b.n.x, b.y, b.w, b.h));
    }

    static void keys() {
        NodeCanvasCheck.Desk d = NodeFoldCheck.grouped();
        d.c.open(NodeFoldCheck.q(d).id, true);
        need(!under(d, "j"), "the Smooth starts beside the tray");
        for (String what : new String[]{"j", "j k"}) {
            d.c.choose(Arrays.asList(what.split(" ")));
            for (int i = 0; i < 10; i++) {
                d.key(KeyEvent.VK_DOWN, 0);
            }
            int moved = 0, beneath = 0;
            for (int i = 0; i < 60; i++) {
                float y = d.e.graph().node("j").y;
                d.key(KeyEvent.VK_UP, 0);
                moved += d.e.graph().node("j").y == y ? 0 : 1;
                beneath += under(d, "j") ? 1 : 0;
            }
            need(beneath == 0 && moved > 0, "arrow keys stop at the open group's tray (" + what + "), after " + moved + " steps");
            need(d.e.refused() && d.e.said().contains("open group"), "and it says why: " + d.e.said());
        }
        float y = d.e.graph().node("j").y;
        d.key(KeyEvent.VK_DOWN, 0);
        need(d.e.graph().node("j").y > y, "the other way is free");
        d.c.choose(Arrays.asList("r"));
        float x = d.e.graph().node("r").x;
        d.key(KeyEvent.VK_RIGHT, 0);
        need(d.e.graph().node("r").x == x + 10, "nodes on the tray move as before");
        // one that is there already can get out
        d.c.open(NodeFoldCheck.q(d).id, false);
        Rectangle2D f;
        d.c.open(NodeFoldCheck.q(d).id, true);
        f = d.c.frame();
        d.e.move("j", (float) f.getX() + 40, (float) f.getMaxY() - 30);
        d.c.choose(Arrays.asList("j"));
        x = d.e.graph().node("j").x;
        d.key(KeyEvent.VK_LEFT, 0);
        need(d.e.graph().node("j").x == x - 10, "one that is under it already can be moved out");
    }

    static void clicks() {
        NodeCanvasCheck.Desk d = new NodeCanvasCheck.Desk(NodeFoldCheck.START);
        Point p = new Point(1060, 660);
        d.mods = InputEvent.CTRL_DOWN_MASK;
        d.c.choose(Arrays.asList("w", "r"));
        d.twice(p);
        need(d.c.finder() == null && d.c.chosen().size() == 2, "Ctrl and a double-click on the empty canvas: no search, and the selection stays");
        d.mods = 0;
        d.twice(p);
        need(d.c.finder() != null, "a plain double-click still searches");
    }

    static void previews() {
        final AlcNodeView v = new AlcNodeView();
        v.setSize(1300, 800);
        v.stroke.hear(new GraphRunCheck.Fake());
        v.open("X", AlcGraph.read(NodeFoldCheck.START), new Runnable() {

            public void run() {
            }
        });
        v.canvas.setSize(1100, 700);
        v.canvas.fit();
        v.tick();
        AlcGraphRun r = v.stroke.run();
        v.canvas.edit().preview("w", true);
        v.tick();
        need(v.stroke.run() == r, "opening a preview leaves the test stroke going");
        need(v.canvas.preview("w") != null && v.canvas.preview("w").image() != null, "and its picture is there at once: " + v.canvas.preview("w"));
        v.canvas.edit().preview("out", true);
        v.tick();
        need(v.stroke.run() == r && v.canvas.preview("out") != null, "the Brush's too");
        v.canvas.edit().preview("w", false);
        v.tick();
        need(v.stroke.run() == r && v.canvas.preview("w") == null, "so does closing one");
        v.canvas.edit().preview("j", true);
        v.tick();
        need(v.stroke.run().op("j") != null, "a node that leads nowhere is still worked out");
        v.canvas.edit().set("r", "width", "33");
        v.tick();
        need(v.stroke.run() != r && v.stroke.run().op("j") != null, "a change to the brush draws it anew, its previews with it");
    }

    /** where the hit is, 0 to 1 across the picture */
    static double hit(BufferedImage p) {
        double peak = -1, at = 0;
        for (double x = 0.03; x < 0.98; x += 0.004) {
            double y = PreviewCheck.top(p, x, AlcNodeSkin.SIGNAL);
            if (y > peak) {
                peak = y;
                at = x;
            }
        }
        return peak > 0.5 ? at : -1;
    }

    static void seconds() {
        for (int every : new int[]{40, 66, 90, 98, 130, 250}) {
            GraphRunCheck.Fake m = new GraphRunCheck.Fake();
            AlcGraphRun r = PreviewCheck.run("node ki src-kick 0 0\n", GraphRunCheck.ink(90, 7), "ki");
            AlcNodePreview ki = new AlcNodePreview("ki");
            long hit = 0, t = 1000;
            for (; t < 9000; t += every) {
                boolean on = hit == 0 && t >= 6000;
                hit = on ? t : hit;
                m.set("Kick", on ? 1 : 0);
                GraphRunCheck.frame(r, m, 100);
                ki.tick(r, t);
            }
            t -= every;
            double at = hit(ki.picture(r, PreviewCheck.VIEW, Color.BLACK, 320, 200, t)), want = 0.03 + 0.94 * (1 - (t - hit) / 4000.0);
            need(Math.abs(at - want) < 0.06, "a tick every " + every + " ms: 4 seconds are 4 seconds, the hit at " + at + " for " + want);
        }
    }

    static void drawings() throws Exception {
        System.setProperty("kinseam.brushesDir", java.nio.file.Files.createTempDirectory("brushes").toFile().getPath());
        StringBuilder big = new StringBuilder("nodebrush = 1\nnode pen pen 0 0\nnode d mysvg 0 0\nsvg d name = Lace\n");
        for (int i = 0; i < 300; i++) {
            big.append("svg d layer 255 M").append(i).append(" 0L").append(i + 9).append(" 3L").append(i).append(" 9Z\n");
        }
        big.append("node e mysvg 0 200\nsvg e name = Dot\nsvg e layer 255 M0 0L9 0L9 9Z\nnode out brush 600 0\n");
        AlcRecipe r = AlcRecipe.parse(big.toString());
        r.name = "Lace brush";
        AlcRecipes.save(r);
        String all = AlcRecipes.get("Lace brush").write(), said = AlcControl.brief(all, "Lace brush");
        need(said.length() < all.length() / 5 && said.contains("svg d kept 301 lines from Lace brush") && said.contains("svg e layer 255"), "a long drawing is a line, a short one is whole: " + all.length() + " to " + said.length());
        need(AlcControl.whole(said).equals(all), "saving that line puts the drawing back");
        need(AlcControl.whole(all).equals(all) && AlcControl.brief("name = X\nlayer = ribbon\n", "X").equals("name = X\nlayer = ribbon\n"), "other text is left alone");
        need(AlcControl.whole(said.replace("\n", "\r\n")).replace("\r", "").equals(all), "with any line ends");
        for (String bad : new String[]{said.replace("from Lace brush", "from Nothing"), said.replace("svg d kept", "svg zz kept")}) {
            String why = null;
            try {
                AlcControl.whole(bad);
            } catch (RuntimeException ex) {
                why = ex.getMessage();
            }
            need(why != null && why.contains("full"), "one that can't be found stops the save, and says how to get it: " + why);
        }
    }

    public static void main(String[] args) throws Exception {
        javax.swing.SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                try {
                    groups();
                    keys();
                    clicks();
                    previews();
                    seconds();
                    drawings();
                } catch (Throwable t) {
                    t.printStackTrace(System.out);
                    fails++;
                }
            }
        });
        System.out.println(fails == 0 ? "NODETIDY OK" : "NODETIDY FAILED " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
