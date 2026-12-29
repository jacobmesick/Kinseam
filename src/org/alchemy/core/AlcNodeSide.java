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
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;
import javax.accessibility.Accessible;
import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleRole;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.Scrollable;
import javax.swing.SwingUtilities;

/**
 * Kinseam: the side of a window of nodes, the Brush Lab's and the Puppets': what the selected node is and does, its
 * settings the full width, and at the bottom a box about the setting under the pointer. What it shows comes as a Head
 * and Items from the window it is in.
 */
final class AlcNodeSide extends JPanel {

    /** What is selected */
    static final class Head {

        String title = "", tag = "", what = "", tryIt = "";
        /** null: no bar, only the title */
        Color colour;
        final List<Link> links = new ArrayList<Link>();
    }

    /** What feeds it, or what it feeds */
    static final class Link {

        final String text;
        final AlcNodes.Kind kind;
        final Runnable go;

        Link(String text, AlcNodes.Kind kind, Runnable go) {
            this.text = text;
            this.kind = kind;
            this.go = go;
        }
    }

    enum What {
        NUMBER, CHOICE, COLOUR, SWITCH, SECTION, BUTTON
    }

    /** One setting. Everything is read when it is drawn, so it follows the nodes, MIDI and Undo */
    abstract static class Item {

        final What what;
        final String key, label;

        Item(What what, String key, String label) {
            this.what = what;
            this.key = key;
            this.label = label;
        }

        /** how it reads: "40", "Star", "34 x Kick" */
        abstract String text();

        /** what it does */
        abstract String about();

        /** "0.5 to 300" */
        String range() {
            return "";
        }

        /** a word on how to use it */
        String hint() {
            return what == What.NUMBER ? "Double-click the number to type. Right-click: more" : "";
        }

        /** NUMBER: where it stands, 0 to 1. SWITCH, BUTTON and SECTION: 1 is on, or open */
        double at() {
            return 0;
        }

        /** NUMBER: where the music has it now, 0 to 1 (NaN: nowhere else) */
        double live() {
            return Double.NaN;
        }

        /** the colour of the wire that has it (null: none has) */
        Color wire() {
            return null;
        }

        Color colour() {
            return null;
        }

        /** the variation on show changes it */
        boolean changed() {
            return false;
        }

        /** "M": a MIDI knob works it. "~": it is modulated */
        String badge() {
            return "";
        }

        /** a drag begins and ends: one undo step */
        void begin() {
        }

        void end() {
        }

        /** NUMBER: put it here, 0 to 1 */
        void put(double at) {
        }

        /** one step up or down */
        void step(int by) {
        }

        /** the number as it is typed, and what was typed */
        String typing() {
            return text();
        }

        void typed(String s) {
        }

        /** a click on anything but a NUMBER: at is where a menu can open */
        void press(Component on, Point at) {
        }

        void menu(Component on, MouseEvent e) {
        }
    }

    private final Stack rows = new Stack();
    private final JScrollPane scroll = new JScrollPane(rows);
    private final About about = new About();
    private final List<Line> lines = new ArrayList<Line>();
    private String shows = "";
    private Object of;
    private Line busy;
    private Runnable later;

    AlcNodeSide() {
        super(new BorderLayout(0, 6));
        setMinimumSize(new Dimension(160, 100));
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        scroll.getViewport().setScrollMode(javax.swing.JViewport.SIMPLE_SCROLL_MODE);   // every scroll draws all of it: nothing old, or black, is left behind
        add(scroll, BorderLayout.CENTER);
        add(about, BorderLayout.SOUTH);
    }

