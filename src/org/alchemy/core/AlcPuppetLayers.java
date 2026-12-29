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
import java.awt.Font;
import java.awt.Graphics;
import java.awt.GridLayout;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;

/**
 * Kinseam puppets: the layers from the front (top of the list) to the back, dragged into another order, and what can be
 * done with the one chosen. Every button learns a MIDI pad, and works on the layer chosen or painted on then.
 */
final class AlcPuppetLayers extends JPanel {

    private final AlcPuppets u = AlcPuppets.get();
    private final List<String> shown = new ArrayList<String>();
    /** where a dragged layer would go: over this row (-1: none is dragged) */
    private int drop = -1;
    private final JList list = new JList() {

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (drop >= 0) {
                Rectangle r = getCellBounds(Math.min(drop, shown.size() - 1), Math.min(drop, shown.size() - 1));
                if (r != null) {
                    g.setColor(AlcTheme.GOLD);
                    g.fillRect(2, (drop < shown.size() ? r.y : r.y + r.height) - 1, getWidth() - 4, 2);
                }
            }
        }
    };
    private final List<JButton> buttons = new ArrayList<JButton>();

    AlcPuppetLayers() {
        super(new BorderLayout(0, 6));
        JLabel head = new JLabel("Layers, front to back");
        head.setToolTipText("Drag one to another place. Double-click: paint on it alone. What hangs on what stays as it is");
        add(head, BorderLayout.NORTH);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setFixedCellHeight(24);
        list.setToolTipText(head.getToolTipText());
        list.setCellRenderer(new DefaultListCellRenderer() {

            @Override
            public Component getListCellRendererComponent(JList l, Object v, int i, boolean on, boolean focus) {
                String s = (String) v;
                AlcPuppet.Node n = s.length() == 0 ? null : u.puppet().part(s);
                String t = s.length() == 0 ? "Background" : n == null ? "" : n.title();
                super.getListCellRendererComponent(l, t, i, on, false);
                boolean alone = s.equals(u.only());
                setBorder(BorderFactory.createEmptyBorder(0, 9, 0, 6));
                setFont(AlcTheme.font(alone ? Font.BOLD : Font.PLAIN, 12f));
                if (alone) {
                    setText(t + "  (painting)");
                }
                setBackground(on ? AlcTheme.box() : AlcTheme.WELL);
                setForeground(alone ? AlcTheme.GOLD : n == null ? AlcTheme.MUTED : (Color) AlcTheme.BONE);
                return this;
            }
        });
        MouseAdapter m = new MouseAdapter() {

            private int from = -1, pressedAt;
            private boolean moved;

            @Override
            public void mousePressed(MouseEvent e) {
                from = row(e);
                pressedAt = e.getY();
                moved = false;
                if (from >= 0) {
                    u.chooseLayer(shown.get(from));
                    if (e.isPopupTrigger() || SwingUtilities.isRightMouseButton(e)) {
                        AlcMidiMap.get().showMenu(AlcPuppets.key("Paint on: " + u.layerName(shown.get(from))), list, e);
                        from = -1;
                    }
                }
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (from >= 0 && (moved || Math.abs(e.getY() - pressedAt) > 6)) {
                    moved = true;
                    drop = Math.max(0, Math.min(shown.size(), Math.round(e.getY() / (float) list.getFixedCellHeight())));
                    list.repaint();
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                int to = drop, was = from;
                drop = from = -1;
                list.repaint();
                if (was >= 0 && was < shown.size() && moved && to >= 0) {
                    to = to > was ? to - 1 : to;
                    u.stackAt(shown.get(was), shown.size() - 1 - to);
                } else if (was >= 0 && was < shown.size() && AlcTap.doubleTap(e)) {
                    String s = shown.get(was);
                    u.paintOn(s.equals(u.only()) ? AlcPuppets.WHOLE : s);
                }
            }

            private int row(MouseEvent e) {
                int i = e.getY() / list.getFixedCellHeight();
                return i >= 0 && i < shown.size() ? i : -1;
            }
        };
        // the list's own mouse would choose without telling the puppet
        for (java.awt.event.MouseListener l : list.getMouseListeners()) {
            list.removeMouseListener(l);
        }
        for (java.awt.event.MouseMotionListener l : list.getMouseMotionListeners()) {
            list.removeMouseMotionListener(l);
        }
        list.addMouseListener(m);
        list.addMouseMotionListener(m);
        javax.swing.ToolTipManager.sharedInstance().registerComponent(list);
        list.setBackground(AlcTheme.WELL);
        JScrollPane sp = new JScrollPane(list);
        sp.setBorder(BorderFactory.createEmptyBorder());
        add(sp, BorderLayout.CENTER);

        JPanel b = new JPanel(new GridLayout(0, 2, 4, 4)), stack = new JPanel(new GridLayout(1, 4, 4, 0));
        String[] tips = {"In front of every other layer", "One place to the front", "One place to the back", "Behind every other layer"};
        for (int i = 0; i < 4; i++) {
            JButton q = button(i, tips[i]);
            q.setFont(AlcTheme.font(Font.PLAIN, 11f));   // four in a row
            q.setMargin(new java.awt.Insets(2, 0, 2, 0));
            stack.add(q);
        }
        b.add(flip(true, "Turn the part over like a page, left to right, across its pivot. What hangs on it goes along"));
        b.add(flip(false, "Turn the part over, top to bottom, across its pivot"));
        b.add(button(5, "The strokes on this part now get their reverse on its other side. To do it while painting: Symmetry"));
        b.add(button(6, "Make a mirror image of this part, with its strokes, on the same joint and moved by the same music"));
        JPanel south = new JPanel(new BorderLayout(0, 4));
        south.add(b, BorderLayout.CENTER);
        south.add(stack, BorderLayout.NORTH);
        b.add(button(4, "Only the strokes on this layer go, the others stay. Undo brings them back"));
        b.add(button(AlcPuppets.FLUTTER, "It beats like a wing, with whatever is on the same joint, and faster as the music gets more intense. "
                + "How far and how fast: Flutter and Flutter speed on its Joint. Again: off", new Runnable() {

            public void run() {
                u.flutter(u.layer());
            }
        }));
        add(south, BorderLayout.SOUTH);
        setPreferredSize(new Dimension(300, 290));
    }

    private JButton button(final int what, String tip) {
        return button(AlcPuppets.LAYER[what], tip, new Runnable() {

            public void run() {
                u.layer(what, u.layer());
            }
        });
    }

    private JButton flip(final boolean across, String tip) {
        return button(across ? AlcPuppets.FLIP_X : AlcPuppets.FLIP_Y, tip, new Runnable() {

            public void run() {
                u.flipPart(u.layer(), across);
            }
        });
    }

    private JButton button(String name, String tip, final Runnable does) {
        JButton b = new JButton(name);
        b.setToolTipText(tip + ". Right-click: learn a MIDI pad");
        b.setMargin(new java.awt.Insets(2, 2, 2, 2));
        b.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                does.run();
            }
        });
        Component o = u.control(AlcPuppets.key(name));
        if (o != null) {
            AlcMidiMap.get().menuFor(b, o);
        }
        buttons.add(b);
        return b;
    }

    void refresh() {
        List<String> l = u.active() ? u.puppet().layers() : new ArrayList<String>();
        Collections.reverse(l);
        if (!l.equals(shown)) {
            shown.clear();
            shown.addAll(l);
            list.setListData(l.toArray());
        }
        String at = u.layer();
        int i = at == null ? -1 : shown.indexOf(at);
        if (i < 0) {
            list.clearSelection();
        } else if (list.getSelectedIndex() != i) {
            list.setSelectedIndex(i);
            list.ensureIndexIsVisible(i);
        }
        for (JButton b : buttons) {
            // the background has no pivot and no other side, only strokes and a place in the order
            b.setEnabled(i >= 0 && (at.length() > 0 || buttons.indexOf(b) < 4 || buttons.indexOf(b) == 8));
        }
        list.repaint();
    }
}
