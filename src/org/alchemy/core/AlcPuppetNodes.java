/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.CubicCurve2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * Kinseam puppets as nodes: parts, joints, signals and what is done to them. Wires are dragged from a socket on the
 * right to one on the left; every setting is a slider on its node, and a right-click learns a MIDI knob for it.
 */
final class AlcPuppetNodes extends JComponent {

    private static final int WIDE = AlcPuppet.WIDE, HEAD = AlcPuppet.HEAD, ROW = AlcPuppet.ROW;

    /** the switches at the bottom of a part */
    static final String[] FLAGS = AlcPuppet.FLAGS, FLAG_KEYS = {"Audience sees", "Strokes stay", AlcPuppets.FLIP_X, AlcPuppets.FLIP_Y},
            FLAG_LABELS = {"Audience sees it", "Strokes stay on it", "Flip across its pivot", "Flip up and down"},
            FLAG_TIPS = {"Whether the audience sees the part itself, or only the strokes on it",
                "On: strokes drawn on it stay on it. Off: they go to the part it hangs on",
                "Turn it over like a page, left to right, across its pivot. What hangs on it goes along, and it moves the other way round",
                "Turn it over, top to bottom, across its pivot. What hangs on it goes along, and it moves the other way round"};
    static final String PAINT_TIP = "Paint on this layer alone: you see it large and still, the audience sees everything";

    private static int flag(String what) {
        return java.util.Arrays.asList(FLAGS).indexOf(what);
    }

    private final AlcPuppets u = AlcPuppets.get();
    private double zoom = 1, panX = 20, panY = 20;
    private boolean fitted;
    /** the node, or the wire's end, chosen */
    private int node = -1;
    private AlcPuppet.Wire wire;
    /** the part chosen in the layers or on the canvas, when last looked at */
    private String chosen;

    /** The pointer came to a setting or a switch */
    interface Pointed {

        void at(AlcPuppet.Node n, String key);
    }

    /** another node is selected; and each frame while it shows */
    Runnable onSelect, onFrame;
    Pointed onPoint;

    /** what a press landed on */
    private static final class Hit {

        AlcPuppet.Node n;
        /** "head", "out", "in", "slider", "seen", "hold", "op", "paint", "body" */
        String what;
        String key;
    }

    private Hit held, over;
    private Point from;
    /** the view was moved along with the pointer */
    private boolean moved;
    private double wasX, wasY, atX, atY, shownY;
    /** a wire being drawn: from this node's output, to the pointer */
    private AlcPuppet.Node pulling;
    /** opened by that wire */
    private final List<AlcPuppet.Node> letIn = new java.util.ArrayList<AlcPuppet.Node>();
    /** a node on its way in from the Add node list, where, and the wire it would go into */
    private AlcNodeBrowser.Line ghost;
    private Point ghostAt;
    private AlcPuppet.Wire slot;
    private String note;
    private long noteTill;

    private final Timer live = new Timer(40, new ActionListener() {

        public void actionPerformed(ActionEvent e) {
            if (isShowing()) {
                repaint();
                if (onFrame != null) {
                    onFrame.run();
                }
            }
        }
    });

