package org.alchemy.core;

import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.event.FocusEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.font.FontRenderContext;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;

/** The node canvas by mouse and keyboard, off the screen: wires, sliders, menus, zoom, given-up drags, and that no words overlap */
public class NodeCanvasCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    /** a canvas and a hand to work it with */
    static final class Desk {

        final AlcNodeCanvas c;
        final AlcGraphEdit e;
        final AlcGraphPins pins = new AlcGraphPins();
        int said;
        /** keys held while the mouse works: InputEvent.CTRL_DOWN_MASK */
        int mods;

        Desk(String text) {
            final AlcNodeCanvas[] box = new AlcNodeCanvas[1];
            e = new AlcGraphEdit(AlcGraph.read(text), new Runnable() {

                public void run() {
                    box[0].repaint();
                }
            });
            e.pins(pins);
            c = box[0] = new AlcNodeCanvas(e);
            c.onSay = new Runnable() {

                public void run() {
                    said++;
                }
            };
            c.clipboard = new java.awt.datatransfer.Clipboard("a check's own");
            c.setSize(1100, 700);
            c.doLayout();
        }

        void mouse(int id, Point p, int button, int clicks) {
            int held = mods | (id == MouseEvent.MOUSE_RELEASED || button == 0 ? 0 : InputEvent.getMaskForButton(button));
            c.dispatchEvent(new MouseEvent(c, id, System.currentTimeMillis(), held, p.x, p.y, clicks, false, id == MouseEvent.MOUSE_DRAGGED ? 0 : button));
        }

        void press(Point p) {
            mouse(MouseEvent.MOUSE_PRESSED, p, 1, 1);
        }

        void move(Point p) {
            mouse(MouseEvent.MOUSE_DRAGGED, p, 1, 0);
        }

        void lift(Point p) {
            mouse(MouseEvent.MOUSE_RELEASED, p, 1, 1);
        }

        void drag(Point a, Point b) {
            press(a);
            move(new Point((a.x + b.x) / 2, (a.y + b.y) / 2));
            move(b);
            lift(b);
        }

        void twice(Point p) {
            press(p);
            lift(p);
            mouse(MouseEvent.MOUSE_PRESSED, p, 1, 2);
            mouse(MouseEvent.MOUSE_RELEASED, p, 1, 2);
        }

        KeyEvent key(int code, int mods) {
            KeyEvent k = new KeyEvent(c, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), mods, code, KeyEvent.CHAR_UNDEFINED);
            for (java.awt.event.KeyListener l : c.getKeyListeners()) {
                l.keyPressed(k);
            }
            return k;
        }

        void wheel(Point p, int by) {
            c.dispatchEvent(new MouseWheelEvent(c, MouseEvent.MOUSE_WHEEL, System.currentTimeMillis(), 0, p.x, p.y, 0, false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, by));
        }

        boolean wired(String from, String to) {
            return GraphEditCheck.wire(e, from, to) >= 0;
        }

        float num(String id, String key) {
            return e.graph().num(e.graph().node(id), key);
        }

        String text() {
            return GraphEditCheck.text(e);
        }
    }

    static GraphRunCheck.Fake music() {
        GraphRunCheck.Fake f = new GraphRunCheck.Fake();
        f.set("Kick", 0.6f).set("Bass", 0.5f);
        return f;
    }

    static JMenuItem find(Component[] in, String text) {
        for (Component m : in) {
            if (m instanceof JMenuItem && ((JMenuItem) m).getText().startsWith(text)) {
                return (JMenuItem) m;
            }
            JMenuItem sub = m instanceof JMenu ? find(((JMenu) m).getMenuComponents(), text) : null;
            if (sub != null) {
                return sub;
            }
        }
        return null;
    }

    static String words(JPopupMenu m) {
        StringBuilder b = new StringBuilder();
        for (Component c : m.getComponents()) {
            b.append(c instanceof JMenuItem ? ((JMenuItem) c).getText() + (c.isEnabled() ? "" : " (off)") : "-").append(", ");
        }
        return b.toString();
    }

    static BufferedImage picture(AlcNodeCanvas c) {
        BufferedImage im = new BufferedImage(c.getWidth(), c.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = im.createGraphics();
        c.paint(g);
        g.dispose();
        return im;
    }

    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                try {
                    check();
                } catch (Throwable t) {
                    t.printStackTrace(System.out);
                    fails++;
                }
            }
        });
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }

    static void check() throws Exception {
        String base = GraphEditCheck.START;
        Desk d = new Desk(base);
        String start = d.text();

        // ---- the window finds its size after the brush is opened: all of it in sight, until the view is moved
        for (int[] size : new int[][]{{1400, 900}, {620, 480}}) {
            d.c.setSize(size[0], size[1]);
            d.c.doLayout();
            need(new java.awt.Rectangle(size[0], size[1]).contains(d.c.socketAt("w", "a")) && new java.awt.Rectangle(size[0], size[1]).contains(d.c.socketAt("out", "1")),
                    "fitted to " + size[0] + " x " + size[1]);
        }
        d.c.zoom(1.5, 300, 200);
        double kept = d.c.zoom();
        d.c.setSize(1400, 900);
        d.c.doLayout();
        need(d.c.zoom() == kept, "a view the artist chose stays");
        d = new Desk(base);

        // ---- wires, at three zooms
        for (double z : new double[]{0, 0.5, 2}) {
            d = new Desk(base);
            if (z > 0) {
                d.c.setSize(2400, 1600);
                d.c.fit();
                Point p = d.c.socketAt("w", "a");
                d.c.zoom(z / d.c.zoom(), p.x, p.y);
            }
            String at = " (zoom " + Math.round(d.c.zoom() * 100) + "%)";
            need(d.c.hit(d.c.socketAt("w", "o")).equals("out w.o") && d.c.hit(d.c.socketAt("w", "wavelength")).equals("in w.wavelength"), "sockets are where they are drawn" + at);
            d.drag(d.c.socketAt("k", "o"), d.c.socketAt("w", "wave"));
            need(d.wired("k.o", "w.wave") && d.e.said().equals("Connected."), "an output dragged to a setting" + at);
            d.drag(d.c.socketAt("w", "wavelength"), d.c.socketAt("k", "o"));
            need(d.wired("k.o", "w.wavelength"), "or a setting back to an output" + at);
            Point to = d.c.socketAt("w", "a"), from = d.c.socketAt("l", "o");
            d.press(from);
            need(d.c.state(d.c.box("out"), d.c.box("out").row("2", false)) == AlcNodeCanvas.FITS && d.c.state(d.c.box("r"), d.c.box("r").row("a", false)) == AlcNodeCanvas.FADED,
                    "while dragging, what fits stands out and the rest fades" + at);
            d.move(to);
            need(AlcGraphRules.ONLY_BRUSH.equals(d.c.denied()) && d.c.state(d.c.box("w"), d.c.box("w").row("a", false)) == AlcNodeCanvas.REFUSED, "over a socket that can't, the reason shows" + at);
            String was = d.text();
            d.lift(to);
            need(d.text().equals(was) && d.c.denied() != null && !d.c.dragging(), "let go there: nothing changes and the reason stays a while" + at);
            need(AlcGraphRules.ONLY_BRUSH.equals(d.e.said()) && d.e.refused(), "and the status line says it too: " + d.e.said() + at);
        }
        d = new Desk(base);
        d.drag(d.c.socketAt("w", "o"), d.c.socketAt("k", "o"));
        need(AlcGraphRules.BOTH_OUT.equals(d.c.denied()), "two outputs: " + d.c.denied());
        d.drag(d.c.socketAt("k", "o"), new Point(d.c.titleAt("l").x + 30, d.c.socketAt("l", "opacity").y));
        need(d.wired("k.o", "l.opacity"), "a wire dropped anywhere on a row finds its socket");

        // ---- taking a wire off
        Point space = new Point(550, 40);
        d = new Desk(base);
        d.drag(d.c.socketAt("r", "width"), space);
        need(!d.wired("k.o", "r.width") && d.c.finder() == null && d.e.undo() && d.text().equals(start) && !d.e.undo(), "a wire pulled out of a setting and let go is unplugged, in one step");
        d.drag(d.c.socketAt("r", "width"), d.c.socketAt("w", "wave"));
        need(!d.wired("k.o", "r.width") && d.wired("k.o", "w.wave") && d.e.undo() && d.text().equals(start), "or moved to another");
        d.press(d.c.socketAt("r", "width"));
        d.move(d.c.socketAt("r", "a"));
        d.lift(d.c.socketAt("r", "a"));
        need(d.text().equals(start) && d.c.denied() != null && !d.e.canUndo() || d.wired("k.o", "r.width"), "a refused move puts it back: " + d.c.denied());
        d.drag(d.c.socketAt("r", "width"), new Point(-60, 300));
        need(d.wired("k.o", "r.width") && d.text().equals(start), "let go outside the window: as it was");

        // ---- into empty space
        d.drag(d.c.socketAt("w", "o"), space);
        need(d.c.finder() != null && d.c.finder().model.size() > 5, "let go in space: the search opens");
        d.c.finder().field.setText("my svg");
        boolean none = d.c.finder().model.isEmpty();
        d.c.finder().field.setText("gro");
        need(none && d.c.finder().model.size() >= 1 && d.c.finder().model.get(0).id.equals("grow"), "with only what fits a path");
        for (java.awt.event.KeyListener l : d.c.finder().field.getKeyListeners()) {
            l.keyPressed(new KeyEvent(d.c.finder().field, KeyEvent.KEY_PRESSED, 0, 0, KeyEvent.VK_ENTER, '\n'));
        }
        need(d.c.finder() == null && d.e.graph().count("grow") == 1 && d.wired("w.o", "grow1.a") && "grow1".equals(d.c.selected()), "Enter adds it, joined");
        d.twice(new Point(60, 620));
        need(d.c.finder() != null && d.c.finder().model.size() == AlcNodes.all().size() - 1, "a double-click opens it with every node but the Brush");
        d.c.finder().field.setText("star");
        need(AlcNodeFinder.search(AlcNodes.all(), "star").contains(AlcNodes.get("stamps")) && AlcNodeFinder.search(AlcNodes.all(), "Kick").get(0).id.equals("src-kick"), "star finds Stamps; a name comes first");
        d.press(space);
        d.lift(space);
        need(d.c.finder() == null, "a click elsewhere closes it");

        // ---- sliders
        d = new Desk(base);
        d.drag(d.c.controlAt("w", "wave", 0.2), d.c.controlAt("w", "wave", 0.5));
        AlcNodes.Setting wave = AlcNodes.get("wave").setting("wave");
        need(Math.abs(d.num("w", "wave") - (wave.min + wave.max) / 2) < 3 && d.e.undo() && !d.e.canUndo(), "a slider follows the pointer, one undo step");
        d.press(d.c.controlAt("r", "width", 0.2));
        d.move(new Point(-400, 900));
        d.lift(new Point(-400, 900));
        need(d.num("r", "width") == 0.5f, "let go of outside the window it stays at its end");
        d.e.undo();
        double z = d.c.zoom();
        d.wheel(d.c.controlAt("w", "wave", 0.5), -1);
        need(d.c.zoom() > z && d.num("w", "wave") == 16, "the wheel over another node's slider zooms");
        d.c.setSelected("w");
        z = d.c.zoom();
        d.wheel(d.c.controlAt("w", "wave", 0.5), -1);
        d.wheel(d.c.controlAt("w", "wave", 0.5), -1);
        need(d.c.zoom() == z && d.num("w", "wave") > 16, "over the selected node's it turns the slider: " + d.num("w", "wave"));
        d.c.undo();
        need(d.num("w", "wave") == 16 && !d.e.canUndo(), "two turns, one undo step");
        d.twice(d.c.controlAt("r", "width", 0.5));
        boolean open = d.c.field() != null;
        d.c.field().setText("33,5");
        d.press(space);
        d.lift(space);
        need(open && d.c.field() == null && d.num("r", "width") == 33.5f, "a double-click types a number: " + d.num("r", "width"));
        JPopupMenu m = d.c.menu(d.c.controlAt("r", "width", 0.5));
        need(find(m.getComponents(), "Width: back to 10") != null, "right-click on a slider: " + words(m));
        find(m.getComponents(), "Width: back to").doClick();
        need(d.num("r", "width") == 10, "puts it back");
        d.c.picked("l", "c1", java.awt.Color.RED);
        d.c.picked("l", "c1", java.awt.Color.BLUE);
        need(d.e.graph().colour(d.e.graph().node("l"), "c1").equals(java.awt.Color.BLUE), "colours from the picker");
        d.c.undo();
        need(!d.e.graph().colour(d.e.graph().node("l"), "c1").equals(java.awt.Color.RED), "are one undo step");

        // ---- moving, panning, zooming
        d = new Desk(base);
        Point t = d.c.titleAt("w");
        z = d.c.zoom();
        AlcNodeSkin.snaps(true);
        d.drag(t, new Point(t.x + 50, t.y + 30));
        AlcGraph.Node w = d.e.graph().node("w");
        need(w.x % AlcNodeSkin.GRID == 0 && w.y % AlcNodeSkin.GRID == 0 && Math.abs(w.x - 200 - 50 / z) <= 10 && Math.abs(w.y - 200 - 30 / z) <= 10, "a node snaps to the grid: " + w.x + ", " + w.y);
        d.e.undo();
        AlcNodeSkin.snaps(false);   // the rest: to the pixel
        d.drag(t, new Point(t.x + 50, t.y + 30));
        w = d.e.graph().node("w");
        need(Math.abs(w.x - 200 - 50 / z) <= 1 && Math.abs(w.y - 200 - 30 / z) <= 1 && "w".equals(d.c.selected()) && d.e.undo() && !d.e.canUndo(), "a node follows the pointer, one undo step");
        d.press(t);
        d.move(new Point(4000, 300));
        d.lift(new Point(4000, 300));
        need(d.c.titleAt("w").x < 1200, "it can't be dragged out of sight");
        d.e.undo();
        Point a = d.c.socketAt("k", "o");
        d.mouse(MouseEvent.MOUSE_PRESSED, space, 2, 1);
        d.mouse(MouseEvent.MOUSE_DRAGGED, new Point(space.x + 40, space.y + 25), 2, 0);
        d.mouse(MouseEvent.MOUSE_RELEASED, new Point(space.x + 40, space.y + 25), 2, 1);
        need(d.c.socketAt("k", "o").equals(new Point(a.x + 40, a.y + 25)), "the middle button moves the view");
        a = d.c.socketAt("r", "a");
        d.wheel(a, 5);
        Point b = d.c.socketAt("r", "a");
        need(a.distance(b) <= 1 && d.c.zoom() < z, "the wheel zooms round the pointer");
        d.wheel(a, 100);
        boolean small = d.c.zoom() == AlcNodeCanvas.SMALLEST;
        d.wheel(a, -200);
        need(small && d.c.zoom() == 2, "from 15% to 200%");
        d.key(KeyEvent.VK_F, 0);
        need(d.c.socketAt("k", "o").x > 0 && d.c.socketAt("out", "1").x < 1100 && d.c.zoom() <= 1.1, "F shows it all again");

        // ---- given up
        d = new Desk(base);
        for (int k = 0; k < 4; k++) {
            for (int how = 0; how < 3; how++) {
                Point from = k == 0 ? d.c.titleAt("w") : k == 1 ? d.c.socketAt("r", "width") : k == 2 ? d.c.controlAt("r", "width", 0.4) : d.c.socketAt("k", "o");
                d.press(from);
                d.move(new Point(from.x + 60, from.y - 70));
                if (how == 0) {
                    d.key(KeyEvent.VK_ESCAPE, 0);
                } else if (how == 1) {
                    for (java.awt.event.FocusListener l : d.c.getFocusListeners()) {
                        l.focusLost(new FocusEvent(d.c, FocusEvent.FOCUS_LOST));
                    }
                } else {
                    for (java.awt.event.HierarchyListener l : d.c.getHierarchyListeners()) {
                        l.hierarchyChanged(new java.awt.event.HierarchyEvent(d.c, java.awt.event.HierarchyEvent.HIERARCHY_CHANGED, d.c, null, java.awt.event.HierarchyEvent.SHOWING_CHANGED));
                    }
                }
                boolean ok = !d.c.dragging() && d.text().equals(start);
                d.move(new Point(from.x + 90, from.y));
                d.lift(new Point(from.x + 90, from.y));
                need(ok && d.text().equals(start) && !d.e.canUndo() && d.c.finder() == null, new String[]{"a node", "a wire off its socket", "a slider", "a new wire"}[k]
                        + " given up by " + new String[]{"Esc", "another window", "closing the window"}[how] + " leaves the brush as it was");
            }
        }

        // ---- menus
        need(words(d.c.menu(d.c.titleAt("w"))).equals("Show preview, Settings, Connect to..., Disconnect, -, Duplicate, Copy, Delete, "), "a node's menu: " + words(d.c.menu(d.c.titleAt("w"))));
        m = d.c.menu(d.c.titleAt("out"));
        need(words(m).contains("Delete (off)") && AlcGraphRules.BRUSH_STAYS.equals(find(m.getComponents(), "Delete").getToolTipText()), "the Brush's Delete is grey and says why");
        m = d.c.menu(d.c.titleAt("pen"));
        need(words(m).contains("Delete (off)") && AlcGraphRules.PEN_STAYS.equals(find(m.getComponents(), "Delete").getToolTipText()), "and the last Pen path's");
        need(words(d.c.menu(space)).replace(" (off)", "").equals("Add node..., Paste, Select all, Tidy, Fit to window, Show all previews, Snap to grid, "), "the canvas's menu");
        Point on = d.c.wireAt(GraphEditCheck.wire(d.e, "k.o", "r.width"));
        m = d.c.menu(on);
        need(words(m).equals("Pin to properties, Disconnect, "), "a signal wire's menu: " + words(m) + d.c.hit(on));
        find(m.getComponents(), "Pin").doClick();
        need(d.e.graph().count(AlcNodes.PIN) == 1, "pinned: " + d.e.said());
        String pin = d.e.graph().pin(1).id;
        m = d.c.menu(d.c.titleAt(pin));
        need(words(m).contains("Rename..., MIDI Learn, "), "a pin's menu: " + words(m));
        find(m.getComponents(), "Rename").doClick();
        d.c.field().setText("Stem");
        d.press(space);
        d.lift(space);
        need(d.e.graph().pinName(d.e.graph().node(pin)).equals("Stem"), "renamed");
        d.pins.set(pin, 1.5f);
        need(d.c.text(d.e.graph().node(pin), AlcNodes.get(AlcNodes.PIN).setting("v")).equals("150%"), "a pin stands where the toolbar has it");
        need(words(d.c.menu(d.c.wireAt(GraphEditCheck.wire(d.e, "w.o", "r.a")))).equals("Disconnect, "), "a path can't be pinned");
        d.drag(d.c.titleAt("w"), new Point(d.c.titleAt("w").x, d.c.titleAt("w").y));
        find(d.c.menu(d.c.titleAt("w")).getComponents(), "Delete").doClick();
        need(d.wired("pen.o", "r.a") && d.e.graph().node("w") == null, "deleted from the menu, joined back up");

        // ---- layers by hand
        d = new Desk(base + "node m layer 600 400\nwire m.o -> out.2\n");
        need(d.c.box("out").rows.size() == 6 && d.c.box("out").rows.get(1).end.equals("back") && d.c.box("out").rows.get(2).end.equals("front"), "the end node numbers its layers");
        d.e.order("hand");
        AlcNodeBox out = d.c.box("out");
        Rectangle2D.Double ar = out.arrow(out.rows.get(1), true);
        double q = d.c.zoom();
        Point org = d.c.titleAt("out");
        Point down = new Point((int) (org.x + (ar.getCenterX() - 20) * q), (int) (org.y + (ar.getCenterY() - 12) * q));
        need(d.c.hit(down).equals("down out.1"), "arrows by hand: " + d.c.hit(down));
        d.press(down);
        d.lift(down);
        need(GraphEditCheck.layers(d.e).equals("1m 2l"), "move a layer");
        d.drag(d.c.socketAt("out", "2"), space);
        need(GraphEditCheck.layers(d.e).equals("1m"), "a layer pulled out of the Brush is unplugged");

        // ---- keys
        d = new Desk(base);
        KeyEvent k = d.key(KeyEvent.VK_DELETE, 0);
        need(k.isConsumed() && d.text().equals(start), "keys stop at the canvas; Delete with nothing selected does nothing");
        d.key(KeyEvent.VK_TAB, 0);
        need("k".equals(d.c.selected()), "Tab selects the first node");
        d.key(KeyEvent.VK_TAB, 0);
        d.key(KeyEvent.VK_TAB, 0);
        need("w".equals(d.c.selected()) && d.c.getAccessibleContext().getAccessibleName().equals("Wave. Path, from Pen path. Wave 16. Wave length 80"),
                "read aloud: " + d.c.getAccessibleContext().getAccessibleName());
        d.key(KeyEvent.VK_RIGHT, 0);
        d.key(KeyEvent.VK_DOWN, InputEvent.SHIFT_DOWN_MASK);
        need(d.e.graph().node("w").x == 210 && d.e.graph().node("w").y == 201, "arrows move it");
        k = d.key(KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK);
        need(k.isConsumed() && d.text().equals(start), "Ctrl+Z undoes here and goes no further");
        d.key(KeyEvent.VK_Y, InputEvent.CTRL_DOWN_MASK);
        need(d.e.graph().node("w").x == 210, "Ctrl+Y does it again");
        d.key(KeyEvent.VK_DELETE, 0);
        need(d.e.graph().node("w") == null, "Delete deletes it");
        d.key(KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK);
        d.c.setSelected(null);
        find(d.c.menu(space).getComponents(), "Add node").doClick();
        d.c.finder().field.setText("dots");
        for (java.awt.event.KeyListener l : d.c.finder().field.getKeyListeners()) {
            l.keyPressed(new KeyEvent(d.c.finder().field, KeyEvent.KEY_PRESSED, 0, 0, KeyEvent.VK_ENTER, '\n'));
        }
        d.c.setSelected("pen");
        JMenuItem to = find(d.c.menu("pen", null).getComponents(), "Connect to...");
        JMenuItem dots = find(((JMenu) to).getMenuComponents(), "Dots");
        find(((JMenu) dots).getMenuComponents(), "Points").doClick();
        need(d.e.graph().count("along") == 1 && d.e.said().contains("Points along"), "connected by the keyboard: " + d.e.said());
        need(find(((JMenu) to).getMenuComponents(), "Kick") == null, "with only what may be connected");

        // ---- every node, drawn and measured
        StringBuilder every = new StringBuilder("nodebrush = 1\n");
        int i = 0;
        for (AlcNodes.Type y : AlcNodes.all()) {
            every.append("node n").append(i).append(' ').append(y.id).append(' ').append(i % 10 * 320).append(' ').append(i / 10 * 340).append('\n');
            i++;
        }
        every.append("node zz somethingnew 0 -200\nwire n0.o -> zz.a\nwire n1.o -> n0.o\n");
        d = new Desk(every.toString());
        String over = "";
        for (double s : new double[]{1, 1.25, 2, 0.5}) {
            FontRenderContext f = new FontRenderContext(AffineTransform.getScaleInstance(s, s), true, true);
            for (AlcGraph.Node n : d.e.graph().nodes) {
                AlcNodeBox x = new AlcNodeBox(d.e.graph(), n);
                List<Rectangle2D> ws = x.words(f);
                for (int r = 0; r < ws.size(); r++) {
                    Rectangle2D c = x.control(x.rows.get(r), false), r1 = ws.get(r);
                    if (r1.getMinX() < 0 || r1.getMaxX() > x.w - 4 || c != null && r1.getMaxX() > c.getMinX() - 2 + 1e-6 || x.rows.get(r).y + x.rows.get(r).h > x.h) {
                        over += n.type + "/" + x.rows.get(r).label + " ";
                    }
                }
            }
        }
        need(over.length() == 0, "words fit in every node " + over);
        picture(d.c);
        need(d.c.box("zz") != null && d.c.hit(d.c.titleAt("zz")).equals("title zz"), "a newer Kinseam's node is drawn");

        // ---- the brushes that come with it, with a stroke at work
        for (Map.Entry<String, String> en : AlcGraphBrushes.BUILT_IN.entrySet()) {
            d = new Desk(en.getValue());
            boolean fine = d.e.graph().kept.isEmpty();
            for (AlcGraph.Wire x : d.e.graph().wires) {
                fine &= x.broken == null;
            }
            AlcGraphParts.Ink ink = GraphRunCheck.ink(200, 7);
            AlcGraphRun run = new AlcGraphRun(d.e.graph(), ink, d.pins);
            run.advance(16, music(), 1000, 100);
            run.layout(1000);
            d.c.live(run);
            BufferedImage im = picture(d.c);
            String o = "";
            List<AlcGraph.Node> l = d.e.graph().nodes;
            for (int p1 = 0; p1 < l.size(); p1++) {
                for (int p2 = 0; p2 < p1; p2++) {
                    AlcNodeBox b1 = d.c.box(l.get(p1).id), b2 = d.c.box(l.get(p2).id);
                    if (b1 != b2 && new Rectangle2D.Double(b1.n.x, b1.y, b1.w, b1.h).intersects(b2.n.x - 8, b2.y - 8, b2.w + 16, b2.h + 16)) {
                        o += b1.n.id + "/" + b2.n.id + " ";
                    }
                }
            }
            need(fine && o.length() == 0, en.getKey() + " is whole, and no nodes overlap " + o);
            if (System.getProperty("pictures") != null) {
                javax.imageio.ImageIO.write(im, "png", new java.io.File(System.getProperty("pictures"), en.getKey().replace(' ', '-') + ".png"));
            }
        }
    }
}
