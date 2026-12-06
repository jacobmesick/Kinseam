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
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.prefs.Preferences;
import javax.swing.*;

/**
 * Kinseam: the Colour Palette window (recovered from the Dec 2 build).
 *
 * Named palettes of colour chips. Click a chip to draw with it, Shift-click for the
 * background, right-click to edit, drag to reorder. "Use in colour bar" puts the palette
 * into the swatch strip of the bottom colour bar. Palettes are saved as you change them.
 */
final class AlcPaletteWindow extends JDialog {

    private static AlcPaletteWindow instance;
    private static final Preferences PREFS = Preferences.userRoot().node("org/alchemy/palettes");
    private static final String DEFAULT_NAME = "Kinseam Default";
    private static final String OLD_DEFAULT_NAME = "Alchemy Default";
    private static final String DEFAULT_COLOURS = "#ffffff,#d9d9d9,#a6a6a6,#737373,#404040,#000000,"
            + "#ff004d,#ff2a6d,#ff6b00,#ffb000,#ffe600,#c6ff00,#35af2d,#00e676,#00ffc6,#00e5ff,#00a2ff,#2962ff,"
            + "#6a00ff,#a100ff,#d500f9,#ff00c8,#ff4fa3,#ff8a80,#7a0019,#8c2d00,#7a5c00,#1b5e20,#004d61,#1a237e";
    private static final int CHIP = 30, COLS = 6;
    private final List<Color> colours = new ArrayList<Color>();
    private String name;
    private final JComboBox<String> chooser = new JComboBox<String>();
    private final JPanel grid = new JPanel(new GridLayout(0, COLS, 4, 4));
    private boolean loading;
    private int dragFrom = -1;

    /** Kinseam: is the palette window showing (for the toolbar highlight) */
    static boolean isOpen() {
        return instance != null && instance.isVisible();
    }

    static void open() {
        if (instance == null) {
            instance = new AlcPaletteWindow();
        }
        if (!instance.isVisible() && !AlcWindowMemory.restore(instance, "palette", false)) {
            instance.firstPlace();
        }
        instance.setVisible(true);
        instance.toFront();
        PREFS.putBoolean(AT_START, true);
        flush();
    }

    private static final String AT_START = "~openAtStart";

    /** Kinseam: the palette opens with the program, unless it was closed last time */
    static void startUp() {
        if (PREFS.getBoolean(AT_START, true)) {
            if (instance == null) {
                instance = new AlcPaletteWindow();
            }
            instance.setAutoRequestFocus(false);   // keep keyboard focus on the canvas
            open();
            instance.setAutoRequestFocus(true);
        }
    }

    /** First time ever: the lower-left of the main window, clear of the Brushes panel on the right */
    private void firstPlace() {
        Rectangle w = Alchemy.window.getBounds();
        Dimension d = getSize();
        int x = w.x + 12;
        int y = w.y + w.height - d.height - 90;   // above the colour bar
        setLocation(x, Math.max(w.y + 60, y));
    }