    AlcPuppetNodes() {
        setPreferredSize(new Dimension(760, 420));
        setFocusable(true);
        setOpaque(true);
        setToolTipText("");
        MouseAdapter m = new MouseAdapter() {

            @Override
            public void mousePressed(MouseEvent e) {
                requestFocusInWindow();
                press(e);
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                drag(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                release(e);
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                Hit was = over;
                over = hit(e.getX(), e.getY());
                String key = pointed(over);
                if (onPoint != null && key != null && !(was != null && was.n == over.n && key.equals(pointed(was)))) {
                    onPoint.at(over.n, key);
                }
            }

            @Override
            public void mouseExited(MouseEvent e) {
                over = null;
            }

            @Override
            public void mouseWheelMoved(MouseWheelEvent e) {
                zoom(Math.pow(1.12, -e.getPreciseWheelRotation()), e.getX(), e.getY());
            }
        };
        addMouseListener(m);
        addMouseMotionListener(m);
        addMouseWheelListener(m);
        addKeyListener(new KeyAdapter() {

            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_DELETE || e.getKeyCode() == KeyEvent.VK_BACK_SPACE) {
                    e.consume();
                    delete();
                }
            }
        });
    }

    @Override
    public void addNotify() {
        super.addNotify();
        live.start();
    }

    @Override
    public void removeNotify() {
        live.stop();
        super.removeNotify();
    }

    /** the setting or switch a press there would change (null: none) */
    private static String pointed(Hit h) {
        return h == null ? null : flag(h.what) >= 0 || h.what.equals("paint") || h.what.equals("op") ? h.what : h.key != null && h.n.t.setting(h.key) != null ? h.key : null;
    }

    // ---------------------------------------------------------------- what is selected

    /** The one node selected, or null */
    AlcPuppet.Node one() {
        return u.puppet().node(node);
    }

    void select(int id) {
        AlcPuppet.Node n = u.puppet().node(id);
        node = n == null ? -1 : id;
        wire = null;
        u.choose(n != null && n.isPart() ? n : null);
        chosen = u.chosen() == null ? null : u.chosen().uid;
        repaint();
        if (onSelect != null) {
            onSelect.run();
        }
    }

    /** A part was chosen in the layers or with the pen: it is the one selected here too */
    void follow() {
        AlcPuppet.Node c = u.chosen();
        String now = c == null ? null : c.uid;
        if (now == null ? chosen != null : !now.equals(chosen)) {
            chosen = now;
            if (c != null) {
                node = c.id;
            } else if (one() != null && one().isPart()) {
                node = -1;
            }
        }
    }

    // ---------------------------------------------------------------- where things are

    private double wx(int x) {
        return (x - panX) / zoom;
    }

    private double wy(int y) {
        return (y - panY) / zoom;
    }

    private void zoom(double by, double x, double y) {
        double z = Math.max(0.25, Math.min(2.5, zoom * by));
        panX = x - (x - panX) * z / zoom;
        panY = y - (y - panY) * z / zoom;
        zoom = z;
        repaint();
    }

    /** All of the puppet in view */
    void fit() {
        Rectangle2D b = null;
        u.puppet().place();
        for (AlcPuppet.Node n : u.puppet().nodes) {
            Rectangle2D r = new Rectangle2D.Float(n.x, n.at, WIDE, n.high);
            b = b == null ? r : b.createUnion(r);
        }
        if (b == null || getWidth() < 10 || getHeight() < 10) {
            zoom = 1;
            panX = panY = 20;
        } else {
            zoom = Math.max(0.25, Math.min(1.2, Math.min((getWidth() - 40) / b.getWidth(), (getHeight() - 40) / b.getHeight())));
            panX = (getWidth() - b.getWidth() * zoom) / 2 - b.getX() * zoom;
            panY = (getHeight() - b.getHeight() * zoom) / 2 - b.getY() * zoom;
        }
        repaint();
    }

    /** the puppet is another one: look at all of it once there is room */
    void refit() {
        fitted = false;
        repaint();
    }

    /** The middle of the socket that takes this; key null: of the one it gives. The main ones stand on the title line */
    private static double socketY(AlcPuppet.Node n, String key) {
        return n.at + AlcPuppet.socket(n, key);
    }

    /** where a node's row is on the component: "more", a switch or a setting (for tests; null: not in sight) */
    Point rowAt(AlcPuppet.Node n, String what) {
        u.puppet().place();
        for (int i = 0; i < n.rows.size(); i++) {
            if (what.equals(n.rows.get(i).key) || what.equals(n.rows.get(i).what)) {
                return new Point((int) Math.round((n.x + WIDE / 2.0) * zoom + panX), (int) Math.round(rowY(n, i) * zoom + panY));
            }
        }
        return null;
    }

    /** where a socket is on the component (for tests) */
    Point socketAt(AlcPuppet.Node n, String key) {
        u.puppet().place();
        return new Point((int) Math.round((key == null ? n.x + WIDE : n.x) * zoom + panX), (int) Math.round(socketY(n, key) * zoom + panY));
    }

    private static double rowY(AlcPuppet.Node n, int row) {
        return n.at + HEAD + ROW * row + ROW / 2.0;
    }

    /** What is at this point of the component; null: nothing */
    private Hit hit(int sx, int sy) {
        double x = wx(sx), y = wy(sy);
        u.puppet().place();
        List<AlcPuppet.Node> all = u.puppet().nodes;
        for (int i = all.size() - 1; i >= 0; i--) {
            AlcPuppet.Node n = all.get(i);
            if (x < n.x - 12 || x > n.x + WIDE + 12 || y < n.at || y > n.at + n.high) {
                continue;
            }
            Hit h = new Hit();
            h.n = n;
            if (y < n.at + HEAD) {
                h.what = x > n.x + WIDE - 14 ? "out" : x < n.x + 12 && AlcPuppet.main(n) != null ? "in" : "head";
                h.key = h.what.equals("in") ? AlcPuppet.main(n) : null;
                if (x < n.x && !h.what.equals("in")) {
                    continue;
                }
                return h;
            }
            int row = (int) ((y - n.at - HEAD) / ROW);
            AlcPuppet.Row r = row < n.rows.size() ? n.rows.get(row) : null;
            h.what = r == null ? "body" : r.what;
            h.key = r == null ? null : r.key;
            if (h.what.equals("top")) {
                h.what = n.isPart() && x > n.x + 8 && x < n.x + 82 ? "paint" : "body";
            } else if (h.what.equals("slider") && x < n.x + 10 && n.t.wires) {
                h.what = "in";
            }
            if ((x < n.x || x > n.x + WIDE) && !h.what.equals("in") && !h.what.equals("out")) {
                continue;
            }
            return h;
        }
        return null;
    }

    private CubicCurve2D curve(double x1, double y1, double x2, double y2) {
        double d = Math.max(40, Math.abs(x2 - x1) / 2);
        return new CubicCurve2D.Double(x1, y1, x1 + d, y1, x2 - d, y2, x2, y2);
    }

    private CubicCurve2D curve(AlcPuppet.Wire w) {
        AlcPuppet.Node a = u.puppet().node(w.from), b = u.puppet().node(w.to);
        return a == null || b == null ? null : curve(a.x + WIDE, socketY(a, null), b.x, socketY(b, w.in));
    }

    private AlcPuppet.Wire wireAt(int sx, int sy) {
        double r = 6 / zoom, x = wx(sx), y = wy(sy);
        u.puppet().place();
        for (AlcPuppet.Wire w : u.puppet().wires) {
            CubicCurve2D c = curve(w);
            if (c != null && new BasicStroke((float) (2 * r)).createStrokedShape(c).contains(x, y)) {
                return w;
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- the pen on them

    private void press(MouseEvent e) {
        from = e.getPoint();
        moved = false;
        held = hit(e.getX(), e.getY());
        atX = wx(e.getX());
        atY = wy(e.getY());
        if (e.isPopupTrigger() || SwingUtilities.isRightMouseButton(e)) {
            Hit h = held;
            held = null;
            from = null;
            menu(h, e);
            return;
        }
        if (SwingUtilities.isMiddleMouseButton(e)) {
            held = null;
        }
        wire = null;
        if (held != null) {
            select(held.n.id);
        } else {
            wire = SwingUtilities.isMiddleMouseButton(e) ? null : wireAt(e.getX(), e.getY());
            repaint();
            return;
        }
        final AlcPuppet.Node n = held.n;
        wasX = n.x;
        wasY = n.y;
        shownY = n.at;
        if (held.what.equals("out")) {
            pulling = n;
        } else if (held.what.equals("in")) {
            // take the wire off by its end, to put it somewhere else
            final String key = held.key;
            final AlcPuppet.Node src = u.puppet().source(n, key);
            if (src != null) {
                pulling = src;
                u.edit("Unplug", null, new Runnable() {

                    public void run() {
                        u.puppet().unwire(n, key);
                    }
                });
            }
        } else if (held.what.equals("slider")) {
            slide(e);
        }
        repaint();
    }

    private void slide(MouseEvent e) {
        AlcPuppet.Setting s = held.n.t.setting(held.key);
        double t = (wx(e.getX()) - held.n.x - 12) / (WIDE - 24);
        t = Math.max(0, Math.min(1, t));
        int v = (int) Math.round(s.lo + t * (s.hi - s.lo));
        if (Math.abs(v - s.def) < (s.hi - s.lo) * 0.012) {
            v = s.def;   // its rest is easy to find again
        }
        u.set(held.n, s, v);
    }

    private void drag(MouseEvent e) {
        if (from == null) {
            return;
        }
        if (held == null) {
            moved |= e.getX() != from.x || e.getY() != from.y;
            panX += e.getX() - from.x;
            panY += e.getY() - from.y;
            from = e.getPoint();
        } else if (pulling != null) {
            over = hit(e.getX(), e.getY());
            if (over != null && over.what.equals("more") && !over.n.open && over.n != pulling) {
                more(over.n);   // to let it in
                letIn.add(over.n);
            }
            from = e.getPoint();
        } else if (held.what.equals("slider")) {
            slide(e);
        } else if (held.what.equals("head") || held.what.equals("body")) {
            if (moved || Math.hypot(wx(e.getX()) - atX, wy(e.getY()) - atY) * zoom >= 4) {   // a click with an unsteady hand moves nothing
                moved = true;
                held.n.x = (float) AlcNodeSkin.snap(wasX + wx(e.getX()) - atX, e.isAltDown());
                held.n.y = (float) AlcNodeSkin.snap(shownY + wy(e.getY()) - atY, e.isAltDown());
            }
        }
        repaint();
    }

    private void release(MouseEvent e) {
        Hit h = held;
        AlcPuppet.Node pull = pulling;
        Point was = from;
        held = null;
        pulling = null;
        from = null;
        if (was == null) {
            return;
        }
        boolean twice = AlcTap.doubleTap(e);
        Hit now = hit(e.getX(), e.getY());
        for (AlcPuppet.Node n : letIn) {   // what it only passed over folds away again
            if (n.open && (now == null || now.n != n || now.key != null && u.puppet().above(n, now.key))) {
                more(n);
            }
        }
        letIn.clear();
        if (pull != null) {
            if (now != null && now.n != pull && now.what.equals("out")) {
                now = null;
            }
            if (now == null) {
                if (e.getPoint().distance(atX * zoom + panX, atY * zoom + panY) > 24) {
                    addAt(pull, e);
                }
            } else if (now.n != pull) {
                plug(pull, now);
            }
        } else if (h == null) {
            if (e.getPoint().distance(atX * zoom + panX, atY * zoom + panY) < 4 && !moved) {
                AlcPuppet.Wire w = wire;
                select(-1);
                wire = w;
            }
            if (twice && wire == null) {
                addAt(null, e);
            }
        } else if (h.what.equals("slider")) {
            if (twice) {
                AlcPuppet.Setting s = h.n.t.setting(h.key);
                u.set(h.n, s, s.def);
            }
        } else if (now != null && now.n == h.n && now.what.equals(h.what) && (flag(h.what) >= 0 || h.what.equals("op") || h.what.equals("paint") || h.what.equals("more"))) {
            click(h);
        } else if (h.n.x != (float) wasX || h.n.y != (float) wasY) {
            final AlcPuppet.Node n = h.n;
            final float x = n.x, y = n.y;
            n.x = (float) wasX;
            n.y = (float) wasY;
            u.edit("Move " + n.title(), null, new Runnable() {

                public void run() {
                    n.x = x;
                    n.y = y;
                }
            });
        } else if (twice && h.what.equals("head") && !h.n.t.id.equals("signal")) {
            rename(h.n);
        }
        repaint();
    }

    /** Show all its settings, or fold away the ones used less */
    private void more(AlcPuppet.Node n) {
        n.open = !n.open;
        n.touched.clear();
        repaint();
    }

    private void click(final Hit h) {
        if (h.what.equals("more")) {
            more(h.n);
        } else if (flag(h.what) >= 0) {
            u.puppet().touch(h.n, h.what);
            u.press(h.n.title() + ": " + FLAG_KEYS[flag(h.what)]);
        } else if (h.what.equals("paint")) {
            u.press("Paint on: " + h.n.title());
        } else {
            u.edit("Math", null, new Runnable() {

                public void run() {
                    int i = java.util.Arrays.asList(AlcPuppet.OPS).indexOf(h.n.op);
                    h.n.op = AlcPuppet.OPS[(i + 1) % AlcPuppet.OPS.length];
                }
            });
        }
    }

    /** where a wire dropped on a node goes: the row it was dropped on if it fits, or else the first that does */
    private static String socket(AlcPuppet p, AlcPuppet.Node from, AlcPuppet.Node to, String key) {
        if (key != null && p.why(from, to, key) == null) {
            return key;
        }
        if (key == null || AlcPuppet.kind(to, key) == null) {
            for (String[] i : to.t.ins) {
                if (p.why(from, to, i[0]) == null && p.source(to, i[0]) == null) {
                    return i[0];
                }
            }
            for (String[] i : to.t.ins) {
                if (p.why(from, to, i[0]) == null) {
                    return i[0];
                }
            }
        }
        return null;
    }

    private void plug(final AlcPuppet.Node a, final Hit h) {
        final AlcPuppet p = u.puppet();
        final AlcPuppet.Node b = h.n;
        if (a.isPart() && b.isPart()) {
            // one part dropped on another: it hangs on it, through a joint of its own
            AlcPuppet probe = p.copy();
            try {
                probe.join(probe.node(b.id), probe.node(a.id), 25);
            } catch (IllegalArgumentException x) {
                say(x.getMessage());
                return;
            }
            u.edit("Hang " + b.title() + " on " + a.title(), null, new Runnable() {

                public void run() {
                    AlcPuppet.Node j = p.join(b, a, 25);
                    j.x = (a.x + b.x) / 2;
                    j.y = (a.y + b.y) / 2;
                    p.free(j);
                }
            });
            return;
        }
        final String key = socket(p, a, b, h.key);
        if (key == null) {
            String why = p.why(a, b, h.key == null ? (b.t.ins.length > 0 ? b.t.ins[0][0] : "") : h.key);
            say(h.key == null && a.t.out.equals(AlcPuppet.SIGNAL) ? "Drop the wire on one of its settings." : why);
            return;
        }
        u.edit("Plug " + a.title() + " into " + b.title(), null, new Runnable() {

            public void run() {
                p.wire(a, b, key);
            }
        });
    }

    private void say(String s) {
        note = s;
        noteTill = System.currentTimeMillis() + 4000;
        repaint();
    }

    void delete() {
        final AlcPuppet p = u.puppet();
        if (wire != null) {
            final AlcPuppet.Node to = p.node(wire.to);
            final String in = wire.in;
            wire = null;
            if (to != null) {
                u.edit("Unplug", null, new Runnable() {

                    public void run() {
                        p.unwire(to, in);
                    }
                });
            }
        } else if (p.node(node) != null) {
            remove(p.node(node));
        }
    }

    private void remove(final AlcPuppet.Node n) {
        u.edit("Remove " + n.title(), null, new Runnable() {

            public void run() {
                u.puppet().remove(n);
            }
        });
    }

    private void rename(final AlcPuppet.Node n) {
        String s = (String) JOptionPane.showInputDialog(this, "What is it called?", "Name", JOptionPane.PLAIN_MESSAGE, null, null, n.title());
        if (s != null && s.trim().length() > 0) {
            final String to = u.puppet().unique(s, n);
            u.edit("Rename " + n.title(), null, new Runnable() {

                public void run() {
                    n.name = to;
                }
            });
        }
    }

    // ---------------------------------------------------------------- menus

    private JMenuItem item(String name, String tip, final Runnable does) {
        JMenuItem i = new JMenuItem(name);
        i.setToolTipText(tip);
        i.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                does.run();
            }
        });
        return i;
    }

    private JMenuItem adds(final String type, final String name, String label, final AlcPuppet.Node pull, final double x, final double y) {
        return item(label, AlcPuppet.TYPES.get(type).tip, new Runnable() {

            public void run() {
                final AlcPuppet p = u.puppet();
                u.edit("Add " + type, null, new Runnable() {

                    public void run() {
                        AlcPuppet.Node n = p.add(type, name, (float) x, (float) y);
                        p.free(n);
                        select(n.id);
                        String in = pull == null ? null : socket(p, pull, n, null);
                        if (in != null) {
                            p.wire(pull, n, in);
                        }
                    }
                });
            }
        });
    }

    /** The menu of nodes to add. pull: it is plugged into the new one */
    private void addAt(AlcPuppet.Node pull, MouseEvent e) {
        addMenu(pull, wx(e.getX()), wy(e.getY())).show(this, e.getX(), e.getY());
    }

    JPopupMenu addMenu(AlcPuppet.Node pull, double x, double y) {
        JPopupMenu m = new JPopupMenu();
        if (pull == null) {
            JMenu s = new JMenu("Signal");
            s.setToolTipText(AlcPuppet.TYPES.get("signal").tip);
            for (String name : AlcPuppetRig.SIGNALS) {
                s.add(adds("signal", name, name, null, x, y));
            }
            m.add(s);
        }
        for (AlcPuppet.Type t : AlcPuppet.TYPES.values()) {
            boolean fits = pull == null;
            for (String[] i : t.ins) {
                fits |= pull != null && i[2].equals(pull.t.out);
            }
            if (fits && !t.id.equals("signal") && !t.id.equals(AlcPuppet.PART)) {
                m.add(adds(t.id, "", t.name, pull, x, y));
            }
        }
        if (pull == null) {
            m.addSeparator();
            m.add(item("Draw a part", "Draw it on the canvas: a loop is a shape, an open line a limb", new Runnable() {

                public void run() {
                    u.setMode(AlcPuppets.DRAW);
                }
            }));
            m.add(item("Import SVG...", "Bring in pieces from a file", new Runnable() {

                public void run() {
                    AlcPuppetWindow.importSvg();
                }
            }));
            m.addSeparator();
            m.add(AlcNodeSkin.snapItem());
        }
        return m;
    }

    // ---------------------------------------------------------------- from the Add node list

    /** Can such a node go in the middle of this wire? */
    private boolean fits(AlcNodeBrowser.Line l, AlcPuppet.Wire w) {
        AlcPuppet.Type t = AlcPuppet.TYPES.get(l.id);
        AlcPuppet.Node a = u.puppet().node(w.from);
        return t != null && t.ins.length > 0 && a != null && t.ins[0][2].equals(a.t.out) && t.out.equals(a.t.out);
    }

    /** The pointer is over the canvas with this node (null: no more) */
    void over(AlcNodeBrowser.Line l, Point p) {
        ghost = l != null && contains(p) ? l : null;
        ghostAt = p;
        AlcPuppet.Wire w = ghost == null ? null : wireAt(p.x, p.y);
        slot = w != null && fits(l, w) ? w : null;
        repaint();
    }

    /** ...and lets it go: on a wire it goes between */
    void drop(AlcNodeBrowser.Line l, Point p) {
        over(l, p);
        AlcPuppet.Wire w = slot;
        over(null, p);
        if (contains(p)) {
            add(l, AlcNodeSkin.snap(wx(p.x) - WIDE / 2.0, false), AlcNodeSkin.snap(wy(p.y) - HEAD / 2.0, false), w);
        }
    }

    /** in the middle of what is in view, clear of the others */
    void add(AlcNodeBrowser.Line l) {
        add(l, AlcNodeSkin.snap(wx(getWidth() / 2) - WIDE / 2.0, false), AlcNodeSkin.snap(wy(getHeight() / 3), false), null);
    }

    private void add(final AlcNodeBrowser.Line l, final double x, final double y, final AlcPuppet.Wire in) {
        final AlcPuppet p = u.puppet();
        u.edit("Add " + l.name, null, new Runnable() {

            public void run() {
                AlcPuppet.Node n = p.add(l.id, l.id.equals("signal") ? l.name : "", (float) x, (float) y);
                p.free(n);
                if (in != null) {
                    p.wire(p.node(in.from), n, n.t.ins[0][0]);
                    p.wire(n, p.node(in.to), in.in);
                }
                select(n.id);
            }
        });
    }

    /** where Symmetry puts the reverse of what is painted on this part */
    private JMenu otherSide(final AlcPuppet.Node n) {
        final AlcPuppet p = u.puppet();
        AlcPuppet.Node now = p.mate(n);
        JMenu m = new JMenu("Its other side: " + (now == null ? "none" : now == n ? "itself" : now.title()));
        m.setToolTipText("Where the reverse of your strokes goes with Symmetry on");
        List<String[]> l = new java.util.ArrayList<String[]>();
        l.add(new String[]{"Find it for me", null});
        l.add(new String[]{"Itself, across its pivot", AlcPuppet.SELF});
        l.add(new String[]{"None", AlcPuppet.NONE});
        for (AlcPuppet.Node o : p.parts()) {
            if (o != n) {
                l.add(new String[]{o.title(), o.uid});
            }
        }
        for (final String[] s : l) {
            javax.swing.JRadioButtonMenuItem i = new javax.swing.JRadioButtonMenuItem(s[0], s[1] == null ? n.mate == null : s[1].equals(n.mate));
            i.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    u.setMate(n, s[1]);
                }
            });
            m.add(i);
        }
        return m;
    }

    private String keyOf(Hit h) {
        if (h == null) {
            return null;
        }
        String t = h.n.title();
        return flag(h.what) >= 0 ? AlcPuppets.key(t + ": " + FLAG_KEYS[flag(h.what)])
                : h.what.equals("paint") ? AlcPuppets.key("Paint on: " + t)
                : h.key != null && h.n.t.setting(h.key) != null ? AlcPuppets.keyOf(h.n, h.n.t.setting(h.key)) : null;
    }

    private void menu(Hit h, MouseEvent e) {
        String key = keyOf(h);
        if (key != null && u.control(key) != null) {
            AlcMidiMap.get().showMenu(key, this, e);
            return;
        }
        if (h == null) {
            wire = wireAt(e.getX(), e.getY());
            if (wire == null) {
                addAt(null, e);
                return;
            }
            JPopupMenu m = new JPopupMenu();
            m.add(item("Unplug", null, new Runnable() {

                public void run() {
                    delete();
                }
            }));
            m.show(this, e.getX(), e.getY());
            repaint();
            return;
        }
        final AlcPuppet.Node n = h.n;
        select(n.id);
        JPopupMenu m = new JPopupMenu();
        if (n.isPart()) {
            m.add(item(n.uid.equals(u.only()) ? "Back to the whole puppet" : "Paint on this layer alone", "You see it large and still. The audience keeps seeing everything", new Runnable() {

                public void run() {
                    u.press("Paint on: " + n.title());
                }
            }));
            m.add(item("Choose its pivot", "Then tap the canvas where it should turn", new Runnable() {

                public void run() {
                    u.choose(n);
                    u.setMode(AlcPuppets.PIVOT);
                }
            }));
            m.add(item(AlcPuppets.FLUTTER, "It beats like a wing, with whatever is on the same joint, and faster as the music gets more intense. Again: off", new Runnable() {

                public void run() {
                    u.flutter(n.uid);
                }
            }));
            m.add(otherSide(n));
            m.addSeparator();
            String[] tips = {"In front of every other layer", null, null, "Behind every other layer", "Only the strokes on this part go. Undo brings them back",
                "The strokes on it now get their reverse on its other side", "A mirror image of it, with its strokes, on the same joint and music"};
            for (int i = 0; i < AlcPuppets.LAYER.length; i++) {
                if (i != 1 && i != 2) {
                    final int what = i;
                    m.add(item(AlcPuppets.LAYER[i], tips[i], new Runnable() {

                        public void run() {
                            u.layer(what, n.uid);
                        }
                    }));
                }
            }
            m.addSeparator();
        }
        if (!n.t.id.equals("signal")) {
            m.add(item("Rename...", "Its MIDI knobs stay with it", new Runnable() {

                public void run() {
                    rename(n);
                }
            }));
        }
        m.add(item("Remove", n.isPart() ? "Its strokes stay where they were drawn" : null, new Runnable() {

            public void run() {
                remove(n);
            }
        }));
        m.show(this, e.getX(), e.getY());
        repaint();
    }

    @Override
    public String getToolTipText(MouseEvent e) {
        Hit h = hit(e.getX(), e.getY());
        if (h == null) {
            return null;
        }
        String key = keyOf(h);
        Integer midi = key == null ? null : AlcMidiMap.get().allBindings().get(key);
        if (onPoint != null && pointed(h) != null) {
            return null;   // the box at the side tells
        }
        String more = key == null ? "" : midi == null ? ". Right-click: learn a MIDI control" : ". MIDI: " + AlcMidi.describe(midi.intValue());
        if (flag(h.what) >= 0) {
            return FLAG_TIPS[flag(h.what)] + more;
        } else if (h.what.equals("paint")) {
            return PAINT_TIP + more;
        } else if (h.key != null && h.n.t.setting(h.key) != null) {
            return h.n.t.setting(h.key).tip + ". Double-click: back to normal" + more;
        } else if (h.what.equals("out")) {
            return h.n.isPart() ? "Pull a wire from here onto another part to hang that part on this one" : "Pull a wire from here to a socket or a setting";
        } else if (h.what.equals("op")) {
            return "Click for another sum";
        }
        return h.n.t.id.equals("signal") ? AlcPuppetRig.describe(h.n.name) : h.n.t.tip;
    }

    // ---------------------------------------------------------------- drawing

    /** The Brush Lab's look: what runs along these wires is drawn as one of its kinds, with that one's colour, socket and width */
    static AlcNodes.Kind kind(String kind) {
        return kind.equals(AlcPuppet.PART) ? AlcNodes.Kind.POINTS : kind.equals(AlcPuppet.JOINT) ? AlcNodes.Kind.PATH : AlcNodes.Kind.SIGNAL;
    }

    private static Color colour(String kind) {
        return AlcNodeSkin.of(kind(kind));
    }

    /** What a setting says: its value, and what it goes with when a wire has it */
    static String words(AlcPuppet p, AlcPuppet.Node n, AlcPuppet.Setting s) {
        AlcPuppet.Node by = p.source(n, s.key);
        return n.get(s.key) + s.unit + (by == null ? "" : " \u00d7 " + by.title());
    }

    private static String cut(String s, FontMetrics f, int wide) {
        if (f.stringWidth(s) <= wide) {
            return s;
        }
        while (s.length() > 1 && f.stringWidth(s + "...") > wide) {
            s = s.substring(0, s.length() - 1);
        }
        return s + "...";
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setColor(AlcNodeSkin.WELL);
        g.fillRect(0, 0, getWidth(), getHeight());
        AlcPuppet p = u.puppet();
        if (!fitted && getWidth() > 10) {
            fitted = true;
            fit();
        }
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        AlcNodeSkin.grid(g, panX, panY, zoom, getWidth(), getHeight());
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        if (p.nodes.isEmpty()) {
            empty(g);
            ghost(g);
            g.dispose();
            return;
        }
        p.place();
        AffineTransform screen = g.getTransform();
        g.translate(panX, panY);
        g.scale(zoom, zoom);
        for (int road = 0; road < 2; road++) {   // the signals first: what holds the puppet together lies over them
            for (AlcPuppet.Wire w : p.wires) {
                AlcPuppet.Node a = p.node(w.from);
                CubicCurve2D c = a == null || AlcNodeSkin.route(kind(a.t.out)) != (road == 1) ? null : curve(w);
                if (c == null) {
                    continue;
                }
                Color q = colour(a.t.out);
                boolean on = wire == w || slot == w;
                float wide = AlcNodeSkin.wide(kind(a.t.out));
                int see = 235;
                if (road == 0) {   // a signal shows what is in it: brighter as it gets louder
                    float loud = Math.max(0, Math.min(1, Math.abs(u.rig.value(a.id))));
                    wide += loud * 0.8f;
                    see = 100 + (int) (loud * 155);
                }
                g.setStroke(new BasicStroke(on ? wide + 1.6f : wide, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.setColor(on ? AlcTheme.BONE : new Color(q.getRed(), q.getGreen(), q.getBlue(), see));
                g.draw(c);
            }
        }
        for (AlcPuppet.Node n : p.nodes) {
            draw(g, p, n);
        }
        if (pulling != null && from != null) {
            g.setColor(colour(pulling.t.out));
            g.setStroke(new BasicStroke(AlcNodeSkin.wide(kind(pulling.t.out))));
            g.draw(curve(pulling.x + WIDE, socketY(pulling, null), wx(from.x), wy(from.y)));
        }
        g.setTransform(screen);
        ghost(g);
        if (note != null && System.currentTimeMillis() < noteTill) {
            g.setFont(AlcTheme.font(Font.PLAIN, 13));
            int w = g.getFontMetrics().stringWidth(note);
            g.setColor(new Color(0x2B, 0x3E, 0x35, 240));
            g.fill(new RoundRectangle2D.Float(12, getHeight() - 44, w + 24, 30, 10, 10));
            g.setColor(AlcTheme.BONE);
            g.drawString(note, 24, getHeight() - 24);
        }
        g.dispose();
    }

    /** the node being brought in, at the pointer */
    private void ghost(Graphics2D g) {
        if (ghost != null) {
            g.setFont(AlcNodeSkin.BOLD);
            int w = g.getFontMetrics().stringWidth(ghost.name) + 20;
            g.setColor(ghost.colour);
            g.fill(new RoundRectangle2D.Float(ghostAt.x + 10, ghostAt.y - 12, w, 24, 10, 10));
            g.setColor(AlcNodeSkin.ON_TITLE);
            g.drawString(ghost.name, ghostAt.x + 20, ghostAt.y + 4);
        }
    }

    private void empty(Graphics2D g) {
        String[] s = {"No puppet yet", "Choose one from the Puppet menu, draw a part, or drop an SVG here."};
        g.setFont(AlcTheme.font(Font.BOLD, 17));
        g.setColor(AlcTheme.BONE);
        g.drawString(s[0], (getWidth() - g.getFontMetrics().stringWidth(s[0])) / 2, getHeight() / 2 - 8);
        g.setFont(AlcTheme.font(Font.PLAIN, 13));
        g.setColor(AlcTheme.MUTED);
        g.drawString(s[1], (getWidth() - g.getFontMetrics().stringWidth(s[1])) / 2, getHeight() / 2 + 18);
    }

    /** near: the pointer is on its node, or a wire is being pulled. Until then one with nothing in it is small */
    private static void socket(Graphics2D g, double x, double y, String kind, boolean full, boolean near) {
        if (full) {
            AlcNodeSkin.socket(g, kind(kind), x, y, AlcNodeSkin.SOCKET, colour(kind));
        } else if (near) {
            AlcNodeSkin.socket(g, kind(kind), x, y, AlcNodeSkin.SOCKET, AlcNodeSkin.WELL);
        } else {
            AlcNodeSkin.hollow(g, kind(kind), x, y, colour(kind));
        }
    }

    private boolean near(AlcPuppet.Node n) {
        return pulling != null || over != null && over.n == n;
    }

    private void draw(Graphics2D g, AlcPuppet p, AlcPuppet.Node n) {
        int h = n.high;
        boolean on = node == n.id;
        RoundRectangle2D box = new RoundRectangle2D.Float(n.x, n.at, WIDE, h, 12, 12);
        g.setColor(AlcNodeSkin.BOX);
        g.fill(box);
        Color c = colour(n.t.out);
        java.awt.Shape clip = g.getClip();
        g.clip(new Rectangle2D.Float(n.x, n.at, WIDE, HEAD));
        g.setColor(AlcNodeSkin.title(c, on));
        g.fill(box);
        g.setClip(clip);
        g.setColor(on ? AlcTheme.accent() : AlcNodeSkin.EDGE);
        g.setStroke(new BasicStroke(on ? 2 : 1));
        g.draw(box);

        g.setFont(AlcTheme.font(Font.BOLD, 13));
        g.setColor(AlcNodeSkin.ON_TITLE);
        FontMetrics big = g.getFontMetrics();
        g.setFont(AlcNodeSkin.SMALL);
        FontMetrics small = g.getFontMetrics();
        String type = n.title().equals(n.t.name) ? "" : n.t.name;
        int tag = type.isEmpty() ? 0 : small.stringWidth(type) + 8;
        g.drawString(type, n.x + WIDE - 12 - small.stringWidth(type), n.at + 18);
        g.setFont(big.getFont());
        g.drawString(cut(n.title(), big, WIDE - 26 - tag), n.x + 13, n.at + 19);
        g.setFont(small.getFont());

        // what it gives
        double y = rowY(n, 0);
        boolean out = false;
        for (AlcPuppet.Wire w : p.wires) {
            out |= w.from == n.id;
        }
        if (n.t.out.equals(AlcPuppet.SIGNAL)) {
            float v = u.rig.value(n.id);
            g.setColor(AlcTheme.LACQUER);
            g.fill(new RoundRectangle2D.Double(n.x + 12, y - 4, WIDE - 24, 8, 8, 8));
            g.setColor(v < 0 ? AlcTheme.COPPER : c);
            g.fill(new RoundRectangle2D.Double(n.x + 12, y - 4, (WIDE - 24) * Math.min(1, Math.abs(v)), 8, 8, 8));
        } else if (n.isPart()) {
            boolean alone = n.uid.equals(u.only());
            g.setColor(alone ? AlcTheme.GOLD : AlcNodeSkin.CONTROL);
            g.fill(new RoundRectangle2D.Double(n.x + 10, y - 9, 70, 18, 9, 9));
            g.setColor(alone ? AlcTheme.LACQUER : AlcTheme.BONE);
            g.drawString("Paint on", n.x + 45 - small.stringWidth("Paint on") / 2f, (float) y + 4);
            badge(g, AlcPuppets.key("Paint on: " + n.title()), n.x + 86, y);
        }
        String main = AlcPuppet.main(n);
        if (!n.t.out.equals(AlcPuppet.SIGNAL)) {   // where it hangs, in words
            AlcPuppet.Node by = n.isPart() ? p.parent(n) : p.source(n, main);
            boolean midi = n.isPart() && AlcMidiMap.get().has(AlcPuppets.key("Paint on: " + n.title()));
            String s = by == null ? n.isPart() ? "" : "Hangs on nothing yet" : (n.isPart() ? "on " : "Hangs on ") + by.title();
            s = cut(s, small, n.isPart() ? midi ? 82 : 96 : WIDE - 24);
            g.setColor(AlcTheme.textDim());
            g.drawString(s, n.isPart() ? n.x + WIDE - 12 - small.stringWidth(s) : n.x + 12, (float) y + 4);
        }
        boolean near = near(n);
        socket(g, n.x + WIDE, socketY(n, null), n.t.out, out, near);
        if (main != null) {
            socket(g, n.x, socketY(n, main), n.t.ins[0][2], p.source(n, main) != null, near);
        }

        for (int k = 1; k < n.rows.size(); k++) {
            AlcPuppet.Row r = n.rows.get(k);
            y = rowY(n, k);
            if (r.what.equals("slider")) {
                slider(g, p, n, n.t.setting(r.key), y);
            } else if (r.what.equals("in")) {
                String[] i = n.t.ins[k - 1];
                socket(g, n.x, y, i[2], p.source(n, i[0]) != null, near);
                g.setColor(AlcTheme.textDim());
                g.drawString(cut(i[1], small, WIDE - 28), n.x + 14, (float) y + 4);
            } else if (r.what.equals("more")) {
                g.setColor(AlcTheme.lineAlpha());
                g.setStroke(new BasicStroke(1));
                g.draw(new java.awt.geom.Line2D.Double(n.x + 1, y - ROW / 2.0, n.x + WIDE - 1, y - ROW / 2.0));
                g.setColor(AlcTheme.textDim());
                double a = n.x + 16;
                java.awt.geom.Path2D t = new java.awt.geom.Path2D.Double();
                if (n.open) {
                    t.moveTo(a - 4, y - 2.5);
                    t.lineTo(a + 4, y - 2.5);
                    t.lineTo(a, y + 2.5);
                } else {
                    t.moveTo(a - 2.5, y - 4);
                    t.lineTo(a - 2.5, y + 4);
                    t.lineTo(a + 2.5, y);
                }
                t.closePath();
                g.fill(t);
                g.setColor(AlcTheme.text());
                g.setFont(AlcNodeSkin.SMALL.deriveFont(Font.BOLD));
                g.drawString(n.open ? "More settings" : r.n + " more settings", n.x + 26, (float) y + 4);
                g.setFont(small.getFont());
            } else if (r.what.equals("op")) {
                g.setColor(AlcNodeSkin.CONTROL);
                g.fill(new RoundRectangle2D.Double(n.x + 10, y - 9, WIDE - 20, 18, 9, 9));
                g.setColor(AlcTheme.BONE);
                g.drawString(n.op, n.x + WIDE / 2f - small.stringWidth(n.op) / 2f, (float) y + 4);
            } else {
                int i = flag(r.what);
                flag(g, n, y, FLAG_LABELS[i], i == 0 ? n.seen : i == 1 ? n.hold : i == 2 ? n.flipX : n.flipY, ": " + FLAG_KEYS[i]);
            }
        }
    }

    private void slider(Graphics2D g, AlcPuppet p, AlcPuppet.Node n, AlcPuppet.Setting s, double y) {
        double x = n.x + 12, w = WIDE - 24, span = s.hi - s.lo;
        int v = n.get(s.key);
        double zero = Math.max(0, Math.min(1, ((s.lo < 0 ? 0 : s.key.equals("ink") || s.key.equals("follow") || s.key.equals("show") ? s.def : s.lo) - s.lo) / span)), at = (v - s.lo) / span;
        g.setColor(AlcTheme.LACQUER);
        g.fill(new RoundRectangle2D.Double(x, y - 9, w, 18, 7, 7));
        boolean wired = p.into(n.id, s.key) != null;
        Color c = wired ? AlcTheme.GOLD : AlcTheme.CRACKLE;
        g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), 90));
        g.fill(new Rectangle2D.Double(x + w * Math.min(zero, at), y - 9, w * Math.abs(at - zero), 18));
        g.setColor(c);
        if (!wired) {
            g.fill(new Rectangle2D.Double(x + w * at - 1, y - 9, 2, 18));
        } else {   // where it stands (short: the words are there), and where the music has it now
            g.fill(new Rectangle2D.Double(x + w * at - 1, y - 9, 2, 4));
            double now = Math.max(0, Math.min(1, (u.rig.live(n, s.key) - s.lo) / span));
            g.fill(new Rectangle2D.Double(x + w * Math.min(zero, now), y + 6, w * Math.abs(now - zero), 3));
        }
        FontMetrics f = g.getFontMetrics();
        String own = AlcPuppets.keyOf(n, s);
        int badge = AlcMidiMap.get().has(own) || AlcModulation.get().isModulated(own) ? 16 : 0;
        String t = cut(words(p, n, s), f, (int) w - 22 - f.stringWidth(s.label) - badge);
        g.setColor(AlcTheme.text());
        g.drawString(s.label, (float) x + 7, (float) y + 4);
        g.setColor(wired ? AlcNodeSkin.SIGNAL : AlcTheme.text());
        g.drawString(t, (float) (x + w - 7 - f.stringWidth(t)), (float) y + 4);
        badge(g, AlcPuppets.keyOf(n, s), x + 12 + f.stringWidth(s.label), y);
        if (n.t.wires) {
            socket(g, n.x, y, AlcPuppet.SIGNAL, wired, near(n));
        }
    }

    private void flag(Graphics2D g, AlcPuppet.Node n, double y, String name, boolean on, String key) {
        g.setColor(on ? AlcTheme.GOLD : AlcTheme.LACQUER);
        g.fill(new RoundRectangle2D.Double(n.x + 12, y - 6, 22, 12, 12, 12));
        g.setColor(on ? AlcTheme.LACQUER : AlcTheme.MUTED);
        g.fill(new Ellipse2D.Double(n.x + (on ? 24 : 14), y - 4, 8, 8));
        g.setColor(on ? AlcTheme.BONE : AlcTheme.MUTED);
        g.drawString(name, n.x + 41, (float) y + 4);
        badge(g, AlcPuppets.key(n.title() + key), n.x + 46 + g.getFontMetrics().stringWidth(name), y);
    }

    /** a knob or pad works it: M */
    private static void badge(Graphics2D g, String key, double x, double y) {
        boolean midi = AlcMidiMap.get().has(key);
        if (midi || AlcModulation.get().isModulated(key)) {
            g.setColor(midi ? AlcTheme.COPPER : AlcTheme.SEAFOAM);
            g.fill(new RoundRectangle2D.Double(x, y - 6, 13, 12, 5, 5));
            g.setColor(AlcTheme.LACQUER);
            g.drawString(midi ? "M" : "~", (float) x + 2.5f, (float) y + 4);
        }
    }
}
