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
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Kinseam: every setting in one window - sections down the side, a search box over all of them.
 * Each row is made from the menu's own item (a tick box for a checkbox item, a drop-down for a
 * group of choices, a button for a window of its own), and acts by running that item, so the
 * window and the menus can never disagree. Settings > All Settings... (Ctrl+,).
 */
final class AlcAllSettings extends JDialog {

    enum Kind {
        TOGGLE, CHOICE, OPEN
    }

    static final String[] SECTIONS = {"Drawing", "Canvas", "Output", "Interface", "Updates and Control", "More Settings"};

    /** each section's settings, as menu paths (old paths are fine: AlcMenuTasks.resolve finds them) */
    private static final String[][] PLACES = {
        {"Drawing", "Draw/Steady Hand", "Draw/Pen Input", "Draw/Smoothing", "Draw/Line Smoothing", "Draw/Stroke Outline", "Draw/Canvas Fluid"},
        {"Canvas", "File/Keep Canvas Between Restarts", "Draw/Background Image: Only on My Screen", "Output/Auto Clear Canvas"},
        {"Output", "Show/Show Log", "Output/Replay Buffer", "Output/Auto Record", "Output/Record Interval"},
        {"Interface", "View/Interface Size", "View/Theme", "View/Keep Toolbars Open", "View/Brush List and Audio Inside the Window",
            "View/Brushes Panel Inside the Window"},
        {"Updates and Control", "Help/Check for updates at start-up", "Help/Let Claude Control Kinseam (MCP)"},
        {"More Settings", "Settings/Keyboard Shortcuts...", "Audio/MIDI Controls...", "Settings/Options...", "Output/Spout Options...",
            "Output/Syphon Options..."},
    };

    /** one setting: a menu item (or a group of its choices) shown as a control */
    static final class Row {

        final String label, section, tip;
        final Kind kind;
        final JMenuItem item;
        final List<JMenuItem> choices;

        Row(String label, String section, Kind kind, JMenuItem item, List<JMenuItem> choices) {
            this.label = label;
            this.section = section;
            this.kind = kind;
            this.item = item;
            this.choices = choices;
            String t = item != null ? item.getToolTipText() : choices.isEmpty() ? null : choices.get(0).getToolTipText();
            this.tip = t == null ? "" : t.replaceAll("<[^>]*>", " ");
        }

        String current() {
            for (JMenuItem c : choices) {
                if (c.isSelected()) {
                    return c.getText();
                }
            }
            return null;
        }

        boolean on() {
            return item != null && item.isSelected();
        }

        void toggle(boolean on) {
            if (item != null && item.isSelected() != on) {
                item.doClick(0);
            }
        }

        void choose(String text) {
            for (JMenuItem c : choices) {
                if (c.getText().equals(text) && !c.isSelected()) {
                    c.doClick(0);
                }
            }
        }

        boolean enabled() {
            return item != null ? item.isEnabled() : !choices.isEmpty() && choices.get(0).isEnabled();
        }

        /** every word somewhere in its name, section, tip or choices */
        boolean matches(String query) {
            StringBuilder hay = new StringBuilder(label).append(' ').append(section).append(' ').append(tip);
            for (JMenuItem c : choices) {
                hay.append(' ').append(c.getText());
            }
            String h = hay.toString().toLowerCase(Locale.ROOT);
            for (String w : query.toLowerCase(Locale.ROOT).trim().split("\\s+")) {
                if (w.length() > 0 && !h.contains(w)) {
                    return false;
                }
            }
            return true;
        }
    }

