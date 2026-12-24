/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.ArrayList;
import java.util.List;
import javax.swing.JComponent;

/**
 * Kinseam: Stage Lock, for the show. While it is on, the things that end or replace the show -
 * New, Exit and closing the window, Restart, installing an update, Unload Session, opening a
 * Set - are refused with a short note, and their menu items are greyed out and say why.
 * Drawing, Clear, brushes, MIDI, scenes and everything else keep working. Kinseam always starts
 * unlocked. The status readout shows LOCKED while it is on.
 */
final class AlcStageLock {

    static final String WHY = "Stage Lock is on (File > Stage Lock)";
    private static final String WAS = "kinseam.stagelock.was";
    private static volatile boolean on;
    private static final List<JComponent> guarded = new ArrayList<JComponent>();
    private static final List<Runnable> changes = new ArrayList<Runnable>();

    private AlcStageLock() {
    }

    static boolean isOn() {
        return on;
    }

    /** A menu item or button that greys out while the lock is on */
    static void guard(JComponent c) {
        guarded.add(c);
        if (on) {
            lock(c);
        }
    }

    /** Run when the lock goes on or off (the menu's tick, the status readout) */
    static void onChange(Runnable r) {
        changes.add(r);
    }

    static void toggle() {
        set(!on);
    }

    static void set(boolean lock) {
        if (lock == on) {
            return;
        }
        on = lock;
        for (JComponent c : guarded) {
            if (lock) {
                lock(c);
            } else {
                // back as it was - unless something turned it on meanwhile (a session loaded)
                Object was = c.getClientProperty(WAS);
                c.putClientProperty(WAS, null);
                if (!c.isEnabled() && Boolean.TRUE.equals(was)) {
                    c.setEnabled(true);
                }
            }
        }
        for (Runnable r : changes) {
            r.run();
        }
        System.out.println("Kinseam: Stage Lock " + (lock ? "on" : "off"));
        if (Alchemy.window != null) {
            AlcNote.say(lock ? "Stage Lock on: New, Exit, Restart, updates, Unload Session and Open Set are blocked"
                    : "Stage Lock off");
        }
    }

    private static void lock(JComponent c) {
        c.putClientProperty(WAS, c.isEnabled());
        AlcWhy.set(c, false, WHY);
    }

    /** True (with a note saying so) when the lock is on: the caller then does nothing */
    static boolean blocks(String what) {
        if (!on) {
            return false;
        }
        AlcNote.say("Stage Lock is on: " + what + " is blocked. Turn it off in File > Stage Lock");
        return true;
    }
}