    /** Show this. of: which node it is (another one starts at the top). more: goes between the words and the settings, or null */
    void show(final Object of, final Head h, final List<? extends Item> items, final JComponent more) {
        StringBuilder b = new StringBuilder(String.valueOf(of)).append('|').append(h.title).append('|').append(h.tag).append('|').append(h.colour).append('|').append(h.what).append('|').append(h.tryIt)
                .append('|').append(System.identityHashCode(more));
        for (Link l : h.links) {
            b.append('|').append(l.text).append(l.kind);
        }
        for (Item i : items) {
            b.append('|').append(i.what).append(i.key).append(' ').append(i.label);
        }
        if (busy != null) {   // not while one is being dragged: its line would go from under the pointer
            later = new Runnable() {

                public void run() {
                    show(of, h, items, more);
                }
            };
            return;
        }
        later = null;
        if (b.toString().equals(shows)) {
            repaint();
            return;
        }
        shows = b.toString();
        boolean same = of == null ? this.of == null : of.equals(this.of);
        String had = null;
        for (Line l : lines) {
            had = l.isFocusOwner() ? l.item.key : had;
        }
        int at = scroll.getVerticalScrollBar().getValue();
        this.of = of;
        rows.removeAll();
        lines.clear();
        rows.add(new Title(h));
        if (h.what.length() > 0) {
            rows.add(new Words(h.what, false));
        }
        if (!h.links.isEmpty()) {
            rows.add(new Ways(h.links));
        }
        if (more != null) {
            rows.add(more);
        }
        for (Item i : items) {
            Line l = new Line(i);
            lines.add(l);
            rows.add(l);
            if (same && i.key.equals(had)) {
                l.requestFocusInWindow();
            }
        }
        if (h.tryIt.length() > 0) {   // last, so the settings begin high up
            rows.add(new Words(h.tryIt, true));
        }
        if (!same) {
            about.of(null);
        } else {
            about.again(lines);
        }
        revalidate();
        validate();
        scroll.getVerticalScrollBar().setValue(same ? at : 0);
        repaint();
    }

    /** Tell about a setting: one under the pointer here, or on its node */
    void about(Item i) {
        about.of(i);
    }

    /** the words in the box at the bottom (for tests) */
    String told() {
        return about.item == null ? "" : about.item.label + ". " + about.item.about() + " " + about.item.range();
    }

    int toldHigh() {
        return about.getPreferredSize().height;
    }

    /** the lines, in order (for tests) */
    List<Line> lines() {
        return lines;
    }

    Line line(String key) {
        for (Line l : lines) {
            if (l.item.key.equals(key)) {
                return l;
            }
        }
        return null;
    }

    String title() {
        return rows.getComponentCount() == 0 ? "" : ((Title) rows.getComponent(0)).h.title;
    }

    /** Draw the ones the music moves, if it has moved them */
    void live() {
        for (Line l : lines) {
            l.live();
        }
    }

    /** The window closes: a drag ends */
    void letGo() {
        if (busy != null) {
            busy.letGo();
        }
    }

    // ---------------------------------------------------------------- how it is laid out

    /** as high as it needs to be at this width */
    interface Fits {

        int high(int wide);
    }

    /** One under the other, each the full width */
    private static final class Stack extends JPanel implements Scrollable, LayoutManager {

        private static final int GAP = 2, SIDE = 4;

        Stack() {
            super(null);
            setLayout(this);
        }

        private int lay(int wide, boolean put) {
            int y = 0;
            for (Component c : getComponents()) {
                if (c.isVisible()) {
                    int h = c instanceof Fits ? ((Fits) c).high(wide - 2 * SIDE) : c.getPreferredSize().height;
                    if (put) {
                        c.setBounds(SIDE, y, wide - 2 * SIDE, h);
                    }
                    y += h + GAP;
                }
            }
            return y;
        }

        public void addLayoutComponent(String name, Component c) {
        }

        public void removeLayoutComponent(Component c) {
        }

        public Dimension preferredLayoutSize(Container p) {
            int w = getParent() != null && getParent().getWidth() > 0 ? getParent().getWidth() : 300;
            return new Dimension(w, lay(w, false));
        }

        public Dimension minimumLayoutSize(Container p) {
            return new Dimension(80, 20);
        }

        public void layoutContainer(Container p) {
            lay(getWidth(), true);
        }

        public Dimension getPreferredScrollableViewportSize() {
            return new Dimension(300, 200);
        }

        public int getScrollableUnitIncrement(Rectangle r, int way, int d) {
            return 16;
        }

