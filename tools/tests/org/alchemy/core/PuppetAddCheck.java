package org.alchemy.core;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Point;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;

/** Puppet Layers: the Add node list (what is in it, click, drag onto the canvas and onto a wire), and nodes on the grid */
public class PuppetAddCheck {

    static void need(boolean ok, String what) {
        PuppetLookCheck.need(ok, what);
    }

    static void mouse(Component c, int id, Point p, int more) {
        boolean up = id == MouseEvent.MOUSE_RELEASED;
        c.dispatchEvent(new MouseEvent(c, id, System.currentTimeMillis(), (up ? 0 : InputEvent.BUTTON1_DOWN_MASK) | more, p.x, p.y, 1, false, id == MouseEvent.MOUSE_DRAGGED ? 0 : 1));
    }

    static void drag(Component c, Point a, Point b, int more) {
        mouse(c, MouseEvent.MOUSE_PRESSED, a, more);
        mouse(c, MouseEvent.MOUSE_DRAGGED, new Point((a.x + b.x) / 2, (a.y + b.y) / 2), more);
        mouse(c, MouseEvent.MOUSE_DRAGGED, b, more);
        mouse(c, MouseEvent.MOUSE_RELEASED, b, more);
    }

    static AlcPuppet.Node last() {
        java.util.List<AlcPuppet.Node> l = AlcPuppets.get().puppet().nodes;
        return l.get(l.size() - 1);
    }

    static boolean grid(AlcPuppet.Node n) {
        return n.x % AlcNodeSkin.GRID == 0 && n.y % AlcNodeSkin.GRID == 0;
    }

    static final int[] DID = new int[2];

    static void check() {
        final AlcPuppets u = AlcPuppets.get();
        u.replace("Test", AlcPuppetMaker.sample("Moth", 1920, 1080));
        final AlcPuppetNodes v = new AlcPuppetNodes();
        AlcNodeBrowser b = new AlcNodeBrowser(new AlcNodeBrowser.To() {

            public void over(AlcNodeBrowser.Line l, Component from, Point p) {
                v.over(l, SwingUtilities.convertPoint(from, p, v));
            }

            public void drop(AlcNodeBrowser.Line l, Component from, Point p) {
                v.drop(l, SwingUtilities.convertPoint(from, p, v));
            }

            public void add(AlcNodeBrowser.Line l) {
                v.add(l);
            }
        }, new AlcNodeBrowser.Puppet(() -> DID[0]++, () -> DID[1]++));
        AlcNodeAdd add = new AlcNodeAdd(b, v, "");
        JFrame f = new JFrame();
        f.add(add, BorderLayout.NORTH);
        f.add(v, BorderLayout.CENTER);
        f.setSize(1300, 850);
        f.setVisible(true);
        f.validate();
        v.fit();
        add.open();
        String groups = "";
        java.util.Set<String> names = new java.util.HashSet<>();
        for (int i = 0; i < b.model.size(); i++) {
            groups += b.model.get(i).sub == null ? b.model.get(i).group + ", " : "";
            names.add(b.model.get(i).name());
        }
        need(groups.equals("Signals, Change a signal, Joints, Parts, "), "its own groups: " + groups);
        need(names.containsAll(java.util.Arrays.asList(AlcPuppetRig.SIGNALS)) && names.containsAll(java.util.Arrays.asList("Curve", "Fall", "Delay", "Math", "Number", "Joint", "Draw a part", "Import SVG...")), "all there is");

        int n = u.puppet().nodes.size();
        b.seek.setText("intens");
        need(b.list.getSelectedValue() != null && "Intensity".equals(b.list.getSelectedValue().name()), "the search finds a signal");
        NodeViewCheck.key(b.seek, java.awt.event.KeyEvent.VK_ENTER);
        need(u.puppet().nodes.size() == n + 1 && last().title().equals("Intensity") && v.one() == last() && !add.isOpen(), "Enter adds it, selected");

        add.open();
        Point at = NodeViewCheck.at(b, "Snare");
        drag(b.list, at, SwingUtilities.convertPoint(v, new Point(v.getWidth() - 60, v.getHeight() - 60), b.list), 0);
        need(u.puppet().nodes.size() == n + 2 && last().title().equals("Snare") && grid(last()) && !add.isOpen(), "dragged onto the canvas, onto the grid: " + last().x + ", " + last().y);

        AlcPuppet.Node wing = PuppetSideCheck.node("Left lower wing"), bass = u.puppet().source(wing, "turn");
        Point a = v.socketAt(bass, null), z = v.socketAt(wing, "turn");
        add.open();
        drag(b.list, NodeViewCheck.at(b, "Fall"), SwingUtilities.convertPoint(v, new Point(z.x - 6, z.y), b.list), 0);
        AlcPuppet.Node fall = u.puppet().source(PuppetSideCheck.node("Left lower wing"), "turn");
        need(fall != null && fall.t.id.equals("fall") && u.puppet().source(fall, "a").id == bass.id, "dropped on a wire it goes between: " + (fall == null ? null : fall.title()));
        add.open();
        drag(b.list, NodeViewCheck.at(b, "Joint"), SwingUtilities.convertPoint(v, v.socketAt(bass, null), b.list), 0);
        need(last().t.id.equals("joint") && u.puppet().source(PuppetSideCheck.node("Left lower wing"), "turn") == fall, "one that can't is only put there");

        add.open();
        Point p = NodeViewCheck.at(b, "Draw a part");
        mouse(b.list, MouseEvent.MOUSE_PRESSED, p, 0);
        mouse(b.list, MouseEvent.MOUSE_RELEASED, p, 0);
        need(DID[0] == 1 && !add.isOpen(), "Draw a part is a click");

        // moving on the grid
        AlcPuppet.Node m = last();
        Point s = v.socketAt(m, null), from = new Point(s.x - 40, s.y);
        drag(v, from, new Point(from.x + 87, from.y + 33), 0);
        need(grid(PuppetSideCheck.node(m.title())), "a moved node is on the grid: " + m.x + ", " + m.y);
        float x = m.x;
        mouse(v, MouseEvent.MOUSE_PRESSED, v.socketAt(m, null), 0);
        mouse(v, MouseEvent.MOUSE_RELEASED, v.socketAt(m, null), 0);
        s = v.socketAt(m, null);
        from = new Point(s.x - 40, s.y);
        drag(v, from, new Point(from.x + 2, from.y + 1), 0);
        need(m.x == x, "an unsteady click moves nothing");
        drag(v, from, new Point(from.x + 13, from.y + 7), InputEvent.ALT_DOWN_MASK);
        need(!grid(m), "with Alt it goes anywhere: " + m.x + ", " + m.y);
        f.dispose();
    }

    public static void main(String[] a) throws Exception {
        System.setProperty("kinseam.puppetsDir", java.nio.file.Files.createTempDirectory("puppets").toString());
        Alchemy.preferences = new AlcPreferences();
        Alchemy.canvas = new AlcCanvas(true);
        AlcNodeBrowser.PREFS.clear();
        try {
            SwingUtilities.invokeAndWait(() -> check());
        } catch (Throwable t) {
            t.printStackTrace();
            need(false, "it runs through");
        }
        System.out.println(PuppetLookCheck.fails == 0 ? "PUPPET ADD OK" : "PUPPET ADD FAILED " + PuppetLookCheck.fails);
        System.exit(PuppetLookCheck.fails == 0 ? 0 : 1);
    }
}
