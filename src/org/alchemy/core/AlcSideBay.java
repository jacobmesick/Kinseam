/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.BorderLayout;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.prefs.Preferences;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * A bay inside the main window's left or right edge that holds a side panel (the left dock or the
 * Brushes panel) when it is set to sit inside the window. It covers the edge of the canvas: the canvas
 * and the picture sent out keep their size. The inner edge is a grip: drag it to set the width, click it
 * to slide the bay shut to a thin strip, click the strip to slide it open again.
 */
final class AlcSideBay extends JPanel {

    static final int MIN_W = 230, SHUT_W = 12, GRIP_W = 6;
    private static final int SLIDE_MS = 150;
    private static final List<AlcSideBay> ALL = new ArrayList<AlcSideBay>();

    private final boolean left;
    private final Preferences prefs;
    private final Grip grip = new Grip();
    private JComponent body;
    private boolean open;
    private boolean shut;
    private int width;
    /** the width being drawn while it slides (-1: not sliding) */
    private int sliding = -1;
    private Timer slide;
    private Runnable onLayout;

    AlcSideBay(boolean left, Preferences prefs) {
        super(new BorderLayout());
        this.left = left;
        this.prefs = prefs;
        width = Math.max(MIN_W, prefs.getInt("width", 300));
        shut = prefs.getBoolean("shut", false);
        setOpaque(true);
        setBackground(AlcTheme.bg());
        setCursor(Cursor.getDefaultCursor());
        // clicks on the bay never reach the canvas under it
        MouseAdapter eat = new MouseAdapter() {
        };
        addMouseListener(eat);
        addMouseMotionListener(eat);
        addMouseWheelListener(eat);
        add(grip, left ? BorderLayout.EAST : BorderLayout.WEST);
        setVisible(false);
        synchronized (ALL) {
            ALL.add(this);
        }
    }

    /** every bay made (the main window has two) */
    static List<AlcSideBay> all() {
        synchronized (ALL) {
            return Collections.unmodifiableList(new ArrayList<AlcSideBay>(ALL));
        }
    }

    boolean isLeft() {
        return left;
    }

    private Runnable separate;

    /** what the grip's right-click "Separate window" does */
    void setOnSeparate(Runnable r) {
        separate = r;
    }

    /**
     * What a side panel (a JDialog) keeps to move between its own window and a bay. The dialog keeps
     * all its state; only where its content pane lives changes.
     */
    static final class Host {

        private final javax.swing.JDialog dialog;
        private final AlcSideBay bay;
        private boolean inside;
        private JComponent content;

        Host(javax.swing.JDialog dialog, AlcSideBay bay) {
            this.dialog = dialog;
            this.bay = bay;
        }

        /** there is a bay to go into (not when the main window has none, as in some tests) */
        boolean canGoInside() {
            return bay != null;
        }

        boolean isInside() {
            return inside;
        }

        AlcSideBay bay() {
            return bay;
        }

        /** open: the bay holds this panel and is open, or the window is showing */
        boolean isOpen() {
            return inside ? bay.isOpen() && bay.body() == content : dialog.isVisible();
        }

        /** move the content into the bay (closed); the window hides */
        void moveIn() {
            if (inside || bay == null) {
                return;
            }
            dialog.setVisible(false);
            content = (JComponent) dialog.getContentPane();
            dialog.setContentPane(new JPanel());
            bay.setBody(content);
            inside = true;
        }

        /** take the content back into the window (hidden) */
        void moveOut() {
            if (!inside) {
                return;
            }
            if (bay.body() == content) {
                bay.takeBody();
            }
            dialog.setContentPane(content);
            content.setVisible(true);
            inside = false;
            dialog.validate();
        }

        void show() {
            if (inside) {
                bay.open();
                content.revalidate();
            }
        }

        void hide() {
            if (inside) {
                bay.close();
            }
        }
    }

    /** called after the bay changes size or opens or closes, so its window can lay it out */
    void setOnLayout(Runnable r) {
        onLayout = r;
    }

    // ---------------------------------------------------------------- the body

    void setBody(JComponent b) {
        if (body != null) {
            remove(body);
        }
        body = b;
        if (b != null) {
            add(b, BorderLayout.CENTER);
            b.setVisible(!shut);
        }
        revalidate();
        repaint();
    }

    /** take the body back out (to put it back in its own window); the bay closes */
    JComponent takeBody() {
        JComponent b = body;
        if (b != null) {
            remove(b);
            b.setVisible(true);
        }
        body = null;
        open = false;
        relayout();
        return b;
    }

    JComponent body() {
        return body;
    }

    // ---------------------------------------------------------------- open / close / shut

    void open() {
        open = body != null;
        relayout();
    }

    void close() {
        open = false;
        relayout();
    }

    /** holding a panel and not closed (it may be slid shut to a strip) */
    boolean isOpen() {
        return open && body != null;
    }

    boolean isShut() {
        return shut;
    }

