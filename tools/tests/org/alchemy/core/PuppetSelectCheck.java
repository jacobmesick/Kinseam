package org.alchemy.core;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Point;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.util.HashSet;
import java.util.Set;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JMenu;
import javax.swing.SwingUtilities;

/** Puppet Layers: moving round its nodes as in the Brush Lab (a box, several at once, the view, the keys, copies), and the nodes both have */
public class PuppetSelectCheck {

    static AlcPuppetNodes v;
    static final AlcPuppets U = AlcPuppets.get();

    static void need(boolean ok, String what) {
        PuppetLookCheck.need(ok, what);
    }

    static AlcPuppet.Node node(String name) {
        return PuppetSideCheck.node(name);
    }

    static void mouse(int id, Point p, int button, int more) {
        int down = button == 2 ? InputEvent.BUTTON2_DOWN_MASK : InputEvent.BUTTON1_DOWN_MASK;
        v.dispatchEvent(new MouseEvent(v, id, System.currentTimeMillis(), (id == MouseEvent.MOUSE_RELEASED ? 0 : down) | more, p.x, p.y, 1, false, id == MouseEvent.MOUSE_DRAGGED ? 0 : button));
    }

    static void drag(Point a, Point b, int button, int more) {
        mouse(MouseEvent.MOUSE_PRESSED, a, button, more);
        mouse(MouseEvent.MOUSE_DRAGGED, new Point((a.x + b.x) / 2, (a.y + b.y) / 2), button, more);
        mouse(MouseEvent.MOUSE_DRAGGED, b, button, more);
        mouse(MouseEvent.MOUSE_RELEASED, b, button, more);
    }

