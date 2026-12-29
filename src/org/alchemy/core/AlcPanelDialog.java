/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Frame;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.prefs.Preferences;
import javax.swing.JDialog;

/**
 * Kinseam: a tool panel (Scenes, Palette, Songs...) that can be its own window or a tab in the left or
 * right side bay. Where it lives is remembered. The panel's own code keeps calling setVisible(): when
 * the panel is docked that shows or takes away its tab instead. Use isUp() where the panel asks
 * whether it is showing (its refresh timers, its toggles), not isVisible().
 */
class AlcPanelDialog extends JDialog {

    static final String WINDOW = "window", LEFT = "left", RIGHT = "right";
    private static final Preferences P = Preferences.userRoot().node("org/alchemy/panels");
    private static final Map<String, AlcPanelDialog> ALL = new LinkedHashMap<String, AlcPanelDialog>();

    final String key;
    private AlcSideBay.Host host;
    /** Host moving the content: plain setVisible */
    private boolean moving;

    AlcPanelDialog(Frame owner, String title, String key) {
        super(owner, title, false);
        this.key = key;
        synchronized (ALL) {
            ALL.put(key, this);
        }
    }

    /** the panels that can dock: key and title, in menu order */
    static final String[][] PANELS = {
        {"scenes", "Scenes"}, {"echoes", "Echo Brushes"}, {"palette", "Colour Palette"}, {"clips", "Gesture Clips"},
        {"songs", "Songs"}, {"player", "Player"}, {"spout", "Spout"}, {"layers", "Visual Performance"}, {"effects", "Effects"}, {"puppets", "Puppet Layers"}};

    /** set where a panel lives, whether or not it has been made yet */
    static void setWhere(String key, String w) {
        AlcPanelDialog d = get(key);
        if (d != null) {
            d.setWhere(w);
        } else {
            P.put(key + ".where", LEFT.equals(w) || RIGHT.equals(w) ? w : WINDOW);
            AlcWindowMemory.flushSoon();
        }
    }

    /** View > Panels: each panel's own window, left bay or right bay */
    static javax.swing.JMenu menu() {
        final AlcMenu menu = new AlcMenu("Panels");
        menu.setToolTipText("Where each tool panel opens: a window of its own, or a tab in the left or right side of the main window");
        final String[] wheres = {WINDOW, LEFT, RIGHT};
        final String[] names = {"Own Window", "Left Side", "Right Side"};
        final List<AlcRadioButtonMenuItem[]> rows = new ArrayList<AlcRadioButtonMenuItem[]>();
        for (final String[] panel : PANELS) {
            AlcMenu sub = new AlcMenu(panel[1]);
            javax.swing.ButtonGroup g = new javax.swing.ButtonGroup();
            AlcRadioButtonMenuItem[] row = new AlcRadioButtonMenuItem[3];
            for (int i = 0; i < 3; i++) {
                final String w = wheres[i];
                AlcRadioButtonMenuItem item = new AlcRadioButtonMenuItem(0, names[i]);
                item.setAction(new javax.swing.AbstractAction(names[i]) {

                    public void actionPerformed(java.awt.event.ActionEvent e) {
                        setWhere(panel[0], w);
                    }
                });
                g.add(item);
                sub.add(item);
                row[i] = item;
            }
            rows.add(row);
            menu.add(sub);
        }
        menu.addMenuListener(new javax.swing.event.MenuListener() {

            public void menuSelected(javax.swing.event.MenuEvent e) {
                for (int k = 0; k < PANELS.length; k++) {
                    String w = where(PANELS[k][0]);
                    for (int i = 0; i < 3; i++) {
                        rows.get(k)[i].setSelected(wheres[i].equals(w));
                    }
                }
            }

            public void menuDeselected(javax.swing.event.MenuEvent e) {
            }

            public void menuCanceled(javax.swing.event.MenuEvent e) {
            }
        });
        return menu;
    }

    /** the panel made under this key, or null */
    static AlcPanelDialog get(String key) {
        synchronized (ALL) {
            return ALL.get(key);
        }
    }

    static List<AlcPanelDialog> all() {
        synchronized (ALL) {
            return new ArrayList<AlcPanelDialog>(ALL.values());
        }
    }

    /** where a panel lives: WINDOW, LEFT or RIGHT */
    static String where(String key) {
        String w = P.get(key + ".where", WINDOW);
        return LEFT.equals(w) || RIGHT.equals(w) ? w : WINDOW;
    }

    String where() {
        return where(key);
    }

    private static AlcSideBay bayFor(String w) {
        return LEFT.equals(w) ? AlcWindow.leftBay : RIGHT.equals(w) ? AlcWindow.rightBay : null;
    }

    /** sitting in a side bay (whether its tab is showing or not) */
    boolean isDocked() {
        return host != null && host.isInside();
    }

    /** showing: its window is visible, or its tab is in front in an open bay */
    boolean isUp() {
        return isDocked() ? host.isOpen() : isVisible();
    }

    /** in a side (as any tab, in front or behind) or showing in its own window: what a layout keeps */
    boolean isPresent() {
        return isDocked() ? host.isPresent() : isVisible();
    }

    /** the bay it sits in, or null */
    AlcSideBay bay() {
        return isDocked() ? host.bay() : null;
    }

    /** move it to its own window or a side bay; it stays showing if it was */
    void setWhere(String w) {
        if (!LEFT.equals(w) && !RIGHT.equals(w)) {
            w = WINDOW;
        }
        boolean up = isUp();
        P.put(key + ".where", w);
        AlcWindowMemory.flushSoon();
        if (WINDOW.equals(w) || bayFor(w) == null) {
            if (isDocked()) {
                out();
                if (up) {
                    super.setVisible(true);
                }
            }
            return;
        }
        if (in(w) && up) {
            host.show();
        }
    }

    /** into the bay for w (true), the bay there being made */
    private boolean in(String w) {
        AlcSideBay bay = bayFor(w);
        if (bay == null) {
            return false;
        }
        if (host == null) {
            host = new AlcSideBay.Host(this, bay, true);
        }
        if (!host.isInside()) {
            moving = true;
            try {
                host.moveIn();
            } finally {
                moving = false;
            }
            host.content().putClientProperty(AlcSideBay.ACTIONS, actions());
        }
        host.setBay(bay);
        return true;
    }

    private void out() {
        moving = true;
        try {
            host.moveOut();
        } finally {
            moving = false;
        }
        if (getWidth() < 100 || getHeight() < 60) {
            pack();
        }
    }

    @Override
    public void setVisible(boolean b) {
        if (!moving) {
            String w = where();
            if (!WINDOW.equals(w) && in(w)) {
                if (b) {
                    host.show();
                } else {
                    host.hide();
                }
                return;
            }
            if (isDocked()) {
                out();
            }
        }
        super.setVisible(b);
    }

    @Override
    public void dispose() {
        if (isDocked()) {
            out();
        }
        synchronized (ALL) {
            if (ALL.get(key) == this) {
                ALL.remove(key);
            }
        }
        super.dispose();
    }

    private AlcSideBay.TabActions actions() {
        return new AlcSideBay.TabActions() {

            public String otherSide() {
                return LEFT.equals(where()) ? "Move to the right side" : "Move to the left side";
            }

            public void move() {
                setWhere(LEFT.equals(where()) ? RIGHT : LEFT);
            }

            public void ownWindow() {
                setWhere(WINDOW);
            }

            public void close() {
                setVisible(false);
            }
        };
    }
}
