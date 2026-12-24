/*
 *  This file is part of the Kinseam project (a fork of Alchemy, http://al.chemy.org).
 *
 *  Kinseam is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 */
package org.alchemy.core;

import java.util.prefs.Preferences;

/**
 * Kinseam: Settings > Interface Size - menus, panels and text larger or smaller than the system's
 * own choice (a 4K screen across a dark booth). Java reads the size once, as its graphics start, so
 * it is set first thing in main and a change shows after a restart.
 */
final class AlcUiScale {

    /** Windows and the Mac scale in steps; Linux (X11) only by whole numbers, so it is offered 100% and 200% */
    static final int[] SIZES = System.getProperty("os.name", "").toLowerCase().contains("linux")
            ? new int[]{0, 100, 200} : new int[]{0, 100, 125, 150, 175, 200};
    /** swappable for the checks */
    static Preferences prefs = Preferences.userRoot().node("org/alchemy/ui");

    private AlcUiScale() {
    }

    /** the saved size in percent, 0 for automatic */
    static int get() {
        return prefs.getInt("scale", 0);
    }

    static void set(int percent) {
        prefs.putInt("scale", percent);
        try {
            prefs.flush();
        } catch (Exception e) {
            // kept in memory; saved on the way out
        }
    }

    /** the Java scale for a size, or null to leave Java's own (automatic or nonsense) */
    static String property(int percent) {
        if (percent < 75 || percent > 300) {
            return null;
        }
        return String.valueOf(percent / 100.0);
    }

    /** first thing in main: before any window or screen is touched */
    static void applyEarly() {
        String p = property(get());
        if (p != null && System.getProperty("sun.java2d.uiScale") == null) {
            System.setProperty("sun.java2d.uiScale", p);
            System.out.println("Kinseam: interface size " + get() + "%");
        }
    }

    static String label(int percent) {
        return percent == 0 ? "Automatic (as the system sets it)" : percent + "%";
    }
}