    static void key(int code, int more) {
        v.dispatchEvent(new KeyEvent(v, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), more, code, KeyEvent.CHAR_UNDEFINED));
        if (code != KeyEvent.VK_SPACE) {
            v.dispatchEvent(new KeyEvent(v, KeyEvent.KEY_RELEASED, System.currentTimeMillis(), more, code, KeyEvent.CHAR_UNDEFINED));
        }
    }

    /** the title of a node */
    static Point title(AlcPuppet.Node n) {
        Point p = v.socketAt(n, null);
        return new Point(p.x - 50, p.y);
    }

    static Set<String> picked() {
        Set<String> l = new HashSet<String>();
        for (Integer i : v.picked()) {
            l.add(U.puppet().node(i).title());
        }
        return l;
    }

    static void pick(String... names) {
        java.util.List<Integer> l = new java.util.ArrayList<Integer>();
        for (String s : names) {
            l.add(node(s).id);
        }
        v.pick(l);
    }

    static JButton button(String text) {
        for (Component c : ((Container) v).getComponents()) {
            if (c instanceof JButton && ((JButton) c).getText().equals(text)) {
                return (JButton) c;
            }
        }
        return null;
    }

    static final int CTRL = InputEvent.CTRL_DOWN_MASK, SHIFT = InputEvent.SHIFT_DOWN_MASK;

    static void check() throws Exception {
        U.replace("Test", AlcPuppetMaker.sample("Moth", 1920, 1080));
        v = new AlcPuppetNodes();
        JFrame f = new JFrame();
        f.add(v, BorderLayout.CENTER);
        f.setSize(1500, 950);
        f.setVisible(true);
        f.validate();
        v.fit();
        int all = U.puppet().nodes.size();
        String was = U.puppet().write();

        // ---- a box
        Point far = new Point(3, 3), end = new Point(v.getWidth() - 4, v.getHeight() - 60);
        drag(far, end, 1, 0);
        need(v.picked().size() == all && v.one() == null, "a box round all of them selects them all: " + v.picked().size() + " of " + all);
        need(U.puppet().write().equals(was), "...and changes nothing");
        AlcPuppet.Node bass = node("Bass");
        Point t = title(bass), above = new Point(t.x, v.socketAt(bass, null).y - 18);
        drag(above, new Point(above.x + 20, t.y), 1, 0);
        need(picked().equals(new HashSet<String>(java.util.Arrays.asList("Bass"))), "a small one, what it touches: " + picked());
        drag(above, new Point(above.x + 20, t.y), 1, CTRL);
        need(v.picked().isEmpty(), "with Ctrl it takes out what was in");
        mouse(MouseEvent.MOUSE_PRESSED, t, 1, 0);
        mouse(MouseEvent.MOUSE_RELEASED, t, 1, 0);
        AlcPuppet.Node wing = node("Left lower wing");
        mouse(MouseEvent.MOUSE_PRESSED, title(wing), 1, CTRL);
        mouse(MouseEvent.MOUSE_RELEASED, title(wing), 1, CTRL);
        need(picked().equals(new HashSet<String>(java.util.Arrays.asList("Bass", "Left lower wing"))), "Ctrl and a click: one more " + picked());

        // ---- moving several
        float gap = wing.x - bass.x, x = bass.x, y = bass.y, wy = wing.y;
        t = title(bass);
        drag(t, new Point(t.x + 30, t.y + 30), 1, 0);
        bass = node("Bass");
        wing = node("Left lower wing");
        need(bass.x > x && wing.x - bass.x == gap && wing.y - wy == bass.y - y && picked().size() == 2, "drag one and they all go, as far from each other as they were");
        AlcHistory.undo();
        need(node("Bass").x == x && node("Left lower wing").y == wy, "one Undo brings them all back");
        AlcHistory.redo();
        AlcHistory.undo();
        t = title(node("Bass"));
        mouse(MouseEvent.MOUSE_PRESSED, t, 1, 0);
        mouse(MouseEvent.MOUSE_DRAGGED, new Point(t.x + 60, t.y + 60), 1, 0);
        need(node("Bass").x != x, "on its way");
        key(KeyEvent.VK_ESCAPE, 0);
        mouse(MouseEvent.MOUSE_RELEASED, new Point(t.x + 60, t.y + 60), 1, 0);
        need(U.puppet().write().equals(was), "Esc in the middle of a drag gives it up");
        mouse(MouseEvent.MOUSE_PRESSED, t, 1, 0);
        mouse(MouseEvent.MOUSE_RELEASED, t, 1, 0);
        need(picked().size() == 1 && v.one() == node("Bass"), "a click on one of several: just that one");
        key(KeyEvent.VK_RIGHT, 0);
        key(KeyEvent.VK_RIGHT, SHIFT);
        need(node("Bass").x == x + 11, "an arrow moves it 10, with Shift 1: " + (node("Bass").x - x));
        AlcHistory.undo();
        need(node("Bass").x == x, "...and a row of them is one Undo");

        // ---- the view
        Point p = v.socketAt(node("Bass"), null);
        drag(far, new Point(far.x + 40, far.y + 25), 2, 0);
        Point q = v.socketAt(node("Bass"), null);
        need(q.x - p.x == 40 && q.y - p.y == 25, "the middle button moves the view");
        key(KeyEvent.VK_SPACE, 0);
        drag(title(node("Bass")), new Point(title(node("Bass")).x - 40, title(node("Bass")).y - 25), 1, 0);
        v.dispatchEvent(new KeyEvent(v, KeyEvent.KEY_RELEASED, System.currentTimeMillis(), 0, KeyEvent.VK_SPACE, ' '));
        need(v.socketAt(node("Bass"), null).equals(p) && U.puppet().write().equals(was), "so does Space and a drag, over a node too");
        int wide = v.socketAt(wing, null).x - v.socketAt(wing, "joint").x;
        button("+").doClick();
        int wider = v.socketAt(wing, null).x - v.socketAt(wing, "joint").x;
        button("\u2212").doClick();
        need(wider > wide * 1.2 && Math.abs(v.socketAt(wing, null).x - v.socketAt(wing, "joint").x - wide) < 2, "+ and - zoom: " + wide + ", " + wider);
        button("+").doClick();
        key(KeyEvent.VK_F, 0);
        need(Math.abs(v.socketAt(node("Bass"), null).x - p.x) < 2, "F shows all of it again");
        need(button("Fit") != null && button("Fit").getY() > v.getHeight() - 60, "Fit is in the corner");

        // ---- the wheel
        wing = node("Left lower wing");
        v.select(wing.id);
        Point turn = v.rowAt(wing, "turn");
        int had = wing.get("turn");
        v.dispatchEvent(new MouseWheelEvent(v, MouseEvent.MOUSE_WHEEL, System.currentTimeMillis(), 0, turn.x, turn.y, 0, false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, -1));
        need(node("Left lower wing").get("turn") > had && v.rowAt(node("Left lower wing"), "turn").equals(turn), "the wheel on a slider of the selected node turns it");
        v.select(-1);
        had = node("Left lower wing").get("turn");
        v.dispatchEvent(new MouseWheelEvent(v, MouseEvent.MOUSE_WHEEL, System.currentTimeMillis(), 0, turn.x, turn.y, 0, false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, -1));
        need(node("Left lower wing").get("turn") == had, "on another node it zooms");
        v.fit();

        // ---- copies
        U.replace("Test", AlcPuppetMaker.sample("Moth", 1920, 1080));
        wing = node("Left lower wing");
        AlcPuppet.Node joint = U.puppet().source(wing, "joint");
        v.pick(java.util.Arrays.asList(wing.id, joint.id, node("Bass").id));
        int wires = U.puppet().wires.size(), parts = U.puppet().parts().size();
        key(KeyEvent.VK_D, CTRL);
        need(U.puppet().nodes.size() == all + 3 && U.puppet().parts().size() == parts + 1 && v.picked().size() == 3, "Ctrl D: a copy of each, selected");
        AlcPuppet.Node twin = null;
        for (Integer i : v.picked()) {
            twin = U.puppet().node(i).isPart() ? U.puppet().node(i) : twin;
        }
        need(!twin.uid.equals(wing.uid) && twin.get("turn") == wing.get("turn") && !twin.title().equals(wing.title()), "the copied part is a part of its own: " + twin.title());
        need(U.puppet().wires.size() == wires + 2 && U.puppet().source(twin, "joint") != joint && U.puppet().source(twin, "turn") != node("Bass"), "with the wires between them, and no others");
        need(AlcPuppet.read(U.puppet().write()).write().equals(U.puppet().write()), "it is saved and read again");
        AlcHistory.undo();
        need(U.puppet().nodes.size() == all, "one Undo takes them away");
        key(KeyEvent.VK_A, CTRL);
        need(v.picked().size() == all, "Ctrl A");
        pick("Bass", "Left lower wing");
        key(KeyEvent.VK_X, CTRL);
        need(U.puppet().nodes.size() == all - 2 && v.picked().isEmpty() && node("Bass") == null, "Ctrl X cuts them");
        key(KeyEvent.VK_V, CTRL);
        key(KeyEvent.VK_V, CTRL);
        need(U.puppet().nodes.size() == all + 2 && U.puppet().parts().size() == parts + 1, "Ctrl V puts them back, as often as you like");
        Set<String> uids = new HashSet<String>();
        for (AlcPuppet.Node n : U.puppet().parts()) {
            uids.add(n.uid);
        }
        need(uids.size() == parts + 1, "each pasted part is its own");
        key(KeyEvent.VK_DELETE, 0);
        need(U.puppet().nodes.size() == all, "Delete takes all that are selected");
        for (int i = 0; i < 4; i++) {
            key(KeyEvent.VK_Z, CTRL);
        }
        need(U.puppet().nodes.size() == all && node("Bass") != null && node("Left lower wing") != null, "Ctrl Z, back to the start");
        key(KeyEvent.VK_Y, CTRL);
        need(node("Bass") == null, "Ctrl Y");
        key(KeyEvent.VK_Z, CTRL);
        v.select(-1);
        key(KeyEvent.VK_TAB, 0);
        AlcPuppet.Node first = v.one();
        key(KeyEvent.VK_TAB, 0);
        need(first == U.puppet().nodes.get(0) && v.one() == U.puppet().nodes.get(1), "Tab goes from node to node");
        key(KeyEvent.VK_TAB, SHIFT);
        need(v.one() == first, "Shift Tab goes back");
        key(KeyEvent.VK_ESCAPE, 0);
        need(v.picked().isEmpty(), "Esc selects nothing");

        // ---- a wire given up
        wing = node("Left lower wing");
        Point in = v.socketAt(wing, "joint");
        was = U.puppet().write();
        mouse(MouseEvent.MOUSE_PRESSED, in, 1, 0);
        mouse(MouseEvent.MOUSE_DRAGGED, new Point(in.x - 60, in.y), 1, 0);
        need(U.puppet().source(wing, "joint") == null, "a wire taken off");
        key(KeyEvent.VK_ESCAPE, 0);
        mouse(MouseEvent.MOUSE_RELEASED, new Point(in.x - 60, in.y), 1, 0);
        need(U.puppet().source(wing, "joint") != null && U.puppet().wires.size() == wires, "Esc puts it back");

        // ---- the nodes both have
        final AlcPuppet.Node[] made = new AlcPuppet.Node[3];
        U.edit("Add", null, () -> {
            made[0] = U.puppet().add("remap", "", 2000, 0);
            made[1] = U.puppet().add("sine", "", 2300, 0);
            made[2] = U.puppet().add("logic", "", 2600, 0);
        });
        v.fit();
        v.paint(new java.awt.image.BufferedImage(1500, 950, java.awt.image.BufferedImage.TYPE_INT_RGB).getGraphics());
        AlcPuppet.Node r = made[0];
        need(AlcPuppetNodes.words(U.puppet(), r, r.t.setting("tohi")).equals("5") && AlcPuppetNodes.words(U.puppet(), r, r.t.setting("ends")).equals("Stop there"), "numbers and choices in words");
        U.set(r, r.t.setting("tohi"), 250);
        need(AlcPuppetNodes.words(U.puppet(), r, r.t.setting("tohi")).equals("2.5"), "with decimals: " + AlcPuppetNodes.words(U.puppet(), r, r.t.setting("tohi")));
        need(v.rowAt(made[1], "speed") != null, "Sine alone has its speed");
        U.edit("Wire", null, () -> U.puppet().wire(node("Bass"), made[1], "a"));
        need(v.rowAt(made[1], "speed") == null, "...with a signal in it, none");
        need(U.puppet().why(node("Bass"), made[1], "runs") != null && U.puppet().why(node("Bass"), made[1], "waves") == null, "a wire goes into a number");
        int lines = 0;
        for (Component c : v.addMenu(null, 0, 0).getComponents()) {
            lines += c instanceof JMenu && "Maths Remap Logic".contains(((JMenu) c).getText()) ? ((JMenu) c).getItemCount() : 0;
        }
        need(lines == 19, "the menu has them under Maths, Remap and Logic: " + lines);
        f.dispose();
    }

    public static void main(String[] a) throws Exception {
        System.setProperty("kinseam.puppetsDir", java.nio.file.Files.createTempDirectory("puppets").toString());
        new MouseEvent(new javax.swing.JLabel(), 0, 0, 0, 0, 0, 0, false);   // loaded before a window opens: on Linux the two can wait for each other
        Alchemy.preferences = new AlcPreferences();
        Alchemy.canvas = new AlcCanvas(true);
        SwingUtilities.invokeAndWait(new Runnable() {

            public void run() {
                AlcHistory.ready();
                try {
                    java.lang.reflect.Field quiet = AlcHistory.class.getDeclaredField("quiet");   // Undo has no window to say so in
                    quiet.setAccessible(true);
                    quiet.setBoolean(null, true);
                    check();
                } catch (Throwable t) {
                    t.printStackTrace(System.out);
                    need(false, "it runs through");
                }
            }
        });
        System.out.println(PuppetLookCheck.fails == 0 ? "PUPPET SELECT OK" : "PUPPET SELECT FAILED " + PuppetLookCheck.fails);
        System.exit(PuppetLookCheck.fails == 0 ? 0 : 1);
    }
}
