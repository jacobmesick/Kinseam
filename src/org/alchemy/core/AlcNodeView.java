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
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.Graphics;
import java.awt.Point;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.HierarchyEvent;
import java.awt.event.HierarchyListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.util.ArrayList;
import java.util.List;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.JSplitPane;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;

/**
 * Kinseam: the Brush Lab for a brush made of nodes: the browser, the canvas, a test stroke, and
 * the pins as Properties. One timer keeps the meters and the test stroke moving, only while it shows.
 */
final class AlcNodeView extends JPanel {

    static final int TICK_MS = 1000 / 15, SLOW_MS = 25, HELD_MS = 1000;
    static final String HELP = "Drag nodes in from the left, or double-click the canvas. Drag from socket to socket to connect.";

    final AlcNodeCanvas canvas;
    final AlcNodeBrowser browser;
    final AlcNodeStroke stroke = new AlcNodeStroke();
    final JLabel status = new JLabel(HELP);
    final JPanel properties = new JPanel();
    final JButton undo, redo, sample;
    final JToggleButton browse;
    final Timer timer;
    private final JSplitPane leftSplit, rightSplit;
    private final List<PinRow> rows = new ArrayList<PinRow>();
    private String rowsFor = "";
    private AlcGraphPins pins = new AlcGraphPins();
    private int tried = -1, pinsSeen = -1;
    private long ticked;
    private List<String> previewed = new ArrayList<String>();
    private boolean placing;

