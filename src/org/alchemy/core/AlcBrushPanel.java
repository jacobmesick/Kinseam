/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.prefs.Preferences;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/**
 * Kinseam: the Brushes panel.
 *
 * A side window that snaps to the right edge of the main window. The top half is a grid
 * of brush icons - every tile the same size, wrapping onto the next row as the panel is
 * made wider or narrower. The bottom half, Properties, holds the controls of the brush
 * that is selected (the same controls the sub-toolbar shows when the panel is closed).
 * Open and close it with the Create button or the K key.
 */
final class AlcBrushPanel extends JDialog implements AlcConstants {

    private static final Preferences PREFS = Preferences.userRoot().node("org/alchemy/brushpanel");
    private static final int TILE = 60, THUMB = 51, ICON = 32, SNAP = 40, MIN_W = 120;
    /** List view: a row is as tall as a tile's picture; its preview fills three quarters of it */
    private static final int ROW_H = THUMB;
    private static final float ROW_PREVIEW = 0.75f;
    /** The frame of a brush's clip shown while its row is still */
    static final int STILL_FRAME = 30;
    /** Size of one frame of a brush's preview clip, and its frame rate */
    static final int CLIP_W = 230, CLIP_H = 110, CLIP_FPS = 12;
    private final List<Tile> tiles = new ArrayList<Tile>();
    private final List<Row> rows = new ArrayList<Row>();
    /** "list" (rows with a preview and the name) or "grid" (square tiles) */
    private boolean listView = !"grid".equals(PREFS.get("view", "list"));
    private final JPanel list;
    private JScrollPane gridScroll;
    private final java.util.Map<AlcModule, java.awt.image.BufferedImage> stills =
            java.util.Collections.synchronizedMap(new java.util.HashMap<AlcModule, java.awt.image.BufferedImage>());
    private javax.swing.Timer rowTimer;
    private JComponent viewSwitch;
    private final JPanel grid;
    private final JPanel body;
    private final JLabel title = new JLabel(" ");
    private final JTextArea about = new JTextArea();
    private final JSplitPane split;
    private final Preview preview = new Preview();
    /** Style, Over and Line Weight - every brush has them; lent by the toolbar while this panel is open */
    private final JPanel strokeRow = new JPanel(new WrapLayout(FlowLayout.LEFT, 0, 2));   // wraps if the panel is narrow
    /** The height the user dragged the panel to (0: as tall as the main window) */
    private int userHeight = PREFS.getInt("height", 0);
    /** The height Kinseam last gave the panel when docking it */
    private int placedHeight = -1;
    private AlcToolBarSubSection section;
    /** Stuck to the main window: follows it when it moves or changes size */
    private boolean docked = PREFS.getBoolean("docked", true);
    private boolean placing;

