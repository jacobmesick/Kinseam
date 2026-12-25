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
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.Icon;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/** Kinseam: type a few letters, pick a node. Opens on the node canvas where the new node will stand */
final class AlcNodeFinder extends JPanel {

    static final int WIDE = 236, HIGH = 300;

    interface Pick {

        /** null: closed without choosing */
        void picked(AlcNodes.Type t);
    }

    final JTextField field = new JTextField();
    final DefaultListModel<AlcNodes.Type> model = new DefaultListModel<AlcNodes.Type>();
    final JList<AlcNodes.Type> list = new JList<AlcNodes.Type>(model);
    private final Collection<AlcNodes.Type> from;
    private final JLabel none = new JLabel("No node fits. Try fewer letters.");
    private final Pick pick;

    AlcNodeFinder(Collection<AlcNodes.Type> from, Pick pick) {
        super(new BorderLayout(0, 5));
        this.from = from;
        this.pick = pick;
        setOpaque(true);
        setBackground(AlcTheme.bg());
        setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(AlcTheme.accent()), BorderFactory.createEmptyBorder(6, 6, 6, 6)));
        setSize(WIDE, HIGH);
        field.setToolTipText("Search nodes by name, or by what they do");
        field.getAccessibleContext().setAccessibleName("Search nodes");
        add(field, BorderLayout.NORTH);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setFocusable(false);
        list.setCellRenderer(new Look());
        list.getAccessibleContext().setAccessibleName("Nodes found");
        JScrollPane sp = new JScrollPane(list);
        sp.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        add(sp, BorderLayout.CENTER);
        none.setForeground(AlcTheme.textDim());
        none.setVisible(false);
        add(none, BorderLayout.SOUTH);
        field.getDocument().addDocumentListener(new DocumentListener() {

            public void insertUpdate(DocumentEvent e) {
                fill();
            }

            public void removeUpdate(DocumentEvent e) {
                fill();
            }

            public void changedUpdate(DocumentEvent e) {
            }
        });
        field.addKeyListener(new KeyAdapter() {

            @Override
            public void keyPressed(KeyEvent e) {
                int k = e.getKeyCode(), by = k == KeyEvent.VK_DOWN ? 1 : k == KeyEvent.VK_UP ? -1 : k == KeyEvent.VK_PAGE_DOWN ? 8 : k == KeyEvent.VK_PAGE_UP ? -8 : 0;
                if (by != 0 && model.size() > 0) {
                    int i = Math.max(0, Math.min(model.size() - 1, list.getSelectedIndex() + by));
                    list.setSelectedIndex(i);
                    list.ensureIndexIsVisible(i);
                    e.consume();
                } else if (k == KeyEvent.VK_ENTER) {
                    e.consume();
                    choose();
                } else if (k == KeyEvent.VK_ESCAPE) {
                    e.consume();
                    AlcNodeFinder.this.pick.picked(null);
                }
            }
        });
        list.addMouseListener(new MouseAdapter() {

            @Override
            public void mouseReleased(MouseEvent e) {
                int i = list.locationToIndex(e.getPoint());
                if (i >= 0 && list.getCellBounds(i, i).contains(e.getPoint())) {
                    list.setSelectedIndex(i);
                    choose();
                }
            }
        });
        fill();
    }

    private void choose() {
        if (list.getSelectedValue() != null) {
            pick.picked(list.getSelectedValue());
        }
    }

    private void fill() {
        model.clear();
        for (AlcNodes.Type t : search(from, field.getText())) {
            model.addElement(t);
        }
        none.setVisible(model.isEmpty());
        if (!model.isEmpty()) {
            list.setSelectedIndex(0);
            list.ensureIndexIsVisible(0);
        }
    }

    /** The nodes a search finds: by name first, then by their words, settings and choices. The Brush is never one */
    static List<AlcNodes.Type> search(Collection<AlcNodes.Type> from, String words) {
        String q = words.trim().toLowerCase(Locale.ROOT);
        List<AlcNodes.Type> starts = new ArrayList<AlcNodes.Type>(), name = new ArrayList<AlcNodes.Type>(), rest = new ArrayList<AlcNodes.Type>();
        for (AlcNodes.Type t : from) {
            if (AlcNodes.BRUSH.equals(t.id)) {
                continue;
            }
            String n = t.name.toLowerCase(Locale.ROOT);
            if (n.startsWith(q)) {
                starts.add(t);
            } else if (n.contains(q)) {
                name.add(t);
            } else {
                String all = about(t);
                boolean ok = true;
                for (String w : q.split("\\s+")) {
                    ok &= all.contains(w);
                }
                if (ok) {
                    rest.add(t);
                }
            }
        }
        starts.addAll(name);
        starts.addAll(rest);
        return starts;
    }

    private static String about(AlcNodes.Type t) {
        StringBuilder b = new StringBuilder(t.name + ' ' + t.group + ' ' + t.sub + ' ' + t.tip);
        for (AlcNodes.Setting s : t.settings) {
            b.append(' ').append(s.label);
            for (int i = 0; s.choices != null && i < s.choices.length; i++) {
                b.append(' ').append(s.choices[i]);
            }
        }
        return b.toString().toLowerCase(Locale.ROOT);
    }

    /** A node's socket shape, as a little picture */
    static Icon icon(final AlcNodes.Kind k, final Color c) {
        return new Icon() {

            public void paintIcon(Component on, Graphics g, int x, int y) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                AlcNodeSkin.socket(g2, k, x + 8, y + 8, 11, c);
                g2.dispose();
            }

            public int getIconWidth() {
                return 16;
            }

            public int getIconHeight() {
                return 16;
            }
        };
    }

    private static final class Look extends DefaultListCellRenderer {

        @Override
        public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean sel, boolean focus) {
            JLabel c = (JLabel) super.getListCellRendererComponent(l, v, i, sel, focus);
            AlcNodes.Type t = (AlcNodes.Type) v;
            c.setText(t.name);
            c.setIcon(icon(AlcNodeSkin.kind(t.group), AlcNodeSkin.of(t)));
            c.setBorder(BorderFactory.createEmptyBorder(4, 5, 4, 5));
            c.setToolTipText("<html><div style='width:220px'>" + t.tip + "</div></html>");
            return c;
        }

        @Override
        public Dimension getPreferredSize() {
            Dimension d = super.getPreferredSize();
            return new Dimension(Math.min(d.width, WIDE - 40), d.height);
        }
    }
}
