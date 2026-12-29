package org.alchemy.core;

import java.awt.Point;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Locale;
import java.util.ResourceBundle;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;

/** The Brush Lab's side: the one selected node with its settings, the whole brush for anything else, and the box about a setting */
public class NodeSideCheck {

    static int fails;

    static void need(boolean ok, String what) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        fails += ok ? 0 : 1;
    }

    static final String BRUSH = "nodebrush = 1\nnode pen pen 0 0\nnode kick src-kick 0 200\nnode r ribbon 300 0\nset r.width = 40\nnode l layer 600 0\nnode out brush 900 0\n"
            + "wire pen.o -> r.a\nwire kick.o -> r.width\nwire r.o -> l.a\nwire l.o -> out.1\n";

    static void mouse(java.awt.Component c, int id, int x, int y, int button) {
        c.dispatchEvent(new MouseEvent(c, id, System.currentTimeMillis(), id == MouseEvent.MOUSE_RELEASED || button == 0 ? 0 : InputEvent.getMaskForButton(button), x, y, 1, false, id == MouseEvent.MOUSE_DRAGGED ? 0 : button));
    }

    static String text(AlcNodeView v) {
        StringBuilder b = new StringBuilder();
        for (AlcNodeSide.Line l : v.side.lines()) {
            b.append(l.item.label).append(", ");
        }
        return b.toString();
    }

    static void check() throws Exception {
        for (AlcNodes.Type t : AlcNodes.all()) {
            for (AlcNodes.Setting s : t.settings) {
                if (AlcNodeWords.about(t, s).length() < 4) {
                    need(false, t.id + "." + s.key + " has no words");
                }
            }
            if (AlcNodeWords.about(t).length() < 8 || AlcNodeWords.about(t).contains("*") || AlcNodeWords.tryIt(t.id).contains("*")) {
                need(false, t.id + " says what it does, plainly: " + AlcNodeWords.about(t));
            }
        }
        need(AlcNodeWords.tryIt("ribbon").length() > 10, "something to try with a ribbon: " + AlcNodeWords.tryIt("ribbon"));

        AlcGraph g = AlcGraph.read(BRUSH);
        need(g.wires.size() == 4 && g.wires.get(1).broken == null, "the brush reads");
        AlcNodeView v = new AlcNodeView();
        JFrame f = new JFrame();
        f.setContentPane(v);
        f.setSize(1240, 760);
        f.setVisible(true);
        v.open("Side", g, new Runnable() {

            public void run() {
            }
        });
        AlcNodeCanvas c = v.canvas;

        // ---- nothing, several and the Brush: the whole brush
        need("Side".equals(v.side.title()) && v.whole.isShowing() && !v.upTo.isVisible(), "nothing selected: the whole brush, its picture and its pins");
        need(text(v).contains("Flow") && text(v).contains("Over time"), "with what moves it after it is drawn: " + text(v));
        c.setSelected("r");
        need("Ribbon".equals(v.side.title()) && !v.whole.isShowing() && v.upTo.isVisible(), "one node: that node");
        c.choose(Arrays.asList("r", "l"));
        need("Side".equals(v.side.title()) && v.whole.isShowing(), "two nodes: the whole brush");
        c.setSelected("r");
        c.setSelected("out");
        need("Side".equals(v.side.title()) && v.whole.isShowing(), "the last node: the whole brush");
        c.setSelected("r");
        mouse(c, MouseEvent.MOUSE_PRESSED, c.getWidth() - 30, 30, 1);
        mouse(c, MouseEvent.MOUSE_RELEASED, c.getWidth() - 30, 30, 1);
        need("Side".equals(v.side.title()), "a click on empty space: the whole brush");

        // ---- its settings
        c.setSelected("r");
        AlcNodeSide.Line w = v.side.line("r.width");
        need(w != null && "40 \u00d7 Kick".equals(w.item.text()), "a wired setting says so: " + w.item.text());
        need(w.item.about().contains("Kick is plugged in"), "and what is plugged in: " + w.item.about());
        int all = 0;
        for (AlcNodes.Setting s : AlcNodes.get("ribbon").settings) {
            all += s.section == null && AlcNodes.shown(c.edit().graph(), c.edit().graph().node("r"), s) ? 1 : 0;
        }
        need(v.side.lines().size() == all, "all of its settings that matter: " + text(v));
        v.validate();
        mouse(w, MouseEvent.MOUSE_PRESSED, w.getWidth() / 2, 27, 1);
        for (int i = 1; i <= 5; i++) {
            mouse(w, MouseEvent.MOUSE_DRAGGED, w.getWidth() / 2 + i * 6, 27, 1);
            v.canvas.edit();
        }
        need(v.side.line("r.width") == w && w.isShowing(), "its line stays under the pointer while it is dragged");
        mouse(w, MouseEvent.MOUSE_RELEASED, w.getWidth() / 2 + 30, 27, 1);
        float now = c.edit().graph().num(c.edit().graph().node("r"), "width");
        need(now > 45, "a drag moves it: " + now);
        c.undo();
        need(c.edit().graph().num(c.edit().graph().node("r"), "width") == 40, "one step to undo");
        w = v.side.line("r.width");
        w.type();
        w.field().setText("12,5");
        w.field().postActionEvent();
        need(c.edit().graph().num(c.edit().graph().node("r"), "width") == 12.5f && w.field() == null, "a typed number");
        w.type();
        w.field().setText("wide");
        w.field().postActionEvent();
        need(c.edit().graph().num(c.edit().graph().node("r"), "width") == 12.5f && v.status.getText().startsWith("Type a number"), "words are refused: " + v.status.getText());

        // ---- the box at the bottom
        int high = v.side.toldHigh();
        mouse(w, MouseEvent.MOUSE_ENTERED, 20, 10, 0);
        need(v.side.told().startsWith("Width. How wide the ribbon is, in pixels.") && v.side.told().endsWith("0.5 to 80"), "it tells about the one under the pointer: " + v.side.told());
        mouse(w, MouseEvent.MOUSE_EXITED, 20, 60, 0);
        need(v.side.told().startsWith("Width"), "and keeps it when the pointer leaves");
        c.setSelected(null);
        c.fit();
        Point p = c.controlAt("r", "width", 0.5);
        mouse(c, MouseEvent.MOUSE_MOVED, p.x, p.y, 0);
        need(v.side.told().startsWith("Width"), "a setting on a node too: " + v.side.told());
        need(v.side.toldHigh() == high, "the box stays as high");

        // ---- sections, wires, and up to a node
        c.setSelected("l");
        need(v.side.line("l/look") != null && v.side.line("l/look").item.at() == 0 && !text(v).contains("Shading"), "folded sections stay folded: " + text(v));
        int before = v.side.lines().size();
        AlcNodeSide.Line look = v.side.line("l/look");
        look.item.press(look, new Point());
        need(v.side.lines().size() > before && !c.edit().graph().node("l").open.contains("look"), "they open here, and the node stays as it is");
        look = v.side.line("l/look");
        look.item.press(look, new Point());
        need(v.about.head(c.edit().graph().node("r")).links.size() == 3 && v.about.head(c.edit().graph().node("r")).links.get(1).text.equals("from Kick, into Width"), "what feeds it and what it feeds");
        c.setSelected("r");
        v.tick();
        v.upTo.doClick();
        v.tick();
        need("r".equals(v.stroke.upTo()), "the test stroke up to this node");
        java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(v.stroke.getWidth(), v.stroke.getHeight(), 1);
        v.stroke.paint(im.getGraphics());
        boolean marks = false;
        for (int x = 0; x < im.getWidth(); x++) {
            for (int y = 0; y < im.getHeight(); y++) {
                java.awt.Color k = new java.awt.Color(im.getRGB(x, y));
                marks |= k.getRed() > k.getBlue() + 30;
            }
        }
        need(marks, "it draws the ribbon's marks");
        c.setSelected(null);
        need(v.stroke.upTo() == null, "and the whole brush when nothing is selected");
        c.edit().delete("r");
        need(v.whole.isShowing(), "a deleted node is no trouble");
        String shot = System.getProperty("pictures");
        if (shot != null) {
            v.open("Side", AlcGraph.read(BRUSH), new Runnable() {

                public void run() {
                }
            });
            c.setSelected("r");
            v.validate();
            im = new java.awt.image.BufferedImage(v.getWidth(), v.getHeight(), 1);
            v.paint(im.getGraphics());
            javax.imageio.ImageIO.write(im, "png", new java.io.File(shot, "side.png"));
        }
        f.dispose();
    }

    public static void main(String[] a) throws Exception {
        System.setProperty("kinseam.brushesDir", Files.createTempDirectory("side").toString());
        Alchemy.bundle = ResourceBundle.getBundle("org/alchemy/core/AlcResourceBundle", Locale.ENGLISH);
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                try {
                    AlcTheme.installLookAndFeel();
                    check();
                } catch (Throwable t) {
                    t.printStackTrace();
                    need(false, "it runs through");
                }
            }
        });
        System.out.println(fails == 0 ? "NODE SIDE OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
