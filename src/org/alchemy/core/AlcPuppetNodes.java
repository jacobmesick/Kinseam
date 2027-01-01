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
    /** the nodes selected, the one touched last at the end */
    private final java.util.LinkedHashSet<Integer> picked = new java.util.LinkedHashSet<Integer>();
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
    private Point from, pressed, mouse;
    /** the pointer has gone far enough from where it was pressed to mean it */
    private boolean moved;
    /** the view goes along with the pointer; a box is drawn round nodes; that box switches what it holds on and off */
    private boolean panning, boxing, switching;
    /** the space bar is down: a drag moves the view */
    private boolean space;
    /** what the box holds */
    private java.util.Collection<Integer> boxed = java.util.Collections.emptyList();
    /** the nodes being carried: where they were ({x, y as set, y as shown}) */
    private final java.util.Map<Integer, float[]> carried = new java.util.LinkedHashMap<Integer, float[]>();
    private double atX, atY;
    /** the wire being drawn was taken off here */
    private AlcPuppet.Wire taken;
    /** copied nodes, for this puppet or another */
    private static AlcPuppet clip;
    /** a row of arrow keys is one step to undo */
    private static final Object NUDGE = new Object();
    private final javax.swing.JButton out = button("\u2212", "Zoom out"), in = button("+", "Zoom in"), all = button("Fit", "Show the whole puppet (F)");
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
                mouse = e.getPoint();
                Hit was = over;
                over = hit(e.getX(), e.getY());
                if (!space) {
                    setCursor(java.awt.Cursor.getPredefinedCursor(over == null || over.what.equals("head") || over.what.equals("body") ? java.awt.Cursor.DEFAULT_CURSOR
                            : over.what.equals("in") || over.what.equals("out") ? java.awt.Cursor.CROSSHAIR_CURSOR : java.awt.Cursor.HAND_CURSOR));
                }
                String key = pointed(over);
                if (onPoint != null && key != null && !(was != null && was.n == over.n && key.equals(pointed(was)))) {
                    onPoint.at(over.n, key);
                }
            }

            @Override
            public void mouseExited(MouseEvent e) {
                over = null;
                mouse = null;
            }

            @Override
            public void mouseWheelMoved(MouseWheelEvent e) {
                Hit h = from == null ? hit(e.getX(), e.getY()) : null;
                // only the selected node's sliders take the wheel, so zooming never changes a puppet
                if (h != null && h.what.equals("slider") && one() == h.n && !e.isControlDown()) {
                    AlcPuppet.Setting s = h.n.t.setting(h.key);
                    int by = (int) Math.round(-e.getPreciseWheelRotation());
                    u.set(h.n, s, s.clamp(h.n.get(s.key) + (by == 0 ? e.getPreciseWheelRotation() < 0 ? 1 : -1 : by) * s.step()));
                } else if (held == null) {
                    zoom(Math.pow(1.12, -e.getPreciseWheelRotation()), e.getX(), e.getY());
                }
            }
        };
        addMouseListener(m);
        addMouseMotionListener(m);
        addMouseWheelListener(m);
        setFocusTraversalKeysEnabled(false);   // Tab goes from node to node
        addKeyListener(new Keys());
        addFocusListener(new java.awt.event.FocusAdapter() {

            @Override
            public void focusLost(java.awt.event.FocusEvent e) {
                space(false);
            }
        });
        out.addActionListener(e -> zoom(1 / 1.25, getWidth() / 2.0, getHeight() / 2.0));
        in.addActionListener(e -> zoom(1.25, getWidth() / 2.0, getHeight() / 2.0));
        all.addActionListener(e -> fit());
        add(out);
        add(in);
        add(all);
    }

    private static javax.swing.JButton button(String text, String tip) {
        javax.swing.JButton b = new javax.swing.JButton(text);
        b.setToolTipText(tip);
        b.getAccessibleContext().setAccessibleName(tip);
        b.setFocusable(false);
        b.setMargin(new java.awt.Insets(2, 4, 2, 4));
        return b;
    }

    @Override
    public void doLayout() {
        int h = 28, x = getWidth() - 10, y = getHeight() - 10 - h;
        for (javax.swing.JButton b : new javax.swing.JButton[]{all, in, out}) {
            int w = Math.max(32, b.getPreferredSize().width);
            b.setBounds(x -= w, y, w, h);
            x -= 6;
        }
    }

    private void space(boolean down) {
        if (space != down) {
            space = down;
            setCursor(java.awt.Cursor.getPredefinedCursor(down ? java.awt.Cursor.MOVE_CURSOR : java.awt.Cursor.DEFAULT_CURSOR));
        }
    }

    /** The Brush Lab's keys, as far as there is something here for them to do. The others are Kinseam's */
    private final class Keys extends KeyAdapter {

        @Override
        public void keyReleased(KeyEvent e) {
            if (e.getKeyCode() == KeyEvent.VK_SPACE) {
                space(false);
                e.consume();
            }
        }

        @Override
        public void keyPressed(KeyEvent e) {
            int k = e.getKeyCode();
            boolean ctrl = e.isControlDown() || e.isMetaDown(), shift = e.isShiftDown();
            boolean arrow = k == KeyEvent.VK_LEFT || k == KeyEvent.VK_RIGHT || k == KeyEvent.VK_UP || k == KeyEvent.VK_DOWN;
            if (from != null) {   // in the middle of a drag
                e.consume();
                if (k == KeyEvent.VK_ESCAPE) {
                    cancel();
                }
                return;
            }
            if (ctrl && k == KeyEvent.VK_Z && !shift) {
                AlcHistory.undo();
            } else if (ctrl && (k == KeyEvent.VK_Y || k == KeyEvent.VK_Z)) {
                AlcHistory.redo();
            } else if (ctrl && k == KeyEvent.VK_A) {
                selectAll();
            } else if (ctrl && k == KeyEvent.VK_C) {
                copy();
            } else if (ctrl && k == KeyEvent.VK_X) {
                cut();
            } else if (ctrl && k == KeyEvent.VK_V) {
                paste(mouse);
            } else if (ctrl && k == KeyEvent.VK_D) {
                duplicate();
            } else if (k == KeyEvent.VK_TAB && !ctrl) {
                tab(shift ? -1 : 1);
            } else if (k == KeyEvent.VK_ESCAPE) {
                select(-1);
            } else if (k == KeyEvent.VK_SPACE && !ctrl) {
                space(true);
            } else if (k == KeyEvent.VK_F && !ctrl) {
                fit();
            } else if (k == KeyEvent.VK_DELETE || k == KeyEvent.VK_BACK_SPACE) {
                delete();
            } else if (arrow && !ctrl) {
                int by = shift ? 1 : 10;
                nudge(k == KeyEvent.VK_LEFT ? -by : k == KeyEvent.VK_RIGHT ? by : 0, k == KeyEvent.VK_UP ? -by : k == KeyEvent.VK_DOWN ? by : 0);
            } else {
                return;
            }
            e.consume();
        }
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

    /** The one node selected, or null: none is, or several are */
    AlcPuppet.Node one() {
        return picked().size() == 1 ? u.puppet().node(picked.iterator().next().intValue()) : null;
    }

    /** All that are selected and still there (Undo may have taken some) */
    java.util.Set<Integer> picked() {
        for (java.util.Iterator<Integer> i = picked.iterator(); i.hasNext();) {
            if (u.puppet().node(i.next().intValue()) == null) {
                i.remove();
            }
        }
        return picked;
    }

    void select(int id) {
        pick(java.util.Collections.singleton(Integer.valueOf(id)));
    }

    /** Select these and no others */
    void pick(java.util.Collection<Integer> ids) {
        List<Integer> l = new java.util.ArrayList<Integer>(ids);
        picked.clear();
        picked.addAll(l);
        wire = null;
        AlcPuppet.Node n = one();
        n = n != null && n.isPart() ? n : null;
        chosen = n == null ? null : n.uid;
        u.choose(n);
        repaint();
        if (onSelect != null) {
            onSelect.run();
        }
    }

    /** What is selected, with these switched: in if they weren't, out if they were */
    private java.util.Collection<Integer> switched(java.util.Collection<Integer> ids) {
        java.util.Set<Integer> l = new java.util.LinkedHashSet<Integer>(picked());
        for (Integer i : ids) {
            if (!l.remove(i)) {
                l.add(i);
            }
        }
        return l;
    }

    void selectAll() {
        List<Integer> l = new java.util.ArrayList<Integer>();
        for (AlcPuppet.Node n : u.puppet().nodes) {
            l.add(Integer.valueOf(n.id));
        }
        pick(l);
    }

    /** The next node (or the one before), and after the last one out of the canvas */
    private void tab(int by) {
        List<AlcPuppet.Node> l = u.puppet().nodes;
        int at = by > 0 ? -1 : l.size();
        for (int i = 0; i < l.size(); i++) {
            at = picked().contains(Integer.valueOf(l.get(i).id)) ? i : at;
        }
        at += by;
        if (at < 0 || at >= l.size()) {
            select(-1);
            if (by > 0) {
                transferFocus();
            } else {
                transferFocusBackward();
            }
        } else {
            select(l.get(at).id);
            show(l.get(at));
        }
    }

    /** Move the view no further than it takes to see it */
    private void show(AlcPuppet.Node n) {
        u.puppet().place();
        double x = n.x * zoom + panX, y = n.at * zoom + panY, r = x + WIDE * zoom, b = y + n.high * zoom;
        panX += x < 8 ? 8 - x : Math.min(0, getWidth() - 8 - r);
        panY += y < 8 ? 8 - y : Math.min(0, getHeight() - 8 - b);
        repaint();
    }

    /** The nodes this box touches, drawn from one point of the component to another */
    private java.util.Collection<Integer> touched(Point a, Point b) {
        Rectangle2D r = new Rectangle2D.Double(Math.min(wx(a.x), wx(b.x)), Math.min(wy(a.y), wy(b.y)), Math.abs(a.x - b.x) / zoom + 0.01, Math.abs(a.y - b.y) / zoom + 0.01);
        List<Integer> l = new java.util.ArrayList<Integer>();
        u.puppet().place();
        for (AlcPuppet.Node n : u.puppet().nodes) {
            if (r.intersects(n.x, n.at, WIDE, n.high)) {
                l.add(Integer.valueOf(n.id));
            }
        }
        return l;
    }

    // ---------------------------------------------------------------- copies

    private static String many(int n) {
        return n == 1 ? "1 node" : n + " nodes";
    }

    /** False: nothing is selected */
    boolean copy() {
        if (picked().isEmpty()) {
            say("Select a node first.");
            return false;
        }
        clip = u.snap().some(picked);
        say(many(clip.nodes.size()) + " copied.");
        return true;
    }

    void cut() {
        if (copy()) {
            remove(picked);
        }
    }

    /** Put the copied nodes here (null, or outside: in the middle of what is in view) */
    void paste(Point p) {
        if (clip == null) {
            say("Nothing was copied here yet.");
            return;
        }
        boolean here = p != null && contains(p);
        put("Paste ", clip, wx(here ? p.x : getWidth() / 2), wy(here ? p.y : getHeight() / 2));
    }

    void duplicate() {
        if (picked().isEmpty()) {
            say("Select a node first.");
            return;
        }
        AlcPuppet q = u.snap().some(picked);
        float[] c = corner(q);
        put("Duplicate ", q, c[0] + 30, c[1] + 40);
    }

    private static float[] corner(AlcPuppet q) {
        float[] c = {Float.MAX_VALUE, Float.MAX_VALUE};
        for (AlcPuppet.Node n : q.nodes) {
            c[0] = Math.min(c[0], n.x);
            c[1] = Math.min(c[1], n.y);
        }
        return c;
    }

    private void put(String what, AlcPuppet of, double x, double y) {
        final AlcPuppet p = u.puppet();
        List<Integer> all = new java.util.ArrayList<Integer>();
        for (AlcPuppet.Node n : of.nodes) {
            all.add(Integer.valueOf(n.id));
        }
        final AlcPuppet q = of.some(all);   // its parts are new ones each time
        if (p.nodes.size() + q.nodes.size() > AlcPuppet.MAX_NODES) {
            say("A puppet can have " + AlcPuppet.MAX_NODES + " nodes.");
            return;
        }
        float[] c = corner(q);
        float dx = (float) AlcNodeSkin.snap(x, false) - c[0], dy = (float) AlcNodeSkin.snap(y, false) - c[1];
        for (int i = 0; i < p.nodes.size(); i++) {
            if (Math.abs(p.nodes.get(i).x - c[0] - dx) < 10 && Math.abs(p.nodes.get(i).y - c[1] - dy) < 10) {
                dx += 30;   // twice in one place: beside the first
                dy += 30;
                i = -1;
            }
        }
        for (AlcPuppet.Node n : q.nodes) {
            n.x += dx;
            n.y += dy;
        }
        final int had = p.nodes.size();
        u.edit(what + many(q.nodes.size()), null, new Runnable() {

            public void run() {
                p.merge(q);
            }
        });
        List<Integer> l = new java.util.ArrayList<Integer>();
        for (AlcPuppet.Node n : p.nodes.subList(had, p.nodes.size())) {
            l.add(Integer.valueOf(n.id));
        }
        pick(l);
    }

    private void nudge(final int dx, final int dy) {
        final List<AlcPuppet.Node> l = new java.util.ArrayList<AlcPuppet.Node>();
        for (Integer i : picked()) {
            l.add(u.puppet().node(i.intValue()));
        }
        if (l.isEmpty()) {
            return;
        }
        u.puppet().place();
        final boolean alone = l.size() == 1 && dy > 0;
        u.edit(l.size() == 1 ? "Move " + l.get(0).title() : "Move " + many(l.size()), NUDGE, new Runnable() {

            public void run() {
                for (AlcPuppet.Node n : l) {
                    n.x += dx;
                    n.y = (alone ? n.at : n.y) + dy;   // one that was pushed down goes on from where it is seen
                }
            }
        });
        show(l.get(l.size() - 1));
    }

    /** A part was chosen in the layers or with the pen: it is the one selected here too */
    void follow() {
        AlcPuppet.Node c = u.chosen();
        String now = c == null ? null : c.uid;
        if (now == null ? chosen != null : !now.equals(chosen)) {
            chosen = now;
            if (c != null) {
                picked.clear();
                picked.add(Integer.valueOf(c.id));
            } else if (one() != null && one().isPart()) {
                picked.clear();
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
            } else if (h.what.equals("slider") && x < n.x + 10 && AlcPuppet.kind(n, h.key) != null) {
                h.what = "in";
            } else if (h.what.equals("slider") && n.t.setting(h.key).choices != null) {
                h.what = "choice";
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
        if (from != null) {
            cancel();   // another button during a drag gives it up
            return;
        }
        from = pressed = e.getPoint();
        moved = false;
        taken = null;
        held = hit(e.getX(), e.getY());
        atX = wx(e.getX());
        atY = wy(e.getY());
        boolean ctrl = e.isControlDown() || e.isMetaDown();
        if (e.isPopupTrigger() || SwingUtilities.isRightMouseButton(e)) {
            Hit h = held;
            held = null;
            from = null;
            menu(h, e);
            return;
        }
        if (space || SwingUtilities.isMiddleMouseButton(e)) {
            held = null;
            panning = true;
            setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.MOVE_CURSOR));
            return;
        }
        wire = null;
        if (held == null) {
            wire = ctrl ? null : wireAt(e.getX(), e.getY());
            boxing = true;
            switching = ctrl;
            repaint();
            return;
        }
        final AlcPuppet.Node n = held.n;
        final Integer id = Integer.valueOf(n.id);
        if (ctrl) {
            pick(switched(java.util.Collections.singleton(id)));
            held = null;
            from = null;
            return;
        }
        boolean grip = held.what.equals("head") || held.what.equals("body");
        if (grip && picked().size() > 1 && picked.contains(id)) {   // it may be the start of moving them all
            picked.remove(id);
            picked.add(id);
        } else {
            select(n.id);
        }
        if (grip) {
            carried.clear();
            for (Integer i : picked()) {
                AlcPuppet.Node c = u.puppet().node(i.intValue());
                carried.put(i, new float[]{c.x, c.y, c.at});
            }
        } else if (held.what.equals("out")) {
            pulling = n;
        } else if (held.what.equals("in")) {
            // take the wire off by its end, to put it somewhere else
            final String key = held.key;
            final AlcPuppet.Node src = u.puppet().source(n, key);
            if (src != null) {
                pulling = src;
                taken = new AlcPuppet.Wire(src.id, n.id, key);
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

    /** Give up what is being dragged: all is as it was */
    private void cancel() {
        for (java.util.Map.Entry<Integer, float[]> c : carried.entrySet()) {
            AlcPuppet.Node n = u.puppet().node(c.getKey().intValue());
            if (n != null && moved) {
                n.x = c.getValue()[0];
                n.y = c.getValue()[1];
            }
        }
        if (pulling != null && taken != null) {
            final AlcPuppet p = u.puppet();
            final AlcPuppet.Node a = p.node(taken.from), b = p.node(taken.to);
            final String key = taken.in;
            if (a != null && b != null) {
                u.edit("Plug in again", null, new Runnable() {

                    public void run() {
                        p.wire(a, b, key);
                    }
                });
            }
        }
        for (AlcPuppet.Node n : letIn) {
            if (n.open) {
                more(n);
            }
        }
        letIn.clear();
        held = null;
        pulling = null;
        from = null;
        endDrag();
        repaint();
    }

    private void endDrag() {
        if (panning) {
            setCursor(java.awt.Cursor.getPredefinedCursor(space ? java.awt.Cursor.MOVE_CURSOR : java.awt.Cursor.DEFAULT_CURSOR));
        }
        panning = boxing = switching = false;
        boxed = java.util.Collections.emptyList();
        carried.clear();
        taken = null;
    }

    private void slide(MouseEvent e) {
        AlcPuppet.Setting s = held.n.t.setting(held.key);
        u.set(held.n, s, s.at((wx(e.getX()) - held.n.x - 12) / (WIDE - 24), 0.012));
    }

    private void drag(MouseEvent e) {
        if (from == null) {
            return;
        }
        if (panning) {
            panX += e.getX() - from.x;
            panY += e.getY() - from.y;
            from = e.getPoint();
        } else if (boxing) {
            if (moved || e.getPoint().distance(pressed) >= 4) {
                moved = true;
                wire = null;
                from = e.getPoint();
                boxed = touched(pressed, from);
                boxed = switching ? switched(boxed) : boxed;
            }
        } else if (held == null) {
            return;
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
                // the one held snaps, the others stay as far from it as they were; none can be dragged out of sight
                double x = wx(Math.max(0, Math.min(getWidth(), e.getX()))), y = wy(Math.max(0, Math.min(getHeight(), e.getY())));
                float[] h = carried.get(Integer.valueOf(held.n.id));
                float dx = (float) AlcNodeSkin.snap(h[0] + x - atX, e.isAltDown()) - h[0], dy = (float) AlcNodeSkin.snap(h[2] + y - atY, e.isAltDown()) - h[2];
                for (java.util.Map.Entry<Integer, float[]> c : carried.entrySet()) {
                    AlcPuppet.Node n = u.puppet().node(c.getKey().intValue());
                    if (n != null) {
                        n.x = c.getValue()[0] + dx;
                        n.y = c.getValue()[2] + dy;
                    }
                }
            }
        }
        repaint();
    }

    private void release(MouseEvent e) {
        Hit h = held;
        AlcPuppet.Node pull = pulling;
        Point was = from;
        boolean pan = panning, switches = switching;
        java.util.Collection<Integer> box = moved && boxing ? boxed : null;
        java.util.Map<Integer, float[]> load = new java.util.LinkedHashMap<Integer, float[]>(carried);
        held = null;
        pulling = null;
        from = null;
        endDrag();
        if (was == null) {
            return;
        }
        if (pan) {
            AlcTap.doubleTap(e);
            repaint();
            return;
        }
        if (box != null) {
            pick(box);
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
            if (switches) {
                return;
            }
            AlcPuppet.Wire w = wire;
            select(-1);
            wire = w;
            if (twice && wire == null) {
                addAt(null, e);
            }
        } else if (h.what.equals("slider")) {
            if (twice) {
                AlcPuppet.Setting s = h.n.t.setting(h.key);
                u.set(h.n, s, s.def);
            }
        } else if (now != null && now.n == h.n && now.what.equals(h.what) && (flag(h.what) >= 0 || h.what.equals("op") || h.what.equals("paint") || h.what.equals("more") || h.what.equals("choice"))) {
            click(h, e.getPoint());
        } else if (moved && !load.isEmpty()) {
            land(h.n, load);
        } else if (picked().size() > 1) {
            select(h.n.id);   // a click on one of several: just that one
        } else if (twice && h.what.equals("head") && !h.n.t.id.equals("signal")) {
            rename(h.n);
        }
        repaint();
    }

    /** The nodes carried stay where they are now, as one step */
    private void land(AlcPuppet.Node n, java.util.Map<Integer, float[]> load) {
        final java.util.Map<AlcPuppet.Node, float[]> to = new java.util.LinkedHashMap<AlcPuppet.Node, float[]>();
        boolean any = false;
        for (java.util.Map.Entry<Integer, float[]> c : load.entrySet()) {
            AlcPuppet.Node o = u.puppet().node(c.getKey().intValue());
            if (o != null) {
                any |= o.x != c.getValue()[0] || o.y != c.getValue()[1];
                to.put(o, new float[]{o.x, o.y});
                o.x = c.getValue()[0];
                o.y = c.getValue()[1];
            }
        }
        if (any) {
            u.edit(to.size() == 1 ? "Move " + n.title() : "Move " + many(to.size()), null, new Runnable() {

                public void run() {
                    for (java.util.Map.Entry<AlcPuppet.Node, float[]> o : to.entrySet()) {
                        o.getKey().x = o.getValue()[0];
                        o.getKey().y = o.getValue()[1];
                    }
                }
            });
        }
    }

    /** Show all its settings, or fold away the ones used less */
    private void more(AlcPuppet.Node n) {
        n.open = !n.open;
        n.touched.clear();
        repaint();
    }

    private void click(final Hit h, Point at) {
        if (h.what.equals("more")) {
            more(h.n);
        } else if (flag(h.what) >= 0) {
            u.puppet().touch(h.n, h.what);
            u.press(h.n.title() + ": " + FLAG_KEYS[flag(h.what)]);
        } else if (h.what.equals("paint")) {
            u.press("Paint on: " + h.n.title());
        } else if (h.what.equals("choice")) {
            choices(h.n, h.n.t.setting(h.key)).show(this, at.x, at.y);
        } else {
            u.edit("Math", null, new Runnable() {

                public void run() {
                    int i = java.util.Arrays.asList(AlcPuppet.OPS).indexOf(h.n.op);
                    h.n.op = AlcPuppet.OPS[(i + 1) % AlcPuppet.OPS.length];
                }
            });
        }
    }

    /** The menu of a list */
    static JPopupMenu choices(final AlcPuppet.Node n, final AlcPuppet.Setting s) {
        JPopupMenu m = new JPopupMenu();
        for (int i = 0; i < s.choices.length; i++) {
            final int to = i;
            javax.swing.JRadioButtonMenuItem c = new javax.swing.JRadioButtonMenuItem(s.say(i), n.get(s.key) == i);
            c.addActionListener(e -> {
                AlcPuppet.Node now = AlcPuppets.get().puppet().node(n.id);
                if (now != null) {
                    AlcPuppets.get().set(now, s, to);
                }
            });
            m.add(c);
        }
        return m;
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
        } else if (!picked().isEmpty()) {
            remove(picked);
        }
    }

    private void remove(java.util.Collection<Integer> ids) {
        final AlcPuppet p = u.puppet();
        final List<AlcPuppet.Node> l = new java.util.ArrayList<AlcPuppet.Node>();
        for (Integer i : ids) {
            l.add(p.node(i.intValue()));
        }
        u.edit("Remove " + (l.size() == 1 ? l.get(0).title() : many(l.size())), null, new Runnable() {

            public void run() {
                for (AlcPuppet.Node n : l) {
                    p.remove(n);
                }
            }
        });
        select(-1);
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

    /** ...with the key that does the same */
    private JMenuItem item(String name, String key, String tip, Runnable does) {
        JMenuItem i = item(name, tip, does);
        i.setAccelerator(javax.swing.KeyStroke.getKeyStroke(key));
        return i;
    }

    /** What can be done with the nodes that are selected */
    private void copies(JPopupMenu m, boolean part) {
        String strokes = part ? ". Strokes stay with the one they were drawn on" : "";
        m.add(item("Duplicate", "ctrl D", "With the wires between them" + strokes, this::duplicate));
        m.add(item("Copy", "ctrl C", "To paste here or in another puppet" + strokes, this::copy));
        m.add(item("Cut", "ctrl X", null, this::cut));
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
        java.util.Map<String, JMenu> subs = new java.util.HashMap<String, JMenu>();
        for (AlcPuppet.Type t : AlcPuppet.byGroup()) {
            boolean fits = pull == null;
            for (String[] i : t.ins) {
                fits |= pull != null && i[2].equals(pull.t.out);
            }
            if (fits && !t.id.equals("signal") && !t.id.equals(AlcPuppet.PART)) {
                if (t.sub.length() > 0 && !subs.containsKey(t.sub)) {
                    subs.put(t.sub, new JMenu(t.sub));
                    m.add(subs.get(t.sub));
                }
                JMenuItem i = adds(t.id, "", t.name, pull, x, y);
                if (t.sub.length() > 0) {
                    subs.get(t.sub).add(i);
                } else {
                    m.add(i);
                }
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
            final Point at = new Point((int) Math.round(x * zoom + panX), (int) Math.round(y * zoom + panY));
            JMenuItem paste = item("Paste", "ctrl V", clip == null ? "Nothing was copied here yet" : "The copied nodes, here", () -> paste(at));
            paste.setEnabled(clip != null);
            m.add(paste);
            m.add(item("Select all", "ctrl A", null, this::selectAll));
            m.add(item("Fit to window", "F", "Show the whole puppet", this::fit));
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
        JPopupMenu m = new JPopupMenu();
        if (picked().size() > 1 && picked.contains(Integer.valueOf(n.id))) {
            JMenuItem head = new JMenuItem(many(picked.size()));
            head.setEnabled(false);
            m.add(head);
            m.addSeparator();
            boolean part = false;
            for (Integer i : picked) {
                part |= u.puppet().node(i.intValue()).isPart();
            }
            copies(m, part);
            m.add(item("Remove", "DELETE", null, () -> remove(picked)));
            m.show(this, e.getX(), e.getY());
            return;
        }
        select(n.id);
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
        copies(m, n.isPart());
        m.add(item("Remove", "DELETE", n.isPart() ? "Its strokes stay where they were drawn" : null, () -> remove(java.util.Collections.singleton(Integer.valueOf(n.id)))));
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
            return h.n.t.setting(h.key).tip + (h.what.equals("choice") ? "" : ". Double-click: back to normal") + more;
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
        return s.choices != null && by != null ? "by " + by.title() : s.say(n.get(s.key)) + (by == null ? "" : " \u00d7 " + by.title());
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
        if (boxing && moved && from != null) {
            java.awt.Rectangle r = new java.awt.Rectangle(pressed);
            r.add(from);
            Color a = AlcTheme.accent();
            g.setColor(new Color(a.getRed(), a.getGreen(), a.getBlue(), 36));
            g.fill(r);
            g.setColor(a);
            g.setStroke(new BasicStroke(1f));
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
            g.drawRect(r.x, r.y, r.width, r.height);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        }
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
        boolean on = (boxing && moved ? boxed : picked()).contains(Integer.valueOf(n.id));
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
        if (s.choices != null) {
            choice(g, p, n, s, y);
            return;
        }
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
        if (AlcPuppet.kind(n, s.key) != null) {
            socket(g, n.x, y, AlcPuppet.SIGNAL, wired, near(n));
        }
    }

    /** a setting with a menu */
    private void choice(Graphics2D g, AlcPuppet p, AlcPuppet.Node n, AlcPuppet.Setting s, double y) {
        double x = n.x + 12, w = WIDE - 24, a = x + w - 11;
        boolean wired = p.into(n.id, s.key) != null;
        g.setColor(AlcNodeSkin.CONTROL);
        g.fill(new RoundRectangle2D.Double(x, y - 9, w, 18, 7, 7));
        FontMetrics f = g.getFontMetrics();
        String own = AlcPuppets.keyOf(n, s);
        int badge = AlcMidiMap.get().has(own) || AlcModulation.get().isModulated(own) ? 16 : 0;
        String t = cut(wired ? words(p, n, s) + ": " + s.say((int) u.rig.live(n, s.key)) : words(p, n, s), f, (int) w - 34 - f.stringWidth(s.label) - badge);
        g.setColor(AlcTheme.text());
        g.drawString(s.label, (float) x + 7, (float) y + 4);
        g.setColor(wired ? AlcNodeSkin.SIGNAL : AlcTheme.text());
        g.drawString(t, (float) (a - 8 - f.stringWidth(t)), (float) y + 4);
        g.setColor(AlcTheme.textDim());
        java.awt.geom.Path2D down = new java.awt.geom.Path2D.Double();
        down.moveTo(a - 3.5, y - 2);
        down.lineTo(a + 3.5, y - 2);
        down.lineTo(a, y + 2.5);
        down.closePath();
        g.fill(down);
        badge(g, own, x + 12 + f.stringWidth(s.label), y);
        if (AlcPuppet.kind(n, s.key) != null) {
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
