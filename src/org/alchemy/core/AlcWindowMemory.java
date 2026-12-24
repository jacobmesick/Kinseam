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
import java.util.prefs.Preferences;

/**
 * Kinseam: windows open where they were left.
 *
 * Every window saves its place as soon as it is moved or resized (not only on a clean
 * quit), so a crash or a forced close still keeps it. A saved place is used only if it
 * is still on one of the screens - unplug a monitor and the window comes back centred.
 */
final class AlcWindowMemory {

    private static final Preferences P = Preferences.userRoot().node("org/alchemy/windows");

    private AlcWindowMemory() {
    }

    /** Save this window's place under key whenever it moves or changes size. */
    static void remember(final Window w, final String key) {
        w.addComponentListener(new ComponentAdapter() {

            @Override
            public void componentMoved(ComponentEvent e) {
                save(w, key);
            }

            @Override
            public void componentResized(ComponentEvent e) {
                save(w, key);
            }
        });
    }

    private static void save(Window w, String key) {
        if (!w.isShowing()) {
            return;
        }
        if (w instanceof Frame && (((Frame) w).getExtendedState() & Frame.MAXIMIZED_BOTH) != 0) {
            return;   // keep the normal-size place; maximised is saved separately
        }
        Rectangle b = w.getBounds();
        P.putInt(key + ".x", b.x);
        P.putInt(key + ".y", b.y);
        P.putInt(key + ".w", b.width);
        P.putInt(key + ".h", b.height);
        flushSoon();
    }

    /**
     * Put a window back where it was last time.
     * @param withSize also restore its size (for windows the user can resize)
     * @return false if nothing usable was saved - centre it yourself
     */
    static boolean restore(Window w, String key, boolean withSize) {
        int x = P.getInt(key + ".x", Integer.MIN_VALUE), y = P.getInt(key + ".y", Integer.MIN_VALUE);
        if (x == Integer.MIN_VALUE || !onScreen(x, y)) {
            return false;
        }
        int width = P.getInt(key + ".w", -1), height = P.getInt(key + ".h", -1);
        if (withSize && width > 50 && height > 50) {
            w.setBounds(x, y, width, height);
        } else {
            w.setLocation(x, y);
        }
        return true;
    }

    /** Open a tool window at its last place, or centred on the main window the first time */
    static void place(Window w, String key, boolean withSize) {
        if (!restore(w, key, withSize)) {
            w.setLocationRelativeTo(w.getOwner() != null ? w.getOwner() : Alchemy.window);
        }
    }

    private static javax.swing.Timer flusher;

    /** Write the saved places to disk a moment after the last move */
    static void flushSoon() {
        if (flusher == null) {
            flusher = new javax.swing.Timer(800, new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    try {
                        // every Kinseam setting node (windows, brush panel, preferences...)
                        Preferences.userRoot().node("org/alchemy").flush();
                        AlcPreferences.prefs.flush();
                    } catch (Exception ex) {
                    }
                }
            });
            flusher.setRepeats(false);
        }
        flusher.restart();
    }

    static void putBoolean(String key, boolean v) {
        P.putBoolean(key, v);
    }

    static boolean getBoolean(String key, boolean def) {
        return P.getBoolean(key, def);
    }

    /** Is the top-left corner (with a little of the title bar) on a screen? */
    static boolean onScreen(int x, int y) {
        for (GraphicsDevice d : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
            if (d.getDefaultConfiguration().getBounds().contains(x + 40, y + 10)) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------ Kinseam: windows lost off-screen

    /**
     * where a window should move so all of it shows, or null when it is fine where it is: a window
     * on a screen that is gone (another venue, an unplugged projector) or hanging off an edge comes
     * fully onto the screen it overlaps most (or the first), shrunk only if that screen is smaller
     */
    static Rectangle rescue(Rectangle w, java.util.List<Rectangle> screens) {
        if (screens.isEmpty() || (covered(w.x, w.y, screens) && covered(w.x + w.width - 1, w.y, screens)
                && covered(w.x, w.y + w.height - 1, screens) && covered(w.x + w.width - 1, w.y + w.height - 1, screens))) {
            return null;
        }
        Rectangle best = screens.get(0);
        long most = -1;
        for (Rectangle s : screens) {
            Rectangle i = s.intersection(w);
            long a = i.isEmpty() ? 0 : (long) i.width * i.height;
            if (a > most) {
                most = a;
                best = s;
            }
        }
        int width = Math.min(w.width, best.width), height = Math.min(w.height, best.height);
        int x = Math.max(best.x, Math.min(w.x, best.x + best.width - width));
        int y = Math.max(best.y, Math.min(w.y, best.y + best.height - height));
        return new Rectangle(x, y, width, height);
    }

    private static boolean covered(int x, int y, java.util.List<Rectangle> screens) {
        for (Rectangle s : screens) {
            if (s.contains(x, y)) {
                return true;
            }
        }
        return false;
    }

    /** the usable area of every screen now (taskbars left out) */
    static java.util.List<Rectangle> screens() {
        java.util.List<Rectangle> out = new java.util.ArrayList<Rectangle>();
        for (GraphicsDevice d : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
            GraphicsConfiguration gc = d.getDefaultConfiguration();
            Rectangle b = gc.getBounds();
            Insets in = Toolkit.getDefaultToolkit().getScreenInsets(gc);
            out.add(new Rectangle(b.x + in.left, b.y + in.top, b.width - in.left - in.right, b.height - in.top - in.bottom));
        }
        return out;
    }

    /** move every shown Kinseam window that is partly or wholly out of sight back into view; returns how many moved */
    static int bringBack() {
        java.util.List<Rectangle> screens = screens();
        int moved = 0;
        for (Window win : Window.getWindows()) {
            if (!win.isShowing() || win instanceof javax.swing.JWindow) {
                continue;
            }
            if (win instanceof Frame && (((Frame) win).getExtendedState() & Frame.MAXIMIZED_BOTH) != 0) {
                continue;   // the system keeps a maximised window on its screen
            }
            Rectangle to = rescue(win.getBounds(), screens);
            if (to != null) {
                win.setBounds(to);
                moved++;
                System.out.println("Kinseam: brought a window back on screen: " + (win instanceof Dialog ? ((Dialog) win).getTitle()
                        : win instanceof Frame ? ((Frame) win).getTitle() : win.getClass().getSimpleName()) + " -> " + to);
            }
        }
        return moved;
    }

    private static String screensKey = null;

    /** check now and then whether a screen came or went; if so, bring windows back (a projector unplugged mid-show) */
    static void watchScreens() {
        screensKey = String.valueOf(screens());
        javax.swing.Timer t = new javax.swing.Timer(3000, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                String now = String.valueOf(screens());
                if (!now.equals(screensKey)) {
                    screensKey = now;
                    int n = bringBack();
                    if (n > 0) {
                        AlcNote.say("The screens changed: " + n + (n == 1 ? " window was" : " windows were") + " moved back into view");
                    }
                }
            }
        });
        t.setRepeats(true);
        t.start();
    }
}