    /** slide shut to a strip, or open again; animate for a click, jump for code */
    void setShut(boolean s, boolean animate) {
        if (s == shut && sliding < 0) {
            return;
        }
        int from = shownWidth(Integer.MAX_VALUE);
        shut = s;
        prefs.putBoolean("shut", s);
        AlcWindowMemory.flushSoon();
        if (body != null) {
            body.setVisible(true);   // shown while it slides; hidden at the end when shut
        }
        if (!animate || !isShowing()) {
            stopSlide();
            finishShut();
            return;
        }
        final int a = from, b = s ? SHUT_W : width;
        final long t0 = System.currentTimeMillis();
        stopSlide();
        sliding = a;
        slide = new Timer(15, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                float t = Math.min(1f, (System.currentTimeMillis() - t0) / (float) SLIDE_MS);
                float ease = 1 - (1 - t) * (1 - t);
                sliding = Math.round(a + (b - a) * ease);
                if (t >= 1) {
                    stopSlide();
                    finishShut();
                } else {
                    relayout();
                }
            }
        });
        slide.start();
    }

    private void stopSlide() {
        if (slide != null) {
            slide.stop();
            slide = null;
        }
        sliding = -1;
    }

    private void finishShut() {
        if (body != null) {
            body.setVisible(!shut);
        }
        grip.setToolTipText(shut ? "Click to slide open" : "Drag to set the width - click to slide shut");
        relayout();
    }

    // ---------------------------------------------------------------- width

    int bayWidth() {
        return width;
    }

    void setBayWidth(int w) {
        width = Math.max(MIN_W, w);
        prefs.putInt("width", width);
        AlcWindowMemory.flushSoon();
        relayout();
    }

    private int shownWidth(int windowWidth) {
        if (sliding >= 0) {
            return sliding;
        }
        if (shut) {
            return SHUT_W;
        }
        return Math.max(SHUT_W, Math.min(width, Math.max(MIN_W, windowWidth / 2)));
    }

    private int top, bottom;

    /** room kept free above and below (the toolbar and colour bar when they are kept open) */
    void setInsets(int top, int bottom) {
        this.top = Math.max(0, top);
        this.bottom = Math.max(0, bottom);
    }

    /** put the bay at its edge of a window this size: full height (less the insets), hidden when closed */
    void layoutIn(Dimension window) {
        boolean show = isOpen();
        if (show) {
            int w = Math.min(shownWidth(window.width), window.width);
            int h = Math.max(100, window.height - top - bottom);
            setBounds(left ? 0 : window.width - w, Math.min(top, Math.max(0, window.height - h)), w, h);
        }
        if (isVisible() != show) {
            setVisible(show);
        }
        revalidate();
    }

    private void relayout() {
        Container p = getParent();
        if (p != null) {
            layoutIn(p.getSize());
            p.repaint();
        }
        if (onLayout != null) {
            onLayout.run();
        }
    }

    // ---------------------------------------------------------------- the grip on the inner edge

    private final class Grip extends JComponent {

        private boolean hover, dragged;
        private int pressX, pressW;

        Grip() {
            setPreferredSize(new Dimension(GRIP_W, 10));
            setCursor(Cursor.getPredefinedCursor(Cursor.E_RESIZE_CURSOR));
            setToolTipText(shut ? "Click to slide open" : "Drag to set the width - click to slide shut");
            MouseAdapter m = new MouseAdapter() {

                @Override
                public void mouseEntered(MouseEvent e) {
                    hover = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = false;
                    repaint();
                }

                @Override
                public void mousePressed(MouseEvent e) {
                    if (e.isPopupTrigger() || SwingUtilities.isRightMouseButton(e)) {
                        showMenu(e);
                        return;
                    }
                    pressX = e.getXOnScreen();
                    pressW = width;
                    dragged = false;
                }

                @Override
                public void mouseDragged(MouseEvent e) {
                    if (shut) {
                        return;
                    }
                    int dx = e.getXOnScreen() - pressX;
                    if (!dragged && Math.abs(dx) < 4) {
                        return;
                    }
                    dragged = true;
                    int w = pressW + (left ? dx : -dx);
                    Container p = AlcSideBay.this.getParent();
                    if (p != null) {
                        w = Math.min(w, Math.max(MIN_W, p.getWidth() / 2));
                    }
                    setBayWidth(w);
                }

                @Override
                public void mouseReleased(MouseEvent e) {
                    if (e.isPopupTrigger() || SwingUtilities.isRightMouseButton(e)) {
                        return;
                    }
                    if (!dragged && SwingUtilities.isLeftMouseButton(e) && contains(e.getPoint())) {
                        setShut(!shut, true);
                    }
                    dragged = false;
                }
            };
            addMouseListener(m);
            addMouseMotionListener(m);
        }

        private void showMenu(MouseEvent e) {
            if (separate == null) {
                return;
            }
            javax.swing.JPopupMenu menu = new javax.swing.JPopupMenu();
            javax.swing.JMenuItem item = new javax.swing.JMenuItem(shut ? "Slide open" : "Slide shut");
            item.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent ev) {
                    setShut(!shut, true);
                }
            });
            menu.add(item);
            item = new javax.swing.JMenuItem("Separate window");
            item.setToolTipText("Put this panel back in a window of its own");
            item.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent ev) {
                    separate.run();
                }
            });
            menu.add(item);
            menu.show(this, e.getX(), e.getY());
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(shut && sliding < 0 ? SHUT_W : GRIP_W, 10);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0;
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            g.setColor(AlcTheme.bg());
            g.fillRect(0, 0, w, h);
            g.setColor(hover ? AlcTheme.accent() : AlcTheme.line());
            int lineX = left ? w - 1 : 0;
            g.fillRect(lineX, 0, 1, h);
            // a short gold handle in the middle, an arrow when shut
            g.setColor(AlcTheme.accent());
            int cy = h / 2;
            if (shut) {
                int cx = w / 2;
                boolean pointRight = left;
                int[] xs = pointRight ? new int[]{cx - 2, cx + 3, cx - 2} : new int[]{cx + 2, cx - 3, cx + 2};
                g.fillPolygon(xs, new int[]{cy - 5, cy, cy + 5}, 3);
            } else {
                int hx = left ? w - 4 : 1;
                g.fillRoundRect(hx, cy - 18, 3, 36, 3, 3);
            }
        }
    }
}
