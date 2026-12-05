/*
 *  This file is part of the Alchemy project - http://al.chemy.org
 *
 *  Alchemy is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.List;
import javax.swing.AbstractButton;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JToggleButton;
import javax.swing.Timer;

/**
 * Kinseam: toolbar buttons show what is going on.
 * <ul>
 * <li>Gold icon - the thing is on (Spout sending, Auto, Motion, an Affect, a song playing...)</li>
 * <li>Dark gold tile behind the button - its window or menu is open (the same colour as an
 * active Affect in the Affect menu)</li>
 * </ul>
 */
final class AlcToolHighlight {

    interface Test {

        boolean get();
    }

    /** The tile behind a button whose window is open: the Affect menu's "on" colour */
    static final Color OPEN = new Color(0x3A3320);
    static final String OPEN_KEY = "kinseam.open";

    private static final class Watch {

        final AbstractButton b;
        final Test open, active;
        long flashUntil;
        Icon normal;

        Watch(AbstractButton b, Test open, Test active) {
            this.b = b;
            this.open = open;
            this.active = active;
        }
    }
    private static final List<Watch> WATCHES = new java.util.concurrent.CopyOnWriteArrayList<Watch>();
    private static Timer timer;

    private AlcToolHighlight() {
    }

    /** Light a button: open = its window is showing, active = what it does is on (either may be null) */
    static void watch(AbstractButton b, Test open, Test active) {
        WATCHES.add(new Watch(b, open, active));
        if (timer == null) {
            timer = new Timer(150, new ActionListener() {

                public void actionPerformed(ActionEvent e) {
                    update();
                }
            });
            timer.start();
        }
    }

    /** Light a button gold for a moment (Freeze, Clear: things that happen at once) */
    static void flash(AbstractButton b) {
        for (Watch w : WATCHES) {
            if (w.b == b) {
                w.flashUntil = System.currentTimeMillis() + 450;
            }
        }
        update();
    }

    private static void update() {
        long now = System.currentTimeMillis();
        for (Watch w : WATCHES) {
            boolean open = false, active = false;
            try {
                open = w.open != null && w.open.get();
                active = (w.active != null && w.active.get()) || now < w.flashUntil;
            } catch (Throwable t) {
                // a window not made yet, etc.
            }
            AbstractButton b = w.b;
            if (!Boolean.valueOf(open).equals(b.getClientProperty(OPEN_KEY))) {
                b.putClientProperty(OPEN_KEY, open);
                b.repaint();
            }
            if (w.active == null && w.flashUntil == 0) {
                continue;
            }
            if (b instanceof JToggleButton) {
                if (b.isSelected() != active) {
                    b.setSelected(active);
                }
            } else {
                // plain buttons: the "pressed" (gold) picture while on
                if (w.normal == null) {
                    w.normal = b.getIcon();
                }
                Icon want = active && b.getPressedIcon() != null ? b.getPressedIcon() : w.normal;
                if (b.getIcon() != want) {
                    b.setIcon(want);
                }
            }
        }
    }

    /** Called first thing in a toolbar button's paintComponent */
    static void paintOpen(JComponent c, Graphics g) {
        if (!Boolean.TRUE.equals(c.getClientProperty(OPEN_KEY))) {
            return;
        }
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(AlcTheme.CELADON ? OPEN : new Color(205, 205, 205));
        g2.fillRoundRect(1, 1, c.getWidth() - 2, c.getHeight() - 2, 8, 8);
        g2.setColor(AlcTheme.CELADON ? new Color(0xDD, 0xB6, 0x5C, 90) : new Color(150, 150, 150));
        g2.drawRoundRect(1, 1, c.getWidth() - 3, c.getHeight() - 3, 8, 8);
        g2.dispose();
    }
}
