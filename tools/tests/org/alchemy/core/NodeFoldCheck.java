package org.alchemy.core;

import java.awt.Point;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;

/** Kinseam check: groups on the node canvas and in the browser: mouse, keys, menus, pictures. An argument: a file for a picture */
public class NodeFoldCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            fails++;
        }
    }

    static final int CTRL = InputEvent.CTRL_DOWN_MASK, SHIFT = InputEvent.SHIFT_DOWN_MASK;
    static final String START = "nodebrush = 1\nnode k src-kick 0 260\nnode pen pen 0 0\nnode w wave 230 0\nnode r ribbon 460 0\nnode l layer 690 0\nnode out brush 920 0\nnode j smooth 230 420\n"
            + "wire pen.o -> w.a\nwire w.o -> r.a\nwire k.o -> r.width\nwire r.o -> l.a\nwire l.o -> out.1\n";

    static NodeCanvasCheck.Desk grouped() {
        NodeCanvasCheck.Desk d = new NodeCanvasCheck.Desk(START);
        d.c.choose(Arrays.asList("w", "r"));
        d.key(KeyEvent.VK_G, CTRL);
        d.c.field().setText("Kick line");
        d.mouse(java.awt.event.MouseEvent.MOUSE_PRESSED, d.c.titleAt(q(d).id), 1, 1);
        d.mouse(java.awt.event.MouseEvent.MOUSE_RELEASED, d.c.titleAt(q(d).id), 1, 1);
        return d;
    }

    static AlcGraph.Group q(NodeCanvasCheck.Desk d) {
        return d.e.graph().groups.isEmpty() ? null : d.e.graph().groups.get(0);
    }

    static List<String> chosen(NodeCanvasCheck.Desk d) {
        return new ArrayList<String>(d.c.chosen());
    }

    static void folded() {
        NodeCanvasCheck.Desk d = grouped();
        String id = q(d).id;
        need(q(d).name.equals("Kick line"), "Ctrl+G groups, and asks for a name: " + q(d).name);
        AlcNodeBox b = d.c.box("w");
        need(b == d.c.box("r") && b.group == q(d) && b.title.equals("Kick line") && b.tag.equals("2 nodes"), "both nodes are in one box");
        need(b.n.x == 230 && b.n.y == 0, "which stands where they do");
        need(d.c.hit(d.c.titleAt(id)).equals("title " + id), "it has a title: " + d.c.hit(d.c.titleAt(id)));
        need(d.c.hit(d.c.socketAt("w", "a")).equals("in w.a") && d.c.hit(d.c.socketAt("r", "o")).equals("out r.o"), "its sockets are its nodes' own");
        need(d.c.socketAt("w", "wave") == null && d.c.socketAt("w", "o") == null, "what isn't on the front can't be reached");
        need(chosen(d).equals(Arrays.asList("w", "r")) && d.c.chosenGroup() == q(d), "clicking it selects all of it");
        // its settings work
        float was = d.num("r", "width");
        d.drag(d.c.controlAt("r", "width", 0.2), d.c.controlAt("r", "width", 0.9));
        need(d.num("r", "width") != was, "a slider on the front turns its node's setting: " + d.num("r", "width"));
        was = d.num("r", "width");
        d.wheel(d.c.controlAt("r", "width", 0.5), -1);
        need(d.num("r", "width") != was, "and so does the wheel");
        d.c.undo();
        d.c.undo();
        // unplug and plug back
        d.drag(d.c.socketAt("w", "a"), new Point(d.c.socketAt("w", "a").x - 30, d.c.socketAt("w", "a").y + 90));
        need(!d.wired("pen.o", "w.a") && d.c.socketAt("w", "a") != null, "a wire pulled off leaves its socket");
        d.drag(d.c.socketAt("pen", "o"), d.c.socketAt("w", "a"));
        need(d.wired("pen.o", "w.a"), "and goes back into it");
        // moving
        float wx = d.e.graph().node("w").x, rx = d.e.graph().node("r").x, ky = d.e.graph().node("k").y;
        int steps = 0;
        String before = d.text();
        Point t = d.c.titleAt(id);
        d.drag(t, new Point(t.x + 60, t.y + 40));
        need(d.e.graph().node("w").x > wx && d.e.graph().node("r").x - rx == d.e.graph().node("w").x - wx && d.e.graph().node("k").y == ky, "dragging it moves all its nodes, and only them");
        d.c.undo();
        need(d.text().equals(before), "one undo step");
        d.key(KeyEvent.VK_RIGHT, 0);
        need(d.e.graph().node("w").x == wx + 10 && d.e.graph().node("r").x == rx + 10, "so do the arrow keys");
        d.c.undo();
        // selecting
        d.mods = CTRL;
        d.press(d.c.titleAt("l"));
        d.lift(d.c.titleAt("l"));
        need(d.c.chosen().size() == 3, "Ctrl adds another node");
        d.press(d.c.titleAt(id));
        d.lift(d.c.titleAt(id));
        d.mods = 0;
        need(chosen(d).equals(Arrays.asList("l")), "and takes the group off whole: " + chosen(d));
        d.c.choose(Arrays.asList("r"));
        need(chosen(d).size() == 2, "half a folded group can't be selected");
        // the menu
        JPopupMenu m = d.c.menu(d.c.titleAt(id));
        String w = NodeCanvasCheck.words(m);
        need(w.contains("Open, Rename..., Show on the front, Save group, Show preview") && w.contains("Take apart") && w.contains("Delete"), "its menu: " + w);
        NodeCanvasCheck.find(m.getComponents(), "Show on the front");
        NodeCanvasCheck.find(((javax.swing.JMenu) NodeCanvasCheck.find(((javax.swing.JMenu) NodeCanvasCheck.find(m.getComponents(), "Show on the front")).getMenuComponents(), "Wave")).getMenuComponents(), "Wave").doClick();
        need(d.c.controlAt("w", "wave", 0.5) != null, "a setting put on the front shows: " + q(d).front);
        w = NodeCanvasCheck.words(d.c.menu(d.c.controlAt("w", "wave", 0.5)));
        need(w.startsWith("Wave: back to") && w.contains("Wave: take off the front"), "right-click on it: " + w);
        NodeCanvasCheck.find(d.c.menu(d.c.controlAt("w", "wave", 0.5)).getComponents(), "Wave: take off").doClick();
        need(d.c.controlAt("w", "wave", 0.5) == null, "off the front again");
        // the preview of a group is its last node's
        d.c.choose(q(d).in);
        d.key(KeyEvent.VK_P, 0);
        need(d.e.graph().node("r").preview && !d.e.graph().node("w").preview && d.c.previewed().equals(Arrays.asList("r")) && d.c.previewAt("r") != null, "P shows one picture above it");
        d.key(KeyEvent.VK_P, 0);
        need(d.c.previewed().isEmpty(), "and hides it");
        need(d.c.getAccessibleContext().getAccessibleName().startsWith("Group Kick line, 2 nodes"), "read aloud: " + d.c.getAccessibleContext().getAccessibleName());
        // Tab stops once
        d.c.setSelected(null);
        int stops = 0;
        for (int i = 0; i < 12; i++) {
            d.key(KeyEvent.VK_TAB, 0);
            if (d.c.selected() == null) {
                break;
            }
            stops++;
        }
        need(stops == 6, "Tab stops at a group once: " + stops);
        d.c.choose(q(d).in);
        d.key(KeyEvent.VK_D, CTRL);
        need(d.e.graph().groups.size() == 2 && d.c.chosenGroup() != null && d.c.chosenGroup() != q(d), "Ctrl+D makes another group");
        d.key(KeyEvent.VK_DELETE, 0);
        need(d.e.graph().groups.size() == 1 && d.e.graph().nodes.size() == 7, "Delete takes it away whole");
        d.c.choose(q(d).in);
        d.key(KeyEvent.VK_G, CTRL | SHIFT);
        need(q(d) == null && d.e.graph().nodes.size() == 7 && d.c.box("w").group == null, "Ctrl+Shift+G takes it apart");
        d.c.setSelected(null);
        d.key(KeyEvent.VK_G, CTRL);
        need(d.e.refused() && d.c.field() == null, "Ctrl+G with nothing selected says so: " + d.e.said());
        d.key(KeyEvent.VK_G, CTRL | SHIFT);
        need(d.e.refused(), "so does Ctrl+Shift+G: " + d.e.said());
    }

    static void open() {
        NodeCanvasCheck.Desk d = grouped();
        String id = q(d).id;
        d.twice(d.c.titleAt(id));
        need(q(d).open && d.c.box("w").tier == 1 && d.c.box("w") != d.c.box("r"), "a double-click opens it");
        Rectangle2D f = d.c.frame();
        need(f != null && f.contains(230, 0, 184, 60) && f.contains(460, 0, 184, 60), "its nodes lie on a tray");
        need(d.c.hit(d.c.frameAt()).equals("frame " + id), "the tray has a title: " + d.c.hit(d.c.frameAt()));
        need(d.c.hit(d.c.titleAt("w")).equals("title w") && d.c.hit(d.c.controlAt("w", "wave", 0.5)).equals("slider w.wave"), "and its nodes work as they do outside");
        // what is under the tray can't be hit
        AlcGraph.Node l = d.e.graph().node("l");
        d.e.move("l", 420, 10);
        Point p = d.c.screen(440, 14);
        need(d.c.hit(p).equals(""), "a node under the tray is out of reach: " + d.c.hit(p));
        d.c.undo();
        // the frame moves them
        float wx = d.e.graph().node("w").x, rx = d.e.graph().node("r").x, kx = d.e.graph().node("k").x;
        Point t = d.c.frameAt();
        d.drag(t, new Point(t.x + 50, t.y + 30));
        need(d.e.graph().node("w").x > wx && d.e.graph().node("w").x - wx == d.e.graph().node("r").x - rx && d.e.graph().node("k").x == kx, "dragging its title moves the group");
        d.c.undo();
        // new nodes go in
        AlcGraph.Node n = d.c.dropped("taper", d.c.wireAt(1));
        need(n != null && q(d).in.contains(n.id), "a node dropped on a wire inside is in it");
        d.c.undo();
        n = d.c.dropped("dots", d.c.screen(f.getCenterX(), f.getMaxY() - 40));
        need(n != null && q(d).in.contains(n.id) && d.e.said().contains("It is in Kick line"), "so is one dropped on the tray: " + d.e.said());
        d.c.undo();
        need(d.e.graph().nodes.size() == 7 && q(d).in.size() == 2, "one undo step");
        n = d.c.dropped("dots", new Point(40, 660));
        need(n != null && !q(d).in.contains(n.id), "one dropped beside it isn't");
        d.c.undo();
        String w = NodeCanvasCheck.words(d.c.menu(d.c.controlAt("w", "wave", 0.5)));
        need(w.contains("Wave on the front of Kick line") && w.contains("Take out of Kick line"), "a node's menu in a group: " + w);
        NodeCanvasCheck.find(d.c.menu(d.c.controlAt("w", "wave", 0.5)).getComponents(), "Wave on the front").doClick();
        need(q(d).front.contains("w.wave"), "ticked from there too");
        w = NodeCanvasCheck.words(d.c.menu(d.c.titleAt("l")));
        need(w.contains("Put in group"), "and one outside: " + w);
        w = NodeCanvasCheck.words(d.c.menu(d.c.frameAt()));
        need(w.startsWith("Fold, Rename..."), "the tray's menu: " + w);
        // one dragged onto the tray goes in; what can't go in folds it
        String text = d.text();
        f = d.c.frame();
        d.drag(d.c.titleAt("j"), d.c.screen(f.getCenterX(), f.getMaxY() - 12));
        need(q(d).in.contains("j") && d.c.box("j").tier == 1 && d.e.said().contains("Kick line"), "a node dragged onto the tray joins the group: " + d.e.said());
        need(d.c.edit().undo() && d.text().equals(text), "one undo step");
        d.drag(d.c.titleAt("pen"), d.c.screen(f.getCenterX(), f.getMaxY() - 12));
        need(d.c.open() == null && !q(d).in.contains("pen") && d.e.said().contains("folded"), "the Pen path can't: the group folds, so it isn't lost under the tray: " + d.e.said());
        need(d.c.edit().undo() && d.text().equals(text), "one undo step");
        d.c.choose(Arrays.asList("j", "k"));
        d.drag(d.c.titleAt("k"), d.c.screen(f.getX() + 60, f.getMaxY() - 12));
        need(q(d).in.contains("j") == q(d).in.contains("k") && q(d).in.contains("k"), "several go in together: " + q(d).in);
        d.c.undo();
        // a box drawn on the tray picks only what is on it
        d.c.setSelected(null);
        f = d.c.frame();
        d.drag(d.c.screen(f.getX() + 4, f.getMaxY() - 5), d.c.screen(f.getMaxX() + 300, f.getY() + 40));
        need(d.c.chosen().size() == 2 && d.c.chosen().contains("w") && d.c.chosen().contains("r"), "a box from the tray picks only its nodes: " + d.c.chosen());
        d.key(KeyEvent.VK_D, CTRL);
        need(d.e.graph().groups.size() == 2 && d.c.open() == null, "the whole group duplicated lies beside it, folded: " + d.e.said());
        d.c.undo();
        need(d.e.graph().groups.size() == 1 && d.c.open() != null, "one undo step");
        d.key(KeyEvent.VK_ESCAPE, 0);
        need(d.c.open() != null && d.c.chosen().isEmpty(), "Esc lets go first");
        d.key(KeyEvent.VK_ESCAPE, 0);
        need(d.c.open() == null, "then folds it");
        d.key(KeyEvent.VK_ENTER, 0);
        need(d.c.open() != null, "Enter opens it");
        d.twice(d.c.frameAt());
        need(d.c.open() == null, "and a double-click on its title folds it");
        d.c.fit();
        NodeCanvasCheck.picture(d.c);
        need(true, "it draws, folded and open");
    }

    static AlcNodeBrowser.Line line(AlcNodeBrowser b, String name) {
        for (int i = 0; i < b.model.size(); i++) {
            if (name.equals(b.model.get(i).name()) || name.equals(b.model.get(i).sub) || b.model.get(i).sub == null && name.equals(b.model.get(i).group)) {
                b.list.setSelectedIndex(i);
                return b.model.get(i);
            }
        }
        return null;
    }

    static void mine() throws Exception {
        System.setProperty("kinseam.brushesDir", java.nio.file.Files.createTempDirectory("brushes").toFile().getPath());
        AlcNodeBrowser.PREFS.remove("shut.My groups");
        AlcNodeView v = new AlcNodeView();
        v.setSize(1300, 760);
        v.doLayout();
        AlcGraph g = AlcGraph.read(START);
        v.open("A", g, new Runnable() {

            public void run() {
            }
        });
        v.canvas.setSize(1100, 700);
        v.canvas.doLayout();
        need(line(v.browser, "My groups") != null && line(v.browser, "Select nodes, press Ctrl+G, then Save group") != null, "the browser has My groups, and says how to fill it");
        String id = v.canvas.edit().group(Arrays.asList("w", "r"));
        v.canvas.edit().nameGroup(id, "Kick line");
        v.canvas.edit().front(id, "w.wave", true);
        NodeCanvasCheck.find(v.canvas.menu(v.canvas.titleAt(id)).getComponents(), "Save group").doClick();
        need(line(v.browser, "Kick line") != null && v.status.getText().contains("My groups"), "Save group puts it there: " + v.status.getText());
        need(NodeCanvasCheck.find(v.canvas.menu(v.canvas.titleAt(id)).getComponents(), "Save group again") != null, "saving it again is called that");
        g = AlcGraph.read("nodebrush = 1\nnode pen pen 0 0\nnode out brush 900 0\n");
        v.open("B", g, new Runnable() {

            public void run() {
            }
        });
        need(v.canvas.putGroup("Kick line", new Point(500, 300)), "dropped in another brush: " + v.status.getText());
        need(g.groups.size() == 1 && g.groups.get(0).front.size() == 4 && v.canvas.chosenGroup() == g.groups.get(0), "folded, its front with it, and selected");
        need(v.canvas.edit().undo() && g.nodes.size() == 2, "one undo step");
        v.browser.seek.setText("kick l");
        need(v.browser.list.getSelectedValue() != null && "Kick line".equals(v.browser.list.getSelectedValue().saved), "the search finds it, and Enter would add it");
        v.browser.seek.setText("");
        need(!v.canvas.putGroup("Nothing", null) && v.canvas.edit().refused(), "one that is gone says so: " + v.status.getText());
        JPopupMenu m = v.browser.menu(line(v.browser, "Kick line"));
        NodeCanvasCheck.find(m.getComponents(), "Yes, delete Kick line").doClick();
        need(line(v.browser, "Kick line") == null && AlcNodeGroups.names().isEmpty(), "deleted from its menu");
    }

    static void picture(String to) throws Exception {
        java.awt.image.BufferedImage all = new java.awt.image.BufferedImage(1100, 1400, 1);
        NodeCanvasCheck.Desk d = grouped();
        d.e.front(q(d).id, "w.wave", true);
        d.e.preview("r", false);
        d.c.fit();
        all.getGraphics().drawImage(NodeCanvasCheck.picture(d.c), 0, 0, null);
        d.c.open(q(d).id, true);
        d.c.fit();
        all.getGraphics().drawImage(NodeCanvasCheck.picture(d.c), 0, 700, null);
        javax.imageio.ImageIO.write(all, "png", new java.io.File(to));
    }

    /** the brushes that come with it, as the Lab opens them */
    static void builtIn() {
        for (java.util.Map.Entry<String, String> e : AlcGraphBrushes.BUILT_IN.entrySet()) {
            NodeCanvasCheck.Desk d = new NodeCanvasCheck.Desk(e.getValue());
            need(d.e.graph().problems().isEmpty() && d.e.graph().kept.isEmpty(), e.getKey() + " is whole: " + d.e.graph().problems() + d.e.graph().kept);
            for (AlcNodeBox b : Arrays.asList("Night Vine", "Kick Mirror", "Colour Play", "Ladybugs").contains(e.getKey()) ? new ArrayList<AlcNodeBox>() : d.c.boxes()) {
                need(b.y - b.n.y < 1, e.getKey() + ": " + b.title + " stands where the file says, " + (b.y - b.n.y));
            }
        }
    }

    static void pictures(String to) throws Exception {
        String[] l = {"Stained Glass", "Contour Map", "Fireflies", "Rose Window", "Meadow"};
        java.awt.image.BufferedImage all = new java.awt.image.BufferedImage(2200, 2100, 1);
        for (int i = 0; i < l.length; i++) {
            NodeCanvasCheck.Desk d = new NodeCanvasCheck.Desk(AlcGraphBrushes.BUILT_IN.get(l[i]));
            d.c.fit();
            all.getGraphics().drawImage(NodeCanvasCheck.picture(d.c), i % 2 * 1100, i / 2 * 700, null);
        }
        javax.imageio.ImageIO.write(all, "png", new java.io.File(to));
    }

    public static void main(final String[] a) throws Exception {
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                try {
                    if (a.length > 0) {
                        picture(a[0]);
                        pictures(a[0].replace(".png", "-built.png"));
                        return;
                    }
                    builtIn();
                    folded();
                    open();
                    mine();
                } catch (Throwable ex) {
                    ex.printStackTrace(System.out);
                    fails++;
                }
            }
        });
        System.out.println(fails == 0 ? "OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