        public int getScrollableBlockIncrement(Rectangle r, int way, int d) {
            return Math.max(16, r.height - 40);
        }

        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        public boolean getScrollableTracksViewportHeight() {
            return getParent() != null && getParent().getHeight() > getPreferredSize().height;
        }
    }

    private static Graphics2D smooth(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        return g2;
    }

    /** the words in lines no wider than this */
    static List<String> wrap(String s, FontMetrics m, int wide) {
        List<String> l = new ArrayList<String>();
        String now = "";
        for (String w : s.split(" ")) {
            if (now.length() > 0 && m.stringWidth(now + " " + w) > wide) {
                l.add(now);
                now = w;
            } else {
                now = now.length() == 0 ? w : now + " " + w;
            }
        }
        l.add(now);
        return l;
    }

    static String cut(String s, FontMetrics m, int wide) {
        if (m.stringWidth(s) <= wide) {
            return s;
        }
        while (s.length() > 1 && m.stringWidth(s + "...") > wide) {
            s = s.substring(0, s.length() - 1);
        }
        return s.trim() + "...";
    }

    private static final Font NAME = AlcNodeSkin.BOLD.deriveFont(15f);

    private static final class Title extends JComponent implements Fits {

        final Head h;

        Title(Head h) {
            this.h = h;
        }

        public int high(int wide) {
            return h.colour == null ? 26 : 36;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            int x = 2, y = 19;
            if (h.colour != null) {
                g2.setColor(h.colour);
                g2.fill(new RoundRectangle2D.Double(0, 0, getWidth(), 32, 12, 12));
                x = 12;
                y = 21;
            }
            FontMetrics small = g2.getFontMetrics(AlcNodeSkin.SMALL);
            int tag = h.tag.length() == 0 ? 0 : small.stringWidth(h.tag) + 10;
            g2.setFont(NAME);
            g2.setColor(h.colour == null ? AlcTheme.text() : AlcNodeSkin.ON_TITLE);
            g2.drawString(cut(h.title, g2.getFontMetrics(), getWidth() - 2 * x - tag), x, y);
            g2.setFont(AlcNodeSkin.SMALL);
            g2.setColor(h.colour == null ? AlcTheme.textDim() : AlcNodeSkin.ON_TITLE);
            g2.drawString(h.tag, getWidth() - x - tag + 10, y);
            g2.dispose();
        }
    }

    private static final class Words extends JComponent implements Fits {

        private final String s;
        private final boolean dim;

        Words(String s, boolean dim) {
            this.s = s;
            this.dim = dim;
        }

        private FontMetrics m() {
            return getFontMetrics(AlcNodeSkin.TEXT);
        }

        public int high(int wide) {
            return wrap(s, m(), wide - 8).size() * 17 + 5;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            g2.setFont(AlcNodeSkin.TEXT);
            g2.setColor(dim ? AlcTheme.textDim() : AlcTheme.text());
            int y = 13;
            for (String l : wrap(s, m(), getWidth() - 8)) {
                g2.drawString(l, 4, y);
                y += 17;
            }
            g2.dispose();
        }
    }

    /** "from Points along", beside each other where there is room: a click goes there */
    private static final class Ways extends JComponent implements Fits {

        private static final int ROW = 20;
        private final List<Link> l;
        private int over = -1;

        Ways(List<Link> links) {
            l = links;
            MouseAdapter m = new MouseAdapter() {

                @Override
                public void mousePressed(MouseEvent e) {
                    int i = at(e.getPoint());
                    if (i >= 0 && SwingUtilities.isLeftMouseButton(e)) {
                        l.get(i).go.run();
                    }
                }

                @Override
                public void mouseMoved(MouseEvent e) {
                    over(at(e.getPoint()));
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    over(-1);
                }
            };
            addMouseListener(m);
            addMouseMotionListener(m);
        }

        private void over(int i) {
            if (i != over) {
                over = i;
                setCursor(Cursor.getPredefinedCursor(i < 0 ? Cursor.DEFAULT_CURSOR : Cursor.HAND_CURSOR));
                repaint();
            }
        }

