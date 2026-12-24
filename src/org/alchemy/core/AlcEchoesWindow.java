/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *  Kinseam fork - the Echo Brushes window
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import javax.swing.BorderFactory;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;

/** Session > Echo Brushes...: up to two brushes that draw your gesture too */
final class AlcEchoesWindow extends AlcPanelDialog {

    private static AlcEchoesWindow window;
    private static final String NONE = "(none)";

    static void open() {
        if (window == null) {
            window = new AlcEchoesWindow();
        }
        window.setVisible(true);
        window.toFront();
    }

    /** Show the current setup (it was changed somewhere else) */
    static void refresh() {
        if (window != null) {
            boolean vis = window.isUp();
            java.awt.Point at = window.getLocation();
            window.dispose();
            window = null;
            if (vis) {
                open();
                window.setLocation(at);
            }
        }
    }

    private AlcEchoesWindow() {
        super(Alchemy.window, "Echo Brushes", "echoes");
        final AlcEchoes ec = AlcEchoes.get();
        JPanel main = new JPanel(new BorderLayout(8, 8));
        main.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        final JCheckBox on = new JCheckBox("Echoes on", ec.isOn());
        on.setToolTipText("Every stroke you draw is drawn again by the echo brushes, live or a beat-synced moment later");
        on.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                ec.setOn(on.isSelected());
            }
        });
        main.add(on, BorderLayout.NORTH);

        JPanel grid = new JPanel(new GridLayout(0, 5, 6, 4));
        for (String h : new String[]{"", "Brush", "When", "Offset X", "Offset Y"}) {
            grid.add(new JLabel(h));
        }
        AlcModule[] creates = Alchemy.plugins.creates;
        String[] names = new String[creates.length + 1];
        names[0] = NONE;
        for (int i = 0; i < creates.length; i++) {
            names[i + 1] = creates[i].getName();
        }
        for (int i = 0; i < AlcEchoes.SLOTS; i++) {
            final int slot = i;
            AlcEchoes.Slot s = ec.slot(i);
            final JComboBox brush = new JComboBox(names);
            brush.setSelectedItem(s.brush.length() == 0 ? NONE : s.brush);
            brush.setToolTipText("The brush that echoes your stroke (it doesn't echo itself if it is the current brush)");
            final JComboBox delay = new JComboBox(AlcEchoes.DELAY_NAMES);
            delay.setSelectedIndex(s.delay);
            delay.setToolTipText("Live: at the same moment. Or a beat-synced moment later, like a delay pedal");
            final JSpinner dx = new JSpinner(new SpinnerNumberModel(s.dx, -2000, 2000, 5));
            final JSpinner dy = new JSpinner(new SpinnerNumberModel(s.dy, -2000, 2000, 5));
            dx.setToolTipText("Pixels to the right (negative: left)");
            dy.setToolTipText("Pixels down (negative: up)");
            final Runnable apply = new Runnable() {

                public void run() {
                    String b = String.valueOf(brush.getSelectedItem());
                    ec.set(slot, b.equals(NONE) ? "" : b, (Integer) dx.getValue(), (Integer) dy.getValue(), delay.getSelectedIndex());
                }
            };
            ActionListener al = new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    apply.run();
                }
            };
            ChangeListener cl = new ChangeListener() {

                public void stateChanged(ChangeEvent e) {
                    apply.run();
                }
            };
            brush.addActionListener(al);
            delay.addActionListener(al);
            dx.addChangeListener(cl);
            dy.addChangeListener(cl);
            grid.add(new JLabel("Echo " + (i + 1)));
            grid.add(brush);
            grid.add(delay);
            grid.add(dx);
            grid.add(dy);
        }
        main.add(grid, BorderLayout.CENTER);
        main.add(new JLabel("<html>Affects that work while you draw (like Mirror) follow your own brush's stroke.</html>"), BorderLayout.SOUTH);
        setContentPane(main);
        pack();
        setLocationRelativeTo(Alchemy.window);
    }
}
