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
 * click it (or press Enter) to add it in the middle.
 */
final class AlcNodeBrowser extends JPanel {

    /** where the nodes go */
    interface To {

        /** pointer over the canvas with this node (null: no more), in the browser list's place */
        void over(AlcNodes.Type t, Component from, Point p);

        void drop(AlcNodes.Type t, Component from, Point p);

        void add(AlcNodes.Type t);
    }

    static final Preferences PREFS = Preferences.userRoot().node("org/alchemy/nodes");

    /** a line of the list: a group, what a few nodes do, or a node */
    static final class Line {

        final String group, sub;
        final AlcNodes.Type type;

        Line(String group, String sub, AlcNodes.Type type) {
            this.group = group;
            this.sub = sub;
            this.type = type;
        }
    }

    final JTextField seek = new JTextField();
    final DefaultListModel<Line> model = new DefaultListModel<Line>();
    final JList<Line> list = new JList<Line>(model);
    private final Set<String> shut = new HashSet<String>();
    private final To to;
    private AlcNodes.Type carried;
    private Point from;
    private boolean moved;

    AlcNodeBrowser(To to) {
        super(new BorderLayout(0, 6));
        this.to = to;
        for (String g : AlcNodes.GROUPS) {
            if (PREFS.getBoolean("shut." + g, false)) {
                shut.add(g);
            }
        }
        seek.setToolTipText("Search nodes by name, or by what they do");
        seek.getAccessibleContext().setAccessibleName("Search the node browser");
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
                    if (l == null || l.type == null && e.getSource() == seek) {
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
                }
            }
        };
        seek.addKeyListener(keys);
        list.addKeyListener(keys);
        MouseAdapter mouse = new MouseAdapter() {

            @Override
            public void mousePressed(MouseEvent e) {
                Line l = at(e.getPoint());
                carried = SwingUtilities.isLeftMouseButton(e) && l != null ? l.type : null;
                from = e.getPoint();
                moved = false;
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (carried != null && (moved || from.distance(e.getPoint()) > 6)) {
                    moved = true;
                    AlcNodeBrowser.this.to.over(carried, list, e.getPoint());
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                AlcNodes.Type t = carried;
                carried = null;
                if (t != null && moved) {
                    AlcNodeBrowser.this.to.drop(t, list, e.getPoint());
                } else if (SwingUtilities.isLeftMouseButton(e) && at(e.getPoint()) != null && from != null && from.distance(e.getPoint()) <= 6) {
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
        to.over(null, list, new Point());
    }

    private Line firstNode() {
        for (int i = 0; i < model.size(); i++) {
            if (model.get(i).type != null) {
                return model.get(i);
            }
        }
        return null;
    }

    private Line at(Point p) {
        int i = list.locationToIndex(p);
        return i >= 0 && list.getCellBounds(i, i).contains(p) ? model.get(i) : null;
    }

    private void choose(Line l) {
        if (l != null && l.type != null) {
            to.add(l.type);
        } else if (l != null && l.sub == null) {
            roll(l.group, !shut.contains(l.group));
        }
    }

    void roll(String group, boolean up) {
        if (seek.getText().trim().length() == 0 && (up ? shut.add(group) : shut.remove(group))) {
            PREFS.putBoolean("shut." + group, up);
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
        boolean all = seek.getText().trim().length() == 0;
        List<AlcNodes.Type> found = AlcNodeFinder.search(AlcNodes.all(), seek.getText());
        model.clear();
        for (String g : AlcNodes.GROUPS) {
            Map<String, List<AlcNodes.Type>> subs = new LinkedHashMap<String, List<AlcNodes.Type>>();
            for (AlcNodes.Type t : AlcNodes.all()) {
                if (t.group.equals(g) && found.contains(t)) {
                    if (!subs.containsKey(t.sub)) {
                        subs.put(t.sub, new ArrayList<AlcNodes.Type>());
                    }
                    subs.get(t.sub).add(t);
                }
            }
            if (subs.isEmpty()) {
                continue;
            }
            model.addElement(new Line(g, null, null));
            if (all && shut.contains(g)) {
                continue;
            }
            for (Map.Entry<String, List<AlcNodes.Type>> e : subs.entrySet()) {
                model.addElement(new Line(g, e.getKey(), null));
                for (AlcNodes.Type t : e.getValue()) {
                    model.addElement(new Line(g, e.getKey(), t));
                }
            }
        }
        if (model.isEmpty()) {
            model.addElement(new Line("", "No node matches. Try fewer letters.", null));
        } else if (!all) {
            for (int i = 0; i < model.size(); i++) {
                if (model.get(i).type == found.get(0)) {
                    list.setSelectedIndex(i);   // the best match is what Enter adds
                    list.ensureIndexIsVisible(i);
                }
            }
        }
    }

    private static String about(String group) {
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

    private final class Look extends DefaultListCellRenderer {

        @Override
        public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean sel, boolean focus) {
            JLabel c = (JLabel) super.getListCellRendererComponent(l, v, i, sel, focus);
            Line n = (Line) v;
            boolean head = n.sub == null;
            c.setText(head ? n.group : n.type != null ? n.type.name : n.sub);
            c.setFont(head ? AlcNodeSkin.BOLD : n.type != null ? AlcNodeSkin.TEXT : AlcNodeSkin.SMALL);
            c.setIcon(head ? new Head(n.group) : n.type != null ? new Bar(AlcNodeSkin.of(n.type)) : null);
            c.setIconTextGap(7);
            if (n.type == null && !head && !sel) {
                c.setForeground(AlcTheme.textDim());
            }
            c.setBorder(BorderFactory.createEmptyBorder(head ? 7 : n.type != null ? 4 : 5, head ? 4 : n.type != null ? 12 : 8, n.type != null ? 4 : 3, 4));
            c.setToolTipText("<html><div style='width:220px'>" + (head ? about(n.group) : n.type != null ? n.type.tip + "<br><br>Drag it onto the canvas or a wire, or click to add it" : n.sub)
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
            AlcNodes.Kind k = AlcNodeSkin.kind(group);
            AlcNodeSkin.socket(g2, k, x + 20, y + 8, 11, AlcNodeSkin.of(k));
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