        private List<Rectangle> places(int wide) {
            FontMetrics m = getFontMetrics(AlcNodeSkin.TEXT);
            List<Rectangle> p = new ArrayList<Rectangle>();
            int x = 0, y = 0;
            for (Link k : l) {
                int w = Math.min(wide, 24 + m.stringWidth(k.text) + 12);
                if (x > 0 && x + w > wide) {
                    x = 0;
                    y += ROW;
                }
                p.add(new Rectangle(x, y, w, ROW));
                x += w;
            }
            return p;
        }

        private int at(Point q) {
            List<Rectangle> p = places(getWidth());
            for (int i = 0; i < p.size(); i++) {
                if (p.get(i).contains(q)) {
                    return i;
                }
            }
            return -1;
        }

        public int high(int wide) {
            List<Rectangle> p = places(wide);
            return p.get(p.size() - 1).y + ROW + 4;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            List<Rectangle> p = places(getWidth());
            for (int i = 0; i < l.size(); i++) {
                Rectangle r = p.get(i);
                AlcNodeSkin.socket(g2, l.get(i).kind, r.x + 10, r.y + 9, AlcNodeSkin.SOCKET, AlcNodeSkin.of(l.get(i).kind));
                g2.setFont(AlcNodeSkin.TEXT);
                g2.setColor(i == over ? AlcTheme.text() : AlcTheme.textDim());
                g2.drawString(cut(l.get(i).text, g2.getFontMetrics(), r.width - 24), r.x + 22, r.y + 13);
            }
            g2.dispose();
        }
    }

    // ---------------------------------------------------------------- one setting

    final class Line extends JComponent implements Fits, Accessible {

        final Item item;
        private boolean over, held;
        private double seen = Double.NaN;
        private int grab;
        private JTextField field;

        Line(Item i) {
            item = i;
            setFocusable(true);
            setLayout(null);
            MouseAdapter m = new MouseAdapter() {

                @Override
                public void mousePressed(MouseEvent e) {
                    requestFocusInWindow();
                    if (SwingUtilities.isRightMouseButton(e) || e.isPopupTrigger()) {
                        letGo();
                        item.menu(Line.this, e);
                    } else if (!SwingUtilities.isLeftMouseButton(e)) {
                        return;
                    } else if (item.what != What.NUMBER) {
                        item.press(Line.this, new Point(Math.max(0, getWidth() - 150), getHeight()));
                    } else if (e.getY() >= 18) {
                        held = true;
                        busy = Line.this;
                        item.begin();
                        int x = (int) Math.round(left() + item.at() * wide());
                        grab = Math.abs(e.getX() - x) <= 9 ? e.getX() - x : 0;   // taken by its knob, it doesn't jump
                        if (grab == 0) {
                            slide(e);
                        }
                    } else if (e.getClickCount() == 2) {
                        type();
                    }
                }

                @Override
                public void mouseDragged(MouseEvent e) {
                    if (held) {
                        slide(e);
                    }
                }

                @Override
                public void mouseReleased(MouseEvent e) {
                    letGo();
                }

                @Override
                public void mouseEntered(MouseEvent e) {
                    over = true;
                    about(item);
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    over = false;
                    repaint();
                }
            };
            addMouseListener(m);
            addMouseMotionListener(m);
            addFocusListener(new FocusAdapter() {

                @Override
                public void focusGained(FocusEvent e) {
                    about(item);
                    rows.scrollRectToVisible(getBounds());
                    repaint();
                }

                @Override
                public void focusLost(FocusEvent e) {
                    repaint();
                }
            });
            addKeyListener(new KeyAdapter() {

                @Override
                public void keyPressed(KeyEvent e) {
                    int k = e.getKeyCode();
                    if (e.isControlDown() || e.isAltDown() || e.isMetaDown()) {
                        return;
                    }
                    if (item.what == What.NUMBER) {
                        int by = k == KeyEvent.VK_LEFT || k == KeyEvent.VK_DOWN ? -1 : k == KeyEvent.VK_RIGHT || k == KeyEvent.VK_UP ? 1 : k == KeyEvent.VK_PAGE_DOWN ? -10 : k == KeyEvent.VK_PAGE_UP ? 10 : 0;
                        if (by != 0) {
                            item.step(by);
                            repaint();
                            e.consume();
                        } else if (k == KeyEvent.VK_ENTER) {
                            type();
                            e.consume();
                        }
                    } else if (k == KeyEvent.VK_ENTER || k == KeyEvent.VK_SPACE) {
                        item.press(Line.this, new Point(Math.max(0, getWidth() - 150), getHeight()));
                        e.consume();
                    }
                }
            });
        }

