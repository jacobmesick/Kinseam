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
import java.awt.Component;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JScrollPane;
import javax.swing.ListCellRenderer;
import javax.swing.SwingUtilities;

/**
 * Kinseam: Edit > History - every undo step by name, newest at the bottom. Click one to go straight
 * back to just after it (one click instead of many Ctrl+Z); steps after it stay listed, dimmed, so a
 * click on one of them brings the drawing forward again.
 */
final class AlcHistoryWindow extends JDialog {

    private static AlcHistoryWindow window;
    private final DefaultListModel model = new DefaultListModel();
    private final JList list = new JList(model);
    private final SimpleDateFormat clock = new SimpleDateFormat("HH:mm:ss");
    private int done;

    static void open() {
        if (window == null) {
            window = new AlcHistoryWindow();
        }
        window.refresh();
        window.setVisible(true);
        window.toFront();
    }

    private AlcHistoryWindow() {
        super(Alchemy.window, "History", false);
        list.setCellRenderer(new Row());
        list.addMouseListener(new MouseAdapter() {

            @Override
            public void mouseReleased(MouseEvent e) {
                int i = list.locationToIndex(e.getPoint());
                if (i >= 0) {
                    AlcHistory.jumpTo(i);   // row 0 is the start; row k is "after step k"
                }
            }
        });
        JLabel hint = new JLabel("<html>Click a step to go back to just after it. Dimmed steps were undone: click one to bring them back.</html>");
        hint.setFont(AlcConstants.FONT_SMALL);
        hint.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        getContentPane().add(hint, BorderLayout.NORTH);
        getContentPane().add(new JScrollPane(list), BorderLayout.CENTER);
        setSize(300, 420);
        AlcWindowMemory.place(this, "history", true);
        AlcHistory.addListener(new Runnable() {

            public void run() {
                if (isVisible()) {
                    SwingUtilities.invokeLater(new Runnable() {

                        public void run() {
                            refresh();
                        }
                    });
                }
            }
        });
    }

    private void refresh() {
        List<AlcHistory.Step> steps = AlcHistory.steps();
        done = AlcHistory.done();
        model.clear();
        model.addElement("Start");
        for (int i = 0; i < steps.size(); i++) {
            AlcHistory.Step s = steps.get(i);
            model.addElement((i + 1) + ". " + s.name + "   " + clock.format(new Date(s.time)));
        }
        list.setSelectedIndex(done);
        list.ensureIndexIsVisible(done);
    }

    private final class Row extends JLabel implements ListCellRenderer {

        Row() {
            setOpaque(true);
            setBorder(BorderFactory.createEmptyBorder(3, 8, 3, 8));
            setFont(AlcConstants.FONT_MEDIUM);
        }

        public Component getListCellRendererComponent(JList l, Object value, int index, boolean selected, boolean focus) {
            setText(String.valueOf(value) + (index == done ? "   < now" : ""));
            setBackground(selected ? AlcTheme.WELL : AlcTheme.bg());
            setForeground(index > done ? AlcTheme.textDim() : selected ? AlcTheme.accent() : AlcTheme.text());
            return this;
        }
    }
}
