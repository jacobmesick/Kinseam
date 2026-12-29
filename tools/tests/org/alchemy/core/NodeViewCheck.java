package org.alchemy.core;

import java.awt.Component;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.util.Locale;
import java.util.ResourceBundle;
import javax.swing.SwingUtilities;

/** The Brush Lab for node brushes: which side shows, new brushes, saving, the browser, the test stroke, Properties and the timer */
public class NodeViewCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static AlcBrushLabWindow w;
    static final GraphRunCheck.Fake MUSIC = new GraphRunCheck.Fake();

    interface Job {

        void run() throws Exception;
    }

    static void ui(final Job j) throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                try {
                    j.run();
                } catch (Throwable t) {
                    t.printStackTrace();
                    need(false, "no error: " + t);
                }
            }
        });
    }

    static void mouse(Component c, int id, Point p, int button) {
        int held = id == MouseEvent.MOUSE_RELEASED ? 0 : InputEvent.getMaskForButton(button);
        c.dispatchEvent(new MouseEvent(c, id, System.currentTimeMillis(), held, p.x, p.y, 1, false, id == MouseEvent.MOUSE_DRAGGED ? 0 : button));
    }

    static void drag(Component c, Point a, Point b) {
        mouse(c, MouseEvent.MOUSE_PRESSED, a, 1);
        mouse(c, MouseEvent.MOUSE_DRAGGED, new Point((a.x + b.x) / 2, (a.y + b.y) / 2), 1);
        mouse(c, MouseEvent.MOUSE_DRAGGED, b, 1);
        mouse(c, MouseEvent.MOUSE_RELEASED, b, 1);
    }

    static void key(Component c, int code) {
        KeyEvent k = new KeyEvent(c, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0, code, KeyEvent.CHAR_UNDEFINED);
        for (java.awt.event.KeyListener l : c.getKeyListeners()) {
            if (!k.isConsumed()) {
                l.keyPressed(k);
            }
        }
    }

    static int line(AlcNodeBrowser b, String name) {
        for (int i = 0; i < b.model.size(); i++) {
            AlcNodeBrowser.Line l = b.model.get(i);
            if (name.equals(l.name() != null ? l.name() : l.sub != null ? l.sub : l.group)) {
                return i;
            }
        }
        return -1;
    }

    static Point at(AlcNodeBrowser b, String name) {
        int i = line(b, name);
        b.list.ensureIndexIsVisible(i);
        Rectangle r = b.list.getCellBounds(i, i);
        return new Point(r.x + 40, r.y + r.height / 2);
    }

    static String text(AlcNodeStroke s) {
        return GraphRunCheck.print(s.shown());
    }

    static boolean colours(BufferedImage i) {
        java.util.Set<Integer> seen = new java.util.HashSet<Integer>();
        for (int y = 0; y < i.getHeight(); y += 2) {
            for (int x = 0; x < i.getWidth(); x += 2) {
                seen.add(i.getRGB(x, y));
            }
        }
        return seen.size() > 1;
    }

    static void picture(Component c, String name) throws Exception {
        String to = System.getProperty("pictures");
        if (to != null) {
            BufferedImage i = new BufferedImage(c.getWidth(), c.getHeight(), BufferedImage.TYPE_INT_RGB);
            c.paint(i.getGraphics());
            javax.imageio.ImageIO.write(i, "png", new File(to, name + ".png"));
        }
    }

    public static void main(String[] args) throws Exception {
        final File dir = Files.createTempDirectory("nodeview").toFile();
        Alchemy.bundle = ResourceBundle.getBundle("org/alchemy/core/AlcResourceBundle", Locale.ENGLISH);
        System.setProperty("kinseam.brushesDir", dir.getPath());
        AlcNodeBrowser.PREFS.clear();
        if (AlcTheme.CELADON) {
            ui(new Job() {

                public void run() {
                    AlcTheme.installLookAndFeel();
                }
            });
        }
        try {
            ui(new Job() {

                public void run() throws Exception {
                    kinds(dir);
                }
            });
            ui(new Job() {

                public void run() throws Exception {
                    shown();
                }
            });
            // the timer only while it shows
            Thread.sleep(400);
            final int[] runs = new int[1];
            ui(new Job() {

                public void run() {
                    need(w.nodes().timer.isRunning() && w.nodes().canvas.run() != null, "while it shows, the timer runs and the canvas sees the test stroke");
                    w.setVisible(false);
                    need(!w.nodes().timer.isRunning(), "closed: the timer stops");
                    w.setVisible(true);
                    need(w.nodes().timer.isRunning(), "opened again: it runs");
                    AlcNodeView v = w.nodes();
                    w.load("Ribbon");
                    need(!v.timer.isRunning(), "on a slider brush the timer stops");
                    w.load("My Nodes");
                    need(v.timer.isRunning(), "and starts again on a node brush");
                    w.dispose();
                    need(!v.timer.isRunning(), "disposed: stopped");
                }
            });
        } finally {
            AlcNodeBrowser.PREFS.clear();
            AlcNodeBrowser.PREFS.flush();
        }
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }

    /** not on the screen: which side, making, saving, replacing */
    static void kinds(File dir) throws Exception {
        w = AlcBrushLabWindow.forTest();
        w.load("Ribbon");
        need(w.nodes() == null && w.selectedItem() != null, "a slider brush shows its sliders");
        w.create("My Nodes", true);
        need(w.nodes() != null && w.working().graph != null && "My Nodes".equals(AlcRecipes.current()), "New, Nodes: the node side, and it is the brush in use");
        need(new File(dir, "My Nodes.nodebrush").isFile(), "saved as a node brush");
        AlcGraph g = w.working().graph;
        need(g.nodes.size() == 4 && g.wires.size() == 3 && g.has("pen") && g.has("ribbon") && g.has("layer"), "it begins as Pen path, Ribbon, Layer and Brush, connected");
        need(!GraphRunCheck.frame(new AlcGraphRun(g, GraphRunCheck.ink(60, 1), new AlcGraphPins()), MUSIC, 100).isEmpty(), "and draws");
        need(!w.getTitle().endsWith("*"), "nothing unsaved yet");
        w.create("My Sliders", false);
        need(w.nodes() == null && w.working().graph == null && new File(dir, "My Sliders.brush").isFile(), "New, Sliders: a slider brush");

        // an edit is what the next stroke draws, and is saved by Save
        w.load("My Nodes");
        AlcNodeCanvas c = w.nodes().canvas;
        c.edit().set("ribbon1", "width", "31");
        need(w.getTitle().endsWith("*"), "an edit shows the star");
        AlcRecipe next = AlcRecipes.forDrawing();
        need(next.graph.num(next.graph.node("ribbon1"), "width") == 31, "the next stroke draws with it before Save");
        need(AlcRecipes.get("My Nodes").graph.num(AlcRecipes.get("My Nodes").graph.node("ribbon1"), "width") != 31, "the file waits for Save");
        w.save();
        need(!w.getTitle().endsWith("*") && AlcRecipes.get("My Nodes").graph.num(AlcRecipes.get("My Nodes").graph.node("ribbon1"), "width") == 31, "Save keeps it");
        c.undo();
        need(w.getTitle().endsWith("*") && w.working().graph.num(w.working().graph.node("ribbon1"), "width") != 31, "Undo still works after Save");
        c.redo();

        // a pin moved on the toolbar is saved where it stands
        AlcGraph.Node p = c.edit().addFrom("pin", "ribbon1", "width", false, 40, 200);
        need(p != null, "a pin on Width");
        AlcGraphPins.of("My Nodes").set(p.id, 1.4f);
        w.save();
        AlcGraph back = AlcRecipes.get("My Nodes").graph;
        need(back.num(back.node(p.id), "v") == 1.4f, "Save keeps a pin where the toolbar has it");

        AlcRecipe r = new AlcRecipe();
        r.name = "My Nodes";
        need("There is a node brush called My Nodes. Replace it?".equals(AlcBrushLabWindow.replaceQuestion(r)), "sliders over nodes asks: " + AlcBrushLabWindow.replaceQuestion(r));
        r = AlcRecipe.ofGraph("My Sliders", AlcGraph.read(AlcGraphBrushes.START));
        need("There is a slider brush called My Sliders. Replace it?".equals(AlcBrushLabWindow.replaceQuestion(r)), "and nodes over sliders");
        need("Nodes".equals(AlcBrushList.look(r)) && !"Nodes".equals(AlcBrushList.look(AlcRecipes.get("My Sliders"))), "the brush list marks node brushes");
        BufferedImage icon = new BufferedImage(40, 40, BufferedImage.TYPE_INT_RGB);
        AlcBrushList.icon(icon.createGraphics(), "Nodes", 20, 20, java.awt.Color.WHITE);
        need(colours(icon), "with an icon of its own");
        w.load("Ribbon");
        need(w.nodes() == null, "back to sliders");
        w.dispose();
    }

    static void shown() throws Exception {
        w = AlcBrushLabWindow.forTest();
        w.load("My Nodes");
        w.setVisible(true);
        w.validate();
        AlcNodeView v = w.nodes();
        v.stroke.hear(MUSIC);
        for (int i = 0; i < 40 && w.getWidth() < 1000; i++) {
            Thread.sleep(50);   // (the screen may still be telling us the size it opened at)
        }
        need(w.getWidth() >= 1000 && w.getHeight() >= 600, "a small window grows for the nodes: " + w.getSize());
        need(!v.browser.isShowing() && v.canvas.getX() < 20 && v.canvas.getWidth() > w.getWidth() * 0.6 && v.stroke.getWidth() > 250, "no list in the way: canvas "
                + v.canvas.getWidth() + ", test stroke " + v.stroke.getWidth() + " wide");
        need(v.add.isShowing() && v.add.getX() < 10 && AlcTheme.accent().equals(v.add.getBackground()), "Add node is gold, and first in the bar");

        need(SwingUtilities.convertPoint(v.add, 0, v.add.getHeight(), w).y + 40 > SwingUtilities.convertPoint(v, 0, 0, w).y, "and the canvas begins right under the bar");

        // the list that drops down from Add node
        AlcNodeBrowser b = v.browser;
        v.add.doClick();
        need(v.add.isOpen() && b.isShowing() && b.getHeight() > 300, "a click drops the list down: " + b.getSize());
        v.add.doClick();
        need(!v.add.isOpen() && !b.isShowing(), "another puts it away");
        v.add.open();
        mouse(v.canvas, MouseEvent.MOUSE_PRESSED, new Point(v.canvas.getWidth() - 30, v.canvas.getHeight() / 2), 1);
        mouse(v.canvas, MouseEvent.MOUSE_RELEASED, new Point(v.canvas.getWidth() - 30, v.canvas.getHeight() / 2), 1);
        need(!v.add.isOpen(), "so does a press elsewhere");
        v.add.open();
        key(b.seek, KeyEvent.VK_ESCAPE);
        need(!v.add.isOpen(), "and Esc");
        v.add.open();
        String groups = "";
        for (int i = 0; i < b.model.size(); i++) {
            if (b.model.get(i).sub == null) {
                groups += b.model.get(i).group + " ";
            }
        }
        need(groups.startsWith("Signals ") && groups.indexOf("Paths") < groups.indexOf("Points") && groups.indexOf("Points") < groups.indexOf("Marks")
                && groups.indexOf("Marks") < groups.indexOf("Colours") && groups.indexOf("Colours") < groups.indexOf("Layer"), "groups in order: " + groups);
        int all = 0;
        for (int i = 0; i < b.model.size(); i++) {
            all += b.model.get(i).type == null ? 0 : 1;
        }
        need(all == AlcNodes.all().size() - 1, "every node is listed once, but the Brush: " + all);
        b.seek.setText("star");
        need(line(b, "Stamps") > line(b, "Marks") && line(b, "Marks") >= 0 && line(b, "Wave") < 0, "searching star finds Stamps, under Marks");
        b.seek.setText("zzz");
        need(b.model.size() == 1, "nothing found says so");
        key(b.seek, KeyEvent.VK_ENTER);
        key(b.seek, KeyEvent.VK_ESCAPE);
        need(b.seek.getText().length() == 0 && line(b, "Pen path") > 0, "Esc clears the search");
        int before = b.model.size();
        Point head = at(b, "Signals");
        mouse(b.list, MouseEvent.MOUSE_PRESSED, head, 1);
        mouse(b.list, MouseEvent.MOUSE_RELEASED, head, 1);
        need(b.model.size() < before && line(b, "Kick") < 0 && line(b, "Signals") == 0, "a click rolls a group up");
        AlcNodeBrowser other = new AlcNodeBrowser(null);
        need(line(other, "Kick") < 0, "remembered for next time");
        b.seek.setText("kick");
        need(line(b, "Kick") > 0, "a search looks inside rolled up groups");
        b.seek.setText("");
        b.list.setSelectedIndex(0);
        key(b.list, KeyEvent.VK_RIGHT);
        need(line(b, "Kick") > 0, "the right arrow opens it");

        // drag onto a wire, onto empty canvas, outside; click and Enter
        AlcNodeCanvas c = v.canvas;
        AlcGraph g = w.working().graph;
        int n = g.nodes.size();
        Point wire = null;
        for (int i = 0; i < g.wires.size(); i++) {
            if ("pen".equals(g.wires.get(i).from)) {
                wire = c.wireAt(i);
            }
        }
        drag(b.list, at(b, "Taper"), SwingUtilities.convertPoint(c, wire, b.list));
        AlcGraph.Wire in = g.into("ribbon1", "a");
        need(!v.add.isOpen(), "the list is gone when a node was dragged out");
        v.add.open();
        need(g.nodes.size() == n + 1 && "taper".equals(g.node(in.from).type) && "pen".equals(g.into(in.from, "a").from), "Taper dropped on a wire is wired in");
        drag(b.list, at(b, "Kick"), SwingUtilities.convertPoint(c, new Point(60, c.getHeight() - 60), b.list));
        need(g.nodes.size() == n + 2 && g.has("src-kick"), "Kick dropped on empty canvas is there");
        AlcGraph.Node kick = g.nodes.get(n + 1);
        need(kick.x % AlcNodeSkin.GRID == 0 && kick.y % AlcNodeSkin.GRID == 0, "on the grid: " + kick.x + ", " + kick.y);
        v.add.open();
        drag(b.list, at(b, "Snare"), SwingUtilities.convertPoint(c, new Point(c.getWidth() + 60, 50), b.list));
        need(g.nodes.size() == n + 2, "let go outside the canvas: nothing added");
        v.add.open();
        Point click = at(b, "Stamps");
        mouse(b.list, MouseEvent.MOUSE_PRESSED, click, 1);
        mouse(b.list, MouseEvent.MOUSE_RELEASED, click, 1);
        need(g.nodes.size() == n + 3 && g.has("stamps"), "a click adds a node");
        need(!v.add.isOpen(), "and puts the list away");
        v.add.open();
        b.seek.setText("scatter");
        key(b.seek, KeyEvent.VK_ENTER);
        need(g.nodes.size() == n + 4 && g.has("scatter"), "Enter adds the best match");
        b.seek.setText("");
        need(v.undo.isEnabled() && !v.redo.isEnabled(), "Undo is ready, Redo greyed out");
        v.undo.doClick();
        need(g.nodes.size() == n + 3 && v.redo.isEnabled() && v.status.getText().startsWith("Undone"), "Undo button: " + v.status.getText());

        // the status line
        c.edit().connect("layer1", "o", "ribbon1", "width");
        c.onSay.run();
        need(v.status.getText().equals(c.edit().said()) && AlcTheme.bad().equals(v.status.getForeground()), "a refusal is in the status line, in red: " + v.status.getText());

        // Properties
        need(v.rows().size() == 1 && v.rows().get(0).slider.getValue() == 140 && "140%".equals(v.rows().get(0).box.getText()), "the pin has a slider, at 140%");
        AlcNodeView.PinRow row = v.rows().get(0);
        AlcGraphPins pins = AlcGraphPins.of("My Nodes");
        v.tick();
        String was = text(v.stroke);
        need(was.length() > 0, "the test stroke draws");
        row.slider.setValueIsAdjusting(true);
        row.slider.setValue(60);
        row.slider.setValue(50);
        row.slider.setValueIsAdjusting(false);
        need(pins.value(row.id, 1) == 0.5f, "its slider moves the pin: " + pins.value(row.id, 1));
        v.tick();
        need(!text(v.stroke).equals(was), "and the test stroke changes");
        c.undo();
        need(row.slider.getValue() == 140 && pins.value(row.id, 1) == 1.4f, "a drag is one step to undo: " + row.slider.getValue());
        pins.set(row.id, 0.8f);
        v.tick();
        need(row.slider.getValue() == 80 && "80%".equals(row.box.getText()), "moved on the toolbar, the slider follows");
        row.box.setText("125");
        row.box.postActionEvent();
        need(pins.value(row.id, 1) == 1.25f && "125%".equals(row.box.getText()), "a typed number sets it");
        row.box.setText("lots");
        row.box.postActionEvent();
        need(pins.value(row.id, 1) == 1.25f && "125%".equals(row.box.getText()), "words don't");
        row.slider.dispatchEvent(new MouseEvent(row.slider, MouseEvent.MOUSE_PRESSED, 0, InputEvent.BUTTON3_DOWN_MASK, 20, 5, 1, true, 3));
        need(row.id.equals(c.selected()), "right-click has the pin's menu");
        javax.swing.MenuSelectionManager.defaultManager().clearSelectedPath();
        AlcGraph.Node cp = c.edit().addFrom("cpin", "layer1", "c", false, 300, 300);
        need(cp != null && v.rows().size() == 2 && v.row(cp.id).swatch != null, "a colour pin adds a swatch");
        c.picked(cp.id, "c", java.awt.Color.RED);
        need(pins.colour(cp.id, null).equals(java.awt.Color.RED), "a picked colour");
        c.edit().delete(cp.id);
        need(v.rows().size() == 1, "deleted, its row goes");

        // the test stroke
        need(!v.stroke.isOwn() && !v.sample.isEnabled(), "it starts with the sample stroke");
        v.tick();
        was = text(v.stroke);
        drag(v.stroke, new Point(40, 40), new Point(200, 120));
        v.tick();
        need(v.stroke.isOwn() && v.sample.isEnabled() && !text(v.stroke).equals(was), "drawing on it replaces the stroke");
        mouse(v.stroke, MouseEvent.MOUSE_PRESSED, new Point(60, 60), 1);
        mouse(v.stroke, MouseEvent.MOUSE_RELEASED, new Point(60, 60), 1);
        v.tick();
        need(v.stroke.ink().n == 1 && !text(v.stroke).contains("NaN"), "a tap is no trouble");
        v.sample.doClick();
        v.tick();
        need(!v.stroke.isOwn() && text(v.stroke).equals(was), "Sample stroke puts it back");
        c.edit().addFrom("src-kick", "ribbon1", "width", false, 0, 0);
        v.tick();
        String quiet = text(v.stroke);
        MUSIC.set("Kick", 1);
        v.tick();
        need(!text(v.stroke).equals(quiet), "a kick moves it");
        c.fit();
        AlcRecipe vine = AlcRecipe.parse(AlcGraphBrushes.BUILT_IN.get("Night Vine"));
        AlcRecipes.save(vine);
        w.save();
        w.load("Night Vine");
        MUSIC.set("Kick", 0.5f).set("Bass", 0.5f);
        w.validate();
        for (int i = 0; i < 20; i++) {
            v.tick();
        }
        picture(w.getContentPane(), "Lab-nodes");
        Point first = c.titleAt("pen"), last = c.titleAt("out");
        need(first.x > 0 && first.x < c.getWidth() / 7 && last.x > c.getWidth() * 3 / 4 && last.x < c.getWidth(), "a brush opens fitted to the canvas");
        w.load("My Nodes");
        c.setSelected(null);
        v.add.open();
        w.load("Ribbon");
        need(!v.add.isOpen() && !v.add.isShowing(), "a slider brush has no Add node");
        w.load("My Nodes");
        w.validate();
        need(v.add.isShowing(), "a node brush has it again");
        // the window closes while a pin is being dragged
        row = v.rows().get(0);
        row.slider.setValueIsAdjusting(true);
        row.slider.setValue(33);
        w.setVisible(false);
        need(c.edit().undo(), "closed in the middle of a drag: the drag ends");
        w.setVisible(true);
        w.save();
    }
}
