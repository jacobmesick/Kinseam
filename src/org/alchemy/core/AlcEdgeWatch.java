/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;

/**
 * The strips round the canvas (the side panels, the colours) have been seen to go black on Windows until something
 * in them was moved. Every few seconds this looks at a few lines of them as they are on the screen: all black, which
 * they never are, and they are painted again, and kinseam-input.txt says when and how the window stood.
 */
final class AlcEdgeWatch {

    private static final long EVERY_MS = 2000;
    /** painted again this often without effect, it is something else in front: look less often */
    private static final int TRIES = 3;
    /** for the checks */
    static volatile int found;

    private AlcEdgeWatch() {
    }

    /** Windows only: the others haven't shown it, and a Mac asks for permission to look at the screen */
    static void start() {
        if (Alchemy.OS != AlcConstants.OS_WINDOWS && !Boolean.getBoolean("kinseam.edgeWatch")) {
            return;
        }
        Thread t = new Thread("Kinseam edge watch") {

            @Override
            public void run() {
                try {
                    Robot robot = new Robot();
                    int tries = 0;
                    while (true) {
                        Thread.sleep(tries < TRIES ? EVERY_MS : EVERY_MS * 15);
                        tries = look(robot, strips(), where()) ? tries + 1 : 0;
                    }
                } catch (Throwable e) {
                    // no looking at this screen: as it was without
                }
            }
        };
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    private static List<JComponent> strips() {
        List<JComponent> l = new ArrayList<JComponent>(AlcSideBay.all());
        if (Alchemy.toolBar != null && Alchemy.toolBar.getColorBar() != null) {
            l.add(Alchemy.toolBar.getColorBar());
        }
        return l;
    }

    private static String where() {
        return "window " + Alchemy.window.getBounds() + ", canvas " + Alchemy.canvas.getBounds();
    }

    /** Paint again the strips that are black on the screen. True if there were any */
    static boolean look(Robot robot, List<? extends JComponent> strips, String where) {
        final List<JComponent> gone = new ArrayList<JComponent>();
        for (JComponent c : strips) {
            if (black(robot, c)) {
                gone.add(c);
            }
        }
        if (gone.isEmpty()) {
            return false;
        }
        found++;
        StringBuilder b = new StringBuilder("WENT BLACK, painted again:");
        for (JComponent c : gone) {
            b.append(' ').append(c.getClass().getSimpleName()).append(' ').append(c.getWidth()).append('x').append(c.getHeight()).append(',');
        }
        AlcInputLog.note(b.append(' ').append(where).toString());
        AlcShowLog.note(b.toString());
        SwingUtilities.invokeLater(new Runnable() {

            public void run() {
                for (JComponent c : gone) {
                    c.repaint();
                }
            }
        });
        return true;
    }

    /** Is it all black on the screen? Three lines across it tell */
    static boolean black(Robot robot, JComponent c) {
        try {
            java.awt.Window w = SwingUtilities.getWindowAncestor(c);
            int cw = c.getWidth(), ch = c.getHeight();
            if (!c.isShowing() || cw < 8 || ch < 8 || w == null
                    || w instanceof java.awt.Frame && (((java.awt.Frame) w).getExtendedState() & java.awt.Frame.ICONIFIED) != 0) {
                return false;
            }
            Point p = c.getLocationOnScreen();
            for (int k = 1; k <= 3; k++) {
                BufferedImage im = robot.createScreenCapture(new Rectangle(p.x, p.y + ch * k / 4, cw, 1));
                for (int x = 0; x < im.getWidth(); x++) {
                    int v = im.getRGB(x, 0);
                    if ((v >> 16 & 255) > 6 || (v >> 8 & 255) > 6 || (v & 255) > 6) {
                        return false;
                    }
                }
            }
            return true;
        } catch (RuntimeException e) {
            return false;   // it went away while we looked
        }
    }
}
