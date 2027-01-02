/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.prefs.Preferences;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.Icon;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Kinseam: every node there is, in groups that roll up. Drag one onto the canvas, or onto a wire;
 * click it (or press Enter) to add it in the middle. It drops down from the Add node button (AlcNodeAdd) of the
 * Brush Lab and of Puppets; what is in it is a Stock.
 */
final class AlcNodeBrowser extends JPanel {

    /** where the nodes go */
    interface To {

        /** pointer over the canvas with this node (null: no more), in the browser list's place */
        void over(Line l, Component from, Point p);

        void drop(Line l, Component from, Point p);

        void add(Line l);
    }

    /** What a window has to add */
    abstract static class Stock {

        /** keeps what is rolled up apart from the other window's */
        final String key;

        Stock(String key) {
            this.key = key;
        }

        /** all that match these letters ("": all there is), as they stand in the list: a group's together */
        abstract List<Line> find(String letters);

        /** the best match, which Enter adds (null: none) */
        abstract Line best(String letters, List<Line> found);

        abstract String about(String group);

        /** the group's sign in the list */
        abstract void sign(Graphics2D g, String group, int x, int y);

        /** a right-click on one (null: nothing) */
        javax.swing.JPopupMenu menu(AlcNodeBrowser b, Line l) {
            return null;
        }
    }

    static final Preferences PREFS = Preferences.userRoot().node("org/alchemy/nodes");

    static final String MINE = "My groups";

    /** a line of the list: a group, what a few nodes do, a node, or one of the artist's own groups */
    static final class Line {

        final String group, sub;
        final AlcNodes.Type type;
        /** the name of one of My groups */
        final String saved;
        /** what the list says; what it is called in the window it is for; and its tip */
        final String name, id, tip;
        final Color colour;
        /** not a node: something to do (null: a node) */
        final Runnable does;

        Line(String group, String sub, String name, String id, String tip, Color colour, Runnable does) {
            this.group = group;
            this.sub = sub;
            this.name = name;
            this.id = id;
            this.tip = tip;
            this.colour = colour;
            this.does = does;
            type = null;
            saved = null;
        }

        Line(String group, String sub, AlcNodes.Type type) {
            this(group, sub, type, null);
        }

        Line(String group, String sub, AlcNodes.Type type, String saved) {
            this.group = group;
            this.sub = sub;
            this.type = type;
            this.saved = saved;
            name = type != null ? type.name : saved;
            id = type != null ? type.id : null;
            tip = type != null ? type.tip : saved != null ? "One of your groups" : null;
            colour = type != null ? AlcNodeSkin.of(type) : AlcNodeSkin.GROUP;
            does = null;
        }

        /** of what it puts in a brush (null: it puts nothing) */
        String name() {
            return name;
        }
    }

    final JTextField seek = new JTextField();
    final DefaultListModel<Line> model = new DefaultListModel<Line>();
    final JList<Line> list = new JList<Line>(model);
    private final Set<String> shut = new HashSet<String>();
    private final To to;
    private final Stock stock;
    /** a node is being carried out of the list; one was added, or the list is done with */
    Runnable onCarry, onDone;
    private Line carried;
    private Point from;
    private boolean moved;
    /** ...and is on its way to the canvas */
    private boolean out;

    AlcNodeBrowser(To to) {
        this(to, new Lab());
    }