    AlcNodeView() {
        super(new BorderLayout(0, 4));
        canvas = new AlcNodeCanvas(new AlcGraphEdit(AlcGraph.read(AlcGraphBrushes.START), new Runnable() {

            public void run() {
            }
        }));
        browser = new AlcNodeBrowser(new AlcNodeBrowser.To() {

            private Point there(Component from, Point p) {
                return SwingUtilities.convertPoint(from, p, canvas);
            }

            public void over(AlcNodeBrowser.Line l, Component from, Point p) {
                if (l != null && l.saved != null) {
                    canvas.overGroup(l.saved, there(from, p));
                } else {
                    canvas.over(l == null ? null : l.type.id, there(from, p));
                }
            }

            public void drop(AlcNodeBrowser.Line l, Component from, Point p) {
                Point c = there(from, p);
                if (canvas.contains(c)) {
                    if (l.saved != null) {
                        canvas.putGroup(l.saved, c);
                    } else {
                        canvas.dropped(l.type.id, c);
                    }
                    canvas.requestFocusInWindow();
                } else {
                    canvas.over(null, c);
                }
            }

            public void add(AlcNodeBrowser.Line l) {
                if (l.saved != null) {
                    canvas.putGroup(l.saved, null);
                } else {
                    canvas.addMiddle(l.type.id);
                }
            }
        });
        canvas.onGroups = new Runnable() {

            public void run() {
                browser.saved();
            }
        };
        canvas.onSay = new Runnable() {

            public void run() {
                say();
            }
        };
        undo = button("Undo", "Undo the last change to the nodes (Ctrl+Z). The canvas has its own Undo", new Runnable() {

            public void run() {
                canvas.undo();
            }
        });
        redo = button("Redo", "Put back what Undo took away (Ctrl+Y)", new Runnable() {

            public void run() {
                canvas.redo();
            }
        });
        sample = button("Sample stroke", "Put back the stroke Kinseam tries brushes with", new Runnable() {

            public void run() {
                stroke.sample();
                AlcNodeView.this.look();
            }
        });
        stroke.onStroke = new Runnable() {

            public void run() {
                sample.setEnabled(stroke.isOwn());
            }
        };
        sample.setEnabled(false);
        browse = new JToggleButton("Node browser", AlcNodeBrowser.PREFS.getBoolean("browser", true));
        browse.setToolTipText("Show or hide the list of nodes at the left");
        browse.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                AlcNodeBrowser.PREFS.putBoolean("browser", browse.isSelected());
                place();
            }
        });

        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
        bar.add(browse);
        bar.add(undo);
        bar.add(redo);
        JPanel middle = new JPanel(new BorderLayout());
        middle.add(bar, BorderLayout.NORTH);
        middle.add(canvas, BorderLayout.CENTER);

        JPanel right = new JPanel(new BorderLayout(0, 6));
        JPanel test = new JPanel(new BorderLayout(0, 3)) {

            /** the stroke keeps its shape as the side is widened */
            @Override
            public Dimension getPreferredSize() {
                int w = Math.max(160, getParent() == null ? 0 : getParent().getWidth());
                return new Dimension(320, Math.min(360, w * 5 / 8) + sample.getPreferredSize().height + 6);
            }
        };
        test.add(stroke, BorderLayout.CENTER);
        JPanel under = new JPanel(new BorderLayout());
        JLabel tryIt = new JLabel("Test stroke: draw on it to try your own");
        tryIt.setFont(AlcNodeSkin.SMALL);
        under.add(tryIt, BorderLayout.CENTER);
        under.add(sample, BorderLayout.EAST);
        test.add(under, BorderLayout.SOUTH);
        right.add(test, BorderLayout.NORTH);
        properties.setLayout(new BoxLayout(properties, BoxLayout.Y_AXIS));
        JPanel top = new JPanel(new BorderLayout());
        top.add(properties, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(top);
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        right.add(scroll, BorderLayout.CENTER);
        right.setMinimumSize(new Dimension(160, 100));
        browser.setMinimumSize(new Dimension(120, 100));

        rightSplit = split(middle, right, 1);
        leftSplit = split(browser, rightSplit, 0);
        add(leftSplit, BorderLayout.CENTER);
        status.setFont(AlcNodeSkin.TEXT);
        status.setBorder(BorderFactory.createEmptyBorder(1, 4, 1, 4));
        status.setMinimumSize(new Dimension(10, 10));
        add(status, BorderLayout.SOUTH);
        remember(leftSplit, "browserWidth");
        remember(rightSplit, "rightWidth");

        key("ctrl Z", false);
        key("ctrl Y", true);
        key("ctrl shift Z", true);
        timer = new Timer(TICK_MS, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                tick();
            }
        });
        addHierarchyListener(new HierarchyListener() {

            public void hierarchyChanged(HierarchyEvent e) {
                if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) == 0) {
                    return;
                }
                if (isShowing()) {
                    timer.start();
                } else {
                    timer.stop();
                    browser.cancel();
                    for (PinRow r : rows) {
                        r.letGo();
                    }
                }
            }
        });
    }

    private static JButton button(String text, String tip, final Runnable r) {
        JButton b = new JButton(text);
        b.setToolTipText(tip);
        b.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                r.run();
            }
        });
        return b;
    }

    private void key(String stroke, final boolean again) {
        getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(KeyStroke.getKeyStroke(stroke), stroke);
        getActionMap().put(stroke, new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                if (again) {
                    canvas.redo();
                } else {
                    canvas.undo();
                }
            }
        });
    }

    // ---------------------------------------------------------------- the three parts' widths

    private static JSplitPane split(Component a, Component b, double grows) {
        JSplitPane s = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, true, a, b);
        s.setResizeWeight(grows);
        s.setBorder(null);
        s.setDividerSize(6);
        return s;
    }

    private void remember(final JSplitPane s, final String name) {
        s.addPropertyChangeListener(JSplitPane.DIVIDER_LOCATION_PROPERTY, new PropertyChangeListener() {

            public void propertyChange(PropertyChangeEvent e) {
                if (!placing && isShowing() && browse.isSelected() | s == rightSplit) {
                    AlcNodeBrowser.PREFS.putInt(name, s == leftSplit ? s.getDividerLocation()
                            : s.getWidth() - s.getDividerSize() - s.getDividerLocation());
                }
            }
        });
    }

    private void place() {
        placing = true;
        try {
            browser.setVisible(browse.isSelected());
            leftSplit.setDividerSize(browse.isSelected() ? 6 : 0);
            if (browse.isSelected()) {
                leftSplit.setDividerLocation(Math.max(120, Math.min(getWidth() / 2, AlcNodeBrowser.PREFS.getInt("browserWidth", 200))));
            }
            leftSplit.doLayout();
            int w = rightSplit.getWidth(), want = Math.max(160, Math.min(w / 2, AlcNodeBrowser.PREFS.getInt("rightWidth", 320)));
            rightSplit.setDividerLocation(w - rightSplit.getDividerSize() - want);
            rightSplit.doLayout();
        } finally {
            placing = false;
        }
    }

    private Dimension laid = new Dimension();

    @Override
    public void doLayout() {
        placing = true;
        super.doLayout();
        placing = false;
        if (getWidth() > 0 && !getSize().equals(laid)) {
            laid = getSize();
            place();
        }
    }

    // ---------------------------------------------------------------- the brush

    /** Show this brush. changed runs after every edit */
    void open(String name, AlcGraph g, Runnable changed) {
        open(name, "", g, null, changed);
    }

    private String shows;

    /** ...or one of its variations: base is what it is a variation of (null: this is Base) */
    void open(String name, String variation, AlcGraph g, AlcGraph base, final Runnable changed) {
        boolean stay = name.equals(shows) && canvas.edit() != null && canvas.edit().graph().sameNodes(g);
        shows = name;
        final AlcGraphEdit[] me = new AlcGraphEdit[1];
        me[0] = new AlcGraphEdit(g, new Runnable() {

            public void run() {
                changed.run();
                if (canvas.edit() == me[0]) {
                    canvas.repaint();
                    look();
                }
            }
        });
        pins = AlcGraphPins.of(name, variation);
        me[0].pins(pins);
        me[0].fixed(base == null ? null : "Every variation has the same nodes and wires: change them in Base.");
        canvas.open(me[0], base, stay);
        tried = -1;
        status.setText(HELP);
        status.setForeground(null);
        look();
    }

    /** The Lab went on to a slider brush */
    void shut() {
        canvas.cancel();
        browser.cancel();
    }

    /** for the live tests: sockets as "node.port", the browser's nodes in sight, and the status line */
    void where(java.util.Map<String, Object> m) {
        java.util.Map<String, Object> s = new java.util.LinkedHashMap<String, Object>(), l = new java.util.LinkedHashMap<String, Object>();
        for (AlcGraph.Node n : canvas.edit().graph().nodes) {
            for (AlcNodeBox.Row r : canvas.box(n.id).rows) {
                Point p = r.port == null || !r.of.id.equals(n.id) ? null : canvas.socketAt(n.id, r.port);
                if (p != null) {
                    s.put(n.id + "." + r.port, AlcBrushLabWindow.onScreen(canvas, p));
                }
            }
        }
        for (int i = 0; i < browser.model.size(); i++) {
            java.awt.Rectangle b = browser.list.getCellBounds(i, i);
            if (browser.model.get(i).name() != null && browser.list.getVisibleRect().contains(b)) {
                l.put(browser.model.get(i).name(), AlcBrushLabWindow.onScreen(browser.list, new Point(b.x + 40, b.y + b.height / 2)));
            }
        }
        java.util.Map<String, Object> files = new java.util.LinkedHashMap<String, Object>();
        for (AlcGraph.Node n : canvas.edit().graph().nodes) {
            if (AlcNodes.SVG.equals(n.type) && canvas.fileAt(n.id) != null) {
                files.put(n.id, AlcBrushLabWindow.onScreen(canvas, canvas.fileAt(n.id)));
            }
        }
        m.put("files", files);
        java.util.Map<String, Object> pictures = new java.util.LinkedHashMap<String, Object>();
        for (String id : canvas.previewed()) {
            java.awt.Rectangle r = canvas.previewAt(id);
            List<Object> at = AlcBrushLabWindow.onScreen(canvas, r.getLocation());
            at.add(r.width);
            at.add(r.height);
            pictures.put(id, at);
        }
        m.put("previews", pictures);
        java.util.Map<String, Object> groups = new java.util.LinkedHashMap<String, Object>();
        for (AlcGraph.Group q : canvas.edit().graph().groups) {
            groups.put(q.name, AlcBrushLabWindow.onScreen(canvas, q.open ? canvas.frameAt() : canvas.titleAt(q.id)));
        }
        m.put("groups", groups);
        m.put("selected", new ArrayList<Object>(canvas.chosen()));
        List<Object> t = AlcBrushLabWindow.onScreen(stroke, new Point());
        t.add(stroke.getWidth());
        t.add(stroke.getHeight());
        m.put("stroke", t);
        m.put("sockets", s);
        m.put("browser", l);
        m.put("search", AlcBrushLabWindow.onScreen(browser.seek, new Point(20, 8)));
        List<Object> c = AlcBrushLabWindow.onScreen(canvas, new Point());
        c.add(canvas.getWidth());
        c.add(canvas.getHeight());
        m.put("canvas", c);
        m.put("status", status.getText());
    }

    /** The buttons, Properties and test stroke follow the brush */
    private void look() {
        undo.setEnabled(canvas.edit().canUndo());
        redo.setEnabled(canvas.edit().canRedo());
        fillPins();
    }

    private void say() {
        AlcGraphEdit e = canvas.edit();
        String s = e.said();
        status.setText(s == null || s.length() == 0 ? HELP : s);
        status.setToolTipText(status.getText());
        status.setForeground(e.refused() ? AlcTheme.bad() : null);
        undo.setEnabled(e.canUndo());
        redo.setEnabled(e.canRedo());
    }

    /** 15 times a second while the Lab shows it */
    void tick() {
        long now = AlcTime.ms();
        Window w = SwingUtilities.getWindowAncestor(this);
        for (Container c = w; c != null; c = c.getParent()) {
            if (c instanceof Frame && (((Frame) c).getExtendedState() & Frame.ICONIFIED) != 0) {
                return;
            }
        }
        if (AlcPerf.getMsPerRender() > SLOW_MS && now - ticked < HELD_MS && now >= ticked) {
            return;   // drawing comes first: once a second is enough while it is busy
        }
        ticked = now;
        List<String> also = canvas.previewed();
        if (tried != canvas.edit().looks()) {
            tried = canvas.edit().looks();
            previewed = also;
            stroke.brush(canvas.edit().graph(), pins, also);
        } else if (!also.equals(previewed)) {
            previewed = also;
            stroke.also(also);
        }
        stroke.step(now);
        canvas.live(stroke.run());
        canvas.previews(stroke.run(), stroke.view(), stroke.canvas(), now);
        if (pinsSeen != pins.version()) {
            pinsSeen = pins.version();
            for (PinRow r : rows) {
                r.read();
            }
            canvas.repaint();   // moved on the toolbar, by MIDI or by Claude
        }
    }

    // ---------------------------------------------------------------- Properties

    /** the pins, in the order the toolbar has them */
    private List<AlcGraph.Node> pinned() {
        List<AlcGraph.Node> l = new ArrayList<AlcGraph.Node>(), rest = new ArrayList<AlcGraph.Node>();
        for (AlcGraph.Node n : canvas.edit().graph().nodes) {
            if (AlcNodes.isPin(n.type)) {
                int at = 0;
                while (n.pin >= 1 && at < l.size() && l.get(at).pin < n.pin) {
                    at++;
                }
                if (n.pin >= 1) {
                    l.add(at, n);
                } else {
                    rest.add(n);
                }
            }
        }
        l.addAll(rest);
        return l;
    }

    private void fillPins() {
        AlcGraph g = canvas.edit().graph();
        List<AlcGraph.Node> l = pinned();
        StringBuilder b = new StringBuilder().append(System.identityHashCode(pins));
        for (AlcGraph.Node n : l) {
            b.append('|').append(n.id).append(' ').append(n.type).append(' ').append(n.pin).append(' ').append(g.pinName(n));
        }
        if (!b.toString().equals(rowsFor)) {
            rowsFor = b.toString();
            properties.removeAll();
            rows.clear();
            JLabel head = new JLabel("Properties");
            head.setFont(AlcNodeSkin.BOLD.deriveFont(14f));
            head.setForeground(AlcTheme.accent());
            head.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
            head.setAlignmentX(0);
            properties.add(head);
            for (AlcGraph.Node n : l) {
                PinRow r = new PinRow(n);
                rows.add(r);
                properties.add(r);
            }
            if (l.isEmpty()) {
                JLabel none = new JLabel("<html><div style='width:200px'>Nothing pinned yet. Right-click a wire and choose <b>Pin to properties</b> to have its slider here and on the toolbar.</div></html>");
                none.setFont(AlcNodeSkin.TEXT);
                none.setBorder(BorderFactory.createEmptyBorder(0, 6, 6, 6));
                none.setAlignmentX(0);
                properties.add(none);
            }
            properties.revalidate();
            properties.repaint();
        }
        for (PinRow r : rows) {
            r.read();
        }
    }

    /** the row of the pin with this id (for tests) */
    PinRow row(String id) {
        for (PinRow r : rows) {
            if (r.id.equals(id)) {
                return r;
            }
        }
        return null;
    }

    List<PinRow> rows() {
        return rows;
    }

    /** One pin: its name, its slider, and a colour pin's swatch */
    final class PinRow extends JPanel {

        final String id;
        final AlcNodes.Setting v, c;
        final JSlider slider;
        final JTextField box = new JTextField(5);
        final JButton swatch;
        private boolean reading, held;

        PinRow(AlcGraph.Node n) {
            super(new BorderLayout(4, 0));
            id = n.id;
            AlcNodes.Type t = AlcNodes.get(n.type);
            v = t.setting("v");
            c = AlcNodes.CPIN.equals(n.type) ? t.setting("c") : null;
            String name = canvas.edit().graph().pinName(n);
            setAlignmentX(0);
            setBorder(BorderFactory.createEmptyBorder(2, 6, 6, 6));
            JLabel l = new JLabel(name);
            l.setFont(AlcNodeSkin.TEXT);
            l.setMinimumSize(new Dimension(20, 10));
            l.setToolTipText(name + " (Pin " + n.pin + "). Right-click for MIDI Learn, its name and more");
            slider = new JSlider(Math.round(v.min * 100), Math.round(v.max * 100));
            slider.setToolTipText(v.tip);
            slider.getAccessibleContext().setAccessibleName(name + (c == null ? "" : ", take over"));
            slider.setPreferredSize(new Dimension(120, slider.getPreferredSize().height));
            box.setHorizontalAlignment(JTextField.RIGHT);
            box.getAccessibleContext().setAccessibleName(name + ", percent");
            box.setToolTipText("Type a number and press Enter (" + slider.getMinimum() + " to " + slider.getMaximum() + ")");
            slider.addChangeListener(new ChangeListener() {

                public void stateChanged(ChangeEvent e) {
                    if (!reading) {
                        AlcGraphEdit edit = canvas.edit();
                        if (slider.getValueIsAdjusting() && !held) {
                            held = true;
                            edit.begin();   // a drag is one undo step
                        }
                        put(slider.getValue());
                        if (!slider.getValueIsAdjusting()) {
                            letGo();
                            say();
                        }
                    }
                }
            });
            ActionListener typed = new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    float f = AlcGraph.number(box.getText().replace('%', ' ').trim());
                    if (!Float.isNaN(f)) {
                        put(Math.max(slider.getMinimum(), Math.min(slider.getMaximum(), Math.round(f))));
                    }
                    shown = -1;
                    read();
                }
            };
            box.addActionListener(typed);
            box.addFocusListener(new java.awt.event.FocusAdapter() {

                @Override
                public void focusLost(java.awt.event.FocusEvent e) {
                    read();
                }
            });
            JPanel top = new JPanel(new BorderLayout(4, 0));
            top.add(l, BorderLayout.CENTER);
            top.add(box, BorderLayout.EAST);
            if (c != null) {
                swatch = new JButton(new Swatch());
                swatch.setMargin(new java.awt.Insets(1, 2, 1, 2));
                swatch.setToolTipText("Choose the colour. Take over says how much of it covers the colour that comes in");
                swatch.getAccessibleContext().setAccessibleName(name + ", colour");
                swatch.addActionListener(new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        canvas.pick(id, c, swatch, new Point(0, swatch.getHeight()));
                    }
                });
                add(swatch, BorderLayout.WEST);
                JPanel both = new JPanel(new BorderLayout(4, 0));
                JLabel over = new JLabel(v.label);
                over.setFont(AlcNodeSkin.SMALL);
                both.add(over, BorderLayout.WEST);
                both.add(slider, BorderLayout.CENTER);
                add(both, BorderLayout.CENTER);
            } else {
                swatch = null;
                add(slider, BorderLayout.CENTER);
            }
            add(top, BorderLayout.NORTH);
            MouseAdapter menu = new MouseAdapter() {

                @Override
                public void mousePressed(MouseEvent e) {
                    if (SwingUtilities.isRightMouseButton(e) && canvas.edit().graph().node(id) != null) {
                        canvas.setSelected(id);
                        canvas.menu(id, v).show(e.getComponent(), e.getX(), e.getY());
                    }
                }
            };
            for (JComponent k : new JComponent[]{this, l, slider}) {
                k.addMouseListener(menu);
            }
            read();
        }

        @Override
        public Dimension getMaximumSize() {
            return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
        }

        private void put(int percent) {
            canvas.edit().set(id, "v", AlcRecipe.num(percent / 100f));
            say();
        }

        /** the end of a drag */
        void letGo() {
            if (held) {
                held = false;
                canvas.edit().end();
            }
        }

        /** show where it stands */
        void read() {
            AlcGraph.Node n = canvas.edit().graph().node(id);
            if (n == null) {
                return;
            }
            reading = true;
            try {
                int p = Math.round(canvas.value(n, v) * 100);
                if (!held && slider.getValue() != p) {
                    slider.setValue(p);
                }
                String say = p + "%";
                if (!say.equals(box.getText()) && (p != shown || !box.isFocusOwner())) {
                    box.setText(say);   // a number half typed stays, unless the pin moves
                }
                shown = p;
            } finally {
                reading = false;
            }
            if (swatch != null) {
                swatch.repaint();
            }
        }

        private int shown = -1;

        private final class Swatch implements Icon {

            public void paintIcon(Component on, Graphics g, int x, int y) {
                AlcGraph.Node n = canvas.edit().graph().node(id);
                Color k = n == null ? AlcNodeSkin.WELL : canvas.colour(n, c);
                g.setColor(k);
                g.fillRect(x, y, 34, 16);
                g.setColor(AlcTheme.line());
                g.drawRect(x, y, 33, 15);
            }

            public int getIconWidth() {
                return 34;
            }

            public int getIconHeight() {
                return 16;
            }
        }
    }
}