    private AlcPaletteWindow() {
        super(Alchemy.window, "Colour Palette", false);
        setDefaultCloseOperation(HIDE_ON_CLOSE);
        addWindowListener(new WindowAdapter() {

            @Override
            public void windowClosing(WindowEvent e) {
                // closed by hand: stay closed next launch (View/toolbar opens it again)
                PREFS.putBoolean(AT_START, false);
                flush();
            }
        });
        AlcWindowMemory.remember(this, "palette");
        migrateDefault();
        if (PREFS.get(DEFAULT_NAME, null) == null) {
            PREFS.put(DEFAULT_NAME, DEFAULT_COLOURS);
        }

        JPanel root = new JPanel(new BorderLayout(6, 6));
        root.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        // ---- palette chooser and its menu
        JPanel top = new JPanel(new BorderLayout(4, 0));
        top.add(chooser, BorderLayout.CENTER);
        JButton more = new JButton("...");
        more.setToolTipText("New, Save As, Rename, Delete, Reset");
        more.setMargin(new Insets(2, 8, 2, 8));
        more.setPreferredSize(new Dimension(40, chooser.getPreferredSize().height));
        final JPopupMenu menu = new JPopupMenu();
        menu.add(item("New empty palette", new Runnable() {

            public void run() {
                String n = ask("Name for the new palette", "My Palette");
                if (n != null) {
                    colours.clear();
                    saveAs(n);
                }
            }
        }));
        menu.add(item("Save As...", new Runnable() {

            public void run() {
                String n = ask("Save this palette as", name + " copy");
                if (n != null) {
                    saveAs(n);
                }
            }
        }));
        menu.add(item("Rename...", new Runnable() {

            public void run() {
                String n = ask("Rename palette", name);
                if (n != null && !n.equals(name)) {
                    String old = name;
                    saveAs(n);
                    PREFS.remove(old);
                    flush();
                    refreshChooser();
                }
            }
        }));
        menu.add(item("Delete this palette", new Runnable() {

            public void run() {
                if (names().size() <= 1) {
                    return;
                }
                if (JOptionPane.showConfirmDialog(AlcPaletteWindow.this, "Delete \"" + name + "\"? This can't be undone.",
                        "Delete palette", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
                    PREFS.remove(name);
                    flush();
                    load(names().get(0));
                }
            }
        }));
        menu.addSeparator();
        final JCheckBoxMenuItem atStart = new JCheckBoxMenuItem("Open when Kinseam starts");
        atStart.setSelected(PREFS.getBoolean(AT_START, true));
        atStart.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                PREFS.putBoolean(AT_START, atStart.isSelected());
                flush();
            }
        });
        menu.add(atStart);
        menu.addPopupMenuListener(new javax.swing.event.PopupMenuListener() {

            public void popupMenuWillBecomeVisible(javax.swing.event.PopupMenuEvent e) {
                atStart.setSelected(PREFS.getBoolean(AT_START, true));
            }

            public void popupMenuWillBecomeInvisible(javax.swing.event.PopupMenuEvent e) {
            }

            public void popupMenuCanceled(javax.swing.event.PopupMenuEvent e) {
            }
        });
        menu.addSeparator();
        menu.add(item("Reset \"" + DEFAULT_NAME + "\"", new Runnable() {

            public void run() {
                PREFS.put(DEFAULT_NAME, DEFAULT_COLOURS);
                flush();
                load(DEFAULT_NAME);
            }
        }));
        more.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                Component c = (Component) e.getSource();
                menu.show(c, 0, c.getHeight());
            }
        });
        top.add(more, BorderLayout.EAST);
        root.add(top, BorderLayout.NORTH);

        // ---- the chips
        grid.setOpaque(false);
        JScrollPane scroll = new JScrollPane(grid, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setPreferredSize(new Dimension(COLS * (CHIP + 4) + 16, 204));
        root.add(scroll, BorderLayout.CENTER);

        // ---- buttons and help
        JPanel buttons = new JPanel(new GridLayout(1, 2, 4, 0));
        JButton add = new JButton("+ Add current");
        add.setToolTipText("Add the colour you are drawing with to this palette");
        add.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                colours.add(opaque(Alchemy.canvas.getColor()));
                changed();
            }
        });
        JButton use = new JButton("Use in colour bar");
        use.setToolTipText("Put this palette into the swatch strip of the bottom colour bar");
        use.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                Alchemy.canvas.swatch.clear();
                Alchemy.canvas.swatch.addAll(colours);
                Alchemy.canvas.activeSwatchIndex = colours.isEmpty() ? -1 : 0;
                Alchemy.toolBar.refreshSwatch();
            }
        });
        buttons.add(add);
        buttons.add(use);
        JLabel help = new JLabel("Click: draw colour   Shift-click: background   Right-click: edit   Drag: reorder");
        help.setFont(help.getFont().deriveFont(10f));
        help.setForeground(AlcTheme.textDim());
        JPanel bottom = new JPanel(new BorderLayout(0, 4));
        bottom.add(buttons, BorderLayout.NORTH);
        bottom.add(help, BorderLayout.SOUTH);
        root.add(bottom, BorderLayout.SOUTH);

        chooser.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                if (!loading && chooser.getSelectedItem() != null) {
                    load((String) chooser.getSelectedItem());
                }
            }
        });
        setContentPane(root);
        load(PREFS.get("~current", DEFAULT_NAME));
        pack();
    }

    /** Palettes saved by Alchemy 2.0 keep working: its default palette becomes Kinseam's */
    private static void migrateDefault() {
        String old = PREFS.get(OLD_DEFAULT_NAME, null);
        if (old != null && PREFS.get(DEFAULT_NAME, null) == null) {
            PREFS.put(DEFAULT_NAME, old);
            PREFS.remove(OLD_DEFAULT_NAME);
            if (OLD_DEFAULT_NAME.equals(PREFS.get("~current", null))) {
                PREFS.put("~current", DEFAULT_NAME);
            }
            flush();
        }
    }

    private static Color opaque(Color c) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue());
    }

    private JMenuItem item(String text, final Runnable r) {
        JMenuItem it = new JMenuItem(text);
        it.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                r.run();
            }
        });
        return it;
    }

    private String ask(String question, String suggestion) {
        Object o = JOptionPane.showInputDialog(this, question, "Colour Palette", JOptionPane.PLAIN_MESSAGE, null, null, suggestion);
        if (o == null) {
            return null;
        }
        String n = o.toString().trim().replace(',', ' ');
        return n.isEmpty() || n.startsWith("~") ? null : n;
    }

    private static List<String> names() {
        List<String> out = new ArrayList<String>();
        try {
            for (String k : PREFS.keys()) {
                if (!k.startsWith("~")) {
                    out.add(k);
                }
            }
        } catch (Exception e) {
        }
        Collections.sort(out, String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    private void load(String n) {
        String data = PREFS.get(n, null);
        if (data == null) {
            n = DEFAULT_NAME;
            data = PREFS.get(n, DEFAULT_COLOURS);
        }
        name = n;
        colours.clear();
        for (String hex : data.split(",")) {
            hex = hex.trim();
            if (hex.startsWith("#") && hex.length() == 7) {
                try {
                    colours.add(new Color(Integer.parseInt(hex.substring(1), 16)));
                } catch (NumberFormatException e) {
                }
            }
        }
        PREFS.put("~current", name);
        flush();
        refreshChooser();
        rebuild();
    }

    private void saveAs(String n) {
        name = n;
        changed();
        refreshChooser();
    }

    /** Save the palette as it is now and redraw the chips */
    private void changed() {
        StringBuilder sb = new StringBuilder();
        for (Color c : colours) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(String.format("#%02x%02x%02x", c.getRed(), c.getGreen(), c.getBlue()));
        }
        PREFS.put(name, sb.toString());
        PREFS.put("~current", name);
        flush();
        rebuild();
    }

    private static void flush() {
        try {
            PREFS.flush();
        } catch (Exception e) {
        }
    }

    private void refreshChooser() {
        loading = true;
        chooser.removeAllItems();
        for (String n : names()) {
            chooser.addItem(n);
        }
        chooser.setSelectedItem(name);
        loading = false;
    }

    private void rebuild() {
        grid.removeAll();
        for (int i = 0; i < colours.size(); i++) {
            grid.add(chip(i));
        }
        grid.revalidate();
        grid.repaint();
    }

    private JComponent chip(final int index) {
        final Color c = colours.get(index);
        final JComponent chip = new JComponent() {

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g;
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(c);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 6, 6);
                Color now = Alchemy.canvas.getColor();
                boolean current = now.getRed() == c.getRed() && now.getGreen() == c.getGreen() && now.getBlue() == c.getBlue();
                g2.setColor(current ? AlcTheme.accent() : AlcTheme.line());
                g2.setStroke(new BasicStroke(current ? 2.5f : 1f));
                g2.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 6, 6);
            }
        };
        chip.setPreferredSize(new Dimension(CHIP, CHIP));
        chip.setToolTipText(String.format("#%02X%02X%02X", c.getRed(), c.getGreen(), c.getBlue()));
        chip.addMouseListener(new MouseAdapter() {

            @Override
            public void mousePressed(MouseEvent e) {
                if (SwingUtilities.isRightMouseButton(e) || e.isPopupTrigger()) {
                    edit(index, chip, e.getX(), e.getY());
                    return;
                }
                dragFrom = index;
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (SwingUtilities.isRightMouseButton(e)) {
                    return;
                }
                Point p = SwingUtilities.convertPoint(chip, e.getPoint(), grid);
                Component over = grid.getComponentAt(p);
                int to = -1;
                for (int i = 0; i < grid.getComponentCount(); i++) {
                    if (grid.getComponent(i) == over) {
                        to = i;
                    }
                }
                if (dragFrom >= 0 && to >= 0 && to != dragFrom) {
                    // dropped on another chip: move it there
                    Color moved = colours.remove(dragFrom);
                    colours.add(to, moved);
                    dragFrom = -1;
                    changed();
                    return;
                }
                dragFrom = -1;
                if (chip.contains(e.getPoint())) {
                    if (e.isShiftDown()) {
                        Alchemy.canvas.setBackgroundColor(c);
                    } else {
                        Alchemy.canvas.setColor(c);
                        Alchemy.toolBar.refreshColorButton();
                    }
                    grid.repaint();
                }
            }
        });
        return chip;
    }

    private void edit(final int index, Component on, int x, int y) {
        JPopupMenu m = new JPopupMenu();
        m.add(item("Change colour...", new Runnable() {

            public void run() {
                Color c = JColorChooser.showDialog(AlcPaletteWindow.this, "Palette colour", colours.get(index));
                if (c != null) {
                    colours.set(index, opaque(c));
                    changed();
                }
            }
        }));
        m.add(item("Replace with current colour", new Runnable() {

            public void run() {
                colours.set(index, opaque(Alchemy.canvas.getColor()));
                changed();
            }
        }));
        m.add(item("Set as background", new Runnable() {

            public void run() {
                Alchemy.canvas.setBackgroundColor(colours.get(index));
            }
        }));
        m.addSeparator();
        m.add(item("Remove", new Runnable() {

            public void run() {
                colours.remove(index);
                changed();
            }
        }));
        m.show(on, x, y);
    }
}
