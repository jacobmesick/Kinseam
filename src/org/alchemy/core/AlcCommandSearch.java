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
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.event.ActionEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListCellRenderer;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Kinseam: Ctrl+K - type a few letters of any menu command or brush and press Enter. Finds commands
 * without knowing which menu they live in, and gives every command a keyboard way in.
 */
final class AlcCommandSearch {

    static final int MAX = 12;

    /** one result: a menu command (its path) or a brush (its name) */
    static final class Hit {

        final String label;
        final boolean brush;
        final int score;

        Hit(String label, boolean brush, int score) {
            this.label = label;
            this.brush = brush;
            this.score = score;
        }
    }

    private AlcCommandSearch() {
    }

    /** the commands and brushes matching every typed word, best first */
    static List<Hit> search(String query, List<String> commands, List<String> brushes) {
        List<Hit> out = new ArrayList<Hit>();
        String[] words = query == null ? new String[0] : query.trim().toLowerCase().split("\\s+");
        if (words.length == 0 || words[0].length() == 0) {
            return out;
        }
        for (String c : commands) {
            int s = score(c, words);
            if (s >= 0) {
                out.add(new Hit(c, false, s));
            }
        }
        for (String b : brushes) {
            int s = score(b, words);
            if (s >= 0) {
                out.add(new Hit(b, true, s));
            }
        }
        Collections.sort(out, new Comparator<Hit>() {

            public int compare(Hit a, Hit b) {
                if (a.score != b.score) {
                    return a.score - b.score;
                }
                if (a.brush != b.brush) {
                    return a.brush ? 1 : -1;
                }
                return a.label.length() - b.label.length();
            }
        });
        return out;
    }

    /** -1: no match; 0: its own name starts with the first word; 1: a word starts so; 2: inside a word */
    private static int score(String label, String[] words) {
        String l = label.toLowerCase();
        int best = 2;
        for (String w : words) {
            int i = l.indexOf(w);
            if (i < 0) {
                return -1;
            }
        }
        String own = l.substring(l.lastIndexOf('/') + 1);
        if (own.startsWith(words[0])) {
            best = 0;
        } else if (wordStart(l, words[0])) {
            best = 1;
        }
        return best;
    }

    private static boolean wordStart(String l, String w) {
        for (int i = l.indexOf(w); i >= 0; i = l.indexOf(w, i + 1)) {
            if (i == 0 || !Character.isLetterOrDigit(l.charAt(i - 1))) {
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- the window

    private static JDialog window;

    /** open the search over the main window */
    static void open() {
        if (window != null && window.isVisible()) {
            window.toFront();
            return;
        }
        final Map<String, JMenuItem> items = AlcControl.menuItems();
        final List<String> commands = new ArrayList<String>(items.keySet());
        final List<String> brushes = new ArrayList<String>();
        for (AlcBrushEntries.Entry e : AlcBrushEntries.list()) {
            brushes.add(e.name());
        }

        final JDialog d = new JDialog(Alchemy.window, "Find a Command", false);
        d.setUndecorated(true);
        final JTextField field = new JTextField();
        field.setFont(AlcConstants.FONT_MEDIUM.deriveFont(15f));
        field.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, AlcTheme.line()),
                BorderFactory.createEmptyBorder(10, 12, 10, 12)));
        final DefaultListModel model = new DefaultListModel();
        final JList list = new JList(model);
        list.setCellRenderer(new Row(items));
        list.setVisibleRowCount(MAX);
        final JLabel hint = new JLabel("Type part of a command or a brush. Enter runs it, Esc closes.");
        hint.setFont(AlcConstants.FONT_SMALL);
        hint.setForeground(AlcTheme.textDim());
        hint.setBorder(BorderFactory.createEmptyBorder(6, 12, 8, 12));
        JPanel root = new JPanel(new BorderLayout());
        root.setBorder(BorderFactory.createLineBorder(AlcTheme.accent()));
        root.add(field, BorderLayout.NORTH);
        root.add(list, BorderLayout.CENTER);
        root.add(hint, BorderLayout.SOUTH);
        d.setContentPane(root);

        final Runnable refill = new Runnable() {

            public void run() {
                model.clear();
                List<Hit> hits = search(field.getText(), commands, brushes);
                for (int i = 0; i < hits.size() && i < MAX; i++) {
                    model.addElement(hits.get(i));
                }
                if (!model.isEmpty()) {
                    list.setSelectedIndex(0);
                }
                hint.setText(field.getText().trim().length() == 0 ? "Type part of a command or a brush. Enter runs it, Esc closes."
                        : model.isEmpty() ? "Nothing matches \"" + field.getText().trim() + "\"" : "Enter runs it, Esc closes");
                d.pack();
            }
        };
        field.getDocument().addDocumentListener(new DocumentListener() {

            public void insertUpdate(DocumentEvent e) {
                refill.run();
            }

            public void removeUpdate(DocumentEvent e) {
                refill.run();
            }

            public void changedUpdate(DocumentEvent e) {
                refill.run();
            }
        });
        final AbstractAction run = new AbstractAction() {

            public void actionPerformed(ActionEvent e) {
                Object o = list.getSelectedValue();
                d.dispose();
                if (o instanceof Hit) {
                    run((Hit) o, items);
                }
            }
        };
        field.addActionListener(run);
        field.addKeyListener(new KeyAdapter() {

            @Override
            public void keyPressed(KeyEvent e) {
                int n = model.getSize(), i = list.getSelectedIndex();
                if (e.getKeyCode() == KeyEvent.VK_DOWN && n > 0) {
                    list.setSelectedIndex(Math.min(n - 1, i + 1));
                    e.consume();
                } else if (e.getKeyCode() == KeyEvent.VK_UP && n > 0) {
                    list.setSelectedIndex(Math.max(0, i - 1));
                    e.consume();
                } else if (e.getKeyCode() == KeyEvent.VK_ESCAPE) {
                    d.dispose();
                }
            }
        });
        list.addMouseListener(new MouseAdapter() {

            @Override
            public void mouseReleased(MouseEvent e) {   // on release: a pen tap may never make a "click"
                int i = list.locationToIndex(e.getPoint());
                if (i >= 0 && list.getCellBounds(i, i).contains(e.getPoint())) {
                    list.setSelectedIndex(i);
                    run.actionPerformed(null);
                }
            }
        });
        d.addWindowListener(new WindowAdapter() {

            @Override
            public void windowDeactivated(WindowEvent e) {
                d.dispose();   // clicking elsewhere closes it
            }
        });
        d.pack();
        d.setSize(Math.max(520, d.getWidth()), d.getHeight());
        java.awt.Rectangle w = Alchemy.window.getBounds();
        d.setLocation(w.x + (w.width - d.getWidth()) / 2, w.y + Math.max(60, w.height / 6));
        window = d;
        d.setVisible(true);
        field.requestFocusInWindow();
    }

