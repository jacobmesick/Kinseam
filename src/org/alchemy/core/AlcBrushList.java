/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam: the brush list on the left (BRUSHES tab of the left dock).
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
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.Scrollable;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Every brush in one list, like a layers panel: a kind icon and a still of each
 * brush, the one in use highlighted and opened to its presets (click one to load
 * it, right-click to rename or delete), then "+ Save as preset...". The artist's
 * Brush Lab brushes come last under their own heading. A search box and chips
 * (All, Line, Shape, Particles, Growth, Music, Mine) narrow it.
 */
final class AlcBrushList extends JPanel implements AlcConstants {

    static final String[] CHIPS = {"All", "Line", "Shape", "Particles", "Growth", "Music", "Examples", "Mine"};
    static final String MINE_HEADING = "MY BRUSH LAB BRUSHES";
    static final String EXAMPLES_HEADING = "BRUSH LAB EXAMPLES";
    /** an example's kind (and its chip) */
    static final String EXAMPLE = "Examples";
    /** the plain brush Kinseam starts with: first in the list */
    static final String FIRST = "Line";

    // ---------------------------------------------------------------- kinds

    private static final Map<String, String> KINDS = new java.util.HashMap<String, String>();

    /** the brush's kind chip ("Music", "Line"...), or null */
    static String kindOf(String brush) {
        return KINDS.get(brush);
    }

    private static void kinds(String kind, String... names) {
        for (String n : names) {
            KINDS.put(n.toLowerCase(Locale.ROOT), kind);
        }
    }

    static {
        kinds("Shape", "Spin Shapes", "Tessellation", "Voronoi Cellular Weave", "Voronoi Shatter", "Texture Fill", "Moire");
        kinds("Particles", "Glitter", "Particle Burst", "Christmas Lights", "Smoke Drift", "Harmonic Smoke", "Stipple and Grain",
                "Frost", "Storm Clouds");
        kinds("Growth", "Roots", "Vine", "Mycelium", "Topography");
        kinds("Music", "Pulse Shapes", "Oscilloscope Ribbon", "Frequency Comb", "Frequency Bloom", "Harmonic Lattice",
                "MIDI Brush", "Transient Stamp", "Waveform Calligraphy");
    }

    /** a brush's kind: Line, Shape, Particles, Growth or Music (one not known is a Line) */
    /** the icon a Brush Lab brush gets: the kind of mark its first layer that's on makes */
    static final String NODES = "Nodes";

    static String look(AlcRecipe r) {
        if (r == null) {
            return "Mine";
        }
        if (r.graph != null) {
            return NODES;
        }
        for (AlcRecipe.Layer l : r.layers) {
            if (l.on) {
                return "shape".equals(l.type) ? "Shape" : "dots".equals(l.type) || "stamps".equals(l.type) ? "Particles" : "Line";
            }
        }
        return "Mine";
    }

    /** one of the Brush Lab's examples as a brush of the list (presets: the Brush Lab presets saved with it) */
    static Brush example(String name, String[] presets) {
        return new Brush(name, EXAMPLE, false, presets);
    }

    static String kind(String brush) {
        String k = brush == null ? null : KINDS.get(brush.toLowerCase(Locale.ROOT));
        return k == null ? "Line" : k;
    }

    // ---------------------------------------------------------------- the model

    /** a brush as the list sees it */
    static final class Brush {

        final String name, kind;
        final boolean mine;
        final String[] presets;
        /** a Brush Lab brush's variations, by name */
        String[] variations = new String[0];
        /** the brush to select (null in tests) */
        AlcBrushEntries.Entry entry;
        /** the kind of mark it makes, for its icon (a Brush Lab brush: from its first layer) */
        String look;

        Brush(String name, String kind, boolean mine, String[] presets) {
            this.name = name;
            this.kind = kind;
            this.mine = mine;
            this.presets = presets == null ? new String[0] : presets;
        }
    }

    static final int BRUSH = 0, PRESET = 1, SAVE = 2, HEADER = 3, VARIATION = 4, SHOW = 5;
    /** the tab with the Show List: its brushes in their order, and no others */
    static final String SHOW_CHIP = "Show";
    /** a MIDI pad's key for a variation: this, then "brush/variation" */
    static final String VARIATION_PREFIX = "variation:";
    /** a MIDI pad that picks a brush of the list (Kinseam's, an example or the artist's), in its Base */
    static final String BRUSH_PREFIX = "brush:";

    /** one row */
    static final class Item {

        final int type;
        final Brush brush;
        final String preset;
        final boolean open, current;

        Item(int type, Brush brush, String preset, boolean open, boolean current) {
            this.type = type;
            this.brush = brush;
            this.preset = preset;
            this.open = open;
            this.current = current;
        }

        /** a heading's brushes; a Show List row's place in the list; a lead's: how many stand under it */
        int count;
        /** a brush under its family's lead */
        boolean under;
        /** a Show List row: how it stands */
        AlcShowList.State state;

        /** a heading's text (its preset field holds its folder: a kind, Examples or Mine) */
        String heading() {
            if (preset == null || "Mine".equals(preset)) {
                return MINE_HEADING;
            }
            if (SHOW_CHIP.equals(preset)) {
                return "SHOW LIST";
            }
            return EXAMPLE.equals(preset) ? EXAMPLES_HEADING : preset.toUpperCase(Locale.ROOT);
        }

        @Override
        public String toString() {
            switch (type) {
                case BRUSH:
                    return "brush " + brush.name + " (" + brush.presets.length + ")" + (open ? " open" : "") + (current ? " current" : "") + (under ? " under " + AlcBrushFamilies.leadOf(brush.name) : "");
                case PRESET:
                    return "preset " + brush.name + "/" + preset;
                case SAVE:
                    return "save " + brush.name;
                case VARIATION:
                    return "variation " + brush.name + "/" + preset + (current ? " current" : "");
                case SHOW:
                    return "show " + (count + 1) + " " + AlcShowList.label(preset) + " " + state.name().toLowerCase(Locale.ROOT)
                            + (current ? " current" : "");
                default:
                    return "header " + heading() + (open ? "" : " closed");
            }
        }
    }

    /** the folder a brush stands in: its kind's, or for an example that leads an old brush, that one's */
    private static String folder(Brush b, List<Brush> family) {
        for (Brush f : family) {
            if (!b.mine && EXAMPLE.equals(b.kind) && !EXAMPLE.equals(f.kind)) {
                return f.kind;
            }
        }
        return b.mine ? "Mine" : b.kind;
    }

    /**
     * The rows: a folder for each kind (Line, Shape, Particles, Growth, Music), then
     * the Brush Lab's examples, then the artist's own, each A to Z (the plain Line first). A chip keeps one
     * folder; the search keeps brushes whose name or a preset's name holds it (a preset
     * match opens its brush to just those presets) and opens every folder to them.
     * The brush in use and any opened by hand show their presets and Save as preset.
     * Brushes of a family (AlcBrushFamilies) stand under their lead, in its folder, when it is open; the search, and a
     * chip that is not that folder's, show them on their own.
     */
    static List<Item> build(List<Brush> brushes, String query, String chip, String current, Set<String> opened) {
        return build(brushes, query, chip, current, opened, "");
    }

    /** ... with the brush in use drawing this variation ("" its base): its row current */
    static List<Item> build(List<Brush> brushes, String query, String chip, String current, Set<String> opened, String variation) {
        return build(brushes, query, chip, current, opened, variation, java.util.Collections.<String>emptySet());
    }

