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
import java.awt.FlowLayout;
import java.awt.Point;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JWindow;
import javax.swing.Timer;

/**
 * Kinseam: after a crash, "Restore the canvas from 21:42?" with Restore and No Thanks - a small
 * strip near the bottom of the window that waits 30 seconds and goes, so nothing has to be clicked.
 */
final class AlcRestoreOffer {

    static final int WAIT_MS = 30000;
    /** the last offer's words, for tests */
    static volatile String lastOffer;

    private AlcRestoreOffer() {
    }

    static void show(String text, final Runnable restore) {
        lastOffer = text;
        System.out.println("Kinseam offer: " + text);
        if (Alchemy.window == null || !Alchemy.window.isShowing()) {
            return;
        }
        final JWindow w = new JWindow(Alchemy.window);
        JPanel p = new JPanel(new BorderLayout(12, 0));
        p.setBackground(AlcTheme.WELL);
        p.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(AlcTheme.accent()),
                BorderFactory.createEmptyBorder(8, 12, 8, 8)));
        JLabel l = new JLabel(text, AlcNote.icon(AlcNote.Kind.INFO), JLabel.LEADING);
        l.setIconTextGap(8);
        l.setForeground(AlcTheme.text());
        l.setFont(AlcConstants.FONT_MEDIUM);
        p.add(l, BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        buttons.setOpaque(false);
        JButton yes = new JButton("Restore");
        JButton no = new JButton("No Thanks");
        no.setToolTipText("Start with an empty canvas; the copy is dropped when Kinseam next closes normally");
        buttons.add(yes);
        buttons.add(no);
        p.add(buttons, BorderLayout.EAST);
        w.setContentPane(p);
        w.pack();
        Point o = Alchemy.window.getLocationOnScreen();
        w.setLocation(o.x + Math.max(0, (Alchemy.window.getWidth() - w.getWidth()) / 2),
                o.y + Math.max(0, Alchemy.window.getHeight() - w.getHeight() - 90));
        final Timer gone = new Timer(WAIT_MS, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                w.dispose();
            }
        });
        gone.setRepeats(false);
        yes.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                gone.stop();
                w.dispose();
                restore.run();
            }
        });
        no.addActionListener(new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                gone.stop();
                w.dispose();
            }
        });
        w.setVisible(true);
        gone.start();
    }
}