    AlcBrushPanel(Frame owner, List<AlcModule> brushes) {
        super(owner, "Brushes", false);
        setDefaultCloseOperation(HIDE_ON_CLOSE);
        Color bg = AlcTheme.bg(), surface = AlcTheme.highlight();

        // ------------------------------------------------ brush grid
        grid = new JPanel(new WrapLayout(FlowLayout.LEFT, 4, 4));
        grid.setBackground(surface);
        // ------------------------------------------------ brush list (same brushes, as rows)
        list = new ListPanel();
        list.setLayout(new BoxLayout(list, BoxLayout.PAGE_AXIS));
        list.setBackground(surface);
        list.setBorder(new EmptyBorder(4, 6, 4, 6));
        this.brushes = brushes;
        fill();
        // the artist's recipes are brushes too: follow them as they are saved, renamed and deleted
        AlcRecipes.addListener(new Runnable() {

            public void run() {
                SwingUtilities.invokeLater(new Runnable() {

                    public void run() {
                        if (!AlcRecipes.userNames().equals(shownRecipes)) {
                            fill();
                        }
                        markSelected();
                        if (isOpen()) {
                            AlcBrushEntries.Entry cur = AlcBrushEntries.current();
                            if (cur != null && section != null && section.getModule() == cur.module) {
                                title.setText(titleOf(cur));
                            }
                        }
                    }
                });
            }
        });
        gridScroll = scroller(listView ? list : grid, surface);
        // (the stills are read by the brush list on the left)
        // the selected row and the one under the pen play their clip
        rowTimer = new javax.swing.Timer(1000 / CLIP_FPS, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (!listView || !isOpen()) {
                    return;
                }
                for (Row r : rows) {
                    if (r.isSelected() || r.hover) {
                        r.tick();
                    }
                }
            }
        });

        // ------------------------------------------------ properties
        title.setFont(FONT_MEDIUM.deriveFont(Font.BOLD, 13f));
        title.setForeground(AlcTheme.accent());
        about.setEditable(false);
        about.setFocusable(false);
        about.setLineWrap(true);
        about.setWrapStyleWord(true);
        about.setOpaque(true);
        about.setBackground(bg);
        about.setFont(FONT_SMALL);
        about.setForeground(AlcTheme.textDim());
        about.setBorder(new EmptyBorder(2, 0, 6, 0));
        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        JPanel titleRow = new JPanel(new BorderLayout(6, 0));
        titleRow.setOpaque(false);
        titleRow.add(title, BorderLayout.CENTER);
        JButton edit = new JButton("Edit...");
        edit.setFont(FONT_SMALL);
        edit.setFocusable(false);
        edit.setMargin(new Insets(1, 6, 1, 6));
        edit.setToolTipText("Open this brush in the Brush Lab: its settings, music wires and presets (a Brush Lab brush: its layers and wires)");
        edit.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                AlcBrushLabWindow.openFor(current());
            }
        });
        titleRow.add(edit, BorderLayout.EAST);
        head.add(titleRow, BorderLayout.NORTH);
        head.add(about, BorderLayout.CENTER);

        body = new JPanel(new GridBagLayout());
        body.setOpaque(false);
        JPanel props = new JPanel(new BorderLayout()) {

            @Override
            public Dimension getPreferredSize() {
                // track the viewport's width so the description wraps
                Dimension d = super.getPreferredSize();
                Container p = getParent();
                if (p instanceof JViewport) {
                    d.width = Math.max(MIN_W, p.getWidth());
                }
                return d;
            }
        };
        props.setBackground(bg);
        props.setBorder(new EmptyBorder(8, 10, 10, 10));
        props.add(head, BorderLayout.NORTH);
        props.add(body, BorderLayout.CENTER);
        JScrollPane propScroll = scroller(props, bg);

        JPanel lower = new JPanel(new BorderLayout());
        lower.setBackground(bg);
        strokeRow.setOpaque(false);
        strokeRow.setBorder(new EmptyBorder(0, 4, 6, 4));
        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.PAGE_AXIS));
        JPanel previewBox = titled("PREVIEW", preview, bg);
        top.add(previewBox);
        top.add(titled("STROKE", strokeRow, bg));
        // Kinseam: right-click the PREVIEW title (or the panel's background): inside the window or its own
        java.awt.event.MouseAdapter placeClick = new java.awt.event.MouseAdapter() {

            @Override
            public void mousePressed(java.awt.event.MouseEvent e) {
                if (e.isPopupTrigger() || SwingUtilities.isRightMouseButton(e)) {
                    placeMenu().show(e.getComponent(), e.getX(), e.getY());
                }
            }
        };
        java.awt.Component previewTitle = ((BorderLayout) previewBox.getLayout()).getLayoutComponent(BorderLayout.NORTH);
        if (previewTitle != null) {
            previewTitle.addMouseListener(placeClick);
        }
        top.addMouseListener(placeClick);
        lower.addMouseListener(placeClick);
        lower.add(top, BorderLayout.NORTH);
        lower.add(titled("PROPERTIES", propScroll, bg), BorderLayout.CENTER);
        // BRUSHES, with the Tiles / List switch under the title
        JPanel brushesTop = titled("BRUSHES", gridScroll, surface);
        JPanel switchRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        switchRow.setOpaque(false);
        switchRow.setBorder(new EmptyBorder(0, 0, 6, 0));
        viewSwitch = new ViewSwitch();
        switchRow.add(viewSwitch);
        JPanel north = new JPanel(new BorderLayout());
        north.setOpaque(false);
        north.add(((BorderLayout) brushesTop.getLayout()).getLayoutComponent(BorderLayout.NORTH), BorderLayout.NORTH);
        north.add(switchRow, BorderLayout.SOUTH);
        brushesTop.add(north, BorderLayout.NORTH);
        // Kinseam: the brushes themselves are listed on the left now (the BRUSHES tab, key L); this
        // panel keeps Preview, Stroke and Properties for the brush in use. The tiles stay built
        // (unseen) so nothing that reads them changes.
        split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, brushesTop, new JPanel());
        split.setBorder(null);
        split.setDividerSize(6);
        split.setResizeWeight(0.45);
        split.setContinuousLayout(true);
        setContentPane(lower);

        // ------------------------------------------------ size and docking
        int w = Math.max(MIN_W, PREFS.getInt("width", 250));
        setSize(w, Math.max(400, owner.getHeight()));
        setMinimumSize(new Dimension(MIN_W, 240));
        int div = PREFS.getInt("divider", -1);
        if (div > 0) {
            split.setDividerLocation(div);
        } else {
            split.setDividerLocation(0.45);
        }
        addComponentListener(new ComponentAdapter() {

            @Override
            public void componentMoved(ComponentEvent e) {
                if (placing || !isVisible()) {
                    return;
                }
                // dragged close to the dock spot: snap to it; dragged away: float free
                Rectangle d = dockBounds();
                boolean near = Math.abs(getX() - d.x) < SNAP && Math.abs(getY() - d.y) < SNAP * 2;
                if (near != docked) {
                    docked = near;
                    PREFS.putBoolean("docked", docked);
                }
                if (docked && (getX() != d.x || getY() != d.y)) {
                    dock();
                } else if (!docked) {
                    // Kinseam: a floating panel reopens where it was left
                    PREFS.putInt("x", getX());
                    PREFS.putInt("y", getY());
                    AlcWindowMemory.flushSoon();
                }
            }

            @Override
            public void componentResized(ComponentEvent e) {
                if (placing || !isVisible()) {
                    return;
                }
                PREFS.putInt("width", getWidth());
                // the bottom edge stays where the user drags it, docked or not
                // (sizes Kinseam set itself while docking don't count)
                if (getHeight() != placedHeight) {
                    userHeight = getHeight();
                    PREFS.putInt("height", userHeight);
                }
                AlcWindowMemory.flushSoon();
                grid.revalidate();
                if (docked) {
                    dock();
                }
            }
        });
        owner.addComponentListener(new ComponentAdapter() {

            @Override
            public void componentMoved(ComponentEvent e) {
                if (docked && isVisible()) {
                    dock();
                }
            }

            @Override
            public void componentResized(ComponentEvent e) {
                if (docked && isVisible()) {
                    dock();
                }
            }
        });
        split.addPropertyChangeListener(JSplitPane.DIVIDER_LOCATION_PROPERTY, new java.beans.PropertyChangeListener() {

            public void propertyChange(java.beans.PropertyChangeEvent evt) {
                if (isOpen()) {
                    PREFS.putInt("divider", split.getDividerLocation());
                }
            }
        });
        // close with Escape; the app's own shortcuts (1-9 for brushes etc.) still work in here
        getRootPane().getActionMap().setParent(((JFrame) owner).getRootPane().getActionMap());

        // Kinseam: or inside the main window's right edge
        host = new AlcSideBay.Host(this, AlcWindow.rightBay);
        ((javax.swing.JComponent) getContentPane()).putClientProperty(AlcSideBay.ACTIONS, new AlcSideBay.TabActions() {

            public String otherSide() {
                return null;
            }

            public void move() {
            }

            public void ownWindow() {
                setInside(false);
            }

            public void close() {
                AlcBrushPanel.this.close();
            }
        });
        if (host.canGoInside()) {
            host.bay().setOnSeparate(new Runnable() {

                public void run() {
                    setInside(false);
                }
            });
            if (PREFS.getBoolean("inside", false)) {
                host.moveIn();
            }
        }
    }

    // ---------------------------------------------------------------- inside the window or its own

    private final AlcSideBay.Host host;

    /** sitting inside the main window's right edge (not a window of its own) */
    boolean isInside() {
        return host.isInside();
    }

    /** open: showing in its window, or in the bay */
    boolean isOpen() {
        return host.isOpen();
    }

    /** move into the main window's right edge, or back into a window of its own; stays open if open */
    void setInside(boolean in) {
        if (in == host.isInside() || (in && !host.canGoInside())) {
            return;
        }
        boolean was = isOpen();
        if (was) {
            close();
        }
        if (in) {
            host.moveIn();
        } else {
            host.moveOut();
        }
        PREFS.putBoolean("inside", in);
        AlcWindowMemory.flushSoon();
        AlcMenuBar.sidePanelsChanged();
        if (was) {
            open();
        }
    }

    /** right-click on the PREVIEW title */
    private javax.swing.JPopupMenu placeMenu() {
        javax.swing.JPopupMenu menu = new javax.swing.JPopupMenu();
        final boolean in = isInside();
        javax.swing.JMenuItem item = new javax.swing.JMenuItem(in ? "Separate window" : "Inside the window");
        item.setToolTipText(in ? "Put the Brushes panel back in a window of its own"
                : "Put the Brushes panel inside the main window's right edge (covers the edge of the canvas; the canvas keeps its size)");
        item.setEnabled(in || host.canGoInside());
        item.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                setInside(!in);
            }
        });
        menu.add(item);
        return menu;
    }

    // ---------------------------------------------------------------- open / close

    void toggle() {
        if (isOpen()) {
            close();
        } else {
            open();
        }
    }

    void open() {
        if (host.isInside()) {
            host.show();
        } else {
            copyShortcuts();
            if (docked) {
                dock();
            } else {
                Point p = new Point(PREFS.getInt("x", 0), PREFS.getInt("y", 0));
                if (!onScreen(p)) {
                    docked = true;
                    dock();
                } else {
                    // floating: back where it was left, at the size it was
                    placing = true;
                    setBounds(p.x, p.y, getWidth(), userHeight > 0 ? userHeight : getHeight());
                    placing = false;
                }
            }
            setVisible(true);
        }
        preview.start();
        // (the rows are not shown any more: their clip timer stays off)
        PREFS.putBoolean("open", true);
        Alchemy.toolBar.brushPanelChanged();
        getOwner().requestFocus();
    }

    void close() {
        if (host.isInside()) {
            host.hide();
        } else {
            PREFS.putInt("x", getX());
            PREFS.putInt("y", getY());
            setVisible(false);
        }
        preview.stop();
        rowTimer.stop();
        PREFS.putBoolean("open", false);
        showSection(null);
        Alchemy.toolBar.brushPanelChanged();
    }

    @Override
    protected void processWindowEvent(WindowEvent e) {
        if (e.getID() == WindowEvent.WINDOW_CLOSING) {
            close();
            return;
        }
        super.processWindowEvent(e);
    }

    /** Was the panel open when Kinseam last closed? (open the first time) */
    static boolean wasOpen() {
        return PREFS.getBoolean("open", true);
    }

    // ---------------------------------------------------------------- properties

    /**
     * Show a brush's controls in the Properties box. The controls are moved here from the
     * sub-toolbar section, and handed back when another brush is chosen or the panel closes.
     * @param s the create module's section, or null to empty the box
     */
    void showSection(AlcToolBarSubSection s) {
        if (section != null && section != s) {
            section.restoreControls();
        }
        section = s;
        body.removeAll();
        dashboard.removeAll();
        if (s != null && isOpen()) {
            s.setInPanel(true);   // (the brush shows all its pins here, and its hint)
            GridBagConstraints g = new GridBagConstraints();
            g.gridx = 0;
            g.anchor = GridBagConstraints.WEST;
            g.weightx = 1;
            g.insets = new Insets(3, 0, 3, 0);
            List<Component> rest = new ArrayList<Component>();
            for (Component c : s.getControls()) {
                if (isDashboard(c)) {
                    if (c instanceof AlcSubSlider) {
                        ((AlcSubSlider) c).setTrackSize(DASH_W, DASH_H);
                    }
                    dashboard.add(c, g);
                } else {
                    rest.add(c);
                }
            }
            if (dashboard.getComponentCount() > 0) {
                // the brush's live controls first, larger, in a gold-edged box; everything else under All settings
                GridBagConstraints f = new GridBagConstraints();
                f.gridx = 0;
                f.weightx = 1;
                f.fill = GridBagConstraints.HORIZONTAL;
                f.insets = new Insets(0, 0, 8, 0);
                body.add(dashBox, f);
                f.insets = new Insets(0, 0, 2, 0);
                body.add(allSettings, f);
            }
            for (Component c : rest) {
                body.add(c, g);
            }
            g.weighty = 1;
            body.add(Box.createGlue(), g);
            AlcBrushEntries.Entry cur = AlcBrushEntries.current();
            title.setText(cur != null && cur.module == s.getModule() ? titleOf(cur) : s.getModule().getName());
            String d = s.getModule().getDescription();
            about.setText(d == null ? "" : d);
        } else {
            AlcModule m = current();
            title.setText(m != null ? m.getName() : " ");
            about.setText(m != null && m.getDescription() != null ? m.getDescription() : "");
        }
        markSelected();
        preview.show(current());
        body.revalidate();
        body.repaint();
    }

    /** the Dashboard's slider size (the toolbar's is 75 x 15) */
    static final int DASH_W = 120, DASH_H = 20;
    /** the brush's live controls (its pins, its Variation list) at the top of Properties */
    private final JPanel dashboard = new JPanel(new GridBagLayout());
    private final JPanel dashBox = dashBox(dashboard);
    private final JLabel allSettings = sectionLabel("ALL SETTINGS", null);

    private static boolean isDashboard(Component c) {
        return c instanceof JComponent && Boolean.TRUE.equals(((JComponent) c).getClientProperty(AlcToolBarSubSection.DASHBOARD));
    }

    private static JLabel sectionLabel(String text, Color colour) {
        JLabel l = new JLabel(text);
        l.setFont(FONT_SMALL_BOLD);
        l.setForeground(colour != null ? colour : AlcTheme.textDim());
        return l;
    }

    private static JPanel dashBox(JPanel content) {
        JPanel box = new JPanel(new BorderLayout());
        box.setOpaque(false);
        box.setBorder(javax.swing.BorderFactory.createCompoundBorder(
                javax.swing.BorderFactory.createMatteBorder(0, 3, 0, 0, AlcTheme.accent()),
                new EmptyBorder(2, 8, 4, 0)));
        JLabel t = sectionLabel("DASHBOARD", AlcTheme.accent());
        t.setToolTipText("This brush's pinned settings: they change the strokes you draw next (pin more in the Brush Lab: right-click a setting > Pin to the toolbar)");
        t.setBorder(new EmptyBorder(0, 0, 3, 0));
        box.add(t, BorderLayout.NORTH);
        content.setOpaque(false);
        box.add(content, BorderLayout.CENTER);
        return box;
    }

    /** Kinseam MCP: what Properties shows now - the Dashboard's controls and the rest (each: label, kind, width) */
    java.util.Map<String, Object> layoutReport() {
        List<Object> d = new ArrayList<Object>(), r = new ArrayList<Object>();
        if (section != null && isOpen()) {
            for (Component c : section.getControls()) {
                if (c.isVisible() && c.getParent() != null) {
                    (c.getParent() == dashboard ? d : r).add(describe(c));
                }
            }
        }
        java.util.Map<String, Object> m = new java.util.LinkedHashMap<String, Object>();
        m.put("dashboard", d);
        m.put("settings", r);
        return m;
    }

    private static Object describe(Component c) {
        String label, kind;
        int w = 0;
        if (c instanceof AlcSubSlider) {
            label = ((AlcSubSlider) c).getLabel();
            kind = "slider";
            w = ((AlcSubSlider) c).getTrackWidth();
        } else if (c instanceof AlcSubSwatch) {
            label = ((AlcSubSwatch) c).getLabel();
            kind = "colour";
        } else if (c instanceof AlcSubComboBox) {
            label = ((AlcSubComboBox) c).getLabel();
            kind = "list";
        } else if (c instanceof JLabel) {
            label = ((JLabel) c).getText();
            kind = "hint";
        } else if (c instanceof javax.swing.AbstractButton) {
            label = ((javax.swing.AbstractButton) c).getText();
            kind = "button";
        } else {
            label = c.getName();
            kind = "other";
        }
        return org.alchemy.mcp.Json.obj("label", label, "kind", kind, "width", w);
    }

    /** The modules this panel lists (the artist's recipe brushes follow them) */
    private final List<AlcModule> brushes;
    /** The recipe brushes now in the panel */
    private List<String> shownRecipes = java.util.Collections.emptyList();

    /** (Re)build the tiles and rows: every module, then a recipe brush per recipe of the artist's */
    private void fill() {
        grid.removeAll();
        list.removeAll();
        tiles.clear();
        rows.clear();
        List<AlcBrushEntries.Entry> entries = new ArrayList<AlcBrushEntries.Entry>();
        AlcModule lab = null;
        for (AlcModule m : brushes) {
            entries.add(new AlcBrushEntries.Entry(m, null));
            if (AlcBrushEntries.LAB.equals(m.getName())) {
                lab = m;
            }
        }
        shownRecipes = new ArrayList<String>(AlcRecipes.userNames());
        if (lab != null) {
            for (String r : shownRecipes) {
                AlcBrushEntries.Entry e = AlcBrushEntries.find(r);
                if (e != null && e.isRecipe()) {   // a module of the same name wins
                    entries.add(e);
                }
            }
        }
        ButtonGroup group = new ButtonGroup(), rowGroup = new ButtonGroup();
        for (AlcBrushEntries.Entry e : entries) {
            Tile t = new Tile(e);
            group.add(t);
            tiles.add(t);
            grid.add(t);
            Row r = new Row(e);
            rowGroup.add(r);
            rows.add(r);
            list.add(r);
            list.add(Box.createVerticalStrut(4));
        }
        grid.revalidate();
        grid.repaint();
        list.revalidate();
        list.repaint();
    }

    /** The properties title: a recipe brush shows its own name */
    private static String titleOf(AlcBrushEntries.Entry e) {
        return e.isRecipe() ? e.recipe + "  -  Brush Lab" : e.module.getName();
    }

    private AlcModule current() {
        int i = Alchemy.plugins.currentCreate;
        return i >= 0 && i < Alchemy.plugins.creates.length ? Alchemy.plugins.creates[i] : null;
    }

    private void markSelected() {
        AlcBrushEntries.Entry cur = AlcBrushEntries.current();
        for (Tile t : tiles) {
            if (t.entry.equals(cur) && !t.isSelected()) {
                t.setSelected(true);
                t.scrollRectToVisible(new Rectangle(0, 0, t.getWidth(), t.getHeight()));
            }
        }
        for (Row r : rows) {
            if (r.entry.equals(cur) && !r.isSelected()) {
                r.setSelected(true);
                r.scrollRectToVisible(new Rectangle(0, 0, r.getWidth(), r.getHeight()));
            }
        }
    }

    /** Switch between the list and the tiles (remembered) */
    private void setListView(boolean on) {
        if (on == listView) {
            return;
        }
        listView = on;
        PREFS.put("view", on ? "list" : "grid");
        gridScroll.setViewportView(on ? list : grid);
        gridScroll.revalidate();
        gridScroll.repaint();
        if (viewSwitch != null) {
            viewSwitch.repaint();
        }
        markSelected();
    }

    /** Still pictures for the rows: one frame of each brush's clip, read in the background */
    private void loadStills(final List<AlcModule> brushes) {
        Thread t = new Thread(new Runnable() {

            public void run() {
                for (AlcModule m : brushes) {
                    java.awt.image.BufferedImage sheet = loadPreview(m, "anim", "jpg");
                    if (sheet == null) {
                        continue;
                    }
                    int frames = sheet.getHeight() / CLIP_H;
                    int f = Math.min(STILL_FRAME, Math.max(0, frames - 1));
                    java.awt.image.BufferedImage still = new java.awt.image.BufferedImage(CLIP_W, CLIP_H, java.awt.image.BufferedImage.TYPE_INT_RGB);
                    Graphics2D g = still.createGraphics();
                    g.drawImage(sheet, 0, 0, CLIP_W, CLIP_H, 0, f * CLIP_H, CLIP_W, (f + 1) * CLIP_H, null);
                    g.dispose();
                    stills.put(m, still);
                }
                SwingUtilities.invokeLater(new Runnable() {

                    public void run() {
                        list.repaint();
                    }
                });
            }
        }, "Kinseam brush stills");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    /** Where the toolbar puts Style, Over and Line Weight while the panel is open */
    JPanel strokeRow() {
        return strokeRow;
    }

    // ---------------------------------------------------------------- docking

    /** Where the panel sits when docked: just right of the main window, or over its
     *  right side when there is no room on the screen (full screen, maximised) */
    private Rectangle dockBounds() {
        Window o = getOwner();
        Rectangle w = o.getBounds();
        GraphicsConfiguration gc = o.getGraphicsConfiguration();
        Rectangle scr = gc.getBounds();
        Insets in = Toolkit.getDefaultToolkit().getScreenInsets(gc);
        Rectangle area = new Rectangle(scr.x + in.left, scr.y + in.top, scr.width - in.left - in.right, scr.height - in.top - in.bottom);
        int width = Math.max(MIN_W, getWidth());
        int x = w.x + w.width;
        if (x + width > area.x + area.width) {
            x = Math.min(w.x + w.width, area.x + area.width) - width;
        }
        int y = Math.max(area.y, w.y);
        int bottom = Math.min(area.y + area.height, w.y + w.height);
        int h = userHeight > 0 ? userHeight : bottom - y;
        h = Math.min(h, area.y + area.height - y);
        return new Rectangle(x, y, width, Math.max(240, h));
    }

    private void dock() {
        placing = true;
        Rectangle b = dockBounds();
        placedHeight = b.height;
        setBounds(b);
        placing = false;
    }

    private static boolean onScreen(Point p) {
        for (GraphicsDevice d : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
            if (d.getDefaultConfiguration().getBounds().contains(p.x + 20, p.y + 20)) {
                return true;
            }
        }
        return false;
    }

    /** Let the app's keyboard shortcuts work while this window has focus */
    private void copyShortcuts() {
        InputMap from = ((JFrame) getOwner()).getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        InputMap to = getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        KeyStroke[] keys = from.allKeys();
        if (keys != null) {
            for (KeyStroke k : keys) {
                to.put(k, from.get(k));
            }
        }
    }

    // ---------------------------------------------------------------- pieces

    private static JScrollPane scroller(JComponent c, Color bg) {
        JScrollPane s = new JScrollPane(c, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        s.setBorder(null);
        s.getViewport().setBackground(bg);
        s.getVerticalScrollBar().setUnitIncrement(16);
        return s;
    }

    private static JPanel titled(String name, JComponent content, Color bg) {
        JLabel l = new JLabel(name);
        l.setFont(FONT_SMALL_BOLD);
        l.setForeground(AlcTheme.textDim());
        l.setBorder(new EmptyBorder(6, 10, 5, 10));
        JPanel p = new JPanel(new BorderLayout());
        p.setBackground(bg);
        p.add(l, BorderLayout.NORTH);
        p.add(content, BorderLayout.CENTER);
        JPanel line = new JPanel();
        line.setBackground(AlcTheme.line());
        line.setPreferredSize(new Dimension(1, 1));
        p.add(line, BorderLayout.SOUTH);
        return p;
    }

    /** One brush: its icon in a square tile, the name in the tooltip */
    /** Kinseam cost meter: a small dot, green / amber / red */
    private static void costDot(Graphics2D g2, AlcModule m, int x, int y) {
        if (m == null) {
            return;
        }
        g2.setColor(new Color(0, 0, 0, 150));
        g2.fillOval(x - 1, y - 1, 8, 8);
        g2.setColor(AlcBrushCost.color(m));
        g2.fillOval(x, y, 6, 6);
    }

    private static String tip(AlcBrushEntries.Entry e) {
        if (e.isRecipe()) {
            return "<html><b>" + e.recipe + "</b><br>A Brush Lab brush of yours<br><small>"
                    + AlcBrushCost.describe(e.module) + "</small></html>";
        }
        return tip(e.module);
    }

    /** A small "Lab" mark on recipe brushes */
    private static void labMark(Graphics2D g2, int x, int y) {
        g2.setFont(FONT_SMALL.deriveFont(Font.BOLD, 9f));
        FontMetrics fm = g2.getFontMetrics();
        int w = fm.stringWidth("LAB") + 8, h = fm.getAscent() + 3;
        g2.setColor(new Color(0, 0, 0, 150));
        g2.fillRoundRect(x, y, w, h, 6, 6);
        g2.setColor(AlcTheme.accent());
        g2.drawRoundRect(x, y, w - 1, h - 1, 6, 6);
        g2.drawString("LAB", x + 4, y + fm.getAscent() + 1);
    }

    private static String tip(AlcModule m) {
        return "<html><b>" + m.getName() + "</b>" + (m.getDescription() != null ? "<br>" + m.getDescription() : "")
                + "<br><small>" + AlcBrushCost.describe(m) + "</small></html>";
    }

    private final class Tile extends JToggleButton {

        final AlcBrushEntries.Entry entry;
        private final AlcModule module;
        private boolean hover;
        /** The brush's thumbnail, or null to show its icon */
        private final Image thumb;

        @Override
        public String getToolTipText(java.awt.event.MouseEvent e) {
            return tip(entry);   // the cost line can change as the brush is used
        }

        Tile(final AlcBrushEntries.Entry en) {
            AlcModule m = en.module;
            this.entry = en;
            this.module = m;
            setToolTipText(tip(en));
            thumb = loadPreview(m, "thumb", "png");
            if (thumb == null) {
                setIcon(scaled(AlcUtil.getImageIcon(m.getIconUrl())));
            }
            setPreferredSize(new Dimension(TILE, TILE));
            setFocusable(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setRolloverEnabled(true);
            addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    AlcBrushEntries.select(entry);
                    getOwner().requestFocus();
                }
            });
            addMouseListener(new MouseAdapter() {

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
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            int w = getWidth(), h = getHeight();
            int ix = (w - THUMB) / 2, iy = (h - THUMB) / 2;
            boolean sel = isSelected();
            if (sel) {
                // the brush in use: a soft gold glow round a gold frame
                Color a = AlcTheme.accent();
                for (int k = 3; k >= 1; k--) {
                    g2.setColor(new Color(a.getRed(), a.getGreen(), a.getBlue(), 28 * (4 - k)));
                    g2.setStroke(new BasicStroke(k * 2f));
                    g2.drawRoundRect(ix - 2, iy - 2, THUMB + 3, THUMB + 3, 10, 10);
                }
            }
            java.awt.geom.RoundRectangle2D clip = new java.awt.geom.RoundRectangle2D.Float(ix, iy, THUMB, THUMB, 8, 8);
            g2.setColor(AlcTheme.CELADON ? AlcTheme.LACQUER : new Color(0x0F1613));
            g2.fill(clip);
            Shape old = g2.getClip();
            g2.clip(clip);
            if (thumb != null) {
                g2.drawImage(thumb, ix, iy, THUMB, THUMB, null);
            } else {
                Icon ic = getIcon();
                if (ic != null) {
                    ic.paintIcon(this, g2, (w - ic.getIconWidth()) / 2, (h - ic.getIconHeight()) / 2);
                }
            }
            if (!sel && !hover) {
                // the others sit back a little so the chosen one stands out
                g2.setColor(new Color(0, 0, 0, 80));
                g2.fill(clip);
            }
            g2.setClip(old);
            costDot(g2, module, ix + THUMB - 9, iy + 4);
            if (entry.isRecipe()) {
                labMark(g2, ix + 3, iy + THUMB - 16);
            }
            if (sel) {
                g2.setColor(AlcTheme.accent());
                g2.setStroke(new BasicStroke(2f));
                g2.drawRoundRect(ix - 1, iy - 1, THUMB + 1, THUMB + 1, 9, 9);
            } else {
                g2.setColor(hover ? AlcTheme.textDim() : AlcTheme.line());
                g2.setStroke(new BasicStroke(1f));
                g2.drawRoundRect(ix, iy, THUMB - 1, THUMB - 1, 8, 8);
            }
            g2.dispose();
        }
    }

    /**
     * A brush's preview picture: "thumb" (a square, png) or "anim" (the clip's frames
     * stacked top to bottom, jpg). A brush can carry its own next to its icon
     * (data/preview-thumb.png, data/preview-anim.jpg); otherwise Kinseam's own are used.
     */
    static java.awt.image.BufferedImage loadPreview(AlcModule m, String kind, String ext) {
        java.util.List<java.net.URL> where = new ArrayList<java.net.URL>();
        try {
            java.net.URL icon = m.getIconUrl();
            if (icon != null) {
                where.add(new java.net.URL(icon, "preview-" + kind + "." + ext));
            }
        } catch (Exception e) {
        }
        java.net.URL own = AlcBrushPanel.class.getResource("/org/alchemy/data/previews/" + kind + "/" + m.getClass().getSimpleName() + "." + ext);
        if (own != null) {
            where.add(own);
        }
        for (java.net.URL u : where) {
            try {
                java.awt.image.BufferedImage im = javax.imageio.ImageIO.read(u);
                if (im != null) {
                    return im;
                }
            } catch (Exception e) {
            }
        }
        return null;
    }

    /** Brush clips in memory: a few at a time (the preview, the selected and the hovered row) */
    private static final java.util.LinkedHashMap<AlcModule, java.awt.image.BufferedImage> CLIPS =
            new java.util.LinkedHashMap<AlcModule, java.awt.image.BufferedImage>(8, 0.75f, true) {

                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<AlcModule, java.awt.image.BufferedImage> e) {
                    return size() > 6;
                }
            };
    private static final java.util.Set<AlcModule> NO_CLIP = new java.util.HashSet<AlcModule>();

    /** A brush's clip (frames stacked top to bottom), or null if it has none */
    static java.awt.image.BufferedImage clip(AlcModule m) {
        if (m == null || NO_CLIP.contains(m)) {
            return null;
        }
        java.awt.image.BufferedImage sheet = CLIPS.get(m);
        if (sheet == null) {
            sheet = loadPreview(m, "anim", "jpg");
            if (sheet != null) {
                CLIPS.put(m, sheet);
            } else {
                NO_CLIP.add(m);
            }
        }
        return sheet;
    }

    /** The current brush, moving: its clip plays on a loop while the panel is open */
    private static final class Preview extends JComponent {

        private final javax.swing.Timer timer;
        private AlcModule module;
        private java.awt.image.BufferedImage sheet;
        private int frame;
        // Kinseam live preview: a copy of the brush drawing sample strokes on its own canvas
        private AlcPreviewSandbox box;
        private java.awt.image.BufferedImage liveImage;
        private long liveAt, liveTook;
        private Object liveOf, liveAs;
        private long cycleStart;
        private final java.util.Set<String> failed = new java.util.HashSet<String>();
        private boolean live = PREFS.getBoolean("livePreview", true);
        private final javax.swing.Timer rebuild;
        /** The sandbox canvas is this much bigger than the box, so brush sizes look as on the canvas */
        private static final float SCALE = 1.6f;
        /** One sample stroke, a sine wave: start (ms), length (ms). It stays put once drawn;
         *  it is only drawn again if the brush lets it fade away completely. */
        private static final int[][] STROKES = {{150, 1100}};
        private long emptySince;
        /** Height the box was dragged to (0: from its width) */
        private int userH = PREFS.getInt("previewH", 0);
        private int dragFrom = -1, dragH;
        private final boolean[] down = new boolean[STROKES.length];
        private final float[] lastT = new float[STROKES.length];

        Preview() {
            setBorder(new EmptyBorder(0, 10, 8, 10));
            setToolTipText("Live preview: the brush drawing with your colour and settings, to the music. Right-click to switch it off or on.");
            addComponentListener(new ComponentAdapter() {

                private int lastW = -1, lastH = -1;

                @Override
                public void componentResized(ComponentEvent e) {
                    if (getWidth() != lastW || getHeight() != lastH) {
                        lastW = getWidth();
                        lastH = getHeight();
                        revalidate();   // keep the box's shape as the panel gets wider or narrower
                        if (dragFrom < 0) {
                            rebuild.restart();   // the stroke is sized to the box
                        }
                    }
                }
            });
            // drag the bottom edge to make the box taller or shorter
            java.awt.event.MouseAdapter resize = new java.awt.event.MouseAdapter() {

                private boolean nearEdge(java.awt.event.MouseEvent e) {
                    return e.getY() >= getHeight() - getInsets().bottom - 6;
                }

                @Override
                public void mouseMoved(java.awt.event.MouseEvent e) {
                    setCursor(java.awt.Cursor.getPredefinedCursor(nearEdge(e) ? java.awt.Cursor.S_RESIZE_CURSOR : java.awt.Cursor.DEFAULT_CURSOR));
                }

                @Override
                public void mousePressed(java.awt.event.MouseEvent e) {
                    if (javax.swing.SwingUtilities.isLeftMouseButton(e) && nearEdge(e)) {
                        dragFrom = e.getYOnScreen();
                        dragH = getHeight() - getInsets().top - getInsets().bottom;
                    }
                }

                @Override
                public void mouseDragged(java.awt.event.MouseEvent e) {
                    if (dragFrom >= 0) {
                        userH = Math.max(50, Math.min(420, dragH + e.getYOnScreen() - dragFrom));
                        revalidate();
                        Container top = getParent();
                        while (top != null && !(top instanceof javax.swing.JRootPane)) {
                            top.revalidate();
                            top = top.getParent();
                        }
                        repaint();
                    }
                }

                @Override
                public void mouseReleased(java.awt.event.MouseEvent e) {
                    if (dragFrom >= 0) {
                        dragFrom = -1;
                        PREFS.putInt("previewH", userH);
                        rebuild.restart();   // fit the stroke to the new size
                    }
                }
            };
            addMouseListener(resize);
            addMouseMotionListener(resize);
            addMouseListener(new java.awt.event.MouseAdapter() {

                @Override
                public void mousePressed(java.awt.event.MouseEvent e) {
                    if (javax.swing.SwingUtilities.isRightMouseButton(e)) {
                        javax.swing.JPopupMenu menu = new javax.swing.JPopupMenu();
                        final javax.swing.JCheckBoxMenuItem item = new javax.swing.JCheckBoxMenuItem("Live preview", live);
                        item.setToolTipText("Off: show the recorded clip instead (saves a little computer power)");
                        item.addActionListener(new ActionListener() {

                            public void actionPerformed(ActionEvent ev) {
                                live = item.isSelected();
                                PREFS.putBoolean("livePreview", live);
                                restartLive();
                            }
                        });
                        menu.add(item);
                        menu.show(Preview.this, e.getX(), e.getY());
                    }
                }
            });
            timer = new javax.swing.Timer(33, new ActionListener() {

                private long lastClip;

                public void actionPerformed(ActionEvent e) {
                    if (box != null) {
                        step();
                        repaint();
                    } else if (sheet != null && AlcTime.ms() - lastClip >= 1000 / CLIP_FPS) {
                        lastClip = AlcTime.ms();
                        frame = (frame + 1) % Math.max(1, sheet.getHeight() / CLIP_H);
                        repaint();
                    }
                }
            });
            rebuild = new javax.swing.Timer(350, new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    restartLive();
                }
            });
            rebuild.setRepeats(false);
            AlcPreviewSandbox.setOnSettingsChanged(new Runnable() {

                public void run() {
                    rebuild.restart();   // settings changed: start again with them, once they settle
                }
            });
        }

        void show(AlcModule m) {
            if (m == module) {
                return;
            }
            module = m;
            frame = 0;
            sheet = clip(m);
            restartLive();
            repaint();
        }

        /** (Re)start the live copy of the current brush with its settings now */
        private void restartLive() {
            if (box != null) {
                box.dispose();
                box = null;
            }
            if (!live || !isShowing() || module == null || !AlcPreviewSandbox.canPreview(module)
                    || failed.contains(module.getClass().getName())) {
                return;
            }
            Insets in = getInsets();
            int w = Math.max(80, getWidth() - in.left - in.right), h = Math.max(50, getHeight() - in.top - in.bottom);
            try {
                box = AlcPreviewSandbox.create(module, Math.round(w * SCALE), Math.round(h * SCALE));
                cycleStart = AlcTime.ms();
                java.util.Arrays.fill(down, false);
                java.util.Arrays.fill(lastT, 0);
            } catch (Throwable t) {
                failed.add(module.getClass().getName());
                System.err.println("Kinseam live preview: " + module.getName() + " shows its clip instead - " + t);
                box = null;
            }
        }

        /** Where the sample stroke is at fraction t (0..1): one sine wave, fitted to the box */
        private static float[] at(int i, float t, int W, int H) {
            float x = W * (0.12f + 0.76f * t);
            float y = H * (0.5f - 0.27f * (float) Math.sin(t * Math.PI * 2));
            return new float[]{x, y};
        }

        private void step() {
            try {
                long now = AlcTime.ms() - cycleStart;
                // the stroke stays; only if the brush has faded it all away is it drawn again
                boolean drawn = lastT[0] >= 1 && !down[0];
                boolean empty = box.canvas.shapes.isEmpty() && box.canvas.createShapes.isEmpty() && box.canvas.affectShapes.isEmpty();
                if (!drawn || !empty) {
                    emptySince = 0;
                } else if (emptySince == 0) {
                    emptySince = AlcTime.ms();
                }
                if (drawn && empty && AlcTime.ms() - emptySince > 1200) {
                    emptySince = 0;
                    for (int i = 0; i < down.length; i++) {
                        if (down[i]) {
                            float[] p = at(i, 1, box.canvas.getWidth(), box.canvas.getHeight());
                            box.pen(java.awt.event.MouseEvent.MOUSE_RELEASED, p[0], p[1]);
                            down[i] = false;
                        }
                    }
                    box.clear();
                    cycleStart = AlcTime.ms();
                    now = 0;
                    java.util.Arrays.fill(lastT, 0);
                }
                box.syncCanvas();
                int W = box.canvas.getWidth(), H = box.canvas.getHeight();
                for (int i = 0; i < STROKES.length; i++) {
                    float t = (now - STROKES[i][0]) / (float) STROKES[i][1];
                    if (t < 0 || (t > 1 && !down[i])) {
                        continue;
                    }
                    if (!down[i]) {
                        if (lastT[i] > 0) {
                            continue;   // drawn already this cycle
                        }
                        float[] p = at(i, 0, W, H);
                        box.pen(java.awt.event.MouseEvent.MOUSE_PRESSED, p[0], p[1]);
                        down[i] = true;
                        lastT[i] = 0.0001f;
                    }
                    // the pen moves in small steps, as a hand would between two frames
                    float to = Math.min(1f, t);
                    int n = Math.max(1, Math.round((to - lastT[i]) * 60));
                    for (int k = 1; k <= n; k++) {
                        float u = lastT[i] + (to - lastT[i]) * k / n;
                        float[] p = at(i, u, W, H);
                        box.pen(java.awt.event.MouseEvent.MOUSE_DRAGGED, p[0], p[1]);
                    }
                    lastT[i] = to;
                    if (t >= 1) {
                        float[] p = at(i, 1, W, H);
                        box.pen(java.awt.event.MouseEvent.MOUSE_RELEASED, p[0], p[1]);
                        down[i] = false;
                    }
                }
            } catch (Throwable t) {
                if (module != null) {
                    failed.add(module.getClass().getName());
                    System.err.println("Kinseam live preview: " + module.getName() + " shows its clip instead - " + t);
                }
                if (box != null) {
                    box.dispose();
                }
                box = null;
            }
        }

        void start() {
            timer.start();
            javax.swing.SwingUtilities.invokeLater(new Runnable() {

                public void run() {
                    restartLive();
                }
            });
        }

        void stop() {
            timer.stop();
            if (box != null) {
                box.dispose();
                box = null;
            }
        }

        @Override
        public Dimension getPreferredSize() {
            Insets in = getInsets();
            int w = Math.max(MIN_W, getWidth() > 0 ? getWidth() : 250) - in.left - in.right;
            int h = userH > 0 ? userH : Math.min(170, Math.round(w * CLIP_H / (float) CLIP_W));
            return new Dimension(w + in.left + in.right, h + in.top + in.bottom);
        }

        @Override
        public Dimension getMaximumSize() {
            return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            Insets in = getInsets();
            int x = in.left, y = in.top, w = getWidth() - in.left - in.right, h = getHeight() - in.top - in.bottom;
            java.awt.geom.RoundRectangle2D rbox = new java.awt.geom.RoundRectangle2D.Float(x, y, w, h, 10, 10);
            g2.setColor(new Color(0x0F1613));
            g2.fill(rbox);
            if (box != null) {
                // drawn into a picture first: texture paints (Texture Fill) can't always go
                // straight to the screen, and one picture per frame is cheap at this size
                if (liveImage == null || liveImage.getWidth() != w || liveImage.getHeight() != h) {
                    liveImage = new java.awt.image.BufferedImage(Math.max(1, w), Math.max(1, h), java.awt.image.BufferedImage.TYPE_INT_ARGB);
                }
                long began = System.nanoTime();
                if (began - liveAt > liveTook * 9 || liveOf != box || liveAs != liveImage) {   // (a heavy brush's preview moves less often, or drawing would wait for it)
                Graphics2D gi = liveImage.createGraphics();
                gi.setComposite(java.awt.AlphaComposite.Clear);
                gi.fillRect(0, 0, w, h);
                gi.setComposite(java.awt.AlphaComposite.SrcOver);
                gi.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                gi.scale(w / (float) box.canvas.getWidth(), h / (float) box.canvas.getHeight());
                try {
                    paintLive(gi, box.canvas.shapes);
                    paintLive(gi, box.canvas.affectShapes);
                    paintLive(gi, box.canvas.createShapes);
                } catch (Throwable t) {
                    // a shape that can't be drawn here: skip this frame
                }
                gi.dispose();
                liveAt = System.nanoTime();
                liveTook = liveAt - began;
                liveOf = box;
                liveAs = liveImage;
                }
                Shape old = g2.getClip();
                g2.clip(rbox);
                g2.drawImage(liveImage, x, y, null);
                g2.setClip(old);
            } else if (sheet != null) {
                Shape old = g2.getClip();
                g2.clip(rbox);
                // fit the clip's frame into the box, cropping the sides if the panel is wide
                float k = Math.max(w / (float) CLIP_W, h / (float) CLIP_H);
                int dw = Math.round(CLIP_W * k), dh = Math.round(CLIP_H * k);
                int sy = frame * CLIP_H;
                g2.drawImage(sheet, x + (w - dw) / 2, y + (h - dh) / 2, x + (w - dw) / 2 + dw, y + (h - dh) / 2 + dh,
                        0, sy, CLIP_W, sy + CLIP_H, null);
                g2.setClip(old);
            } else if (module != null) {
                g2.setColor(AlcTheme.textDim());
                g2.setFont(FONT_SMALL);
                String t = "No preview for this brush";
                FontMetrics fm = g2.getFontMetrics();
                g2.drawString(t, x + (w - fm.stringWidth(t)) / 2, y + h / 2 + fm.getAscent() / 2);
            }
            g2.setColor(AlcTheme.line());
            g2.draw(rbox);
            g2.dispose();
        }

        /** Draw shapes as the canvas does: filled, or outlined at their line weight */
        private static void paintLive(Graphics2D g2, java.util.List<AlcShape> list) {
            paintShapes(g2, list);
        }
    }

    /** a canvas's shapes drawn as they are (live preview, brush pictures) */
    static void paintShapes(Graphics2D g2, java.util.List<AlcShape> list) {
        {
            AlcShape[] all = list.toArray(new AlcShape[0]);
            for (AlcShape sh : all) {
                if (sh == null || sh.path() == null) {
                    continue;
                }
                g2.setPaint(sh.getPaint());
                if (sh.style == STYLE_STROKE) {
                    g2.setStroke(new java.awt.BasicStroke(sh.lineWidth, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_BEVEL));
                    g2.draw(sh.path());
                } else {
                    g2.fill(sh.path());
                }
            }
        }
    }

    /** The list view's panel: rows stretch to the panel's width, the list scrolls up and down */
    private static final class ListPanel extends JPanel implements Scrollable {

        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        public int getScrollableUnitIncrement(Rectangle r, int o, int d) {
            return 16;
        }

        public int getScrollableBlockIncrement(Rectangle r, int o, int d) {
            return Math.max(16, r.height - ROW_H);
        }

        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }

    /**
     * One brush in the list: its preview under the left three quarters of the row (fading out
     * to the right), its name on top, right and bottom aligned. The selected row - and the one
     * under the pen - play the clip; the rest show a still.
     */
    private final class Row extends JToggleButton {

        final AlcBrushEntries.Entry entry;
        final AlcModule module;
        boolean hover;
        private int frame = STILL_FRAME;
        private final Icon icon;

        @Override
        public String getToolTipText(java.awt.event.MouseEvent e) {
            return tip(entry);
        }

        Row(final AlcBrushEntries.Entry en) {
            AlcModule m = en.module;
            this.entry = en;
            this.module = m;
            setToolTipText(tip(en));
            icon = scaled(AlcUtil.getImageIcon(m.getIconUrl()));
            setFocusable(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setAlignmentX(LEFT_ALIGNMENT);
            addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    AlcBrushEntries.select(entry);
                    getOwner().requestFocus();
                }
            });
            addMouseListener(new MouseAdapter() {

                @Override
                public void mouseEntered(MouseEvent e) {
                    hover = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = false;
                    frame = STILL_FRAME;
                    repaint();
                }
            });
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(100, ROW_H);
        }

        @Override
        public Dimension getMaximumSize() {
            return new Dimension(Integer.MAX_VALUE, ROW_H);
        }

        void tick() {
            java.awt.image.BufferedImage sheet = clip(module);
            if (sheet != null) {
                frame = (frame + 1) % Math.max(1, sheet.getHeight() / CLIP_H);
                repaint();
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            boolean sel = isSelected();
            int w = getWidth(), h = getHeight();
            int x = 3, y = 1, rw = w - 6, rh = h - 2;   // room for the selection glow
            java.awt.geom.RoundRectangle2D box = new java.awt.geom.RoundRectangle2D.Float(x, y, rw, rh, 10, 10);
            Color ground = new Color(0x0F1613);
            if (sel) {
                Color a = AlcTheme.accent();
                for (int k = 3; k >= 1; k--) {
                    g2.setColor(new Color(a.getRed(), a.getGreen(), a.getBlue(), 28 * (4 - k)));
                    g2.setStroke(new BasicStroke(k * 2f));
                    g2.draw(box);
                }
            }
            g2.setColor(ground);
            g2.fill(box);
            Shape old = g2.getClip();
            g2.clip(box);
            // the preview: three quarters of the row wide, centred top to bottom, fading out to the right
            int pw = Math.round(rw * ROW_PREVIEW);
            java.awt.image.BufferedImage sheet = (sel || hover) ? clip(module) : null;
            java.awt.image.BufferedImage still = stills.get(module);
            if (sheet != null || still != null) {
                float k = pw / (float) CLIP_W;
                int dh = Math.round(CLIP_H * k);
                int dy = y + (rh - dh) / 2;
                if (sheet != null) {
                    int sy = frame * CLIP_H;
                    g2.drawImage(sheet, x, dy, x + pw, dy + dh, 0, sy, CLIP_W, sy + CLIP_H, null);
                } else {
                    g2.drawImage(still, x, dy, pw, dh, null);
                }
                int fade = Math.max(1, pw / 3);
                g2.setPaint(new GradientPaint(x + pw - fade, 0, new Color(15, 22, 19, 0), x + pw, 0, ground));
                g2.fillRect(x + pw - fade, y, fade, rh);
                g2.setColor(ground);
                g2.fillRect(x + pw, y, rw - pw, rh);
            } else if (icon != null) {
                icon.paintIcon(this, g2, x + 10, y + (rh - icon.getIconHeight()) / 2);
            }
            if (!sel && !hover) {
                g2.setColor(new Color(0, 0, 0, 64));   // the others sit back a little
                g2.fill(box);
            }
            // the name, right and bottom aligned, with a soft shadow so it reads over the preview
            Font f = sel ? FONT_LARGE_BOLD : FONT_LARGE;
            g2.setFont(f);
            FontMetrics fm = g2.getFontMetrics();
            String name = entry.name();
            int tx = x + rw - 10 - fm.stringWidth(name), ty = y + rh - 7;
            g2.setColor(new Color(0, 0, 0, 170));
            g2.drawString(name, tx + 1, ty + 1);
            g2.setColor(sel ? AlcTheme.accent() : AlcTheme.text());
            g2.drawString(name, tx, ty);
            costDot(g2, module, x + rw - 12, y + 5);
            if (entry.isRecipe()) {
                labMark(g2, x + 6, y + 5);
            }
            g2.setClip(old);
            g2.setStroke(new BasicStroke(sel ? 2f : 1f));
            g2.setColor(sel ? AlcTheme.accent() : hover ? AlcTheme.textDim() : AlcTheme.line());
            g2.draw(box);
            g2.dispose();
        }
    }

    /** Tiles | List - a small two-way switch under the BRUSHES title */
    private final class ViewSwitch extends JComponent {

        private static final int CELL = 24, H = 18;

        ViewSwitch() {
            setPreferredSize(new Dimension(CELL * 2 + 1, H));
            setToolTipText("Show the brushes as tiles or as a list");
            addMouseListener(new MouseAdapter() {

                @Override
                public void mousePressed(MouseEvent e) {
                    setListView(e.getX() >= CELL);
                    repaint();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            for (int i = 0; i < 2; i++) {
                boolean on = (i == 1) == listView;
                int cx = i * (CELL + 1);
                g2.setColor(on ? AlcTheme.box() : new Color(0x0F1613));
                g2.fillRoundRect(cx, 0, CELL, H - 1, 6, 6);
                g2.setColor(on ? AlcTheme.accent() : AlcTheme.line());
                g2.drawRoundRect(cx, 0, CELL - 1, H - 2, 6, 6);
                g2.setColor(on ? AlcTheme.accent() : AlcTheme.textDim());
                if (i == 0) {
                    // four squares
                    for (int a = 0; a < 2; a++) {
                        for (int b = 0; b < 2; b++) {
                            g2.fillRect(cx + 7 + a * 6, 4 + b * 5, 4, 4);
                        }
                    }
                } else {
                    // three lines
                    for (int a = 0; a < 3; a++) {
                        g2.fillRect(cx + 6, 4 + a * 4, 12, 2);
                    }
                }
            }
            g2.dispose();
        }
    }

    private static Icon scaled(ImageIcon icon) {
        if (icon == null || icon.getIconWidth() <= 0) {
            return icon;
        }
        int w = icon.getIconWidth(), h = icon.getIconHeight();
        float k = (float) ICON / Math.max(w, h);
        int nw = Math.round(w * k), nh = Math.round(h * k);
        BufferedImage out = new BufferedImage(nw, nh, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(icon.getImage(), 0, 0, nw, nh, null);
        g.dispose();
        return new ImageIcon(out);
    }

    /**
     * A FlowLayout that reports the height of all its wrapped rows, so it works inside a
     * scroll pane: tiles keep their size and move to the next row when the width runs out.
     */
    static final class WrapLayout extends FlowLayout {

        WrapLayout(int align, int hgap, int vgap) {
            super(align, hgap, vgap);
        }

        @Override
        public Dimension preferredLayoutSize(Container target) {
            return layoutSize(target, true);
        }

        @Override
        public Dimension minimumLayoutSize(Container target) {
            Dimension d = layoutSize(target, false);
            d.width -= getHgap() + 1;
            return d;
        }

        private Dimension layoutSize(Container target, boolean preferred) {
            synchronized (target.getTreeLock()) {
                Container scroll = SwingUtilities.getAncestorOfClass(JScrollPane.class, target);
                int targetWidth = target.getSize().width;
                if (scroll != null) {
                    targetWidth = ((JScrollPane) scroll).getViewport().getWidth();
                }
                if (targetWidth <= 0) {
                    targetWidth = Integer.MAX_VALUE;
                }
                Insets in = target.getInsets();
                int hgap = getHgap(), vgap = getVgap();
                int maxWidth = targetWidth - (in.left + in.right + hgap * 2);
                Dimension dim = new Dimension(0, 0);
                int rowWidth = 0, rowHeight = 0;
                for (int i = 0; i < target.getComponentCount(); i++) {
                    Component m = target.getComponent(i);
                    if (!m.isVisible()) {
                        continue;
                    }
                    Dimension d = preferred ? m.getPreferredSize() : m.getMinimumSize();
                    if (rowWidth + d.width > maxWidth) {
                        addRow(dim, rowWidth, rowHeight);
                        rowWidth = 0;
                        rowHeight = 0;
                    }
                    if (rowWidth != 0) {
                        rowWidth += hgap;
                    }
                    rowWidth += d.width;
                    rowHeight = Math.max(rowHeight, d.height);
                }
                addRow(dim, rowWidth, rowHeight);
                dim.width += in.left + in.right + hgap * 2;
                dim.height += in.top + in.bottom + vgap * 2;
                if (scroll != null) {
                    dim.width -= hgap + 1;
                }
                return dim;
            }
        }

        private void addRow(Dimension dim, int rowWidth, int rowHeight) {
            dim.width = Math.max(dim.width, rowWidth);
            if (dim.height > 0) {
                dim.height += getVgap();
            }
            dim.height += rowHeight;
        }
    }
}