    private static void run(Hit h, Map<String, JMenuItem> items) {
        if (h.brush) {
            AlcBrushEntries.Entry e = AlcBrushEntries.find(h.label);
            if (e != null) {
                AlcBrushEntries.select(e);
                AlcNote.say("Brush: " + h.label);
            }
            return;
        }
        final JMenuItem item = items.get(h.label);
        if (item == null) {
            return;
        }
        if (!item.isEnabled()) {
            String why = AlcWhy.reason(item);
            AlcNote.say(h.label.replace("/", " > ") + " is greyed out" + (why == null ? "" : ": " + why));
            return;
        }
        System.out.println("Kinseam: command search ran " + h.label);
        SwingUtilities.invokeLater(new Runnable() {

            public void run() {
                item.doClick(0);
            }
        });
    }

    static String keyText(KeyStroke ks) {
        String m = java.awt.event.InputEvent.getModifiersExText(ks.getModifiers());
        String k = KeyEvent.getKeyText(ks.getKeyCode());
        return m.length() == 0 ? k : m + "+" + k;
    }

    /** a result row: the menu path, and the command's shortcut at the right; greyed-out commands dim */
    private static final class Row extends JPanel implements ListCellRenderer {

        private final Map<String, JMenuItem> items;
        private final JLabel name = new JLabel(), key = new JLabel();

        Row(Map<String, JMenuItem> items) {
            super(new BorderLayout());
            this.items = items;
            setBorder(BorderFactory.createEmptyBorder(5, 12, 5, 12));
            name.setFont(AlcConstants.FONT_MEDIUM);
            key.setFont(AlcConstants.FONT_SMALL);
            add(name, BorderLayout.CENTER);
            add(key, BorderLayout.EAST);
        }

        public Component getListCellRendererComponent(JList list, Object value, int index, boolean selected, boolean focus) {
            Hit h = (Hit) value;
            JMenuItem item = h.brush ? null : items.get(h.label);
            boolean on = item == null || item.isEnabled();
            name.setText(h.brush ? "Brush: " + h.label : h.label.replace("/", "  >  "));
            KeyStroke ks = item == null ? null : item.getAccelerator();
            key.setText(ks == null ? (on ? "" : "greyed out") : keyText(ks));
            Color fg = selected ? AlcTheme.accent() : on ? AlcTheme.text() : AlcTheme.textDim();
            name.setForeground(fg);
            key.setForeground(AlcTheme.textDim());
            setBackground(selected ? AlcTheme.WELL : AlcTheme.bg());
            setOpaque(true);
            setPreferredSize(new Dimension(480, getPreferredSizeHeight()));
            return this;
        }

        private int getPreferredSizeHeight() {
            return name.getPreferredSize().height + 10;
        }
    }
}