        private double left() {
            return 10;
        }

        private double wide() {
            return Math.max(1, getWidth() - 20);
        }

        private void slide(MouseEvent e) {
            item.put(Math.max(0, Math.min(1, (e.getX() - grab - left()) / wide())));
            repaint();
            about.repaint();
        }

        void letGo() {
            if (held) {
                held = false;
                busy = null;
                item.end();
                if (later != null) {
                    later.run();
                }
            }
        }

        void live() {
            double v = item.live();
            if (Math.abs(v - seen) > 0.004 || Double.isNaN(v) != Double.isNaN(seen)) {
                seen = v;
                repaint();
            }
        }

        /** Type a number in place of the one there */
        void type() {
            if (field != null) {
                return;
            }
            final JTextField f = new JTextField(item.typing());
            field = f;
            f.setHorizontalAlignment(JTextField.RIGHT);
            f.getAccessibleContext().setAccessibleName(item.label);
            f.setBounds(Math.max(0, getWidth() - 96), 0, Math.min(getWidth(), 92), 24);
            f.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    typed(true);
                }
            });
            f.addKeyListener(new KeyAdapter() {

                @Override
                public void keyPressed(KeyEvent e) {
                    if (e.getKeyCode() == KeyEvent.VK_ESCAPE) {
                        e.consume();
                        typed(false);
                    }
                }
            });
            f.addFocusListener(new FocusAdapter() {

                @Override
                public void focusLost(FocusEvent e) {
                    typed(true);
                }
            });
            add(f);
            f.selectAll();
            f.requestFocusInWindow();
            repaint();
        }

        /** the box being typed in, or null (for tests) */
        JTextField field() {
            return field;
        }

        private void typed(boolean keep) {
            JTextField f = field;
            if (f != null) {
                field = null;
                boolean had = f.isFocusOwner();
                remove(f);
                repaint();
                if (had) {
                    requestFocusInWindow();
                }
                if (keep && !f.getText().equals(item.typing())) {
                    item.typed(f.getText());
                }
            }
        }

        public int high(int wide) {
            return item.what == What.NUMBER ? 38 : 28;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            int w = getWidth(), h = getHeight(), base = 15;
            boolean number = item.what == What.NUMBER, section = item.what == What.SECTION;
            base = number ? 14 : h / 2 + 4;
            if (section) {
                g2.setColor(AlcTheme.lineAlpha());
                g2.fillRect(4, 0, w - 8, 1);
            }
            if (over || held || isFocusOwner()) {
                g2.setColor(AlcNodeSkin.BOX);
                g2.fill(new RoundRectangle2D.Double(0, 1, w, h - 2, 8, 8));
            }
            if (isFocusOwner()) {
                g2.setColor(AlcTheme.accent());
                g2.setStroke(new BasicStroke(1f));
                g2.draw(new RoundRectangle2D.Double(0.5, 1.5, w - 1, h - 3, 8, 8));
            }
            Color wire = item.wire();
            Font f = section ? AlcNodeSkin.BOLD : AlcNodeSkin.TEXT;
            FontMetrics m = g2.getFontMetrics(f), sm = g2.getFontMetrics(AlcNodeSkin.SMALL);
            int x = 8, right = w - 10;
            if (section) {
                triangle(g2, x + 4, h / 2.0, item.at() > 0);
                x += 14;
            } else if (item.changed()) {   // this variation changes it
                g2.setColor(AlcTheme.GOLD);
                g2.fill(new Ellipse2D.Double(1, base - 9, 5, 5));
            }
            String badge = item.badge();
            int label = Math.min(m.stringWidth(item.label), (right - x) * 2 / 3);
            if (item.what != What.BUTTON) {
                g2.setFont(f);
                g2.setColor(AlcTheme.text());
                g2.drawString(cut(item.label, m, label), x, base);
            }
            x += label;
            if (badge.length() > 0) {
                g2.setColor("M".equals(badge) ? AlcTheme.COPPER : AlcTheme.SEAFOAM);
                g2.fill(new RoundRectangle2D.Double(x + 6, base - 10, 14, 13, 5, 5));
                g2.setFont(AlcNodeSkin.SMALL);
                g2.setColor(AlcNodeSkin.ON_TITLE);
                g2.drawString(badge, x + 9, base);
                x += 20;
            }
            if (item.what == What.COLOUR) {
                swatch(g2, new RoundRectangle2D.Double(right - 44, h / 2.0 - 8, 44, 16, 5, 5));
            } else if (item.what == What.SWITCH) {
                boolean on = item.at() > 0;
                g2.setColor(on ? AlcTheme.accent() : AlcNodeSkin.CONTROL);
                g2.fill(new RoundRectangle2D.Double(right - 28, h / 2.0 - 7, 28, 14, 14, 14));
                g2.setColor(on ? AlcNodeSkin.ON_TITLE : AlcTheme.textDim());
                g2.fill(new Ellipse2D.Double(right - (on ? 12 : 26), h / 2.0 - 5, 10, 10));
            } else if (item.what == What.BUTTON) {
                boolean on = item.at() > 0;
                g2.setColor(on ? AlcTheme.accent() : AlcNodeSkin.BOX);
                g2.fill(new RoundRectangle2D.Double(4, 2, w - 8, h - 4, 10, 10));
                g2.setFont(AlcNodeSkin.TEXT);
                g2.setColor(on ? AlcNodeSkin.ON_TITLE : AlcTheme.text());
                String s = cut(item.label, m, w - 24);
                g2.drawString(s, (w - m.stringWidth(s)) / 2, base);
            } else if (field == null) {
                boolean choice = item.what == What.CHOICE;
                g2.setFont(section ? AlcNodeSkin.SMALL : wire != null ? AlcNodeSkin.BOLD : AlcNodeSkin.TEXT);
                FontMetrics v = g2.getFontMetrics();
                int room = right - x - 14 - (choice ? 14 : 0);
                String s = cut(item.text(), v, room);
                g2.setColor(wire != null ? wire : section ? AlcTheme.textDim() : AlcTheme.text());
                g2.drawString(s, right - v.stringWidth(s) - (choice ? 14 : 0), base);
                if (choice) {
                    triangle(g2, right - 4, h / 2.0, true);
                }
            }
            if (number) {
                double y = 27, at = Math.max(0, Math.min(1, item.at())), live = item.live();
                Color c = wire != null ? wire : AlcNodeSkin.PATH;
                g2.setColor(AlcNodeSkin.CONTROL);
                g2.fill(new RoundRectangle2D.Double(left(), y - 2, wide(), 4, 4, 4));
                g2.setColor(AlcNodeSkin.title(c, false));
                g2.fill(new RoundRectangle2D.Double(left(), y - 2, wide() * at, 4, 4, 4));
                if (!Double.isNaN(live)) {
                    g2.setColor(AlcTheme.BONE);
                    g2.fill(new RoundRectangle2D.Double(left() + wide() * Math.max(0, Math.min(1, live)) - 1.5, y - 6, 3, 12, 3, 3));
                }
                double r = held || over ? 7 : 6;
                g2.setColor(wire != null ? wire : AlcTheme.BONE);
                g2.fill(new Ellipse2D.Double(left() + wide() * at - r, y - r, 2 * r, 2 * r));
            }
            g2.dispose();
        }

        private void swatch(Graphics2D g2, RoundRectangle2D r) {
            Color c = item.colour();
            g2.setColor(c == null ? AlcNodeSkin.WELL : c);
            g2.fill(r);
            g2.setColor(AlcTheme.line());
            g2.draw(r);
        }

        private void triangle(Graphics2D g2, double x, double y, boolean down) {
            Path2D.Double p = new Path2D.Double();
            if (down) {
                p.moveTo(x - 4, y - 2);
                p.lineTo(x + 4, y - 2);
                p.lineTo(x, y + 3);
            } else {
                p.moveTo(x - 2, y - 4);
                p.lineTo(x + 3, y);
                p.lineTo(x - 2, y + 4);
            }
            g2.setColor(AlcTheme.textDim());
            g2.fill(p);
        }

        @Override
        public AccessibleContext getAccessibleContext() {
            if (accessibleContext == null) {
                accessibleContext = new AccessibleJComponent() {

                    @Override
                    public AccessibleRole getAccessibleRole() {
                        return item.what == What.NUMBER ? AccessibleRole.SLIDER : item.what == What.CHOICE ? AccessibleRole.COMBO_BOX : item.what == What.SWITCH ? AccessibleRole.TOGGLE_BUTTON : AccessibleRole.PUSH_BUTTON;
                    }

                    @Override
                    public String getAccessibleName() {
                        String s = item.what == What.SWITCH ? item.at() > 0 ? "on" : "off" : item.what == What.SECTION ? item.at() > 0 ? "open" : "folded" : item.what == What.BUTTON ? "" : item.text();
                        return item.label + (s.length() == 0 ? "" : ", " + s);
                    }

                    @Override
                    public String getAccessibleDescription() {
                        return item.about();
                    }
                };
            }
            return accessibleContext;
        }
    }

    // ---------------------------------------------------------------- the box at the bottom

    /** Always as high, so nothing jumps; it keeps the last one when the pointer leaves */
    private static final class About extends JPanel {

        private Item item;

        About() {
            setPreferredSize(new Dimension(200, 108));
            getAccessibleContext().setAccessibleName("About this setting");
        }

        void of(Item i) {
            if (i != item) {
                item = i;
                repaint();
            }
        }

        /** the same setting in the new lines */
        void again(List<Line> l) {
            if (item != null) {
                for (Line x : l) {
                    if (x.item.key.equals(item.key)) {
                        of(x.item);
                    }
                }
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = smooth(g);
            int w = getWidth(), h = getHeight();
            RoundRectangle2D box = new RoundRectangle2D.Double(0.5, 0.5, w - 1, h - 1, 14, 14);
            g2.setColor(AlcNodeSkin.WELL);
            g2.fill(box);
            g2.setColor(AlcNodeSkin.EDGE);
            g2.draw(box);
            g2.clip(new Rectangle(4, 2, w - 8, h - 4));
            FontMetrics m = g2.getFontMetrics(AlcNodeSkin.TEXT), sm = g2.getFontMetrics(AlcNodeSkin.SMALL);
            if (item == null) {
                g2.setFont(AlcNodeSkin.TEXT);
                g2.setColor(AlcTheme.textDim());
                int y = 22;
                for (String l : wrap("Point at a setting, here or on a node, to read what it does.", m, w - 24)) {
                    g2.drawString(l, 12, y);
                    y += 17;
                }
                g2.dispose();
                return;
            }
            String range = item.range();
            g2.setFont(AlcNodeSkin.BOLD);
            g2.setColor(AlcTheme.text());
            g2.drawString(cut(item.label, g2.getFontMetrics(), w - 36 - sm.stringWidth(range)), 12, 20);
            g2.setFont(AlcNodeSkin.SMALL);
            g2.setColor(AlcTheme.textDim());
            g2.drawString(range, w - 12 - sm.stringWidth(range), 20);
            List<String> l = wrap(item.about(), m, w - 24);
            String hint = l.size() > 4 ? "" : item.hint();   // the words first
            int most = hint.length() > 0 ? 4 : 5, y = 37;
            g2.setFont(AlcNodeSkin.TEXT);
            g2.setColor(AlcTheme.text());
            for (int i = 0; i < Math.min(most, l.size()); i++) {
                g2.drawString(i == most - 1 && l.size() > most ? cut(l.get(i) + " " + l.get(i + 1), m, w - 24) : l.get(i), 12, y);
                y += 16;
            }
            g2.setFont(AlcNodeSkin.SMALL);
            g2.setColor(AlcTheme.textDim());
            g2.drawString(cut(hint, sm, w - 24), 12, h - 8);
            g2.dispose();
        }
    }
}