    /** the rows, from the menu items by path (AlcControl.menuItems()) */
    static List<Row> rows(Map<String, JMenuItem> items) {
        List<Row> out = new ArrayList<Row>();
        for (String[] place : PLACES) {
            for (int i = 1; i < place.length; i++) {
                String path = AlcMenuTasks.resolve(place[i]);
                String label = path.substring(path.lastIndexOf('/') + 1);
                JMenuItem it = items.get(path);
                if (it != null) {
                    boolean toggle = it instanceof javax.swing.JCheckBoxMenuItem;
                    out.add(new Row(label, place[0], toggle ? Kind.TOGGLE : Kind.OPEN, it, new ArrayList<JMenuItem>()));
                    continue;
                }
                List<JMenuItem> choices = new ArrayList<JMenuItem>();
                for (Map.Entry<String, JMenuItem> e : items.entrySet()) {
                    if (e.getKey().startsWith(path + "/") && e.getValue() instanceof JRadioButtonMenuItem) {
                        choices.add(e.getValue());
                    }
                }
                if (!choices.isEmpty()) {
                    out.add(new Row(label, place[0], Kind.CHOICE, null, choices));
                }
            }
        }
        return out;
    }

    static List<Row> filter(List<Row> rows, String query) {
        List<Row> out = new ArrayList<Row>();
        for (Row r : rows) {
            if (query == null || query.trim().length() == 0 || r.matches(query)) {
                out.add(r);
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- the window

    private static AlcAllSettings shown;
    private final JTextField search = new JTextField(22);
    private final JList sections = new JList(SECTIONS);
    private final JPanel body = new JPanel(new GridBagLayout());
    private List<Row> rows = new ArrayList<Row>();

    static boolean isOpen() {
        return shown != null && shown.isVisible();
    }

    static void open() {
        if (shown == null) {
            shown = new AlcAllSettings();
        }
        shown.rows = rows(AlcControl.menuItems());
        shown.fill();
        shown.setVisible(true);
        shown.toFront();
        shown.search.requestFocusInWindow();
    }

    /** Settings > All Settings... (Ctrl+,) at the top of the Settings menu */
    static void install(javax.swing.JMenuBar bar) {
        JMenu settings = null;
        for (int i = 0; i < bar.getMenuCount(); i++) {
            JMenu m = bar.getMenu(i);
            if (m != null && "Settings".equals(m.getText())) {
                settings = m;
            }
        }
        if (settings == null) {
            return;
        }
        AbstractAction act = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                open();
            }
        };
        JMenuItem all = new JMenuItem("All Settings...");
        all.setToolTipText("Every setting in one window, with a search box");
        all.addActionListener(act);
        settings.insert(all, 0);
        settings.insertSeparator(1);
        if (Alchemy.shortcuts != null) {
            int key = Alchemy.shortcuts.setShortcut(all, java.awt.event.KeyEvent.VK_COMMA, "All Settings", act, AlcConstants.KEY_MODIFIER);
            all.setAccelerator(KeyStroke.getKeyStroke(key, AlcConstants.KEY_MODIFIER));
        }
    }

    private AlcAllSettings() {
        super(Alchemy.window, "Settings", false);
        JPanel top = new JPanel(new BorderLayout(8, 0));
        top.setBorder(BorderFactory.createEmptyBorder(10, 10, 6, 10));
        JLabel find = new JLabel("Search");
        top.add(find, BorderLayout.WEST);
        search.setToolTipText("Type a few letters of a setting, a choice or what it does (for example: steady, next time, theme)");
        top.add(search, BorderLayout.CENTER);
        search.getDocument().addDocumentListener(new DocumentListener() {

            public void insertUpdate(DocumentEvent e) {
                fill();
            }

            public void removeUpdate(DocumentEvent e) {
                fill();
            }

            public void changedUpdate(DocumentEvent e) {
                fill();
            }
        });
        sections.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        sections.setSelectedIndex(0);
        sections.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
        sections.addListSelectionListener(new javax.swing.event.ListSelectionListener() {

            public void valueChanged(javax.swing.event.ListSelectionEvent e) {
                if (!e.getValueIsAdjusting()) {
                    search.setText("");
                    fill();
                }
            }
        });
        JScrollPane side = new JScrollPane(sections);
        side.setPreferredSize(new Dimension(170, 300));
        JScrollPane main = new JScrollPane(body);
        main.setBorder(BorderFactory.createEmptyBorder());
        main.getVerticalScrollBar().setUnitIncrement(16);
        getContentPane().add(top, BorderLayout.NORTH);
        getContentPane().add(side, BorderLayout.WEST);
        getContentPane().add(main, BorderLayout.CENTER);
        getRootPane().registerKeyboardAction(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                setVisible(false);
            }
        }, KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ESCAPE, 0), javax.swing.JComponent.WHEN_IN_FOCUSED_WINDOW);
        addWindowListener(new java.awt.event.WindowAdapter() {

            @Override
            public void windowActivated(java.awt.event.WindowEvent e) {
                fill();   // a menu may have changed something meanwhile
            }
        });
        setSize(640, 440);
        AlcWindowMemory.place(this, "settings", true);
    }

    private void fill() {
        body.removeAll();
        String q = search.getText();
        boolean searching = q.trim().length() > 0;
        String section = (String) sections.getSelectedValue();
        int y = 0;
        String last = null;
        for (final Row r : filter(rows, q)) {
            if (!searching && !r.section.equals(section)) {
                continue;
            }
            if (searching && !r.section.equals(last)) {
                JLabel h = new JLabel(r.section);
                h.setFont(h.getFont().deriveFont(java.awt.Font.BOLD));
                body.add(h, at(0, y++, 2, new Insets(last == null ? 4 : 12, 10, 4, 10)));
                last = r.section;
            }
            String why = AlcWhy.reason(r.item != null ? r.item : r.choices.get(0));
            String tip = r.tip.length() > 0 ? r.tip : null;
            if (!r.enabled() && why != null) {
                tip = why;
            }
            if (r.kind == Kind.TOGGLE) {
                final JCheckBox cb = new JCheckBox(r.label, r.on());
                cb.setToolTipText(tip);
                cb.setEnabled(r.enabled());
                cb.addActionListener(new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        r.toggle(cb.isSelected());
                        cb.setSelected(r.on());   // in case it was refused (Stage Lock)
                    }
                });
                body.add(cb, at(0, y++, 2, new Insets(3, 8, 3, 10)));
            } else if (r.kind == Kind.CHOICE) {
                JLabel l = new JLabel(r.label);
                l.setToolTipText(tip);
                body.add(l, at(0, y, 1, new Insets(3, 12, 3, 10)));
                List<String> names = new ArrayList<String>();
                for (JMenuItem c : r.choices) {
                    names.add(c.getText());
                }
                final JComboBox box = new JComboBox(names.toArray());
                box.setSelectedItem(r.current());
                box.setToolTipText(tip);
                box.setEnabled(r.enabled());
                box.addActionListener(new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        r.choose((String) box.getSelectedItem());
                    }
                });
                body.add(box, at(1, y++, 1, new Insets(3, 0, 3, 10)));
            } else {
                JButton b = new JButton(r.label);
                b.setToolTipText(tip);
                b.setEnabled(r.enabled());
                b.addActionListener(new ActionListener() {

                    public void actionPerformed(ActionEvent e) {
                        r.item.doClick(0);
                    }
                });
                body.add(b, at(0, y++, 2, new Insets(4, 12, 4, 10)));
            }
        }
        if (y == 0) {
            body.add(new JLabel(searching ? "No setting matches \"" + q.trim() + "\". Try fewer letters, or Help > Find a Command (Ctrl+K)."
                    : "Nothing here in this version."), at(0, 0, 2, new Insets(10, 12, 4, 10)));
            y = 1;
        }
        GridBagConstraints c = at(0, y, 2, new Insets(0, 0, 0, 0));
        c.weighty = 1;
        body.add(Box.createGlue(), c);
        body.revalidate();
        body.repaint();
    }

    private static GridBagConstraints at(int x, int y, int w, Insets in) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = x;
        c.gridy = y;
        c.gridwidth = w;
        c.anchor = GridBagConstraints.WEST;
        c.weightx = x == 1 || w == 2 ? 1 : 0;
        c.insets = in;
        return c;
    }
}
