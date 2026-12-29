/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.AWTEvent;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Point;
import java.awt.Toolkit;
import java.awt.event.AWTEventListener;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.HierarchyEvent;
import java.awt.event.HierarchyListener;
import java.awt.event.MouseEvent;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;

/**
 * Kinseam: the gold button at the left end of the Brush Lab's and the Puppets window's bar. The list of nodes drops
 * down from it, over the canvas; it goes when a node was picked, or with a press anywhere else.
 */
final class AlcNodeAdd extends JButton {

    private static final int WIDE = 250, HIGH = 620;
    final AlcNodeBrowser browser;
    private final JComponent canvas;
    private final Drop drop = new Drop();
    private JLayeredPane over;
    private final AWTEventListener elsewhere = new AWTEventListener() {

        public void eventDispatched(AWTEvent e) {
            if (e.getID() != MouseEvent.MOUSE_PRESSED || !(e.getSource() instanceof Component)) {
                return;
            }
            Component c = (Component) e.getSource();
            JPopupMenu m = c instanceof JPopupMenu ? (JPopupMenu) c : (JPopupMenu) SwingUtilities.getAncestorOfClass(JPopupMenu.class, c);
            if (m == null ? c != AlcNodeAdd.this && !SwingUtilities.isDescendingFrom(c, drop) : m.getInvoker() == null || !SwingUtilities.isDescendingFrom(m.getInvoker(), drop)) {
                shut();
            }
        }
    };
    private final ComponentAdapter size = new ComponentAdapter() {

        @Override
        public void componentResized(ComponentEvent e) {
            shut();
        }
    };

    /** The list on the window's top layer. While a node is carried out of it nothing of it is seen, but it still has the mouse */
    private final class Drop extends JPanel {

        boolean away;

        Drop() {
            super(new BorderLayout());
            setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(AlcTheme.accent()), BorderFactory.createEmptyBorder(8, 8, 8, 8)));
            addMouseListener(new java.awt.event.MouseAdapter() {
                // what is under it doesn't get its presses
            });
        }

        @Override
        public boolean isOpaque() {
            return !away;
        }

        @Override
        public void paint(Graphics g) {
            if (!away) {
                super.paint(g);
            }
        }
    }

    /** its little arrow */
    private static final class Down implements Icon {

        public void paintIcon(Component c, Graphics g, int x, int y) {
            g.setColor(c.getForeground());
            g.fillPolygon(new int[]{x, x + 8, x + 4}, new int[]{y, y, y + 5}, 3);
        }

        public int getIconWidth() {
            return 8;
        }

        public int getIconHeight() {
            return 5;
        }
    }

    AlcNodeAdd(AlcNodeBrowser b, JComponent canvas, String tip) {
        super("Add node", new Down());
        browser = b;
        this.canvas = canvas;
        setHorizontalTextPosition(LEFT);
        setToolTipText(tip);
        setBackground(AlcTheme.accent());
        setForeground(AlcNodeSkin.ON_TITLE);
        setFont(getFont().deriveFont(java.awt.Font.BOLD));
        drop.add(b, BorderLayout.CENTER);
        addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (isOpen()) {
                    shut();
                } else {
                    open();
                }
            }
        });
        b.onCarry = new Runnable() {

            public void run() {
                drop.away = true;
                over.repaint();
            }
        };
        b.onDone = new Runnable() {

            public void run() {
                shut();
                AlcNodeAdd.this.canvas.requestFocusInWindow();
            }
        };
        addHierarchyListener(new HierarchyListener() {

            public void hierarchyChanged(HierarchyEvent e) {
                if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && !isShowing()) {
                    shut();
                }
            }
        });
    }

    boolean isOpen() {
        return over != null;
    }

    void open() {
        if (isOpen() || getRootPane() == null) {
            return;
        }
        over = getRootPane().getLayeredPane();
        drop.away = false;
        browser.seek.setText("");
        Point p = SwingUtilities.convertPoint(this, 0, getHeight() + 3, over);
        int w = Math.min(WIDE, over.getWidth()), h = Math.max(160, Math.min(HIGH, over.getHeight() - p.y - 10));
        drop.setBounds(Math.max(0, Math.min(p.x, over.getWidth() - w)), Math.max(0, Math.min(p.y, over.getHeight() - h)), w, h);
        over.add(drop, JLayeredPane.POPUP_LAYER);
        over.addComponentListener(size);
        drop.validate();
        over.repaint(drop.getBounds());
        Toolkit.getDefaultToolkit().addAWTEventListener(elsewhere, AWTEvent.MOUSE_EVENT_MASK);
        browser.seek.requestFocusInWindow();
    }

    void shut() {
        if (over != null) {
            JLayeredPane was = over;
            over = null;
            Toolkit.getDefaultToolkit().removeAWTEventListener(elsewhere);
            was.removeComponentListener(size);
            was.remove(drop);
            was.repaint(drop.getBounds());
            browser.cancel();
        }
    }
}
