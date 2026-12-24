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

    /** what a note is: each says so with a word and a symbol, not only a colour (colour-blind, across a room) */
    enum Kind {
        INFO, WARNING, PROBLEM
    }
    static volatile Kind lastKind = Kind.INFO;

    /** A note in the main window */
    static void say(String text) {
        say(Alchemy.window, text);
    }

    /** something to watch: a triangle and "Warning:" */
    static void warn(String text) {
        show(Alchemy.window, Kind.WARNING, text);
    }

    /** something failed: a cross and "Problem:", up for longer */
    static void problem(String text) {
        show(Alchemy.window, Kind.PROBLEM, text);
    }

    static void warn(Component near, String text) {
        show(near, Kind.WARNING, text);
    }

    static void problem(Component near, String text) {
        show(near, Kind.PROBLEM, text);
    }

    static String lead(Kind k) {
        return k == Kind.WARNING ? "Warning" : k == Kind.PROBLEM ? "Problem" : "";
    }

    static String html(Kind k, String text) {
        String t = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        return "<html>" + (k == Kind.INFO ? "" : "<b>" + lead(k) + ":</b> ") + t + "</html>";
    }

    static int showMs(Kind k) {
        return k == Kind.PROBLEM ? 8000 : k == Kind.WARNING ? 6000 : SHOW_MS;
    }

    /** the kind's symbol: a circle with i, a triangle with !, a circle with a cross */
    static javax.swing.Icon icon(final Kind k) {
        return new javax.swing.Icon() {

            public void paintIcon(Component c, java.awt.Graphics g0, int x, int y) {
                java.awt.Graphics2D g = (java.awt.Graphics2D) g0.create();
                g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
                g.translate(x, y);
                g.setStroke(new java.awt.BasicStroke(2f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
                if (k == Kind.WARNING) {
                    g.setColor(AlcTheme.GOLD);
                    java.awt.geom.Path2D.Float p = new java.awt.geom.Path2D.Float();
                    p.moveTo(8, 1);
                    p.lineTo(15, 14);
                    p.lineTo(1, 14);
                    p.closePath();
                    g.draw(p);
                    g.drawLine(8, 6, 8, 9);
                    g.fillOval(7, 11, 2, 2);
                } else if (k == Kind.PROBLEM) {
                    g.setColor(AlcBadge.LIVE);
                    g.drawOval(1, 1, 14, 14);
                    g.drawLine(5, 5, 11, 11);
                    g.drawLine(11, 5, 5, 11);
                } else {
                    g.setColor(AlcTheme.accent());
                    g.drawOval(1, 1, 14, 14);
                    g.drawLine(8, 7, 8, 11);
                    g.fillOval(7, 3, 2, 2);
                }
                g.dispose();
            }

            public int getIconWidth() {
                return 16;
            }

            public int getIconHeight() {
                return 16;
            }
        };
    }

    /** A note in the window that holds near (the main window if near is null) */
    static void say(Component near, String text) {
        show(near, Kind.INFO, text);
    }

    static void show(Component near, Kind kind, String text) {
        lastText = text;
        lastKind = kind;
        count++;
        System.out.println("Kinseam note: " + (kind == Kind.INFO ? "" : lead(kind) + ": ") + text);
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
        JLabel l = new JLabel(html(kind, text), icon(kind), JLabel.LEADING);
        l.setIconTextGap(8);
        l.setFont(AlcConstants.FONT_SMALL);
        l.setOpaque(true);
        l.setBackground(AlcTheme.CELADON ? AlcTheme.WELL : new java.awt.Color(255, 255, 225));
        l.setForeground(AlcTheme.text());
        l.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(kind == Kind.PROBLEM ? AlcBadge.LIVE : AlcTheme.CELADON ? AlcTheme.GOLD : java.awt.Color.GRAY),
                BorderFactory.createEmptyBorder(5, 10, 5, 10)));
        w.getContentPane().add(l);
        w.pack();
        Point p = owner.getLocationOnScreen();
        int x = p.x + Math.max(0, (owner.getWidth() - w.getWidth()) / 2);
        int y = p.y + Math.max(0, owner.getHeight() - w.getHeight() - 48);
        w.setLocation(x, y);
        w.setFocusableWindowState(false);
        w.setVisible(true);
        Timer t = new Timer(showMs(kind), new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                w.dispose();
            }
        });
        t.setRepeats(false);
        t.start();
    }
}
