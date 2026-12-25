package org.alchemy.core;

import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.event.FocusEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;

/** Selecting several nodes with Ctrl or a box, and moving, copying and deleting them, by mouse and keyboard, off the screen */
public class NodeSelectCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static final int CTRL = InputEvent.CTRL_DOWN_MASK;

    static NodeCanvasCheck.Desk desk(String t) {
        NodeCanvasCheck.Desk d = new NodeCanvasCheck.Desk(t);
        paint(d);
        return d;
    }

    static BufferedImage paint(NodeCanvasCheck.Desk d) {
        BufferedImage b = new BufferedImage(d.c.getWidth(), d.c.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = b.createGraphics();
        d.c.paint(g);
        g.dispose();
        return b;
    }

    static String chosen(NodeCanvasCheck.Desk d) {
        return new TreeSet<String>(d.c.chosen()).toString();
    }

    static void ctrl(NodeCanvasCheck.Desk d, Point p) {
        d.mods = CTRL;
        d.press(p);
        d.lift(p);
        d.mods = 0;
    }

    static void click(NodeCanvasCheck.Desk d, Point p) {
        d.press(p);
        d.lift(p);
    }

    /** a place on the screen from a node's own corner, as shown */
    static Point at(NodeCanvasCheck.Desk d, String id, double x, double y) {
        AlcNodeBox b = d.c.box(id);
        return d.c.screen(b.n.x + x, b.y + y);
    }

    static Map<String, double[]> shown(NodeCanvasCheck.Desk d) {
        Map<String, double[]> m = new HashMap<String, double[]>();
        for (AlcGraph.Node n : d.e.graph().nodes) {
            m.put(n.id, new double[]{n.x, d.c.box(n.id).y});
        }
        return m;
    }

    /** did just these move, all by the same? */
    static boolean moved(NodeCanvasCheck.Desk d, Map<String, double[]> was, double dx, double dy, String... ids) {
        boolean ok = true;
        for (Map.Entry<String, double[]> e : was.entrySet()) {
            boolean in = Arrays.asList(ids).contains(e.getKey());
            double x = d.e.graph().node(e.getKey()).x - e.getValue()[0], y = d.c.box(e.getKey()).y - e.getValue()[1];
            if (Math.abs(x - (in ? dx : 0)) > 1.01 || Math.abs(y - (in ? dy : 0)) > 1.01) {
                System.out.println("     " + e.getKey() + " moved " + x + ", " + y);
                ok = false;
            }
        }
        return ok;
    }

    static final String BASE = GraphEditCheck.START;

    static void picking() {
        NodeCanvasCheck.Desk d = desk(BASE);
        String was = d.text();
        // a box from above w to below r's title
        Point a = at(d, "w", 60, -40), b = at(d, "r", 60, 15);
        d.press(a);
        d.move(b);
        BufferedImage im = paint(d);
        need(chosen(d).equals("[]") && d.c.dragging(), "while the box is drawn nothing is selected yet");
        Point edge = new Point((a.x + b.x) / 2, a.y);
        need(im.getRGB(edge.x, edge.y) == AlcTheme.accent().getRGB(), "the box is drawn in the accent colour");
        d.lift(b);
        need(chosen(d).equals("[r, w]") && d.e.said().equals("2 nodes selected."), "a box takes the nodes it touches: " + chosen(d) + " " + d.e.said());
        need(d.text().equals(was) && !d.e.canUndo(), "selecting is no change to the brush");
        d = desk(BASE);
        d.drag(new Point(b.x, a.y), new Point(a.x, b.y));
        need(chosen(d).equals("[r, w]"), "drawn to the left it is the same: " + chosen(d));
        d.drag(at(d, "l", -8, -30), at(d, "l", 3, 3));
        need(chosen(d).equals("[l]"), "a new box starts again, and a corner is enough: " + chosen(d));
        d.drag(at(d, "l", 20, -30), at(d, "l", 20, 8));
        need(chosen(d).equals("[l]"), "a box with no width still touches");
        Point empty = at(d, "k", 60, 130);
        need(d.c.hit(empty).equals(""), "(empty there)");
        click(d, empty);
        need(chosen(d).equals("[]") && d.c.selected() == null, "a click on empty canvas selects none");
        ctrl(d, at(d, "w", 60, 10));
        ctrl(d, at(d, "r", 60, 10));
        ctrl(d, at(d, "k", 60, 10));
        need(chosen(d).equals("[k, r, w]") && "k".equals(d.c.selected()), "Ctrl+click adds: " + chosen(d));
        ctrl(d, at(d, "r", 60, 10));
        need(chosen(d).equals("[k, w]") && "k".equals(d.c.selected()), "and again takes away");
        ctrl(d, at(d, "k", 60, 10));
        need("w".equals(d.c.selected()), "the one picked before is the main one again");
        click(d, empty);
        ctrl(d, at(d, "w", 60, 10));
        d.mods = CTRL;
        d.drag(at(d, "w", 60, -40), at(d, "r", 60, 15));
        d.mods = 0;
        need(chosen(d).equals("[r]"), "Ctrl+box switches each it touches: " + chosen(d));

        // on the things in a node
        d = desk(BASE);
        for (Point p : new Point[]{d.c.controlAt("r", "width", 0.9), d.c.controlAt("l", "c1", 0.5), d.c.socketAt("w", "a"), d.c.socketAt("k", "o")}) {
            d.mods = CTRL;
            d.press(p);
            d.move(new Point(p.x + 30, p.y + 20));
            d.lift(new Point(p.x + 30, p.y + 20));
            d.mods = 0;
        }
        need(chosen(d).equals("[k, l, r, w]") && d.text().equals(was) && !d.e.canUndo() && !d.c.dragging(), "Ctrl+click on a slider, a swatch and sockets only selects: " + chosen(d));
        d.twice(empty);
        need(d.c.finder() != null && chosen(d).equals("[]"), "a double-click on empty canvas still searches");
    }

    static void moving() {
        NodeCanvasCheck.Desk d = desk(BASE);
        String was = d.text();
        double z = d.c.zoom();
        d.c.choose(Arrays.asList("w", "r", "l"));
        Map<String, double[]> at = shown(d);
        Point t = at(d, "r", 60, 10);
        d.drag(t, new Point(t.x + 40, t.y + 60));
        need(moved(d, at, 40 / z, 60 / z, "w", "r", "l") && chosen(d).equals("[l, r, w]"), "dragging one of three moves all, and they stay selected");
        d.c.undo();
        need(d.text().equals(was) && !d.e.canUndo() && chosen(d).equals("[l, r, w]"), "one undo step");
        t = at(d, "k", 60, 10);
        d.drag(t, new Point(t.x + 40, t.y + 10));
        need(moved(d, at, 40 / z, 10 / z, "k") && chosen(d).equals("[k]"), "one that isn't selected moves alone");
        d.c.undo();
        d.c.choose(Arrays.asList("w", "r", "l"));
        t = at(d, "r", 60, 10);
        d.press(t);
        need(chosen(d).equals("[l, r, w]"), "a press on one of three keeps them");
        d.move(new Point(t.x + 1, t.y + 1));
        d.lift(new Point(t.x + 1, t.y + 1));
        need(chosen(d).equals("[r]") && d.text().equals(was) && !d.e.canUndo(), "let go without moving, even with a shaky hand: just that one");
        d.c.choose(Arrays.asList("w", "r"));
        t = d.c.controlAt("r", "width", 0.5);
        d.wheel(t, -1);
        need(d.text().equals(was) && d.c.zoom() != z, "with several selected the wheel zooms, it doesn't turn a slider");
        d.c.fit();
        // given up
        for (int how = 0; how < 2; how++) {
            t = at(d, "r", 60, 10);
            d.press(t);
            d.move(new Point(t.x + 50, t.y + 50));
            if (how == 0) {
                d.key(KeyEvent.VK_ESCAPE, 0);
            } else {
                d.mouse(MouseEvent.MOUSE_PRESSED, t, 3, 1);
            }
            d.lift(t);
            need(d.text().equals(was) && chosen(d).equals("[r, w]") && !d.e.canUndo(), "a group's drag given up: as it was");
            Point a = at(d, "k", 60, 130), b = at(d, "k", 60, 10);
            d.press(a);
            d.move(b);
            if (how == 0) {
                d.key(KeyEvent.VK_ESCAPE, 0);
            } else {
                d.mouse(MouseEvent.MOUSE_PRESSED, b, 3, 1);
            }
            d.lift(b);
            need(chosen(d).equals("[r, w]") && !d.c.dragging(), "a box given up: the selection is as it was: " + chosen(d));
        }
        // keys
        at = shown(d);
        d.key(KeyEvent.VK_RIGHT, 0);
        d.key(KeyEvent.VK_DOWN, 0);
        need(moved(d, at, 10, 10, "w", "r"), "arrows move all of them");
        d.c.undo();
        need(d.text().equals(was), "as one step");
        d.key(KeyEvent.VK_DELETE, 0);
        need(d.e.graph().node("w") == null && d.e.graph().node("r") == null && chosen(d).equals("[]"), "Delete takes them all");
        d.c.undo();
        need(d.text().equals(was), "and undo brings them back");
        d.c.choose(Arrays.asList("w", "r"));
        d.key(KeyEvent.VK_P, 0);
        need(d.c.previewed().equals(Arrays.asList("w", "r")), "P opens every selected preview");
        d.e.preview("r", false);
        d.key(KeyEvent.VK_P, 0);
        need(d.c.previewed().size() == 2, "with one closed, P opens it");
        d.key(KeyEvent.VK_P, 0);
        need(d.c.previewed().isEmpty(), "with all open, P closes them");
        d.key(KeyEvent.VK_ESCAPE, 0);
        need(chosen(d).equals("[]"), "Esc selects none");
    }

    static final String TALL = "nodebrush = 1\nnode pen pen 0 0\nnode a wave 235 0\nset a.preview = on\nnode b wave 235 130\nset b.preview = on\nnode c wave 235 260\nnode s smooth 470 0\nnode out brush 940 0\n"
            + "wire pen.o -> a.a\nwire a.o -> b.a\nwire b.o -> c.a\n";

    static void previews() {
        NodeCanvasCheck.Desk d = desk(TALL);
        double z = d.c.zoom();
        Map<String, double[]> at = shown(d);
        need(at.get("b")[1] > 131 && at.get("c")[1] > 261, "(previews push b and c down)");
        // the whole column: nothing jumps, and the places it was put keep their distances
        d.c.choose(Arrays.asList("a", "b", "c"));
        Point t = at(d, "b", 60, 10), to = new Point(t.x + 12, t.y + 30);
        d.press(t);
        d.move(new Point(t.x + 45, t.y + 15));   // and back a little
        d.move(to);
        Map<String, double[]> now = shown(d);
        need(moved(d, at, 12 / z, 30 / z, "a", "b", "c"), "with previews open a column moves as one");
        d.lift(to);
        need(moved(d, now, 0, 0), "and nothing jumps on letting go");
        d.e.previews(false);
        need(Math.abs(d.e.graph().node("b").y - d.e.graph().node("a").y - 130) <= 1 && Math.abs(d.e.graph().node("c").y - d.e.graph().node("a").y - 260) <= 1, "closed again, they stand as far apart as they were put");

        // only the pushed ones: they stay where they are let go
        d = desk(TALL);
        z = d.c.zoom();
        at = shown(d);
        d.c.choose(Arrays.asList("b", "c"));
        t = at(d, "b", 60, 10);
        to = new Point(t.x + (int) (240 * z), t.y);
        d.drag(t, to);
        need(moved(d, at, (to.x - t.x) / z, 0, "b", "c"), "two pushed ones moved away from what pushed them stay where they are let go");
    }

    static void view() throws Exception {
        final NodeCanvasCheck.Desk d = desk(BASE);
        d.c.choose(Arrays.asList("w", "r"));
        Point e = at(d, "k", 60, 130), a = at(d, "k", 0, 0);
        d.key(KeyEvent.VK_SPACE, 0);
        d.press(at(d, "r", 60, 10));
        d.move(new Point(at(d, "r", 60, 10).x + 40, at(d, "r", 60, 10).y + 25));
        Point z = at(d, "k", 0, 0);
        need(z.x - a.x == 40 && z.y - a.y == 25 && chosen(d).equals("[r, w]"), "Space+drag moves the view, from on top of a node too, and leaves the selection");
        release(d, KeyEvent.VK_SPACE);
        d.lift(new Point(5, 5));
        need(!d.c.dragging(), "Space let go in the middle: no stuck hand");
        a = at(d, "k", 0, 0);
        d.key(KeyEvent.VK_SPACE, 0);
        for (java.awt.event.FocusListener l : d.c.getFocusListeners()) {
            l.focusLost(new FocusEvent(d.c, FocusEvent.FOCUS_LOST));
        }
        d.drag(at(d, "k", 60, 130), at(d, "k", 60, 170));
        need(at(d, "k", 0, 0).equals(a), "the keys gone elsewhere with Space down: the next drag is a box");
        d.c.choose(Arrays.asList("w", "r"));
        d.mouse(MouseEvent.MOUSE_PRESSED, at(d, "k", 60, 130), 2, 1);
        d.mouse(MouseEvent.MOUSE_DRAGGED, at(d, "k", 80, 130), 2, 0);
        d.mouse(MouseEvent.MOUSE_RELEASED, at(d, "k", 80, 130), 2, 1);
        need(chosen(d).equals("[r, w]"), "the middle button leaves the selection too");

        // zoomed
        for (double k : new double[]{0.01, 100}) {
            d.c.fit();
            d.c.zoom(k, at(d, "w", 0, 0).x, at(d, "w", 0, 0).y);
            Point w = at(d, "w", 0, 0);
            d.drag(new Point(w.x + 2, w.y - 6), new Point(w.x + 8, w.y + 4));
            need(chosen(d).equals("[w]"), "at zoom " + d.c.zoom() + " the box takes what it touches: " + chosen(d));
            d.drag(new Point(w.x + 2, w.y - 12), new Point(w.x + 8, w.y - 4));
            need(chosen(d).equals("[]"), "and not what it doesn't");
        }
    }

    static void release(NodeCanvasCheck.Desk d, int code) {
        for (java.awt.event.KeyListener l : d.c.getKeyListeners()) {
            l.keyReleased(new KeyEvent(d.c, KeyEvent.KEY_RELEASED, System.currentTimeMillis(), 0, code, KeyEvent.CHAR_UNDEFINED));
        }
    }

    static void gone() {
        NodeCanvasCheck.Desk d = desk(BASE);
        AlcGraph.Node n = d.e.add("dots", 300, 500);
        d.c.choose(Arrays.asList(n.id, "w"));
        d.c.undo();
        need(chosen(d).equals("[w]") && "w".equals(d.c.selected()), "undo takes a selected node away: it isn't selected any more");
        d.c.choose(Arrays.asList("w", "nobody"));
        need(chosen(d).equals("[w]"), "only nodes that are there can be selected");
        d.c.open(new AlcGraphEdit(AlcGraph.read(TALL), new Runnable() {

            public void run() {
            }
        }));
        need(chosen(d).equals("[]"), "another brush: none selected");
    }

    /** a preview counts as part of its node */
    static void overPreview() {
        NodeCanvasCheck.Desk d = desk(TALL);
        d.drag(at(d, "a", 230, -60), at(d, "a", 100, -50));
        need(chosen(d).equals("[a]"), "a box that touches only the preview takes its node: " + chosen(d));
        ctrl(d, at(d, "a", 60, -50));
        need(chosen(d).equals("[]"), "and Ctrl+click on the preview takes it away");
    }

    public static void main(String[] a) throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                try {
                    picking();
                    moving();
                    previews();
                    overPreview();
                    view();
                    gone();
                } catch (Throwable t) {
                    t.printStackTrace();
                    fails++;
                }
            }
        });
        System.exit(fails == 0 ? 0 : 1);
    }
}
