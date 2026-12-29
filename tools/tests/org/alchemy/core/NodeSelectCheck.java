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
        snapped();
        AlcNodeSkin.snaps(false);   // the rest: to the pixel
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

    static void snapped() {
        AlcNodeSkin.snaps(true);
        NodeCanvasCheck.Desk d = desk(BASE);
        d.c.choose(Arrays.asList("w", "r", "l"));
        AlcGraph g = d.e.graph();
        float x = g.node("w").x - g.node("r").x, y = g.node("l").y - g.node("r").y;
        Point t = at(d, "r", 60, 10);
        d.drag(t, new Point(t.x + 43, t.y + 61));
        g = d.e.graph();
        need(g.node("r").x % AlcNodeSkin.GRID == 0 && g.node("r").y % AlcNodeSkin.GRID == 0, "of several, the one held snaps: " + g.node("r").x + ", " + g.node("r").y);
        need(Math.abs(g.node("w").x - g.node("r").x - x) < 0.01 && Math.abs(g.node("l").y - g.node("r").y - y) < 0.01, "and the others stay as far from it as they were");
    }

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

    static String menu(NodeCanvasCheck.Desk d, Point p) {
        return NodeCanvasCheck.words(d.c.menu(p));
    }

    static void pick(JPopupMenu m, String item) {
        NodeCanvasCheck.find(m.getComponents(), item).doClick();
    }

    static java.awt.datatransfer.Clipboard clip = new java.awt.datatransfer.Clipboard("a check's own");

    static void put(final Object what, final java.awt.datatransfer.DataFlavor as) {
        clip.setContents(new java.awt.datatransfer.Transferable() {

            public java.awt.datatransfer.DataFlavor[] getTransferDataFlavors() {
                return new java.awt.datatransfer.DataFlavor[]{as};
            }

            public boolean isDataFlavorSupported(java.awt.datatransfer.DataFlavor f) {
                return as.equals(f);
            }

            public Object getTransferData(java.awt.datatransfer.DataFlavor f) throws java.io.IOException {
                if (what == null) {
                    throw new java.io.IOException("gone");
                }
                return what;
            }
        }, null);
    }

    static void copying() {
        java.awt.datatransfer.DataFlavor text = java.awt.datatransfer.DataFlavor.stringFlavor;
        NodeCanvasCheck.Desk d = desk(BASE), o = desk(TALL);
        d.c.clipboard = o.c.clipboard = clip;
        String was = d.text(), there = o.text();
        // what isn't nodes
        Point empty = at(d, "k", 60, 130);
        for (int k = 0; k < 4; k++) {
            if (k == 1) {
                put("just some words", text);
            } else if (k == 2) {
                put(new BufferedImage(2, 2, 1), java.awt.datatransfer.DataFlavor.imageFlavor);
            } else if (k == 3) {
                put(null, text);
            }
            d.key(KeyEvent.VK_V, CTRL);
            need(d.text().equals(was) && !d.e.canUndo() && d.e.said().length() > 10 && menu(d, empty).contains("Paste (off)"), "nothing to paste (" + k + "): " + d.e.said());
        }
        d.c.clipboard = new java.awt.datatransfer.Clipboard("busy") {

            @Override
            public java.awt.datatransfer.Transferable getContents(Object r) {
                throw new IllegalStateException("cannot open system clipboard");
            }

            @Override
            public Object getData(java.awt.datatransfer.DataFlavor f) {
                throw new IllegalStateException("cannot open system clipboard");
            }

            @Override
            public void setContents(java.awt.datatransfer.Transferable t, java.awt.datatransfer.ClipboardOwner w) {
                throw new IllegalStateException("cannot open system clipboard");
            }

            @Override
            public boolean isDataFlavorAvailable(java.awt.datatransfer.DataFlavor f) {
                throw new IllegalStateException("cannot open system clipboard");
            }
        };
        d.c.choose(Arrays.asList("w", "r"));
        for (int k : new int[]{KeyEvent.VK_C, KeyEvent.VK_X, KeyEvent.VK_V}) {
            d.key(k, CTRL);
            need(d.text().equals(was) && d.e.refused() && d.e.said().contains("clipboard"), "the clipboard is busy: nothing changed: " + d.e.said());
        }
        d.c.clipboard = clip;

        // keys
        d.key(KeyEvent.VK_A, CTRL);
        need(d.c.chosen().size() == 6, "Ctrl+A selects all");
        d.c.choose(Arrays.asList("w", "r"));
        d.key(KeyEvent.VK_C, CTRL);
        need(d.text().equals(was) && d.e.said().equals("2 nodes copied."), "Ctrl+C copies: " + d.e.said());
        Point m = at(o, "s", 0, 220);
        o.mouse(MouseEvent.MOUSE_MOVED, m, 0, 0);
        o.key(KeyEvent.VK_V, CTRL);
        need(o.c.chosen().size() == 2 && o.e.graph().nodes.size() == 8 && o.e.said().equals("2 nodes pasted."), "Ctrl+V in another brush: there, and selected: " + o.e.said());
        AlcGraph.Node n = o.e.graph().node(o.c.chosen().iterator().next());
        need(o.c.titleAt(n.id).distance(m) < 40, "at the mouse");
        java.util.Set<String> first = new TreeSet<String>(o.c.chosen());
        o.key(KeyEvent.VK_V, CTRL);
        AlcGraph.Node q = o.e.graph().node(o.c.chosen().iterator().next());
        need(!first.contains(q.id) && (q.x != n.x || q.y != n.y), "pasted again it doesn't cover the first");
        o.c.undo();
        o.c.undo();
        need(o.text().equals(there), "a paste is one undo step");
        o.mouse(MouseEvent.MOUSE_EXITED, new Point(-5, -5), 0, 0);
        o.key(KeyEvent.VK_V, CTRL);
        Point c = o.c.titleAt(o.c.chosen().iterator().next());
        need(c.x > 300 && c.x < 800 && c.y > 200 && c.y < 500, "with the mouse elsewhere, in the middle of the view");
        o.c.undo();

        d.key(KeyEvent.VK_X, CTRL);
        need(d.e.graph().node("w") == null && d.e.graph().node("r") == null && d.e.said().equals("2 nodes cut. Undo brings them back."), "Ctrl+X cuts: " + d.e.said());
        d.key(KeyEvent.VK_V, CTRL);
        need(d.e.graph().nodes.size() == 6, "and they paste back");
        d.c.undo();
        d.c.undo();
        need(d.text().equals(was) && !d.e.canUndo(), "one step each");
        d.c.choose(Arrays.asList("w", "r"));
        d.key(KeyEvent.VK_D, CTRL);
        need(d.e.graph().nodes.size() == 8 && d.c.chosen().size() == 2 && !d.c.chosen().contains("w"), "Ctrl+D duplicates, and the new ones are selected");
        d.c.undo();
        d.c.setSelected("k");
        d.key(KeyEvent.VK_D, CTRL);
        need(d.e.graph().nodes.size() == 7, "one alone too");
        d.c.undo();
        d.c.setSelected(null);
        for (int k : new int[]{KeyEvent.VK_C, KeyEvent.VK_X, KeyEvent.VK_D}) {
            d.key(k, CTRL);
            need(d.e.refused() && d.text().equals(was), "none selected: " + d.e.said());
        }

        // menus
        d.c.choose(Arrays.asList("w", "r", "l"));
        String g = menu(d, at(d, "r", 60, 10));
        need(g.startsWith("3 nodes (off), ") && g.contains("Duplicate, ") && g.contains("Copy, ") && g.contains("Cut, ") && g.contains("Show previews, ") && g.contains("Delete, ") && d.c.chosen().size() == 3, "a group's menu: " + g);
        pick(d.c.menu(at(d, "r", 60, 10)), "Delete");
        need(d.e.graph().nodes.size() == 3, "its Delete deletes them all");
        d.c.undo();
        d.c.choose(Arrays.asList("w", "r", "l"));
        String one = menu(d, at(d, "k", 60, 10));
        need(chosen(d).equals("[k]") && one.contains("Copy, "), "a node outside the group gets its own menu, with Copy: " + one);
        need(menu(d, at(d, "pen", 60, 10)).contains("Copy (off)"), "the Pen path's Copy is off");
        d.c.setSelected("k");
        d.key(KeyEvent.VK_C, CTRL);
        String none = menu(d, empty);
        need(none.contains("Select all, ") && none.contains("Paste, "), "the empty canvas has Select all and Paste: " + none);
        pick(d.c.menu(empty), "Paste");
        need(d.e.graph().nodes.size() == 7 && d.c.titleAt(d.c.selected()).distance(empty) < 40, "Paste puts it there");
        pick(d.c.menu(empty), "Select all");
        need(d.c.chosen().size() == 7, "Select all selects all");

        // read aloud
        d = desk(BASE);
        d.c.choose(Arrays.asList("w", "r", "l"));
        need(d.c.getAccessibleContext().getAccessibleName().equals("3 nodes selected: Wave, Ribbon, Layer"), "read aloud: " + d.c.getAccessibleContext().getAccessibleName());
        // Up against a preview
        d = desk(TALL);
        d.c.choose(Arrays.asList("b", "c"));
        String t = d.text();
        d.key(KeyEvent.VK_UP, 0);
        need(d.text().equals(t), "Up on two that a preview pushed down does nothing");
        need(d.c.getInputMap(1).size() == 0 && d.c.getInputMap(2).size() == 0, "the canvas takes no keys from the Lab's text fields");
    }

    static void picture(String to) throws Exception {
        NodeCanvasCheck.Desk d = desk(AlcGraphBrushes.BUILT_IN.get("Night Vine"));
        d.c.setSize(1100, 480);
        d.c.doLayout();
        d.c.fit();
        d.c.removeAll();   // its buttons look like Kinseam's only in Kinseam
        d.press(at(d, "gr", -40, -20));
        d.move(at(d, "r2", 60, 40));
        BufferedImage im = new BufferedImage(2200, 960, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = im.createGraphics();
        g.scale(2, 2);
        d.c.paint(g);
        g.dispose();
        javax.imageio.ImageIO.write(im, "png", new java.io.File(to, "node-select.png"));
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
                    copying();
                    if (System.getProperty("pictures") != null) {
                        picture(System.getProperty("pictures"));
                    }
                } catch (Throwable t) {
                    t.printStackTrace();
                    fails++;
                }
            }
        });
        System.exit(fails == 0 ? 0 : 1);
    }
}
