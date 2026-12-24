/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import javax.swing.JLabel;
import javax.swing.Timer;

/** Kinseam: the LIVE badge - shown while the picture is going out over Spout (Syphon on the Mac) or NDI */
final class AlcOnAir {

    private AlcOnAir() {
    }

    /** what is sending, in words, or null for nothing */
    static String liveWhat(boolean spout, boolean ndi) {
        String sp = AlcConstants.OS_MAC == Alchemy.OS ? "Syphon" : "Spout";
        return spout && ndi ? sp + " and NDI" : spout ? sp : ndi ? "NDI" : null;
    }

    static JLabel live() {
        final AlcBadge b = new AlcBadge("LIVE", AlcBadge.LIVE);
        b.setVisible(false);
        Runnable update = new Runnable() {

            public void run() {
                boolean spout = false, ndi = false;
                try {
                    spout = AlcSpout.get().isOn();
                    ndi = AlcNdi.get().isOn();
                } catch (Throwable t) {
                    // an output that cannot load is not sending
                }
                String what = liveWhat(spout, ndi);
                if ((what != null) != b.isVisible()) {
                    b.setVisible(what != null);
                    if (b.getParent() != null) {
                        b.getParent().revalidate();
                    }
                }
                if (what != null) {
                    b.setToolTipText("Your picture is going out now over " + what + " (Settings > Spout Options and the Player turn it off)");
                }
            }
        };
        final Runnable tick = update;
        new Timer(500, new ActionListener() {

            public void actionPerformed(ActionEvent e) {
                tick.run();
            }
        }).start();
        return b;
    }
}
