/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Component;
import java.awt.Point;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JWindow;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * Kinseam: a short note that needs no click - "Kinseam is up to date", "New canvas: Undo brings
 * the drawing back". It sits inside the window near the bottom for a few seconds and goes away,
 * so nothing stops the show the way a message box does. Questions and errors that need a choice
 * stay in message boxes.
 */
final class AlcNote {

    static final int SHOW_MS = 4000;
    private static JWindow last;
    /** The last note shown, and how many so far, for tests */
    static volatile String lastText;
    static volatile int count;

    private AlcNote() {
    }

    /** A note in the main window */
    static void say(String text) {
        say(Alchemy.window, text);
    }

    /** A note in the window that holds near (the main window if near is null) */
    static void say(Component near, String text) {
        lastText = text;
        count++;
        System.out.println("Kinseam note: " + text);
        Window owner = near == null ? null : (near instanceof Window ? (Window) near : SwingUtilities.getWindowAncestor(near));
        if (owner == null) {
            owner = Alchemy.window;
        }
        if (owner == null || !owner.isShowing()) {
            return;
        }
        if (last != null) {
            last.dispose();
        }
        final JWindow w = new JWindow(owner);
        last = w;
        JLabel l = new JLabel(text);
        l.setFont(AlcConstants.FONT_SMALL);
        l.setOpaque(true);
        l.setBackground(AlcTheme.CELADON ? AlcTheme.WELL : new java.awt.Color(255, 255, 225));
        l.setForeground(AlcTheme.text());
        l.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(AlcTheme.CELADON ? AlcTheme.GOLD : java.awt.Color.GRAY),
                BorderFactory.createEmptyBorder(5, 10, 5, 10)));
        w.getContentPane().add(l);
        w.pack();
        Point p = owner.getLocationOnScreen();
        int x = p.x + Math.max(0, (owner.getWidth() - w.getWidth()) / 2);
        int y = p.y + Math.max(0, owner.getHeight() - w.getHeight() - 48);
        w.setLocation(x, y);
        w.setFocusableWindowState(false);
        w.setVisible(true);
        Timer t = new Timer(SHOW_MS, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                w.dispose();
            }
        });
        t.setRepeats(false);
        t.start();
    }
}