    /** ... with these folders rolled up (by kind, Examples or Mine): only their heading, and the brush in use if it is there */
    static List<Item> build(List<Brush> brushes, String query, String chip, String current, Set<String> opened, String variation,
            Set<String> shut) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<Brush> sorted = new ArrayList<Brush>(brushes);
        java.util.Collections.sort(sorted, new java.util.Comparator<Brush>() {

            public int compare(Brush a, Brush b) {
                boolean la = !a.mine && FIRST.equals(a.name), lb = !b.mine && FIRST.equals(b.name);
                if (la != lb) {
                    return la ? -1 : 1;
                }
                int c = a.name.compareToIgnoreCase(b.name);
                return c != 0 ? c : a.name.compareTo(b.name);
            }
        });
        java.util.LinkedHashMap<String, List<Item>> folders = new java.util.LinkedHashMap<String, List<Item>>();
        java.util.Map<String, Integer> counts = new java.util.HashMap<String, Integer>();
        for (int c = 1; c < CHIPS.length; c++) {
            folders.put(CHIPS[c], new ArrayList<Item>());
        }
        java.util.Map<String, List<Brush>> families = new java.util.HashMap<String, List<Brush>>();
        if (q.length() == 0) {
            for (Brush b : sorted) {
                String lead = b.mine ? null : AlcBrushFamilies.leadOf(b.name);
                for (Brush l : sorted) {
                    if (lead != null && !l.mine && l.name.equals(lead)) {
                        if (!families.containsKey(lead)) {
                            families.put(lead, new ArrayList<Brush>());
                        }
                        families.get(lead).add(b);
                    }
                }
            }
        }
        // under a chip a family stands together only when its folder is that chip's: else its brushes stand on their own
        for (Brush l : sorted) {
            List<Brush> f = l.mine ? null : families.get(l.name);
            if (f != null && chip != null && !"All".equals(chip) && !chip.equals(folder(l, f))) {
                families.remove(l.name);
            }
        }
        for (Brush b : sorted) {
            if (!b.mine && families.containsKey(AlcBrushFamilies.leadOf(b.name))) {
                continue;   // (comes with its lead)
            }
            List<Brush> family = b.mine || !families.containsKey(b.name) ? java.util.Collections.<Brush>emptyList() : families.get(b.name);
            String folder = folder(b, family);
            if (chip != null && !"All".equals(chip) && !folder.equals(chip)) {
                continue;
            }
            if (!folders.containsKey(folder)) {
                folders.put(folder, new ArrayList<Item>());
            }
            List<Item> to = folders.get(folder);
            boolean isCurrent = b.name.equals(current);
            if (q.length() > 0) {
                boolean byName = b.name.toLowerCase(Locale.ROOT).contains(q);
                List<String> hits = new ArrayList<String>();
                for (String p : b.presets) {
                    if (p.toLowerCase(Locale.ROOT).contains(q)) {
                        hits.add(p);
                    }
                }
                List<String> vhits = new ArrayList<String>();
                for (String v : b.variations) {
                    if (v.toLowerCase(Locale.ROOT).contains(q)) {
                        vhits.add(v);
                    }
                }
                if (byName) {
                    to.add(new Item(BRUSH, b, null, false, isCurrent));
                } else if (!hits.isEmpty() || !vhits.isEmpty()) {
                    to.add(new Item(BRUSH, b, null, true, isCurrent));
                    for (String p : hits) {
                        to.add(new Item(PRESET, b, p, false, false));
                    }
                    for (String v : vhits) {
                        to.add(new Item(VARIATION, b, v, false, isCurrent && v.equals(variation)));
                    }
                } else {
                    continue;
                }
                counts.put(folder, (counts.containsKey(folder) ? counts.get(folder) : 0) + 1);
                continue;
            }
            counts.put(folder, (counts.containsKey(folder) ? counts.get(folder) : 0) + 1 + family.size());
            boolean inside = false;
            for (Brush f : family) {
                inside |= !f.mine && f.name.equals(current);
            }
            if (shut.contains(folder) && !isCurrent && !inside) {
                continue;
            }
            Item row = brushRows(b, isCurrent, opened, variation, inside, to);
            row.count = family.size();
            if (row.open) {
                for (Brush f : family) {
                    brushRows(f, f.name.equals(current), opened, variation, false, to).under = true;
                }
            }
        }
        List<Item> out = new ArrayList<Item>();
        for (Map.Entry<String, List<Item>> f : folders.entrySet()) {
            Integer n = counts.get(f.getKey());
            if (n == null || n == 0) {
                continue;
            }
            Item h = new Item(HEADER, null, f.getKey(), q.length() > 0 || !shut.contains(f.getKey()), false);
            h.count = n;
            out.add(h);
            out.addAll(f.getValue());
        }
        return out;
    }

    /** a brush's row and, if it is open, what it keeps; inside: a brush under it is in use, which opens it to those */
    private static Item brushRows(Brush b, boolean isCurrent, Set<String> opened, String variation, boolean inside, List<Item> to) {
        boolean open = isCurrent || opened.contains(b.name);
        Item row = new Item(BRUSH, b, null, open || inside, isCurrent);
        to.add(row);
        if (open) {
            for (String p : b.presets) {
                to.add(new Item(PRESET, b, p, false, false));
            }
            for (String v : b.variations) {
                to.add(new Item(VARIATION, b, v, false, isCurrent && v.equals(variation)));
            }
            to.add(new Item(SAVE, b, null, false, false));
        }
        return row;
    }

    /** The Show tab: the list in its order, numbered; a search keeps the ones whose name holds it */
    static List<Item> showRows(AlcShowList l, List<Brush> brushes, String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<Item> out = new ArrayList<Item>();
        List<String> keys = l.keys();
        int now = keys.isEmpty() ? -1 : l.place(AlcShowList.inUse());
        Item h = new Item(HEADER, null, SHOW_CHIP, true, false);
        h.count = keys.size();
        out.add(h);
        for (int i = 0; i < keys.size(); i++) {
            String k = keys.get(i);
            if (!AlcShowList.label(k).toLowerCase(Locale.ROOT).contains(q)) {
                continue;
            }
            String name = k.substring(k.indexOf(':') + 1);
            if (!k.startsWith(BRUSH_PREFIX)) {
                name = name.substring(0, name.indexOf('/'));
            }
            Brush b = null;
            for (Brush c : brushes) {
                if (c.name.equalsIgnoreCase(name)) {
                    b = c;
                    break;
                }
            }
            Item it = new Item(SHOW, b, k, false, i == now);
            it.count = i;
            it.state = l.state(i);
            out.add(it);
        }
        return out;
    }

    /** a row's key for the Show List, or null (a heading, Save as) */
    static String showKey(Item i) {
        if (i == null || i.brush == null) {
            return null;
        }
        return i.type == BRUSH ? brushKey(i.brush.name) : i.type == VARIATION ? variationKey(recipeOf(i.brush), i.preset)
                : i.type == PRESET && i.brush.entry != null ? AlcShowList.presetKey(i.brush.entry.module, i.preset) : null;
    }

    /** how many brushes a heading's folder holds */
    static int headerCount(Item header) {
        return header == null ? 0 : header.count;
    }

    /** the rolled-up folders as kept in the preferences, and back */
    static String joinShut(Set<String> shut) {
        StringBuilder b = new StringBuilder();
        for (String f : shut) {
            b.append(b.length() > 0 ? "," : "").append(f);
        }
        return b.toString();
    }

    static Set<String> splitShut(String kept) {
        Set<String> out = new java.util.TreeSet<String>();
        if (kept != null) {
            for (String f : kept.split(",")) {
                if (f.trim().length() > 0) {
                    out.add(f.trim());
                }
            }
        }
        return out;
    }

    private static final String SHUT_KEY = "brushListShut";

    private static java.util.prefs.Preferences prefs() {
        return java.util.prefs.Preferences.userRoot().node("org/alchemy/core/brushlist");
    }

    // ---------------------------------------------------------------- the panel

    private static final int UNDER = 22, BRUSH_H = 40, PRESET_H = 26, HEADER_H = 30, STILL_W = 120, STILL_H = 40;
    private final JTextField search = new JTextField() {

        /** typing here must not also fire Kinseam's single-key shortcuts (L would close the list) */
        @Override
        protected boolean processKeyBinding(javax.swing.KeyStroke ks, java.awt.event.KeyEvent e, int condition, boolean pressed) {
            boolean done = super.processKeyBinding(ks, e, condition, pressed);
            int mods = java.awt.event.InputEvent.CTRL_DOWN_MASK | java.awt.event.InputEvent.ALT_DOWN_MASK | java.awt.event.InputEvent.META_DOWN_MASK;
            int k = e.getKeyCode();
            if (!done && condition == WHEN_FOCUSED && (e.getModifiersEx() & mods) == 0
                    && k != java.awt.event.KeyEvent.VK_TAB && k != java.awt.event.KeyEvent.VK_ESCAPE) {
                return true;
            }
            return done;
        }

        @Override
        protected void paintComponent(Graphics g0) {
            super.paintComponent(g0);
            if (getText().length() == 0 && !isFocusOwner()) {
                Graphics2D g = (Graphics2D) g0;
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g.setColor(AlcTheme.textDim());
                g.setFont(getFont().deriveFont(Font.ITALIC));
                java.awt.Insets in = getInsets();
                g.drawString("Find a brush...", in.left + 2, (getHeight() + g.getFontMetrics().getAscent() - g.getFontMetrics().getDescent()) / 2);
            }
        }
    };
    private final Clear clear = new Clear();
    private final List<Chip> chips = new ArrayList<Chip>();
    private String chip = "All";
    private final Set<String> opened = new HashSet<String>();
    /** the folders rolled up (kept between runs) */
    private final Set<String> shut = splitShut(prefs().get(SHUT_KEY, ""));
    private final Rows rows = new Rows();
    private final JScrollPane scroll;
    private List<Item> items = new ArrayList<Item>();
    private String shownCurrent;
    /** stills of each brush (one frame of its preview clip), read in the background */
    private static final Map<AlcModule, BufferedImage> STILLS =
            java.util.Collections.synchronizedMap(new java.util.HashMap<AlcModule, BufferedImage>());
    private static boolean stillsAsked;

    AlcBrushList() {
        super(new BorderLayout());
        Color bg = AlcTheme.bg();
        setBackground(bg);
        JPanel top = new JPanel();
        top.setLayout(new javax.swing.BoxLayout(top, javax.swing.BoxLayout.PAGE_AXIS));
        top.setOpaque(false);
        top.setBorder(new EmptyBorder(8, 10, 6, 10));
        search.setFont(FONT_MEDIUM);
        search.setToolTipText("Find a brush or a preset by name");
        search.addFocusListener(new java.awt.event.FocusAdapter() {

            @Override
            public void focusGained(java.awt.event.FocusEvent e) {
                search.repaint();
            }

            @Override
            public void focusLost(java.awt.event.FocusEvent e) {
                search.setFocusable(false);
                search.repaint();
            }
        });
        // Only a click in the box starts typing there. It used to get the keys with any click on this window (a
        // chip, a dragged row), and Page Down, Freeze and every other shortcut went into it.
        search.setFocusable(false);
        search.addMouseListener(new java.awt.event.MouseAdapter() {

            @Override
            public void mousePressed(java.awt.event.MouseEvent e) {
                search.setFocusable(true);
                search.requestFocus();
            }
        });
        search.getDocument().addDocumentListener(new DocumentListener() {

            public void insertUpdate(DocumentEvent e) {
                pick();
                clear.repaint();
            }

            public void removeUpdate(DocumentEvent e) {
                pick();
                clear.repaint();
            }

            public void changedUpdate(DocumentEvent e) {
                pick();
            }
        });
        // Escape in the box: clear it and give the keys back to the canvas
        search.addKeyListener(new java.awt.event.KeyAdapter() {

            @Override
            public void keyPressed(java.awt.event.KeyEvent e) {
                int k = e.getKeyCode();
                if (k == java.awt.event.KeyEvent.VK_ESCAPE || k == java.awt.event.KeyEvent.VK_ENTER) {
                    // Escape clears; Enter keeps the search; both give the keys back to the canvas
                    if (k == java.awt.event.KeyEvent.VK_ESCAPE) {
                        search.setText("");
                    }
                    keysToCanvas();
                }
            }
        });
        JPanel searchRow = new JPanel(new BorderLayout()) {

            @Override
            public Dimension getMaximumSize() {
                return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
            }
        };
        searchRow.setOpaque(false);
        searchRow.setAlignmentX(LEFT_ALIGNMENT);
        searchRow.add(search, BorderLayout.CENTER);
        JPanel east = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        east.setOpaque(false);
        east.add(clear);
        east.add(holdButton());
        east.add(new Hint());
        searchRow.add(east, BorderLayout.EAST);
        top.add(searchRow);
        javax.swing.ButtonGroup g = new javax.swing.ButtonGroup();
        JPanel chipRow = null;
        chip = SHOW_CHIP.equals(prefs().get("tab", "")) ? SHOW_CHIP : "All";
        for (int k = 0; k <= CHIPS.length; k++) {
            final String c = k < 4 ? CHIPS[k] : k == 4 ? SHOW_CHIP : CHIPS[k - 1];
            if (k == 0 || k == 5) {
                // two rows: All Line Shape Particles Show / Growth Music Examples Mine
                chipRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0)) {

                    @Override
                    public Dimension getMaximumSize() {
                        return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
                    }
                };
                chipRow.setOpaque(false);
                chipRow.setBorder(new EmptyBorder(5, -4, 0, 0));
                chipRow.setAlignmentX(LEFT_ALIGNMENT);
                top.add(chipRow);
            }
            Chip b = new Chip(c, chip.equals(c));
            b.setToolTipText(SHOW_CHIP.equals(c) ? "The Show List: this show's brushes, in order" : "Mine".equals(c) ? "Your Brush Lab brushes" : "All".equals(c) ? "Every brush" : c + " brushes");
            b.addActionListener(new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    chip = c;
                    prefs().put("tab", SHOW_CHIP.equals(c) ? c : "");   // on a show night it opens there
                    refresh();
                }
            });
            g.add(b);
            chipRow.add(b);
            chips.add(b);
        }
        add(top, BorderLayout.NORTH);
        scroll = new JScrollPane(rows, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, AlcTheme.line()));
        scroll.getViewport().setBackground(bg);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        add(scroll, BorderLayout.CENTER);

        AlcPresets.addListener(later());
        AlcRecipes.addListener(later());
        AlcShowList.get().onChange(new Runnable() {

            public void run() {
                if (SHOW_CHIP.equals(chip)) {
                    pick();
                }
            }
        });
        AlcBrushPictures.onMade = new Runnable() {

            public void run() {
                rows.repaint();
            }
        };
        refresh();
    }

    private Runnable later() {
        return new Runnable() {

            public void run() {
                SwingUtilities.invokeLater(new Runnable() {

                    public void run() {
                        refresh();
                    }
                });
            }
        };
    }

    /** the brushes, with their presets (a Brush Lab brush: the Brush Lab presets saved with it) */
    static List<Brush> brushes() {
        List<Brush> out = new ArrayList<Brush>();
        List<String> userRecipes = AlcRecipes.userNames();
        List<AlcBrushEntries.Entry> all = AlcBrushEntries.list();
        for (AlcBrushEntries.Entry e : all) {
            String[] presets;
            if (AlcBrushEntries.LAB.equals(e.module.getName())) {
                List<String> keep = new ArrayList<String>();
                for (String p : AlcPresets.names(e.module)) {
                    String r = AlcPresets.listValue(e.module, p, "Recipe");
                    boolean theirs = r != null && userRecipes.contains(r);
                    if (e.isRecipe() ? e.recipe.equals(r) : !theirs) {
                        keep.add(p);
                    }
                }
                presets = keep.toArray(new String[0]);
            } else {
                presets = AlcPresets.names(e.module);
            }
            Brush b = new Brush(e.name(), e.isRecipe() ? "Mine" : kind(e.module.getName()), e.isRecipe(), presets);
            b.entry = e;
            b.look = b.kind;
            if (e.isRecipe()) {
                b.variations = AlcRecipes.variationNames(e.recipe).toArray(new String[0]);
                b.look = look(AlcRecipes.get(e.recipe));
            }
            out.add(b);
        }
        // the Brush Lab's examples, each a brush of its own (a Kinseam brush of the same name keeps it)
        AlcBrushEntries.Entry lab = AlcBrushEntries.labEntry();
        if (lab != null) {
            for (String n : AlcRecipes.exampleNames()) {
                if (AlcBrushEntries.find(all, n) != null) {
                    continue;
                }
                List<String> keep = new ArrayList<String>();
                for (String p : AlcPresets.names(lab.module)) {
                    if (n.equals(AlcPresets.listValue(lab.module, p, "Recipe"))) {
                        keep.add(p);
                    }
                }
                Brush b = example(n, keep.toArray(new String[0]));
                b.entry = new AlcBrushEntries.Entry(lab.module, n);
                b.look = look(AlcRecipes.get(n));
                out.add(b);
            }
        }
        return out;
    }

    /** the brush in use as the list names it: an example when Brush Lab draws one */
    static String currentName(AlcBrushEntries.Entry cur) {
        if (cur == null) {
            return null;
        }
        if (!cur.isRecipe() && AlcBrushEntries.LAB.equals(cur.module.getName())) {
            String r = AlcRecipes.current();
            if (r != null && AlcRecipes.hasBuiltIn(r) && AlcBrushEntries.find(r) == null) {
                return r;
            }
        }
        return cur.name();
    }

    /** read the list again (the brush in use, presets, the artist's brushes) */
    void refresh() {
        known = brushes();
        pick();
    }

    /** tests: the row of tabs on the screen, each {x, y, w, h}, or null where it doesn't fit */
    Map<String, Object> screenTabs() {
        Map<String, Object> out = new java.util.LinkedHashMap<String, Object>();
        for (Chip c : chips) {
            Rectangle seen = c.getVisibleRect();
            java.awt.Point p = c.isShowing() && seen.width == c.getWidth() && seen.height == c.getHeight() ? c.getLocationOnScreen() : null;
            out.put(c.getText(), p == null ? null : java.util.Arrays.<Object>asList(p.x, p.y, c.getWidth(), c.getHeight()));
        }
        return out;
    }

    /** the Show tab, for the menu */
    void openShow() {
        for (Chip c : chips) {
            if (SHOW_CHIP.equals(c.getText()) && !c.isSelected()) {
                search.setText("");
                c.doClick(0);
            }
        }
    }

    /** the brushes as last read: typing in the search box only picks among them, and reads no files */
    private List<Brush> known = new ArrayList<Brush>();

    private void pick() {
        AlcBrushEntries.Entry cur = AlcBrushEntries.current();
        String current = currentName(cur);
        if (SHOW_CHIP.equals(chip)) {
            items = showRows(AlcShowList.get(), known, search.getText());
            rows.revalidate();
            rows.repaint();
            askStills();
            for (Item i : items) {
                if (i.current && !("show" + i.count).equals(shownCurrent)) {
                    shownCurrent = "show" + i.count;
                    scrollToShow(i.count);
                }
            }
            return;
        }
        items = build(known, search.getText(), chip, current, opened, cur != null && cur.isRecipe() ? AlcRecipes.variation() : "", shut);
        rows.revalidate();
        rows.repaint();
        askStills();
        // the brush in use, or how many rows it has open, changed: bring it into view
        int open = 0;
        for (Item i : items) {
            if (i.type != BRUSH && i.type != HEADER && i.brush != null && i.brush.name.equals(current)) {
                open++;
            }
        }
        String key = current + "#" + open;
        if (current != null && !key.equals(shownCurrent)) {
            shownCurrent = key;
            scrollToCurrent();
        }
    }

    /** the brush in use changed (keys, MIDI, Scenes, the toolbar) */
    void brushChanged() {
        refresh();
    }

    private void scrollToShow(final int place) {
        SwingUtilities.invokeLater(new Runnable() {

            public void run() {
                int y = 0;
                for (Item i : items) {
                    int h = height(i);
                    if (i.type == SHOW && i.count == place) {
                        rows.scrollRectToVisible(new Rectangle(0, Math.max(0, y - BRUSH_H), 10, h + 2 * BRUSH_H));   // with its neighbours
                        return;
                    }
                    y += h;
                }
            }
        });
    }

    private void scrollToCurrent() {
        SwingUtilities.invokeLater(new Runnable() {

            public void run() {
                int y = 0, start = -1, heading = 0;
                for (Item i : items) {
                    int h = height(i);
                    if (start >= 0 && (i.type == BRUSH || i.type == HEADER)) {
                        break;
                    }
                    if (i.type == HEADER) {
                        heading = y;
                    }
                    if (i.type == BRUSH && i.current) {
                        start = y;
                    }
                    y += h;
                }
                if (start >= 0) {
                    // the brush and its presets, with its folder's heading if that fits too; the brush itself first if they don't all fit
                    int room = scroll.getViewport().getExtentSize().height;
                    if (y - heading <= room) {
                        start = heading;
                    }
                    rows.scrollRectToVisible(new Rectangle(0, start, 10, Math.min(y - start, Math.max(BRUSH_H, room))));
                }
            }
        });
    }

    /** the rows now showing, as text (for tests) */
    List<String> shown() {
        List<String> out = new ArrayList<String>();
        for (Item i : items) {
            boolean loaded = i.type == PRESET && i.brush.entry != null && isCurrent(i.brush)
                    && i.preset.equals(AlcPresets.lastLoaded(i.brush.entry.module));
            out.add(i.toString() + (loaded ? " loaded" : ""));
        }
        return out;
    }

    /** where each row is on the screen, [x, y, width, height] (null for a row scrolled out of view) */
    List<int[]> screenRows() {
        List<int[]> out = new ArrayList<int[]>();
        if (!rows.isShowing()) {
            return out;
        }
        java.awt.Point o = rows.getLocationOnScreen();
        Rectangle view = rows.getVisibleRect();
        int y = 0;
        for (Item i : items) {
            int h = height(i);
            out.add(y >= view.y && y + h <= view.y + view.height ? new int[]{o.x, o.y + y, rows.getWidth(), h} : null);
            y += h;
        }
        return out;
    }

    /** what the search box holds */
    String query() {
        return search.getText();
    }

    /** where the search box is on the screen, [x, y, width, height] */
    int[] screenSearch() {
        if (!search.isShowing()) {
            return null;
        }
        java.awt.Point o = search.getLocationOnScreen();
        return new int[]{o.x, o.y, search.getWidth(), search.getHeight()};
    }

    private static int height(Item i) {
        return i.type == BRUSH || i.type == SHOW ? BRUSH_H : i.type == HEADER ? HEADER_H : PRESET_H;
    }

    /**
     * Built-in brushes without a picture yet get one drawn, one brush at a time between frames so the
     * app stays smooth; kept in Brushes/Pictures/Built-in, so this happens once.
     */
    private void drawMissing(final List<AlcModule> mods) {
        if (java.awt.GraphicsEnvironment.isHeadless()) {
            return;
        }
        AlcIdle.watch();
        if (Boolean.getBoolean("kinseam.noPictures")) {
            weighMissing();
            return;
        }
        final java.util.Iterator<AlcModule> it = mods.iterator();
        final javax.swing.Timer t = new javax.swing.Timer(120, null);
        t.addActionListener(new java.awt.event.ActionListener() {

            public void actionPerformed(java.awt.event.ActionEvent e) {
                if (!AlcIdle.quiet(System.currentTimeMillis())) {
                    return;   // (someone is drawing or choosing: a picture would hold them up)
                }
                while (it.hasNext()) {
                    AlcModule m = it.next();
                    if (m == null || AlcBrushPictures.builtInFile(m).isFile()) {
                        continue;
                    }
                    try {
                        if (AlcBrushPictures.drawBuiltIn(m)) {
                            rows.repaint();
                        }
                    } catch (Throwable ex) {
                        System.err.println("Kinseam: no picture for " + m.getName() + " - " + ex);
                    }
                    return;   // one a tick
                }
                t.stop();
                weighMissing();
            }
        });
        t.start();
    }

    private boolean weighing;

    /** Kinseam brush cost: once the pictures are drawn, measure the brushes not measured yet, one at a time while idle */
    private void weighMissing() {
        if (Boolean.getBoolean("kinseam.noCosts")) {
            return;
        }
        final javax.swing.Timer t = new javax.swing.Timer(700, null);
        t.addActionListener(new java.awt.event.ActionListener() {

            public void actionPerformed(java.awt.event.ActionEvent e) {
                if (weighing || !AlcIdle.quiet(System.currentTimeMillis()) || AlcTime.isVirtual()
                        || !AlcBrushCosts.roomToMeasure(Alchemy.canvas, AlcPerf.getMsPerRender())) {
                    return;
                }
                for (final AlcBrushEntries.Entry en : AlcBrushEntries.list()) {
                    if (AlcBrushCosts.level(en) != null) {
                        continue;
                    }
                    weighing = true;
                    AlcCostProbe.score(en, new AlcCostProbe.Done() {

                        public void done(AlcCostProbe.Result r) {
                            weighing = false;
                            AlcBrushCosts.remember(en, r);
                            rows.repaint();
                        }
                    });
                    return;   // one at a time
                }
                // all measured: look again now and then (an edited brush is measured afresh)
                t.setDelay(5000);
            }
        });
        t.start();
    }

    private void askStills() {
        if (stillsAsked || Alchemy.plugins == null || Alchemy.plugins.creates == null) {
            return;
        }
        stillsAsked = true;
        final List<AlcModule> mods = new ArrayList<AlcModule>(Arrays.asList(Alchemy.plugins.creates));
        Thread t = new Thread(new Runnable() {

            public void run() {
                for (AlcModule m : mods) {
                    BufferedImage sheet = AlcBrushPanel.loadPreview(m, "anim", "jpg");
                    if (sheet == null) {
                        continue;
                    }
                    int ch = AlcBrushPanel.CLIP_H, cw = AlcBrushPanel.CLIP_W;
                    int frames = sheet.getHeight() / ch;
                    int f = Math.min(AlcBrushPanel.STILL_FRAME, Math.max(0, frames - 1));
                    BufferedImage still = new BufferedImage(STILL_W * 2, STILL_H * 2, BufferedImage.TYPE_INT_RGB);
                    Graphics2D g = still.createGraphics();
                    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                    // the middle of the frame, cut to the row's shape
                    int sw = Math.min(cw, ch * STILL_W / STILL_H), sx = (cw - sw) / 2;
                    int sh = sw * STILL_H / STILL_W, sy = (ch - sh) / 2;
                    g.drawImage(sheet, 0, 0, STILL_W * 2, STILL_H * 2, sx, f * ch + sy, sx + sw, f * ch + sy + sh, null);
                    g.dispose();
                    STILLS.put(m, still);
                }
                SwingUtilities.invokeLater(new Runnable() {

                    public void run() {
                        rows.repaint();
                        drawMissing(mods);
                    }
                });
            }
        }, "Kinseam brush list stills");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    // ---------------------------------------------------------------- actions

    private Item at(int y) {
        int top = 0;
        for (Item i : items) {
            int h = height(i);
            if (y >= top && y < top + h) {
                return i;
            }
            top += h;
        }
        return null;
    }

    private static boolean isCurrent(Brush b) {
        AlcBrushEntries.Entry cur = AlcBrushEntries.current();
        return cur != null && b.entry != null && (cur.equals(b.entry) || b.name.equals(currentName(cur)) && cur.module == b.entry.module);
    }

    private void click(Item i, int x) {
        if (i == null) {
            return;
        }
        if (i.type == SHOW) {
            if (!AlcShowList.get().go(i.count)) {
                AlcNote.warn(AlcShowList.label(i.preset) + " isn't there any more: right-click to take it off the Show List");
            }
            refresh();
            return;
        }
        if (i.type == HEADER && SHOW_CHIP.equals(i.preset)) {
            return;
        }
        if (i.type == HEADER) {
            // roll the folder up, or open it again
            if (search.getText().trim().length() == 0 && !shut.remove(i.preset)) {
                shut.add(i.preset);
            }
            prefs().put(SHUT_KEY, joinShut(shut));
            refresh();
            return;
        }
        Brush b = i.brush;
        if (i.type == BRUSH) {
            if (x < (i.under ? 20 + UNDER : 20) && !i.current) {
                // the arrow: open or close without changing brush
                if (!opened.remove(b.name)) {
                    opened.add(b.name);
                }
                refresh();
                return;
            }
            chooseBrush(b);
            refresh();
        } else if (i.type == PRESET) {
            if (!isCurrent(b)) {
                AlcBrushEntries.select(b.entry);
            }
            AlcPresets.load(b.entry.module, i.preset);
            refresh();
        } else if (i.type == VARIATION) {
            chooseVariation(b, i.preset);
            refresh();
        } else if (i.type == SAVE) {
            if (b.mine) {
                saveAsVariation(b, null);
            } else {
                saveAs(b);
            }
        }
    }

    // ---------------------------------------------------------------- variations

    /** the recipe a Brush Lab brush draws */
    private static String recipeOf(Brush b) {
        return b.entry != null && b.entry.recipe != null ? b.entry.recipe : b.name;
    }

    /** a MIDI pad's key for a brush of the list */
    /**
     * The keys go back to Kinseam's shortcuts (heard by the main window itself). Asking the window for
     * focus would hand it back to whatever last had it inside, often the search box; with no focus
     * owner, Swing gives the keys to the focused window.
     */
    static void keysToCanvas() {
        java.awt.KeyboardFocusManager k = java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager();
        if (k.getFocusOwner() instanceof javax.swing.text.JTextComponent) {
            k.clearFocusOwner();
        }
        if (Alchemy.window != null && !Alchemy.window.isFocused()) {
            Alchemy.window.requestFocus();
        }
    }

    static String brushKey(String brush) {
        return BRUSH_PREFIX + brush;
    }

    /** what a brush pad picks: the brush of that name, or the example Brush Lab draws; null if it is gone */
    static AlcBrushEntries.Entry padTarget(AlcModule[] creates, String name) {
        return creates == null ? null : AlcBrushEntries.findOrBuiltIn(creates, name);
    }

    /** a brush pad: draw with that brush, in its Base */
    static void brushFromKey(final String name) {
        SwingUtilities.invokeLater(new Runnable() {

            public void run() {
                AlcBrushEntries.Entry e = padTarget(Alchemy.plugins == null ? null : Alchemy.plugins.creates, name);
                if (e == null) {
                    return;
                }
                Brush b = new Brush(e.name(), "Mine", e.isRecipe(), null);
                b.entry = e;
                chooseBrush(b);
                AlcRecipes.setVariation("");
            }
        });
    }

    /** a MIDI pad's key for a brush's variation */
    static String variationKey(String brush, String variation) {
        return VARIATION_PREFIX + brush + "/" + variation;
    }

    /** draw this brush in this variation (picking the brush first if it isn't in use) */
    /** Click a brush's name: draw with it, in its Base (so it is also the way back from one of its variations) */
    static void chooseBrush(Brush b) {
        AlcBrushEntries.select(b.entry);
        if (recipeOf(b).equals(AlcRecipes.current())) {
            AlcRecipes.setVariation("");
        }
    }

    static void chooseVariation(Brush b, String name) {
        if (b.entry != null && !isCurrent(b)) {
            AlcBrushEntries.select(b.entry);
        }
        AlcRecipes.setCurrent(recipeOf(b));
        AlcRecipes.setVariation(name);
    }

    /** a MIDI pad: "brush/variation" - picks the brush if needed, then the variation */
    static void variationFromKey(String key) {
        int slash = key.indexOf('/');
        if (slash < 0) {
            return;
        }
        AlcBrushEntries.Entry e = AlcBrushEntries.find(key.substring(0, slash));
        if (e == null || !e.isRecipe()) {
            return;
        }
        Brush b = new Brush(e.name(), "Mine", true, null);
        b.entry = e;
        chooseVariation(b, key.substring(slash + 1));
    }

    /** the toolbar controls whose values a variation keeps, by title, and the key each keeps them under */
    private static final String[][] TOOLBAR_TITLES = {{"Size", "size"}, {"Reaction", "reaction"}, {"Steps", "steps"}, {"Fill angle", "angle"},
        {"Rows", "rows"}, {"Gap", "gap"}, {"Outline", "outline"}};

    private static float number(String v) {
        if (v == null) {
            return Float.NaN;
        }
        if ("true".equalsIgnoreCase(v.trim())) {
            return 1;
        }
        if ("false".equalsIgnoreCase(v.trim())) {
            return 0;
        }
        try {
            return Float.parseFloat(v.trim());
        } catch (NumberFormatException ex) {
            return Float.NaN;
        }
    }

    /**
     * What toolbar controls (by title: Size, Pin 1...; toggles 1/0 or true/false) add to a variation of
     * this recipe: every toolbar value, and each pin moved away from the recipe's value.
     */
    static Map<String, String> liveOver(AlcRecipe drawn, Map<String, String> controls) {
        Map<String, String> out = new LinkedHashMap<String, String>();
        for (String[] t : TOOLBAR_TITLES) {
            float v = number(controls.get(t[0]));
            if (!Float.isNaN(v)) {
                out.put("toolbar." + t[1], AlcRecipe.num(AlcRecipe.toolbarClamp(t[1], v)));
            }
        }
        for (int i = 1; drawn.graph != null && i <= AlcRecipe.MAX_PINS; i++) {
            AlcGraph.Node p = drawn.graph.pin(i);
            float v = number(controls.get("Pin " + i)), whole = p != null && AlcNodes.PIN.equals(p.type) ? 50 : 100;
            if (p != null && !Float.isNaN(v) && Math.round(v) != Math.round(drawn.graph.num(p, "v") * whole)) {
                out.put(p.id + ".v", AlcRecipe.num(Math.round(v) / whole));
            }
        }
        for (int i = 0; i < drawn.pins.size(); i++) {
            String k = drawn.pins.get(i);
            AlcRecipe.Range g = AlcRecipe.range(k);
            float v = number(controls.get("Pin " + (i + 1)));
            if (g != null && !Float.isNaN(v) && Math.round(v) != AlcLab.toPin(g, drawn.get(k))) {
                out.put(k, AlcRecipe.num(AlcLab.fromPin(g, Math.round(v))));
            }
        }
        return out;
    }

    /** the Brush Lab toolbar's values by title (a modulated slider: its home) */
    static Map<String, String> controls(AlcModule m) {
        Map<String, String> out = new LinkedHashMap<String, String>();
        AlcToolBarSubSection sec = m == null ? null : AlcToolBarSubSection.forModule(m);
        if (sec == null) {
            return out;
        }
        for (java.awt.Component c : sec.getControls()) {
            String n = AlcMidiMap.name(c);
            if (n == null) {
                continue;
            }
            if (c instanceof AlcSubSlider) {
                out.put(n, String.valueOf(AlcModulation.get().homeValue(m.getName() + "/" + n, (AlcSubSlider) c)));
            } else if (c instanceof javax.swing.JToggleButton) {
                out.put(n, ((javax.swing.JToggleButton) c).isSelected() ? "1" : "0");
            }
        }
        return out;
    }

    /**
     * Keep the brush as it draws now as a variation: what the variation in use changes, the toolbar's
     * values and any pin moved by hand. The brush in use then draws it. The name kept, or null if
     * the name can't be one or the brush couldn't be saved.
     */
    static String saveVariation(String brush, String name, Map<String, String> controls) {
        AlcRecipe r = AlcRecipes.get(brush);
        String n = AlcRecipe.cleanVariationName(name);
        if (r == null || n == null) {
            return null;
        }
        boolean inUse = brush.equals(AlcRecipes.current());
        String from = inUse ? AlcRecipes.variation() : "";
        Map<String, String> over = new LinkedHashMap<String, String>();
        AlcRecipe.Variation fv = r.variation(from);
        if (fv != null) {
            over.putAll(fv.over);
        }
        AlcRecipe now = r.resolve(from);
        if (now.graph != null && inUse) {
            now.pinsNow().keepIn(now.graph);   // pins moved by hand, and their colours
            for (Map.Entry<String, String> e : AlcRecipe.diff(r, now).entrySet()) {
                over.put(e.getKey(), e.getValue());
            }
        }
        over.putAll(liveOver(now, controls));
        if (!r.putVariation(n, over)) {
            return null;
        }
        try {
            AlcRecipes.save(r);
        } catch (java.io.IOException ex) {
            return null;
        }
        if (inUse) {
            AlcRecipes.setVariation(n);
        }
        return n;
    }

    /**
     * Each of a Lab brush's presets (kept by the module of that name) becomes a variation of the
     * same name holding its toolbar values; pads move from the preset to the variation; the presets
     * stay. How many were turned.
     */
    static int presetsToVariations(String brush, String module, List<String> presets) {
        return presetsToVariations(brush, module, presets, new ArrayList<String>());
    }

    /** ... skipping (and listing in skipped) a preset whose name a variation has already or can't be a variation's */
    static int presetsToVariations(String brush, String module, List<String> presets, List<String> skipped) {
        AlcRecipe r = AlcRecipes.get(brush);
        if (r == null) {
            return 0;
        }
        AlcRecipe base = r.resolve("");
        Map<String, String> turned = new LinkedHashMap<String, String>();
        for (String p : presets) {
            String n = AlcRecipe.cleanVariationName(p);
            if (n != null && r.variation(n) == null && r.putVariation(n, liveOver(base, AlcPresets.values(module, p)))) {
                turned.put(p, n);
            } else {
                skipped.add(p);
            }
        }
        if (turned.isEmpty()) {
            return 0;
        }
        try {
            AlcRecipes.save(r);
        } catch (java.io.IOException ex) {
            return 0;
        }
        for (Map.Entry<String, String> t : turned.entrySet()) {
            AlcMidiMap.get().move(AlcPresets.MIDI_PREFIX + AlcPresets.safe(module) + "/" + AlcPresets.safe(t.getKey()),
                    variationKey(brush, t.getValue()));
        }
        return turned.size();
    }

    /** a Brush Lab brush has a new name: its pads, its variations' pads and its places on the Show List go along */
    static void renamedBrush(String from, String to, List<String> variations) {
        AlcMidiMap.get().move(brushKey(from), brushKey(to));
        for (String v : variations) {
            AlcMidiMap.get().move(variationKey(from, v), variationKey(to, v));
        }
        AlcShowList.get().renamedBrush(from, to);
    }

    /** rename a brush's variation, its pad with it; false if the name can't be one or is taken */
    static boolean renameVariation(String brush, String from, String to) {
        AlcRecipe r = AlcRecipes.get(brush);
        String n = AlcRecipe.cleanVariationName(to);
        boolean inUse = brush.equals(AlcRecipes.current()) && from.equals(AlcRecipes.variation());
        if (r == null || n == null || !r.renameVariation(from, n)) {
            return false;
        }
        try {
            AlcRecipes.save(r);
        } catch (java.io.IOException ex) {
            return false;
        }
        AlcMidiMap.get().move(variationKey(brush, from), variationKey(brush, n));
        AlcShowList.get().renamed(variationKey(brush, from), variationKey(brush, n));
        AlcBrushPictures.renamed(brush, from, n);
        if (inUse) {
            AlcRecipes.setVariation(n);
        }
        return true;
    }

    /** delete a brush's variation and its pad (the brush in use drawing it goes back to its base) */
    static boolean deleteVariation(String brush, String name) {
        AlcRecipe r = AlcRecipes.get(brush);
        if (r == null || !r.deleteVariation(name)) {
            return false;
        }
        try {
            AlcRecipes.save(r);
        } catch (java.io.IOException ex) {
            return false;
        }
        AlcMidiMap.get().unbind(variationKey(brush, name));
        AlcBrushPictures.deleted(brush, name);
        return true;
    }

    private void saveAsVariation(Brush b, String name) {
        if (name == null) {
            Object n = JOptionPane.showInputDialog(Alchemy.window, "Name for this " + b.name + " variation:", "Save as variation",
                    JOptionPane.PLAIN_MESSAGE);
            if (n == null || n.toString().trim().length() == 0) {
                return;
            }
            name = n.toString();
        }
        if (!isCurrent(b)) {
            chooseVariation(b, "");
        }
        if (saveVariation(recipeOf(b), name, controls(b.entry.module)) == null) {
            AlcNote.warn("Not kept as " + name.trim() + ": a variation's name is 1 to 40 characters, not Base, and none of [ ] = # ;");
        }
        opened.add(b.name);
        refresh();
    }

    private void saveAs(Brush b) {
        String name = JOptionPane.showInputDialog(Alchemy.window, "Name for this " + b.name + " preset:", "Save as preset",
                JOptionPane.PLAIN_MESSAGE);
        if (name == null || name.trim().length() == 0) {
            return;
        }
        if (!isCurrent(b)) {
            AlcBrushEntries.select(b.entry);
        }
        AlcPresets.save(b.entry.module, name.trim());
        opened.add(b.name);
        refresh();
    }

    private void menu(final Item i, int x, int y) {
        if (i != null && (i.type == SHOW || i.type == HEADER && SHOW_CHIP.equals(i.preset))) {
            showMenu(i, x, y);
            return;
        }
        if (i == null || i.brush == null || i.brush.entry == null) {
            return;
        }
        final Brush b = i.brush;
        final AlcModule m = b.entry.module;
        JPopupMenu pop = new JPopupMenu();
        final String forShow = showKey(i);
        if (forShow != null) {
            pop.add(item("Add to the Show List", new Runnable() {

                public void run() {
                    AlcShowList.get().add(forShow);
                    AlcFlash.show(AlcShowList.label(forShow) + " is " + AlcShowList.get().size() + " on the Show List");
                }
            }));
            pop.addSeparator();
        }
        if (i.type == PRESET) {
            pop.add(item("Load", new Runnable() {

                public void run() {
                    click(i, 99);
                }
            }));
            pop.add(item("Rename...", new Runnable() {

                public void run() {
                    Object to = JOptionPane.showInputDialog(Alchemy.window, "New name for " + i.preset + ":", "Rename preset",
                            JOptionPane.PLAIN_MESSAGE, null, null, i.preset);
                    if (to != null && !AlcPresets.rename(m, i.preset, to.toString())) {
                        if (to.toString().trim().length() > 0 && !to.toString().trim().equals(i.preset)) {
                            AlcNote.warn("Not renamed: there is already a preset called " + to.toString().trim());
                        }
                    }
                }
            }));
            pop.add(item("Save current settings here", new Runnable() {

                public void run() {
                    if (!isCurrent(b)) {
                        AlcBrushEntries.select(b.entry);
                    }
                    AlcPresets.save(m, i.preset);
                }
            }));
            pop.add(item("Learn MIDI pad...", new Runnable() {

                public void run() {
                    AlcMidiMap.get().learn(AlcPresets.MIDI_PREFIX + m.getName().replace('/', '-').trim() + "/" + i.preset, rows);
                }
            }));
            pop.addSeparator();
            pop.add(item("Delete", new Runnable() {

                public void run() {
                    if (JOptionPane.showConfirmDialog(Alchemy.window, "Delete the preset " + i.preset + "?", "Delete preset",
                            JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
                        AlcPresets.delete(m, i.preset);
                    }
                }
            }));
        } else if (i.type == VARIATION) {
            final String brush = recipeOf(b);
            pop.add(item("Load", new Runnable() {

                public void run() {
                    click(i, 99);
                }
            }));
            pop.add(item("Rename...", new Runnable() {

                public void run() {
                    Object to = JOptionPane.showInputDialog(Alchemy.window, "New name for " + i.preset + ":", "Rename variation",
                            JOptionPane.PLAIN_MESSAGE, null, null, i.preset);
                    if (to != null && !to.toString().trim().equals(i.preset) && !renameVariation(brush, i.preset, to.toString())) {
                        AlcNote.warn("Not renamed to " + to.toString().trim() + ": the name is taken, empty, Base, or has one of [ ] = # ;");
                    }
                    refresh();
                }
            }));
            pop.add(item("Save current settings here", new Runnable() {

                public void run() {
                    saveAsVariation(b, i.preset);
                }
            }));
            pop.add(item("Edit in the Brush Lab...", new Runnable() {

                public void run() {
                    chooseVariation(b, i.preset);
                    AlcBrushLabWindow.openFor(m);
                }
            }));
            pop.add(item("Learn MIDI pad...", new Runnable() {

                public void run() {
                    AlcMidiMap.get().learn(variationKey(brush, i.preset), rows);
                }
            }));
            pop.addSeparator();
            pop.add(item("Delete", new Runnable() {

                public void run() {
                    if (JOptionPane.showConfirmDialog(Alchemy.window, "Delete the variation " + i.preset + "?", "Delete variation",
                            JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
                        deleteVariation(brush, i.preset);
                        refresh();
                    }
                }
            }));
        } else {
            pop.add(item(b.mine ? "Save as variation..." : "Save as preset...", new Runnable() {

                public void run() {
                    if (b.mine) {
                        saveAsVariation(b, null);
                    } else {
                        saveAs(b);
                    }
                }
            }));
            if (b.mine && b.presets.length > 0) {
                pop.add(item("Turn presets into variations", new Runnable() {

                    public void run() {
                        if (JOptionPane.showConfirmDialog(Alchemy.window, "Make a variation of " + b.name + " from each of its "
                                + b.presets.length + " presets?\nEach keeps the preset's name and toolbar values, and MIDI pads move to it. "
                                + "The presets stay.", "Turn presets into variations", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
                            List<String> skipped = new ArrayList<String>();
                            int made = presetsToVariations(recipeOf(b), m.getName(), Arrays.asList(b.presets), skipped);
                            opened.add(b.name);
                            refresh();
                            if (!skipped.isEmpty()) {
                                AlcNote.say("Made " + made + " variation" + (made == 1 ? "" : "s")
                                        + ". Left as presets (a variation already has the name, or it can't be a variation's name): "
                                        + String.join(", ", skipped));
                            }
                        }
                    }
                }));
            }
            pop.add(item("Edit in the Brush Lab...", new Runnable() {

                public void run() {
                    if (!isCurrent(b)) {
                        AlcBrushEntries.select(b.entry);
                    }
                    AlcBrushLabWindow.openFor(m);
                }
            }));
            pop.add(item("Learn MIDI pad...", new Runnable() {

                public void run() {
                    AlcMidiMap.get().learn(brushKey(b.name), rows);
                }
            }));
        }
        pop.show(rows, x, y);
    }

    /** right-click on the Show List: a row, or its heading */
    private void showMenu(final Item i, int x, int y) {
        final AlcShowList l = AlcShowList.get();
        JPopupMenu pop = new JPopupMenu();
        if (i.type == SHOW) {
            JMenuItem up = item("Move up", new Runnable() {

                public void run() {
                    l.move(i.count, i.count - 1);
                }
            });
            up.setEnabled(i.count > 0);
            pop.add(up);
            JMenuItem down = item("Move down", new Runnable() {

                public void run() {
                    l.move(i.count, i.count + 1);
                }
            });
            down.setEnabled(i.count < l.size() - 1);
            pop.add(down);
            if (i.state == AlcShowList.State.BROKEN) {
                pop.add(item("Try its test stroke again", new Runnable() {

                    public void run() {
                        l.again(i.count);
                    }
                }));
            }
            pop.add(item("Take off the Show List", new Runnable() {

                public void run() {
                    l.remove(i.count);
                }
            }));
            pop.addSeparator();
        }
        pop.add(item("Learn MIDI pad for Next...", new Runnable() {

            public void run() {
                AlcMidiMap.get().learn(AlcShowList.NEXT_KEY, rows);
            }
        }));
        pop.add(item("Learn MIDI pad for Previous...", new Runnable() {

            public void run() {
                AlcMidiMap.get().learn(AlcShowList.BACK_KEY, rows);
            }
        }));
        pop.addSeparator();
        JMenuItem empty = item("Empty the Show List...", new Runnable() {

            public void run() {
                if (JOptionPane.showConfirmDialog(Alchemy.window, "Take all " + l.size() + " off the Show List? The brushes stay.",
                        "Empty the Show List", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
                    l.clear();
                }
            }
        });
        empty.setEnabled(l.size() > 0);
        pop.add(empty);
        pop.show(rows, x, y);
    }

    private static JMenuItem item(String text, final Runnable r) {
        JMenuItem i = new JMenuItem(text);
        i.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                r.run();
            }
        });
        return i;
    }

    // ---------------------------------------------------------------- drawing

    /** a filter pill */
    private static class Chip extends JToggleButton {

        Chip(String text, boolean on) {
            super(text, on);
            setFont(FONT_MEDIUM);
            setFocusable(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setOpaque(false);
            setRolloverEnabled(true);
            java.awt.FontMetrics fm = getFontMetrics(getFont());
            setPreferredSize(new Dimension(fm.stringWidth(text) + 18, 20));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0;
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int w = getWidth() - 1, h = getHeight() - 1;
            if (isSelected()) {
                g.setColor(AlcTheme.highlight());
                g.fillRoundRect(0, 0, w, h, h, h);
            } else if (getModel().isRollover()) {
                g.setColor(new Color(255, 255, 255, 16));
                g.fillRoundRect(0, 0, w, h, h, h);
            }
            g.setColor(isSelected() ? AlcTheme.accent() : AlcTheme.textDim());
            g.drawRoundRect(0, 0, w, h, h, h);
            g.setFont(getFont());
            java.awt.FontMetrics fm = g.getFontMetrics();
            g.setColor(isSelected() ? AlcTheme.text() : AlcTheme.textDim());
            g.drawString(getText(), (getWidth() - fm.stringWidth(getText())) / 2, (getHeight() + fm.getAscent() - fm.getDescent()) / 2);
        }
    }

    /** Hold: brush and variation changes from Scenes and Songs wait while it's on (gold ring: one is waiting) */
    private static JToggleButton holdButton() {
        final JToggleButton b = new Chip("Hold", AlcHold.held()) {

            @Override
            protected void paintComponent(Graphics g0) {
                super.paintComponent(g0);
                if (AlcHold.waiting()) {
                    Graphics2D g = (Graphics2D) g0;
                    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g.setColor(AlcTheme.accent());
                    g.setStroke(new BasicStroke(2f));
                    int h = getHeight() - 2;
                    g.drawRoundRect(1, 1, getWidth() - 3, h - 1, h, h);
                }
            }
        };
        b.setToolTipText("Hold (Shift+H): brush and variation changes from Scenes and Songs wait until you let go. "
                + "Colours, Motion and the rest still change. A gold ring: a change is waiting");
        b.putClientProperty(AlcMidiMap.NAME_PROPERTY, "Hold");
        b.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                AlcHold.setHeld(b.isSelected());
            }
        });
        AlcHold.addListener(new Runnable() {

            public void run() {
                SwingUtilities.invokeLater(new Runnable() {

                    public void run() {
                        b.setSelected(AlcHold.held());
                        b.repaint();
                    }
                });
            }
        });
        AlcMidiMap.get().register("Toolbar", b);
        return b;
    }

    /** the X right of the search box: empties it (faint while there is nothing to clear). The keys stay where they are */
    private final class Clear extends JComponent {

        private boolean over;

        Clear() {
            setPreferredSize(new Dimension(24, 18));
            setToolTipText("Clear the search");
            addMouseListener(new MouseAdapter() {

                @Override
                public void mousePressed(MouseEvent e) {
                    if (SwingUtilities.isLeftMouseButton(e)) {
                        search.setText("");
                    }
                }

                @Override
                public void mouseEntered(MouseEvent e) {
                    over = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    over = false;
                    repaint();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0;
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            boolean some = search.getText().length() > 0;
            Color c = some && over ? AlcTheme.accent() : AlcTheme.textDim();
            g.setColor(some ? c : new Color(c.getRed(), c.getGreen(), c.getBlue(), 90));
            g.setStroke(new java.awt.BasicStroke(some ? 2f : 1.5f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
            int x = 6, y = getHeight() / 2 - 5;
            g.drawLine(x, y, x + 10, y + 10);
            g.drawLine(x + 10, y, x, y + 10);
        }
    }

    /** the "L" key hint beside the search box */
    private static final class Hint extends JComponent {

        Hint() {
            setPreferredSize(new Dimension(22, 18));
            setToolTipText("L shows or hides this list; Tab hides everything");
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0;
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(AlcTheme.textDim());
            g.drawRoundRect(5, 2, 14, getHeight() - 5, 4, 4);
            g.setFont(FONT_SMALL_BOLD);
            g.drawString("L", 9, getHeight() - 6);
        }
    }

    private final class Rows extends JComponent implements Scrollable {

        private int hover = -1;
        /** a Show List row held down, and where in the list it would go if let go now (-1: it hasn't been dragged) */
        private Item held;
        private int heldY, dropAt = -1;

        Rows() {
            setOpaque(true);
            setToolTipText("");
            MouseAdapter ma = new MouseAdapter() {

                @Override
                public void mousePressed(MouseEvent e) {
                    Item i = at(e.getY());
                    if (SwingUtilities.isRightMouseButton(e) || e.isPopupTrigger()) {
                        menu(i, e.getX(), e.getY());
                    } else if (SwingUtilities.isLeftMouseButton(e)) {
                        keysToCanvas();   // a click in the list gives the keys back to the canvas
                        if (i != null && i.type == SHOW) {
                            held = i;   // a click takes it, a drag moves it: known when the button comes up
                            heldY = e.getY();
                            dropAt = -1;
                        } else {
                            click(i, e.getX());
                        }
                    }
                }

                @Override
                public void mouseDragged(MouseEvent e) {
                    if (held == null || dropAt < 0 && Math.abs(e.getY() - heldY) < 8) {
                        return;
                    }
                    int y = HEADER_H, to = held.count;
                    for (Item i : items) {
                        if (i.type != SHOW) {
                            continue;
                        }
                        if (e.getY() >= y || i.count == 0) {
                            to = i.count;
                        }
                        y += height(i);
                    }
                    dropAt = to;
                    scrollRectToVisible(new Rectangle(0, e.getY() - 10, 10, 20));
                    repaint();
                }

                @Override
                public void mouseReleased(MouseEvent e) {
                    Item i = held;
                    int to = dropAt;
                    held = null;
                    dropAt = -1;
                    if (i == null || !SwingUtilities.isLeftMouseButton(e)) {
                        return;
                    }
                    if (to < 0) {
                        click(i, e.getX());
                    } else {
                        AlcShowList.get().move(i.count, to);
                        repaint();
                    }
                }

                @Override
                public void mouseMoved(MouseEvent e) {
                    int h = items.indexOf(at(e.getY()));
                    if (h != hover) {
                        hover = h;
                        repaint();
                    }
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = -1;
                    repaint();
                }
            };
            addMouseListener(ma);
            addMouseMotionListener(ma);
        }

        @Override
        public String getToolTipText(MouseEvent e) {
            Item i = at(e.getY());
            if (i == null) {
                return null;
            }
            if (i.type == HEADER && SHOW_CHIP.equals(i.preset)) {
                return "This show's brushes, in order. Page Down and Page Up step through them. Right-click: MIDI pads";
            }
            if (i.type == SHOW) {
                return i.state == AlcShowList.State.MISSING ? "It was renamed or deleted. Right-click: take it off"
                        : i.state == AlcShowList.State.BROKEN ? "Its test stroke failed: draw with it before the show. Right-click: try again"
                        : "Click: draw with it. Drag: move it. Right-click: more";
            }
            if (i.type == HEADER) {
                return i.open ? "Click: roll up " + i.heading().toLowerCase(Locale.ROOT) : "Click: open " + i.heading().toLowerCase(Locale.ROOT);
            }
            if (i.type == PRESET) {
                return "Click: load " + i.preset + ". Right-click: rename, delete, MIDI pad";
            }
            if (i.type == VARIATION) {
                return "Click: draw " + i.preset + ". Right-click: rename, save here, delete, MIDI pad";
            }
            if (i.type == SAVE) {
                return i.brush.mine ? "Keep how this brush draws now (toolbar, pins, variation) as a variation"
                        : "Keep this brush's settings and wires under a name";
            }
            String about = i.brush.entry != null && !i.brush.mine && i.brush.entry.module.getDescription() != null
                    ? i.brush.entry.module.getDescription() : i.brush.mine ? "Your Brush Lab brush" + (NODES.equals(i.brush.look) ? ", made of nodes" : "")
                    : NODES.equals(i.brush.look) ? "Made of nodes: Edit opens them in the Brush Lab" : "";
            String cost = costText(i.brush);
            return "<html><b>" + i.brush.name + "</b>" + (about.length() > 0 ? "<br>" + about : "")
                    + (cost.length() > 0 ? "<br><i>" + cost + "</i><br><small>The mark at the right is its weight: how much of each frame "
                    + "it takes, so how many strokes of it the show can carry. Circle light, diamond medium, triangle heavy, square very heavy.</small>" : "")
                    + "</html>";
        }

        @Override
        public Dimension getPreferredSize() {
            int h = 0;
            for (Item i : items) {
                h += height(i);
            }
            return new Dimension(200, Math.max(h, 40));
        }

        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        public int getScrollableUnitIncrement(Rectangle r, int o, int d) {
            return 16;
        }

        public int getScrollableBlockIncrement(Rectangle r, int o, int d) {
            return r.height - 20;
        }

        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        public boolean getScrollableTracksViewportHeight() {
            return false;
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0;
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            int w = getWidth();
            Color bg = AlcTheme.bg(), line = AlcTheme.line(), text = AlcTheme.text(), dim = AlcTheme.textDim(), gold = AlcTheme.accent();
            g.setColor(bg);
            g.fillRect(0, 0, w, getHeight());
            Rectangle clip = g.getClipBounds();
            Font name = FONT_MEDIUM.deriveFont(12f), bold = name.deriveFont(Font.BOLD), small = FONT_MEDIUM;
            if (items.isEmpty()) {
                g.setColor(dim);
                g.setFont(small);
                g.drawString("No brush by that name", 14, 24);
                return;
            }
            int y = 0;
            for (int n = 0; n < items.size(); n++) {
                Item i = items.get(n);
                int h = height(i);
                if (clip != null && (y + h < clip.y || y > clip.y + clip.height)) {
                    y += h;
                    continue;
                }
                if (i.type == HEADER) {
                    g.setColor(line);
                    g.drawLine(0, y, w, y);
                    g.setColor(gold);
                    int ax = 12, ay = y + h / 2;
                    if (SHOW_CHIP.equals(i.preset)) {
                        ax -= 12;   // it doesn't roll up: no arrow
                    } else if (i.open) {
                        g.fillPolygon(new int[]{ax, ax + 8, ax + 4}, new int[]{ay - 2, ay - 2, ay + 3}, 3);
                    } else {
                        g.fillPolygon(new int[]{ax + 2, ax + 2, ax + 7}, new int[]{ay - 4, ay + 4, ay}, 3);
                    }
                    g.setFont(FONT_SMALL_BOLD.deriveFont(10.5f));
                    g.drawString(i.heading(), ax + 14, y + h - 10);
                    String cnt = String.valueOf(i.count);
                    g.setColor(dim);
                    g.drawString(cnt, w - 16 - g.getFontMetrics().stringWidth(cnt), y + h - 10);
                    y += h;
                    if (SHOW_CHIP.equals(i.preset)) {
                        String st = AlcShowList.get().standing();
                        g.setColor(st.contains("look") ? AlcTheme.warn() : "ready".equals(st) ? gold : dim);
                        g.drawString(st, w - 28 - g.getFontMetrics().stringWidth(cnt + st), y - 10);
                        if (items.size() == 1) {
                            g.setColor(dim);
                            g.setFont(small);
                            String[] help = i.count > 0 ? new String[]{"Nothing by that name on it"} : new String[]{"No brushes on it yet.",
                                "In All, right-click a brush, variation", "or preset: Add to the Show List."};
                            for (int k = 0; k < help.length; k++) {
                                g.drawString(help[k], 14, y + 20 + 16 * k);
                            }
                        }
                    }
                    continue;
                }
                boolean sub = i.type != BRUSH && i.type != SHOW;
                if (i.current) {
                    g.setColor(AlcTheme.highlight());
                    g.fillRect(0, y, w, h);
                    g.setColor(gold);
                    g.fillRect(0, y, 3, h);
                } else if (sub) {
                    g.setColor(blend(bg, AlcTheme.highlight(), 0.45f));
                    g.fillRect(0, y, w, h);
                }
                if (n == hover) {
                    g.setColor(new Color(255, 255, 255, 18));
                    g.fillRect(0, y, w, h);
                }
                g.setColor(line);
                g.drawLine(0, y + h - 1, w, y + h - 1);
                int mid = y + h / 2;
                Color rowBg = i.current ? AlcTheme.highlight() : sub ? blend(bg, AlcTheme.highlight(), 0.45f) : bg;
                BufferedImage pic = picture(i);
                if (pic != null) {
                    int ph = h - 1, pw = ph * 3;
                    backdrop(g, pic, i.current ? 3 : 0, y, pw, ph, rowBg);
                    if (n == hover) {
                        g.setColor(new Color(255, 255, 255, 18));
                        g.fillRect(0, y, pw + 3, ph);
                    }
                }
                if (i.type == SHOW) {
                    boolean gone = i.state == AlcShowList.State.MISSING, bad = gone || i.state == AlcShowList.State.BROKEN;
                    String num = String.valueOf(i.count + 1);
                    g.setFont(bold);
                    shadowed(g, num, 32 - g.getFontMetrics().stringWidth(num), mid + 4, i.current ? gold : blend(dim, text, 0.5f));
                    String mark = gone ? "missing" : bad ? "can't draw" : i.state == AlcShowList.State.WAITING ? "..." : "";
                    int mw = mark.length() > 0 ? g.getFontMetrics(small).stringWidth(mark) + 8 : 22;
                    g.setFont(i.current ? bold : name);
                    shadowed(g, fit(g, AlcShowList.label(i.preset), w - 46 - mw), 46, mid + 4, gone ? dim : i.current ? gold : text);
                    if (mark.length() > 0) {
                        g.setFont(small);
                        g.setColor(bad ? AlcTheme.warn() : dim);
                        g.drawString(mark, w - mw, mid + 4);
                    } else if (i.brush != null) {
                        costDot(g, i.brush, w - 14, mid);
                    }
                    if (held != null && dropAt == i.count && dropAt != held.count) {
                        g.setColor(gold);
                        g.fillRect(0, dropAt > held.count ? y + h - 3 : y, w, 3);
                    }
                } else if (i.type == BRUSH) {
                    Brush b = i.brush;
                    int kept = b.presets.length + b.variations.length + i.count, in = i.under ? UNDER : 0;
                    if (kept > 0 || i.open) {
                        g.setColor(dim);
                        GeneralPath tri = new GeneralPath();
                        if (i.open) {
                            tri.moveTo(7, mid - 2);
                            tri.lineTo(13, mid - 2);
                            tri.lineTo(10, mid + 2);
                        } else {
                            tri.moveTo(8, mid - 3);
                            tri.lineTo(12, mid);
                            tri.lineTo(8, mid + 3);
                        }
                        tri.closePath();
                        tri.transform(java.awt.geom.AffineTransform.getTranslateInstance(in, 0));
                        g.fill(tri);
                    }
                    Color ic = i.current ? gold : blend(dim, text, 0.5f);
                    icon(g, b.look != null ? b.look : b.mine ? "Mine" : b.kind, 30 + in, mid, ic);
                    int tx = 46 + in;
                    g.setFont(i.current ? bold : name);
                    String count = kept > 0 ? String.valueOf(kept) : "";
                    int cw = (count.length() > 0 ? g.getFontMetrics(small).stringWidth(count) + 8 : 0) + 22;
                    shadowed(g, fit(g, b.name, w - tx - cw), tx, mid + 4, i.current ? gold : text);
                    if (count.length() > 0) {
                        g.setFont(small);
                        g.setColor(dim);
                        g.drawString(count, w - cw + 2, mid + 4);
                    }
                    costDot(g, b, w - 14, mid);
                } else {
                    boolean loaded = i.type == PRESET && i.brush.entry != null && isCurrent(i.brush)
                            && i.preset.equals(AlcPresets.lastLoaded(i.brush.entry.module));
                    if (i.type == VARIATION) {
                        loaded = i.current;
                    }
                    Ellipse2D dot = new Ellipse2D.Float(52, mid - 4, 8, 8);
                    GeneralPath diamond = new GeneralPath();
                    diamond.moveTo(56, mid - 5);
                    diamond.lineTo(61, mid);
                    diamond.lineTo(56, mid + 5);
                    diamond.lineTo(51, mid);
                    diamond.closePath();
                    if (i.type == VARIATION) {
                        g.setColor(loaded ? gold : dim);
                        g.setStroke(new BasicStroke(1.2f));
                        if (loaded) {
                            g.fill(diamond);
                        } else {
                            g.draw(diamond);
                        }
                    } else if (loaded) {
                        g.setColor(gold);
                        g.fill(dot);
                    } else if (i.type == PRESET) {
                        g.setColor(dim);
                        g.setStroke(new BasicStroke(1.2f));
                        g.draw(dot);
                    }
                    g.setFont(i.type == SAVE ? small.deriveFont(Font.ITALIC) : small.deriveFont(11.5f));
                    String t = i.type == SAVE ? (i.brush.mine ? "+ Save as variation..." : "+ Save as preset...") : i.preset;
                    shadowed(g, fit(g, t, w - 74), i.type == SAVE ? 52 : 68, mid + 4, loaded ? gold : i.type == SAVE ? dim : text);
                }
                y += h;
            }
        }
    }

    /** a row's picture: a brush's (Base) or a variation's; null for presets and brushes with none */
    private static BufferedImage picture(Item i) {
        Brush b = i.brush;
        if (b != null && i.type == SHOW) {
            boolean v = i.preset.startsWith(VARIATION_PREFIX);
            BufferedImage own = v ? AlcBrushPictures.get(b.name, i.preset.substring(i.preset.indexOf('/') + 1)) : null;
            return own != null ? own : picture(new Item(BRUSH, b, null, false, false));
        }
        if (b == null || (i.type != BRUSH && i.type != VARIATION)) {
            return null;
        }
        if (b.mine) {
            return AlcBrushPictures.get(b.name, i.type == VARIATION ? i.preset : "");
        }
        if (i.type != BRUSH || b.entry == null) {
            return null;
        }
        BufferedImage own = AlcBrushPictures.builtIn(b.entry.module);
        return own != null ? own : STILLS.get(b.entry.module);
    }

    /** the picture behind a row's title: full height from the left, fading into the row towards the right */
    private static void backdrop(Graphics2D g, BufferedImage pic, int x, int y, int pw, int ph, Color rowBg) {
        g.drawImage(pic, x, y, x + pw, y + ph, 0, 0, pic.getWidth(), pic.getHeight(), null);
        // a light veil so the name reads, then the right end melts into the row
        g.setColor(new Color(rowBg.getRed(), rowBg.getGreen(), rowBg.getBlue(), 70));
        g.fillRect(x, y, pw, ph);
        Color clear = new Color(rowBg.getRed(), rowBg.getGreen(), rowBg.getBlue(), 0);
        g.setPaint(new java.awt.GradientPaint(x + pw * 0.55f, 0, clear, x + pw, 0, rowBg));
        g.fillRect(x, y, pw + 1, ph);
        g.setPaint(null);
    }

    /** text with a dark edge, readable over a picture */
    private static void shadowed(Graphics2D g, String s, int x, int y, Color c) {
        g.setColor(new Color(0, 0, 0, 170));
        g.drawString(s, x + 1, y + 1);
        g.setColor(c);
        g.drawString(s, x, y);
    }

    /**
     * the brush's cost, by colour and by shape so it reads without colour too: light a circle, medium a
     * diamond, heavy a triangle, very heavy a square; a Brush Lab brush not drawn enough yet: an empty ring
     */
    private static void costDot(Graphics2D g, Brush b, int cx, int cy) {
        if (b.entry == null) {
            return;
        }
        int lv = b.mine ? AlcBrushCost.recipeLevel(b.name) : AlcBrushCost.level(b.entry.module);
        String scoredLevel = AlcBrushCosts.level(b.entry);   // measured with a test stroke
        Color scored = AlcBrushCosts.colour(scoredLevel);
        if (scored == null && lv < 0) {
            g.setColor(AlcTheme.textDim());
            g.setStroke(new BasicStroke(1.2f));
            g.drawOval(cx - 3, cy - 3, 7, 7);
            return;
        }
        int shape = scored != null ? shapeOf(scoredLevel) : Math.max(0, Math.min(2, lv));
        Color c = scored != null ? scored : AlcBrushCost.colorOf(lv);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(0, 0, 0, 150));
        g.fill(costShape(shape, cx, cy, 5.5f));
        g.setColor(c);
        g.fill(costShape(shape, cx, cy, 4.2f));
    }

    /** 0 light, 1 medium, 2 heavy, 3 very heavy */
    static int shapeOf(String level) {
        return "Very heavy".equals(level) ? 3 : "Heavy".equals(level) ? 2 : "Medium".equals(level) ? 1 : 0;
    }

    /** circle, diamond, triangle or square around (cx, cy) */
    static java.awt.Shape costShape(int shape, float cx, float cy, float r) {
        java.awt.geom.Path2D.Float p = new java.awt.geom.Path2D.Float();
        if (shape == 1) {
            p.moveTo(cx, cy - r * 1.15f);
            p.lineTo(cx + r * 1.15f, cy);
            p.lineTo(cx, cy + r * 1.15f);
            p.lineTo(cx - r * 1.15f, cy);
        } else if (shape == 2) {
            p.moveTo(cx, cy - r * 1.2f);
            p.lineTo(cx + r * 1.15f, cy + r * 0.9f);
            p.lineTo(cx - r * 1.15f, cy + r * 0.9f);
        } else if (shape == 3) {
            p.moveTo(cx - r * 0.9f, cy - r * 0.9f);
            p.lineTo(cx + r * 0.9f, cy - r * 0.9f);
            p.lineTo(cx + r * 0.9f, cy + r * 0.9f);
            p.lineTo(cx - r * 0.9f, cy + r * 0.9f);
        } else {
            return new java.awt.geom.Ellipse2D.Float(cx - r, cy - r, 2 * r, 2 * r);
        }
        p.closePath();
        return p;
    }

    /** the cost line of a brush's tooltip */
    static String costText(Brush b) {
        if (b.entry == null) {
            return "";
        }
        String scored = AlcBrushCosts.summary(b.entry);
        if (scored != null && !scored.startsWith("Can't")) {
            String why = AlcBrushCosts.firstCause(b.entry);
            return scored + (why == null ? "" : "<br>Most of it: " + why);
        }
        if (!b.mine) {
            return AlcBrushCost.describe(b.entry.module);
        }
        float ms = AlcBrushCost.recipeMeasured(b.name);
        return ms < 0 ? "Cost: not measured yet (draw with it for a few seconds)"
                : String.format("Cost here: %s (about %.1f ms a frame)", new String[]{"light", "medium", "heavy"}[AlcBrushCost.recipeLevel(b.name)], ms);
    }

    private static String fit(Graphics2D g, String s, int room) {
        if (g.getFontMetrics().stringWidth(s) <= room) {
            return s;
        }
        while (s.length() > 1 && g.getFontMetrics().stringWidth(s + "...") > room) {
            s = s.substring(0, s.length() - 1);
        }
        return s + "...";
    }

    private static Color blend(Color a, Color b, float t) {
        return new Color(Math.round(a.getRed() + (b.getRed() - a.getRed()) * t), Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
    }

    /** a small kind icon centred on (cx, cy), drawn as vectors */
    static void icon(Graphics2D g, String kind, int cx, int cy, Color c) {
        g.setColor(c);
        java.awt.Stroke was = g.getStroke();
        g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        if ("Shape".equals(kind)) {
            GeneralPath p = new GeneralPath();
            for (int k = 0; k < 5; k++) {
                double a = -Math.PI / 2 + k * 2 * Math.PI / 5;
                float x = (float) (cx + 7 * Math.cos(a)), y = (float) (cy + 1 + 7 * Math.sin(a));
                if (k == 0) {
                    p.moveTo(x, y);
                } else {
                    p.lineTo(x, y);
                }
            }
            p.closePath();
            g.fill(p);
        } else if ("Particles".equals(kind)) {
            int[][] d = {{-6, -5}, {1, -7}, {6, -2}, {-2, 0}, {-7, 4}, {3, 5}, {7, 6}};
            for (int[] p : d) {
                g.fill(new Ellipse2D.Float(cx + p[0] - 1.4f, cy + p[1] - 1.4f, 2.8f, 2.8f));
            }
        } else if ("Growth".equals(kind)) {
            GeneralPath p = new GeneralPath();
            p.moveTo(cx, cy + 8);
            p.lineTo(cx, cy);
            p.quadTo(cx - 1, cy - 4, cx - 6, cy - 8);
            p.moveTo(cx, cy);
            p.quadTo(cx + 1, cy - 4, cx + 6, cy - 8);
            g.draw(p);
        } else if ("Music".equals(kind)) {
            int[] hs = {5, 10, 14, 8, 12};
            for (int k = 0; k < hs.length; k++) {
                int x = cx - 8 + k * 4;
                g.fillRect(x, cy + 7 - hs[k], 2, hs[k]);
            }
        } else if (NODES.equals(kind)) {
            // three nodes, wired
            g.setStroke(new BasicStroke(1.3f));
            g.drawLine(cx - 6, cy - 4, cx + 5, cy);
            g.drawLine(cx - 6, cy + 5, cx + 5, cy);
            g.fill(new Ellipse2D.Float(cx - 8.5f, cy - 7, 5.5f, 5.5f));
            g.fill(new Ellipse2D.Float(cx - 8.5f, cy + 2, 5.5f, 5.5f));
            g.fill(new Ellipse2D.Float(cx + 2.5f, cy - 2.7f, 5.5f, 5.5f));
        } else if ("Mine".equals(kind)) {
            // a flask
            GeneralPath p = new GeneralPath();
            p.moveTo(cx - 3, cy - 8);
            p.lineTo(cx - 3, cy - 2);
            p.lineTo(cx - 8, cy + 7);
            p.lineTo(cx + 8, cy + 7);
            p.lineTo(cx + 3, cy - 2);
            p.lineTo(cx + 3, cy - 8);
            g.draw(p);
            g.drawLine(cx - 5, cy - 8, cx + 5, cy - 8);
            g.drawLine(cx - 5, cy + 3, cx + 5, cy + 3);
        } else {
            // a line
            GeneralPath p = new GeneralPath();
            p.moveTo(cx - 8, cy + 3);
            p.curveTo(cx - 4, cy - 6, cx, cy + 6, cx + 8, cy - 3);
            g.draw(p);
        }
        g.setStroke(was);
    }
}
