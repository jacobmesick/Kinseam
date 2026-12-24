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
 *
 * Kinseam: a bay can hold several panels as tabs. The tab strip shows once there are two; the left
 * dock's own BRUSHES / AUDIO tabs join the strip then. Closing (Tab hides everything) keeps the tabs.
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

    /** client properties a panel's content can carry: its tab title, its own tabs, what its tab menu does */
    static final String TITLE = "kinseam.bay.title", SUBTABS = "kinseam.bay.subtabs", ACTIONS = "kinseam.bay.actions";

    /** a panel with tabs of its own (the left dock's BRUSHES / AUDIO), shown in the strip when the bay is shared */
    interface SubTabs {

        String[] names();

        String current();

        void open(String name);

        /** show or hide the panel's own tab bar (hidden while the strip shows its tabs) */
        void ownBar(boolean visible);
    }

    /** what a tab's right-click menu offers */
    interface TabActions {

        /** "Move to the right side" or the like, or null when it cannot move */
        String otherSide();

        void move();

        void ownWindow();

        void close();
    }

    private final List<JComponent> tabs = new ArrayList<JComponent>();
    private final JPanel middle = new JPanel(new BorderLayout());
    private final Strip strip = new Strip();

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
        middle.setOpaque(false);
        middle.add(strip, BorderLayout.NORTH);
        strip.setVisible(false);
        add(middle, BorderLayout.CENTER);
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
        private AlcSideBay bay;
        private boolean inside;
        private JComponent content;
        /** scroll: inside, the panel sits in a scroll pane (a narrow bay never cuts it off) */
        private final boolean scroll;
        private JComponent real;

        Host(javax.swing.JDialog dialog, AlcSideBay bay) {
            this(dialog, bay, false);
        }

        Host(javax.swing.JDialog dialog, AlcSideBay bay, boolean scroll) {
            this.dialog = dialog;
            this.bay = bay;
            this.scroll = scroll;
            dialog.addPropertyChangeListener("title", new java.beans.PropertyChangeListener() {

                public void propertyChange(java.beans.PropertyChangeEvent e) {
                    if (content != null) {
                        title(content, Host.this.dialog.getTitle());
                    }
                }
            });
        }

        /** the panel's content while it is inside (null before) */
        JComponent content() {
            return content;
        }

        /** go to another bay (a shown tab moves with it) */
        void setBay(AlcSideBay b) {
            if (b == null || b == bay) {
                return;
            }
            boolean shown = inside && bay != null && bay.tabs.contains(content);
            boolean front = isOpen();
            if (shown) {
                bay.removeTab(content);
            }
            bay = b;
            if (shown) {
                b.addTab(content);
                if (front) {
                    b.open();
                }
            }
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
        /** a tab in an open bay (in front or not), or its own window showing */
        boolean isPresent() {
            return inside ? bay != null && bay.isOpen() && bay.tabs.contains(content) : dialog.isVisible();
        }

        boolean isOpen() {
            return inside ? bay.isOpen() && bay.body() == content : dialog.isVisible();
        }

        /** take the content out of the window, ready to be a tab (shown by show()); the window hides */
        void moveIn() {
            if (inside || bay == null) {
                return;
            }
            dialog.setVisible(false);
            real = (JComponent) dialog.getContentPane();
            content = scroll ? fit(real) : real;
            dialog.setContentPane(new JPanel());
            title(content, dialog.getTitle());
            inside = true;
        }

        /** take the content back into the window (hidden) */
        void moveOut() {
            if (!inside) {
                return;
            }
            bay.removeTab(content);
            dialog.setContentPane(real);
            real.setVisible(true);
            inside = false;
            dialog.validate();
        }

        /** its tab, in front, in an open bay */
        void show() {
            if (inside) {
                bay.addTab(content);
                bay.open();
                content.revalidate();
            }
        }

        /** its tab goes (the bay closes with its last tab) */
        void hide() {
            if (inside) {
                bay.removeTab(content);
            }
        }
    }

    /** a panel in a scroll pane that stretches it to the bay, and scrolls only when the bay is smaller */
    static JComponent fit(JComponent panel) {
        final class Fit extends JPanel implements javax.swing.Scrollable {

            Fit() {
                super(new BorderLayout());
                setOpaque(false);
            }

            public Dimension getPreferredScrollableViewportSize() {
                return getPreferredSize();
            }

            public int getScrollableUnitIncrement(java.awt.Rectangle r, int o, int d) {
                return 16;
            }

            public int getScrollableBlockIncrement(java.awt.Rectangle r, int o, int d) {
                return Math.max(16, o == javax.swing.SwingConstants.VERTICAL ? r.height - 32 : r.width - 32);
            }

            public boolean getScrollableTracksViewportWidth() {
                return getParent() == null || getParent().getWidth() >= getPreferredSize().width;
            }

            public boolean getScrollableTracksViewportHeight() {
                return getParent() == null || getParent().getHeight() >= getPreferredSize().height;
            }
        }
        Fit f = new Fit();
        f.add(panel, BorderLayout.CENTER);
        javax.swing.JScrollPane sp = new javax.swing.JScrollPane(f);
        sp.setBorder(null);
        sp.getViewport().setBackground(AlcTheme.bg());
        sp.getVerticalScrollBar().setUnitIncrement(16);
        return sp;
    }

    /** called after the bay changes size or opens or closes, so its window can lay it out */
    void setOnLayout(Runnable r) {
        onLayout = r;
    }

    // ---------------------------------------------------------------- the body

    /** a panel's tab title (shown when the bay is shared) */
    static void title(JComponent b, String t) {
        b.putClientProperty(TITLE, t);
        for (AlcSideBay bay : all()) {
            if (bay.tabs.contains(b)) {
                bay.refreshTabs();
            }
        }
    }

    /** add a tab (once) and put it in front */
    void addTab(JComponent b) {
        if (!tabs.contains(b)) {
            tabs.add(b);
        }
        select(b);
    }

    /** put a tab in front */
    void select(JComponent b) {
        if (!tabs.contains(b)) {
            return;
        }
        if (body != null && body != b) {
            middle.remove(body);
            body.setVisible(true);
        }
        body = b;
        middle.add(b, BorderLayout.CENTER);
        b.setVisible(!shut);
        refreshTabs();
    }

    /** take a tab away; the one before it comes to the front; the bay closes with its last tab */
    void removeTab(JComponent b) {
        int i = tabs.indexOf(b);
        if (i < 0) {
            return;
        }
        tabs.remove(i);
        SubTabs st = subTabs(b);
        if (st != null) {
            st.ownBar(true);
        }
        if (body == b) {
            middle.remove(b);
            b.setVisible(true);
            body = null;
            if (!tabs.isEmpty()) {
                select(tabs.get(Math.max(0, i - 1)));
            }
        }
        if (tabs.isEmpty()) {
            open = false;
        }
        refreshTabs();
        relayout();
    }

    List<JComponent> tabs() {
        return Collections.unmodifiableList(new ArrayList<JComponent>(tabs));
    }

    /** the strip shows when the bay holds two or more panels */
    boolean stripShowing() {
        return tabs.size() >= 2;
    }

    private static SubTabs subTabs(JComponent b) {
        Object o = b.getClientProperty(SUBTABS);
        return o instanceof SubTabs ? (SubTabs) o : null;
    }

    private static String titleOf(JComponent b) {
        Object t = b.getClientProperty(TITLE);
        return t == null ? "Panel" : String.valueOf(t);
    }

    /** every tab the strip shows, in order (a panel with its own tabs gives each of them) */
    String[] tabTitles() {
        List<String> out = new ArrayList<String>();
        for (JComponent t : tabs) {
            SubTabs st = stripShowing() ? subTabs(t) : null;
            if (st != null) {
                out.addAll(java.util.Arrays.asList(st.names()));
            } else {
                out.add(titleOf(t));
            }
        }
        return out.toArray(new String[0]);
    }

    /** the panel behind the i-th title of tabTitles() */
    private JComponent tabAt(int i) {
        int n = 0;
        for (JComponent t : tabs) {
            SubTabs st = stripShowing() ? subTabs(t) : null;
            int k = st == null ? 1 : st.names().length;
            if (i < n + k) {
                return t;
            }
            n += k;
        }
        return null;
    }

    /** the lit tab's title */
    String selectedTitle() {
        if (body == null) {
            return "";
        }
        SubTabs st = stripShowing() ? subTabs(body) : null;
        return st != null ? st.current() : titleOf(body);
    }

    /** what a click on the i-th tab does */
    void clickTab(int i) {
        JComponent t = tabAt(i);
        if (t == null) {
            return;
        }
        select(t);
        SubTabs st = stripShowing() ? subTabs(t) : null;
        if (st != null) {
            st.open(tabTitles()[i]);
        }
        strip.repaint();
    }

    private void refreshTabs() {
        boolean s = stripShowing();
        strip.setVisible(s && (!shut || sliding >= 0));
        for (JComponent t : tabs) {
            SubTabs st = subTabs(t);
            if (st != null) {
                st.ownBar(!s);
            }
        }
        strip.revalidate();
        strip.repaint();
        revalidate();
        repaint();
    }

    /** the one panel (kept for callers that hold a single panel): add it as a tab in front */
    void setBody(JComponent b) {
        if (b != null) {
            addTab(b);
        }
    }

    /** take the panel in front back out (to put it back in its own window); the bay closes */
    JComponent takeBody() {
        JComponent b = body;
        if (b != null) {
            removeTab(b);
        }
        open = false;
        relayout();
        return b;
    }

    /** the panel in front */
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
        refreshTabs();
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

    // ---------------------------------------------------------------- the tab strip

    /** the tabs along the top of a shared bay: caps titles, the lit one gold and underlined; wraps into rows */
    private final class Strip extends JComponent {

        static final int ROW_H = 28, PAD = 12;
        private final java.awt.Font font = AlcConstants.FONT_MEDIUM.deriveFont(java.awt.Font.BOLD, 11f);

        Strip() {
            addMouseListener(new MouseAdapter() {

                @Override
                public void mousePressed(MouseEvent e) {
                    int i = hit(e.getX(), e.getY());
                    if (i < 0) {
                        return;
                    }
                    if (e.isPopupTrigger() || SwingUtilities.isRightMouseButton(e)) {
                        tabMenu(tabAt(i), e);
                    } else {
                        clickTab(i);
                    }
                }
            });
        }

        /** each tab's box at this width */
        private List<java.awt.Rectangle> boxes(int width) {
            List<java.awt.Rectangle> out = new ArrayList<java.awt.Rectangle>();
            java.awt.FontMetrics fm = getFontMetrics(font);
            int x = 0, y = 0;
            for (String t : tabTitles()) {
                int w = fm.stringWidth(t.toUpperCase()) + 2 * PAD;
                if (x > 0 && x + w > width) {
                    x = 0;
                    y += ROW_H;
                }
                out.add(new java.awt.Rectangle(x, y, w, ROW_H));
                x += w;
            }
            return out;
        }

        private int hit(int x, int y) {
            List<java.awt.Rectangle> b = boxes(getWidth());
            for (int i = 0; i < b.size(); i++) {
                if (b.get(i).contains(x, y)) {
                    return i;
                }
            }
            return -1;
        }

        @Override
        public Dimension getPreferredSize() {
            int w = getWidth() > 0 ? getWidth() : Math.max(MIN_W, width) - GRIP_W;
            List<java.awt.Rectangle> b = boxes(w);
            int h = b.isEmpty() ? ROW_H : b.get(b.size() - 1).y + ROW_H;
            return new Dimension(w, h + 1);
        }

        @Override
        public void setBounds(int x, int y, int w, int h) {
            boolean grew = w != getWidth();
            super.setBounds(x, y, w, h);
            if (grew && getPreferredSize().height != h) {
                SwingUtilities.invokeLater(new Runnable() {

                    public void run() {
                        revalidate();
                    }
                });
            }
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0;
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(AlcTheme.bg());
            g.fillRect(0, 0, getWidth(), getHeight());
            g.setFont(font);
            String[] names = tabTitles();
            String lit = selectedTitle();
            boolean litDone = false;
            List<java.awt.Rectangle> b = boxes(getWidth());
            for (int i = 0; i < names.length && i < b.size(); i++) {
                java.awt.Rectangle r = b.get(i);
                boolean on = !litDone && tabAt(i) == body && names[i].equals(lit);
                litDone |= on;
                g.setColor(on ? AlcTheme.accent() : AlcTheme.textDim());
                g.drawString(names[i].toUpperCase(), r.x + PAD, r.y + ROW_H - 10);
                if (on) {
                    g.fillRect(r.x, r.y + ROW_H - 3, r.width, 3);
                }
            }
            g.setColor(AlcTheme.line());
            g.drawLine(0, getHeight() - 1, getWidth(), getHeight() - 1);
        }
    }

    /** right-click on a tab: to the other side, its own window, or close it */
    private void tabMenu(JComponent tab, MouseEvent e) {
        final TabActions acts = tab == null ? null : (TabActions) tab.getClientProperty(ACTIONS);
        if (acts == null) {
            return;
        }
        javax.swing.JPopupMenu menu = new javax.swing.JPopupMenu();
        if (acts.otherSide() != null) {
            javax.swing.JMenuItem m = new javax.swing.JMenuItem(acts.otherSide());
            m.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent ev) {
                    acts.move();
                }
            });
            menu.add(m);
        }
        javax.swing.JMenuItem own = new javax.swing.JMenuItem("Own window");
        own.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent ev) {
                acts.ownWindow();
            }
        });
        menu.add(own);
        javax.swing.JMenuItem close = new javax.swing.JMenuItem("Close");
        close.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent ev) {
                acts.close();
            }
        });
        menu.add(close);
        menu.show((java.awt.Component) e.getSource(), e.getX(), e.getY());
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
            final TabActions acts = body == null ? null : (TabActions) body.getClientProperty(ACTIONS);
            if (separate == null && acts == null) {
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
                    if (acts != null) {
                        acts.ownWindow();
                    } else {
                        separate.run();
                    }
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
