package org.alchemy.core;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.awt.event.InputEvent;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;

/** Previews on the node canvas: where nodes stand when some are open, and that everything works where it is seen */
public class PreviewCanvasCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static final Rectangle2D VIEW = new Rectangle2D.Double(0, 0, 640, 400);
    /** three in a column, and one beside them */
    static final String COLUMN = "nodebrush = 1\nnode pen pen 0 0\nnode a curve 0 200\nnode b number 0 360\nnode c wave 0 480\nnode r ribbon 300 200\nnode l layer 600 200\nnode out brush 900 200\n"
            + "wire pen.o -> c.a\nwire c.o -> r.a\nwire b.o -> r.width\nwire r.o -> l.a\nwire l.o -> out.1\n";

    static double high(AlcNodeBox b) {
        return b.n.preview ? AlcNodeBox.above(b.w) : 0;
    }

    /** nodes and pictures that meet */
    static String meet(AlcNodeCanvas c) {
        String s = "";
        List<AlcGraph.Node> l = c.edit().graph().nodes;
        for (int i = 0; i < l.size(); i++) {
            for (int j = 0; j < l.size(); j++) {
                AlcNodeBox a = c.box(l.get(i).id), b = c.box(l.get(j).id);
                if (a != b && a.n.preview && new Rectangle2D.Double(a.n.x, a.y - high(a), a.w, high(a)).intersects(b.n.x, b.y - high(b), b.w, b.h + high(b))) {
                    s += a.n.id + "/" + b.n.id + " ";
                }
            }
        }
        return s;
    }

    static Map<String, Double> places(AlcNodeCanvas c) {
        Map<String, Double> m = new LinkedHashMap<String, Double>();
        for (AlcGraph.Node n : c.edit().graph().nodes) {
            m.put(n.id, c.box(n.id).y);
        }
        return m;
    }

    static void pushing() {
        NodeCanvasCheck.Desk d = new NodeCanvasCheck.Desk(COLUMN);
        AlcNodeCanvas c = d.c;
        Map<String, Double> start = places(c);
        boolean own = true;
        for (AlcGraph.Node n : d.e.graph().nodes) {
            own &= c.box(n.id).y == n.y;
        }
        need(own, "with none open every node is where it was put");
        d.e.preview("b", true);
        AlcNodeBox a = c.box("a"), b = c.box("b"), w = c.box("c");
        need(a.y == 200 && b.y == Math.max(360, a.y + a.h + 10 + AlcNodeBox.above(b.w)), "one with a preview clears the node above: " + b.y);
        need(w.y == Math.max(480, b.y + b.h + 10), "the one below keeps clear of it: " + w.y);
        need(c.box("r").y == 200 && c.box("l").y == 200 && c.box("out").y == 200, "the ones beside stay");
        d.e.preview("c", true);
        w = c.box("c");
        need(w.y == c.box("b").y + b.h + 10 + AlcNodeBox.above(w.w) && meet(c).length() == 0, "a chain of them: " + w.y);
        d.e.previews(false);
        need(places(c).equals(start), "closed: as before");
        d = new NodeCanvasCheck.Desk(COLUMN.replace("node b number 0 360", "node b number 0 230"));   // put on top of one another
        d.e.preview("a", true);
        double by = d.c.box("a").y - 200;
        need(by >= 0 && d.c.box("b").y == Math.max(230, d.c.box("a").y + 30), "two that overlap go down together: " + d.c.box("a").y + " " + d.c.box("b").y);
        for (String name : AlcGraphBrushes.BUILT_IN.keySet()) {
            d = new NodeCanvasCheck.Desk(AlcGraphBrushes.BUILT_IN.get(name));
            start = places(d.c);
            String text = d.text();
            d.e.previews(true);
            need(meet(d.c).length() == 0, name + ", every preview open: nothing meets " + meet(d.c));
            d.c.fit();
            boolean seen = true;
            for (AlcGraph.Node n : d.e.graph().nodes) {
                Rectangle r = d.c.previewAt(n.id);
                seen &= r != null && new Rectangle(0, 0, d.c.getWidth(), d.c.getHeight()).contains(r);
            }
            need(seen, "and Fit shows them all: " + name);
            d.e.previews(false);
            need(places(d.c).equals(start) && d.text().equals(text) && d.c.previewAt("pen") == null, "closed: as at the start");
        }
    }

    static void working() {
        NodeCanvasCheck.Desk d = new NodeCanvasCheck.Desk(COLUMN);
        AlcNodeCanvas c = d.c;
        d.e.preview("b", true);
        c.fit();
        need(c.box("c").y > 480 && c.box("b").y > 360, "two are pushed");
        need(c.hit(c.titleAt("c")).equals("title c") && c.hit(c.socketAt("c", "a")).equals("in c.a") && c.hit(c.controlAt("b", "v", 0.5)).equals("slider b.v"), "title, socket and slider are found where they are seen");
        float was = d.num("b", "v");
        Point p = c.controlAt("b", "v", 0.2);
        d.press(p);
        d.move(c.controlAt("b", "v", 0.8));
        d.lift(c.controlAt("b", "v", 0.8));
        need(d.num("b", "v") != was, "its slider slides: " + d.num("b", "v"));
        d.drag(c.socketAt("a", "o"), c.socketAt("c", "wave"));
        need(d.wired("a.o", "c.wave"), "a wire to it connects");
        int wire = GraphEditCheck.wire(d.e, "pen.o", "c.a");
        AlcGraph.Node n = c.dropped("smooth", c.wireAt(wire));
        need(n != null && d.wired("pen.o", n.id + ".o".replace(".o", ".a")) && d.wired(n.id + ".o", "c.a"), "a node dropped on its wire slots in");
        Rectangle r = c.previewAt("b");
        Point in = new Point((int) r.getCenterX(), (int) r.getCenterY());
        need(r.width > 20 && c.under(in).box.n.id.equals("b") && NodeCanvasCheck.words(c.menu(in)).contains("Hide preview"), "the picture is part of its node: " + c.hit(in));
        c.setSelected(null);
        d.press(in);
        d.lift(in);
        need("b".equals(c.selected()), "a click on it selects the node");
    }

    static void dragging() {
        NodeCanvasCheck.Desk d = new NodeCanvasCheck.Desk(COLUMN);
        AlcNodeCanvas c = d.c;
        d.e.preview("b", true);
        c.fit();
        String text = d.text();
        Point p = c.titleAt("c");
        d.press(p);
        d.lift(p);
        need(d.text().equals(text) && c.box("c").y > 480, "a click without a drag changes nothing");
        Map<String, Double> was = places(c);
        double y = c.box("c").y;
        d.press(p);
        d.move(new Point(p.x + 3, p.y));
        need(Math.abs(c.box("c").y - y) <= 1.01 / c.zoom(), "a dragged one doesn't jump: " + y + " " + c.box("c").y);
        // over the ones beside, which would push it
        Point to = new Point(p.x + 40, p.y + 60);
        d.move(to);
        Map<String, Double> now = places(c);
        now.put("c", was.get("c"));
        need(now.equals(was), "nothing else moves while it is dragged");
        Point t = c.titleAt("c");
        need(Math.abs(t.x - to.x) <= 1 && Math.abs(t.y - to.y) <= 1, "it follows the pointer");
        d.lift(to);
        t = c.titleAt("c");
        need(Math.abs(t.x - to.x) <= 1 && Math.abs(t.y - to.y) <= 1 && meet(c).length() == 0, "and stays where it is let go");
        need(d.e.undo() && d.text().equals(text), "one undo step");
        // the one with the preview, away from the column: the others come back up when it is let go
        p = c.titleAt("b");
        d.press(p);
        d.move(new Point(p.x, p.y + 5));
        d.move(new Point(p.x + 700, p.y + 200));
        need(c.box("c").y == was.get("c"), "still, until then");
        d.lift(new Point(p.x + 700, p.y + 200));
        need(c.box("c").y == 480, "let go: the one below comes back up");
        d.e.undo();
        // into the room a preview made: it lands between the same two, and nothing meets
        p = c.titleAt("c");
        d.e.preview("c", true);
        d.drag(c.titleAt("pen"), new Point(c.titleAt("pen").x, c.titleAt("b").y + 4));
        need(meet(c).length() == 0, "dropped among pushed ones nothing meets: " + places(c));
        d.press(c.titleAt("b"));
        d.move(new Point(c.titleAt("b").x + 50, c.titleAt("b").y + 50));
        d.key(KeyEvent.VK_ESCAPE, 0);
        need(!c.dragging() && meet(c).length() == 0, "given up: as it was");

        d = new NodeCanvasCheck.Desk(COLUMN);
        d.e.preview("b", true);
        d.c.setSelected("c");
        y = d.c.box("c").y;
        d.key(KeyEvent.VK_DOWN, 0);
        need(d.c.box("c").y == Math.round(y) + 10 || d.c.box("c").y == Math.round(y + 10), "Down moves a pushed one from where it is seen: " + y + " " + d.c.box("c").y);
        d.c.undo();
        d.key(KeyEvent.VK_RIGHT, 0);
        need(d.e.graph().node("c").x == 10 && d.e.graph().node("c").y == 480, "Right leaves its height as it was put");
        d.c.undo();
        text = d.text();
        d.key(KeyEvent.VK_UP, 0);
        need(d.text().equals(text), "Up against a preview: it stays");
    }

    static void opening() {
        NodeCanvasCheck.Desk d = new NodeCanvasCheck.Desk(COLUMN + "node zz sparkle 1200 0\n");
        AlcNodeCanvas c = d.c;
        JPopupMenu m = c.menu(c.titleAt("c"));
        JMenuItem i = NodeCanvasCheck.find(m.getComponents(), "Show preview");
        need(i != null && i.isEnabled(), "a node's menu: " + NodeCanvasCheck.words(m));
        i.doClick();
        need(d.e.graph().node("c").preview && NodeCanvasCheck.words(c.menu(c.titleAt("c"))).startsWith("Hide preview"), "opens it, and then can close it");
        NodeCanvasCheck.find(c.menu(c.titleAt("c")).getComponents(), "Hide preview").doClick();
        need(!d.e.graph().node("c").preview, "closes it");
        i = NodeCanvasCheck.find(c.menu(c.titleAt("zz")).getComponents(), "Show preview");
        need(i != null && !i.isEnabled() && AlcGraph.NEWER.equals(i.getToolTipText()), "a node from a newer Kinseam: grey, and says why");
        c.setSelected(null);
        Point space = new Point(5, 5);
        need(c.hit(space).equals(""), "a free place");
        NodeCanvasCheck.find(c.menu(space).getComponents(), "Show all previews").doClick();
        need(d.e.graph().node("a").preview && d.e.graph().node("out").preview && new Rectangle(0, 0, 1100, 700).contains(c.previewAt("pen")), "all open, and fitted to the window");
        space = new Point(3, 3);
        NodeCanvasCheck.find(c.menu(space).getComponents(), "Hide all previews").doClick();
        need(!d.e.anyPreview(), "all closed");

        c.setSelected("a");
        String quiet = c.getAccessibleContext().getAccessibleName();
        d.key(KeyEvent.VK_P, 0);
        need(d.e.graph().node("a").preview && c.getAccessibleContext().getAccessibleName().contains("preview open") && !quiet.contains("preview"), "P opens it, and it is read aloud");
        d.key(KeyEvent.VK_P, InputEvent.CTRL_DOWN_MASK);
        need(d.e.graph().node("a").preview, "Ctrl+P does nothing here");
        d.key(KeyEvent.VK_P, 0);
        need(!d.e.anyPreview(), "P closes it");
        c.setSelected(null);
        d.key(KeyEvent.VK_P, 0);
        need(!d.e.anyPreview() && d.e.said().equals("Select a node first."), "P with nothing selected says so: " + d.e.said());
        c.setSelected("zz");
        d.key(KeyEvent.VK_P, 0);
        need(d.e.refused() && d.e.said().equals(AlcGraph.NEWER), "P on a newer node says why not");

        // brought into sight
        d = new NodeCanvasCheck.Desk(COLUMN);
        d.c.zoom(2, 0, 0);
        d.c.setSelected("c");
        d.key(KeyEvent.VK_P, 0);
        Rectangle r = d.c.previewAt("c");
        need(r.y >= 0 && r.y < 700 && r.x >= 0 && r.x < 1100, "an opened one is brought into sight: " + r);
    }

    static void adding() {
        NodeCanvasCheck.Desk d = new NodeCanvasCheck.Desk(COLUMN);
        d.e.previews(true);
        d.c.fit();
        for (int k = 0; k < 3; k++) {
            AlcGraph.Node n = d.c.addMiddle("dots");
            need(n != null && meet(d.c).length() == 0, "a new node from the browser lands on no preview " + meet(d.c));
        }
        AlcGraph.Node n = d.c.dropped("dots", new Point((int) d.c.previewAt("b").getCenterX(), (int) d.c.previewAt("b").getCenterY()));
        need(n != null && meet(d.c).length() == 0, "one dropped on a picture either " + meet(d.c));
    }

    static void drawing() throws Exception {
        NodeCanvasCheck.Desk d = new NodeCanvasCheck.Desk(COLUMN);
        AlcNodeCanvas c = d.c;
        d.e.preview("c", true);
        d.e.preview("l", true);
        c.fit();
        AlcNodeStroke s = new AlcNodeStroke();
        s.hear(new GraphRunCheck.Fake());
        s.setSize(320, 200);
        s.sample();
        s.brush(d.e.graph(), d.pins, c.previewed());
        s.step(100);
        c.live(s.run());
        BufferedImage before = shot(c);
        for (int i = 1; i <= 6; i++) {
            c.previews(s.run(), s.view(), Color.BLACK, i * 1000);
        }
        BufferedImage after = shot(c);
        Rectangle r = c.previewAt("c");
        int path = 0, none = 0;
        for (int y = r.y + 2; y < r.y + r.height - 2; y++) {
            for (int x = r.x + 2; x < r.x + r.width - 2; x++) {
                path += PreviewCheck.near(after.getRGB(x, y), AlcNodeSkin.PATH, 40) ? 1 : 0;
                none += PreviewCheck.near(before.getRGB(x, y), AlcNodeSkin.PATH, 40) ? 1 : 0;
            }
        }
        need(path > 60 && none == 0, "the picture is on the canvas above the node: " + path);
        need(c.preview("c").image().getWidth() == r.width, "as sharp as it is shown: " + c.preview("c").image().getWidth() + " of " + r.width);
        BufferedImage was = c.preview("c").image();
        c.zoom(1.2, 0, 0);
        c.previews(s.run(), s.view(), Color.BLACK, 8000);
        need(c.preview("c").image() == was, "while it is zoomed the picture is only stretched");
        c.previews(s.run(), s.view(), Color.BLACK, 9000);
        need(c.preview("c").image().getWidth() == c.previewAt("c").width, "then drawn at the new size");
        was = c.preview("c").image();
        c.zoom(1, 0, 0);
        for (int i = 0; i < 40; i++) {
            c.zoom(0.1, 0, 0);
        }
        shot(c);
        for (int i = 0; i < 40; i++) {
            c.zoom(3, 0, 0);
        }
        c.previews(s.run(), s.view(), Color.BLACK, 20000);
        c.previews(s.run(), s.view(), Color.BLACK, 30000);
        need(c.preview("c").image().getWidth() <= AlcNodePreview.WIDEST, "never bigger than its limit");
        shot(c);
        d.e.previews(false);
        c.previews(s.run(), s.view(), Color.BLACK, 40000);
        need(c.preview("c") == null, "closed: forgotten");

        // the Lab's own timer: a loose node is worked out once its preview opens; and drawing comes first
        final AlcNodeView v = new AlcNodeView();
        v.setSize(1300, 800);
        v.stroke.hear(new GraphRunCheck.Fake());
        v.open("X", AlcGraph.read(COLUMN), new Runnable() {

            public void run() {
            }
        });
        v.canvas.setSize(800, 600);
        v.tick();
        need(v.stroke.run().op("a") == null, "a node that leads nowhere isn't worked out");
        v.canvas.edit().preview("a", true);
        v.tick();
        need(v.stroke.run().op("a") != null && v.canvas.preview("a") != null && v.canvas.preview("a").image() != null, "until its preview opens");
        AlcGraphRun r1 = v.stroke.run();
        v.canvas.edit().move("a", 0, 190);
        v.tick();
        need(v.stroke.run() == r1, "moving a node doesn't start the stroke again");
        java.lang.reflect.Field f = AlcPerf.class.getDeclaredField("msPerRender");
        f.setAccessible(true);
        f.setFloat(null, 60);
        v.canvas.edit().preview("b", true);
        for (int i = 0; i < 8; i++) {
            v.tick();
        }
        need(v.canvas.preview("b") == null, "drawing is slow: the previews wait");
        f.setFloat(null, 1);
        v.tick();
        need(v.canvas.preview("b") != null, "and go on when it isn't");
    }

    static BufferedImage shot(AlcNodeCanvas c) {
        BufferedImage i = new BufferedImage(c.getWidth(), c.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = i.createGraphics();
        c.paint(g);
        g.dispose();
        return i;
    }

    static void pictures(String to) throws Exception {
        for (String name : AlcGraphBrushes.BUILT_IN.keySet()) {
            NodeCanvasCheck.Desk d = new NodeCanvasCheck.Desk(AlcGraphBrushes.BUILT_IN.get(name));
            d.c.setSize(1500, 720);
            d.c.doLayout();
            d.e.previews(true);
            d.c.fit();
            AlcNodeStroke s = new AlcNodeStroke();
            GraphRunCheck.Fake m = new GraphRunCheck.Fake();
            s.hear(m);
            s.setSize(320, 200);
            s.sample();
            s.brush(d.e.graph(), d.pins, d.c.previewed());
            for (int i = 1; i < 80; i++) {
                m.set("Kick", (float) Math.exp(-(i % 8) / 2.0)).set("Bass", 0.5f + 0.4f * (float) Math.sin(i / 5.0));
                s.step(i * 66);
                d.c.live(s.run());
                d.c.previews(s.run(), s.view(), Color.BLACK, i * 1000);
            }
            javax.imageio.ImageIO.write(shot(d.c), "png", new java.io.File(to, name.replace(' ', '-') + ".png"));
        }
    }

    public static void main(String[] a) throws Exception {
        javax.swing.SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                try {
                    pushing();
                    working();
                    dragging();
                    opening();
                    adding();
                    drawing();
                    if (System.getProperty("pictures") != null) {
                        pictures(System.getProperty("pictures"));
                    }
                } catch (Throwable t) {
                    t.printStackTrace();
                    need(false, "no error: " + t);
                }
            }
        });
        System.out.println(fails == 0 ? "PREVIEW CANVAS CHECK OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