    AlcNodeBrowser(To to, Stock stock) {
        super(new BorderLayout(0, 6));
        this.to = to;
        this.stock = stock;
        for (Line l : stock.find("")) {
            if (PREFS.getBoolean("shut." + stock.key + l.group, false)) {
                shut.add(l.group);
            }
        }
        seek.setToolTipText("Search nodes by name, or by what they do");
        seek.getAccessibleContext().setAccessibleName("Search nodes");
        JPanel top = new JPanel(new BorderLayout(0, 2));
        top.add(new JLabel("Search nodes"), BorderLayout.NORTH);
        top.add(seek, BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCellRenderer(new Look());
        list.getAccessibleContext().setAccessibleName("Nodes");
        JScrollPane sp = new JScrollPane(list);
        sp.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        add(sp, BorderLayout.CENTER);
        seek.getDocument().addDocumentListener(new DocumentListener() {

            public void insertUpdate(DocumentEvent e) {
                fill();
            }

            public void removeUpdate(DocumentEvent e) {
                fill();
            }

            public void changedUpdate(DocumentEvent e) {
            }
        });
        KeyAdapter keys = new KeyAdapter() {

            @Override
            public void keyPressed(KeyEvent e) {
                int k = e.getKeyCode();
                if (k == KeyEvent.VK_ENTER) {
                    Line l = list.getSelectedValue();
                    if (l == null || l.name() == null && e.getSource() == seek) {
                        l = firstNode();
                    }
                    choose(l);
                    e.consume();
                } else if (e.getSource() == seek && (k == KeyEvent.VK_DOWN || k == KeyEvent.VK_UP)) {
                    int i = Math.max(0, Math.min(model.size() - 1, list.getSelectedIndex() + (k == KeyEvent.VK_DOWN ? 1 : -1)));
                    list.setSelectedIndex(i);
                    list.ensureIndexIsVisible(i);
                    e.consume();
                } else if (e.getSource() == list && (k == KeyEvent.VK_LEFT || k == KeyEvent.VK_RIGHT) && list.getSelectedValue() != null) {
                    roll(list.getSelectedValue().group, k == KeyEvent.VK_LEFT);
                    e.consume();
                } else if (k == KeyEvent.VK_ESCAPE && seek.getText().length() > 0) {
                    seek.setText("");
                    e.consume();
                } else if (k == KeyEvent.VK_ESCAPE) {
                    done();
                    e.consume();
                }
            }
        };
        seek.addKeyListener(keys);
        list.addKeyListener(keys);
        MouseAdapter mouse = new MouseAdapter() {

            @Override
            public void mousePressed(MouseEvent e) {
                Line l = at(e.getPoint());
                carried = SwingUtilities.isLeftMouseButton(e) && l != null && l.name() != null ? l : null;
                javax.swing.JPopupMenu m = SwingUtilities.isRightMouseButton(e) && l != null && l.name() != null ? menu(l) : null;
                if (m != null) {
                    list.setSelectedValue(l, false);
                    m.show(list, e.getX(), e.getY());
                }
                from = e.getPoint();
                moved = out = false;
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (carried != null && (moved || from.distance(e.getPoint()) > 8)) {
                    moved = true;
                    if (!out && carried.does == null) {
                        out = true;
                        if (onCarry != null) {
                            onCarry.run();   // the list makes way for the canvas under it
                        }
                    }
                    if (out) {
                        AlcNodeBrowser.this.to.over(carried, list, e.getPoint());
                    }
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                Line t = carried;
                carried = null;
                if (t != null && out) {
                    out = false;
                    AlcNodeBrowser.this.to.drop(t, list, e.getPoint());
                    done();
                } else if (SwingUtilities.isLeftMouseButton(e) && at(e.getPoint()) != null && from != null && from.distance(e.getPoint()) <= 8) {
                    choose(at(e.getPoint()));
                }
            }
        };
        list.addMouseListener(mouse);
        list.addMouseMotionListener(mouse);
        fill();
    }

    /** give up a drag (the window closed) */
    void cancel() {
        carried = null;
        out = false;
        to.over(null, list, new Point());
    }

    private Line firstNode() {
        for (int i = 0; i < model.size(); i++) {
            if (model.get(i).name() != null) {
                return model.get(i);
            }
        }
        return null;
    }

    private Line at(Point p) {
        int i = list.locationToIndex(p);
        return i >= 0 && list.getCellBounds(i, i).contains(p) ? model.get(i) : null;
    }

    private void done() {
        if (onDone != null) {
            onDone.run();
        }
    }

    private void choose(Line l) {
        if (l != null && l.name() != null) {
            done();
            if (l.does != null) {
                l.does.run();
            } else {
                to.add(l);
            }
        } else if (l != null && l.sub == null) {
            roll(l.group, !shut.contains(l.group));
        }
    }

    /** a group was saved or deleted */
    void saved() {
        fill();
    }

    javax.swing.JPopupMenu menu(Line l) {
        return stock.menu(this, l);
    }

    void roll(String group, boolean up) {
        if (seek.getText().trim().length() == 0 && (up ? shut.add(group) : shut.remove(group))) {
            PREFS.putBoolean("shut." + stock.key + group, up);
            fill();
            for (int i = 0; i < model.size(); i++) {
                if (model.get(i).group.equals(group)) {
                    list.setSelectedIndex(i);
                    break;
                }
            }
        }
    }

    private void fill() {
        String want = seek.getText().trim();
        List<Line> found = stock.find(want);
        model.clear();
        String group = null, sub = "";
        for (Line l : found) {
            if (!l.group.equals(group)) {
                group = l.group;
                sub = "";
                model.addElement(new Line(group, null, null));
            }
            if (want.length() == 0 && shut.contains(group)) {
                continue;
            }
            if (l.name() != null && l.sub.length() > 0 && !l.sub.equals(sub)) {
                model.addElement(new Line(group, l.sub, null));
            }
            sub = l.sub;
            model.addElement(l);
        }
        if (model.isEmpty()) {
            model.addElement(new Line("", "No node matches. Try fewer letters.", null));
        } else if (want.length() > 0) {
            Line best = stock.best(want, found);
            if (best != null) {
                list.setSelectedValue(best, true);   // Enter adds it
            }
        }
    }

    private static boolean starts(String s, String with) {
        return s.toLowerCase(Locale.ROOT).startsWith(with.toLowerCase(Locale.ROOT));
    }

    private static boolean has(String s, String part) {
        return s.toLowerCase(Locale.ROOT).contains(part.toLowerCase(Locale.ROOT));
    }

    /** The Brush Lab's: every type of node but the Brush, then the artist's own groups */
    static final class Lab extends Stock {

        Lab() {
            super("");
        }

        List<Line> find(String letters) {
            List<Line> l = new ArrayList<Line>();
            List<AlcNodes.Type> found = AlcNodeFinder.search(AlcNodes.all(), letters);
            for (String g : AlcNodes.GROUPS) {
                Map<String, List<Line>> subs = new LinkedHashMap<String, List<Line>>();
                for (AlcNodes.Type t : AlcNodes.all()) {
                    if (t.group.equals(g) && found.contains(t)) {
                        if (!subs.containsKey(t.sub)) {
                            subs.put(t.sub, new ArrayList<Line>());
                        }
                        subs.get(t.sub).add(new Line(g, t.sub, t));
                    }
                }
                for (List<Line> q : subs.values()) {
                    l.addAll(q);
                }
            }
            boolean any = false;
            for (String s : AlcNodeGroups.names()) {
                if (has(s, letters)) {
                    l.add(new Line(MINE, "", null, s));
                    any = true;
                }
            }
            if (!any && letters.length() == 0) {
                l.add(new Line(MINE, "Select nodes, press Ctrl+G, then Save group", null));
            }
            return l;
        }

        Line best(String letters, List<Line> found) {
            Line mine = null, type = null;
            List<AlcNodes.Type> all = AlcNodeFinder.search(AlcNodes.all(), letters);
            for (Line l : found) {
                mine = mine == null && l.saved != null ? l : mine;
                type = type == null && l.type != null && l.type == all.get(0) ? l : type;
            }
            return type == null || mine != null && starts(mine.name, letters) && !starts(type.name, letters) ? mine : type;
        }

        /** The menu of one of My groups. Undo doesn't bring a deleted one back, so it takes a second click */
        @Override
        javax.swing.JPopupMenu menu(final AlcNodeBrowser b, final Line l) {
            if (l.saved == null) {
                return null;
            }
            javax.swing.JPopupMenu m = new javax.swing.JPopupMenu();
            javax.swing.JMenuItem put = new javax.swing.JMenuItem("Add to the brush"), gone = new javax.swing.JMenuItem("Yes, delete " + l.saved);
            put.addActionListener(new java.awt.event.ActionListener() {

                public void actionPerformed(java.awt.event.ActionEvent e) {
                    b.choose(l);
                }
            });
            gone.setToolTipText("Brushes that use it keep theirs");
            gone.addActionListener(new java.awt.event.ActionListener() {

                public void actionPerformed(java.awt.event.ActionEvent e) {
                    AlcNodeGroups.delete(l.saved);
                    b.saved();
                }
            });
            javax.swing.JMenu d = new javax.swing.JMenu("Delete");
            d.add(gone);
            m.add(put);
            m.add(d);
            return m;
        }

        String about(String group) {
            if (MINE.equals(group)) {
                return "Groups you saved. Each use is a copy: changing one changes no other brush";
            }
            switch (AlcNodeSkin.kind(group)) {
                case SIGNAL:
                    return "A number that moves. Goes into any setting";
                case PATH:
                    return "Lines to follow";
                case POINTS:
                    return "Places to put marks";
                case MARKS:
                    return "Finished vector shapes";
                case COLOUR:
                    return "What marks are painted with. Goes into a Layer or another colour node";
                default:
                    return "Goes only into the Brush";
            }
        }

        void sign(Graphics2D g2, String group, int x, int y) {
            if (MINE.equals(group)) {
                g2.setColor(AlcNodeSkin.GROUP);
                g2.fillRoundRect(x - 5, y - 5, 10, 8, 3, 3);
                g2.drawRoundRect(x - 3, y - 3, 10, 8, 3, 3);
                return;
            }
            AlcNodes.Kind k = AlcNodeSkin.kind(group);
            AlcNodeSkin.socket(g2, k, x, y, 11, AlcNodeSkin.of(k));
        }
    }

    /** The Puppets window's: signals, what is done to them, joints, and ways to make a part */
    static final class Puppet extends Stock {

        static final String SIGNALS = "Signals", CHANGE = "Change a signal", JOINTS = "Joints", PARTS = "Parts";
        private final List<Line> all = new ArrayList<Line>();

        Puppet(Runnable draw, Runnable bring) {
            super("puppets.");
            for (String s : AlcPuppetRig.SIGNALS) {
                String sub = "Music";
                for (AlcNodes.Type t : AlcNodes.all()) {
                    sub = t.name.equals(s) && t.group.equals("Signals") ? t.sub : sub;
                }
                all.add(new Line(SIGNALS, sub, s, "signal", AlcPuppetRig.describe(s), AlcNodeSkin.SIGNAL, null));
            }
            for (AlcPuppet.Type t : AlcPuppet.byGroup()) {
                if (!t.id.equals("signal") && !t.id.equals(AlcPuppet.PART)) {
                    boolean joint = t.id.equals(AlcPuppet.JOINT);
                    all.add(new Line(joint ? JOINTS : CHANGE, t.sub, t.name, t.id, t.tip, joint ? AlcNodeSkin.PATH : AlcNodeSkin.SIGNAL, null));
                }
            }
            all.add(new Line(PARTS, "", "Draw a part", "draw", "Draw it on the canvas: a loop is a shape, an open line a limb", AlcNodeSkin.POINTS, draw));
            all.add(new Line(PARTS, "", "Import SVG...", "import", "Bring in your own pieces: every shape or group a part, or the whole file as one part", AlcNodeSkin.POINTS, bring));
        }

        List<Line> find(String letters) {
            List<Line> l = new ArrayList<Line>();
            for (Line q : all) {
                if (has(q.name, letters) || has(q.tip, letters) || has(q.group, letters) || has(q.sub, letters)) {
                    l.add(q);
                }
            }
            return l;
        }

        Line best(String letters, List<Line> found) {
            for (Line l : found) {
                if (starts(l.name, letters)) {
                    return l;
                }
            }
            for (Line l : found) {
                if (has(l.name, letters)) {
                    return l;
                }
            }
            return found.isEmpty() ? null : found.get(0);
        }

        String about(String group) {
            return SIGNALS.equals(group) ? "A number that moves. Plug it into any setting of a part or a joint" : CHANGE.equals(group) ? "Goes between a signal and a setting"
                    : JOINTS.equals(group) ? "Hangs parts on another part" : "A piece of the puppet to draw on";
        }

        void sign(Graphics2D g, String group, int x, int y) {
            AlcNodes.Kind k = JOINTS.equals(group) ? AlcNodes.Kind.PATH : PARTS.equals(group) ? AlcNodes.Kind.POINTS : AlcNodes.Kind.SIGNAL;
            AlcNodeSkin.socket(g, k, x, y, 11, AlcNodeSkin.of(k));
        }
    }

    private final class Look extends DefaultListCellRenderer {

        @Override
        public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean sel, boolean focus) {
            JLabel c = (JLabel) super.getListCellRendererComponent(l, v, i, sel, focus);
            Line n = (Line) v;
            boolean head = n.sub == null;
            boolean item = n.name() != null;
            c.setText(head ? n.group : item ? n.name() : n.sub);
            c.setFont(head ? AlcNodeSkin.BOLD : item ? AlcNodeSkin.TEXT : AlcNodeSkin.SMALL);
            c.setIcon(head ? new Head(n.group) : item ? new Bar(n.colour) : null);
            c.setIconTextGap(7);
            if (!item && !head && !sel) {
                c.setForeground(AlcTheme.textDim());
            }
            c.setBorder(BorderFactory.createEmptyBorder(head ? 7 : item ? 4 : 5, head ? 4 : item ? 12 : 8, item ? 4 : 3, 4));
            c.setToolTipText("<html><div style='width:220px'>" + (head ? stock.about(n.group) : !item ? n.sub : n.does != null ? n.tip
                    : n.tip + "<br><br>Drag it onto the canvas" + (n.saved != null ? ", or click to add a copy" : " or a wire, or click to add it"))
                    + "</div></html>");
            return c;
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(60, super.getPreferredSize().height);
        }
    }

    /** a group's arrow and socket shape */
    private final class Head implements Icon {

        private final String group;

        Head(String group) {
            this.group = group;
        }

        public void paintIcon(Component on, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            boolean up = shut.contains(group) && seek.getText().trim().length() == 0;
            g2.setColor(AlcTheme.textDim());
            java.awt.Polygon p = up ? new java.awt.Polygon(new int[]{x + 2, x + 7, x + 2}, new int[]{y + 4, y + 8, y + 12}, 3)
                    : new java.awt.Polygon(new int[]{x, x + 9, x + 4}, new int[]{y + 5, y + 5, y + 11}, 3);
            g2.fill(p);
            stock.sign(g2, group, x + 20, y + 8);
            g2.dispose();
        }

        public int getIconWidth() {
            return 28;
        }

        public int getIconHeight() {
            return 16;
        }
    }

    private static final class Bar implements Icon {

        private final Color c;

        Bar(Color c) {
            this.c = c;
        }

        public void paintIcon(Component on, Graphics g, int x, int y) {
            g.setColor(c);
            g.fillRect(x, y, 4, 14);
        }

        public int getIconWidth() {
            return 4;
        }

        public int getIconHeight() {
            return 14;
        }
    }
}
